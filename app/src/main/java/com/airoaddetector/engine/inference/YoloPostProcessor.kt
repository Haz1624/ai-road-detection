package com.airoaddetector.engine.inference

import com.airoaddetector.domain.model.CategoryGroup
import com.airoaddetector.domain.model.CounterBucket
import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.LabelScheme
import com.airoaddetector.domain.model.NormalizedBox
import kotlin.math.max
import kotlin.math.min

/**
 * Anchor-free YOLO11 / YOLOv8 output tensor decoder and class-aware Non-Maximum Suppression (NMS).
 *
 * Supports both common Ultralytics export layouts:
 * - Channels-first: [1, 4 + numClasses, numAnchors] (default Ultralytics TFLite & ONNX export)
 * - Channels-last:  [1, numAnchors, 4 + numClasses]
 *
 * Automatically detects whether box coordinates (cx, cy, w, h) are normalized [0..1]
 * or in input-pixel space [0..inputSize], then un-pads letterbox margins back into
 * normalized [0..1] source camera frame coordinates.
 */
class YoloPostProcessor(
    private val labelRegistry: LabelRegistry
) {

    data class RawCandidate(
        val classId: Int,
        val confidence: Float,
        val box: NormalizedBox
    )

    /**
     * Decodes a flattened float output tensor from YOLO11/YOLOv8.
     *
     * @param output Flattened float array of size dim1 * dim2
     * @param dim1 Second tensor dimension (e.g. 84 for channels-first, or 8400 for channels-last)
     * @param dim2 Third tensor dimension (e.g. 8400 for channels-first, or 84 for channels-last)
     * @param letterbox Geometry metadata from FramePreprocessor
     * @param labelScheme Determines whether class IDs map from COCO-80 or directly to Custom Road Taxonomy
     * @param confidenceThreshold Minimum class probability
     * @param iouThreshold Maximum IoU overlap allowed during class-aware NMS
     * @param maxDetections Hard cap to protect overlay & tracker latency on crowded frames
     */
    fun decode(
        output: FloatArray,
        dim1: Int,
        dim2: Int,
        letterbox: LetterboxInfo,
        labelScheme: LabelScheme,
        confidenceThreshold: Float,
        iouThreshold: Float,
        maxDetections: Int = 100
    ): List<Detection> {
        if (dim1 <= 4 && dim2 <= 4) return emptyList()

        // Support fused-NMS exports: [1, maxDet, 6] where each row is [x1, y1, x2, y2, score, classId]
        if (dim2 == 6 && dim1 > 0) {
            return decodeFusedNms(output, dim1, letterbox, labelScheme, confidenceThreshold, maxDetections)
        }

        // Infer layout: in YOLO11/YOLOv8, numAnchors (e.g. 2100/3549/8400/18900) > (4 + numClasses)
        val channelsFirst = dim1 < dim2
        val numChannels = if (channelsFirst) dim1 else dim2
        val numAnchors = if (channelsFirst) dim2 else dim1
        val numClasses = numChannels - 4
        if (numClasses <= 0 || numAnchors <= 0) return emptyList()

        // Detect coordinate scale: sample first few valid boxes or check max coordinate magnitude
        val coordsAreNormalized = detectNormalizedCoords(output, channelsFirst, numChannels, numAnchors)
        val inputSizeF = letterbox.inputSize.toFloat()
        val invSrcW = if (letterbox.sourceWidth > 0) 1f / letterbox.sourceWidth else 0f
        val invSrcH = if (letterbox.sourceHeight > 0) 1f / letterbox.sourceHeight else 0f
        val invScale = if (letterbox.scale > 0f) 1f / letterbox.scale else 1f

        val candidates = ArrayList<RawCandidate>(64)

        for (anchor in 0 until numAnchors) {
            var bestClass = -1
            var bestScore = confidenceThreshold

            if (channelsFirst) {
                for (c in 0 until numClasses) {
                    val score = output[(4 + c) * numAnchors + anchor]
                    if (score > bestScore) {
                        bestScore = score
                        bestClass = c
                    }
                }
            } else {
                val base = anchor * numChannels
                for (c in 0 until numClasses) {
                    val score = output[base + 4 + c]
                    if (score > bestScore) {
                        bestScore = score
                        bestClass = c
                    }
                }
            }

            if (bestClass < 0) continue

            var cx: Float
            var cy: Float
            var w: Float
            var h: Float

            if (channelsFirst) {
                cx = output[anchor]
                cy = output[numAnchors + anchor]
                w = output[2 * numAnchors + anchor]
                h = output[3 * numAnchors + anchor]
            } else {
                val base = anchor * numChannels
                cx = output[base]
                cy = output[base + 1]
                w = output[base + 2]
                h = output[base + 3]
            }

            if (coordsAreNormalized) {
                cx *= inputSizeF
                cy *= inputSizeF
                w *= inputSizeF
                h *= inputSizeF
            }

            // Convert (cx, cy, w, h) in letterbox input space -> source pixel space -> normalized [0..1]
            val x1Px = (cx - w * 0.5f - letterbox.padX) * invScale
            val y1Px = (cy - h * 0.5f - letterbox.padY) * invScale
            val x2Px = (cx + w * 0.5f - letterbox.padX) * invScale
            val y2Px = (cy + h * 0.5f - letterbox.padY) * invScale

            val left = (x1Px * invSrcW).coerceIn(0f, 1f)
            val top = (y1Px * invSrcH).coerceIn(0f, 1f)
            val right = (x2Px * invSrcW).coerceIn(0f, 1f)
            val bottom = (y2Px * invSrcH).coerceIn(0f, 1f)

            if (right <= left || bottom <= top) continue

            candidates.add(
                RawCandidate(
                    classId = bestClass,
                    confidence = bestScore.coerceIn(0f, 1f),
                    box = NormalizedBox(left, top, right, bottom)
                )
            )
        }

        if (candidates.isEmpty()) return emptyList()

        val kept = applyClassAwareNms(candidates, iouThreshold, maxDetections)
        return kept.mapNotNull { candidate ->
            resolveDetection(candidate, labelScheme)
        }
    }

    /**
     * Decodes Ultralytics models exported with nms=True ([1, maxDet, 6]: x1, y1, x2, y2, conf, classId).
     */
    private fun decodeFusedNms(
        output: FloatArray,
        numRows: Int,
        letterbox: LetterboxInfo,
        labelScheme: LabelScheme,
        confidenceThreshold: Float,
        maxDetections: Int
    ): List<Detection> {
        val inputSizeF = letterbox.inputSize.toFloat()
        val invSrcW = if (letterbox.sourceWidth > 0) 1f / letterbox.sourceWidth else 0f
        val invSrcH = if (letterbox.sourceHeight > 0) 1f / letterbox.sourceHeight else 0f
        val invScale = if (letterbox.scale > 0f) 1f / letterbox.scale else 1f

        var maxCoord = 0f
        for (i in 0 until min(numRows, 32)) {
            val base = i * 6
            maxCoord = max(maxCoord, max(output[base + 2], output[base + 3]))
        }
        val normalized = maxCoord <= 2.0f

        val results = ArrayList<Detection>(min(numRows, maxDetections))
        for (i in 0 until numRows) {
            if (results.size >= maxDetections) break
            val base = i * 6
            val conf = output[base + 4]
            if (conf < confidenceThreshold) continue
            val classId = output[base + 5].toInt()

            var x1 = output[base]
            var y1 = output[base + 1]
            var x2 = output[base + 2]
            var y2 = output[base + 3]
            if (normalized) {
                x1 *= inputSizeF
                y1 *= inputSizeF
                x2 *= inputSizeF
                y2 *= inputSizeF
            }

            val left = (((x1 - letterbox.padX) * invScale) * invSrcW).coerceIn(0f, 1f)
            val top = (((y1 - letterbox.padY) * invScale) * invSrcH).coerceIn(0f, 1f)
            val right = (((x2 - letterbox.padX) * invScale) * invSrcW).coerceIn(0f, 1f)
            val bottom = (((y2 - letterbox.padY) * invScale) * invSrcH).coerceIn(0f, 1f)
            if (right <= left || bottom <= top) continue

            val candidate = RawCandidate(classId, conf.coerceIn(0f, 1f), NormalizedBox(left, top, right, bottom))
            resolveDetection(candidate, labelScheme)?.let(results::add)
        }
        return results
    }

    private fun detectNormalizedCoords(
        output: FloatArray,
        channelsFirst: Boolean,
        numChannels: Int,
        numAnchors: Int
    ): Boolean {
        val sampleCount = min(numAnchors, 64)
        var maxVal = 0f
        if (channelsFirst) {
            for (i in 0 until sampleCount) {
                val idx = (i * numAnchors) / sampleCount
                maxVal = max(maxVal, output[idx])
                maxVal = max(maxVal, output[numAnchors + idx])
                maxVal = max(maxVal, output[2 * numAnchors + idx])
                maxVal = max(maxVal, output[3 * numAnchors + idx])
                if (maxVal > 2.0f) return false
            }
        } else {
            for (i in 0 until sampleCount) {
                val anchor = (i * numAnchors) / sampleCount
                val base = anchor * numChannels
                maxVal = max(maxVal, output[base])
                maxVal = max(maxVal, output[base + 1])
                maxVal = max(maxVal, output[base + 2])
                maxVal = max(maxVal, output[base + 3])
                if (maxVal > 2.0f) return false
            }
        }
        return true
    }

    private fun applyClassAwareNms(
        candidates: List<RawCandidate>,
        iouThreshold: Float,
        maxDetections: Int
    ): List<RawCandidate> {
        val sorted = candidates.sortedByDescending { it.confidence }
        val selected = ArrayList<RawCandidate>(min(sorted.size, maxDetections))

        for (candidate in sorted) {
            if (selected.size >= maxDetections) break
            var suppressed = false
            for (existing in selected) {
                if (existing.classId == candidate.classId &&
                    computeIoU(existing.box, candidate.box) > iouThreshold
                ) {
                    suppressed = true
                    break
                }
            }
            if (!suppressed) {
                selected.add(candidate)
            }
        }
        return selected
    }

    private fun resolveDetection(
        candidate: RawCandidate,
        labelScheme: LabelScheme
    ): Detection? {
        val roadClass = when (labelScheme) {
            LabelScheme.COCO_80 -> labelRegistry.resolveCocoClass(candidate.classId)
            LabelScheme.CUSTOM_ROAD_64 -> labelRegistry.resolveCustomClass(candidate.classId)
        }

        return if (roadClass != null) {
            if (!roadClass.enabled) return null
            Detection(
                classId = roadClass.id,
                classKey = roadClass.key,
                label = roadClass.label,
                group = roadClass.group,
                counterBucket = roadClass.counterBucket,
                confidence = candidate.confidence,
                box = candidate.box
            )
        } else if (labelScheme == LabelScheme.CUSTOM_ROAD_64) {
            // Fallback for custom models whose class count exceeds the loaded JSON
            Detection(
                classId = candidate.classId,
                classKey = "class_${candidate.classId}",
                label = "Class ${candidate.classId}",
                group = CategoryGroup.OTHER_OBJECTS,
                counterBucket = CounterBucket.NONE,
                confidence = candidate.confidence,
                box = candidate.box
            )
        } else {
            // Filter out non-road COCO classes (e.g., toaster, banana, toothbrush)
            null
        }
    }

    companion object {
        fun computeIoU(a: NormalizedBox, b: NormalizedBox): Float {
            val interLeft = max(a.left, b.left)
            val interTop = max(a.top, b.top)
            val interRight = min(a.right, b.right)
            val interBottom = min(a.bottom, b.bottom)
            val interW = (interRight - interLeft).coerceAtLeast(0f)
            val interH = (interBottom - interTop).coerceAtLeast(0f)
            val interArea = interW * interH
            if (interArea <= 0f) return 0f
            val unionArea = a.area + b.area - interArea
            return if (unionArea > 0f) interArea / unionArea else 0f
        }
    }
}
