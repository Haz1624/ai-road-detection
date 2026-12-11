package com.airoaddetector.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.airoaddetector.AppContainer
import com.airoaddetector.domain.model.HardwareDelegate
import com.airoaddetector.ui.theme.AlertRedAccent
import com.airoaddetector.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    container: AppContainer,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val config by container.settingsRepository.runtimeConfig.collectAsState()
    val scope = rememberCoroutineScope()
    var deleteMessage by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(text = "Application Settings", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Hardware acceleration, privacy controls, display theme, and local data management.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Theme Selection
        item {
            SettingSectionCard(title = "Appearance (Material 3)") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.name) }
                        )
                    }
                }
            }
        }

        // Hardware Delegate Selection
        item {
            SettingSectionCard(title = "Inference Acceleration Delegate") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HardwareDelegate.entries.forEach { delegate ->
                        FilterChip(
                            selected = config.preferredDelegate == delegate,
                            onClick = {
                                container.settingsRepository.updateConfig {
                                    it.copy(preferredDelegate = delegate)
                                }
                            },
                            label = { Text(delegate.name) }
                        )
                    }
                }
            }
        }

        // Overlay & Vehicle Mode Toggles
        item {
            SettingSectionCard(title = "Overlay & Vehicle Operation") {
                ToggleRow(
                    label = "Show Bounding Boxes",
                    checked = config.showBoundingBoxes,
                    onCheckedChange = { v ->
                        container.settingsRepository.updateConfig { it.copy(showBoundingBoxes = v) }
                    }
                )
                ToggleRow(
                    label = "Show Tracking IDs",
                    checked = config.showTrackIds,
                    onCheckedChange = { v ->
                        container.settingsRepository.updateConfig { it.copy(showTrackIds = v) }
                    }
                )
                ToggleRow(
                    label = "Show Virtual Counting Line",
                    checked = config.showVirtualCountingLine,
                    onCheckedChange = { v ->
                        container.settingsRepository.updateConfig { it.copy(showVirtualCountingLine = v) }
                    }
                )
                ToggleRow(
                    label = "Detect Malaysian License Plates (JPJ OCR)",
                    checked = config.enableMalaysiaPlateDetection,
                    onCheckedChange = { v ->
                        container.settingsRepository.updateConfig { it.copy(enableMalaysiaPlateDetection = v) }
                    }
                )
                ToggleRow(
                    label = "Keep Screen On in Vehicle Mode",
                    checked = config.keepScreenOnInVehicleMode,
                    onCheckedChange = { v ->
                        container.settingsRepository.updateConfig { it.copy(keepScreenOnInVehicleMode = v) }
                    }
                )
            }
        }

        // Security & Privacy (Section 14)
        item {
            SettingSectionCard(title = "Security & Privacy") {
                Text(
                    text = "All camera frames and AI inference run 100% locally on-device. Video is never uploaded automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ToggleRow(
                    label = "Store GPS Coordinates with Detections (Opt-In)",
                    checked = config.enableGpsTagging,
                    onCheckedChange = { v ->
                        container.settingsRepository.updateConfig { it.copy(enableGpsTagging = v) }
                    }
                )
                Button(
                    onClick = {
                        scope.launch {
                            container.researchRepository.deleteAllResearchData()
                            deleteMessage = "All local research sessions, detections, and benchmarks deleted."
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AlertRedAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Delete All Local Research Data")
                }
                deleteMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
