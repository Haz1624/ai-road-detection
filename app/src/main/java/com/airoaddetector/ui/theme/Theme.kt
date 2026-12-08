package com.airoaddetector.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val DarkColorScheme = darkColorScheme(
    primary = CyanAccent400,
    onPrimary = SlateNavy950,
    primaryContainer = CyanAccent600,
    onPrimaryContainer = Color.White,
    secondary = EmeraldAccent,
    onSecondary = SlateNavy950,
    tertiary = AmberAccent,
    onTertiary = SlateNavy950,
    error = AlertRedAccent,
    background = SlateNavy950,
    onBackground = LightTextPrimary,
    surface = SlateNavy900,
    onSurface = LightTextPrimary,
    surfaceVariant = SlateNavy800,
    onSurfaceVariant = LightTextSecondary,
    outline = SlateNavy700
)

private val LightColorScheme = lightColorScheme(
    primary = CyanAccent600,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCFFAFE),
    onPrimaryContainer = SlateNavy950,
    secondary = EmeraldAccent,
    onSecondary = Color.White,
    tertiary = AmberAccent,
    onTertiary = SlateNavy950,
    error = AlertRedAccent,
    background = LightBg,
    onBackground = DarkTextPrimary,
    surface = LightSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = Color(0xFFE2E8F0)
)

enum class ThemeMode { SYSTEM, DARK, LIGHT }

@Composable
fun AiRoadDetectorTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    MaterialTheme(
        colorScheme = if (useDark) DarkColorScheme else LightColorScheme,
        typography = AppTypography,
        content = content
    )
}
