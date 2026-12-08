package com.airoaddetector.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ResearchSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ResearchSessionEntity): Long

    @Query("UPDATE research_sessions SET endedAtMs = :endedAtMs WHERE sessionId = :sessionId")
    suspend fun closeSession(sessionId: Long, endedAtMs: Long)

    @Query("SELECT * FROM research_sessions ORDER BY startedAtMs DESC")
    fun observeAllSessions(): Flow<List<ResearchSessionEntity>>

    @Query("DELETE FROM research_sessions WHERE sessionId = :sessionId")
    suspend fun deleteSession(sessionId: Long)

    @Query("DELETE FROM research_sessions")
    suspend fun deleteAllSessions()
}

@Dao
interface DetectionRecordDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecords(records: List<DetectionRecordEntity>)

    @Query("SELECT * FROM detection_records WHERE sessionId = :sessionId ORDER BY recordedAtMs DESC")
    fun observeBySession(sessionId: Long): Flow<List<DetectionRecordEntity>>

    @Query("SELECT * FROM detection_records WHERE sessionId = :sessionId ORDER BY recordedAtMs ASC")
    suspend fun getBySession(sessionId: Long): List<DetectionRecordEntity>

    @Query("SELECT * FROM detection_records ORDER BY recordedAtMs ASC")
    suspend fun getAllRecords(): List<DetectionRecordEntity>

    @Query("SELECT COUNT(*) FROM detection_records")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT * FROM detection_records ORDER BY recordedAtMs DESC LIMIT :limit")
    fun observeRecent(limit: Int = 200): Flow<List<DetectionRecordEntity>>

    @Query("DELETE FROM detection_records")
    suspend fun deleteAll()
}

@Dao
interface BenchmarkRunDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBenchmark(run: BenchmarkRunEntity): Long

    @Query("SELECT * FROM benchmark_runs ORDER BY timestampMs DESC")
    fun observeAllBenchmarks(): Flow<List<BenchmarkRunEntity>>

    @Query("DELETE FROM benchmark_runs")
    suspend fun deleteAll()
}
