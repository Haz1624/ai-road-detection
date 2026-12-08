package com.airoaddetector.engine.inference

import android.content.Context
import android.graphics.Bitmap
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.ModelFamily
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.domain.model.QuantizationType
import com.airoaddetector.domain.model.YoloModelSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.CompatibilityList
import org.tensorflow.lite.gpu.GpuDelegate
import org.tensorflow.lite.nnapi.NnApiDelegate
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.roundToInt

/**
 * Production YOLOv8 TensorFlow Lite inference engine supporting:
 * - YOLOv8n, YOLOv8s, YOLOv8m, YOLOv8l, YOLOv8x exported .tflite binaries
 * - FP32, FP16, and INT8/UINT8 quantized models
 * - GPU Delegate, Android NNAPI Delegate, and CPU XNNPACK with safe automatic fallback
 * - Both raw anchor-free [1, 4+C, N] / [1, N, 4+C] and fused-NMS [1, maxDet, 6] outputs
 */
class Yolov8TfliteDetector(
    private val context: Context,
    private val labelRegistry: LabelRegistry
) : ObjectDetector {

    private val postProcessor = YoloPostProcessor(labelRegistry)

    private var interpreter: Interpreter? = null
    private var gpuDelegate: GpuDelegate? = null
    private var nnApiDelegate: NnApiDelegate? = null

    private var inputDataType: DataType = DataType.FLOAT32
    private var outputDataType: DataType = DataType.FLOAT32
    private var inputScale: Float = 1f
    private var inputZeroPoint: Int = 0
    private var outputScale: Float = 1f
    private var outputZeroPoint: Int = 0

    private var outputDim1: Int = 0
    private var outputDim2: Int = 0

    private var pixelBuffer: IntArray = IntArray(0)
    private var inputByteBuffer: ByteBuffer? = null
    private var outputByteBuffer: ByteBuffer? = null
    private var outputFloatArray: FloatArray = FloatArray(0)

    override var modelSpec: YoloModelSpec = YoloModelSpec(
        id = "yolov8n_tflite_fp16",
        variant = ModelVariant.YOLOV8N,
        runtime = InferenceRuntime.TFLITE,
        quantization = QuantizationType.FP16,
        assetOrFilePath = "models/yolov8n_float16.tflite"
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
        require(spec.variant.family == ModelFamily.YOLOV8) {
            "Yolov8TfliteDetector requires a YOLOv8 model spec, got ${spec.variant.family}"
        }
        this@Yolov8TfliteDetector.modelSpec = spec

        val modelBuffer = runCatching { loadModelBuffer(spec) }.getOrElse { err ->
            return@withContext ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "Failed to load YOLOv8 TFLite model '${spec.assetOrFilePath}': ${err.localizedMessage}"
            )
        }

        val (createdInterpreter, resolvedDelegate, delegateNote) =
            createInterpreterWithFallback(modelBuffer, delegate)

        if (createdInterpreter == null) {
            return@withContext ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = null,
                detectedOutputShape = null,
                isQuantizedInput = false,
                message = "Could not initialize YOLOv8 TFLite Interpreter: $delegateNote"
            )
        }

        interpreter = createdInterpreter
        activeDelegate = resolvedDelegate

        val inTensor = createdInterpreter.getInputTensor(0)
        val outTensor = createdInterpreter.getOutputTensor(0)
        val inShape = inTensor.shape()
        val outShape = outTensor.shape()

        if (inShape.size != 4 || outShape.size != 3) {
            close()
            return@withContext ModelCompatibilityResult(
                isCompatible = false,
                detectedInputShape = inShape,
                detectedOutputShape = outShape,
                isQuantizedInput = inTensor.dataType() != DataType.FLOAT32,
                message = "Unexpected YOLOv8 tensor rank. Expected input [1,H,W,3] and output [1,4+C,N] or [1,N,6], got in=${inShape.contentToString()}, out=${outShape.contentToString()}."
            )
        }

        val modelInputH = inShape[1]
        val modelInputW = inShape[2]
        this@Yolov8TfliteDetector.inputResolution = if (modelInputH > 0) modelInputH else inputResolution

        inputDataType = inTensor.dataType()
        outputDataType = outTensor.dataType()
        inputScale = inTensor.quantizationParams().scale.takeIf { it > 0f } ?: 1f
        inputZeroPoint = inTensor.quantizationParams().zeroPoint
        outputScale = outTensor.quantizationParams().scale.takeIf { it > 0f } ?: 1f
        outputZeroPoint = outTensor.quantizationParams().zeroPoint

        outputDim1 = outShape[1]
        outputDim2 = outShape[2]

        allocateBuffers(modelInputW, modelInputH)
        isLoaded = true

        ModelCompatibilityResult(
            isCompatible = true,
            detectedInputShape = inShape,
            detectedOutputShape = outShape,
            isQuantizedInput = inputDataType != DataType.FLOAT32,
            message = "YOLOv8 TFLite loaded (${inShape[1]}×${inShape[2]}, ${inputDataType.name}, ${resolvedDelegate.displayName}). $delegateNote".trim()
        )
    }

    override fun detect(
        bitmap: Bitmap,
        letterbox: LetterboxInfo,
        confidenceThreshold: Float,
        iouThreshold: Float
    ): InferenceOutput {
        val activeInterpreter = interpreter
        val inBuf = inputByteBuffer
        val outBuf = outputByteBuffer
        if (!isLoaded || activeInterpreter == null || inBuf == null || outBuf == null) {
            return InferenceOutput(emptyList(), 0f, 0f, 0f)
        }

        val prepStartNs = System.nanoTime()
        val resizedBitmap = if (bitmap.width != inputResolution || bitmap.height != inputResolution) {
            Bitmap.createScaledBitmap(bitmap, inputResolution, inputResolution, true)
        } else {
            bitmap
        }
        fillInputBuffer(resizedBitmap, inBuf)
        if (resizedBitmap !== bitmap) {
            resizedBitmap.recycle()
        }
        val prepMs = (System.nanoTime() - prepStartNs) / 1_000_000f

        val infStartNs = System.nanoTime()
        outBuf.rewind()
        activeInterpreter.run(inBuf, outBuf)
        val infMs = (System.nanoTime() - infStartNs) / 1_000_000f

        val postStartNs = System.nanoTime()
        extractOutputFloats(outBuf, outputFloatArray)
        val effectiveLetterbox = if (letterbox.inputSize != inputResolution) {
            val scaleRatio = inputResolution.toFloat() / letterbox.inputSize.toFloat()
            letterbox.copy(
                inputSize = inputResolution,
                scale = letterbox.scale * scaleRatio,
                padX = letterbox.padX * scaleRatio,
                padY = letterbox.padY * scaleRatio
            )
        } else {
            letterbox
        }

        val detections = postProcessor.decode(
            output = outputFloatArray,
            dim1 = outputDim1,
            dim2 = outputDim2,
            letterbox = effectiveLetterbox,
            labelScheme = modelSpec.labelScheme,
            confidenceThreshold = confidenceThreshold,
            iouThreshold = iouThreshold
        )
        val postMs = (System.nanoTime() - postStartNs) / 1_000_000f

        return InferenceOutput(
            detections = detections,
            preprocessTimeMs = prepMs,
            inferenceTimeMs = infMs,
            postprocessTimeMs = postMs
        )
    }

    private fun fillInputBuffer(bitmap: Bitmap, buffer: ByteBuffer) {
        buffer.rewind()
        val w = bitmap.width
        val h = bitmap.height
        bitmap.getPixels(pixelBuffer, 0, w, 0, 0, w, h)

        when (inputDataType) {
            DataType.FLOAT32 -> {
                for (i in 0 until w * h) {
                    val px = pixelBuffer[i]
                    buffer.putFloat(((px shr 16) and 0xFF) / 255f)
                    buffer.putFloat(((px shr 8) and 0xFF) / 255f)
                    buffer.putFloat((px and 0xFF) / 255f)
                }
            }
            DataType.INT8 -> {
                val invScale = 1f / inputScale
                for (i in 0 until w * h) {
                    val px = pixelBuffer[i]
                    val r = ((((px shr 16) and 0xFF) / 255f) * invScale + inputZeroPoint).roundToInt().coerceIn(-128, 127)
                    val g = ((((px shr 8) and 0xFF) / 255f) * invScale + inputZeroPoint).roundToInt().coerceIn(-128, 127)
                    val b = (((px and 0xFF) / 255f) * invScale + inputZeroPoint).roundToInt().coerceIn(-128, 127)
                    buffer.put(r.toByte())
                    buffer.put(g.toByte())
                    buffer.put(b.toByte())
                }
            }
            DataType.UINT8 -> {
                val invScale = 1f / inputScale
                for (i in 0 until w * h) {
                    val px = pixelBuffer[i]
                    val r = ((((px shr 16) and 0xFF) / 255f) * invScale + inputZeroPoint).roundToInt().coerceIn(0, 255)
                    val g = ((((px shr 8) and 0xFF) / 255f) * invScale + inputZeroPoint).roundToInt().coerceIn(0, 255)
                    val b = (((px and 0xFF) / 255f) * invScale + inputZeroPoint).roundToInt().coerceIn(0, 255)
                    buffer.put(r.toByte())
                    buffer.put(g.toByte())
                    buffer.put(b.toByte())
                }
            }
            else -> Unit
        }
        buffer.rewind()
    }

    private fun extractOutputFloats(buffer: ByteBuffer, target: FloatArray) {
        buffer.rewind()
        when (outputDataType) {
            DataType.FLOAT32 -> buffer.asFloatBuffer().get(target)
            DataType.INT8 -> {
                for (i in target.indices) {
                    target[i] = (buffer.get().toInt() - outputZeroPoint) * outputScale
                }
            }
            DataType.UINT8 -> {
                for (i in target.indices) {
                    target[i] = ((buffer.get().toInt() and 0xFF) - outputZeroPoint) * outputScale
                }
            }
            else -> Unit
        }
    }

    private fun allocateBuffers(width: Int, height: Int) {
        pixelBuffer = IntArray(width * height)
        val inputBytesPerElement = if (inputDataType == DataType.FLOAT32) 4 else 1
        inputByteBuffer = ByteBuffer.allocateDirect(width * height * 3 * inputBytesPerElement)
            .order(ByteOrder.nativeOrder())

        val totalOutputElements = outputDim1 * outputDim2
        val outputBytesPerElement = if (outputDataType == DataType.FLOAT32) 4 else 1
        outputByteBuffer = ByteBuffer.allocateDirect(totalOutputElements * outputBytesPerElement)
            .order(ByteOrder.nativeOrder())
        outputFloatArray = FloatArray(totalOutputElements)
    }

    private fun loadModelBuffer(spec: YoloModelSpec): MappedByteBuffer {
        return if (spec.isAsset) {
            val afd = context.assets.openFd(spec.assetOrFilePath)
            FileInputStream(afd.fileDescriptor).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, afd.startOffset, afd.declaredLength)
            }
        } else {
            val file = File(spec.assetOrFilePath)
            FileInputStream(file).use { fis ->
                fis.channel.map(FileChannel.MapMode.READ_ONLY, 0L, file.length())
            }
        }
    }

    private fun createInterpreterWithFallback(
        buffer: MappedByteBuffer,
        preferred: HardwareDelegate
    ): Triple<Interpreter?, HardwareDelegate, String> {
        val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4)

        if (preferred == HardwareDelegate.GPU) {
            val compatList = CompatibilityList()
            if (compatList.isDelegateSupportedOnThisDevice) {
                val gpuResult = runCatching {
                    val delegate = GpuDelegate(compatList.bestOptionsForThisDevice)
                    gpuDelegate = delegate
                    val opts = Interpreter.Options()
                        .setNumThreads(threads)
                        .addDelegate(delegate)
                    Interpreter(buffer, opts)
                }
                if (gpuResult.isSuccess) {
                    return Triple(gpuResult.getOrNull(), HardwareDelegate.GPU, "")
                }
                gpuDelegate?.close()
                gpuDelegate = null
            }
        }

        if (preferred == HardwareDelegate.NNAPI) {
            val nnapiResult = runCatching {
                val delegate = NnApiDelegate()
                nnApiDelegate = delegate
                val opts = Interpreter.Options()
                    .setNumThreads(threads)
                    .addDelegate(delegate)
                Interpreter(buffer, opts)
            }
            if (nnapiResult.isSuccess) {
                return Triple(nnapiResult.getOrNull(), HardwareDelegate.NNAPI, "")
            }
            nnApiDelegate?.close()
            nnApiDelegate = null
        }

        val cpuResult = runCatching {
            val opts = Interpreter.Options()
                .setNumThreads(threads)
                .setUseXNNPACK(true)
            Interpreter(buffer, opts)
        }
        val fallbackNote = if (preferred != HardwareDelegate.CPU) {
            "Fell back from ${preferred.displayName} to CPU XNNPACK."
        } else {
            ""
        }
        return Triple(
            cpuResult.getOrNull(),
            HardwareDelegate.CPU,
            cpuResult.exceptionOrNull()?.localizedMessage ?: fallbackNote
        )
    }

    override fun close() {
        isLoaded = false
        runCatching { interpreter?.close() }
        interpreter = null
        runCatching { gpuDelegate?.close() }
        gpuDelegate = null
        runCatching { nnApiDelegate?.close() }
        nnApiDelegate = null
    }
}
