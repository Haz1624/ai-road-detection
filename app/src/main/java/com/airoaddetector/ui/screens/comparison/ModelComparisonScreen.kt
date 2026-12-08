package com.airoaddetector.ui.screens.comparison

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val benchmarks by container.researchRepository.observeBenchmarks().collectAsState(initial = emptyList())
    val models by container.modelRegistryRepository.availableModels.collectAsState()
    val config by container.settingsRepository.runtimeConfig.collectAsState()

    var selectedPair by remember { mutableStateOf(ComparisonPair.NANO) }
    var isRunning by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val readyModels = remember(models) { models.filter { it.isAvailableOnDevice } }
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
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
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

        // Benchmark Actions: Paired Run, All Ready Models Study, and CSV/Markdown Export
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Profiling on Device...")
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run ${selectedPair.label} Benchmark", fontWeight = FontWeight.SemiBold)
                    }
                }

                // Multi-Model Study: Run All Ready Models sequentially (FP32 ONNX vs INT8 LiteRT & YOLO11 vs YOLOv8)
                Button(
                    onClick = {
                        if (isRunning) return@Button
                        if (readyModels.isEmpty()) {
                            statusMessage = "No ready models available on device. Place or import .onnx / .tflite binaries first."
                            return@Button
                        }

                        isRunning = true
                        scope.launch {
                            val lines = mutableListOf<String>()
                            readyModels.forEachIndexed { index, spec ->
                                statusMessage = "Multi-model study (${index + 1}/${readyModels.size}): Profiling ${spec.variant.displayName} (${spec.runtime.name} ${spec.quantization.name})..."
                                val res = container.benchmarkRunner.runBenchmark(
                                    spec = spec,
                                    inputResolution = config.inputResolution.size,
                                    delegate = config.preferredDelegate
                                )
                                lines += res.fold(
                                    onSuccess = {
                                        "${it.modelName}: ${String.format(Locale.US, "%.1f", it.avgFps)} FPS • ${String.format(Locale.US, "%.1f", it.avgInferenceMs)}ms"
                                    },
                                    onFailure = {
                                        "${spec.variant.displayName} (${spec.runtime.name} ${spec.quantization.name}): ${it.localizedMessage ?: "Failed"}"
                                    }
                                )
                            }
                            statusMessage = "Completed ${readyModels.size}-model study:\n" + lines.joinToString("\n")
                            isRunning = false
                        }
                    },
                    enabled = !isRunning && readyModels.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EmeraldAccent,
                        contentColor = Color(0xFF0B1220)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Run All Ready Models (${readyModels.size})",
                        fontWeight = FontWeight.Bold
                    )
                }

                // Export Recorded Benchmark Runs to CSV & Markdown and open Android Share Sheet
                OutlinedButton(
                    onClick = {
                        if (benchmarks.isEmpty()) {
                            statusMessage = "Run at least one benchmark before exporting a report."
                            return@OutlinedButton
                        }
                        scope.launch {
                            val exportResult = withContext(Dispatchers.IO) {
                                runCatching {
                                    val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
                                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                                    val csvFile = File(exportsDir, "benchmark_report_$stamp.csv")
                                    val mdFile = File(exportsDir, "benchmark_report_$stamp.md")

                                    csvFile.writeText(formatBenchmarksAsCsv(benchmarks), Charsets.UTF_8)
                                    mdFile.writeText(formatBenchmarksAsMarkdown(benchmarks), Charsets.UTF_8)
                                    Pair(csvFile, mdFile)
                                }
                            }
                            exportResult.fold(
                                onSuccess = { (csvFile, mdFile) ->
                                    statusMessage = "Exported ${benchmarks.size} runs:\n• ${csvFile.name}\n• ${mdFile.name}"
                                    container.dataExporter.shareFile(mdFile)
                                },
                                onFailure = { err ->
                                    statusMessage = "Export failed: ${err.localizedMessage ?: "Unknown error"}"
                                }
                            )
                        }
                    },
                    enabled = !isRunning && benchmarks.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (benchmarks.isNotEmpty()) {
                            CyanAccent400.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Export Report (CSV & Markdown)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        statusMessage?.let { msg ->
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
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
                Text(
                    text = "Recorded Benchmark Runs",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            items(benchmarks, key = { it.benchmarkId }) { run ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${run.modelName} • ${run.inputResolution}×${run.inputResolution}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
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
                            fontFamily = FontFamily.Monospace,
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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Experimental Comparison Report",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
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

private fun formatBenchmarksAsCsv(runs: List<BenchmarkRunEntity>): String {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
    val sb = StringBuilder()
    sb.appendLine(
        "benchmark_id,timestamp_iso,model_id,model_name,input_resolution,delegate," +
            "avg_fps,avg_inference_ms,p95_inference_ms,model_size_mb,peak_memory_mb," +
            "cpu_usage_percent,battery_drain_mah,precision,recall,f1_score,map50,map50_95"
    )
    for (run in runs) {
        val ts = isoFmt.format(Date(run.timestampMs))
        sb.append(run.benchmarkId).append(',')
        sb.append(ts).append(',')
        sb.append(escapeCsvCell(run.modelId)).append(',')
        sb.append(escapeCsvCell(run.modelName)).append(',')
        sb.append(run.inputResolution).append(',')
        sb.append(escapeCsvCell(run.delegate)).append(',')
        sb.append(String.format(Locale.US, "%.2f", run.avgFps)).append(',')
        sb.append(String.format(Locale.US, "%.2f", run.avgInferenceMs)).append(',')
        sb.append(String.format(Locale.US, "%.2f", run.p95InferenceMs)).append(',')
        sb.append(String.format(Locale.US, "%.2f", run.modelSizeMb)).append(',')
        sb.append(String.format(Locale.US, "%.1f", run.peakMemoryMb)).append(',')
        sb.append(String.format(Locale.US, "%.1f", run.cpuUsagePercent)).append(',')
        sb.append(run.batteryDrainMah?.let { String.format(Locale.US, "%.2f", it) } ?: "").append(',')
        sb.append(run.precision?.let { String.format(Locale.US, "%.4f", it) } ?: "").append(',')
        sb.append(run.recall?.let { String.format(Locale.US, "%.4f", it) } ?: "").append(',')
        sb.append(run.f1Score?.let { String.format(Locale.US, "%.4f", it) } ?: "").append(',')
        sb.append(run.map50?.let { String.format(Locale.US, "%.4f", it) } ?: "").append(',')
        sb.appendLine(run.map50To95?.let { String.format(Locale.US, "%.4f", it) } ?: "")
    }
    return sb.toString()
}

private fun formatBenchmarksAsMarkdown(runs: List<BenchmarkRunEntity>): String {
    val isoFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val sb = StringBuilder()
    sb.appendLine("# PEDVISION — On-Device Benchmark Report")
    sb.appendLine()
    sb.appendLine("- **Device:** ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
    sb.appendLine("- **Generated:** ${isoFmt.format(Date())}")
    sb.appendLine("- **Total Runs:** ${runs.size}")
    sb.appendLine()
    sb.appendLine("| Model | Input | Delegate | Avg FPS | Avg Latency (ms) | P95 Latency (ms) | Size (MB) | Peak RAM (MB) | CPU (%) |")
    sb.appendLine("| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |")
    for (run in runs) {
        sb.appendLine(
            String.format(
                Locale.US,
                "| %s | %d×%d | %s | %.1f | %.1f | %.1f | %.2f | %.1f | %.1f%% |",
                run.modelName.replace("|", "\\|"),
                run.inputResolution,
                run.inputResolution,
                run.delegate.replace("|", "\\|"),
                run.avgFps,
                run.avgInferenceMs,
                run.p95InferenceMs,
                run.modelSizeMb,
                run.peakMemoryMb,
                run.cpuUsagePercent
            )
        )
    }
    return sb.toString()
}

private fun escapeCsvCell(value: String): String {
    return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
        "\"${value.replace("\"", "\"\"")}\""
    } else {
        value
    }
}
