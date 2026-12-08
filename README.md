![PEDVISION Brand Identity](brand-assets/png/brand-identity-overview.png)

# PEDVISION — AI Road & Pedestrian Detector (Android · YOLO11 & YOLOv8)

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0+-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-22D3EE?style=flat-square&logo=jetpackcompose&logoColor=0B1220)](https://developer.android.com/jetpack/compose)
[![Android API](https://img.shields.io/badge/Android-API%2026--35%20%7C%2016KB%20Aligned-10B981?style=flat-square&logo=android&logoColor=0B1220)](https://developer.android.com/guide/practices/page-sizes)
[![YOLO11 & YOLOv8](https://img.shields.io/badge/Models-YOLO11%20%26%20YOLOv8-06B6D4?style=flat-square)](https://docs.ultralytics.com/)
[![ONNX FP32 + INT8](https://img.shields.io/badge/Runtimes-ONNX%20FP32%2FINT8%20%2B%20TFLite-F59E0B?style=flat-square)](https://onnxruntime.ai/)

A modular, on-device Android computer vision research application for real-time road & pedestrian detection, **ByteTrack** multi-object tracking, directional virtual line counting, offline image & video replay analysis, and one-tap **YOLO11 vs YOLOv8 (FP32 vs Dynamic INT8 ONNX)** hardware benchmarking.

---

## Key Features & Highlights

- **PEDVISION Brand Experience:** Animated cold-start splash screen, Android Adaptive Launcher Icon (`#0B1220` slate + cyan/emerald bounding-box pedestrian mark), and a dark-slate Material 3 research UI with a translucent glass Telemetry HUD.
- **4 Bundled Models (ONNX FP32 & Dynamic INT8 `QUInt8`) + TFLite Import:** Ships ready-to-run out of the box with `yolo11n.onnx` (10.24 MB FP32), `yolo11n_int8.onnx` (2.91 MB INT8 — 71.6% smaller), `yolov8n.onnx` (12.26 MB FP32), and `yolov8n_int8.onnx` (3.34 MB INT8 — 72.8% smaller), plus instant runtime `.onnx` / `.tflite` import and hot-swap.
- **5 Camera & Offline Analysis Modes:**
  - **Live Detection** — Real-time CameraX preview with bounding boxes, track IDs, and live FPS/latency telemetry.
  - **Video Recording + Detection** — Simultaneous MP4 capture and Room telemetry logging.
  - **Mounted Vehicle Mode** — Dashcam-ready layout with screen-awake management and thermal/latency frame-skip governor.
  - **Offline Image Detection** — Pick any gallery road photo, run YOLO11/YOLOv8 inference, preview annotations, and save annotated PNG snapshots.
  - **Recorded Video Replay (`Replay`)** — Analyze recorded traffic videos frame-by-frame (5 FPS stride) through ByteTrack + directional virtual line counting with live progress tracking.
- **ByteTrack Tracking & Directional Counting:** Deduplicated `A → B` and `B → A` virtual line crossing counts across 11 road-user buckets with live proportion bars and hourly volume statistics.
- **One-Tap Multi-Model Benchmark & Report Export:** Profile all on-device models sequentially (`Run All Ready Models`) and export hardware telemetry directly to **CSV** and **Markdown** (`benchmark_report_<timestamp>.md`) via the Android share sheet.
- **Android 15+ 16 KB Memory Page Size Ready:** Native libraries configured for 16 KB page-size alignment on modern Android 15+ devices.

---

## On-Device Benchmark Results

> Run **Model Comparison → Run All Ready Models → Export Report (CSV & Markdown)** on your smartphone and paste your measured numbers below.

| Model | Format & Precision | Asset File | Input | Delegate | Avg FPS | Avg Latency (ms) | P95 Latency (ms) | Size (MB) | Peak RAM (MB) | CPU (%) |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **YOLO11n** | ONNX FP32 | `yolo11n.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 10.24 | _TBD_ | _TBD_ |
| **YOLO11n** | ONNX INT8 (`QUInt8`) | `yolo11n_int8.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 2.91 | _TBD_ | _TBD_ |
| **YOLOv8n** | ONNX FP32 | `yolov8n.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 12.26 | _TBD_ | _TBD_ |
| **YOLOv8n** | ONNX INT8 (`QUInt8`) | `yolov8n_int8.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 3.34 | _TBD_ | _TBD_ |

---

## Completed Implementation Status (Phases 1–7)

| Phase | Module | Status |
| :--- | :--- | :--- |
| **Phase 1** | Architecture, Gradle Catalog, Material 3 10-Screen UI, CameraX Preview & Preprocessor | Complete |
| **Phase 2** | YOLO11 TFLite (FP32/FP16/INT8 + GPU/NNAPI) & ONNX Runtime Engine + Runtime Model Import | Complete |
| **Phase 3** | YOLOv8 TFLite & ONNX Runtime Engine + Instant YOLO11 ↔ YOLOv8 Hot-Swap | Complete |
| **Phase 4** | ByteTrack Multi-Object Tracker + Directional Virtual Counting Line (`A ↔ B`, 11 Buckets, Hourly Stats) | Complete |
| **Phase 5** | Research Analytics Charts, Multi-Model On-Device Profiler, CSV/Markdown Report Export & mAP Evaluator | Complete |
| **Phase 6** | Room Session Recorder, Opt-In GPS, Offline Image & Video Replay, Annotated PNG Snapshots & CSV/JSON Export | Complete |
| **Phase 7** | Persistent DataStore Settings, Thermal/Latency Frame-Skip Governor, 16 KB Alignment, PEDVISION Branding & APK Readiness | Complete |

---

## Project Folder Structure

```text
ai-road-detector/
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── brand-assets/
│   ├── brand-sheet.html                 # Interactive PEDVISION brand guidelines sheet
│   ├── svg/                             # 6 production vector SVG logos & app icons
│   └── png/                             # High-resolution studio PNG renders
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
        │   ├── res/
        │   │   ├── drawable/            # Adaptive launcher background & foreground vectors
        │   │   └── mipmap-anydpi-v26/   # ic_launcher.xml & ic_launcher_round.xml
        │   ├── assets/
        │   │   ├── labels/
        │   │   │   ├── road_taxonomy_64.json      # 64 configurable classes across 5 groups
        │   │   │   └── coco80_to_road_map.json    # Pretrained COCO-80 mapping
        │   │   └── models/                        # Bundled .onnx (FP32 & INT8) & optional .tflite binaries
        │   └── java/com/airoaddetector/
        │       ├── AiRoadDetectorApp.kt           # AppContainer & dependency wiring
        │       ├── MainActivity.kt                # Edge-to-edge Compose host
        │       ├── domain/                        # Pure Kotlin models & repository interfaces
        │       ├── engine/                        # UI-independent AI engine
        │       │   ├── inference/                 # YOLO11 & YOLOv8 TFLite/ONNX, NMS, EngineManager
        │       │   ├── tracking/                  # ByteTrackTracker
        │       │   ├── counting/                  # VirtualLineCounterImpl (A↔B + hourly)
        │       │   └── analytics/                 # GroundTruthEvaluator & ModelBenchmarkRunner
        │       ├── camera/                        # CameraController, OfflineMediaAnalyzer, Preprocessor, Thermal Governor
        │       ├── data/
        │       │   ├── local/                     # Room AppDatabase, Entities, DAOs
        │       │   ├── recording/                 # SessionRecorder & OptInLocationProvider
        │       │   ├── export/                    # ResearchDataExporter (CSV, Excel-CSV, JSON)
        │       │   └── repository/                # ModelRegistry, Research & DataStore Settings
        │       └── ui/                            # PEDVISION theme, SplashScreen, 10 screens, Canvas HUD & charts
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
- All camera processing, offline media analysis, tracking, and inference run **100% locally** on the smartphone.
- No video or detection telemetry is uploaded to any server.
- GPS coordinate logging is **off by default** and strictly opt-in in **Settings**.
- Researchers can delete individual sessions in **Detection History** or purge all local data in **Settings**.
