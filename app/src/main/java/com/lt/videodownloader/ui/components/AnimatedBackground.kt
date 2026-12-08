package com.lt.videodownloader.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.lt.videodownloader.ui.theme.LTTheme
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun CinematicBackdrop(
    enableLighting: Boolean,
    enableAnimation: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LTTheme.colors
    val phase = if (enableLighting && enableAnimation) {
        val transition = rememberInfiniteTransition(label = "backdrop_glow")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2 * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "glow_phase",
        )
        value
    } else {
        0.8f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        if (enableLighting) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val purpleAlpha = if (colors.isDark) 0.20f else 0.10f
                val cyanAlpha = if (colors.isDark) 0.16f else 0.08f

                val purpleCenter = Offset(
                    x = w * (0.22f + 0.08f * cos(phase)),
                    y = h * (0.14f + 0.05f * sin(phase)),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.primary.copy(alpha = purpleAlpha), Color.Transparent),
                        center = purpleCenter,
                        radius = w * 0.72f,
                    ),
                    center = purpleCenter,
                    radius = w * 0.72f,
                )

                val cyanCenter = Offset(
                    x = w * (0.82f + 0.06f * sin(phase)),
                    y = h * (0.36f + 0.06f * cos(phase)),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(colors.secondary.copy(alpha = cyanAlpha), Color.Transparent),
                        center = cyanCenter,
                        radius = w * 0.65f,
                    ),
                    center = cyanCenter,
                    radius = w * 0.65f,
                )
            }
        }
        content()
    }
}
