# YOLO11 & YOLOv8 Model Conversion Guide

PyTorch `.pt` checkpoints **cannot** execute directly in TensorFlow Lite or ONNX Runtime Mobile on Android. Always export models using the official Ultralytics export pipeline.

## 1. Install Export Dependencies (Python 3.10+)

```bash
pip install ultralytics onnx onnxruntime tensorflow
```

## 2. Export Pretrained YOLO11 & YOLOv8 Models

### TensorFlow Lite (FP16 — Recommended Default for GPU/CPU)
```bash
python scripts/export_yolo_models.py \
  --models yolo11n.pt yolo11s.pt yolo11m.pt yolov8n.pt yolov8s.pt yolov8m.pt \
  --imgsz 640 \
  --formats tflite \
  --half
```

### TensorFlow Lite (INT8 Quantized — Fastest on NPU / NNAPI / Mid-Range CPU)
INT8 quantization requires a representative calibration dataset (`--data`):
```bash
python scripts/export_yolo_models.py \
  --models yolo11n.pt yolov8n.pt \
  --imgsz 640 \
  --formats tflite \
  --int8 \
  --data coco128.yaml
```

### ONNX Runtime Mobile (`.onnx`)
```bash
python scripts/export_yolo_models.py \
  --models yolo11n.pt yolov8n.pt \
  --imgsz 640 \
  --formats onnx
```

## 3. Custom-Trained 64-Class Road Taxonomy Models
Standard COCO-80 pretrained weights cover overlapping classes (`pedestrian`, `bicycle`, `car`, `motorcycle`, `bus`, `lorry`, `traffic_light`, `stop_sign`, `parking_meter`, animals). To detect specialized road categories (e.g., `pothole`, `speed_limit_sign`, `ambulance`, `zebra_crossing`, `flooded_road`, `mpv`, `suv`, `pickup_truck`), train a custom YOLO11 or YOLOv8 model using the class indices in `app/src/main/assets/labels/road_taxonomy_64.json`, then export your `best.pt`:

```bash
python scripts/export_yolo_models.py \
  --models runs/detect/road64/weights/best.pt \
  --imgsz 640 \
  --formats tflite onnx \
  --half
```

Place the exported `.tflite` or `.onnx` files into `app/src/main/assets/models/`. Android's `noCompress` rule in `app/build.gradle.kts` preserves zero-copy memory mapping.
