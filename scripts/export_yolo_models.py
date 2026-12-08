"""
Official Ultralytics export pipeline for AI Road Detector (Android).

Compatible with Ultralytics 8.4+ (unified Google LiteRT / TFLite & ONNX Runtime).
Exports YOLO11 (n/s/m/l/x) and YOLOv8 (n/s/m/l/x) PyTorch checkpoints (.pt)
to Android-compatible TensorFlow Lite (.tflite) and ONNX (.onnx) formats.

Usage:
    pip install ultralytics onnx onnxruntime tensorflow
    python scripts/export_yolo_models.py --models yolo11n.pt yolov8n.pt --imgsz 640 --formats tflite
    python scripts/export_yolo_models.py --models yolo11n.pt yolov8n.pt --imgsz 640 --formats onnx
    python scripts/export_yolo_models.py --models yolo11n.pt --imgsz 640 --formats tflite --quantize int8 --data coco128.yaml
"""

import argparse
import shutil
from pathlib import Path
from ultralytics import YOLO

DEFAULT_ANDROID_MODELS_DIR = (
    Path(__file__).resolve().parent.parent / "app" / "src" / "main" / "assets" / "models"
)


def export_model(
    model_path: str,
    imgsz: int,
    formats: list[str],
    quantize: str,
    data_yaml: str | None,
    output_dir: Path,
) -> None:
    model = YOLO(model_path)
    stem = Path(model_path).stem

    for fmt in formats:
        export_kwargs: dict = {
            "imgsz": imgsz,
            "nms": False,  # App performs configurable Confidence + IoU NMS on-device
        }

        if fmt in ("tflite", "litert"):
            # Ultralytics 8.4.83+ uses unified 'litert' (outputs .tflite)
            export_kwargs["format"] = "litert"
            if quantize == "int8":
                if not data_yaml:
                    raise ValueError("--data <dataset.yaml> is required for INT8 calibration.")
                export_kwargs["int8"] = True
                export_kwargs["data"] = data_yaml
                suffix = "int8"
            elif quantize == "w8a32":
                export_kwargs["quantize"] = "w8a32"
                suffix = "int8"
            else:
                # FP32 (supported on all LiteRT/TFLite Android CPU, GPU, and NNAPI delegates)
                suffix = "float32"
            target_name = f"{stem}_{suffix}.tflite"
        elif fmt == "onnx":
            export_kwargs["format"] = "onnx"
            export_kwargs["opset"] = 17
            export_kwargs["simplify"] = True
            target_name = f"{stem}.onnx"
        else:
            raise ValueError(f"Unsupported format: {fmt}")

        print(f"[Export] {model_path} -> {export_kwargs['format']} (imgsz={imgsz}, quantize={quantize})")
        exported_path = Path(model.export(**export_kwargs))

        # Handle Ultralytics returning a directory (e.g. *_saved_model) or direct .tflite/.onnx file
        if exported_path.is_dir():
            candidates = sorted(exported_path.glob("*.tflite"))
            if not candidates:
                raise FileNotFoundError(f"No .tflite file found inside {exported_path}")
            exported_path = candidates[0]

        output_dir.mkdir(parents=True, exist_ok=True)
        dest = output_dir / target_name
        shutil.copy2(exported_path, dest)
        print(f"[Saved] {dest} ({dest.stat().st_size / (1024 * 1024):.2f} MB)")


def main() -> None:
    parser = argparse.ArgumentParser(description="Export YOLO11/YOLOv8 models for AI Road Detector")
    parser.add_argument(
        "--models",
        nargs="+",
        default=["yolo11n.pt", "yolov8n.pt"],
        help="Ultralytics .pt checkpoints (pretrained or custom-trained on 64-class road taxonomy)",
    )
    parser.add_argument("--imgsz", type=int, default=640, choices=[320, 416, 640, 960])
    parser.add_argument(
        "--formats",
        nargs="+",
        default=["tflite"],
        choices=["tflite", "litert", "onnx"],
    )
    parser.add_argument(
        "--quantize",
        type=str,
        default="fp32",
        choices=["fp32", "int8", "w8a32"],
        help="Quantization for LiteRT/TFLite: fp32 (default), int8 (requires --data), or w8a32 (dynamic INT8)",
    )
    parser.add_argument("--data", type=str, default=None, help="Calibration YAML required for --quantize int8")
    parser.add_argument(
        "--out",
        type=Path,
        default=DEFAULT_ANDROID_MODELS_DIR,
        help="Destination directory inside Android assets/models",
    )
    args = parser.parse_args()

    for m in args.models:
        export_model(
            model_path=m,
            imgsz=args.imgsz,
            formats=args.formats,
            quantize=args.quantize,
            data_yaml=args.data,
            output_dir=args.out,
        )


if __name__ == "__main__":
    main()
