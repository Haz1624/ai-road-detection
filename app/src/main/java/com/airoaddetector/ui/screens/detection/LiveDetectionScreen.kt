package com.airoaddetector.ui.screens.detection

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airoaddetector.AppContainer
import com.airoaddetector.camera.CameraController
import com.airoaddetector.camera.OfflineMediaAnalyzer
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.DetectionRunState
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.FrameDetectionResult
import com.airoaddetector.domain.model.InputResolution
import com.airoaddetector.domain.model.TrackedObject
import com.airoaddetector.engine.inference.EngineStatus
import com.airoaddetector.ui.components.DetectionOverlay
import com.airoaddetector.ui.components.TelemetryHudBar
import com.airoaddetector.ui.theme.AlertRedAccent
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import com.airoaddetector.ui.theme.SlateNavy950
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun LiveDetectionScreen(
    container: AppContainer,
    viewModel: LiveDetectionViewModel,
    onNavigateToModels: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()

    val uiState by viewModel.uiState.collectAsState()
    val config by viewModel.runtimeConfig.collectAsState()
    val activeModel by viewModel.activeModel.collectAsState()
    val engineStatus by container.detectorEngineManager.status.collectAsState()
    val countingLine by container.lineCounter.countingLine.collectAsState()

    val isOfflineMode = config.mode == CameraOperatingMode.IMAGE_DETECTION ||
        config.mode == CameraOperatingMode.RECORDED_VIDEO_ANALYSIS

    var replayJob by remember { mutableStateOf<Job?>(null) }
    var recentRecordings by remember { mutableStateOf<List<File>>(emptyList()) }

    fun scanRecentRecordings(): List<File> {
        val dir = File(context.filesDir, "recordings")
        return dir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mp4", ignoreCase = true) && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
    }

    // Refresh recent app-private recordings when entering Replay mode or after recording stops
    LaunchedEffect(config.mode, uiState.runState) {
        if (config.mode == CameraOperatingMode.RECORDED_VIDEO_ANALYSIS || uiState.runState == DetectionRunState.IDLE) {
            if (uiState.runState == DetectionRunState.IDLE) {
                delay(250L) // allow MediaMuxer to finalize MP4 trailer
            }
            recentRecordings = scanRecentRecordings()
        }
    }

    // Automatically initialize / hot-swap the YOLO11/YOLOv8 engine when model, resolution, or delegate changes
    LaunchedEffect(activeModel.id, config.inputResolution, config.preferredDelegate) {
        container.detectorEngineManager.loadModel(
            spec = activeModel,
            requestedInputSize = config.inputResolution.size,
            delegate = config.preferredDelegate
        )
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        replayJob?.cancel()
        replayJob = scope.launch {
            viewModel.setOfflineAnalyzing(true, "Analyzing selected road image...")
            val result = OfflineMediaAnalyzer.analyzeImageUri(
                context = context,
                uri = uri,
                engineManager = container.detectorEngineManager,
                confidenceThreshold = config.confidenceThreshold,
                iouThreshold = config.iouThreshold,
                plateRecognizer = container.plateRecognizer,
                enablePlateDetection = config.enableMalaysiaPlateDetection
            )
            result.onSuccess { imgResult ->
                val nowMs = System.currentTimeMillis()
                val tracked = imgResult.trackedObjects
                val plateCount = tracked.count { it.licensePlate != null }
                val frameResult = FrameDetectionResult(
                    frameTimestampMs = nowMs,
                    sourceWidth = imgResult.bitmap.width,
                    sourceHeight = imgResult.bitmap.height,
                    rotationDegrees = 0,
                    modelName = imgResult.modelName,
                    inputResolution = imgResult.inputResolution,
                    inferenceTimeMs = imgResult.inferenceMs,
                    preprocessTimeMs = 0f,
                    postprocessTimeMs = 0f,
                    fps = if (imgResult.inferenceMs > 0f) 1000f / imgResult.inferenceMs else 0f,
                    trackedObjects = tracked,
                    isDetectorActive = true
                )
                val plateSuffix = if (plateCount > 0) " • $plateCount MY plate(s)" else ""
                viewModel.updateOfflineFrame(
                    bitmap = imgResult.bitmap,
                    result = frameResult,
                    progress = null,
                    statusMessage = "${tracked.size} objects detected$plateSuffix (${imgResult.inferenceMs.roundToInt()} ms)"
                )
                viewModel.setOfflineAnalyzing(false)
            }.onFailure { err ->
                viewModel.setOfflineAnalyzing(false, err.message ?: "Image analysis failed.")
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        replayJob?.cancel()
        replayJob = scope.launch {
            viewModel.setOfflineAnalyzing(true, "Replaying traffic video at 5 FPS...")
            val result = OfflineMediaAnalyzer.analyzeVideoUri(
                context = context,
                uri = uri,
                engineManager = container.detectorEngineManager,
                tracker = container.activeTracker,
                lineCounter = container.lineCounter,
                sessionRecorder = container.sessionRecorder,
                modelSpec = activeModel,
                config = config,
                plateRecognizer = container.plateRecognizer
            ) { frameBitmap, frameResult, progress ->
                val pct = (progress * 100f).roundToInt()
                viewModel.updateOfflineFrame(
                    bitmap = frameBitmap,
                    result = frameResult,
                    progress = progress,
                    statusMessage = "Replay $pct% • ${frameResult.trackedObjects.size} tracked"
                )
            }
            result.onSuccess { frames ->
                viewModel.setOfflineAnalyzing(
                    analyzing = false,
                    statusMessage = "Replay complete • $frames frames analyzed"
                )
            }.onFailure { err ->
                viewModel.setOfflineAnalyzing(
                    analyzing = false,
                    statusMessage = err.message ?: "Video replay failed."
                )
            }
        }
    }

    if (!isOfflineMode && !hasCameraPermission) {
        CameraPermissionGate(
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) }
        )
        return
    }

    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.PERFORMANCE
        }
    }

    val cameraController = remember {
        CameraController(
            context = context,
            engineManager = container.detectorEngineManager,
            trackerProvider = { container.activeTracker },
            lineCounter = container.lineCounter,
            sessionRecorder = container.sessionRecorder,
            plateRecognizer = container.plateRecognizer,
            onFrameResult = viewModel::onFrameResult,
            onCameraError = viewModel::onCameraError
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            replayJob?.cancel()
            container.sessionRecorder.stopSession()
            cameraController.release()
        }
    }

    // Rebind CameraX only for live camera modes; cleanly stop camera recording when entering offline mode
    LaunchedEffect(config.lens, config.inputResolution, config.mode, hasCameraPermission) {
        if (!isOfflineMode && hasCameraPermission) {
            replayJob?.cancel()
            cameraController.bindToLifecycle(lifecycleOwner, previewView, config)
        } else {
            cameraController.stopVideoRecording()
            container.sessionRecorder.stopSession()
        }
    }

    LaunchedEffect(config) {
        cameraController.updateRuntimeConfig(config)
    }

    LaunchedEffect(uiState.runState, isOfflineMode) {
        if (isOfflineMode) return@LaunchedEffect
        cameraController.updateRunState(uiState.runState)
        when (uiState.runState) {
            DetectionRunState.RUNNING -> {
                if (container.sessionRecorder.activeSessionId.value == null) {
                    val videoFile = if (config.mode == CameraOperatingMode.VIDEO_RECORDING_AND_DETECTION) {
                        cameraController.startVideoRecording()
                    } else {
                        null
                    }
                    container.sessionRecorder.startSession(
                        modelSpec = activeModel,
                        inputResolution = config.inputResolution.size,
                        mode = config.mode,
                        videoFilename = videoFile
                    )
                }
            }
            DetectionRunState.IDLE -> {
                cameraController.stopVideoRecording()
                container.sessionRecorder.stopSession()
            }
            DetectionRunState.PAUSED -> Unit
        }
    }

    // Keep screen active in Mounted Vehicle Camera Mode
    val keepScreenOn = config.mode == CameraOperatingMode.MOUNTED_VEHICLE_MODE &&
        config.keepScreenOnInVehicleMode
    DisposableEffect(keepScreenOn) {
        previewView.keepScreenOn = keepScreenOn
        onDispose { previewView.keepScreenOn = false }
    }

    val onSaveSnapshot: () -> Unit = {
        val bmp = uiState.offlinePreviewBitmap
        val objects = uiState.latestFrame?.trackedObjects.orEmpty()
        if (bmp != null) {
            scope.launch {
                val saved = container.sessionRecorder.saveAnnotatedSnapshot(bmp, objects)
                saved.onSuccess { file ->
                    viewModel.setOfflineStatus("Snapshot saved: ${file.name}")
                }.onFailure { err ->
                    viewModel.setOfflineStatus(err.message ?: "Failed to save snapshot.")
                }
            }
        }
    }

    val onReplayLocalFile: (File) -> Unit = { file ->
        replayJob?.cancel()
        replayJob = scope.launch {
            viewModel.setOfflineAnalyzing(true, "Replaying ${file.name} at 5 FPS...")
            val result = OfflineMediaAnalyzer.analyzeVideoFile(
                context = context,
                file = file,
                engineManager = container.detectorEngineManager,
                tracker = container.activeTracker,
                lineCounter = container.lineCounter,
                sessionRecorder = container.sessionRecorder,
                modelSpec = activeModel,
                config = config,
                plateRecognizer = container.plateRecognizer
            ) { frameBitmap, frameResult, progress ->
                val pct = (progress * 100f).roundToInt()
                viewModel.updateOfflineFrame(
                    bitmap = frameBitmap,
                    result = frameResult,
                    progress = progress,
                    statusMessage = "Replay ${file.name} ($pct%) • ${frameResult.trackedObjects.size} tracked"
                )
            }
            result.onSuccess { frames ->
                viewModel.setOfflineAnalyzing(
                    analyzing = false,
                    statusMessage = "Replay complete • $frames frames analyzed"
                )
            }.onFailure { err ->
                viewModel.setOfflineAnalyzing(
                    analyzing = false,
                    statusMessage = err.message ?: "Video replay failed."
                )
            }
        }
    }

    val onStopReplay: () -> Unit = {
        replayJob?.cancel()
        replayJob = null
        viewModel.setOfflineAnalyzing(false, "Replay stopped.")
    }

    if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize()) {
            CameraViewport(
                previewView = previewView,
                uiState = uiState.copy(countingLine = countingLine),
                config = config,
                activeModelName = activeModel.variant.code.uppercase(),
                engineStatus = engineStatus,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            )
            VerticalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )
            ControlsPanel(
                uiState = uiState,
                config = config,
                activeModelTitle = activeModel.variant.displayName,
                onStart = viewModel::startDetection,
                onPause = viewModel::pauseDetection,
                onStop = viewModel::stopDetection,
                onSwitchCamera = viewModel::toggleCameraLens,
                onQuickSwitchFamily = viewModel::quickToggleYoloFamily,
                onNavigateToModels = onNavigateToModels,
                onSelectMode = { mode ->
                    replayJob?.cancel()
                    replayJob = null
                    viewModel.setOperatingMode(mode)
                },
                onSelectResolution = viewModel::setInputResolution,
                onConfidenceChange = viewModel::setConfidenceThreshold,
                onIouChange = viewModel::setIouThreshold,
                onToggleTuning = { viewModel.toggleControlsSheet(!uiState.showControlsSheet) },
                onPickImage = { imagePickerLauncher.launch("image/*") },
                onSaveSnapshot = onSaveSnapshot,
                onPickVideo = { videoPickerLauncher.launch("video/*") },
                onReplayRecording = onReplayLocalFile,
                recentRecordings = recentRecordings,
                onStopReplay = onStopReplay,
                modifier = Modifier
                    .width(324.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surface)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            )
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            CameraViewport(
                previewView = previewView,
                uiState = uiState.copy(countingLine = countingLine),
                config = config,
                activeModelName = activeModel.variant.code.uppercase(),
                engineStatus = engineStatus,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )
            ControlsPanel(
                uiState = uiState,
                config = config,
                activeModelTitle = activeModel.variant.displayName,
                onStart = viewModel::startDetection,
                onPause = viewModel::pauseDetection,
                onStop = viewModel::stopDetection,
                onSwitchCamera = viewModel::toggleCameraLens,
                onQuickSwitchFamily = viewModel::quickToggleYoloFamily,
                onNavigateToModels = onNavigateToModels,
                onSelectMode = { mode ->
                    replayJob?.cancel()
                    replayJob = null
                    viewModel.setOperatingMode(mode)
                },
                onSelectResolution = viewModel::setInputResolution,
                onConfidenceChange = viewModel::setConfidenceThreshold,
                onIouChange = viewModel::setIouThreshold,
                onToggleTuning = { viewModel.toggleControlsSheet(!uiState.showControlsSheet) },
                onPickImage = { imagePickerLauncher.launch("image/*") },
                onSaveSnapshot = onSaveSnapshot,
                onPickVideo = { videoPickerLauncher.launch("video/*") },
                onReplayRecording = onReplayLocalFile,
                recentRecordings = recentRecordings,
                onStopReplay = onStopReplay,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun CameraViewport(
    previewView: PreviewView,
    uiState: LiveDetectionUiState,
    config: DetectorRuntimeConfig,
    activeModelName: String,
    engineStatus: EngineStatus,
    modifier: Modifier = Modifier
) {
    val isOfflineMode = config.mode == CameraOperatingMode.IMAGE_DETECTION ||
        config.mode == CameraOperatingMode.RECORDED_VIDEO_ANALYSIS

    Box(modifier = modifier.background(if (isOfflineMode) SlateNavy950 else Color.Black)) {
        if (isOfflineMode) {
            val previewBmp = uiState.offlinePreviewBitmap
            if (previewBmp != null && !previewBmp.isRecycled) {
                val aspect = (previewBmp.width.toFloat() / previewBmp.height.coerceAtLeast(1).toFloat())
                    .coerceIn(0.4f, 2.5f)
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .aspectRatio(aspect)
                ) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = "Analyzed offline frame",
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier.fillMaxSize()
                    )
                    DetectionOverlay(
                        trackedObjects = uiState.latestFrame?.trackedObjects.orEmpty(),
                        countingLine = uiState.countingLine,
                        showBoundingBoxes = config.showBoundingBoxes,
                        showTrackIds = config.showTrackIds,
                        showCountingLine = config.showVirtualCountingLine &&
                            config.mode == CameraOperatingMode.RECORDED_VIDEO_ANALYSIS,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (config.mode == CameraOperatingMode.IMAGE_DETECTION) {
                            Icons.Default.Image
                        } else {
                            Icons.Default.VideoLibrary
                        },
                        contentDescription = null,
                        tint = CyanAccent400,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = if (config.mode == CameraOperatingMode.IMAGE_DETECTION) {
                            "Offline Road Image Detection"
                        } else {
                            "Recorded Traffic Video Replay"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    Text(
                        text = if (config.mode == CameraOperatingMode.IMAGE_DETECTION) {
                            "Tap \"Pick Road Image\" below to run on-device YOLO detection and export annotated snapshots."
                        } else {
                            "Tap a Recent Recording or \"Pick Gallery Video\" below to replay recorded footage at 5 FPS with tracking & line counting."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        } else {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            DetectionOverlay(
                trackedObjects = uiState.latestFrame?.trackedObjects.orEmpty(),
                countingLine = uiState.countingLine,
                showBoundingBoxes = config.showBoundingBoxes,
                showTrackIds = config.showTrackIds,
                showCountingLine = config.showVirtualCountingLine,
                modifier = Modifier.fillMaxSize()
            )
        }

        TelemetryHudBar(
            modelName = uiState.latestFrame?.modelName ?: activeModelName,
            inputResolution = config.inputResolution.size,
            fps = uiState.latestFrame?.fps ?: 0f,
            inferenceMs = uiState.latestFrame?.inferenceTimeMs ?: 0f,
            detectedCount = uiState.latestFrame?.trackedObjects?.size ?: 0,
            runState = uiState.runState,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 12.dp, start = 12.dp, end = 12.dp)
        )

        if (config.mode == CameraOperatingMode.VIDEO_RECORDING_AND_DETECTION &&
            uiState.runState == DetectionRunState.RUNNING
        ) {
            Surface(
                color = Color(0xD90B1220),
                border = BorderStroke(1.dp, AlertRedAccent.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AlertRedAccent)
                    )
                    Text(
                        text = "REC • MP4",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        if (config.mode == CameraOperatingMode.MOUNTED_VEHICLE_MODE) {
            Surface(
                color = Color(0xCC0891B2),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(12.dp)
            ) {
                Text(
                    text = "VEHICLE MOUNT MODE • SCREEN AWAKE",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        // Offline video replay progress bar & status pill
        if (isOfflineMode && (uiState.offlineProgress != null || uiState.offlineStatusMessage != null)) {
            Surface(
                color = Color(0xD90B1220),
                border = BorderStroke(1.dp, CyanAccent400.copy(alpha = 0.35f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.offlineStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White
                        )
                    }
                    uiState.offlineProgress?.let { progress ->
                        LinearProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            color = EmeraldAccent,
                            trackColor = Color(0xFF1E293B),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }
            }
        }

        if (!engineStatus.isReady) {
            Surface(
                color = Color(0xD91E293B),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            ) {
                Text(
                    text = engineStatus.statusMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }

        uiState.cameraError?.let { err ->
            Surface(
                color = AlertRedAccent.copy(alpha = 0.9f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(12.dp)
            ) {
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun ControlsPanel(
    uiState: LiveDetectionUiState,
    config: DetectorRuntimeConfig,
    activeModelTitle: String,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onStop: () -> Unit,
    onSwitchCamera: () -> Unit,
    onQuickSwitchFamily: () -> Unit,
    onNavigateToModels: () -> Unit,
    onSelectMode: (CameraOperatingMode) -> Unit,
    onSelectResolution: (InputResolution) -> Unit,
    onConfidenceChange: (Float) -> Unit,
    onIouChange: (Float) -> Unit,
    onToggleTuning: () -> Unit,
    onPickImage: () -> Unit,
    onSaveSnapshot: () -> Unit,
    onPickVideo: () -> Unit,
    onReplayRecording: (File) -> Unit,
    recentRecordings: List<File>,
    onStopReplay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Operating Mode Strip (5 modes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CameraOperatingMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.mode == mode,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.shortLabel, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        // Recent app-private MP4 recordings strip in Replay mode
        if (config.mode == CameraOperatingMode.RECORDED_VIDEO_ANALYSIS && recentRecordings.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Recent Recordings (${recentRecordings.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    recentRecordings.forEach { file ->
                        FilterChip(
                            selected = false,
                            enabled = !uiState.isAnalyzingOffline,
                            onClick = { onReplayRecording(file) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = file.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        )
                    }
                }
            }
        }

        // Primary Transport / Offline Action Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (config.mode) {
                CameraOperatingMode.IMAGE_DETECTION -> {
                    Button(
                        onClick = onPickImage,
                        enabled = !uiState.isAnalyzingOffline,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = SlateNavy950
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Pick Road Image",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    OutlinedButton(
                        onClick = onSaveSnapshot,
                        enabled = uiState.offlinePreviewBitmap != null && !uiState.isAnalyzingOffline,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (uiState.offlinePreviewBitmap != null) {
                                CyanAccent400.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            }
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Default.SaveAlt, contentDescription = "Save Snapshot", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Save Snapshot",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                CameraOperatingMode.RECORDED_VIDEO_ANALYSIS -> {
                    Button(
                        onClick = onPickVideo,
                        enabled = !uiState.isAnalyzingOffline,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = SlateNavy950
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Pick Gallery Video",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }

                    OutlinedButton(
                        onClick = onStopReplay,
                        enabled = uiState.isAnalyzingOffline,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (uiState.isAnalyzingOffline) {
                                AlertRedAccent.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AlertRedAccent,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop Replay", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Stop Replay",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                else -> {
                    when (uiState.runState) {
                        DetectionRunState.IDLE, DetectionRunState.PAUSED -> {
                            Button(
                                onClick = onStart,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = EmeraldAccent,
                                    contentColor = SlateNavy950
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.runState == DetectionRunState.PAUSED) "Resume" else "Start",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        DetectionRunState.RUNNING -> {
                            Button(
                                onClick = onPause,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberAccent,
                                    contentColor = SlateNavy950
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                            ) {
                                Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Pause",
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onStop,
                        enabled = uiState.runState != DetectionRunState.IDLE,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (uiState.runState != DetectionRunState.IDLE) {
                                AlertRedAccent.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            }
                        ),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = AlertRedAccent,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Default.Stop, contentDescription = "Stop Detection", modifier = Modifier.size(18.dp))
                    }

                    DeckIconAction(
                        icon = Icons.Default.Cameraswitch,
                        contentDescription = "Switch Rear/Front Camera",
                        active = false,
                        onClick = onSwitchCamera
                    )
                }
            }

            DeckIconAction(
                icon = Icons.Default.Memory,
                contentDescription = "Switch AI Model",
                active = false,
                onClick = onNavigateToModels
            )

            DeckIconAction(
                icon = Icons.Default.Tune,
                contentDescription = "Thresholds & Resolution",
                active = uiState.showControlsSheet,
                onClick = onToggleTuning
            )
        }

        // Collapsible Tuning Section (Confidence, IoU, Resolution 320/416/640/960)
        if (uiState.showControlsSheet) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ACTIVE MODEL",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = activeModelTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedButton(
                            onClick = onQuickSwitchFamily,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "YOLO11 ↔ YOLOv8",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                    TuningValueHeader(
                        label = "Confidence Threshold",
                        value = String.format(Locale.US, "%.2f", config.confidenceThreshold)
                    )
                    Slider(
                        value = config.confidenceThreshold,
                        onValueChange = onConfidenceChange,
                        valueRange = 0.10f..0.90f
                    )

                    TuningValueHeader(
                        label = "IoU Threshold (NMS)",
                        value = String.format(Locale.US, "%.2f", config.iouThreshold)
                    )
                    Slider(
                        value = config.iouThreshold,
                        onValueChange = onIouChange,
                        valueRange = 0.10f..0.90f
                    )

                    Text(
                        text = "Detection Input Resolution",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InputResolution.entries.forEach { res ->
                            FilterChip(
                                selected = config.inputResolution == res,
                                onClick = { onSelectResolution(res) },
                                label = { Text(res.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckIconAction(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            }
        ),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.size(44.dp)
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun TuningValueHeader(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium
        )
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            shape = RoundedCornerShape(6.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun CameraPermissionGate(onRequestPermission: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = Icons.Default.Videocam,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.height(56.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            text = "Camera Permission Required",
            style = MaterialTheme.typography.headlineMedium
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "AI Road Detector processes live camera frames locally on your smartphone using YOLO11 and YOLOv8. No camera footage is uploaded without your explicit action.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onRequestPermission) {
            Text("Grant Camera Access")
        }
    }
}
