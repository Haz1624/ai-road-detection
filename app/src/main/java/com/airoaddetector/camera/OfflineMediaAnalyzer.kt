package com.airoaddetector.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.airoaddetector.data.recording.SessionRecorder
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.FrameDetectionResult
import com.airoaddetector.domain.model.TrackStatus
import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.domain.model.YoloModelSpec
import com.airoaddetector.engine.counting.LineCrossingCounter
import com.airoaddetector.engine.inference.DetectorEngineManager
import com.airoaddetector.engine.inference.LetterboxInfo
import com.airoaddetector.engine.plate.MalaysiaPlateRecognizer
import com.airoaddetector.engine.tracking.ObjectTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.min

data class OfflineImageResult(
    val bitmap: Bitmap,
    val trackedObjects: List<TrackedObject>,
    val inferenceMs: Float,
    val modelName: String,
    val inputResolution: Int
)

/**
 * Offline inference pipeline supporting single-image analysis and recorded traffic video replay
 * using the same [DetectorEngineManager], [ObjectTracker], [LineCrossingCounter], and
 * [SessionRecorder] as the real-time CameraX pipeline.
 */
object OfflineMediaAnalyzer {

    private const val MAX_IMAGE_EDGE = 1920
    private const val VIDEO_STRIDE_MS = 200L // 5 FPS analysis stride

    /**
     * Produces an aspect-ratio-preserving letterboxed square [Bitmap] (standard YOLO 114-gray pad)
     * paired with its [LetterboxInfo] for accurate box un-padding.
     */
    fun letterboxBitmap(source: Bitmap, targetSize: Int): Pair<Bitmap, LetterboxInfo> {
        val srcW = source.width.coerceAtLeast(1)
        val srcH = source.height.coerceAtLeast(1)

        val target = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(target)
        canvas.drawColor(Color.rgb(114, 114, 114))

        val scale = min(targetSize.toFloat() / srcW, targetSize.toFloat() / srcH)
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val padX = (targetSize - scaledW) * 0.5f
        val padY = (targetSize - scaledH) * 0.5f

        val drawMatrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(padX, padY)
        }
        val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(source, drawMatrix, paint)

        val info = LetterboxInfo(
            inputSize = targetSize,
            sourceWidth = srcW,
            sourceHeight = srcH,
            scale = scale,
            padX = padX,
            padY = padY
        )
        return target to info
    }

    /**
     * Decodes a gallery/document image [uri], runs [DetectorEngineManager.detectSafe], and
     * returns the upright bitmap alongside detections and inference timing.
     */
    suspend fun analyzeImageUri(
        context: Context,
        uri: Uri,
        engineManager: DetectorEngineManager,
        confidenceThreshold: Float,
        iouThreshold: Float,
        plateRecognizer: MalaysiaPlateRecognizer? = null,
        enablePlateDetection: Boolean = true
    ): Result<OfflineImageResult> = withContext(Dispatchers.IO) {
        runCatching {
            val sourceBitmap = decodeBoundedBitmap(context, uri)
                ?: error("Unable to decode selected image.")

            val status = engineManager.status.value
            val inputSize = status.resolvedInputSize.coerceAtLeast(320)
            val modelName = status.activeSpec?.variant?.code?.uppercase() ?: "YOLO"

            val (letterboxed, letterboxInfo) = letterboxBitmap(sourceBitmap, inputSize)
            val output = try {
                engineManager.detectSafe(
                    bitmap = letterboxed,
                    letterbox = letterboxInfo,
                    confidenceThreshold = confidenceThreshold,
                    iouThreshold = iouThreshold
                )
            } finally {
                letterboxed.recycle()
            } ?: error("AI model is not loaded yet. Select a ready model first.")

            val now = System.currentTimeMillis()
            val baseTracked = output.detections.mapIndexed { idx, det ->
                TrackedObject(
                    trackId = idx + 1,
                    detection = det,
                    firstSeenTimestampMs = now,
                    lastSeenTimestampMs = now,
                    status = TrackStatus.TRACKED
                )
            }
            val enriched = if (enablePlateDetection && plateRecognizer != null) {
                plateRecognizer.enrichTrackedVehicles(
                    sourceBitmap = sourceBitmap,
                    trackedObjects = baseTracked,
                    forceImmediate = true
                )
            } else {
                baseTracked
            }

            OfflineImageResult(
                bitmap = sourceBitmap,
                trackedObjects = enriched,
                inferenceMs = output.inferenceTimeMs,
                modelName = modelName,
                inputResolution = inputSize
            )
        }
    }

    /**
     * Convenience wrapper to replay a locally recorded app-private MP4 [file]
     * (e.g., from `context.filesDir/recordings/`).
     */
    suspend fun analyzeVideoFile(
        context: Context,
        file: File,
        engineManager: DetectorEngineManager,
        tracker: ObjectTracker,
        lineCounter: LineCrossingCounter,
        sessionRecorder: SessionRecorder,
        modelSpec: YoloModelSpec,
        config: DetectorRuntimeConfig,
        plateRecognizer: MalaysiaPlateRecognizer? = null,
        onFrameUpdate: (Bitmap, FrameDetectionResult, Float) -> Unit
    ): Result<Int> {
        if (!file.exists() || file.length() <= 0L) {
            return Result.failure(IllegalArgumentException("Recording file is empty or unavailable: ${file.name}"))
        }
        return analyzeVideoUri(
            context = context,
            uri = Uri.fromFile(file),
            engineManager = engineManager,
            tracker = tracker,
            lineCounter = lineCounter,
            sessionRecorder = sessionRecorder,
            modelSpec = modelSpec,
            config = config,
            plateRecognizer = plateRecognizer,
            onFrameUpdate = onFrameUpdate
        )
    }

    /**
     * Replays a recorded video [uri] at 5 FPS (200ms stride) using [MediaMetadataRetriever] on
     * [Dispatchers.IO], running detection, multi-object tracking, virtual line counting, and
     * Room session recording. Supports clean coroutine cancellation.
     */
    suspend fun analyzeVideoUri(
        context: Context,
        uri: Uri,
        engineManager: DetectorEngineManager,
        tracker: ObjectTracker,
        lineCounter: LineCrossingCounter,
        sessionRecorder: SessionRecorder,
        modelSpec: YoloModelSpec,
        config: DetectorRuntimeConfig,
        plateRecognizer: MalaysiaPlateRecognizer? = null,
        onFrameUpdate: (Bitmap, FrameDetectionResult, Float) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        var sessionStarted = false
        try {
            if (uri.scheme == "file" && !uri.path.isNullOrBlank()) {
                retriever.setDataSource(uri.path)
            } else {
                retriever.setDataSource(context, uri)
            }
            val durationMs = retriever
                .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.coerceAtLeast(0L)
                ?: 0L

            if (durationMs <= 0L) {
                return@withContext Result.failure(IllegalArgumentException("Selected video has invalid duration."))
            }

            val status = engineManager.status.value
            if (!status.isReady) {
                return@withContext Result.failure(IllegalStateException("AI model is not loaded yet. Select a ready model first."))
            }

            val inputSize = status.resolvedInputSize.coerceAtLeast(320)
            val modelName = modelSpec.variant.code.uppercase()

            tracker.reset()
            lineCounter.reset()
            sessionRecorder.startSession(
                modelSpec = modelSpec,
                inputResolution = inputSize,
                mode = CameraOperatingMode.RECORDED_VIDEO_ANALYSIS,
                videoFilename = uri.lastPathSegment
            )
            sessionStarted = true

            var framesProcessed = 0
            var timeMs = 0L

            while (timeMs <= durationMs && currentCoroutineContext().isActive) {
                val rawFrame = retriever.getFrameAtTime(
                    timeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST
                ) ?: retriever.getFrameAtTime(
                    timeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                )

                if (rawFrame != null) {
                    val frameBitmap = ensureArgb8888(rawFrame)
                    val (letterboxed, letterboxInfo) = letterboxBitmap(frameBitmap, inputSize)
                    val output = try {
                        engineManager.detectSafe(
                            bitmap = letterboxed,
                            letterbox = letterboxInfo,
                            confidenceThreshold = config.confidenceThreshold,
                            iouThreshold = config.iouThreshold
                        )
                    } finally {
                        letterboxed.recycle()
                    }

                    if (output != null && currentCoroutineContext().isActive) {
                        val nowMs = System.currentTimeMillis()
                        val rawTracked = tracker.update(output.detections, nowMs)
                        val tracked = if (config.enableMalaysiaPlateDetection && plateRecognizer != null && rawTracked.isNotEmpty()) {
                            plateRecognizer.enrichTrackedVehicles(
                                sourceBitmap = frameBitmap,
                                trackedObjects = rawTracked,
                                forceImmediate = false
                            )
                        } else {
                            rawTracked
                        }
                        lineCounter.update(tracked, nowMs)

                        val fps = if (output.inferenceTimeMs > 0f) {
                            (1000f / output.inferenceTimeMs).coerceAtMost(60f)
                        } else {
                            5f
                        }

                        val frameResult = FrameDetectionResult(
                            frameTimestampMs = nowMs,
                            sourceWidth = frameBitmap.width,
                            sourceHeight = frameBitmap.height,
                            rotationDegrees = 0,
                            modelName = modelName,
                            inputResolution = inputSize,
                            inferenceTimeMs = output.inferenceTimeMs,
                            preprocessTimeMs = output.preprocessTimeMs,
                            postprocessTimeMs = output.postprocessTimeMs,
                            fps = fps,
                            trackedObjects = tracked,
                            isDetectorActive = true
                        )

                        sessionRecorder.recordFrame(frameResult, config.enableGpsTagging)
                        framesProcessed++

                        val progress = (timeMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        withContext(Dispatchers.Main) {
                            onFrameUpdate(frameBitmap, frameResult, progress)
                        }
                    }
                }

                timeMs += VIDEO_STRIDE_MS
            }

            Result.success(framesProcessed)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            if (sessionStarted) {
                sessionRecorder.stopSession()
            }
            runCatching { retriever.release() }
        }
    }

    private fun decodeBoundedBitmap(context: Context, uri: Uri): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        val maxEdge = max(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxEdge > 0 && maxEdge / sampleSize > MAX_IMAGE_EDGE) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        return ensureArgb8888(decoded)
    }

    private fun ensureArgb8888(source: Bitmap): Bitmap {
        if (source.config == Bitmap.Config.ARGB_8888) return source
        val copy = source.copy(Bitmap.Config.ARGB_8888, false)
        source.recycle()
        return copy
    }
}
