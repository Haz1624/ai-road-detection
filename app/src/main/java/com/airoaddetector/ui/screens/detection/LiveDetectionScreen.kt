package com.airoaddetector.ui.screens.detection

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.airoaddetector.AppContainer
import com.airoaddetector.engine.inference.EngineStatus
import com.airoaddetector.camera.CameraController
import com.airoaddetector.domain.model.CameraOperatingMode
import com.airoaddetector.domain.model.DetectionRunState
import com.airoaddetector.domain.model.DetectorRuntimeConfig
import com.airoaddetector.domain.model.InputResolution
import com.airoaddetector.ui.components.DetectionOverlay
import com.airoaddetector.ui.components.TelemetryHudBar
import com.airoaddetector.ui.theme.AlertRedAccent
import com.airoaddetector.ui.theme.AmberAccent
import com.airoaddetector.ui.theme.EmeraldAccent
import java.util.Locale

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

    val uiState by viewModel.uiState.collectAsState()
    val config by viewModel.runtimeConfig.collectAsState()
    val activeModel by viewModel.activeModel.collectAsState()
    val engineStatus by container.detectorEngineManager.status.collectAsState()
    val countingLine by container.lineCounter.countingLine.collectAsState()

    // Automatically initialize / hot-swap the YOLO11 engine when model, resolution, or delegate changes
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

    if (!hasCameraPermission) {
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
            onFrameResult = viewModel::onFrameResult,
            onCameraError = viewModel::onCameraError
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            container.sessionRecorder.stopSession()
            cameraController.release()
        }
    }

    // Rebind CameraX whenever lens, resolution, or recording mode changes
    LaunchedEffect(config.lens, config.inputResolution, config.mode) {
        cameraController.bindToLifecycle(lifecycleOwner, previewView, config)
    }

    LaunchedEffect(config) {
        cameraController.updateRuntimeConfig(config)
    }

    LaunchedEffect(uiState.runState) {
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
                onSelectMode = viewModel::setOperatingMode,
                onSelectResolution = viewModel::setInputResolution,
                onConfidenceChange = viewModel::setConfidenceThreshold,
                onIouChange = viewModel::setIouThreshold,
                onToggleTuning = { viewModel.toggleControlsSheet(!uiState.showControlsSheet) },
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
                onSelectMode = viewModel::setOperatingMode,
                onSelectResolution = viewModel::setInputResolution,
                onConfidenceChange = viewModel::setConfidenceThreshold,
                onIouChange = viewModel::setIouThreshold,
                onToggleTuning = { viewModel.toggleControlsSheet(!uiState.showControlsSheet) },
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
    Box(modifier = modifier.background(Color.Black)) {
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

        // Primary Transport Controls (Start / Pause / Stop / Camera Switch / Model / Tune)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (uiState.runState) {
                DetectionRunState.IDLE, DetectionRunState.PAUSED -> {
                    Button(
                        onClick = onStart,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EmeraldAccent,
                            contentColor = Color(0xFF0B1220)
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
                            contentColor = Color(0xFF0B1220)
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
