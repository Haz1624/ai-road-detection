package com.airoaddetector.ui.screens.detection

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
    val showControlsSheet: Boolean = false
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
