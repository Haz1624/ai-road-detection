package com.airoaddetector.ui.screens.comparison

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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp
import com.airoaddetector.AppContainer
import com.airoaddetector.data.local.BenchmarkRunEntity
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.ui.components.BarChartEntry
import com.airoaddetector.ui.components.HorizontalBarChartCard
import com.airoaddetector.ui.components.MetricComparisonRow
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import kotlinx.coroutines.launch
import java.util.Locale

private enum class ComparisonPair(
    val label: String,
    val yolo11: ModelVariant,
    val yolov8: ModelVariant
) {
    NANO("YOLO11n vs YOLOv8n", ModelVariant.YOLO11N, ModelVariant.YOLOV8N),
    SMALL("YOLO11s vs YOLOv8s", ModelVariant.YOLO11S, ModelVariant.YOLOV8S),
    MEDIUM("YOLO11m vs YOLOv8m", ModelVariant.YOLO11M, ModelVariant.YOLOV8M)
}

@Composable
fun ModelComparisonScreen(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val benchmarks by container.researchRepository.observeBenchmarks().collectAsState(initial = emptyList())
    val models by container.modelRegistryRepository.availableModels.collectAsState()
    val config by container.settingsRepository.runtimeConfig.collectAsState()

    var selectedPair by remember { mutableStateOf(ComparisonPair.NANO) }
    var isRunning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val latestYolo11 = benchmarks.firstOrNull { it.modelId.startsWith(selectedPair.yolo11.code) }
    val latestYolov8 = benchmarks.firstOrNull { it.modelId.startsWith(selectedPair.yolov8.code) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                text = "YOLO11 vs YOLOv8 Comparison",
                style = MaterialTheme.typography.headlineMedium
            )
            Text(
                text = "Hardware-measured FPS, latency, RAM, CPU & battery drain. Precision, Recall, F1, mAP@0.5, and mAP@0.5:0.95 require ground-truth annotations.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Comparison Pair Selector (n / s / m)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ComparisonPair.entries.forEach { pair ->
                    FilterChip(
                        selected = selectedPair == pair,
                        onClick = { selectedPair = pair },
                        label = { Text(pair.label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }
        }

        // Run Paired On-Device Benchmark Button
        item {
            Button(
                onClick = {
                    if (isRunning) return@Button
                    val spec11 = models.firstOrNull { it.variant == selectedPair.yolo11 && it.isAvailableOnDevice }
                        ?: models.firstOrNull { it.variant == selectedPair.yolo11 }
                    val spec8 = models.firstOrNull { it.variant == selectedPair.yolov8 && it.isAvailableOnDevice }
                        ?: models.firstOrNull { it.variant == selectedPair.yolov8 }

                    if (spec11 == null || spec8 == null) {
                        statusMessage = "Model specs not found in registry."
                        return@Button
                    }

                    isRunning = true
                    statusMessage = "Running on-device profiler (${config.inputResolution.label}, ${config.preferredDelegate.displayName})..."
                    scope.launch {
                        val res11 = container.benchmarkRunner.runBenchmark(
                            spec = spec11,
                            inputResolution = config.inputResolution.size,
                            delegate = config.preferredDelegate
                        )
                        val res8 = container.benchmarkRunner.runBenchmark(
                            spec = spec8,
                            inputResolution = config.inputResolution.size,
                            delegate = config.preferredDelegate
                        )
                        val msg11 = res11.fold(
                            onSuccess = { "${it.modelName}: ${String.format(Locale.US, "%.1f", it.avgFps)} FPS (${String.format(Locale.US, "%.1f", it.avgInferenceMs)}ms)" },
                            onFailure = { "${spec11.variant.code.uppercase()}: ${it.localizedMessage}" }
                        )
                        val msg8 = res8.fold(
                            onSuccess = { "${it.modelName}: ${String.format(Locale.US, "%.1f", it.avgFps)} FPS (${String.format(Locale.US, "%.1f", it.avgInferenceMs)}ms)" },
                            onFailure = { "${spec8.variant.code.uppercase()}: ${it.localizedMessage}" }
                        )
                        statusMessage = "$msg11\n$msg8"
                        isRunning = false
                    }
                },
                enabled = !isRunning,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isRunning) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Profiling on Device...")
                } else {
                    Text("Run ${selectedPair.label} Benchmark")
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

        // Side-by-Side Comparison Report Card
        item {
            ComparisonReportCard(
                leftTitle = selectedPair.yolo11.code.uppercase(),
                rightTitle = selectedPair.yolov8.code.uppercase(),
                left = latestYolo11,
                right = latestYolov8
            )
        }

        // FPS Comparison Chart
        item {
            val fpsEntries = buildList {
                latestYolo11?.let { add(BarChartEntry(it.modelName, it.avgFps, CyanAccent400)) }
                latestYolov8?.let { add(BarChartEntry(it.modelName, it.avgFps, EmeraldAccent)) }
            }
            HorizontalBarChartCard(
                title = "FPS Comparison (Higher is Better)",
                entries = fpsEntries,
                valueFormatter = { String.format(Locale.US, "%.1f FPS", it) },
                emptyMessage = "Run a benchmark with exported YOLO11 & YOLOv8 binaries to compare FPS."
            )
        }

        // Inference Time Comparison Chart
        item {
            val latencyEntries = buildList {
                latestYolo11?.let { add(BarChartEntry(it.modelName, it.avgInferenceMs, CyanAccent400)) }
                latestYolov8?.let { add(BarChartEntry(it.modelName, it.avgInferenceMs, AmberAccent)) }
            }
            HorizontalBarChartCard(
                title = "Average Inference Time (Lower is Better)",
                entries = latencyEntries,
                valueFormatter = { String.format(Locale.US, "%.1f ms", it) },
                emptyMessage = "Run a benchmark to measure on-device inference latency."
            )
        }

        // Recent Benchmark History
        if (benchmarks.isNotEmpty()) {
            item {
                Text(text = "Recorded Benchmark Runs", style = MaterialTheme.typography.titleLarge)
            }
            items(benchmarks, key = { it.benchmarkId }) { run ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = "${run.modelName} • ${run.inputResolution}×${run.inputResolution}", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = String.format(
                                Locale.US,
                                "FPS: %.1f • Avg: %.1fms • P95: %.1fms • RAM: %.1fMB • CPU: %.1f%% • %s",
                                run.avgFps,
                                run.avgInferenceMs,
                                run.p95InferenceMs,
                                run.peakMemoryMb,
                                run.cpuUsagePercent,
                                run.delegate
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ComparisonReportCard(
    leftTitle: String,
    rightTitle: String,
    left: BenchmarkRunEntity?,
    right: BenchmarkRunEntity?
) {
    fun fmt(v: Float?, pattern: String): String =
        if (v != null) String.format(Locale.US, pattern, v) else "—"

    fun fmtGt(v: Float?): String =
        if (v != null) String.format(Locale.US, "%.3f", v) else "GT Req."

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = "Experimental Comparison Report", style = MaterialTheme.typography.titleMedium)
            MetricComparisonRow("Metric", leftTitle, rightTitle)
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            MetricComparisonRow("Average FPS", fmt(left?.avgFps, "%.1f"), fmt(right?.avgFps, "%.1f"))
            MetricComparisonRow("Avg Inference (ms)", fmt(left?.avgInferenceMs, "%.1f"), fmt(right?.avgInferenceMs, "%.1f"))
            MetricComparisonRow("P95 Inference (ms)", fmt(left?.p95InferenceMs, "%.1f"), fmt(right?.p95InferenceMs, "%.1f"))
            MetricComparisonRow("Model Size (MB)", fmt(left?.modelSizeMb, "%.2f"), fmt(right?.modelSizeMb, "%.2f"))
            MetricComparisonRow("Peak RAM (MB)", fmt(left?.peakMemoryMb, "%.1f"), fmt(right?.peakMemoryMb, "%.1f"))
            MetricComparisonRow("CPU Usage (%)", fmt(left?.cpuUsagePercent, "%.1f%%"), fmt(right?.cpuUsagePercent, "%.1f%%"))
            MetricComparisonRow("Battery Drain (mAh)", fmt(left?.batteryDrainMah, "%.2f"), fmt(right?.batteryDrainMah, "%.2f"))
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            MetricComparisonRow("Precision", fmtGt(left?.precision), fmtGt(right?.precision))
            MetricComparisonRow("Recall", fmtGt(left?.recall), fmtGt(right?.recall))
            MetricComparisonRow("F1-Score", fmtGt(left?.f1Score), fmtGt(right?.f1Score))
            MetricComparisonRow("mAP@0.5", fmtGt(left?.map50), fmtGt(right?.map50))
            MetricComparisonRow("mAP@0.5:0.95", fmtGt(left?.map50To95), fmtGt(right?.map50To95))
        }
    }
}
