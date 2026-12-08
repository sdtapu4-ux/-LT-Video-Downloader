package com.lt.videodownloader.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lt.videodownloader.R
import com.lt.videodownloader.ui.theme.LTTheme
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

private data class ParticleSpec(
    val xFrac: Float,
    val yFrac: Float,
    val radiusDp: Float,
    val speedFactor: Float,
    val isCyan: Boolean,
)

@Composable
fun SplashScreen(
    fastBypass: Boolean,
    reducedMotion: Boolean,
    onFinished: () -> Unit,
) {
    val colors = LTTheme.colors
    val logoScale = remember { Animatable(if (reducedMotion) 1f else 0.72f) }
    val logoAlpha = remember { Animatable(if (reducedMotion) 1f else 0f) }

    val particles = remember {
        listOf(
            ParticleSpec(0.15f, 0.22f, 3.0f, 1.0f, false),
            ParticleSpec(0.84f, 0.18f, 4.0f, 1.3f, true),
            ParticleSpec(0.28f, 0.42f, 2.5f, 0.8f, true),
            ParticleSpec(0.75f, 0.46f, 3.2f, 1.1f, false),
            ParticleSpec(0.18f, 0.72f, 3.5f, 1.4f, true),
            ParticleSpec(0.86f, 0.68f, 2.8f, 0.9f, false),
            ParticleSpec(0.45f, 0.16f, 2.4f, 1.2f, true),
            ParticleSpec(0.62f, 0.82f, 3.6f, 1.0f, false),
            ParticleSpec(0.32f, 0.84f, 2.2f, 1.5f, true),
            ParticleSpec(0.90f, 0.36f, 2.6f, 0.7f, false),
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "splash_particles")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "drift",
    )

    LaunchedEffect(fastBypass) {
        if (!reducedMotion) {
            logoAlpha.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
            logoScale.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 240f))
        }
        delay(if (fastBypass) 350L else if (reducedMotion) 600L else 1250L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF080B14)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.hero_3d_backdrop_1796705622649),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .alpha(0.34f),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colors.primary.copy(alpha = 0.25f),
                            Color(0xFF080B14).copy(alpha = 0.92f),
                        )
                    )
                )
        )

        if (!reducedMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                particles.forEach { p ->
                    val offsetX = cos(drift * p.speedFactor) * 18f
                    val offsetY = sin(drift * p.speedFactor) * 22f
                    val c = if (p.isCyan) colors.secondary else colors.primary
                    drawCircle(
                        color = c.copy(alpha = 0.45f),
                        radius = p.radiusDp * density,
                        center = Offset(
                            x = size.width * p.xFrac + offsetX,
                            y = size.height * p.yFrac + offsetY,
                        ),
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    scaleX = logoScale.value
                    scaleY = logoScale.value
                    alpha = logoAlpha.value
                },
        ) {
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .shadow(
                        elevation = 28.dp,
                        shape = CircleShape,
                        ambientColor = colors.primary,
                        spotColor = colors.secondary,
                    )
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        brush = Brush.linearGradient(listOf(colors.primary, colors.secondary)),
                        shape = CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(id = R.drawable.launcher_emblem_1796705625025),
                    contentDescription = "LT Video Downloader Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = "LT VIDEO DOWNLOADER",
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Share-to-Download Media Engine",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.secondary,
            )

            Spacer(modifier = Modifier.height(34.dp))

            LinearProgressIndicator(
                modifier = Modifier
                    .width(170.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(50)),
                color = colors.secondary,
                trackColor = colors.primary.copy(alpha = 0.25f),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "By LT Tapu Sutradhar",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
            )
        }
    }
}
