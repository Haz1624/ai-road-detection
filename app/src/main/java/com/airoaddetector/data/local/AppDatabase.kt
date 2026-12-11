package com.airoaddetector.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ResearchSessionEntity::class,
        DetectionRecordEntity::class,
        BenchmarkRunEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun researchSessionDao(): ResearchSessionDao
    abstract fun detectionRecordDao(): DetectionRecordDao
    abstract fun benchmarkRunDao(): BenchmarkRunDao

    companion object {
        private const val DB_NAME = "ai_road_detector.db"

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    DB_NAME
                ).fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
