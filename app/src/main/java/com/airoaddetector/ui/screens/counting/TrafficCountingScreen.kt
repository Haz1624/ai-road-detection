package com.airoaddetector.ui.screens.counting

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airoaddetector.AppContainer
import com.airoaddetector.domain.model.BucketCount
import com.airoaddetector.domain.model.CounterBucket
import com.airoaddetector.ui.components.MetricCard
import com.airoaddetector.ui.theme.AlertRedAccent
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import java.util.Locale

@Composable
fun TrafficCountingScreen(container: AppContainer) {
    val snapshot by container.lineCounter.snapshot.collectAsState()
    val hourlyStats by container.lineCounter.hourlyStats.collectAsState()
    val countingLine by container.lineCounter.countingLine.collectAsState()

    val activeBuckets = CounterBucket.entries.filter { it != CounterBucket.NONE }
    val totalTraffic = snapshot.totalVolume.coerceAtLeast(1)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Traffic Counting Dashboard",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "ByteTrack deduplicated virtual line crossing (A → B and B → A).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = {
                        container.lineCounter.reset()
                        container.activeTracker.reset()
                    },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AlertRedAccent.copy(alpha = 0.55f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRedAccent)
                ) {
                    Text("Reset", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "TOTAL VOLUME",
                    value = snapshot.totalVolume.toString(),
                    subtitle = "All crossings",
                    accent = CyanAccent400,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "DIR A → B",
                    value = snapshot.totalAToB.toString(),
                    subtitle = if (snapshot.totalVolume > 0) {
                        "${(snapshot.totalAToB * 100 / totalTraffic)}% share"
                    } else {
                        "Inbound"
                    },
                    accent = EmeraldAccent,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "DIR B → A",
                    value = snapshot.totalBToA.toString(),
                    subtitle = if (snapshot.totalVolume > 0) {
                        "${(snapshot.totalBToA * 100 / totalTraffic)}% share"
                    } else {
                        "Outbound"
                    },
                    accent = AmberAccent,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Virtual Counting Line Position Calibration
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Virtual Counting Line Position",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${(countingLine.startY * 100).toInt()}% height",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Slider(
                        value = countingLine.startY,
                        onValueChange = { y ->
                            container.lineCounter.setLine(
                                countingLine.copy(startY = y, endY = y)
                            )
                        },
                        valueRange = 0.15f..0.85f
                    )
                    Text(
                        text = "Adjust the horizontal line to match your camera mount angle in Live Detection.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Text(
                text = "Vehicle & Road User Classification Counts",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )
        }

        items(activeBuckets) { bucket ->
            val count = snapshot.countsByBucket[bucket] ?: BucketCount(bucket)
            val isActive = count.total > 0
            val proportion = if (snapshot.totalVolume > 0) {
                (count.total.toFloat() / totalTraffic.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(
                    width = 1.dp,
                    color = if (isActive) {
                        CyanAccent400.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                    }
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bucket.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (isActive) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DirectionBadge(label = "A→B", count = count.aToB, accent = EmeraldAccent)
                            DirectionBadge(label = "B→A", count = count.bToA, accent = AmberAccent)
                            Text(
                                text = count.total.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) {
                                    CyanAccent400
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    // Horizontal proportion bar relative to total traffic volume
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (proportion > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(fraction = proportion.coerceAtLeast(0.03f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(CyanAccent400, EmeraldAccent)
                                        )
                                    )
                            )
                        }
                    }
                }
            }
        }

        // Hourly Traffic Volume Statistics
        item {
            Text(
                text = "Hourly Traffic Statistics",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (hourlyStats.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = "No line crossings recorded yet in this session.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            val maxHourVolume = hourlyStats.values.maxOrNull()?.coerceAtLeast(1) ?: 1
            items(hourlyStats.entries.toList()) { (hour, volume) ->
                val hourFraction = (volume.toFloat() / maxHourVolume.toFloat()).coerceIn(0f, 1f)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = String.format(Locale.US, "%02d:00 – %02d:59", hour, hour),
                                style = MaterialTheme.typography.titleMedium,
                                fontFamily = FontFamily.Monospace
                            )
                            Text(
                                text = "$volume crossings",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if (hourFraction > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction = hourFraction.coerceAtLeast(0.03f))
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(CyanAccent400)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(8.dp)) }
    }
}

@Composable
private fun DirectionBadge(label: String, count: Int, accent: Color) {
    Surface(
        color = if (count > 0) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = "$label $count",
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (count > 0) FontWeight.Bold else FontWeight.Normal,
            color = if (count > 0) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}
