package com.airoaddetector.engine.inference

import android.graphics.Bitmap
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.domain.model.QuantizationType
import com.airoaddetector.domain.model.YoloModelSpec

/**
 * Phase 1 pass-through detector used while verifying CameraX preview, orientation correction,
 * frame preprocessing, and live telemetry HUD before Phase 2 (YOLO11) and Phase 3 (YOLOv8)
 * inference engines are wired in.
 *
 * Returns zero fabricated detections — strictly honors real device telemetry.
 */
class Phase1PassThroughDetector : ObjectDetector {

    override var modelSpec: YoloModelSpec = YoloModelSpec(
        id = "phase1_camera_pipeline",
        variant = ModelVariant.YOLO11N,
        runtime = InferenceRuntime.TFLITE,
        quantization = QuantizationType.FP16,
        assetOrFilePath = "models/yolo11n_float16.tflite",
        isAsset = true,
        defaultInputSize = 640,
        isAvailableOnDevice = false
    )
        private set

    override var activeDelegate: HardwareDelegate = HardwareDelegate.CPU
        private set

    override var inputResolution: Int = 640
        private set

    override var isLoaded: Boolean = true
        private set

    override suspend fun initialize(
        spec: YoloModelSpec,
        inputResolution: Int,
        delegate: HardwareDelegate
    ): ModelCompatibilityResult {
        this.modelSpec = spec
        this.inputResolution = inputResolution
        this.activeDelegate = delegate
        this.isLoaded = true
        return ModelCompatibilityResult(
            isCompatible = true,
            detectedInputShape = intArrayOf(1, inputResolution, inputResolution, 3),
            detectedOutputShape = null,
            isQuantizedInput = spec.quantization == QuantizationType.INT8,
            message = "Phase 1 pipeline active (camera & preprocessing verified; attach YOLO11/YOLOv8 engine in Phase 2/3)."
        )
    }

    override fun detect(
        bitmap: Bitmap,
        letterbox: LetterboxInfo,
        confidenceThreshold: Float,
        iouThreshold: Float
    ): InferenceOutput {
        val startNs = System.nanoTime()
        // No-op inference in Phase 1; returns empty detection list without fabricating results.
        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f
        return InferenceOutput(
            detections = emptyList(),
            preprocessTimeMs = 0f,
            inferenceTimeMs = elapsedMs,
            postprocessTimeMs = 0f
        )
    }

    override fun close() {
        isLoaded = false
    }
}
