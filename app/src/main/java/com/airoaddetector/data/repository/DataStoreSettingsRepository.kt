package com.airoaddetector.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.airoaddetector.domain.model.CameraLensOption
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.domain.model.InputResolution
import com.airoaddetector.domain.repository.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val Context.detectorSettingsStore: DataStore<Preferences> by preferencesDataStore(
    name = "ai_road_detector_settings"
)

/**
 * Persistent Jetpack DataStore implementation of [SettingsRepository] so thresholds,
 * resolution, hardware delegate, and privacy toggles survive app restarts.
 */
class DataStoreSettingsRepository(
    private val context: Context
) : SettingsRepository {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object Keys {
        val MODE = stringPreferencesKey("mode")
        val LENS = stringPreferencesKey("lens")
        val INPUT_RES = intPreferencesKey("input_resolution")
        val CONF_THRESH = floatPreferencesKey("confidence_threshold")
        val IOU_THRESH = floatPreferencesKey("iou_threshold")
        val FRAME_SKIP = intPreferencesKey("frame_skip_interval")
        val DELEGATE = stringPreferencesKey("preferred_delegate")
        val ENABLE_GPS = booleanPreferencesKey("enable_gps_tagging")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on_vehicle")
        val SHOW_BOXES = booleanPreferencesKey("show_bounding_boxes")
        val SHOW_TRACK_IDS = booleanPreferencesKey("show_track_ids")
        val SHOW_LINE = booleanPreferencesKey("show_counting_line")
        val ENABLE_MY_PLATE = booleanPreferencesKey("enable_malaysia_plate")
    }

    private val _runtimeConfig = MutableStateFlow(DetectorRuntimeConfig())
    override val runtimeConfig: StateFlow<DetectorRuntimeConfig> = _runtimeConfig.asStateFlow()

    init {
        ioScope.launch {
            val prefs = runCatching { context.detectorSettingsStore.data.first() }.getOrNull()
                ?: return@launch
            _runtimeConfig.value = DetectorRuntimeConfig(
                mode = prefs[Keys.MODE]?.let { name ->
                    CameraOperatingMode.entries.firstOrNull { it.name == name }
                } ?: CameraOperatingMode.LIVE_DETECTION,
                lens = prefs[Keys.LENS]?.let { name ->
                    CameraLensOption.entries.firstOrNull { it.name == name }
                } ?: CameraLensOption.REAR,
                inputResolution = prefs[Keys.INPUT_RES]?.let { sz ->
                    InputResolution.entries.firstOrNull { it.size == sz }
                } ?: InputResolution.RES_640,
                confidenceThreshold = prefs[Keys.CONF_THRESH] ?: 0.35f,
                iouThreshold = prefs[Keys.IOU_THRESH] ?: 0.45f,
                frameSkipInterval = prefs[Keys.FRAME_SKIP] ?: 0,
                preferredDelegate = prefs[Keys.DELEGATE]?.let { name ->
                    HardwareDelegate.entries.firstOrNull { it.name == name }
                } ?: HardwareDelegate.GPU,
                enableGpsTagging = prefs[Keys.ENABLE_GPS] ?: false,
                keepScreenOnInVehicleMode = prefs[Keys.KEEP_SCREEN_ON] ?: true,
                showBoundingBoxes = prefs[Keys.SHOW_BOXES] ?: true,
                showTrackIds = prefs[Keys.SHOW_TRACK_IDS] ?: true,
                showVirtualCountingLine = prefs[Keys.SHOW_LINE] ?: true,
                enableMalaysiaPlateDetection = prefs[Keys.ENABLE_MY_PLATE] ?: true
            )
        }
    }

    override fun updateConfig(transform: (DetectorRuntimeConfig) -> DetectorRuntimeConfig) {
        var updated = _runtimeConfig.value
        _runtimeConfig.update { current ->
            transform(current).also { updated = it }
        }
        ioScope.launch {
            context.detectorSettingsStore.edit { prefs ->
                prefs[Keys.MODE] = updated.mode.name
                prefs[Keys.LENS] = updated.lens.name
                prefs[Keys.INPUT_RES] = updated.inputResolution.size
                prefs[Keys.CONF_THRESH] = updated.confidenceThreshold
                prefs[Keys.IOU_THRESH] = updated.iouThreshold
                prefs[Keys.FRAME_SKIP] = updated.frameSkipInterval
                prefs[Keys.DELEGATE] = updated.preferredDelegate.name
                prefs[Keys.ENABLE_GPS] = updated.enableGpsTagging
                prefs[Keys.KEEP_SCREEN_ON] = updated.keepScreenOnInVehicleMode
                prefs[Keys.SHOW_BOXES] = updated.showBoundingBoxes
                prefs[Keys.SHOW_TRACK_IDS] = updated.showTrackIds
                prefs[Keys.SHOW_LINE] = updated.showVirtualCountingLine
                prefs[Keys.ENABLE_MY_PLATE] = updated.enableMalaysiaPlateDetection
            }
        }
    }
}
