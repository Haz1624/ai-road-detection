package com.airoaddetector.ui.navigation

import android.content.res.Configuration
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.airoaddetector.AppContainer
import com.airoaddetector.ui.screens.analytics.ResearchAnalyticsScreen
import com.airoaddetector.ui.screens.classification.ObjectClassificationScreen
import com.airoaddetector.ui.screens.comparison.ModelComparisonScreen
import com.airoaddetector.ui.screens.counting.TrafficCountingScreen
import com.airoaddetector.ui.screens.detection.LiveDetectionScreen
import com.airoaddetector.ui.screens.detection.LiveDetectionViewModel
import com.airoaddetector.ui.screens.export.ExportDataScreen
import com.airoaddetector.ui.screens.history.DetectionHistoryScreen
import com.airoaddetector.ui.screens.home.HomeDashboardScreen
import com.airoaddetector.ui.screens.models.ModelSelectionScreen
import com.airoaddetector.ui.screens.settings.SettingsScreen
import com.airoaddetector.ui.screens.splash.SplashScreen
import com.airoaddetector.ui.theme.ThemeMode

@Composable
fun AiRoadDetectorRoot(
    container: AppContainer,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    var showSplash by rememberSaveable { mutableStateOf(true) }

    Crossfade(
        targetState = showSplash,
        animationSpec = tween(durationMillis = 300),
        label = "splash_root_transition"
    ) { isShowingSplash ->
        if (isShowingSplash) {
            SplashScreen(onFinished = { showSplash = false })
        } else {
            MainAppShell(
                container = container,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange
            )
        }
    }
}

@Composable
private fun MainAppShell(
    container: AppContainer,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppDestination.HomeDashboard.route
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val primaryDestinations = AppDestination.entries.filter { it.showInPrimaryBar }

    val navigateTo: (AppDestination) -> Unit = { dest ->
        navController.navigate(dest.route) {
            launchSingleTop = true
            restoreState = true
        }
    }

    if (isLandscape) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail {
                primaryDestinations.forEach { dest ->
                    NavigationRailItem(
                        selected = currentRoute == dest.route,
                        onClick = { navigateTo(dest) },
                        icon = { Icon(dest.icon, contentDescription = dest.title) },
                        label = { Text(dest.shortLabel) }
                    )
                }
            }
            AppNavHost(
                navController = navController,
                container = container,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onNavigate = navigateTo,
                modifier = Modifier.weight(1f)
            )
        }
    } else {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    primaryDestinations.forEach { dest ->
                        NavigationBarItem(
                            selected = currentRoute == dest.route,
                            onClick = { navigateTo(dest) },
                            icon = { Icon(dest.icon, contentDescription = dest.title) },
                            label = { Text(dest.shortLabel) }
                        )
                    }
                }
            }
        ) { innerPadding ->
            AppNavHost(
                navController = navController,
                container = container,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onNavigate = navigateTo,
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    container: AppContainer,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onNavigate: (AppDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = AppDestination.HomeDashboard.route,
        modifier = modifier
    ) {
        composable(AppDestination.HomeDashboard.route) {
            HomeDashboardScreen(container = container, onNavigate = onNavigate)
        }
        composable(AppDestination.LiveDetection.route) {
            val vm: LiveDetectionViewModel = viewModel(
                factory = LiveDetectionViewModel.Factory(container)
            )
            LiveDetectionScreen(
                container = container,
                viewModel = vm,
                onNavigateToModels = { onNavigate(AppDestination.ModelSelection) }
            )
        }
        composable(AppDestination.ObjectClassification.route) {
            ObjectClassificationScreen(container = container)
        }
        composable(AppDestination.TrafficCounting.route) {
            TrafficCountingScreen(container = container)
        }
        composable(AppDestination.ModelSelection.route) {
            ModelSelectionScreen(container = container)
        }
        composable(AppDestination.ModelComparison.route) {
            ModelComparisonScreen(container = container)
        }
        composable(AppDestination.ResearchAnalytics.route) {
            ResearchAnalyticsScreen(container = container)
        }
        composable(AppDestination.DetectionHistory.route) {
            DetectionHistoryScreen(container = container)
        }
        composable(AppDestination.ExportData.route) {
            ExportDataScreen(container = container)
        }
        composable(AppDestination.Settings.route) {
            SettingsScreen(
                container = container,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange
            )
        }
    }
}
