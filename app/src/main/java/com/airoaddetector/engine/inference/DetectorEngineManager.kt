package com.airoaddetector.engine.inference

import android.content.Context
import android.graphics.Bitmap
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.ModelFamily
import com.airoaddetector.domain.model.YoloModelSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

data class EngineStatus(
    val activeSpec: YoloModelSpec? = null,
    val activeDelegate: HardwareDelegate = HardwareDelegate.CPU,
    val resolvedInputSize: Int = 640,
    val isReady: Boolean = false,
    val isLoading: Boolean = false,
    val statusMessage: String = "Select an exported YOLO11 model (.tflite or .onnx) to begin inference."
)

/**
 * Thread-safe coordinator that owns the active [ObjectDetector] instance.
 *
 * Uses a [ReentrantReadWriteLock] so CameraX frame threads can run [detectSafe] concurrently
 * without risking use-after-close when the researcher switches models, resolutions, or delegates.
 */
class DetectorEngineManager(
    private val context: Context,
    private val labelRegistry: LabelRegistry,
    private val compatibilityChecker: ModelCompatibilityChecker
) {
    private val lock = ReentrantReadWriteLock()
    private var activeDetector: ObjectDetector = Phase1PassThroughDetector()

    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    val currentDetector: ObjectDetector
        get() = lock.read { activeDetector }

    suspend fun loadModel(
        spec: YoloModelSpec,
        requestedInputSize: Int,
        delegate: HardwareDelegate
    ): ModelCompatibilityResult {
        // Avoid closing and reloading if this exact model + delegate is already loaded and ready
        val current = _status.value
        if (current.isReady &&
            current.activeSpec?.id == spec.id &&
            current.activeDelegate == delegate &&
            (current.resolvedInputSize == requestedInputSize || spec.runtime == InferenceRuntime.ONNX_RUNTIME)
        ) {
            return ModelCompatibilityResult(
                isCompatible = true,
                detectedInputShape = intArrayOf(1, 3, current.resolvedInputSize, current.resolvedInputSize),
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = current.statusMessage
            )
        }

        _status.value = _status.value.copy(
            isLoading = true,
            statusMessage = "Loading ${spec.variant.displayName} (${spec.runtime.displayName})..."
        )

        // Pre-flight binary & format check (blocks raw .pt or missing files)
        val preflight = compatibilityChecker.checkModelFile(spec)
        if (!preflight.isCompatible) {
            _status.value = EngineStatus(
                activeSpec = spec,
                activeDelegate = delegate,
                resolvedInputSize = requestedInputSize,
                isReady = false,
                isLoading = false,
                statusMessage = preflight.message
            )
            return preflight
        }

        val nextDetector: ObjectDetector = when (spec.variant.family) {
            ModelFamily.YOLO11 -> when (spec.runtime) {
                InferenceRuntime.TFLITE -> Yolo11TfliteDetector(context, labelRegistry)
                InferenceRuntime.ONNX_RUNTIME -> Yolo11OnnxDetector(context, labelRegistry)
            }
            ModelFamily.YOLOV8 -> when (spec.runtime) {
                InferenceRuntime.TFLITE -> Yolov8TfliteDetector(context, labelRegistry)
                InferenceRuntime.ONNX_RUNTIME -> Yolov8OnnxDetector(context, labelRegistry)
            }
        }

        val initResult = nextDetector.initialize(
            spec = spec,
            inputResolution = requestedInputSize,
            delegate = delegate
        )

        if (!initResult.isCompatible) {
            nextDetector.close()
            _status.value = EngineStatus(
                activeSpec = spec,
                activeDelegate = delegate,
                resolvedInputSize = requestedInputSize,
                isReady = false,
                isLoading = false,
                statusMessage = initResult.message
            )
            return initResult
        }

        val previous = lock.write {
            val old = activeDetector
            activeDetector = nextDetector
            old
        }
        runCatching { previous.close() }

        _status.value = EngineStatus(
            activeSpec = spec,
            activeDelegate = nextDetector.activeDelegate,
            resolvedInputSize = nextDetector.inputResolution,
            isReady = true,
            isLoading = false,
            statusMessage = initResult.message
        )
        return initResult
    }

    fun detectSafe(
        bitmap: Bitmap,
        letterbox: LetterboxInfo,
        confidenceThreshold: Float,
        iouThreshold: Float
    ): InferenceOutput? = lock.read {
        val det = activeDetector
        if (!det.isLoaded || det is Phase1PassThroughDetector) {
            return null
        }
        det.detect(bitmap, letterbox, confidenceThreshold, iouThreshold)
    }

    fun close() {
        lock.write {
            runCatching { activeDetector.close() }
            activeDetector = Phase1PassThroughDetector()
        }
    }
}
