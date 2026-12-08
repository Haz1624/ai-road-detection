package com.airoaddetector.engine.inference

import android.graphics.Bitmap
import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.YoloModelSpec

/**
 * Geometry metadata produced by [com.airoaddetector.camera.FramePreprocessor] so YOLO
 * post-processing can un-pad letterboxed boxes accurately back to normalized [0, 1]
 * source frame coordinates.
 */
data class LetterboxInfo(
    val inputSize: Int,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val scale: Float,
    val padX: Float,
    val padY: Float
)

/**
 * Modular, UI-independent AI detection engine contract.
 *
 * Implementations:
 * - Phase 1: [Phase1PassThroughDetector]
 * - Phase 2: [Yolo11TfliteDetector] & [Yolo11OnnxDetector]
 * - Phase 3: Yolov8TfliteDetector & Yolov8OnnxDetector
 */
interface ObjectDetector : AutoCloseable {
    val modelSpec: YoloModelSpec
    val activeDelegate: HardwareDelegate
    val inputResolution: Int
    val isLoaded: Boolean

    suspend fun initialize(
        spec: YoloModelSpec,
        inputResolution: Int,
        delegate: HardwareDelegate
    ): ModelCompatibilityResult

    fun detect(
        bitmap: Bitmap,
        letterbox: LetterboxInfo,
        confidenceThreshold: Float,
        iouThreshold: Float
    ): InferenceOutput

    override fun close()
}

data class InferenceOutput(
    val detections: List<Detection>,
    val preprocessTimeMs: Float,
    val inferenceTimeMs: Float,
    val postprocessTimeMs: Float
)
