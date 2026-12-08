package com.airoaddetector.ui.screens.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.airoaddetector.AppContainer
import com.airoaddetector.domain.model.CategoryGroup
import com.airoaddetector.domain.model.CounterBucket
import com.airoaddetector.ui.components.BarChartEntry
import com.airoaddetector.ui.components.HorizontalBarChartCard
import com.airoaddetector.ui.components.LineVolumeChartCard
import com.airoaddetector.ui.components.MetricCard
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import com.airoaddetector.ui.theme.VioletAccent
import java.util.Locale

@Composable
fun ResearchAnalyticsScreen(container: AppContainer) {
    val totalDetections by container.researchRepository.observeTotalDetections().collectAsState(initial = 0)
    val recentDetections by container.researchRepository.observeRecentDetections(500).collectAsState(initial = emptyList())
    val benchmarks by container.researchRepository.observeBenchmarks().collectAsState(initial = emptyList())
    val countingSnapshot by container.lineCounter.snapshot.collectAsState()
    val hourlyStats by container.lineCounter.hourlyStats.collectAsState()

    val vehicleCount = recentDetections.count { it.categoryGroup == CategoryGroup.VEHICLES.name }
        .coerceAtLeast(countingSnapshot.totalVolume - (countingSnapshot.countsByBucket[CounterBucket.PEDESTRIANS]?.total ?: 0))
    val pedestrianCount = recentDetections.count { it.objectCategory.equals("Pedestrian", ignoreCase = true) }
        .coerceAtLeast(countingSnapshot.countsByBucket[CounterBucket.PEDESTRIANS]?.total ?: 0)

    val avgInfMs = if (recentDetections.isNotEmpty()) {
        recentDetections.map { it.inferenceTimeMs }.average().toFloat()
    } else {
        benchmarks.firstOrNull()?.avgInferenceMs ?: 0f
    }
    val avgFps = if (avgInfMs > 0f) 1000f / avgInfMs else (benchmarks.firstOrNull()?.avgFps ?: 0f)

    // Objects Detected by Category (combining Room records or live counter buckets)
    val categoryBars: List<BarChartEntry> = if (recentDetections.isNotEmpty()) {
        recentDetections.groupingBy { it.objectCategory }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(8)
            .map { (cat, count) ->
                BarChartEntry(cat, count.toFloat(), CyanAccent400)
            }
    } else {
        countingSnapshot.countsByBucket.values
            .filter { it.total > 0 }
            .sortedByDescending { it.total }
            .map { BarChartEntry(it.bucket.displayName, it.total.toFloat(), EmeraldAccent) }
    }

    // Confidence Distribution Histogram (5 bins from 0.0 to 1.0)
    val confidenceBins = listOf(
        "0.00 – 0.25" to recentDetections.count { it.confidenceScore < 0.25f },
        "0.25 – 0.50" to recentDetections.count { it.confidenceScore in 0.25f..0.4999f },
        "0.50 – 0.70" to recentDetections.count { it.confidenceScore in 0.50f..0.6999f },
        "0.70 – 0.85" to recentDetections.count { it.confidenceScore in 0.70f..0.8499f },
        "0.85 – 1.00" to recentDetections.count { it.confidenceScore >= 0.85f }
    ).filter { it.second > 0 }
        .map { (label, cnt) -> BarChartEntry(label, cnt.toFloat(), VioletAccent) }

    // Hourly traffic volume points
    val hourlyPoints = hourlyStats.entries.sortedBy { it.key }.map { (h, vol) ->
        String.format(Locale.US, "%02d:00", h) to vol.toFloat()
    }

    // YOLO11 vs YOLOv8 benchmark summary bars
    val modelComparisonBars = benchmarks.take(6).map { run ->
        val color = if (run.modelName.startsWith("YOLO11")) CyanAccent400 else EmeraldAccent
        BarChartEntry(run.modelName, run.avgFps, color)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(text = "Research Analytics Dashboard", style = MaterialTheme.typography.headlineMedium)
            Text(
                text = "Real-time and persisted road object distributions, hourly traffic volume, and YOLO11 vs YOLOv8 performance.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "TOTAL OBJECTS",
                    value = maxOf(totalDetections, countingSnapshot.totalVolume).toString(),
                    accent = CyanAccent400,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "VEHICLES",
                    value = vehicleCount.toString(),
                    accent = EmeraldAccent,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "PEDESTRIANS",
                    value = pedestrianCount.toString(),
                    accent = Color(0xFF38BDF8),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "AVG FPS",
                    value = String.format(Locale.US, "%.1f", avgFps),
                    subtitle = "Measured on device",
                    accent = EmeraldAccent,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "AVG INFERENCE",
                    value = String.format(Locale.US, "%.1f ms", avgInfMs),
                    subtitle = "Model latency",
                    accent = AmberAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            HorizontalBarChartCard(
                title = "Objects Detected by Category",
                entries = categoryBars,
                emptyMessage = "Start a detection session to populate category distributions."
            )
        }

        item {
            LineVolumeChartCard(
                title = "Traffic Volume Over Time (Hourly)",
                points = hourlyPoints,
                lineColor = CyanAccent400,
                emptyMessage = "Crossings across the virtual counting line will plot hourly traffic volume here."
            )
        }

        item {
            HorizontalBarChartCard(
                title = "Detection Confidence Distribution",
                entries = confidenceBins,
                emptyMessage = "Recorded detection confidence scores will populate this histogram."
            )
        }

        item {
            HorizontalBarChartCard(
                title = "YOLO11 vs YOLOv8 FPS Performance",
                entries = modelComparisonBars,
                valueFormatter = { String.format(Locale.US, "%.1f FPS", it) },
                emptyMessage = "Run paired benchmarks in Model Performance Comparison to plot YOLO11 vs YOLOv8 results."
            )
        }
    }
}
