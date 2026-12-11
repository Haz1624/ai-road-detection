package com.airoaddetector.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.domain.model.VirtualCountingLine
import kotlin.math.roundToInt

/**
 * High-performance Canvas overlay rendering:
 * - Color-coded bounding boxes per CategoryGroup
 * - Object label, confidence %, and tracking ID pill
 * - Virtual counting line (A -> B / B -> A)
 */
@Composable
fun DetectionOverlay(
    trackedObjects: List<TrackedObject>,
    countingLine: VirtualCountingLine?,
    showBoundingBoxes: Boolean,
    showTrackIds: Boolean,
    showCountingLine: Boolean,
    modifier: Modifier = Modifier
) {
    val textPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 34f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }

    val plateTextPaint = remember {
        Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 32f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }

    val lineLabelPaint = remember {
        Paint().apply {
            color = android.graphics.Color.rgb(34, 211, 238)
            textSize = 30f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            isAntiAlias = true
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val canvasW = size.width
        val canvasH = size.height

        // Virtual counting line
        if (showCountingLine && countingLine != null) {
            val start = Offset(countingLine.startX * canvasW, countingLine.startY * canvasH)
            val end = Offset(countingLine.endX * canvasW, countingLine.endY * canvasH)
            drawLine(
                color = Color(0xFF22D3EE),
                start = start,
                end = end,
                strokeWidth = 6f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(20f, 12f), 0f)
            )
            drawCircle(color = Color(0xFF22D3EE), radius = 10f, center = start)
            drawCircle(color = Color(0xFF22D3EE), radius = 10f, center = end)
            drawContext.canvas.nativeCanvas.drawText(
                "A ↔ B (${countingLine.name})",
                start.x + 12f,
                (start.y - 14f).coerceAtLeast(36f),
                lineLabelPaint
            )
        }

        if (!showBoundingBoxes) return@Canvas

        trackedObjects.forEach { tracked ->
            val det = tracked.detection
            val boxColor = Color(det.group.colorArgb)
            val left = (det.box.left * canvasW).coerceIn(0f, canvasW)
            val top = (det.box.top * canvasH).coerceIn(0f, canvasH)
            val right = (det.box.right * canvasW).coerceIn(0f, canvasW)
            val bottom = (det.box.bottom * canvasH).coerceIn(0f, canvasH)
            val boxW = (right - left).coerceAtLeast(2f)
            val boxH = (bottom - top).coerceAtLeast(2f)

            drawRoundRect(
                color = boxColor,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(width = 5f)
            )

            val confPct = (det.confidence * 100f).roundToInt()
            val labelText = if (showTrackIds) {
                "#${tracked.trackId} ${det.label} ${confPct}%"
            } else {
                "${det.label} ${confPct}%"
            }

            val textWidth = textPaint.measureText(labelText)
            val padH = 12f
            val pillHeight = 44f
            val pillTop = (top - pillHeight).coerceAtLeast(0f)

            drawRoundRect(
                color = boxColor.copy(alpha = 0.88f),
                topLeft = Offset(left, pillTop),
                size = Size(textWidth + padH * 2, pillHeight),
                cornerRadius = CornerRadius(6f, 6f)
            )

            drawContext.canvas.nativeCanvas.drawText(
                labelText,
                left + padH,
                pillTop + pillHeight - 11f,
                textPaint
            )

            // Authentic Malaysian JPJ Plate Badge (black plate, crisp white text, cyan rim)
            val plate = tracked.licensePlate
            if (plate != null) {
                val regionSuffix = tracked.plateRegion?.let { " • $it" } ?: ""
                val plateDisplay = "MY $plate$regionSuffix"
                val plateW = plateTextPaint.measureText(plateDisplay) + padH * 2
                val plateH = 42f
                val plateTop = (bottom + 4f).coerceAtMost(canvasH - plateH)

                drawRoundRect(
                    color = Color(0xEE050811),
                    topLeft = Offset(left, plateTop),
                    size = Size(plateW, plateH),
                    cornerRadius = CornerRadius(6f, 6f)
                )
                drawRoundRect(
                    color = Color(0xFF22D3EE),
                    topLeft = Offset(left, plateTop),
                    size = Size(plateW, plateH),
                    cornerRadius = CornerRadius(6f, 6f),
                    style = Stroke(width = 2.5f)
                )
                drawContext.canvas.nativeCanvas.drawText(
                    plateDisplay,
                    left + padH,
                    plateTop + plateH - 11f,
                    plateTextPaint
                )
            }
        }
    }
}
