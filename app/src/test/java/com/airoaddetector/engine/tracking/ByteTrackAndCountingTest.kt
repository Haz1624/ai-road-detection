package com.airoaddetector.engine.tracking

import com.airoaddetector.domain.model.CategoryGroup
import com.airoaddetector.domain.model.CounterBucket
import com.airoaddetector.domain.model.Detection
import com.airoaddetector.domain.model.NormalizedBox
import com.airoaddetector.domain.model.VirtualCountingLine
import com.airoaddetector.engine.counting.VirtualLineCounterImpl
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Unit tests verifying ByteTrack ID persistence, Stage-2 low-confidence occlusion recovery,
 * directional A->B / B->A virtual line crossing, and strict no-double-counting.
 */
class ByteTrackAndCountingTest {

    private fun carDetection(cx: Float, cy: Float, conf: Float = 0.85f): Detection = Detection(
        classId = 11,
        classKey = "car",
        label = "Car",
        group = CategoryGroup.VEHICLES,
        counterBucket = CounterBucket.CARS,
        confidence = conf,
        box = NormalizedBox(cx - 0.05f, cy - 0.05f, cx + 0.05f, cy + 0.05f)
    )

    @Test
    fun byteTrack_maintainsTrackIdAcrossFramesAndLowConfidenceDip() {
        val tracker = ByteTrackTracker()

        val f1 = tracker.update(listOf(carDetection(0.50f, 0.30f, 0.90f)), 1000L)
        assertEquals(1, f1.size)
        val initialId = f1.first().trackId

        // Frame 2: Slight forward motion with high confidence
        val f2 = tracker.update(listOf(carDetection(0.50f, 0.34f, 0.88f)), 1033L)
        assertEquals(initialId, f2.first().trackId)

        // Frame 3: Partial occlusion causes confidence dip to 0.25 (ByteTrack Stage-2 recovery)
        val f3 = tracker.update(listOf(carDetection(0.50f, 0.38f, 0.25f)), 1066L)
        assertEquals(1, f3.size)
        assertEquals(initialId, f3.first().trackId)
    }

    @Test
    fun virtualLineCounter_countsAToBAndBToAOnceWithoutDuplicates() {
        val tracker = ByteTrackTracker()
        val counter = VirtualLineCounterImpl(
            VirtualCountingLine(startX = 0.1f, startY = 0.5f, endX = 0.9f, endY = 0.5f)
        )

        // Vehicle moving top -> bottom across y = 0.5 (A -> B)
        var t = 1_700_000_000_000L
        val yPositionsDown = listOf(0.42f, 0.48f, 0.53f, 0.49f, 0.55f) // Includes jitter across line
        for (y in yPositionsDown) {
            val tracked = tracker.update(listOf(carDetection(0.40f, y)), t)
            counter.update(tracked, t)
            t += 33L
        }

        val snapAfterDown = counter.snapshot.value
        assertEquals("Jittering vehicle must only be counted once", 1, snapAfterDown.totalVolume)
        assertEquals(1, snapAfterDown.totalAToB)
        assertEquals(0, snapAfterDown.totalBToA)
        assertEquals(1, snapAfterDown.countsByBucket[CounterBucket.CARS]?.aToB)

        // Second vehicle moving bottom -> top across y = 0.5 (B -> A)
        val yPositionsUp = listOf(0.60f, 0.53f, 0.47f, 0.41f)
        for (y in yPositionsUp) {
            val tracked = tracker.update(listOf(carDetection(0.70f, y)), t)
            counter.update(tracked, t)
            t += 33L
        }

        val snapFinal = counter.snapshot.value
        assertEquals(2, snapFinal.totalVolume)
        assertEquals(1, snapFinal.totalAToB)
        assertEquals(1, snapFinal.totalBToA)
        assertEquals(2, snapFinal.countsByBucket[CounterBucket.CARS]?.total)
    }
}
