package com.airoaddetector.engine.inference

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import android.graphics.Bitmap
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.domain.model.QuantizationType
import com.airoaddetector.domain.model.YoloModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer

/**
 * Production YOLO11 ONNX Runtime Mobile inference engine supporting:
 * - YOLO11n, YOLO11s, YOLO11m, YOLO11l, YOLO11x exported .onnx / .ort models
 * - NCHW [1, 3, H, W] float32 input normalization with reusable FloatBuffer
 * - Optional Android NNAPI execution provider with automatic CPU fallback
 */
class Yolo11OnnxDetector(
    private val context: Context,
    private val labelRegistry: LabelRegistry
) : ObjectDetector {

    private val postProcessor = YoloPostProcessor(labelRegistry)

    private var ortEnv: OrtEnvironment? = null
    private var ortSession: OrtSession? = null
    private var inputName: String = "images"

    private var pixelBuffer: IntArray = IntArray(0)
    private var inputFloatArray: FloatArray = FloatArray(0)

    override var modelSpec: YoloModelSpec = YoloModelSpec(
        id = "yolo11n_onnx_fp32",
        variant = ModelVariant.YOLO11N,
        runtime = InferenceRuntime.ONNX_RUNTIME,
        quantization = QuantizationType.FP32,
        assetOrFilePath = "models/yolo11n.onnx"
    )
        private set

    override var activeDelegate: HardwareDelegate = HardwareDelegate.CPU
        private set

    override var inputResolution: Int = 640
        private set

    @Volatile
    override var isLoaded: Boolean = false
        private set

    override suspend fun initialize(
        spec: YoloModelSpec,
        inputResolution: Int,
        delegate: HardwareDelegate
    ): ModelCompatibilityResult = withContext(Dispatchers.IO) {
        close()
        this@Yolo11OnnxDetector.modelSpec = spec

        val modelBytes = runCatching {
            if (spec.isAsset) {
                context.assets.open(spec.assetOrFilePath).use { it.readBytes() }
            } else {
                File(spec.assetOrFilePath).readBytes()
            }
        }.getOrElse { err ->
            return@withContext ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "Failed to read ONNX model '${spec.assetOrFilePath}': ${err.localizedMessage}"
            )
        }

        val env = OrtEnvironment.getEnvironment()
        ortEnv = env

        val (session, resolvedDelegate, note) = createSessionWithFallback(env, modelBytes, delegate)
        if (session == null) {
            return@withContext ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "ONNX Runtime initialization failed: $note"
            )
        }

        ortSession = session
        activeDelegate = resolvedDelegate
        inputName = session.inputNames.firstOrNull() ?: "images"

        val inputInfo = session.inputInfo[inputName]?.info as? TensorInfo
        val outputName = session.outputNames.firstOrNull()
        val outputInfo = outputName?.let { session.outputInfo[it]?.info as? TensorInfo }

        val inShape = inputInfo?.shape?.map { it.toInt() }?.toIntArray()
        val outShape = outputInfo?.shape?.map { it.toInt() }?.toIntArray()

        // If ONNX model has static H/W (e.g. [1, 3, 640, 640]), honor it; if dynamic (-1), use requested resolution
        val staticH = inShape?.getOrNull(2) ?: -1
        val resolvedSize = if (staticH > 0) staticH else inputResolution
        this@Yolo11OnnxDetector.inputResolution = resolvedSize

        pixelBuffer = IntArray(resolvedSize * resolvedSize)
        inputFloatArray = FloatArray(3 * resolvedSize * resolvedSize)
        isLoaded = true

        ModelCompatibilityResult(
            isCompatible = true,
            detectedInputShape = inShape,
            detectedOutputShape = outShape,
            isQuantizedInput = false,
            message = "YOLO11 ONNX loaded (${resolvedSize}×${resolvedSize}, ${resolvedDelegate.displayName}). $note".trim()
        )
    }

    override fun detect(
        bitmap: Bitmap,
        letterbox: LetterboxInfo,
        confidenceThreshold: Float,
        iouThreshold: Float
    ): InferenceOutput {
        val env = ortEnv
        val session = ortSession
        if (!isLoaded || env == null || session == null) {
            return InferenceOutput(emptyList(), 0f, 0f, 0f)
        }

        val prepStartNs = System.nanoTime()
        val resizedBitmap = if (bitmap.width != inputResolution || bitmap.height != inputResolution) {
            Bitmap.createScaledBitmap(bitmap, inputResolution, inputResolution, true)
        } else {
            bitmap
        }
        fillNchwFloatArray(resizedBitmap, inputFloatArray)
        if (resizedBitmap !== bitmap) {
            resizedBitmap.recycle()
        }
        val prepMs = (System.nanoTime() - prepStartNs) / 1_000_000f

        val shape = longArrayOf(1L, 3L, inputResolution.toLong(), inputResolution.toLong())
        val infStartNs = System.nanoTime()
        val detections = OnnxTensor.createTensor(env, FloatBuffer.wrap(inputFloatArray), shape).use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { results ->
                val infMs = (System.nanoTime() - infStartNs) / 1_000_000f
                val postStartNs = System.nanoTime()

                val outputTensor = results[0] as OnnxTensor
                val outShape = outputTensor.info.shape
                val dim1 = outShape.getOrNull(1)?.toInt() ?: 0
                val dim2 = outShape.getOrNull(2)?.toInt() ?: 0

                val flatOutput = FloatArray(dim1 * dim2)
                val fb = outputTensor.floatBuffer
                fb.rewind()
                fb.get(flatOutput)

                val effectiveLetterbox = if (letterbox.inputSize != inputResolution) {
                    val ratio = inputResolution.toFloat() / letterbox.inputSize.toFloat()
                    letterbox.copy(
                        inputSize = inputResolution,
                        scale = letterbox.scale * ratio,
                        padX = letterbox.padX * ratio,
                        padY = letterbox.padY * ratio
                    )
                } else {
                    letterbox
                }

                val decoded = postProcessor.decode(
                    output = flatOutput,
                    dim1 = dim1,
                    dim2 = dim2,
                    letterbox = effectiveLetterbox,
                    labelScheme = modelSpec.labelScheme,
                    confidenceThreshold = confidenceThreshold,
                    iouThreshold = iouThreshold
                )
                val postMs = (System.nanoTime() - postStartNs) / 1_000_000f
                return InferenceOutput(
                    detections = decoded,
                    preprocessTimeMs = prepMs,
                    inferenceTimeMs = infMs,
                    postprocessTimeMs = postMs
                )
            }
        }
        @Suppress("UNREACHABLE_CODE")
        return detections
    }

    /**
     * Packs ARGB bitmap into NCHW [1, 3, H, W] float32 normalized to [0f, 1f].
     */
    private fun fillNchwFloatArray(bitmap: Bitmap, dst: FloatArray) {
        val w = bitmap.width
        val h = bitmap.height
        val planeSize = w * h
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)
        for (i in 0 until planeSize) {
            val px = pixelBuffer[i]
            dst[i] = ((px shr 16) and 0xFF) / 255f
            dst[planeSize + i] = ((px shr 8) and 0xFF) / 255f
            dst[2 * planeSize + i] = (px and 0xFF) / 255f
        }
    }

    private fun createSessionWithFallback(
        env: OrtEnvironment,
        bytes: ByteArray,
        preferred: HardwareDelegate
    ): Triple<OrtSession?, HardwareDelegate, String> {
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        if (preferred == HardwareDelegate.NNAPI) {
            val nnapiAttempt = runCatching {
                val opts = OrtSession.SessionOptions().apply {
                    setIntraOpNumThreads(threads)
                    addNnapi()
                }
                env.createSession(bytes, opts)
            }
            if (nnapiAttempt.isSuccess) {
                return Triple(nnapiAttempt.getOrNull(), HardwareDelegate.NNAPI, "")
            }
        }

        val cpuAttempt = runCatching {
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(threads)
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            env.createSession(bytes, opts)
        }
        val note = if (preferred != HardwareDelegate.CPU) {
            "ONNX Runtime running on CPU ($threads threads)."
        } else {
            ""
        }
        return Triple(
            cpuAttempt.getOrNull(),
            HardwareDelegate.CPU,
            cpuAttempt.exceptionOrNull()?.localizedMessage ?: note
        )
    }

    override fun close() {
        isLoaded = false
        runCatching { ortSession?.close() }
        ortSession = null
    }
}
