package com.airoaddetector.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * All 10 primary application screens specified in Section 11.
 */
enum class AppDestination(
    val route: String,
    val title: String,
    val shortLabel: String,
    val icon: ImageVector,
    val showInPrimaryBar: Boolean = false
) {
    HomeDashboard("home", "Home Dashboard", "Home", Icons.Default.Dashboard, showInPrimaryBar = true),
    LiveDetection("live_detection", "Live Object Detection", "Detect", Icons.Default.Videocam, showInPrimaryBar = true),
    TrafficCounting("traffic_counting", "Traffic Counting", "Count", Icons.Default.DirectionsCar, showInPrimaryBar = true),
    ModelSelection("model_selection", "Model Selection", "Models", Icons.Default.Memory, showInPrimaryBar = true),
    ResearchAnalytics("research_analytics", "Research Analytics", "Stats", Icons.Default.Analytics, showInPrimaryBar = true),
    ObjectClassification("object_classification", "Object Classification", "Classes", Icons.Default.Category),
    ModelComparison("model_comparison", "Model Performance Comparison", "Compare", Icons.Default.CompareArrows),
    DetectionHistory("detection_history", "Detection History", "History", Icons.Default.History),
    ExportData("export_data", "Export Data", "Export", Icons.Default.Download),
    Settings("settings", "Application Settings", "Settings", Icons.Default.Settings)
}
