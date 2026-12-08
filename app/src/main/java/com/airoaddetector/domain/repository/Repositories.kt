package com.airoaddetector.domain.repository

import android.net.Uri
import com.airoaddetector.data.local.BenchmarkRunEntity
import com.airoaddetector.data.local.DetectionRecordEntity
import com.airoaddetector.data.local.ResearchSessionEntity
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.LabelScheme
import com.airoaddetector.domain.model.ModelCompatibilityResult
import com.airoaddetector.domain.model.ModelVariant
import com.airoaddetector.domain.model.YoloModelSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface ModelRegistryRepository {
    val availableModels: StateFlow<List<YoloModelSpec>>
    val activeModel: StateFlow<YoloModelSpec>

    fun refreshModelAvailability()
    fun selectModel(modelId: String): ModelCompatibilityResult
    fun switchToCounterpartFamily(): YoloModelSpec
    fun importModelFromUri(
        uri: Uri,
        displayFilename: String,
        variant: ModelVariant,
        labelScheme: LabelScheme
    ): Result<YoloModelSpec>
}

interface ResearchRepository {
    fun observeSessions(): Flow<List<ResearchSessionEntity>>
    fun observeTotalDetections(): Flow<Int>
    fun observeRecentDetections(limit: Int = 200): Flow<List<DetectionRecordEntity>>
    fun observeBenchmarks(): Flow<List<BenchmarkRunEntity>>
    suspend fun getDetectionsForSession(sessionId: Long?): List<DetectionRecordEntity>
    suspend fun deleteSession(sessionId: Long)
    suspend fun deleteAllResearchData()
}

interface SettingsRepository {
    val runtimeConfig: StateFlow<DetectorRuntimeConfig>
    fun updateConfig(transform: (DetectorRuntimeConfig) -> DetectorRuntimeConfig)
}
