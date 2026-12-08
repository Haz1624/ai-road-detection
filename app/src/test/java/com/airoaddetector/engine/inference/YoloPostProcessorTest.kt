package com.airoaddetector.engine.inference

import com.airoaddetector.domain.model.NormalizedBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying YOLO11 and YOLOv8 IoU math and post-processing primitives.
 */
class YoloPostProcessorTest {

    @Test
    fun computeIoU_identicalBoxes_returnsOne() {
        val box = NormalizedBox(0.1f, 0.2f, 0.5f, 0.6f)
        assertEquals(1.0f, YoloPostProcessor.computeIoU(box, box), 1e-5f)
    }

    @Test
    fun computeIoU_disjointBoxes_returnsZero() {
        val a = NormalizedBox(0.0f, 0.0f, 0.2f, 0.2f)
        val b = NormalizedBox(0.5f, 0.5f, 0.8f, 0.8f)
        assertEquals(0.0f, YoloPostProcessor.computeIoU(a, b), 1e-5f)
    }

    @Test
    fun computeIoU_halfOverlap_returnsOneThird() {
        val a = NormalizedBox(0.0f, 0.0f, 0.4f, 0.4f)
        val b = NormalizedBox(0.2f, 0.0f, 0.6f, 0.4f)
        val iou = YoloPostProcessor.computeIoU(a, b)
        assertTrue("Expected IoU ~0.3333, got $iou", kotlin.math.abs(iou - (1f / 3f)) < 1e-4f)
    }

    @Test
    fun normalizedBox_centerAndArea_areAccurate() {
        val box = NormalizedBox(0.2f, 0.3f, 0.6f, 0.9f)
        assertEquals(0.4f, box.width, 1e-5f)
        assertEquals(0.6f, box.height, 1e-5f)
        assertEquals(0.4f, box.centerX, 1e-5f)
        assertEquals(0.6f, box.centerY, 1e-5f)
        assertEquals(0.24f, box.area, 1e-5f)
    }
}
