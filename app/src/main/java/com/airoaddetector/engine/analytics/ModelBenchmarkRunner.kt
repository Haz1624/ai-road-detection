package com.airoaddetector.engine.analytics

import android.content.Context
import android.graphics.Bitmap
import android.os.BatteryManager
import android.os.Debug
import android.os.Process
import com.airoaddetector.data.local.BenchmarkRunDao
import com.airoaddetector.data.local.BenchmarkRunEntity
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.InferenceRuntime
import com.airoaddetector.domain.model.ModelFamily
import com.airoaddetector.domain.model.YoloModelSpec
import com.airoaddetector.engine.inference.LabelRegistry
import com.airoaddetector.engine.inference.LetterboxInfo
import com.airoaddetector.engine.inference.ObjectDetector
import com.airoaddetector.engine.inference.Yolo11OnnxDetector
import com.airoaddetector.engine.inference.Yolo11TfliteDetector
import com.airoaddetector.engine.inference.Yolov8OnnxDetector
import com.airoaddetector.engine.inference.Yolov8TfliteDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

/**
 * On-device hardware benchmark profiler for comparing YOLO11 vs YOLOv8 models.
 *
 * Measures actual device FPS, average & p95 inference time, model binary size,
 * peak memory footprint, CPU utilization, and battery charge delta.
 * Precision / Recall / F1 / mAP are ONLY computed when ground-truth annotated images are provided.
 */
class ModelBenchmarkRunner(
    private val context: Context,
    private val labelRegistry: LabelRegistry,
    private val benchmarkRunDao: BenchmarkRunDao
) {
    private val evaluator = GroundTruthEvaluator()

    data class BenchmarkInputImage(
        val imageId: String,
        val bitmap: Bitmap,
        val groundTruths: List<GroundTruthBox>
    )

    suspend fun runBenchmark(
        spec: YoloModelSpec,
        inputResolution: Int,
        delegate: HardwareDelegate,
        warmupRuns: Int = 5,
        timedRuns: Int = 30,
        groundTruthImages: List<BenchmarkInputImage> = emptyList()
    ): Result<BenchmarkRunEntity> = withContext(Dispatchers.IO) {
        runCatching {
            val detector = createDetector(spec)
            try {
                val init = detector.initialize(spec, inputResolution, delegate)
                require(init.isCompatible) { init.message }

                val resolvedSize = detector.inputResolution
                val probeBitmap = Bitmap.createBitmap(resolvedSize, resolvedSize, Bitmap.Config.ARGB_8888)
                val probeLetterbox = LetterboxInfo(
                    inputSize = resolvedSize,
                    sourceWidth = resolvedSize,
                    sourceHeight = resolvedSize,
                    scale = 1f,
                    padX = 0f,
                    padY = 0f
                )

                // Warmup passes to stabilize JIT / GPU shader compilation / CPU frequency scaling
                repeat(warmupRuns) {
                    detector.detect(probeBitmap, probeLetterbox, 0.25f, 0.45f)
                }

                val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
                val startChargeUah = batteryManager
                    ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
                    ?.takeIf { it > 0 }
                val startCpuMs = Process.getElapsedCpuTime()
                val wallStartNs = System.nanoTime()

                val latenciesMs = FloatArray(timedRuns)
                var peakMemBytes = currentMemoryBytes()

                for (i in 0 until timedRuns) {
                    val out = detector.detect(probeBitmap, probeLetterbox, 0.25f, 0.45f)
                    latenciesMs[i] = out.inferenceTimeMs
                    peakMemBytes = max(peakMemBytes, currentMemoryBytes())
                }

                val wallElapsedMs = (System.nanoTime() - wallStartNs) / 1_000_000f
                val cpuDeltaMs = (Process.getElapsedCpuTime() - startCpuMs).coerceAtLeast(0L)
                val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
                val cpuPercent = if (wallElapsedMs > 0f) {
                    ((cpuDeltaMs / (wallElapsedMs * cores)) * 100f).coerceIn(0f, 100f)
                } else {
                    0f
                }

                val endChargeUah = batteryManager
                    ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
                    ?.takeIf { it > 0 }
                val batteryDrainMah = if (startChargeUah != null && endChargeUah != null) {
                    ((startChargeUah - endChargeUah).coerceAtLeast(0)) / 1000f
                } else {
                    null
                }

                probeBitmap.recycle()

                latenciesMs.sort()
                val avgInfMs = latenciesMs.average().toFloat().coerceAtLeast(0.01f)
                val p95Idx = ((timedRuns - 1) * 0.95f).toInt().coerceIn(0, timedRuns - 1)
                val p95InfMs = latenciesMs[p95Idx]
                val avgFps = 1000f / avgInfMs
                val modelSizeMb = resolveModelSizeMb(spec)
                val peakMemMb = peakMemBytes / (1024f * 1024f)

                // Optional Ground-Truth Accuracy Evaluation (strictly requires annotated samples)
                val gtMetrics: GroundTruthMetrics? = if (groundTruthImages.isNotEmpty()) {
                    val evalSamples = groundTruthImages.map { sample ->
                        val resized = Bitmap.createScaledBitmap(sample.bitmap, resolvedSize, resolvedSize, true)
                        val lb = LetterboxInfo(
                            inputSize = resolvedSize,
                            sourceWidth = sample.bitmap.width,
                            sourceHeight = sample.bitmap.height,
                            scale = resolvedSize.toFloat() / max(sample.bitmap.width, sample.bitmap.height),
                            padX = 0f,
                            padY = 0f
                        )
                        val out = detector.detect(resized, lb, 0.001f, 0.65f)
                        if (resized !== sample.bitmap) resized.recycle()
                        EvaluationSample(sample.imageId, sample.groundTruths, out.detections)
                    }
                    evaluator.evaluate(evalSamples)
                } else {
                    null
                }

                val entity = BenchmarkRunEntity(
                    timestampMs = System.currentTimeMillis(),
                    modelId = spec.id,
                    modelName = "${spec.variant.code.uppercase()} (${spec.quantization.displayName})",
                    inputResolution = resolvedSize,
                    delegate = detector.activeDelegate.displayName,
                    avgFps = avgFps,
                    avgInferenceMs = avgInfMs,
                    p95InferenceMs = p95InfMs,
                    modelSizeMb = modelSizeMb,
                    peakMemoryMb = peakMemMb,
                    cpuUsagePercent = cpuPercent,
                    batteryDrainMah = batteryDrainMah,
                    hasGroundTruth = gtMetrics != null,
                    precision = gtMetrics?.precision,
                    recall = gtMetrics?.recall,
                    f1Score = gtMetrics?.f1Score,
                    map50 = gtMetrics?.map50,
                    map50To95 = gtMetrics?.map50To95
                )

                val rowId = benchmarkRunDao.insertBenchmark(entity)
                entity.copy(benchmarkId = rowId)
            } finally {
                detector.close()
            }
        }
    }

    private fun createDetector(spec: YoloModelSpec): ObjectDetector = when (spec.variant.family) {
        ModelFamily.YOLO11 -> when (spec.runtime) {
            InferenceRuntime.TFLITE -> Yolo11TfliteDetector(context, labelRegistry)
            InferenceRuntime.ONNX_RUNTIME -> Yolo11OnnxDetector(context, labelRegistry)
        }
        ModelFamily.YOLOV8 -> when (spec.runtime) {
            InferenceRuntime.TFLITE -> Yolov8TfliteDetector(context, labelRegistry)
            InferenceRuntime.ONNX_RUNTIME -> Yolov8OnnxDetector(context, labelRegistry)
        }
    }

    private fun currentMemoryBytes(): Long {
        val rt = Runtime.getRuntime()
        val jvmUsed = rt.totalMemory() - rt.freeMemory()
        val nativeUsed = Debug.getNativeHeapAllocatedSize()
        return jvmUsed + nativeUsed
    }

    private fun resolveModelSizeMb(spec: YoloModelSpec): Float {
        val bytes = if (spec.isAsset) {
            runCatching { context.assets.openFd(spec.assetOrFilePath).use { it.length } }
                .getOrElse {
                    runCatching { context.assets.open(spec.assetOrFilePath).use { it.readBytes().size.toLong() } }
                        .getOrDefault(0L)
                }
        } else {
            File(spec.assetOrFilePath).length()
        }
        return bytes / (1024f * 1024f)
    }
}
