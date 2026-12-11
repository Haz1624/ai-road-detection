package com.airoaddetector.domain.model

import kotlinx.serialization.Serializable

/**
 * Normalized bounding box coordinates in [0f, 1f] relative to the oriented source frame.
 */
@Serializable
data class NormalizedBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height
}

/**
 * Single raw detection output from YOLO11 or YOLOv8 post-processing (NMS).
 */
@Serializable
data class Detection(
    val classId: Int,
    val classKey: String,
    val label: String,
    val group: CategoryGroup,
    val counterBucket: CounterBucket,
    val confidence: Float,
    val box: NormalizedBox
)

@Serializable
enum class TrackStatus {
    NEW,
    TRACKED,
    LOST,
    REMOVED
}

/**
 * Tracked object across consecutive video frames (ByteTrack output).
 */
@Serializable
data class TrackedObject(
    val trackId: Int,
    val detection: Detection,
    val firstSeenTimestampMs: Long,
    val lastSeenTimestampMs: Long,
    val status: TrackStatus = TrackStatus.TRACKED,
    val crossedDirection: CrossingDirection? = null,
    val licensePlate: String? = null,
    val plateRegion: String? = null
)

@Serializable
enum class CrossingDirection(val displayName: String) {
    A_TO_B("A → B"),
    B_TO_A("B → A")
}

/**
 * Complete per-frame pipeline result emitted by the camera + inference + tracking pipeline.
 */
data class FrameDetectionResult(
    val frameTimestampMs: Long,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val rotationDegrees: Int,
    val modelName: String,
    val inputResolution: Int,
    val inferenceTimeMs: Float,
    val preprocessTimeMs: Float,
    val postprocessTimeMs: Float,
    val fps: Float,
    val trackedObjects: List<TrackedObject>,
    val isDetectorActive: Boolean
)
