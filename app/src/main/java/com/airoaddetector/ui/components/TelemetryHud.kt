package com.airoaddetector.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airoaddetector.domain.model.DetectionRunState
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import java.util.Locale

/**
 * Compact, high-contrast heads-up display over the live camera preview showing:
 * Active Model, FPS, Inference Time (ms), Total Detected Objects, and Run State.
 */
@Composable
fun TelemetryHudBar(
    modelName: String,
    inputResolution: Int,
    fps: Float,
    inferenceMs: Float,
    detectedCount: Int,
    runState: DetectionRunState,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = Color(0xCC0A0F1A),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val statusColor = when (runState) {
                DetectionRunState.RUNNING -> EmeraldAccent
                DetectionRunState.PAUSED -> AmberAccent
                DetectionRunState.IDLE -> Color(0xFF94A3B8)
            }
            Text(
                text = runState.name,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF0A0F1A),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .background(statusColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
            HudStat(label = "MODEL", value = "$modelName ${inputResolution}p", accent = CyanAccent400)
            HudStat(label = "FPS", value = String.format(Locale.US, "%.1f", fps), accent = EmeraldAccent)
            HudStat(label = "INF", value = String.format(Locale.US, "%.1fms", inferenceMs), accent = AmberAccent)
            HudStat(label = "OBJ", value = detectedCount.toString(), accent = Color.White)
        }
    }
}

@Composable
private fun HudStat(label: String, value: String, accent: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF94A3B8),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
