package com.airoaddetector.camera

import android.content.Context
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.airoaddetector.data.recording.SessionRecorder
import com.airoaddetector.domain.model.CameraLensOption
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.DetectionRunState
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.FrameDetectionResult
import com.airoaddetector.engine.counting.LineCrossingCounter
import com.airoaddetector.engine.inference.DetectorEngineManager
import com.airoaddetector.engine.inference.LetterboxInfo
import com.airoaddetector.engine.plate.MalaysiaPlateRecognizer
import com.airoaddetector.engine.tracking.ObjectTracker
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Manages Android CameraX lifecycle, live preview, orientation-corrected ImageAnalysis,
 * frame skipping, and real-time inference/tracking dispatch on a dedicated background thread.
 */
class CameraController(
    private val context: Context,
    private val engineManager: DetectorEngineManager,
    private val trackerProvider: () -> ObjectTracker,
    private val lineCounter: LineCrossingCounter,
    private val sessionRecorder: SessionRecorder,
    private val plateRecognizer: MalaysiaPlateRecognizer,
    private val onFrameResult: (FrameDetectionResult) -> Unit,
    private val onCameraError: (String) -> Unit
) {
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val preprocessor = FramePreprocessor()
    private val telemetry = CameraTelemetry()
    private val performanceGovernor = AdaptivePerformanceGovernor(context)
    private val frameCounter = AtomicInteger(0)

    @Volatile
    private var lastSmoothedInferenceMs: Float = 0f

    private var cameraProvider: ProcessCameraProvider? = null
    private var boundCamera: Camera? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null

    @Volatile
    private var currentConfig: DetectorRuntimeConfig = DetectorRuntimeConfig()

    @Volatile
    private var runState: DetectionRunState = DetectionRunState.IDLE

    fun updateRuntimeConfig(config: DetectorRuntimeConfig) {
        currentConfig = config
    }

    fun updateRunState(state: DetectionRunState) {
        runState = state
        if (state == DetectionRunState.IDLE) {
            telemetry.reset()
            frameCounter.set(0)
            trackerProvider().reset()
            plateRecognizer.reset()
        }
    }

    fun bindToLifecycle(
        lifecycleOwner: LifecycleOwner,
        previewView: PreviewView,
        config: DetectorRuntimeConfig
    ) {
        currentConfig = config
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                try {
                    val provider = providerFuture.get()
                    cameraProvider = provider

                    val preview = Preview.Builder()
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }

                    val targetSize = Size(
                        config.inputResolution.size,
                        config.inputResolution.size
                    )
                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                targetSize,
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER
                            )
                        )
                        .build()

                    val imageAnalysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()

                    imageAnalysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            val activeState = runState
                            val cfg = currentConfig
                            val effectiveSkip = performanceGovernor.effectiveFrameSkip(
                                userConfiguredSkip = cfg.frameSkipInterval,
                                smoothedInferenceMs = lastSmoothedInferenceMs
                            )
                            val skipMod = (effectiveSkip + 1).coerceAtLeast(1)
                            val frameIdx = frameCounter.getAndIncrement()

                            if (activeState == DetectionRunState.PAUSED) {
                                return@setAnalyzer
                            }

                            if (skipMod > 1 && frameIdx % skipMod != 0) {
                                telemetry.onFrameSkipped()
                                return@setAnalyzer
                            }

                            val engineStatus = engineManager.status.value
                            val targetInputSize = if (engineStatus.isReady) {
                                engineStatus.resolvedInputSize
                            } else {
                                cfg.inputResolution.size
                            }

                            val isDetecting = activeState == DetectionRunState.RUNNING && engineStatus.isReady
                            val keepUpright = isDetecting && cfg.enableMalaysiaPlateDetection

                            val preprocessed = preprocessor.preprocess(
                                imageProxy = imageProxy,
                                targetSize = targetInputSize,
                                mirrorHorizontal = cfg.lens == CameraLensOption.FRONT,
                                keepUprightForOcr = keepUpright
                            )

                            val letterbox = LetterboxInfo(
                                inputSize = targetInputSize,
                                sourceWidth = preprocessed.sourceWidth,
                                sourceHeight = preprocessed.sourceHeight,
                                scale = preprocessed.scale,
                                padX = preprocessed.padX,
                                padY = preprocessed.padY
                            )

                            val inferenceOut = try {
                                if (isDetecting) {
                                    engineManager.detectSafe(
                                        bitmap = preprocessed.inputBitmap,
                                        letterbox = letterbox,
                                        confidenceThreshold = cfg.confidenceThreshold,
                                        iouThreshold = cfg.iouThreshold
                                    )
                                } else {
                                    null
                                }
                            } catch (t: Throwable) {
                                preprocessed.uprightBitmap?.recycle()
                                throw t
                            }

                            val timestampMs = System.currentTimeMillis()
                            val rawTracked = if (inferenceOut != null) {
                                trackerProvider().update(inferenceOut.detections, timestampMs)
                            } else {
                                emptyList()
                            }

                            val tracked = try {
                                val ocrBitmap = preprocessed.uprightBitmap
                                if (keepUpright && ocrBitmap != null && rawTracked.isNotEmpty()) {
                                    plateRecognizer.enrichTrackedVehicles(
                                        sourceBitmap = ocrBitmap,
                                        trackedObjects = rawTracked,
                                        forceImmediate = false
                                    )
                                } else {
                                    rawTracked
                                }
                            } finally {
                                preprocessed.uprightBitmap?.recycle()
                            }

                            if (tracked.isNotEmpty()) {
                                lineCounter.update(tracked, timestampMs)
                            }

                            val snap = telemetry.recordFrame(
                                preprocessMs = preprocessed.preprocessTimeMs + (inferenceOut?.preprocessTimeMs ?: 0f),
                                inferenceMs = inferenceOut?.inferenceTimeMs ?: 0f
                            )
                            lastSmoothedInferenceMs = snap.inferenceMs

                            val activeModelLabel = engineStatus.activeSpec?.variant?.code?.uppercase()
                                ?: engineManager.currentDetector.modelSpec.variant.code.uppercase()

                            val frameResult = FrameDetectionResult(
                                frameTimestampMs = timestampMs,
                                sourceWidth = preprocessed.sourceWidth,
                                sourceHeight = preprocessed.sourceHeight,
                                rotationDegrees = preprocessed.rotationDegrees,
                                modelName = activeModelLabel,
                                inputResolution = targetInputSize,
                                inferenceTimeMs = snap.inferenceMs,
                                preprocessTimeMs = snap.preprocessMs,
                                postprocessTimeMs = inferenceOut?.postprocessTimeMs ?: 0f,
                                fps = snap.fps,
                                trackedObjects = tracked,
                                isDetectorActive = isDetecting
                            )
                            if (isDetecting && tracked.isNotEmpty()) {
                                sessionRecorder.recordFrame(frameResult, cfg.enableGpsTagging)
                            }
                            onFrameResult(frameResult)
                        } catch (t: Throwable) {
                            onCameraError("Frame processing error: ${t.localizedMessage}")
                        } finally {
                            imageProxy.close()
                        }
                    }

                    val selector = when (config.lens) {
                        CameraLensOption.REAR -> CameraSelector.DEFAULT_BACK_CAMERA
                        CameraLensOption.FRONT -> CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    val recorder = Recorder.Builder()
                        .setQualitySelector(QualitySelector.from(Quality.HD))
                        .build()
                    val vCapture = VideoCapture.withOutput(recorder)
                    videoCapture = vCapture

                    provider.unbindAll()
                    boundCamera = if (config.mode == CameraOperatingMode.VIDEO_RECORDING_AND_DETECTION) {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageAnalysis,
                            vCapture
                        )
                    } else {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imageAnalysis
                        )
                    }
                } catch (e: Exception) {
                    onCameraError("Camera initialization failed: ${e.localizedMessage}")
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun setZoomRatio(ratio: Float) {
        boundCamera?.cameraControl?.setZoomRatio(ratio)
    }

    fun toggleTorch(enabled: Boolean) {
        boundCamera?.cameraControl?.enableTorch(enabled)
    }

    fun startVideoRecording(): String? {
        val vc = videoCapture ?: return null
        stopVideoRecording()
        val dir = File(context.filesDir, "recordings").apply { mkdirs() }
        val file = File(dir, "road_${System.currentTimeMillis()}.mp4")
        val options = FileOutputOptions.Builder(file).build()
        activeRecording = vc.output
            .prepareRecording(context, options)
            .start(ContextCompat.getMainExecutor(context)) { event ->
                if (event is VideoRecordEvent.Finalize && event.hasError()) {
                    onCameraError("Video recording ended with error code ${event.error}")
                }
            }
        return file.name
    }

    fun stopVideoRecording() {
        runCatching { activeRecording?.stop() }
        activeRecording = null
    }

    fun release() {
        stopVideoRecording()
        cameraProvider?.unbindAll()
        preprocessor.release()
        analysisExecutor.shutdown()
    }
}
