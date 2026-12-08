package com.airoaddetector.camera

import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlin.math.max

/**
 * Adaptive thermal and latency governor for sustained vehicle-mounted operation (Section 13).
 *
 * Dynamically computes an effective frame-skip interval when the device approaches thermal
 * throttling or when inference latency exceeds real-time targets, reducing battery drain and
 * preventing dashboard overheating while keeping live camera preview smooth.
 */
class AdaptivePerformanceGovernor(context: Context) {

    private val powerManager: PowerManager? =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    fun effectiveFrameSkip(
        userConfiguredSkip: Int,
        smoothedInferenceMs: Float
    ): Int {
        val thermalBoost = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && powerManager != null) {
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_MODERATE -> 1
                PowerManager.THERMAL_STATUS_SEVERE -> 2
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN -> 3
                else -> 0
            }
        } else {
            0
        }

        val latencyBoost = when {
            smoothedInferenceMs > 120f -> 2
            smoothedInferenceMs > 70f -> 1
            else -> 0
        }

        return max(userConfiguredSkip, max(thermalBoost, latencyBoost)).coerceIn(0, 4)
    }
}
