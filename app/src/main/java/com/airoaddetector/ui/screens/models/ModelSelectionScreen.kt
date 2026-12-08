package com.airoaddetector.ui.screens.models

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.airoaddetector.AppContainer
import com.airoaddetector.domain.model.LabelScheme
import com.airoaddetector.domain.model.ModelFamily
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.EmeraldAccent
import kotlinx.coroutines.launch

@Composable
fun ModelSelectionScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val models by container.modelRegistryRepository.availableModels.collectAsState()
    val activeModel by container.modelRegistryRepository.activeModel.collectAsState()
    val config by container.settingsRepository.runtimeConfig.collectAsState()
    val engineStatus by container.detectorEngineManager.status.collectAsState()

    var selectedFamily by remember { mutableStateOf<ModelFamily?>(null) }
    var importScheme by remember { mutableStateOf(LabelScheme.COCO_80) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        var filename = "custom_yolo11.tflite"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (cursor.moveToFirst() && nameIdx >= 0) {
                filename = cursor.getString(nameIdx) ?: filename
            }
        }
        val inferredVariant = ModelVariant.entries.firstOrNull {
            filename.contains(it.code, ignoreCase = true)
        } ?: ModelVariant.YOLO11N

        val importResult = container.modelRegistryRepository.importModelFromUri(
            uri = uri,
            displayFilename = filename,
            variant = inferredVariant,
            labelScheme = importScheme
        )
        importResult.fold(
            onSuccess = { spec ->
                scope.launch {
                    val loadRes = container.detectorEngineManager.loadModel(
                        spec = spec,
                        requestedInputSize = config.inputResolution.size,
                        delegate = config.preferredDelegate
                    )
                    feedbackMessage = "Imported '$filename': ${loadRes.message}"
                }
            },
            onFailure = { err ->
                feedbackMessage = "Import failed: ${err.localizedMessage}"
            }
        )
    }

    val filtered = remember(selectedFamily, models) {
        if (selectedFamily == null) models else models.filter { it.variant.family == selectedFamily }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = "AI Model Selection", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Load exported YOLO11 (n/s/m/l/x) and YOLOv8 (n/s/m/l/x) models in TFLite (FP16/INT8) or ONNX Runtime format.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Runtime import row so researchers can load exported .tflite / .onnx directly from storage
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { modelPickerLauncher.launch(arrayOf("*/*")) }
                ) {
                    Icon(Icons.Default.UploadFile, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Import .tflite / .onnx")
                }
                FilterChip(
                    selected = importScheme == LabelScheme.COCO_80,
                    onClick = { importScheme = LabelScheme.COCO_80 },
                    label = { Text("COCO-80") }
                )
                FilterChip(
                    selected = importScheme == LabelScheme.CUSTOM_ROAD_64,
                    onClick = { importScheme = LabelScheme.CUSTOM_ROAD_64 },
                    label = { Text("Road-64") }
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = feedbackMessage ?: engineStatus.statusMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = selectedFamily == null,
                onClick = { selectedFamily = null },
                label = { Text("All (${models.size})") }
            )
            ModelFamily.entries.forEach { family ->
                FilterChip(
                    selected = selectedFamily == family,
                    onClick = { selectedFamily = family },
                    label = { Text(family.displayName) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id }) { spec ->
                val isSelected = spec.id == activeModel.id
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            container.modelRegistryRepository.selectModel(spec.id)
                            scope.launch {
                                val loadRes = container.detectorEngineManager.loadModel(
                                    spec = spec,
                                    requestedInputSize = config.inputResolution.size,
                                    delegate = config.preferredDelegate
                                )
                                feedbackMessage = "${spec.variant.displayName}: ${loadRes.message}"
                            }
                        },
                    colors = CardDefaults.cardColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = spec.variant.displayName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "${spec.runtime.displayName} • ${spec.quantization.displayName} • ${spec.defaultInputSize}×${spec.defaultInputSize} • ~${spec.variant.approxParamsMillions}M params",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (spec.isAsset) spec.assetOrFilePath else "Imported: ${spec.assetOrFilePath.substringAfterLast('/')}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            color = if (spec.isAvailableOnDevice) {
                                EmeraldAccent.copy(alpha = 0.2f)
                            } else {
                                AmberAccent.copy(alpha = 0.2f)
                            },
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (spec.isAvailableOnDevice) "READY" else "EXPORT REQ",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (spec.isAvailableOnDevice) EmeraldAccent else AmberAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
