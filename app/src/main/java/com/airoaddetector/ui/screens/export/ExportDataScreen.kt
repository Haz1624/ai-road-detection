package com.airoaddetector.ui.screens.export

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import com.airoaddetector.data.local.ResearchSessionEntity
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun ExportDataScreen(container: AppContainer) {
    val sessions by container.researchRepository.observeSessions().collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()

    var selectedSession by remember { mutableStateOf<ResearchSessionEntity?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var exportedFiles by remember { mutableStateOf<List<File>>(container.dataExporter.listExportedFiles()) }

    fun refreshFiles() {
        exportedFiles = container.dataExporter.listExportedFiles()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(text = "Export Research Data", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Generate CSV, Excel-compatible UTF-8 CSV, or JSON bundles locally and share via Android FileProvider.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Session Filter Strip
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = selectedSession == null,
                    onClick = { selectedSession = null },
                    label = { Text("All Sessions (${sessions.size})") }
                )
                sessions.take(6).forEach { session ->
                    FilterChip(
                        selected = selectedSession?.sessionId == session.sessionId,
                        onClick = { selectedSession = session },
                        label = { Text("#${session.sessionId} ${session.modelName.take(12)}") }
                    )
                }
            }
        }

        // Export Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            val records = container.researchRepository.getDetectionsForSession(selectedSession?.sessionId)
                            container.dataExporter.exportCsv(selectedSession, records, excelCompatibleBom = false).fold(
                                onSuccess = { f ->
                                    statusMessage = "Exported ${records.size} records to ${f.name}"
                                    refreshFiles()
                                },
                                onFailure = { err -> statusMessage = "CSV export failed: ${err.localizedMessage}" }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("CSV")
                }

                Button(
                    onClick = {
                        scope.launch {
                            val records = container.researchRepository.getDetectionsForSession(selectedSession?.sessionId)
                            container.dataExporter.exportCsv(selectedSession, records, excelCompatibleBom = true).fold(
                                onSuccess = { f ->
                                    statusMessage = "Exported ${records.size} records (Excel UTF-8 BOM) to ${f.name}"
                                    refreshFiles()
                                },
                                onFailure = { err -> statusMessage = "Excel CSV export failed: ${err.localizedMessage}" }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Excel CSV")
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            val records = container.researchRepository.getDetectionsForSession(selectedSession?.sessionId)
                            container.dataExporter.exportJson(selectedSession, records).fold(
                                onSuccess = { f ->
                                    statusMessage = "Exported ${records.size} records to ${f.name}"
                                    refreshFiles()
                                },
                                onFailure = { err -> statusMessage = "JSON export failed: ${err.localizedMessage}" }
                            )
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("JSON")
                }
            }
        }

        statusMessage?.let { msg ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        item {
            Text(
                text = "Local Exports, Snapshots & MP4 Recordings (${exportedFiles.size})",
                style = MaterialTheme.typography.titleLarge
            )
        }

        if (exportedFiles.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "No exported files yet. Tap CSV, Excel CSV, or JSON above, or record video in Live Detection.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(exportedFiles, key = { it.absolutePath }) { file ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = file.name, style = MaterialTheme.typography.titleMedium)
                            val kb = file.length() / 1024f
                            Text(
                                text = String.format(Locale.US, "%s • %.1f KB", file.parentFile?.name ?: "local", kb),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { container.dataExporter.shareFile(file) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share File")
                        }
                    }
                }
            }
        }
    }
}
