# Technical Architecture — AI Road Detector

## 1. Architectural Pattern
The application follows **Clean MVVM + Repository Pattern** with a **strictly decoupled AI Inference Engine**. No TensorFlow Lite, ONNX Runtime, ByteTrack, or tensor post-processing logic exists inside Jetpack Compose UI components.

```
┌─────────────────────────────────────────────────────────────────────────┐
│                    Jetpack Compose UI (Material 3)                      │
│   10 Screens • Portrait BottomBar / Landscape NavigationRail (Vehicle)  │
│   LiveDetectionScreen • DetectionOverlay (Canvas) • TelemetryHudBar     │
└───────────────────────────────────┬─────────────────────────────────────┘
                                    │ StateFlow / Events
┌───────────────────────────────────▼─────────────────────────────────────┐
│                        ViewModels & AppContainer                        │
│   LiveDetectionViewModel • ModelRegistry • ResearchRepo • SettingsRepo  │
└──────────────┬───────────────────────────────────────────┬──────────────┘
               │                                           │
┌──────────────▼────────────────────┐      ┌───────────────▼──────────────┐
│     CameraX Real-Time Pipeline    │      │     Local Persistence        │
│  CameraController (RGBA_8888)     │      │  Room SQLite (3 tables)      │
│  FramePreprocessor (Rotate+LBox)  │      │  FileProvider (CSV/JSON/MP4) │
│  CameraTelemetry (Real EMA FPS)   │      │  Local-only privacy default  │
└──────────────┬────────────────────┘      └──────────────────────────────┘
               │ Letterboxed Bitmap (320/416/640/960)
┌──────────────▼──────────────────────────────────────────────────────────┐
│                Modular AI Engine (UI-Independent)                       │
│  ObjectDetector (Interface)                                             │
│   ├─ Phase 1: Phase1PassThroughDetector (Pipeline verification)         │
│   ├─ Phase 2: Yolo11TfliteDetector / Yolo11OnnxDetector                 │
│   └─ Phase 3: Yolov8TfliteDetector / Yolov8OnnxDetector                 │
│  LabelRegistry (Configurable 64-class JSON + COCO-80 mapping)           │
│  ModelCompatibilityChecker (Validates .tflite/.onnx; blocks raw .pt)    │
│  ObjectTracker (ByteTrack Kalman + IoU association — Phase 4)           │
│  LineCrossingCounter (Virtual line A→B / B→A — Phase 4)                 │
└─────────────────────────────────────────────────────────────────────────┘
```

## 2. Incremental Roadmap (Phases 1–7)

| Phase | Scope | Integration Point |
| :--- | :--- | :--- |
| **Phase 1 (Complete)** | Full Android project, Gradle catalog, Material 3 10-screen UI, CameraX preview + orientation + letterbox preprocessor + real FPS telemetry, 64-class configurable taxonomy JSON, Room DB schema, model compatibility checker. | Complete working foundation |
| **Phase 2 (Complete)** | **YOLO11 Engine**: `Yolo11TfliteDetector` (FP16/INT8 + GPU/NNAPI delegates) & `Yolo11OnnxDetector`, anchor-free `[1, 4+C, N]` tensor decoding, configurable Confidence + IoU NMS, runtime `.tflite`/`.onnx` import. | `DetectorEngineManager` |
| **Phase 3 (Complete)** | **YOLOv8 Engine**: `Yolov8TfliteDetector` & `Yolov8OnnxDetector`, fused-NMS `[1, N, 6]` support, instant YOLO11 ↔ YOLOv8 runtime hot-swap. | `DetectorEngineManager` |
| **Phase 4 (Complete)** | **ByteTrack & Virtual Line Counting**: Constant-velocity prediction, two-stage high/low-confidence IoU matching, directional A→B / B→A line crossing with strict deduplication, 11-bucket dashboard + hourly stats. | `ByteTrackTracker` & `VirtualLineCounterImpl` |
| **Phase 5 (Complete)** | **Research Dashboard & YOLO11 vs YOLOv8 Comparison**: On-device profiler (FPS, avg/p95 latency, RAM, CPU, battery drain), ground-truth Precision/Recall/F1/mAP@0.5/mAP@0.5:0.95 evaluator, Compose Canvas charts. | `ModelBenchmarkRunner` & `GroundTruthEvaluator` |
| **Phase 6 (Complete)** | **Data Recording & Export**: Batched Room session recorder, opt-in GPS tagging, annotated PNG snapshots, CameraX `VideoCapture` MP4 recording, RFC 4180 CSV, Excel UTF-8 BOM CSV, JSON & Android FileProvider sharing. | `SessionRecorder` & `ResearchDataExporter` |
| **Phase 7 (Complete)** | **Performance Optimization & Release APK Readiness**: Persistent Jetpack DataStore settings, adaptive thermal/latency frame-skip governor, hardened R8/ProGuard rules, Gradle 8.11.1 wrapper config. | `DataStoreSettingsRepository` & `AdaptivePerformanceGovernor` |
