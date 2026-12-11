package com.airoaddetector.data.recording

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.airoaddetector.data.local.DetectionRecordDao
import com.airoaddetector.data.local.DetectionRecordEntity
import com.airoaddetector.data.local.ResearchSessionDao
import com.airoaddetector.data.local.ResearchSessionEntity
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.FrameDetectionResult
import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.domain.model.YoloModelSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Asynchronous Room session recorder that batches per-frame detections on [Dispatchers.IO]
 * so database writes never stall the real-time CameraX inference loop.
 */
class SessionRecorder(
    private val context: Context,
    private val sessionDao: ResearchSessionDao,
    private val detectionDao: DetectionRecordDao,
    private val locationProvider: OptInLocationProvider
) {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bufferLock = Any()
    private val pendingRecords = ArrayList<DetectionRecordEntity>(64)

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    private val timeFormat = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    private val _activeSessionId = MutableStateFlow<Long?>(null)
    val activeSessionId: StateFlow<Long?> = _activeSessionId.asStateFlow()

    @Volatile
    private var activeVideoFilename: String? = null

    fun startSession(
        modelSpec: YoloModelSpec,
        inputResolution: Int,
        mode: CameraOperatingMode,
        videoFilename: String? = null
    ) {
        activeVideoFilename = videoFilename
        val now = System.currentTimeMillis()
        val labelTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(now))
        val session = ResearchSessionEntity(
            title = "${modelSpec.variant.code.uppercase()} • ${mode.shortLabel} ($labelTime)",
            startedAtMs = now,
            modelId = modelSpec.id,
            modelName = modelSpec.variant.displayName,
            inputResolution = inputResolution,
            operatingMode = mode.displayName,
            videoFilename = videoFilename
        )
        ioScope.launch {
            val id = sessionDao.insertSession(session)
            _activeSessionId.value = id
        }
    }

    fun recordFrame(result: FrameDetectionResult, enableGps: Boolean) {
        val sessionId = _activeSessionId.value ?: return
        if (result.trackedObjects.isEmpty()) return

        val coords = locationProvider.getLastKnownCoordinatesIfPermitted(enableGps)
        val dateObj = Date(result.frameTimestampMs)
        val dateStr = synchronized(dateFormat) { dateFormat.format(dateObj) }
        val timeStr = synchronized(timeFormat) { timeFormat.format(dateObj) }

        val newRows = result.trackedObjects.map { tracked ->
            val det = tracked.detection
            DetectionRecordEntity(
                sessionId = sessionId,
                dateIso = dateStr,
                timeIso = timeStr,
                recordedAtMs = result.frameTimestampMs,
                objectCategory = det.label,
                categoryGroup = det.group.name,
                trackingId = tracked.trackId,
                confidenceScore = det.confidence,
                bboxLeft = det.box.left,
                bboxTop = det.box.top,
                bboxRight = det.box.right,
                bboxBottom = det.box.bottom,
                aiModel = result.modelName,
                inferenceTimeMs = result.inferenceTimeMs,
                latitude = coords?.first,
                longitude = coords?.second,
                videoFilename = activeVideoFilename,
                licensePlate = tracked.licensePlate,
                plateRegion = tracked.plateRegion
            )
        }

        val batchToFlush: List<DetectionRecordEntity>? = synchronized(bufferLock) {
            pendingRecords.addAll(newRows)
            if (pendingRecords.size >= 40) {
                val copy = ArrayList(pendingRecords)
                pendingRecords.clear()
                copy
            } else {
                null
            }
        }

        if (batchToFlush != null) {
            ioScope.launch {
                detectionDao.insertRecords(batchToFlush)
            }
        }
    }

    fun stopSession() {
        val sessionId = _activeSessionId.value ?: return
        _activeSessionId.value = null
        activeVideoFilename = null

        val remaining: List<DetectionRecordEntity> = synchronized(bufferLock) {
            val copy = ArrayList(pendingRecords)
            pendingRecords.clear()
            copy
        }

        ioScope.launch {
            if (remaining.isNotEmpty()) {
                detectionDao.insertRecords(remaining)
            }
            sessionDao.closeSession(sessionId, System.currentTimeMillis())
        }
    }

    /**
     * Renders color-coded bounding boxes and labels onto a copy of [sourceBitmap] and
     * saves an annotated PNG snapshot into `filesDir/snapshots/`.
     */
    suspend fun saveAnnotatedSnapshot(
        sourceBitmap: Bitmap,
        trackedObjects: List<TrackedObject>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val annotated = sourceBitmap.copy(Bitmap.Config.ARGB_8888, true)
            val canvas = Canvas(annotated)
            val w = annotated.width.toFloat()
            val h = annotated.height.toFloat()

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (w * 0.005f).coerceIn(3f, 8f)
            }
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.WHITE
                textSize = (w * 0.025f).coerceIn(22f, 40f)
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }

            trackedObjects.forEach { tracked ->
                val det = tracked.detection
                val colorInt = det.group.colorArgb.toInt()
                strokePaint.color = colorInt
                fillPaint.color = colorInt

                val rect = RectF(
                    det.box.left * w,
                    det.box.top * h,
                    det.box.right * w,
                    det.box.bottom * h
                )
                canvas.drawRoundRect(rect, 8f, 8f, strokePaint)

                val label = "#${tracked.trackId} ${det.label} ${(det.confidence * 100f).roundToInt()}%"
                val textW = textPaint.measureText(label)
                val pillH = textPaint.textSize + 14f
                val pillTop = (rect.top - pillH).coerceAtLeast(0f)
                canvas.drawRect(rect.left, pillTop, rect.left + textW + 16f, pillTop + pillH, fillPaint)
                canvas.drawText(label, rect.left + 8f, pillTop + pillH - 8f, textPaint)

                tracked.licensePlate?.let { plate ->
                    val plateLabel = "MY $plate" + (tracked.plateRegion?.let { " • $it" } ?: "")
                    val plateW = textPaint.measureText(plateLabel) + 16f
                    val plateTop = (rect.bottom + 4f).coerceAtMost(h - pillH)
                    fillPaint.color = android.graphics.Color.rgb(5, 8, 17)
                    canvas.drawRect(rect.left, plateTop, rect.left + plateW, plateTop + pillH, fillPaint)
                    canvas.drawText(plateLabel, rect.left + 8f, plateTop + pillH - 8f, textPaint)
                }
            }

            val dir = File(context.filesDir, "snapshots").apply { mkdirs() }
            val file = File(dir, "detection_${System.currentTimeMillis()}.png")
            FileOutputStream(file).use { out ->
                annotated.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            annotated.recycle()
            file
        }
    }
}
