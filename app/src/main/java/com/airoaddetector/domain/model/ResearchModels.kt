package com.airoaddetector.domain.model

import kotlinx.serialization.Serializable

/**
 * Normalized virtual counting line defined by two endpoints in [0f, 1f].
 */
@Serializable
data class VirtualCountingLine(
    val id: String = "line_primary",
    val name: String = "Main Road Line",
    val startX: Float = 0.1f,
    val startY: Float = 0.62f,
    val endX: Float = 0.9f,
    val endY: Float = 0.62f
)

@Serializable
data class BucketCount(
    val bucket: CounterBucket,
    val aToB: Int = 0,
    val bToA: Int = 0
) {
    val total: Int get() = aToB + bToA
}

@Serializable
data class TrafficCountSnapshot(
    val countsByBucket: Map<CounterBucket, BucketCount> = emptyMap(),
    val totalAToB: Int = 0,
    val totalBToA: Int = 0
) {
    val totalVolume: Int get() = totalAToB + totalBToA
}

/**
 * Ground-truth evaluation metrics for YOLO11 vs YOLOv8 comparison (Section 9).
 * Precision, Recall, F1, and mAP MUST only be computed when ground-truth annotations are supplied.
 */
@Serializable
data class ModelBenchmarkReport(
    val id: Long = 0,
    val timestampMs: Long,
    val modelId: String,
    val modelName: String,
    val inputResolution: Int,
    val delegate: HardwareDelegate,
    val avgFps: Float,
    val avgInferenceMs: Float,
    val p95InferenceMs: Float,
    val modelSizeMb: Float,
    val peakMemoryMb: Float,
    val cpuUsagePercent: Float,
    val batteryDrainMah: Float?,
    val hasGroundTruth: Boolean,
    val precision: Float? = null,
    val recall: Float? = null,
    val f1Score: Float? = null,
    val map50: Float? = null,
    val map50To95: Float? = null
)
