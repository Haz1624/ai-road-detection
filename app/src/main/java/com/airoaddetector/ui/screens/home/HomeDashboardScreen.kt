package com.airoaddetector.ui.screens.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airoaddetector.AppContainer
import com.airoaddetector.R
import com.airoaddetector.ui.components.MetricCard
import com.airoaddetector.ui.navigation.AppDestination
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import com.airoaddetector.ui.theme.SlateNavy950
import com.airoaddetector.ui.theme.VioletAccent

@Composable
fun HomeDashboardScreen(
    container: AppContainer,
    onNavigate: (AppDestination) -> Unit
) {
    val activeModel by container.modelRegistryRepository.activeModel.collectAsState()
    val totalDetections by container.researchRepository.observeTotalDetections().collectAsState(initial = 0)
    val sessions by container.researchRepository.observeSessions().collectAsState(initial = emptyList())
    val totalClasses = container.labelRegistry.getAllClasses().size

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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Branded Hero Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SlateNavy950)
                                .border(
                                    width = 1.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            CyanAccent400.copy(alpha = 0.45f),
                                            EmeraldAccent.copy(alpha = 0.45f)
                                        )
                                    ),
                                    shape = RoundedCornerShape(14.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = "PEDVISION brand icon",
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = EmeraldAccent.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, EmeraldAccent.copy(alpha = 0.35f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(EmeraldAccent)
                                    )
                                    Text(
                                        text = "ON-DEVICE • REAL-TIME",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EmeraldAccent,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                            }

                            Text(
                                text = "AI Road Detector",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Text(
                        text = "YOLO11 & YOLOv8 Real-Time Intelligent Transportation Research Suite",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Gradient Cyan -> Emerald Primary CTA Button
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(CyanAccent400, EmeraldAccent)
                                )
                            )
                            .clickable { onNavigate(AppDestination.LiveDetection) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = null,
                                tint = SlateNavy950
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Launch Live Road Detection",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = SlateNavy950
                            )
                        }
                    }
                }
            }
        }

        // KPI Metrics Grid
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
                    accent = VioletAccent,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "RECORDS",
                    value = totalDetections.toString(),
                    subtitle = "Saved detections",
                    accent = AmberAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Research Modules Header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Research Modules",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${quickLinks.size} modules",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
