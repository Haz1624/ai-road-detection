package com.airoaddetector.data.repository

import android.content.Context
import android.net.Uri
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.LabelScheme
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.domain.model.QuantizationType
import com.airoaddetector.domain.model.YoloModelSpec
import com.airoaddetector.domain.repository.ModelRegistryRepository
import com.airoaddetector.engine.inference.ModelCompatibilityChecker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Manages the catalog of YOLO11 (n/s/m/l/x) and YOLOv8 (n/s/m/l/x) exported models
 * across TFLite (FP16/INT8) and ONNX Runtime Mobile, plus user-imported models stored
 * in app-private local storage (`filesDir/imported_models`).
 */
class ModelRegistryRepositoryImpl(
    private val context: Context,
    private val compatibilityChecker: ModelCompatibilityChecker
) : ModelRegistryRepository {

    private val importedDir: File by lazy {
        File(context.filesDir, "imported_models").apply { mkdirs() }
    }

    private val importedModels = mutableListOf<YoloModelSpec>()

    private val defaultCatalog: List<YoloModelSpec> = buildList {
        ModelVariant.entries.forEach { variant ->
            add(
                YoloModelSpec(
                    id = "${variant.code}_tflite_fp32",
                    variant = variant,
                    runtime = InferenceRuntime.TFLITE,
                    quantization = QuantizationType.FP32,
                    assetOrFilePath = "models/${variant.code}_float32.tflite",
                    isAsset = true,
                    defaultInputSize = 640
                )
            )
            add(
                YoloModelSpec(
                    id = "${variant.code}_tflite_fp16",
                    variant = variant,
                    runtime = InferenceRuntime.TFLITE,
                    quantization = QuantizationType.FP16,
                    assetOrFilePath = "models/${variant.code}_float16.tflite",
                    isAsset = true,
                    defaultInputSize = 640
                )
            )
            add(
                YoloModelSpec(
                    id = "${variant.code}_tflite_int8",
                    variant = variant,
                    runtime = InferenceRuntime.TFLITE,
                    quantization = QuantizationType.INT8,
                    assetOrFilePath = "models/${variant.code}_int8.tflite",
                    isAsset = true,
                    defaultInputSize = 640
                )
            )
            add(
                YoloModelSpec(
                    id = "${variant.code}_onnx_fp32",
                    variant = variant,
                    runtime = InferenceRuntime.ONNX_RUNTIME,
                    quantization = QuantizationType.FP32,
                    assetOrFilePath = "models/${variant.code}.onnx",
                    isAsset = true,
                    defaultInputSize = 640
                )
            )
            add(
                YoloModelSpec(
                    id = "${variant.code}_onnx_int8",
                    variant = variant,
                    runtime = InferenceRuntime.ONNX_RUNTIME,
                    quantization = QuantizationType.INT8,
                    assetOrFilePath = "models/${variant.code}_int8.onnx",
                    isAsset = true,
                    defaultInputSize = 640
                )
            )
        }
    }

    private val _availableModels = MutableStateFlow(defaultCatalog)
    override val availableModels: StateFlow<List<YoloModelSpec>> = _availableModels.asStateFlow()

    private val _activeModel = MutableStateFlow(defaultCatalog.first())
    override val activeModel: StateFlow<YoloModelSpec> = _activeModel.asStateFlow()

    init {
        refreshModelAvailability()
    }

    override fun refreshModelAvailability() {
        val combined = importedModels + defaultCatalog
        val checked = combined.map { spec ->
            val result = compatibilityChecker.checkModelFile(spec)
            val sizeBytes = if (!spec.isAsset) File(spec.assetOrFilePath).length() else 0L
            spec.copy(isAvailableOnDevice = result.isCompatible, fileSizeBytes = sizeBytes)
        }
        _availableModels.value = checked
        val currentId = _activeModel.value.id
        val currentUpdated = checked.firstOrNull { it.id == currentId && it.isAvailableOnDevice }
        _activeModel.value = currentUpdated
            ?: checked.firstOrNull { it.isAvailableOnDevice }
            ?: checked.first()
    }

    override fun selectModel(modelId: String): ModelCompatibilityResult {
        val target = _availableModels.value.firstOrNull { it.id == modelId }
            ?: return ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "Unknown model ID: $modelId"
            )
        _activeModel.value = target
        return compatibilityChecker.checkModelFile(target)
    }

    override fun switchToCounterpartFamily(): YoloModelSpec {
        val current = _activeModel.value
        val counterpartVariant = when (current.variant) {
            ModelVariant.YOLO11N -> ModelVariant.YOLOV8N
            ModelVariant.YOLO11S -> ModelVariant.YOLOV8S
            ModelVariant.YOLO11M -> ModelVariant.YOLOV8M
            ModelVariant.YOLO11L -> ModelVariant.YOLOV8L
            ModelVariant.YOLO11X -> ModelVariant.YOLOV8X
            ModelVariant.YOLOV8N -> ModelVariant.YOLO11N
            ModelVariant.YOLOV8S -> ModelVariant.YOLO11S
            ModelVariant.YOLOV8M -> ModelVariant.YOLO11M
            ModelVariant.YOLOV8L -> ModelVariant.YOLO11L
            ModelVariant.YOLOV8X -> ModelVariant.YOLO11X
        }
        val match = _availableModels.value.firstOrNull {
            it.variant == counterpartVariant &&
                it.runtime == current.runtime &&
                it.quantization == current.quantization
        } ?: _availableModels.value.firstOrNull {
            it.variant == counterpartVariant
        } ?: current

        _activeModel.value = match
        return match
    }

    override fun importModelFromUri(
        uri: Uri,
        displayFilename: String,
        variant: ModelVariant,
        labelScheme: LabelScheme
    ): Result<YoloModelSpec> = runCatching {
        val safeName = displayFilename.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        require(!safeName.endsWith(".pt", ignoreCase = true)) {
            "Raw PyTorch (.pt) files cannot run on Android. Export to .tflite or .onnx using scripts/export_yolo_models.py."
        }

        val runtime = when {
            safeName.endsWith(".tflite", ignoreCase = true) -> InferenceRuntime.TFLITE
            safeName.endsWith(".onnx", ignoreCase = true) ||
                safeName.endsWith(".ort", ignoreCase = true) -> InferenceRuntime.ONNX_RUNTIME
            else -> error("Unsupported file format '$safeName'. Expected .tflite, .onnx, or .ort.")
        }

        val quantization = when {
            safeName.contains("int8", ignoreCase = true) -> QuantizationType.INT8
            safeName.contains("fp16", ignoreCase = true) ||
                safeName.contains("float16", ignoreCase = true) -> QuantizationType.FP16
            else -> QuantizationType.FP32
        }

        val destFile = File(importedDir, safeName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            destFile.outputStream().use { output -> input.copyTo(output) }
        } ?: error("Unable to open selected file stream.")

        val spec = YoloModelSpec(
            id = "imported_${safeName}_${System.currentTimeMillis()}",
            variant = variant,
            runtime = runtime,
            quantization = quantization,
            assetOrFilePath = destFile.absolutePath,
            isAsset = false,
            defaultInputSize = 640,
            labelScheme = labelScheme,
            isAvailableOnDevice = true,
            fileSizeBytes = destFile.length()
        )
        importedModels.add(0, spec)
        refreshModelAvailability()
        _activeModel.value = spec
        spec
    }
}
