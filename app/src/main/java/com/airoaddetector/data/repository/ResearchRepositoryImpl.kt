package com.airoaddetector.data.repository

import com.airoaddetector.data.local.AppDatabase
import com.airoaddetector.data.local.BenchmarkRunEntity
import com.airoaddetector.data.local.DetectionRecordEntity
import com.airoaddetector.data.local.ResearchSessionEntity
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.repository.ResearchRepository
import com.airoaddetector.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class ResearchRepositoryImpl(
    private val database: AppDatabase
) : ResearchRepository {

    override fun observeSessions(): Flow<List<ResearchSessionEntity>> =
        database.researchSessionDao().observeAllSessions()

    override fun observeTotalDetections(): Flow<Int> =
        database.detectionRecordDao().observeTotalCount()

    override fun observeRecentDetections(limit: Int): Flow<List<DetectionRecordEntity>> =
        database.detectionRecordDao().observeRecent(limit)

    override fun observeBenchmarks(): Flow<List<BenchmarkRunEntity>> =
        database.benchmarkRunDao().observeAllBenchmarks()

    override suspend fun getDetectionsForSession(sessionId: Long?): List<DetectionRecordEntity> =
        if (sessionId != null) {
            database.detectionRecordDao().getBySession(sessionId)
        } else {
            database.detectionRecordDao().getAllRecords()
        }

    override suspend fun deleteSession(sessionId: Long) {
        database.researchSessionDao().deleteSession(sessionId)
    }

    override suspend fun deleteAllResearchData() {
        database.detectionRecordDao().deleteAll()
        database.researchSessionDao().deleteAllSessions()
        database.benchmarkRunDao().deleteAll()
    }
}

class InMemorySettingsRepository : SettingsRepository {
    private val _runtimeConfig = MutableStateFlow(DetectorRuntimeConfig())
    override val runtimeConfig: StateFlow<DetectorRuntimeConfig> = _runtimeConfig.asStateFlow()

    override fun updateConfig(transform: (DetectorRuntimeConfig) -> DetectorRuntimeConfig) {
        _runtimeConfig.update(transform)
    }
}
