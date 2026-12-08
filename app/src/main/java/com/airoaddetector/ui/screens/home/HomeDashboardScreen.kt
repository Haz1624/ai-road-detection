package com.airoaddetector.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.airoaddetector.AppContainer
import com.airoaddetector.ui.components.MetricCard
import com.airoaddetector.ui.navigation.AppDestination
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent

@Composable
fun HomeDashboardScreen(
    container: AppContainer,
    onNavigate: (AppDestination) -> Unit
) {
    val activeModel by container.modelRegistryRepository.activeModel.collectAsState()
    val totalDetections by container.researchRepository.observeTotalDetections().collectAsState(initial = 0)
    val sessions by container.researchRepository.observeSessions().collectAsState(initial = emptyList())
    val totalClasses = container.labelRegistry.getAllClasses().size

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "AI Road Detector",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "YOLO11 & YOLOv8 Real-Time Intelligent Transportation Research Suite",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            Button(
                onClick = { onNavigate(AppDestination.LiveDetection) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.Videocam, contentDescription = null)
                Spacer(Modifier.padding(horizontal = 6.dp))
                Text("Launch Live Road Detection", style = MaterialTheme.typography.titleMedium)
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "ACTIVE MODEL",
                    value = activeModel.variant.code.uppercase(),
                    subtitle = "${activeModel.runtime.displayName} • ${activeModel.quantization.displayName}",
                    accent = CyanAccent400,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "TAXONOMY",
                    value = "$totalClasses",
                    subtitle = "Configurable road classes",
                    accent = EmeraldAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricCard(
                    title = "SESSIONS",
                    value = sessions.size.toString(),
                    subtitle = "Local Room DB",
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "RECORDS",
                    value = totalDetections.toString(),
                    subtitle = "Saved detections",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Text(
                text = "Research Modules",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        val quickLinks = listOf(
            Triple(AppDestination.ObjectClassification, Icons.Default.Category, "5 category groups • 64 configurable road classes"),
            Triple(AppDestination.TrafficCounting, Icons.Default.DirectionsCar, "11 vehicle/user counters • A↔B virtual counting line"),
            Triple(AppDestination.ModelSelection, Icons.Default.Memory, "YOLO11 (n–x) & YOLOv8 (n–x) • TFLite, ONNX, INT8"),
            Triple(AppDestination.ModelComparison, Icons.Default.CompareArrows, "YOLO11 vs YOLOv8 • FPS, Latency, mAP (Ground Truth)"),
            Triple(AppDestination.ResearchAnalytics, Icons.Default.Analytics, "Category distributions, hourly volume & latency charts"),
            Triple(AppDestination.DetectionHistory, Icons.Default.History, "Browse local Room sessions and detection logs"),
            Triple(AppDestination.ExportData, Icons.Default.Download, "CSV, JSON, Excel-CSV, annotated images & MP4 video"),
            Triple(AppDestination.Settings, Icons.Default.Settings, "Delegates (GPU/NNAPI), privacy, GPS & theme")
        )

        items(quickLinks.size) { index ->
            val (dest, icon, desc) = quickLinks[index]
            ModuleRowCard(
                title = dest.title,
                description = desc,
                icon = icon,
                onClick = { onNavigate(dest) }
            )
        }
    }
}

@Composable
private fun ModuleRowCard(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
