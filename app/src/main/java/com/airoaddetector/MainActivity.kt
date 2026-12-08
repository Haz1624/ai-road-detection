package com.airoaddetector

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.airoaddetector.ui.navigation.AiRoadDetectorRoot
import com.airoaddetector.ui.theme.AiRoadDetectorTheme
import com.airoaddetector.ui.theme.ThemeMode

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as AiRoadDetectorApp).container

        setContent {
            var themeMode by rememberSaveable { mutableStateOf(ThemeMode.DARK) }

            AiRoadDetectorTheme(themeMode = themeMode) {
                AiRoadDetectorRoot(
                    container = container,
                    themeMode = themeMode,
                    onThemeModeChange = { themeMode = it }
                )
            }
        }
    }
}
