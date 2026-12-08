package com.airoaddetector.engine.analytics

import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.NormalizedBox
import com.airoaddetector.engine.inference.YoloPostProcessor

/**
 * Single ground-truth bounding box annotation in normalized [0..1] image coordinates.
 */
data class GroundTruthBox(
    val classId: Int,
    val box: NormalizedBox
)

/**
 * Paired ground-truth annotations and model predictions for a single evaluation image.
 */
data class EvaluationSample(
    val imageId: String,
    val groundTruths: List<GroundTruthBox>,
    val predictions: List<Detection>
)

data class GroundTruthMetrics(
    val precision: Float,
    val recall: Float,
    val f1Score: Float,
    val map50: Float,
    val map50To95: Float,
    val totalGroundTruthBoxes: Int,
    val totalPredictedBoxes: Int
)

/**
 * Rigorous object detection evaluator computing Precision, Recall, F1, mAP@0.5, and mAP@0.5:0.95
 * strictly from annotated ground-truth data. Never estimates accuracy from predictions alone.
 */
class GroundTruthEvaluator {

    private val cocoIoUThresholds = floatArrayOf(
        0.50f, 0.55f, 0.60f, 0.65f, 0.70f, 0.75f, 0.80f, 0.85f, 0.90f, 0.95f
    )

    fun evaluate(samples: List<EvaluationSample>): GroundTruthMetrics? {
        val totalGt = samples.sumOf { it.groundTruths.size }
        if (samples.isEmpty() || totalGt == 0) return null

        val totalPreds = samples.sumOf { it.predictions.size }
        val presentClasses = samples.flatMap { s -> s.groundTruths.map { it.classId } }.distinct()

        // Compute Precision, Recall, F1 at IoU = 0.50 across all samples
        val (tp50, fp50, fn50) = countMatchesAtThreshold(samples, iouThreshold = 0.50f)
        val precision = if (tp50 + fp50 > 0) tp50.toFloat() / (tp50 + fp50) else 0f
        val recall = if (tp50 + fn50 > 0) tp50.toFloat() / (tp50 + fn50) else 0f
        val f1 = if (precision + recall > 0f) (2f * precision * recall) / (precision + recall) else 0f

        // Compute mAP@0.5 and COCO mAP@0.5:0.95
        val map50 = computeMeanAp(samples, presentClasses, iouThreshold = 0.50f)
        val map50To95 = cocoIoUThresholds
            .map { thr -> computeMeanAp(samples, presentClasses, iouThreshold = thr) }
            .average()
            .toFloat()

        return GroundTruthMetrics(
            precision = precision,
            recall = recall,
            f1Score = f1,
            map50 = map50,
            map50To95 = map50To95,
            totalGroundTruthBoxes = totalGt,
            totalPredictedBoxes = totalPreds
        )
    }

    private fun countMatchesAtThreshold(
        samples: List<EvaluationSample>,
        iouThreshold: Float
    ): Triple<Int, Int, Int> {
        var tp = 0
        var fp = 0
        var fn = 0

        for (sample in samples) {
            val matchedGt = BooleanArray(sample.groundTruths.size)
            val sortedPreds = sample.predictions.sortedByDescending { it.confidence }

            for (pred in sortedPreds) {
                var bestIoU = 0f
                var bestGtIdx = -1
                for (gIdx in sample.groundTruths.indices) {
                    if (matchedGt[gIdx]) continue
                    val gt = sample.groundTruths[gIdx]
                    if (gt.classId != pred.classId) continue
                    val iou = YoloPostProcessor.computeIoU(pred.box, gt.box)
                    if (iou >= iouThreshold && iou > bestIoU) {
                        bestIoU = iou
                        bestGtIdx = gIdx
                    }
                }
                if (bestGtIdx >= 0) {
                    matchedGt[bestGtIdx] = true
                    tp++
                } else {
                    fp++
                }
            }
            fn += matchedGt.count { !it }
        }
        return Triple(tp, fp, fn)
    }

    private fun computeMeanAp(
        samples: List<EvaluationSample>,
        classes: List<Int>,
        iouThreshold: Float
    ): Float {
        if (classes.isEmpty()) return 0f
        var apSum = 0f
        for (cls in classes) {
            apSum += computeClassAp(samples, cls, iouThreshold)
        }
        return apSum / classes.size
    }

    /**
     * Computes all-point interpolated Average Precision (AP) for a single class at [iouThreshold].
     */
    private fun computeClassAp(
        samples: List<EvaluationSample>,
        classId: Int,
        iouThreshold: Float
    ): Float {
        // Index ground truths by imageId
        val gtByImage = HashMap<String, List<GroundTruthBox>>()
        val matchedByImage = HashMap<String, BooleanArray>()
        var totalGtForClass = 0

        for (sample in samples) {
            val classGts = sample.groundTruths.filter { it.classId == classId }
            gtByImage[sample.imageId] = classGts
            matchedByImage[sample.imageId] = BooleanArray(classGts.size)
            totalGtForClass += classGts.size
        }
        if (totalGtForClass == 0) return 0f

        data class IndexedPred(val imageId: String, val detection: Detection)

        val classPreds = samples.flatMap { sample ->
            sample.predictions
                .filter { it.classId == classId }
                .map { IndexedPred(sample.imageId, it) }
        }.sortedByDescending { it.detection.confidence }

        if (classPreds.isEmpty()) return 0f

        val tp = FloatArray(classPreds.size)
        val fp = FloatArray(classPreds.size)

        for (i in classPreds.indices) {
            val pred = classPreds[i]
            val gts = gtByImage[pred.imageId].orEmpty()
            val matched = matchedByImage[pred.imageId]!!

            var bestIoU = 0f
            var bestIdx = -1
            for (g in gts.indices) {
                if (matched[g]) continue
                val iou = YoloPostProcessor.computeIoU(pred.detection.box, gts[g].box)
                if (iou >= iouThreshold && iou > bestIoU) {
                    bestIoU = iou
                    bestIdx = g
                }
            }

            if (bestIdx >= 0) {
                matched[bestIdx] = true
                tp[i] = 1f
            } else {
                fp[i] = 1f
            }
        }

        // Cumulative precision & recall arrays
        val rec = FloatArray(classPreds.size + 2)
        val prec = FloatArray(classPreds.size + 2)
        rec[0] = 0f
        prec[0] = 1f

        var cumTp = 0f
        var cumFp = 0f
        for (i in classPreds.indices) {
            cumTp += tp[i]
            cumFp += fp[i]
            rec[i + 1] = cumTp / totalGtForClass
            prec[i + 1] = cumTp / (cumTp + cumFp)
        }
        rec[classPreds.size + 1] = 1f
        prec[classPreds.size + 1] = 0f

        // Monotonic precision envelope (right-to-left max)
        for (i in prec.size - 2 downTo 0) {
            if (prec[i] < prec[i + 1]) {
                prec[i] = prec[i + 1]
            }
        }

        // Area under precision-recall curve
        var ap = 0f
        for (i in 1 until rec.size) {
            if (rec[i] != rec[i - 1]) {
                ap += (rec[i] - rec[i - 1]) * prec[i]
            }
        }
        return ap
    }

    companion object {
        /**
         * Parses standard YOLO annotation text (`classId cx cy w h` per line, normalized [0..1]).
         */
        fun parseYoloAnnotationText(text: String): List<GroundTruthBox> {
            return text.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }
                .mapNotNull { line ->
                    val parts = line.split(Regex("\\s+"))
                    if (parts.size < 5) return@mapNotNull null
                    val cls = parts[0].toIntOrNull() ?: return@mapNotNull null
                    val cx = parts[1].toFloatOrNull() ?: return@mapNotNull null
                    val cy = parts[2].toFloatOrNull() ?: return@mapNotNull null
                    val w = parts[3].toFloatOrNull() ?: return@mapNotNull null
                    val h = parts[4].toFloatOrNull() ?: return@mapNotNull null
                    GroundTruthBox(
                        classId = cls,
                        box = NormalizedBox(
                            left = (cx - w * 0.5f).coerceIn(0f, 1f),
                            top = (cy - h * 0.5f).coerceIn(0f, 1f),
                            right = (cx + w * 0.5f).coerceIn(0f, 1f),
                            bottom = (cy + h * 0.5f).coerceIn(0f, 1f)
                        )
                    )
                }
                .toList()
        }
    }
}
