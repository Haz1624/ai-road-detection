package com.airoaddetector.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class ModelFamily(val displayName: String) {
    YOLO11("YOLO11"),
    YOLOV8("YOLOv8")
}

@Serializable
enum class ModelVariant(
    val family: ModelFamily,
    val code: String,
    val displayName: String,
    val approxParamsMillions: Float
) {
    YOLO11N(ModelFamily.YOLO11, "yolo11n", "YOLO11n (Nano)", 2.6f),
    YOLO11S(ModelFamily.YOLO11, "yolo11s", "YOLO11s (Small)", 9.4f),
    YOLO11M(ModelFamily.YOLO11, "yolo11m", "YOLO11m (Medium)", 20.1f),
    YOLO11L(ModelFamily.YOLO11, "yolo11l", "YOLO11l (Large)", 25.3f),
    YOLO11X(ModelFamily.YOLO11, "yolo11x", "YOLO11x (Extra Large)", 56.9f),

    YOLOV8N(ModelFamily.YOLOV8, "yolov8n", "YOLOv8n (Nano)", 3.2f),
    YOLOV8S(ModelFamily.YOLOV8, "yolov8s", "YOLOv8s (Small)", 11.2f),
    YOLOV8M(ModelFamily.YOLOV8, "yolov8m", "YOLOv8m (Medium)", 25.9f),
    YOLOV8L(ModelFamily.YOLOV8, "yolov8l", "YOLOv8l (Large)", 43.7f),
    YOLOV8X(ModelFamily.YOLOV8, "yolov8x", "YOLOv8x (Extra Large)", 68.2f)
}

@Serializable
enum class InferenceRuntime(val displayName: String, val fileExtension: String) {
    TFLITE("TensorFlow Lite", "tflite"),
    ONNX_RUNTIME("ONNX Runtime Mobile", "onnx")
}

@Serializable
enum class QuantizationType(val displayName: String, val suffix: String) {
    FP32("FP32", "float32"),
    FP16("FP16", "float16"),
    INT8("INT8 Quantized", "int8")
}

@Serializable
enum class HardwareDelegate(val displayName: String) {
    CPU("CPU (XNNPACK)"),
    GPU("GPU Delegate"),
    NNAPI("Android NNAPI")
}

@Serializable
enum class LabelScheme(val displayName: String) {
    COCO_80("Pretrained COCO-80 (Mapped to Road Taxonomy)"),
    CUSTOM_ROAD_64("Custom Road Taxonomy (64 Classes)")
}

/**
 * Full specification of an exported YOLO11 or YOLOv8 deployment model.
 */
@Serializable
data class YoloModelSpec(
    val id: String,
    val variant: ModelVariant,
    val runtime: InferenceRuntime,
    val quantization: QuantizationType,
    val assetOrFilePath: String,
    val isAsset: Boolean = true,
    val defaultInputSize: Int = 640,
    val labelScheme: LabelScheme = LabelScheme.COCO_80,
    val isAvailableOnDevice: Boolean = false,
    val fileSizeBytes: Long = 0L
) {
    val displayTitle: String
        get() = "${variant.code.uppercase()} • ${quantization.displayName} (${runtime.displayName})"
}

data class ModelCompatibilityResult(
    val isCompatible: Boolean,
    val detectedInputShape: IntArray?,
    val detectedOutputShape: IntArray?,
    val isQuantizedInput: Boolean,
    val message: String
)
