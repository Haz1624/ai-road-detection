package com.airoaddetector.engine.tracking

import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.NormalizedBox
import com.airoaddetector.domain.model.TrackStatus
import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.engine.inference.YoloPostProcessor
import kotlin.math.max

/**
 * Lightweight mobile-optimized ByteTrack multi-object tracker.
 *
 * Implements ByteTrack's two-stage association strategy:
 * 1. Motion prediction (constant-velocity alpha-beta filter on cx, cy, w, h)
 * 2. Stage 1: Match active & lost tracks against high-confidence detections
 * 3. Stage 2: Recover occluded active tracks against low-confidence detections
 * 4. Spawn new track IDs for unmatched high-confidence detections and prune expired lost tracks
 *
 * Guarantees stable unique tracking IDs so moving vehicles/pedestrians are not double-counted.
 */
class ByteTrackTracker(
    private val highConfThreshold: Float = 0.25f,
    private val lowConfThreshold: Float = 0.10f,
    private val stage1IouThreshold: Float = 0.25f,
    private val stage2IouThreshold: Float = 0.20f,
    private val maxLostFrames: Int = 30
) : ObjectTracker {

    private class InternalTrack(
        val trackId: Int,
        var detection: Detection,
        val firstSeenMs: Long,
        var lastSeenMs: Long,
        var status: TrackStatus,
        var lostFrames: Int = 0,
        var cx: Float = detection.box.centerX,
        var cy: Float = detection.box.centerY,
        var w: Float = detection.box.width,
        var h: Float = detection.box.height,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vw: Float = 0f,
        var vh: Float = 0f
    ) {
        fun predictBox(): NormalizedBox {
            val predCx = (cx + vx).coerceIn(0f, 1f)
            val predCy = (cy + vy).coerceIn(0f, 1f)
            val predW = max(0.005f, w + vw)
            val predH = max(0.005f, h + vh)
            val left = (predCx - predW * 0.5f).coerceIn(0f, 1f)
            val top = (predCy - predH * 0.5f).coerceIn(0f, 1f)
            val right = (predCx + predW * 0.5f).coerceIn(0f, 1f)
            val bottom = (predCy + predH * 0.5f).coerceIn(0f, 1f)
            return NormalizedBox(left, top, right, bottom)
        }

        fun updateWith(det: Detection, timestampMs: Long) {
            val alpha = 0.65f
            val beta = 0.35f
            val measCx = det.box.centerX
            val measCy = det.box.centerY
            val measW = det.box.width
            val measH = det.box.height

            val resX = measCx - (cx + vx)
            val resY = measCy - (cy + vy)
            val resW = measW - (w + vw)
            val resH = measH - (h + vh)

            cx = (cx + vx + alpha * resX).coerceIn(0f, 1f)
            cy = (cy + vy + alpha * resY).coerceIn(0f, 1f)
            w = max(0.005f, w + vw + alpha * resW)
            h = max(0.005f, h + vh + alpha * resH)

            vx += beta * resX
            vy += beta * resY
            vw += beta * resW
            vh += beta * resH

            detection = det
            lastSeenMs = timestampMs
            lostFrames = 0
            status = TrackStatus.TRACKED
        }

        fun toTrackedObject(): TrackedObject = TrackedObject(
            trackId = trackId,
            detection = detection,
            firstSeenTimestampMs = firstSeenMs,
            lastSeenTimestampMs = lastSeenMs,
            status = status
        )
    }

    private var nextTrackId: Int = 1
    private val activeTracks = mutableListOf<InternalTrack>()
    private val lostTracks = mutableListOf<InternalTrack>()

    @Synchronized
    override fun update(detections: List<Detection>, timestampMs: Long): List<TrackedObject> {
        val highDets = detections.filter { it.confidence >= highConfThreshold }
        val lowDets = detections.filter { it.confidence >= lowConfThreshold && it.confidence < highConfThreshold }

        // Predict next frame bounding boxes for all active & lost tracks
        val candidatePool = activeTracks + lostTracks
        val predictedBoxes = candidatePool.map { it.predictBox() }

        // Stage 1: Match active + lost tracks with high-confidence detections
        val (stage1Matches, unmatchedPoolIdx, unmatchedHighIdx) = matchByIoU(
            tracks = candidatePool,
            predictedBoxes = predictedBoxes,
            detections = highDets,
            iouThreshold = stage1IouThreshold
        )

        val nextActive = mutableListOf<InternalTrack>()
        val remainingActiveForStage2 = mutableListOf<InternalTrack>()
        val nextLost = mutableListOf<InternalTrack>()

        for ((poolIdx, detIdx) in stage1Matches) {
            val track = candidatePool[poolIdx]
            track.updateWith(highDets[detIdx], timestampMs)
            nextActive.add(track)
        }

        for (poolIdx in unmatchedPoolIdx) {
            val track = candidatePool[poolIdx]
            if (track.status == TrackStatus.TRACKED || track.status == TrackStatus.NEW) {
                remainingActiveForStage2.add(track)
            } else {
                track.lostFrames++
                if (track.lostFrames <= maxLostFrames) {
                    nextLost.add(track)
                }
            }
        }

        // Stage 2: Match remaining unmatched active tracks against low-confidence detections
        val stage2PredBoxes = remainingActiveForStage2.map { it.predictBox() }
        val (stage2Matches, unmatchedStage2Idx, _) = matchByIoU(
            tracks = remainingActiveForStage2,
            predictedBoxes = stage2PredBoxes,
            detections = lowDets,
            iouThreshold = stage2IouThreshold
        )

        for ((trackIdx, detIdx) in stage2Matches) {
            val track = remainingActiveForStage2[trackIdx]
            track.updateWith(lowDets[detIdx], timestampMs)
            nextActive.add(track)
        }

        for (trackIdx in unmatchedStage2Idx) {
            val track = remainingActiveForStage2[trackIdx]
            track.status = TrackStatus.LOST
            track.lostFrames++
            if (track.lostFrames <= maxLostFrames) {
                nextLost.add(track)
            }
        }

        // Spawn new tracks for unmatched high-confidence detections
        for (detIdx in unmatchedHighIdx) {
            val det = highDets[detIdx]
            val newTrack = InternalTrack(
                trackId = nextTrackId++,
                detection = det,
                firstSeenMs = timestampMs,
                lastSeenMs = timestampMs,
                status = TrackStatus.NEW
            )
            nextActive.add(newTrack)
        }

        activeTracks.clear()
        activeTracks.addAll(nextActive)
        lostTracks.clear()
        lostTracks.addAll(nextLost)

        return activeTracks.map { it.toTrackedObject() }
    }

    private data class MatchResult(
        val matches: List<Pair<Int, Int>>,
        val unmatchedTracks: List<Int>,
        val unmatchedDetections: List<Int>
    )

    private fun matchByIoU(
        tracks: List<InternalTrack>,
        predictedBoxes: List<NormalizedBox>,
        detections: List<Detection>,
        iouThreshold: Float
    ): MatchResult {
        if (tracks.isEmpty() || detections.isEmpty()) {
            return MatchResult(
                matches = emptyList(),
                unmatchedTracks = tracks.indices.toList(),
                unmatchedDetections = detections.indices.toList()
            )
        }

        // Build scored pairs sorted by IoU descending (greedy maximum-weight matching)
        val pairs = ArrayList<Triple<Int, Int, Float>>(tracks.size * 2)
        for (t in tracks.indices) {
            val trackGroup = tracks[t].detection.group
            val predBox = predictedBoxes[t]
            for (d in detections.indices) {
                if (detections[d].group != trackGroup) continue
                val iou = YoloPostProcessor.computeIoU(predBox, detections[d].box)
                if (iou >= iouThreshold) {
                    pairs.add(Triple(t, d, iou))
                }
            }
        }
        pairs.sortByDescending { it.third }

        val usedTracks = BooleanArray(tracks.size)
        val usedDets = BooleanArray(detections.size)
        val matches = mutableListOf<Pair<Int, Int>>()

        for ((t, d, _) in pairs) {
            if (!usedTracks[t] && !usedDets[d]) {
                usedTracks[t] = true
                usedDets[d] = true
                matches.add(t to d)
            }
        }

        val unmatchedTracks = tracks.indices.filter { !usedTracks[it] }
        val unmatchedDets = detections.indices.filter { !usedDets[it] }
        return MatchResult(matches, unmatchedTracks, unmatchedDets)
    }

    @Synchronized
    override fun reset() {
        activeTracks.clear()
        lostTracks.clear()
        nextTrackId = 1
    }
}
