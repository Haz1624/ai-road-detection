package com.airoaddetector.data.export

import com.airoaddetector.data.local.DetectionRecordEntity
import com.airoaddetector.data.local.ResearchSessionEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Unit tests verifying RFC 4180 CSV, Excel UTF-8 BOM CSV, and JSON research data export.
 */
class ResearchDataExporterTest {

    private val sampleSession = ResearchSessionEntity(
        sessionId = 7L,
        title = "YOLO11N • Highway Test",
        startedAtMs = 1_700_000_000_000L,
        modelId = "yolo11n_tflite_fp16",
        modelName = "YOLO11n (Nano)",
        inputResolution = 640,
        operatingMode = "Live Detection",
        videoFilename = "road_001.mp4"
    )

    private val sampleRecord = DetectionRecordEntity(
        recordId = 101L,
        sessionId = 7L,
        dateIso = "2026-12-08",
        timeIso = "12:45:00.123",
        recordedAtMs = 1_700_000_001_000L,
        objectCategory = "Car",
        categoryGroup = "VEHICLES",
        trackingId = 42,
        confidenceScore = 0.9125f,
        bboxLeft = 0.1f,
        bboxTop = 0.2f,
        bboxRight = 0.5f,
        bboxBottom = 0.6f,
        aiModel = "YOLO11N",
        inferenceTimeMs = 18.45f,
        latitude = 3.1390,
        longitude = 101.6869,
        videoFilename = "road_001.mp4"
    )

    @Test
    fun formatAsCsv_standard_containsHeaderAndRowWithoutBom() {
        val csv = ResearchDataExporter.formatAsCsv(listOf(sampleRecord), includeUtf8Bom = false)
        assertFalse(csv.startsWith(ResearchDataExporter.UTF8_BOM))
        assertTrue(csv.contains("record_id,session_id,date,time,object_category"))
        assertTrue(csv.contains("101,7,2026-12-08,12:45:00.123,Car,VEHICLES,42,0.9125"))
        assertTrue(csv.contains("3.139,101.6869,road_001.mp4"))
    }

    @Test
    fun formatAsCsv_excelMode_prependsUtf8Bom() {
        val csv = ResearchDataExporter.formatAsCsv(listOf(sampleRecord), includeUtf8Bom = true)
        assertTrue(csv.startsWith(ResearchDataExporter.UTF8_BOM))
    }

    @Test
    fun formatAsJson_containsSessionMetadataAndDetectionFields() {
        val json = ResearchDataExporter.formatAsJson(sampleSession, listOf(sampleRecord))
        assertTrue(json.contains("\"sessionTitle\": \"YOLO11N • Highway Test\""))
        assertTrue(json.contains("\"totalRecords\": 1"))
        assertTrue(json.contains("\"objectCategory\": \"Car\""))
        assertTrue(json.contains("\"trackingId\": 42"))
    }
}
