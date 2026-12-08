package com.airoaddetector.engine.counting

import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.domain.model.TrafficCountSnapshot
import com.airoaddetector.domain.model.VirtualCountingLine

/**
 * Virtual line-crossing counter contract (A->B and B->A directional counting in Phase 4).
 */
interface LineCrossingCounter {
    fun setLine(line: VirtualCountingLine)
    fun update(trackedObjects: List<TrackedObject>, timestampMs: Long): TrafficCountSnapshot
    fun reset()
}
