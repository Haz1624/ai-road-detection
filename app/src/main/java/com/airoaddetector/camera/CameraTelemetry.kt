package com.airoaddetector.camera

/**
 * Measures actual on-device frame rate (FPS) and pipeline latency using an exponential moving average.
 * Never reports hardcoded or simulated numbers.
 */
class CameraTelemetry(private val alpha: Float = 0.15f) {
    private var lastFrameTimestampNs: Long = 0L
    private var smoothedFps: Float = 0f
    private var smoothedPreprocessMs: Float = 0f
    private var smoothedInferenceMs: Float = 0f
    private var totalFramesProcessed: Long = 0L
    private var totalFramesSkipped: Long = 0L

    @Synchronized
    fun onFrameSkipped() {
        totalFramesSkipped++
    }

    @Synchronized
    fun recordFrame(preprocessMs: Float, inferenceMs: Float): TelemetrySnapshot {
        val nowNs = System.nanoTime()
        if (lastFrameTimestampNs != 0L) {
            val deltaSec = (nowNs - lastFrameTimestampNs) / 1_000_000_000f
            if (deltaSec > 0.0001f) {
                val instantFps = 1f / deltaSec
                smoothedFps = if (smoothedFps == 0f) {
                    instantFps
                } else {
                    smoothedFps * (1f - alpha) + instantFps * alpha
                }
            }
        }
        lastFrameTimestampNs = nowNs

        smoothedPreprocessMs = if (totalFramesProcessed == 0L) {
            preprocessMs
        } else {
            smoothedPreprocessMs * (1f - alpha) + preprocessMs * alpha
        }

        smoothedInferenceMs = if (totalFramesProcessed == 0L) {
            inferenceMs
        } else {
            smoothedInferenceMs * (1f - alpha) + inferenceMs * alpha
        }

        totalFramesProcessed++

        return TelemetrySnapshot(
            fps = smoothedFps,
            preprocessMs = smoothedPreprocessMs,
            inferenceMs = smoothedInferenceMs,
            processedFrames = totalFramesProcessed,
            skippedFrames = totalFramesSkipped
        )
    }

    @Synchronized
    fun reset() {
        lastFrameTimestampNs = 0L
        smoothedFps = 0f
        smoothedPreprocessMs = 0f
        smoothedInferenceMs = 0f
        totalFramesProcessed = 0L
        totalFramesSkipped = 0L
    }
}

data class TelemetrySnapshot(
    val fps: Float = 0f,
    val preprocessMs: Float = 0f,
    val inferenceMs: Float = 0f,
    val processedFrames: Long = 0L,
    val skippedFrames: Long = 0L
)
