package com.airoaddetector.engine.inference

import android.content.Context
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.YoloModelSpec
import java.io.File

/**
 * Validates exported YOLO11 / YOLOv8 model files (.tflite or .onnx) before inference initialization.
 * Rejects raw PyTorch .pt checkpoints with clear export guidance.
 */
class ModelCompatibilityChecker(private val context: Context) {

    fun checkModelFile(spec: YoloModelSpec): ModelCompatibilityResult {
        val path = spec.assetOrFilePath
        if (path.endsWith(".pt", ignoreCase = true)) {
            return ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "Raw PyTorch (.pt) models cannot run directly on Android. Export to .tflite or .onnx using scripts/export_yolo_models.py."
            )
        }

        val exists = if (spec.isAsset) {
            runCatching {
                context.assets.openFd(path).close()
                true
            }.getOrElse {
                runCatching {
                    context.assets.open(path).close()
                    true
                }.getOrDefault(false)
            }
        } else {
            File(path).exists() && File(path).length() > 0L
        }

        if (!exists) {
            return ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "Model binary not found at '$path'. Export with Ultralytics and place in assets/models/ or import via Model Selection."
            )
        }

        val expectedExt = spec.runtime.fileExtension
        if (!path.endsWith(".$expectedExt", ignoreCase = true) &&
            !(spec.runtime == InferenceRuntime.ONNX_RUNTIME && path.endsWith(".ort", ignoreCase = true))
        ) {
            return ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "File extension does not match selected runtime (${spec.runtime.displayName} expects .$expectedExt)."
            )
        }

        return ModelCompatibilityResult(
            isCompatible = true,
            detectedInputShape = intArrayOf(1, spec.defaultInputSize, spec.defaultInputSize, 3),
            detectedOutputShape = null, // Populated during TFLite/ONNX interpreter inspection in Phase 2/3
            isQuantizedInput = spec.quantization.name == "INT8",
            message = "Model binary verified and ready for ${spec.runtime.displayName}."
        )
    }
}
