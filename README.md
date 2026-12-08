# AI Road Detector (Android — YOLO11 & YOLOv8)

A complete, modular Android computer vision research application for real-time road object detection, **ByteTrack** multi-object tracking, directional virtual line counting, on-device **YOLO11 vs YOLOv8** benchmarking, and multi-format research data export.

Built with **Kotlin**, **Jetpack Compose**, **Material Design 3**, **CameraX**, **Room**, **DataStore**, **TensorFlow Lite (GPU / NNAPI / INT8)**, and **ONNX Runtime Mobile**.

---

## Completed Implementation Status (Phases 1–7)

| Phase | Module | Status |
| :--- | :--- | :--- |
| **Phase 1** | Architecture, Gradle Catalog, Material 3 10-Screen UI, CameraX Preview & Preprocessor | Complete |
| **Phase 2** | YOLO11 TFLite (FP32/FP16/INT8 + GPU/NNAPI) & ONNX Runtime Engine + Runtime Model Import | Complete |
| **Phase 3** | YOLOv8 TFLite & ONNX Runtime Engine + Instant YOLO11 ↔ YOLOv8 Hot-Swap | Complete |
| **Phase 4** | ByteTrack Multi-Object Tracker + Directional Virtual Counting Line (`A ↔ B`, 11 Buckets, Hourly Stats) | Complete |
| **Phase 5** | Research Analytics Charts, On-Device Hardware Profiler & Ground-Truth mAP@0.5 / mAP@0.5:0.95 Evaluator | Complete |
| **Phase 6** | Room Session Recorder, Opt-In GPS, Annotated PNG Snapshots, MP4 Recording, CSV / Excel-CSV / JSON Export | Complete |
| **Phase 7** | Persistent DataStore Settings, Thermal/Latency Adaptive Frame-Skip Governor, R8/ProGuard Hardening & APK Readiness | Complete |

---

## Project Folder Structure

```text
ai-road-detector/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml
│   └── wrapper/gradle-wrapper.properties
├── scripts/
│   └── export_yolo_models.py            # Official Ultralytics .pt -> .tflite / .onnx exporter
├── docs/
│   ├── ARCHITECTURE.md                  # Full technical architecture
│   └── MODEL_CONVERSION.md              # FP16, INT8, ONNX & custom 64-class training guide
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── assets/
        │   │   ├── labels/
        │   │   │   ├── road_taxonomy_64.json      # 64 configurable classes across 5 groups
        │   │   │   └── coco80_to_road_map.json    # Pretrained COCO-80 mapping
        │   │   └── models/                        # Place exported .tflite / .onnx binaries here
        │   └── java/com/airoaddetector/
        │       ├── AiRoadDetectorApp.kt           # AppContainer & dependency wiring
        │       ├── MainActivity.kt                # Edge-to-edge Compose host
        │       ├── domain/                        # Pure Kotlin models & repository interfaces
        │       ├── engine/                        # UI-independent AI engine
        │       │   ├── inference/                 # YOLO11 & YOLOv8 TFLite/ONNX, NMS, EngineManager
        │       │   ├── tracking/                  # ByteTrackTracker
        │       │   ├── counting/                  # VirtualLineCounterImpl (A↔B + hourly)
        │       │   └── analytics/                 # GroundTruthEvaluator & ModelBenchmarkRunner
        │       ├── camera/                        # CameraController, FramePreprocessor, Telemetry, Thermal Governor
        │       ├── data/
        │       │   ├── local/                     # Room AppDatabase, Entities, DAOs
        │       │   ├── recording/                 # SessionRecorder & OptInLocationProvider
        │       │   ├── export/                    # ResearchDataExporter (CSV, Excel-CSV, JSON)
        │       │   └── repository/                # ModelRegistry, Research & DataStore Settings
        │       └── ui/                            # Material 3 theme, 10 screens, Canvas overlay & charts
        └── test/java/com/airoaddetector/
            ├── engine/inference/YoloPostProcessorTest.kt
            ├── engine/tracking/ByteTrackAndCountingTest.kt
            ├── engine/analytics/GroundTruthEvaluatorTest.kt
            └── data/export/ResearchDataExporterTest.kt
```

---

## Building the Android APK

### Prerequisites
- **Android Studio Ladybug (2024.2+)** or newer
- **JDK 17**
- **Android SDK 35** (`compileSdk = 35`, `minSdk = 26`)

### Step 1: Export YOLO11 & YOLOv8 Models (Optional before first launch)
See [docs/MODEL_CONVERSION.md](docs/MODEL_CONVERSION.md) or run:
```bash
pip install ultralytics onnx onnxruntime tensorflow
python scripts/export_yolo_models.py --models yolo11n.pt yolov8n.pt --imgsz 640 --formats tflite --half
```
You can also import exported `.tflite` or `.onnx` files directly on the smartphone via **Model Selection → Import `.tflite` / `.onnx`**.

### Step 2: Run Unit Tests
In Android Studio or via Gradle CLI:
```bash
./gradlew testDebugUnitTest
```

### Step 3: Build Debug or Signed Release APK
- **Debug APK** (for development & physical device testing):
  ```bash
  ./gradlew assembleDebug
  ```
  Output: `app/build/outputs/apk/debug/app-debug.apk`

- **Release APK** (R8 minified + resource shrunk):
  In Android Studio, go to **Build → Generate Signed Bundle / APK → APK**, select or create your keystore, and choose the `release` variant — or via CLI:
  ```bash
  ./gradlew assembleRelease
  ```
  Output: `app/build/outputs/apk/release/app-release-unsigned.apk`

---

## Security & Privacy
- All camera processing, tracking, and inference run **100% locally** on the smartphone.
- No video or detection telemetry is uploaded to any server.
- GPS coordinate logging is **off by default** and strictly opt-in in **Settings**.
- Researchers can delete individual sessions in **Detection History** or purge all local data in **Settings**.
