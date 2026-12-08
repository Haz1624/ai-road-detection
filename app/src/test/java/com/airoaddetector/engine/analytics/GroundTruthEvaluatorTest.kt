package com.airoaddetector.engine.analytics

import com.airoaddetector.domain.model.CategoryGroup
import com.airoaddetector.domain.model.CounterBucket
import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.NormalizedBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Unit tests for rigorous Ground-Truth Precision, Recall, F1, mAP@0.5, and mAP@0.5:0.95 evaluation.
 */
class GroundTruthEvaluatorTest {

    private val evaluator = GroundTruthEvaluator()

    private fun det(cls: Int, box: NormalizedBox, conf: Float): Detection = Detection(
        classId = cls,
        classKey = "cls_$cls",
        label = "Class $cls",
        group = CategoryGroup.VEHICLES,
        counterBucket = CounterBucket.CARS,
        confidence = conf,
        box = box
    )

    @Test
    fun evaluate_withoutGroundTruth_returnsNull() {
        val sample = EvaluationSample(
            imageId = "img_1",
            groundTruths = emptyList(),
            predictions = listOf(det(0, NormalizedBox(0.1f, 0.1f, 0.4f, 0.4f), 0.9f))
        )
        assertNull(evaluator.evaluate(listOf(sample)))
    }

    @Test
    fun evaluate_perfectPredictions_returnsAllOnes() {
        val box1 = NormalizedBox(0.1f, 0.1f, 0.4f, 0.4f)
        val box2 = NormalizedBox(0.5f, 0.5f, 0.8f, 0.8f)

        val sample = EvaluationSample(
            imageId = "img_1",
            groundTruths = listOf(GroundTruthBox(0, box1), GroundTruthBox(1, box2)),
            predictions = listOf(det(0, box1, 0.95f), det(1, box2, 0.88f))
        )
        val metrics = evaluator.evaluate(listOf(sample))
        assertNotNull(metrics)
        metrics!!
        assertEquals(1.0f, metrics.precision, 1e-4f)
        assertEquals(1.0f, metrics.recall, 1e-4f)
        assertEquals(1.0f, metrics.f1Score, 1e-4f)
        assertEquals(1.0f, metrics.map50, 1e-4f)
        assertEquals(1.0f, metrics.map50To95, 1e-4f)
    }

    @Test
    fun evaluate_withFalsePositive_reducesPrecisionAndRetainsRecall() {
        val gtBox = NormalizedBox(0.1f, 0.1f, 0.4f, 0.4f)
        val fpBox = NormalizedBox(0.7f, 0.7f, 0.9f, 0.9f)

        val sample = EvaluationSample(
            imageId = "img_1",
            groundTruths = listOf(GroundTruthBox(0, gtBox)),
            predictions = listOf(det(0, gtBox, 0.9f), det(0, fpBox, 0.6f))
        )
        val metrics = evaluator.evaluate(listOf(sample))!!
        assertEquals(0.5f, metrics.precision, 1e-4f)
        assertEquals(1.0f, metrics.recall, 1e-4f)
        assertEquals(1.0f, metrics.map50, 1e-4f) // TP ranked above FP -> AP remains 1.0
    }

    @Test
    fun parseYoloAnnotationText_parsesNormalizedBoxesCorrectly() {
        val text = """
            # Sample YOLO annotation
            2 0.50 0.50 0.20 0.40
            0 0.25 0.75 0.10 0.10
        """.trimIndent()
        val parsed = GroundTruthEvaluator.parseYoloAnnotationText(text)
        assertEquals(2, parsed.size)
        assertEquals(2, parsed[0].classId)
        assertEquals(0.40f, parsed[0].box.left, 1e-5f)
        assertEquals(0.30f, parsed[0].box.top, 1e-5f)
        assertEquals(0.60f, parsed[0].box.right, 1e-5f)
        assertEquals(0.70f, parsed[0].box.bottom, 1e-5f)
    }
}
