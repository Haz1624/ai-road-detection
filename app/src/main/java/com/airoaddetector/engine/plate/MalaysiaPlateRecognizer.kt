package com.airoaddetector.engine.plate

import android.graphics.Bitmap
import com.airoaddetector.domain.model.CategoryGroup
import com.airoaddetector.domain.model.NormalizedBox
import com.airoaddetector.domain.model.TrackedObject
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * On-device Malaysian License Plate Recognizer (ANPR) using Google ML Kit Latin OCR
 * paired with [MalaysiaPlateParser].
 *
 * Operates in two stages:
 * 1. Crops detected vehicle bounding boxes (cars, motorcycles, lorries, buses, vans, etc.)
 * 2. Runs offline ML Kit text recognition on the crop (throttled per trackId to protect live FPS)
 * 3. Caches validated Malaysian JPJ plates per trackId so plates stay locked smoothly across frames
 */
class MalaysiaPlateRecognizer : AutoCloseable {

    private val recognizer: TextRecognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    // Cache recognized plate per ByteTrack trackId
    private val trackPlateCache = ConcurrentHashMap<Int, MalaysiaPlateResult>()
    private val lastAttemptMsByTrack = ConcurrentHashMap<Int, Long>()

    @Volatile
    private var lastGlobalOcrMs: Long = 0L

    /**
     * Enriches tracked vehicles with Malaysian license plate numbers when readable.
     *
     * @param sourceBitmap Upright RGB frame corresponding to the normalized boxes
     * @param trackedObjects Active tracked objects from ByteTrack
     * @param forceImmediate When true (e.g. Offline Photo mode), skips throttling and scans all vehicles
     */
    fun enrichTrackedVehicles(
        sourceBitmap: Bitmap,
        trackedObjects: List<TrackedObject>,
        forceImmediate: Boolean = false
    ): List<TrackedObject> {
        if (trackedObjects.isEmpty()) return trackedObjects

        val now = System.currentTimeMillis()
        val canRunOcrThisFrame = forceImmediate || (now - lastGlobalOcrMs >= 350L)

        var ocrCountThisFrame = 0
        val maxOcrPerFrame = if (forceImmediate) 6 else 2

        val enriched = trackedObjects.map { tracked ->
            val det = tracked.detection
            if (det.group != CategoryGroup.VEHICLES) return@map tracked

            // Reuse cached plate for this trackId immediately if already recognized
            val cached = if (!forceImmediate) trackPlateCache[tracked.trackId] else null
            if (cached != null) {
                return@map tracked.copy(
                    licensePlate = cached.plateNumber,
                    plateRegion = cached.region
                )
            }

            // Only OCR vehicles large enough for legible characters (>= 3% frame area)
            val isLargeEnough = det.box.width >= 0.12f && det.box.height >= 0.08f
            val lastTrackTry = lastAttemptMsByTrack[tracked.trackId] ?: 0L
            val trackReady = forceImmediate || (now - lastTrackTry >= 800L)

            if (canRunOcrThisFrame && isLargeEnough && trackReady && ocrCountThisFrame < maxOcrPerFrame) {
                lastAttemptMsByTrack[tracked.trackId] = now
                lastGlobalOcrMs = now
                ocrCountThisFrame++

                val recognized = recognizePlateInBox(sourceBitmap, det.box)
                if (recognized != null) {
                    if (!forceImmediate) {
                        trackPlateCache[tracked.trackId] = recognized
                    }
                    return@map tracked.copy(
                        licensePlate = recognized.plateNumber,
                        plateRegion = recognized.region
                    )
                }
            }

            tracked
        }

        // Prevent unbounded cache growth during long drives
        if (trackPlateCache.size > 400) {
            trackPlateCache.clear()
            lastAttemptMsByTrack.clear()
        }

        return enriched
    }

    private fun recognizePlateInBox(frame: Bitmap, box: NormalizedBox): MalaysiaPlateResult? {
        val w = frame.width
        val h = frame.height
        if (w <= 0 || h <= 0) return null

        // Focus slightly more on the lower 75% of the vehicle where Malaysian front/rear plates mount
        val cropLeft = (box.left * w).toInt().coerceIn(0, w - 1)
        val cropTop = ((box.top + box.height * 0.22f) * h).toInt().coerceIn(0, h - 1)
        val cropRight = (box.right * w).toInt().coerceIn(cropLeft + 1, w)
        val cropBottom = (box.bottom * h).toInt().coerceIn(cropTop + 1, h)

        val cropW = cropRight - cropLeft
        val cropH = cropBottom - cropTop
        if (cropW < 36 || cropH < 20) return null

        val crop = runCatching {
            Bitmap.createBitmap(frame, cropLeft, cropTop, cropW, cropH)
        }.getOrNull() ?: return null

        return try {
            val image = InputImage.fromBitmap(crop, 0)
            val visionText = Tasks.await(recognizer.process(image), 250, TimeUnit.MILLISECONDS)
            MalaysiaPlateParser.extractFromOcrText(visionText.text)
        } catch (_: Throwable) {
            null
        } finally {
            crop.recycle()
        }
    }

    fun reset() {
        trackPlateCache.clear()
        lastAttemptMsByTrack.clear()
        lastGlobalOcrMs = 0L
    }

    override fun close() {
        reset()
        runCatching { recognizer.close() }
    }
}
