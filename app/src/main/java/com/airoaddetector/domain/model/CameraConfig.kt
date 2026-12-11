package com.airoaddetector.domain.model

import kotlinx.serialization.Serializable

/**
 * Five camera operating modes required by Section 4.
 */
@Serializable
enum class CameraOperatingMode(val displayName: String, val shortLabel: String) {
    LIVE_DETECTION("Live Detection", "Live"),
    VIDEO_RECORDING_AND_DETECTION("Video Recording & Detection", "Record"),
    IMAGE_DETECTION("Image Detection", "Image"),
    RECORDED_VIDEO_ANALYSIS("Recorded Video Analysis", "Replay"),
    MOUNTED_VEHICLE_MODE("Mounted Vehicle Camera Mode", "Vehicle")
}

/**
 * Adjustable YOLO input resolutions required by Section 13.
 */
@Serializable
enum class InputResolution(val size: Int, val label: String) {
    RES_320(320, "320 × 320"),
    RES_416(416, "416 × 416"),
    RES_640(640, "640 × 640"),
    RES_960(960, "960 × 960")
}

@Serializable
enum class CameraLensOption(val displayName: String) {
    REAR("Rear Camera"),
    FRONT("Front Camera")
}

@Serializable
enum class DetectionRunState {
    IDLE,
    RUNNING,
    PAUSED
}

/**
 * Live configurable parameters for the camera and detection pipeline.
 */
@Serializable
data class DetectorRuntimeConfig(
    val mode: CameraOperatingMode = CameraOperatingMode.LIVE_DETECTION,
    val lens: CameraLensOption = CameraLensOption.REAR,
    val inputResolution: InputResolution = InputResolution.RES_640,
    val confidenceThreshold: Float = 0.35f,
    val iouThreshold: Float = 0.45f,
    val frameSkipInterval: Int = 0, // 0 = process every frame, 1 = process every 2nd frame
    val preferredDelegate: HardwareDelegate = HardwareDelegate.GPU,
    val enableGpsTagging: Boolean = false,
    val keepScreenOnInVehicleMode: Boolean = true,
    val showBoundingBoxes: Boolean = true,
    val showTrackIds: Boolean = true,
    val showVirtualCountingLine: Boolean = true,
    val enableMalaysiaPlateDetection: Boolean = true
)
