package com.airoaddetector.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Research session container for grouping detections, counts, and video recordings.
 */
@Entity(tableName = "research_sessions")
data class ResearchSessionEntity(
    @PrimaryKey(autoGenerate = true) val sessionId: Long = 0,
    val title: String,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val modelId: String,
    val modelName: String,
    val inputResolution: Int,
    val operatingMode: String,
    val videoFilename: String? = null,
    val notes: String = ""
)

/**
 * Per-object detection record matching Section 10 database fields:
 * Record ID, Date, Time, Object category, Tracking ID, Confidence score,
 * Bounding box coordinates, AI model, Inference time, GPS coordinates (optional), Video filename.
 */
@Entity(
    tableName = "detection_records",
    foreignKeys = [
        ForeignKey(
            entity = ResearchSessionEntity::class,
            parentColumns = ["sessionId"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("recordedAtMs"), Index("objectCategory")]
)
data class DetectionRecordEntity(
    @PrimaryKey(autoGenerate = true) val recordId: Long = 0,
    val sessionId: Long,
    val dateIso: String,
    val timeIso: String,
    val recordedAtMs: Long,
    val objectCategory: String,
    val categoryGroup: String,
    val trackingId: Int,
    val confidenceScore: Float,
    val bboxLeft: Float,
    val bboxTop: Float,
    val bboxRight: Float,
    val bboxBottom: Float,
    val aiModel: String,
    val inferenceTimeMs: Float,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val videoFilename: String? = null,
    val licensePlate: String? = null,
    val plateRegion: String? = null
)

/**
 * Persisted model comparison benchmark run (Section 9).
 */
@Entity(tableName = "benchmark_runs")
data class BenchmarkRunEntity(
    @PrimaryKey(autoGenerate = true) val benchmarkId: Long = 0,
    val timestampMs: Long,
    val modelId: String,
    val modelName: String,
    val inputResolution: Int,
    val delegate: String,
    val avgFps: Float,
    val avgInferenceMs: Float,
    val p95InferenceMs: Float,
    val modelSizeMb: Float,
    val peakMemoryMb: Float,
    val cpuUsagePercent: Float,
    val batteryDrainMah: Float?,
    val hasGroundTruth: Boolean,
    val precision: Float?,
    val recall: Float?,
    val f1Score: Float?,
    val map50: Float?,
    val map50To95: Float?
)
