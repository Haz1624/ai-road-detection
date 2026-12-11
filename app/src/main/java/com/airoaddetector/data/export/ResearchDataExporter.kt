package com.airoaddetector.data.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.airoaddetector.data.local.DetectionRecordEntity
import com.airoaddetector.data.local.ResearchSessionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
data class ExportedDetectionDto(
    val recordId: Long,
    val sessionId: Long,
    val date: String,
    val time: String,
    val objectCategory: String,
    val categoryGroup: String,
    val trackingId: Int,
    val confidenceScore: Float,
    val bboxLeft: Float,
    val bboxTop: Float,
    val bboxRight: Float,
    val bboxBottom: Float,
    val aiModel: String,
    val inferenceTimeMs: Float,
    val latitude: Double?,
    val longitude: Double?,
    val videoFilename: String?,
    val licensePlate: String? = null,
    val plateRegion: String? = null
)

@Serializable
data class ExportedSessionBundle(
    val exportedAtIso: String,
    val sessionTitle: String,
    val modelName: String,
    val inputResolution: Int,
    val operatingMode: String,
    val totalRecords: Int,
    val detections: List<ExportedDetectionDto>
)

/**
 * Generates local research exports in CSV (RFC 4180), Excel-compatible UTF-8 BOM CSV,
 * and structured JSON formats, and shares them via Android FileProvider on user request.
 */
class ResearchDataExporter(private val context: Context) {

    private val prettyJson = Json { prettyPrint = true }

    private val exportsDir: File
        get() = File(context.filesDir, "exports").apply { mkdirs() }

    suspend fun exportCsv(
        session: ResearchSessionEntity?,
        records: List<DetectionRecordEntity>,
        excelCompatibleBom: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val prefix = if (excelCompatibleBom) "road_detections_excel" else "road_detections"
            val file = File(exportsDir, "${prefix}_$stamp.csv")
            val csvText = formatAsCsv(records, includeUtf8Bom = excelCompatibleBom)
            file.writeText(csvText, Charsets.UTF_8)
            file
        }
    }

    suspend fun exportJson(
        session: ResearchSessionEntity?,
        records: List<DetectionRecordEntity>
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val file = File(exportsDir, "road_detections_$stamp.json")
            val jsonText = formatAsJson(session, records, prettyJson)
            file.writeText(jsonText, Charsets.UTF_8)
            file
        }
    }

    fun listExportedFiles(): List<File> {
        val dirs = listOf(
            File(context.filesDir, "exports"),
            File(context.filesDir, "snapshots"),
            File(context.filesDir, "recordings")
        )
        return dirs
            .flatMap { dir -> dir.listFiles()?.toList().orEmpty() }
            .filter { it.isFile }
            .sortedByDescending { it.lastModified() }
    }

    fun shareFile(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val mime = when (file.extension.lowercase(Locale.US)) {
            "csv" -> "text/csv"
            "json" -> "application/json"
            "png" -> "image/png"
            "mp4" -> "video/mp4"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Export Research Data").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    companion object {
        const val UTF8_BOM = "\uFEFF"

        fun formatAsCsv(
            records: List<DetectionRecordEntity>,
            includeUtf8Bom: Boolean = false
        ): String {
            val sb = StringBuilder()
            if (includeUtf8Bom) sb.append(UTF8_BOM)
            sb.appendLine(
                "record_id,session_id,date,time,object_category,category_group,tracking_id," +
                    "confidence_score,bbox_left,bbox_top,bbox_right,bbox_bottom,ai_model," +
                    "inference_time_ms,latitude,longitude,video_filename,license_plate,plate_region"
            )
            for (r in records) {
                sb.append(r.recordId).append(',')
                sb.append(r.sessionId).append(',')
                sb.append(escapeCsv(r.dateIso)).append(',')
                sb.append(escapeCsv(r.timeIso)).append(',')
                sb.append(escapeCsv(r.objectCategory)).append(',')
                sb.append(escapeCsv(r.categoryGroup)).append(',')
                sb.append(r.trackingId).append(',')
                sb.append(String.format(Locale.US, "%.4f", r.confidenceScore)).append(',')
                sb.append(String.format(Locale.US, "%.5f", r.bboxLeft)).append(',')
                sb.append(String.format(Locale.US, "%.5f", r.bboxTop)).append(',')
                sb.append(String.format(Locale.US, "%.5f", r.bboxRight)).append(',')
                sb.append(String.format(Locale.US, "%.5f", r.bboxBottom)).append(',')
                sb.append(escapeCsv(r.aiModel)).append(',')
                sb.append(String.format(Locale.US, "%.2f", r.inferenceTimeMs)).append(',')
                sb.append(r.latitude?.toString() ?: "").append(',')
                sb.append(r.longitude?.toString() ?: "").append(',')
                sb.append(escapeCsv(r.videoFilename ?: "")).append(',')
                sb.append(escapeCsv(r.licensePlate ?: "")).append(',')
                sb.appendLine(escapeCsv(r.plateRegion ?: ""))
            }
            return sb.toString()
        }

        fun formatAsJson(
            session: ResearchSessionEntity?,
            records: List<DetectionRecordEntity>,
            json: Json = Json { prettyPrint = true }
        ): String {
            val isoNow = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())
            val bundle = ExportedSessionBundle(
                exportedAtIso = isoNow,
                sessionTitle = session?.title ?: "All Recorded Sessions",
                modelName = session?.modelName ?: "Mixed",
                inputResolution = session?.inputResolution ?: 640,
                operatingMode = session?.operatingMode ?: "Live Detection",
                totalRecords = records.size,
                detections = records.map { r ->
                    ExportedDetectionDto(
                        recordId = r.recordId,
                        sessionId = r.sessionId,
                        date = r.dateIso,
                        time = r.timeIso,
                        objectCategory = r.objectCategory,
                        categoryGroup = r.categoryGroup,
                        trackingId = r.trackingId,
                        confidenceScore = r.confidenceScore,
                        bboxLeft = r.bboxLeft,
                        bboxTop = r.bboxTop,
                        bboxRight = r.bboxRight,
                        bboxBottom = r.bboxBottom,
                        aiModel = r.aiModel,
                        inferenceTimeMs = r.inferenceTimeMs,
                        latitude = r.latitude,
                        longitude = r.longitude,
                        videoFilename = r.videoFilename,
                        licensePlate = r.licensePlate,
                        plateRegion = r.plateRegion
                    )
                }
            )
            return json.encodeToString(bundle)
        }

        private fun escapeCsv(value: String): String {
            return if (value.contains(',') || value.contains('"') || value.contains('\n')) {
                "\"${value.replace("\"", "\"\"")}\""
            } else {
                value
            }
        }
    }
}
