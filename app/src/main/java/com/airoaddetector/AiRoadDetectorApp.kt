package com.airoaddetector

import android.app.Application
import com.airoaddetector.data.export.ResearchDataExporter
import com.airoaddetector.data.local.AppDatabase
import com.airoaddetector.data.recording.OptInLocationProvider
import com.airoaddetector.data.recording.SessionRecorder
import com.airoaddetector.data.repository.DataStoreSettingsRepository
import com.airoaddetector.data.repository.ModelRegistryRepositoryImpl
import com.airoaddetector.data.repository.ResearchRepositoryImpl
import com.airoaddetector.domain.repository.ModelRegistryRepository
import com.airoaddetector.domain.repository.ResearchRepository
import com.airoaddetector.domain.repository.SettingsRepository
import com.airoaddetector.engine.analytics.ModelBenchmarkRunner
import com.airoaddetector.engine.counting.VirtualLineCounterImpl
import com.airoaddetector.engine.inference.DetectorEngineManager
import com.airoaddetector.engine.inference.LabelRegistry
import com.airoaddetector.engine.inference.ModelCompatibilityChecker
import com.airoaddetector.engine.plate.MalaysiaPlateRecognizer
import com.airoaddetector.engine.tracking.ByteTrackTracker
import com.airoaddetector.engine.tracking.ObjectTracker

/**
 * Application entry point and lightweight dependency container keeping the AI inference
 * engine cleanly decoupled from Jetpack Compose UI.
 */
class AiRoadDetectorApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        container.detectorEngineManager.close()
        container.plateRecognizer.close()
        super.onTerminate()
    }
}

class AppContainer(app: Application) {
    val database: AppDatabase = AppDatabase.getInstance(app)
    val labelRegistry: LabelRegistry = LabelRegistry(app).apply { loadDefaults() }
    val compatibilityChecker: ModelCompatibilityChecker = ModelCompatibilityChecker(app)

    val modelRegistryRepository: ModelRegistryRepository =
        ModelRegistryRepositoryImpl(app, compatibilityChecker)
    val researchRepository: ResearchRepository = ResearchRepositoryImpl(database)
    val settingsRepository: SettingsRepository = DataStoreSettingsRepository(app)

    // Phase 2: Thread-safe YOLO11 TFLite (FP16/INT8) & ONNX Runtime engine manager
    val detectorEngineManager: DetectorEngineManager = DetectorEngineManager(
        context = app,
        labelRegistry = labelRegistry,
        compatibilityChecker = compatibilityChecker
    )

    // Phase 4: ByteTrack multi-object tracker & directional virtual line counter
    val activeTracker: ObjectTracker = ByteTrackTracker()
    val lineCounter: VirtualLineCounterImpl = VirtualLineCounterImpl()
    val plateRecognizer: MalaysiaPlateRecognizer = MalaysiaPlateRecognizer()

    // Phase 5: On-device YOLO11 vs YOLOv8 benchmark profiler & ground-truth evaluator
    val benchmarkRunner: ModelBenchmarkRunner = ModelBenchmarkRunner(
        context = app,
        labelRegistry = labelRegistry,
        benchmarkRunDao = database.benchmarkRunDao()
    )

    // Phase 6: Session recording, opt-in GPS, snapshot & CSV/JSON/Excel-CSV export
    val locationProvider: OptInLocationProvider = OptInLocationProvider(app)
    val sessionRecorder: SessionRecorder = SessionRecorder(
        context = app,
        sessionDao = database.researchSessionDao(),
        detectionDao = database.detectionRecordDao(),
        locationProvider = locationProvider
    )
    val dataExporter: ResearchDataExporter = ResearchDataExporter(app)
}
