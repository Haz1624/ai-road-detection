package com.airoaddetector.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.camera.core.ImageProxy
import kotlin.math.min

/**
 * Real-time image preprocessor for CameraX frames:
 * - Converts RGBA ImageProxy to upright Bitmap using sensor rotation degrees
 * - Applies aspect-ratio-preserving letterbox resize to the target YOLO input resolution (320/416/640/960)
 * - Reuses backing bitmaps to keep GC pressure low during continuous vehicle-mounted operation
 */
class FramePreprocessor {

    private var letterboxBitmap: Bitmap? = null
    private var letterboxCanvas: Canvas? = null
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)

    data class PreprocessedFrame(
        val inputBitmap: Bitmap,
        val uprightBitmap: Bitmap?,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val rotationDegrees: Int,
        val scale: Float,
        val padX: Float,
        val padY: Float,
        val preprocessTimeMs: Float
    )

    fun preprocess(
        imageProxy: ImageProxy,
        targetSize: Int,
        mirrorHorizontal: Boolean = false,
        keepUprightForOcr: Boolean = false
    ): PreprocessedFrame {
        val startNs = System.nanoTime()

        val rawBitmap = imageProxy.toBitmap()
        val rotation = imageProxy.imageInfo.rotationDegrees

        val uprightBitmap = if (rotation != 0 || mirrorHorizontal) {
            val matrix = Matrix().apply {
                if (rotation != 0) postRotate(rotation.toFloat())
                if (mirrorHorizontal) postScale(-1f, 1f)
            }
            Bitmap.createBitmap(
                rawBitmap,
                0,
                0,
                rawBitmap.width,
                rawBitmap.height,
                matrix,
                false
            ).also {
                if (it !== rawBitmap) rawBitmap.recycle()
            }
        } else {
            rawBitmap
        }

        val srcW = uprightBitmap.width
        val srcH = uprightBitmap.height

        val target = ensureLetterboxBitmap(targetSize)
        val canvas = letterboxCanvas!!

        // Standard YOLO letterbox gray (114, 114, 114)
        canvas.drawColor(Color.rgb(114, 114, 114))

        val scale = min(targetSize.toFloat() / srcW, targetSize.toFloat() / srcH)
        val scaledW = srcW * scale
        val scaledH = srcH * scale
        val padX = (targetSize - scaledW) * 0.5f
        val padY = (targetSize - scaledH) * 0.5f

        val drawMatrix = Matrix().apply {
            postScale(scale, scale)
            postTranslate(padX, padY)
        }
        canvas.drawBitmap(uprightBitmap, drawMatrix, bitmapPaint)
        val retainedUpright = if (keepUprightForOcr) {
            uprightBitmap
        } else {
            uprightBitmap.recycle()
            null
        }

        val elapsedMs = (System.nanoTime() - startNs) / 1_000_000f

        return PreprocessedFrame(
            inputBitmap = target,
            uprightBitmap = retainedUpright,
            sourceWidth = srcW,
            sourceHeight = srcH,
            rotationDegrees = rotation,
            scale = scale,
            padX = padX,
            padY = padY,
            preprocessTimeMs = elapsedMs
        )
    }

    private fun ensureLetterboxBitmap(size: Int): Bitmap {
        val current = letterboxBitmap
        if (current != null && !current.isRecycled && current.width == size && current.height == size) {
            return current
        }
        current?.recycle()
        val created = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        letterboxBitmap = created
        letterboxCanvas = Canvas(created)
        return created
    }

    fun release() {
        letterboxBitmap?.recycle()
        letterboxBitmap = null
        letterboxCanvas = null
    }
}
