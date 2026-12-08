package com.airoaddetector.ui.screens.detection

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.airoaddetector.AppContainer
import com.airoaddetector.domain.model.CameraLensOption
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.DetectionRunState
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.FrameDetectionResult
import com.airoaddetector.domain.model.InputResolution
import com.airoaddetector.domain.model.VirtualCountingLine
import com.airoaddetector.domain.model.YoloModelSpec
import com.airoaddetector.domain.repository.ModelRegistryRepository
import com.airoaddetector.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class LiveDetectionUiState(
    val runState: DetectionRunState = DetectionRunState.IDLE,
    val latestFrame: FrameDetectionResult? = null,
    val countingLine: VirtualCountingLine = VirtualCountingLine(),
    val cameraError: String? = null,
    val showControlsSheet: Boolean = false,
    val offlinePreviewBitmap: Bitmap? = null,
    val offlineProgress: Float? = null,
    val isAnalyzingOffline: Boolean = false,
    val offlineStatusMessage: String? = null
)

class LiveDetectionViewModel(
    private val modelRegistry: ModelRegistryRepository,
    private val settingsRepository: SettingsRepository
) : ViewModel() {

    val activeModel: StateFlow<YoloModelSpec> = modelRegistry.activeModel
    val runtimeConfig: StateFlow<DetectorRuntimeConfig> = settingsRepository.runtimeConfig

    private val _uiState = MutableStateFlow(LiveDetectionUiState())
    val uiState: StateFlow<LiveDetectionUiState> = _uiState.asStateFlow()

    fun startDetection() {
        _uiState.update { it.copy(runState = DetectionRunState.RUNNING, cameraError = null) }
    }

    fun pauseDetection() {
        _uiState.update { it.copy(runState = DetectionRunState.PAUSED) }
    }

    fun stopDetection() {
        _uiState.update {
            it.copy(
                runState = DetectionRunState.IDLE,
                latestFrame = it.latestFrame?.copy(trackedObjects = emptyList(), isDetectorActive = false)
            )
        }
    }

    fun toggleControlsSheet(show: Boolean) {
        _uiState.update { it.copy(showControlsSheet = show) }
    }

    fun toggleCameraLens() {
        settingsRepository.updateConfig { cfg ->
            cfg.copy(
                lens = if (cfg.lens == CameraLensOption.REAR) {
                    CameraLensOption.FRONT
                } else {
                    CameraLensOption.REAR
                }
            )
        }
    }

    fun quickToggleYoloFamily() {
        modelRegistry.switchToCounterpartFamily()
    }

    fun setOperatingMode(mode: CameraOperatingMode) {
        settingsRepository.updateConfig { it.copy(mode = mode) }
        val isOffline = mode == CameraOperatingMode.IMAGE_DETECTION ||
            mode == CameraOperatingMode.RECORDED_VIDEO_ANALYSIS
        _uiState.update {
            if (isOffline) {
                it.copy(
                    runState = DetectionRunState.IDLE,
                    cameraError = null,
                    offlineProgress = null,
                    isAnalyzingOffline = false
                )
            } else {
                it.copy(
                    offlinePreviewBitmap = null,
                    offlineProgress = null,
                    isAnalyzingOffline = false,
                    offlineStatusMessage = null
                )
            }
        }
    }

    fun setInputResolution(resolution: InputResolution) {
        settingsRepository.updateConfig { it.copy(inputResolution = resolution) }
    }

    fun setConfidenceThreshold(value: Float) {
        settingsRepository.updateConfig { it.copy(confidenceThreshold = value.coerceIn(0.05f, 0.95f)) }
    }

    fun setIouThreshold(value: Float) {
        settingsRepository.updateConfig { it.copy(iouThreshold = value.coerceIn(0.10f, 0.90f)) }
    }

    fun setFrameSkipInterval(skip: Int) {
        settingsRepository.updateConfig { it.copy(frameSkipInterval = skip.coerceIn(0, 5)) }
    }

    fun onFrameResult(result: FrameDetectionResult) {
        _uiState.update { it.copy(latestFrame = result, cameraError = null) }
    }

    fun onCameraError(message: String) {
        _uiState.update { it.copy(cameraError = message) }
    }

    fun setOfflineAnalyzing(analyzing: Boolean, statusMessage: String? = null) {
        _uiState.update {
            it.copy(
                isAnalyzingOffline = analyzing,
                runState = if (analyzing) DetectionRunState.RUNNING else DetectionRunState.IDLE,
                offlineStatusMessage = statusMessage ?: it.offlineStatusMessage,
                cameraError = null
            )
        }
    }

    fun updateOfflineFrame(
        bitmap: Bitmap,
        result: FrameDetectionResult,
        progress: Float? = null,
        statusMessage: String? = null
    ) {
        _uiState.update {
            it.copy(
                offlinePreviewBitmap = bitmap,
                latestFrame = result,
                offlineProgress = progress,
                offlineStatusMessage = statusMessage ?: it.offlineStatusMessage,
                cameraError = null
            )
        }
    }

    fun setOfflineStatus(message: String?) {
        _uiState.update { it.copy(offlineStatusMessage = message) }
    }

    fun clearOfflineState() {
        _uiState.update {
            it.copy(
                runState = DetectionRunState.IDLE,
                offlinePreviewBitmap = null,
                offlineProgress = null,
                isAnalyzingOffline = false,
                offlineStatusMessage = null,
                latestFrame = null
            )
        }
    }

    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LiveDetectionViewModel(
                modelRegistry = container.modelRegistryRepository,
                settingsRepository = container.settingsRepository
            ) as T
        }
    }
}
