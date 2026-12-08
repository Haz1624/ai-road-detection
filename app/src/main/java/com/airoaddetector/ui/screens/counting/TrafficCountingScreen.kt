package com.airoaddetector.ui.screens.counting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
                        style = MaterialTheme.typography.headlineMedium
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
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AlertRedAccent)
                ) {
                    Text("Reset")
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
                    accent = CyanAccent400,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "DIR A → B",
                    value = snapshot.totalAToB.toString(),
                    accent = EmeraldAccent,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "DIR B → A",
                    value = snapshot.totalBToA.toString(),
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
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Virtual Counting Line Position (${(countingLine.startY * 100).toInt()}% height)",
                        style = MaterialTheme.typography.titleMedium
                    )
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
                style = MaterialTheme.typography.titleLarge
            )
        }

        items(activeBuckets) { bucket ->
            val count = snapshot.countsByBucket[bucket] ?: BucketCount(bucket)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = bucket.displayName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "A→B: ${count.aToB}   B→A: ${count.bToA}   Total: ${count.total}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (count.total > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        // Hourly Traffic Volume Statistics
        item {
            Text(
                text = "Hourly Traffic Statistics",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        if (hourlyStats.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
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
            items(hourlyStats.entries.toList()) { (hour, volume) ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = String.format(Locale.US, "%02d:00 – %02d:59", hour, hour),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "$volume crossings",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}
