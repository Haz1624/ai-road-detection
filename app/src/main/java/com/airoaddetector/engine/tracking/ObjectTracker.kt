package com.airoaddetector.engine.tracking

import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.TrackedObject

/**
 * Multi-object tracking contract (ByteTrack implementation added in Phase 4).
 */
interface ObjectTracker {
    fun update(detections: List<Detection>, timestampMs: Long): List<TrackedObject>
    fun reset()
}

/**
 * Phase 1 pass-through tracker before ByteTrack Kalman + Hungarian association is added in Phase 4.
 */
class PassThroughTracker : ObjectTracker {
    override fun update(detections: List<Detection>, timestampMs: Long): List<TrackedObject> =
        detections.mapIndexed { index, detection ->
            TrackedObject(
                trackId = index + 1,
                detection = detection,
                firstSeenTimestampMs = timestampMs,
                lastSeenTimestampMs = timestampMs
            )
        }

    override fun reset() = Unit
}
