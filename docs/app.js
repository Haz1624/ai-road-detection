// PEDVISION Web / iOS Safari On-Device YOLO11 & YOLOv8 Detector
// Runs 100% locally in-browser via ONNX Runtime Web (WASM) — no server upload.

const INPUT_SIZE = 640;
const LINE_Y_NORM = 0.62;

// Road-relevant COCO-80 classes mapped to PEDVISION category colors
const ROAD_CLASSES = {
  0: { label: "Pedestrian", color: "#22D3EE" },
  1: { label: "Bicycle", color: "#10B981" },
  2: { label: "Car", color: "#10B981" },
  3: { label: "Motorcycle", color: "#10B981" },
  5: { label: "Bus", color: "#10B981" },
  7: { label: "Lorry", color: "#10B981" },
  9: { label: "Traffic Light", color: "#F59E0B" },
  11: { label: "Stop Sign", color: "#F59E0B" },
  12: { label: "Parking Meter", color: "#A78BFA" },
  14: { label: "Animal", color: "#EF4444" },
  15: { label: "Animal", color: "#EF4444" },
  16: { label: "Animal", color: "#EF4444" },
  17: { label: "Animal", color: "#EF4444" },
  18: { label: "Animal", color: "#EF4444" },
  19: { label: "Animal", color: "#EF4444" }
};

// Configure single-threaded WASM so GitHub Pages works without COOP/COEP headers
if (typeof ort !== "undefined") {
  ort.env.wasm.numThreads = 1;
  ort.env.wasm.simd = true;
}

const videoEl = document.getElementById("cameraVideo");
const photoEl = document.getElementById("photoPreview");
const overlayCanvas = document.getElementById("overlayCanvas");
const overlayCtx = overlayCanvas.getContext("2d");

const statusChip = document.getElementById("statusChip");
const statusText = document.getElementById("statusText");
const statusBanner = document.getElementById("statusBanner");
const hudModel = document.getElementById("hudModel");
const hudFps = document.getElementById("hudFps");
const hudInf = document.getElementById("hudInf");
const hudObj = document.getElementById("hudObj");

const countTotalEl = document.getElementById("countTotal");
const countABEl = document.getElementById("countAB");
const countBAEl = document.getElementById("countBA");

const startBtn = document.getElementById("startBtn");
const stopBtn = document.getElementById("stopBtn");
const flipBtn = document.getElementById("flipBtn");
const photoInput = document.getElementById("photoInput");
const resetCountsBtn = document.getElementById("resetCountsBtn");
const modelSelect = document.getElementById("modelSelect");
const confSlider = document.getElementById("confSlider");
const confValue = document.getElementById("confValue");

// Offscreen letterbox canvas for 640x640 NCHW preprocessing
const prepCanvas = document.createElement("canvas");
prepCanvas.width = INPUT_SIZE;
prepCanvas.height = INPUT_SIZE;
const prepCtx = prepCanvas.getContext("2d", { willReadFrequently: true });
const inputFloat = new Float32Array(3 * INPUT_SIZE * INPUT_SIZE);

let session = null;
let loadedModelPath = null;
let mediaStream = null;
let isRunning = false;
let useRearCamera = true;
let smoothedFps = 0;

// Lightweight IoU tracker + virtual counting line state
let nextTrackId = 1;
let activeTracks = [];
const countedIds = new Set();
let countAB = 0;
let countBA = 0;

function setStatus(label, running, bannerMsg = null) {
  statusText.textContent = label;
  statusChip.classList.toggle("running", running);
  if (bannerMsg !== null) {
    statusBanner.innerHTML = bannerMsg;
    statusBanner.style.display = bannerMsg ? "block" : "none";
  }
}

async function ensureModelLoaded() {
  const path = modelSelect.value;
  if (session && loadedModelPath === path) return session;

  const modelLabel = path.includes("yolov8") ? "YOLOv8n INT8" : "YOLO11n INT8";
  hudModel.textContent = modelLabel;
  setStatus("LOADING", false, `Loading <strong>${modelLabel}</strong> locally in browser...`);

  try {
    session = await ort.InferenceSession.create(path, {
      executionProviders: ["wasm"]
    });
    loadedModelPath = path;
    setStatus("READY", false, `${modelLabel} loaded and ready.`);
    return session;
  } catch (err) {
    setStatus("ERROR", false, `Model load failed: ${err.message}`);
    throw err;
  }
}

function letterboxAndPack(source, srcW, srcH) {
  prepCtx.fillStyle = "rgb(114, 114, 114)";
  prepCtx.fillRect(0, 0, INPUT_SIZE, INPUT_SIZE);

  const scale = Math.min(INPUT_SIZE / srcW, INPUT_SIZE / srcH);
  const scaledW = srcW * scale;
  const scaledH = srcH * scale;
  const padX = (INPUT_SIZE - scaledW) * 0.5;
  const padY = (INPUT_SIZE - scaledH) * 0.5;

  prepCtx.drawImage(source, padX, padY, scaledW, scaledH);
  const { data } = prepCtx.getImageData(0, 0, INPUT_SIZE, INPUT_SIZE);

  const plane = INPUT_SIZE * INPUT_SIZE;
  for (let i = 0; i < plane; i++) {
    const p = i * 4;
    inputFloat[i] = data[p] / 255.0;
    inputFloat[plane + i] = data[p + 1] / 255.0;
    inputFloat[2 * plane + i] = data[p + 2] / 255.0;
  }

  return { scale, padX, padY, srcW, srcH };
}

function iou(a, b) {
  const x1 = Math.max(a.left, b.left);
  const y1 = Math.max(a.top, b.top);
  const x2 = Math.min(a.right, b.right);
  const y2 = Math.min(a.bottom, b.bottom);
  const inter = Math.max(0, x2 - x1) * Math.max(0, y2 - y1);
  if (inter <= 0) return 0;
  const areaA = (a.right - a.left) * (a.bottom - a.top);
  const areaB = (b.right - b.left) * (b.bottom - b.top);
  return inter / (areaA + areaB - inter);
}

function decodeYoloOutput(outputTensor, lb, confThresh, iouThresh = 0.45) {
  const dims = outputTensor.dims;
  const data = outputTensor.data;
  const numChannels = dims[1];
  const numAnchors = dims[2];
  const numClasses = numChannels - 4;

  const candidates = [];
  for (let a = 0; a < numAnchors; a++) {
    let bestCls = -1;
    let bestScore = confThresh;
    for (let c = 0; c < numClasses; c++) {
      if (!ROAD_CLASSES[c]) continue;
      const score = data[(4 + c) * numAnchors + a];
      if (score > bestScore) {
        bestScore = score;
        bestCls = c;
      }
    }
    if (bestCls < 0) continue;

    const cx = data[a];
    const cy = data[numAnchors + a];
    const w = data[2 * numAnchors + a];
    const h = data[3 * numAnchors + a];

    const left = Math.max(0, Math.min(1, ((cx - w * 0.5 - lb.padX) / lb.scale) / lb.srcW));
    const top = Math.max(0, Math.min(1, ((cy - h * 0.5 - lb.padY) / lb.scale) / lb.srcH));
    const right = Math.max(0, Math.min(1, ((cx + w * 0.5 - lb.padX) / lb.scale) / lb.srcW));
    const bottom = Math.max(0, Math.min(1, ((cy + h * 0.5 - lb.padY) / lb.scale) / lb.srcH));
    if (right <= left || bottom <= top) continue;

    const meta = ROAD_CLASSES[bestCls];
    candidates.push({
      classId: bestCls,
      label: meta.label,
      color: meta.color,
      conf: bestScore,
      left,
      top,
      right,
      bottom
    });
  }

  candidates.sort((a, b) => b.conf - a.conf);
  const kept = [];
  for (const cand of candidates) {
    let suppressed = false;
    for (const k of kept) {
      if (k.classId === cand.classId && iou(k, cand) > iouThresh) {
        suppressed = true;
        break;
      }
    }
    if (!suppressed) kept.push(cand);
    if (kept.length >= 60) break;
  }
  return kept;
}

function updateTrackerAndLine(detections) {
  const nextTracks = [];
  const usedTrackIds = new Set();

  for (const det of detections) {
    let bestTrack = null;
    let bestIou = 0.25;
    for (const tr of activeTracks) {
      if (usedTrackIds.has(tr.id)) continue;
      const overlap = iou(tr, det);
      if (overlap > bestIou) {
        bestIou = overlap;
        bestTrack = tr;
      }
    }

    const cy = (det.top + det.bottom) * 0.5;
    if (bestTrack) {
      usedTrackIds.add(bestTrack.id);
      const prevCy = bestTrack.cy;
      if (!countedIds.has(bestTrack.id)) {
        if (prevCy < LINE_Y_NORM && cy >= LINE_Y_NORM) {
          countedIds.add(bestTrack.id);
          countAB++;
          updateCountUi();
        } else if (prevCy > LINE_Y_NORM && cy <= LINE_Y_NORM) {
          countedIds.add(bestTrack.id);
          countBA++;
          updateCountUi();
        }
      }
      nextTracks.push({ ...det, id: bestTrack.id, cy });
    } else {
      nextTracks.push({ ...det, id: nextTrackId++, cy });
    }
  }
  activeTracks = nextTracks;
  return nextTracks;
}

function updateCountUi() {
  countABEl.textContent = countAB;
  countBAEl.textContent = countBA;
  countTotalEl.textContent = countAB + countBA;
}

function drawOverlay(tracked, srcW, srcH, showLine) {
  const rect = overlayCanvas.getBoundingClientRect();
  const dpr = Math.min(window.devicePixelRatio || 1, 2);
  overlayCanvas.width = Math.round(rect.width * dpr);
  overlayCanvas.height = Math.round(rect.height * dpr);
  overlayCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  overlayCtx.clearRect(0, 0, rect.width, rect.height);

  // Compute object-fit: contain box inside viewport
  const scale = Math.min(rect.width / srcW, rect.height / srcH);
  const drawW = srcW * scale;
  const drawH = srcH * scale;
  const offX = (rect.width - drawW) * 0.5;
  const offY = (rect.height - drawH) * 0.5;

  if (showLine) {
    const y = offY + LINE_Y_NORM * drawH;
    overlayCtx.save();
    overlayCtx.strokeStyle = "#22D3EE";
    overlayCtx.lineWidth = 2.5;
    overlayCtx.setLineDash([8, 6]);
    overlayCtx.beginPath();
    overlayCtx.moveTo(offX + drawW * 0.08, y);
    overlayCtx.lineTo(offX + drawW * 0.92, y);
    overlayCtx.stroke();
    overlayCtx.setLineDash([]);
    overlayCtx.fillStyle = "#22D3EE";
    overlayCtx.font = "600 11px ui-monospace, monospace";
    overlayCtx.fillText("A ↔ B COUNTING LINE", offX + drawW * 0.1, y - 6);
    overlayCtx.restore();
  }

  overlayCtx.font = "700 12px ui-monospace, monospace";
  for (const obj of tracked) {
    const x1 = offX + obj.left * drawW;
    const y1 = offY + obj.top * drawH;
    const bw = (obj.right - obj.left) * drawW;
    const bh = (obj.bottom - obj.top) * drawH;

    overlayCtx.strokeStyle = obj.color;
    overlayCtx.lineWidth = 2.5;
    overlayCtx.strokeRect(x1, y1, bw, bh);

    const text = obj.id ? `#${obj.id} ${obj.label} ${Math.round(obj.conf * 100)}%` : `${obj.label} ${Math.round(obj.conf * 100)}%`;
    const tw = overlayCtx.measureText(text).width + 10;
    const ty = Math.max(0, y1 - 20);
    overlayCtx.fillStyle = obj.color;
    overlayCtx.fillRect(x1, ty, tw, 20);
    overlayCtx.fillStyle = "#06101C";
    overlayCtx.fillText(text, x1 + 5, ty + 14);
  }
}

async function runSingleInference(source, srcW, srcH, trackEnabled) {
  const s = await ensureModelLoaded();
  const lb = letterboxAndPack(source, srcW, srcH);
  const inputTensor = new ort.Tensor("float32", inputFloat, [1, 3, INPUT_SIZE, INPUT_SIZE]);
  const inputName = s.inputNames[0];

  const t0 = performance.now();
  const outputs = await s.run({ [inputName]: inputTensor });
  const infMs = performance.now() - t0;

  const outTensor = outputs[s.outputNames[0]];
  const dets = decodeYoloOutput(outTensor, lb, parseFloat(confSlider.value));
  const tracked = trackEnabled ? updateTrackerAndLine(dets) : dets;

  hudInf.textContent = `${Math.round(infMs)}ms`;
  hudObj.textContent = tracked.length;
  drawOverlay(tracked, srcW, srcH, trackEnabled);
  return infMs;
}

async function cameraLoop() {
  if (!isRunning) return;
  const frameStart = performance.now();
  if (videoEl.readyState >= 2 && videoEl.videoWidth > 0) {
    try {
      await runSingleInference(videoEl, videoEl.videoWidth, videoEl.videoHeight, true);
      const dt = (performance.now() - frameStart) / 1000;
      const instFps = dt > 0 ? 1 / dt : 0;
      smoothedFps = smoothedFps === 0 ? instFps : smoothedFps * 0.8 + instFps * 0.2;
      hudFps.textContent = smoothedFps.toFixed(1);
    } catch (err) {
      setStatus("ERROR", false, `Inference error: ${err.message}`);
      stopCamera();
      return;
    }
  }
  if (isRunning) {
    requestAnimationFrame(cameraLoop);
  }
}

async function startCamera() {
  try {
    stopCamera();
    await ensureModelLoaded();
    photoEl.style.display = "none";
    videoEl.style.display = "block";

    mediaStream = await navigator.mediaDevices.getUserMedia({
      audio: false,
      video: {
        facingMode: { ideal: useRearCamera ? "environment" : "user" },
        width: { ideal: 1280 },
        height: { ideal: 720 }
      }
    });
    videoEl.srcObject = mediaStream;
    await videoEl.play();

    isRunning = true;
    smoothedFps = 0;
    startBtn.disabled = true;
    stopBtn.disabled = false;
    setStatus("RUNNING", true, "");
    requestAnimationFrame(cameraLoop);
  } catch (err) {
    setStatus("IDLE", false, `Camera unavailable (${err.message}). Try <strong>Detect Photo</strong> instead.`);
  }
}

function stopCamera() {
  isRunning = false;
  if (mediaStream) {
    mediaStream.getTracks().forEach((t) => t.stop());
    mediaStream = null;
  }
  videoEl.srcObject = null;
  startBtn.disabled = false;
  stopBtn.disabled = true;
  setStatus("IDLE", false);
}

startBtn.addEventListener("click", startCamera);
stopBtn.addEventListener("click", () => {
  stopCamera();
  setStatus("IDLE", false, "Stopped. Tap <strong>Start Camera</strong> or <strong>Detect Photo</strong>.");
});

flipBtn.addEventListener("click", () => {
  useRearCamera = !useRearCamera;
  if (isRunning) startCamera();
});

resetCountsBtn.addEventListener("click", () => {
  countAB = 0;
  countBA = 0;
  activeTracks = [];
  countedIds.clear();
  nextTrackId = 1;
  updateCountUi();
});

modelSelect.addEventListener("change", async () => {
  session = null;
  loadedModelPath = null;
  if (isRunning) {
    await ensureModelLoaded();
    setStatus("RUNNING", true, "");
  } else {
    hudModel.textContent = modelSelect.value.includes("yolov8") ? "YOLOv8n INT8" : "YOLO11n INT8";
  }
});

confSlider.addEventListener("input", () => {
  confValue.textContent = parseFloat(confSlider.value).toFixed(2);
});

photoInput.addEventListener("change", async (e) => {
  const file = e.target.files?.[0];
  if (!file) return;
  stopCamera();
  videoEl.style.display = "none";
  photoEl.style.display = "block";

  const url = URL.createObjectURL(file);
  photoEl.onload = async () => {
    try {
      setStatus("RUNNING", true, "Analyzing photo...");
      await runSingleInference(photoEl, photoEl.naturalWidth, photoEl.naturalHeight, false);
      hudFps.textContent = "—";
      setStatus("PHOTO", true, "");
    } catch (err) {
      setStatus("ERROR", false, `Photo error: ${err.message}`);
    } finally {
      URL.revokeObjectURL(url);
    }
  };
  photoEl.src = url;
});
