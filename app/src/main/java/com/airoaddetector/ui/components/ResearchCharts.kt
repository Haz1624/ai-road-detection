package com.airoaddetector.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import java.util.Locale

data class BarChartEntry(
    val label: String,
    val value: Float,
    val color: Color
)

@Composable
fun HorizontalBarChartCard(
    title: String,
    entries: List<BarChartEntry>,
    valueFormatter: (Float) -> String = { it.toInt().toString() },
    emptyMessage: String = "No recorded data yet.",
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)

            if (entries.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val maxVal = entries.maxOf { it.value }.coerceAtLeast(1f)
                entries.forEach { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = entry.label, style = MaterialTheme.typography.labelMedium)
                            Text(
                                text = valueFormatter(entry.value),
                                style = MaterialTheme.typography.labelMedium,
                                color = entry.color
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                        ) {
                            drawRoundRect(
                                color = Color(0xFF334155).copy(alpha = 0.35f),
                                size = size,
                                cornerRadius = CornerRadius(5f, 5f)
                            )
                            val frac = (entry.value / maxVal).coerceIn(0f, 1f)
                            drawRoundRect(
                                color = entry.color,
                                size = Size(size.width * frac, size.height),
                                cornerRadius = CornerRadius(5f, 5f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LineVolumeChartCard(
    title: String,
    points: List<Pair<String, Float>>,
    lineColor: Color,
    emptyMessage: String = "No time-series traffic data yet.",
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.titleMedium)

            if (points.isEmpty()) {
                Text(
                    text = emptyMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val maxVal = points.maxOf { it.second }.coerceAtLeast(1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val pad = 12f
                    val usableW = (w - pad * 2).coerceAtLeast(1f)
                    val usableH = (h - pad * 2).coerceAtLeast(1f)

                    // Subtle horizontal grid lines
                    for (g in 0..3) {
                        val y = pad + (usableH * g / 3f)
                        drawLine(
                            color = Color(0xFF475569).copy(alpha = 0.25f),
                            start = Offset(pad, y),
                            end = Offset(w - pad, y),
                            strokeWidth = 2f
                        )
                    }

                    val stepX = if (points.size > 1) usableW / (points.size - 1) else 0f
                    val path = Path()
                    points.forEachIndexed { idx, (_, value) ->
                        val x = pad + idx * stepX
                        val y = pad + usableH * (1f - (value / maxVal).coerceIn(0f, 1f))
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        drawCircle(color = lineColor, radius = 6f, center = Offset(x, y))
                    }
                    if (points.size > 1) {
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 5f, cap = StrokeCap.Round)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = points.first().first,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Peak: ${String.format(Locale.US, "%.0f", maxVal)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = lineColor
                    )
                    Text(
                        text = points.last().first,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
fun MetricComparisonRow(
    metricName: String,
    leftValue: String,
    rightValue: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = metricName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1.3f)
        )
        Text(
            text = leftValue,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.padding(horizontal = 4.dp))
        Text(
            text = rightValue,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f)
        )
    }
}
