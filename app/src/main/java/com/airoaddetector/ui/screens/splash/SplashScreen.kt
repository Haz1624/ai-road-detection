package com.airoaddetector.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.airoaddetector.R
import com.airoaddetector.ui.theme.CyanAccent400
import com.airoaddetector.ui.theme.EmeraldAccent
import com.airoaddetector.ui.theme.LightTextPrimary
import com.airoaddetector.ui.theme.LightTextSecondary
import com.airoaddetector.ui.theme.SlateNavy950
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val iconScale = remember { Animatable(0.82f) }
    val contentAlpha = remember { Animatable(0f) }
    val glowScale = remember { Animatable(0.75f) }

    LaunchedEffect(Unit) {
        launch {
            iconScale.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing)
            )
        }
        launch {
            contentAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing)
            )
        }
        launch {
            glowScale.animateTo(
                targetValue = 1.08f,
                animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing)
            )
        }
        delay(1400L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SlateNavy950),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.alpha(contentAlpha.value)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(164.dp)
            ) {
                // Subtle cyan/emerald ambient radial glow
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .scale(glowScale.value)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    CyanAccent400.copy(alpha = 0.20f),
                                    EmeraldAccent.copy(alpha = 0.10f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                // Subtle cyan-to-emerald precision ring
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .scale(glowScale.value)
                        .border(
                            width = 1.25.dp,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    CyanAccent400.copy(alpha = 0.45f),
                                    EmeraldAccent.copy(alpha = 0.45f)
                                )
                            ),
                            shape = RoundedCornerShape(30.dp)
                        )
                )

                // Rounded app-icon tile containing PEDVISION vector mark
                Box(
                    modifier = Modifier
                        .size(104.dp)
                        .scale(iconScale.value)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF132038),
                                    SlateNavy950
                                )
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = Color.White.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(24.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = "PEDVISION Logo",
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Clean PEDVISION wordmark (bold PED + regular VISION)
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = LightTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append("PED")
                    }
                    withStyle(
                        SpanStyle(
                            color = LightTextSecondary,
                            fontWeight = FontWeight.Normal
                        )
                    ) {
                        append("VISION")
                    }
                },
                fontSize = 28.sp,
                letterSpacing = 5.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "AI Road & Pedestrian Detection",
                style = MaterialTheme.typography.bodyMedium,
                color = LightTextSecondary,
                letterSpacing = 0.4.sp
            )
        }
    }
}
