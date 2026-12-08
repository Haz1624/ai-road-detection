package com.airoaddetector.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.airoaddetector.domain.model.DetectionRunState
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import java.util.Locale

/**
 * Compact, high-contrast heads-up display over the live camera preview showing:
 * Run State (with live status indicator), Active Model, FPS, Inference Time (ms), and Detected Objects.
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
    val statusColor = when (runState) {
        DetectionRunState.RUNNING -> EmeraldAccent
        DetectionRunState.PAUSED -> AmberAccent
        DetectionRunState.IDLE -> Color(0xFF94A3B8)
    }

    val pulseAlpha = if (runState == DetectionRunState.RUNNING) {
        val infiniteTransition = rememberInfiniteTransition(label = "hudPulse")
        val animated by infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hudPulseAlpha"
        )
        animated
    } else {
        1.0f
    }

    Surface(
        modifier = modifier,
        color = Color(0xD90B1220),
        border = BorderStroke(1.dp, CyanAccent400.copy(alpha = 0.30f)),
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .background(statusColor.copy(alpha = 0.16f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .alpha(pulseAlpha)
                        .clip(CircleShape)
                        .background(statusColor)
                )
                Text(
                    text = runState.name,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = statusColor,
                    maxLines = 1,
                    softWrap = false
                )
            }

            HudDivider()
            HudStat(label = "MODEL", value = "$modelName ${inputResolution}p", accent = CyanAccent400)
            HudDivider()
            HudStat(label = "FPS", value = String.format(Locale.US, "%.1f", fps), accent = EmeraldAccent)
            HudDivider()
            HudStat(label = "INF", value = String.format(Locale.US, "%.1fms", inferenceMs), accent = AmberAccent)
            HudDivider()
            HudStat(label = "OBJ", value = detectedCount.toString(), accent = Color(0xFFF8FAFC))
        }
    }
}

@Composable
private fun HudDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(12.dp)
            .background(Color.White.copy(alpha = 0.14f))
    )
}

@Composable
private fun HudStat(label: String, value: String, accent: Color) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFF94A3B8),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            fontFamily = FontFamily.Monospace,
            color = accent,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false
        )
    }
}
