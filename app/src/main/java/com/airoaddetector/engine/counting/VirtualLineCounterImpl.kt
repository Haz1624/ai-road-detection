package com.airoaddetector.engine.counting

import com.airoaddetector.domain.model.BucketCount
import com.airoaddetector.domain.model.CounterBucket
import com.airoaddetector.domain.model.CrossingDirection
import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.domain.model.TrafficCountSnapshot
import com.airoaddetector.domain.model.VirtualCountingLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

/**
 * Directional virtual counting line engine with strict per-track deduplication
 * and hourly traffic volume aggregation.
 *
 * Counts each unique tracked object at most once when its centroid trajectory
 * crosses the virtual line segment from side A -> B or side B -> A.
 */
class VirtualLineCounterImpl(
    initialLine: VirtualCountingLine = VirtualCountingLine()
) : LineCrossingCounter {

    private var line: VirtualCountingLine = initialLine

    // Last observed normalized centroid (cx, cy) per trackId
    private val previousCentroids = HashMap<Int, Pair<Float, Float>>()

    // Track IDs that have already been counted (prevents double counting)
    private val countedTrackIds = HashSet<Int>()

    private val bucketCounts = HashMap<CounterBucket, BucketCount>().apply {
        CounterBucket.entries
            .filter { it != CounterBucket.NONE }
            .forEach { put(it, BucketCount(it)) }
    }

    private val hourlyTotals = IntArray(24)
    private var totalAToB = 0
    private var totalBToA = 0

    private val _countingLine = MutableStateFlow(initialLine)
    val countingLine: StateFlow<VirtualCountingLine> = _countingLine.asStateFlow()

    private val _snapshot = MutableStateFlow(buildSnapshot())
    val snapshot: StateFlow<TrafficCountSnapshot> = _snapshot.asStateFlow()

    private val _hourlyStats = MutableStateFlow<Map<Int, Int>>(emptyMap())
    val hourlyStats: StateFlow<Map<Int, Int>> = _hourlyStats.asStateFlow()

    @Synchronized
    override fun setLine(line: VirtualCountingLine) {
        this.line = line
        _countingLine.value = line
    }

    @Synchronized
    override fun update(trackedObjects: List<TrackedObject>, timestampMs: Long): TrafficCountSnapshot {
        var changed = false
        val activeIds = HashSet<Int>(trackedObjects.size)

        for (obj in trackedObjects) {
            val id = obj.trackId
            activeIds.add(id)

            val currX = obj.detection.box.centerX
            val currY = obj.detection.box.centerY
            val prev = previousCentroids[id]
            previousCentroids[id] = currX to currY

            if (prev == null || id in countedTrackIds) continue

            val direction = detectLineCrossing(
                prevX = prev.first,
                prevY = prev.second,
                currX = currX,
                currY = currY,
                line = line
            ) ?: continue

            // Mark track counted regardless of bucket so it is never counted twice
            countedTrackIds.add(id)

            val bucket = obj.detection.counterBucket
            if (bucket != CounterBucket.NONE) {
                val existing = bucketCounts[bucket] ?: BucketCount(bucket)
                val updated = when (direction) {
                    CrossingDirection.A_TO_B -> {
                        totalAToB++
                        existing.copy(aToB = existing.aToB + 1)
                    }
                    CrossingDirection.B_TO_A -> {
                        totalBToA++
                        existing.copy(bToA = existing.bToA + 1)
                    }
                }
                bucketCounts[bucket] = updated

                val cal = Calendar.getInstance().apply { timeInMillis = timestampMs }
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                hourlyTotals[hour]++
                changed = true
            }
        }

        // Prune stale centroids to keep memory bounded during multi-hour vehicle runs
        if (previousCentroids.size > 500) {
            previousCentroids.keys.retainAll(activeIds)
        }

        if (changed) {
            val snap = buildSnapshot()
            _snapshot.value = snap
            _hourlyStats.value = buildHourlyMap()
            return snap
        }
        return _snapshot.value
    }

    @Synchronized
    override fun reset() {
        previousCentroids.clear()
        countedTrackIds.clear()
        totalAToB = 0
        totalBToA = 0
        hourlyTotals.fill(0)
        bucketCounts.keys.forEach { bucketCounts[it] = BucketCount(it) }
        _snapshot.value = buildSnapshot()
        _hourlyStats.value = emptyMap()
    }

    private fun buildSnapshot(): TrafficCountSnapshot = TrafficCountSnapshot(
        countsByBucket = bucketCounts.toMap(),
        totalAToB = totalAToB,
        totalBToA = totalBToA
    )

    private fun buildHourlyMap(): Map<Int, Int> {
        val map = LinkedHashMap<Int, Int>()
        for (h in 0 until 24) {
            if (hourlyTotals[h] > 0) map[h] = hourlyTotals[h]
        }
        return map
    }

    companion object {
        /**
         * Determines whether the directed segment (prev -> curr) intersects the virtual line
         * segment (start -> end) and returns the crossing direction.
         */
        fun detectLineCrossing(
            prevX: Float,
            prevY: Float,
            currX: Float,
            currY: Float,
            line: VirtualCountingLine
        ): CrossingDirection? {
            val dx = line.endX - line.startX
            val dy = line.endY - line.startY

            val sidePrev = dx * (prevY - line.startY) - dy * (prevX - line.startX)
            val sideCurr = dx * (currY - line.startY) - dy * (currX - line.startX)

            // No side change -> did not cross the infinite line
            if ((sidePrev > 0f && sideCurr > 0f) || (sidePrev < 0f && sideCurr < 0f) || (sidePrev == 0f && sideCurr == 0f)) {
                return null
            }

            // Check that the crossing occurs within the finite segment bounds of the virtual line
            val t = sidePrev / (sidePrev - sideCurr)
            val interX = prevX + t * (currX - prevX)
            val interY = prevY + t * (currY - prevY)

            val minX = minOf(line.startX, line.endX) - 0.01f
            val maxX = maxOf(line.startX, line.endX) + 0.01f
            val minY = minOf(line.startY, line.endY) - 0.01f
            val maxY = maxOf(line.startY, line.endY) + 0.01f

            if (interX !in minX..maxX || interY !in minY..maxY) {
                return null
            }

            return if (sidePrev < 0f && sideCurr >= 0f) {
                CrossingDirection.A_TO_B
            } else {
                CrossingDirection.B_TO_A
            }
        }
    }
}
