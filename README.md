![PEDVISION Brand Identity](brand-assets/png/brand-identity-overview.png)

# PEDVISION: AI road and pedestrian detector for Android (YOLO11 and YOLOv8)

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0+-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-22D3EE?style=flat-square&logo=jetpackcompose&logoColor=0B1220)](https://developer.android.com/jetpack/compose)
[![Android API](https://img.shields.io/badge/Android-API%2026--35%20%7C%2016KB%20Aligned-10B981?style=flat-square&logo=android&logoColor=0B1220)](https://developer.android.com/guide/practices/page-sizes)
[![YOLO11 & YOLOv8](https://img.shields.io/badge/Models-YOLO11%20%26%20YOLOv8-06B6D4?style=flat-square)](https://docs.ultralytics.com/)
[![ONNX FP32 + INT8](https://img.shields.io/badge/Runtimes-ONNX%20FP32%2FINT8%20%2B%20TFLite-F59E0B?style=flat-square)](https://onnxruntime.ai/)

PEDVISION is an Android app that points your phone's camera at a road and detects the cars, pedestrians and other road users in view. Everything runs on the phone itself, with no internet connection or server.

The app can:

- draw boxes around road users in real time and give each one a tracking ID (using ByteTrack)
- count how many road users cross a line you place on the screen, and in which direction
- analyze photos from your gallery or videos you recorded earlier, not just the live camera
- benchmark YOLO11 against YOLOv8, in full precision (FP32) and in compressed form (INT8 ONNX), so you can see which model runs best on your phone

It was built as a research tool for studying on-device computer vision.

> **Using an iPhone (iOS)?** Open the live on-device Web App in Safari: **https://haz1624.github.io/ai-road-detection/** (tap **Share → Add to Home Screen** to install like an app — runs `YOLO11n INT8` and `YOLOv8n INT8` locally in Safari with zero server uploads).

## App visual showcase

### Live road detection on Android (real device capture)

<p align="center">
  <img src="docs/images/live-road-detection-real.jpg" alt="PEDVISION Live Road Detection Running YOLO11n on Android" width="340" />
</p>

*Real-time on-device capture running `YOLO11n` (`640×640`) with ByteTrack IDs (`#153 Car 87%`, `#113 Lorry 64%`, `#154 Car 69%`), directional virtual counting line (`A ↔ B`), and translucent telemetry HUD.*

### Interface overview

![PEDVISION Android App Interface Showcase](docs/images/app-screens-showcase.png)

## System architecture pipeline

![PEDVISION End-to-End Android Computer Vision Pipeline](docs/images/architecture-pipeline.png)

## Brand identity and logo gallery

| Primary Lockup (Dark & Light) | Standalone App Icon | Monochrome System |
| :---: | :---: | :---: |
| ![PEDVISION Primary Lockup](brand-assets/png/main-logo-dark-and-light.png) | ![PEDVISION Standalone App Icon](brand-assets/png/standalone-app-icon.png) | ![PEDVISION Monochrome Logo](brand-assets/png/monochrome-logo.png) |

Full vector SVGs and interactive guidelines are included in [`brand-assets/svg/`](brand-assets/svg/) and [`brand-assets/brand-sheet.html`](brand-assets/brand-sheet.html).

## Features

### Look and feel

The app opens with an animated splash screen and uses an adaptive launcher icon: a cyan and emerald pedestrian inside a bounding box, on a dark slate background (`#0B1220`). The interface is a dark Material 3 design, and a semi-transparent panel over the camera view shows live stats.

### Bundled models

Four models come with the app, so it works right after install:

| File | Precision | Size |
| :--- | :--- | :--- |
| `yolo11n.onnx` | FP32 | 10.24 MB |
| `yolo11n_int8.onnx` | INT8 (`QUInt8`) | 2.91 MB (71.6% smaller) |
| `yolov8n.onnx` | FP32 | 12.26 MB |
| `yolov8n_int8.onnx` | INT8 (`QUInt8`) | 3.34 MB (72.8% smaller) |

You can also import your own `.onnx` or `.tflite` model while the app is running and switch to it straight away.

### Five ways to analyze traffic

1. Live Detection shows the camera preview with bounding boxes, track IDs, and the current FPS and latency.
2. Video Recording + Detection records an MP4 and logs detection data to the on-device database (Room) at the same time.
3. Mounted Vehicle Mode is a layout for using the phone as a dashcam. It keeps the screen on, and it skips frames when the phone gets too hot or inference gets too slow.
4. Offline Image Detection runs YOLO11 or YOLOv8 on a road photo from your gallery. You can preview the result and save it as an annotated PNG.
5. Recorded Video Replay goes through a recorded traffic video at 5 frames per second, tracking and counting road users and showing progress as it works.

### Tracking, counting, and Malaysian license plates

ByteTrack follows each road user from frame to frame, so the same car is only counted once. You draw a virtual line, and the app counts crossings from A to B and from B to A separately. Road users are sorted into 11 groups, with bars showing each group's share of the total and a breakdown of traffic per hour.

When **Malaysian License Plate Detection (JPJ OCR)** is enabled (on by default in **Settings**), detected vehicles are cropped and passed through on-device **Google ML Kit Text Recognition** + a **Malaysian JPJ plate parser** supporting Peninsular (`W`, `V`, `B`, `J`, `P`, `A`, `K`, `M`, `N`, `C`, `D`, `T`, `R`), Sabah (`S`), Sarawak (`Q`), Putrajaya (`F`, `PUTRAJAYA`), Langkawi (`KV`), Labuan (`L`), Taxi (`H`), and Military (`Z`) plates — including 2-line stacked motorcycle/SUV plates. Recognized plates render as a black JPJ plate badge with state origin on the camera overlay and are saved in Room SQLite and CSV/JSON exports.

### Benchmarking and reports

Run All Ready Models tests every model on the phone one after another. You can then export the results as a CSV file or a Markdown report (`benchmark_report_<timestamp>.md`) and send them anywhere through the Android share sheet.

### Android 15 support

The native libraries are aligned for 16 KB memory pages, which newer Android 15 devices require.

## Benchmark results on a phone

These numbers are still to be filled in. To get them, open Model Comparison, tap Run All Ready Models, then Export Report (CSV & Markdown), and copy your measurements into the table.

| Model | Format & Precision | Asset File | Input | Delegate | Avg FPS | Avg Latency (ms) | P95 Latency (ms) | Size (MB) | Peak RAM (MB) | CPU (%) |
| :--- | :--- | :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| YOLO11n | ONNX FP32 | `yolo11n.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 10.24 | _TBD_ | _TBD_ |
| YOLO11n | ONNX INT8 (`QUInt8`) | `yolo11n_int8.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 2.91 | _TBD_ | _TBD_ |
| YOLOv8n | ONNX FP32 | `yolov8n.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 12.26 | _TBD_ | _TBD_ |
| YOLOv8n | ONNX INT8 (`QUInt8`) | `yolov8n_int8.onnx` | 640×640 | CPU / XNNPACK | _TBD_ | _TBD_ | _TBD_ | 3.34 | _TBD_ | _TBD_ |

## Development progress

All seven phases are complete.

| Phase | What was built |
| :--- | :--- |
| 1 | App architecture, Gradle version catalog, 10-screen Material 3 UI, CameraX preview and image preprocessing |
| 2 | YOLO11 on TFLite (FP32, FP16 or INT8, with GPU or NNAPI) and on ONNX Runtime, plus importing models at runtime |
| 3 | YOLOv8 on TFLite and ONNX Runtime, and instant switching between YOLO11 and YOLOv8 |
| 4 | ByteTrack tracking and the counting line (A ↔ B, 11 groups, hourly stats) |
| 5 | Research charts, on-device benchmarking of several models, CSV and Markdown report export, and an mAP evaluator |
| 6 | Session recording to Room, optional GPS, offline image and video analysis, annotated PNG snapshots, CSV and JSON export |
| 7 | Saved settings (DataStore), frame skipping when hot or slow, 16 KB alignment, PEDVISION branding, and release APK setup |

## Project structure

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

## Building the APK

### What you need

- Android Studio Ladybug (2024.2) or newer
- JDK 17
- Android SDK 35 (`compileSdk = 35`, `minSdk = 26`)

### 1. Export the YOLO models (optional)

The app already ships with ONNX models, so you only need this step if you want TFLite versions or other models. Follow [docs/MODEL_CONVERSION.md](docs/MODEL_CONVERSION.md), or run:

```bash
pip install ultralytics onnx onnxruntime tensorflow
python scripts/export_yolo_models.py --models yolo11n.pt yolov8n.pt --imgsz 640 --formats tflite --half
```

You can also copy an exported `.tflite` or `.onnx` file to your phone and load it from Model Selection, then Import `.tflite` / `.onnx`.

### 2. Run the unit tests

Run them in Android Studio or from the command line:

```bash
./gradlew testDebugUnitTest
```

### 3. Build the APK

For a debug APK to install on your own phone while developing:

```bash
./gradlew assembleDebug
```

The file ends up at `app/build/outputs/apk/debug/app-debug.apk`.

For a release APK (minified with R8, with unused resources removed), go to Build, then Generate Signed Bundle / APK, then APK in Android Studio. Pick or create a keystore and choose the `release` variant. From the command line:

```bash
./gradlew assembleRelease
```

The file ends up at `app/build/outputs/apk/release/app-release-unsigned.apk`.

## Privacy

The camera feed, detection, tracking and offline analysis all run on the phone, and the app never uploads video or detection data to a server. GPS logging is off unless you turn it on in Settings. You can delete single sessions in Detection History, or wipe all stored data from Settings.
