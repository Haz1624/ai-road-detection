Place exported YOLO11 and YOLOv8 model files in this directory before building the APK,
or import them at runtime via the Model Selection screen.

Supported deployment formats:
- TensorFlow Lite (.tflite) — FP32, FP16, or INT8 quantized
- ONNX Runtime Mobile (.onnx / .ort) — FP32 or INT8 quantized

Expected filenames for built-in presets (see docs/MODEL_CONVERSION.md):
- yolo11n_float16.tflite / yolo11n_int8.tflite / yolo11n.onnx
- yolo11s_float16.tflite / yolo11s_int8.tflite / yolo11s.onnx
- yolo11m_float16.tflite / yolo11m_int8.tflite / yolo11m.onnx
- yolov8n_float16.tflite / yolov8n_int8.tflite / yolov8n.onnx
- yolov8s_float16.tflite / yolov8s_int8.tflite / yolov8s.onnx
- yolov8m_float16.tflite / yolov8m_int8.tflite / yolov8m.onnx

NOTE: Raw PyTorch .pt checkpoints cannot run directly on Android TFLite or ONNX Runtime.
Use scripts/export_yolo_models.py to export official Ultralytics checkpoints.
