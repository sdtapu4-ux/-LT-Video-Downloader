package com.lt.videodownloader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lt.videodownloader.ui.theme.LTTheme

@Composable
fun Glassmorphic3DCard(
    modifier: Modifier = Modifier,
    enable3D: Boolean = true,
    isHighlighted: Boolean = false,
    cornerRadius: Dp = 22.dp,
    contentPadding: Dp = 18.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LTTheme.colors
    val shape = RoundedCornerShape(cornerRadius)
    val borderBrush = if (isHighlighted) {
        Brush.linearGradient(
            colors = listOf(colors.primary, colors.secondary, colors.primary.copy(alpha = 0.6f))
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                colors.primary.copy(alpha = if (colors.isDark) 0.38f else 0.20f),
                colors.secondary.copy(alpha = if (colors.isDark) 0.24f else 0.14f),
            )
        )
    }

    val surfaceBrush = Brush.verticalGradient(
        colors = listOf(
            if (isHighlighted) colors.cardElevated else colors.card,
            colors.surface.copy(alpha = if (colors.isDark) 0.94f else 0.98f),
        )
    )

    val depthModifier = if (enable3D) {
        Modifier
            .shadow(
                elevation = if (isHighlighted) 18.dp else 10.dp,
                shape = shape,
                ambientColor = colors.primary.copy(alpha = 0.45f),
                spotColor = colors.secondary.copy(alpha = 0.40f),
            )
            .graphicsLayer {
                cameraDistance = 14f * density
            }
    } else {
        Modifier.shadow(elevation = 3.dp, shape = shape)
    }

    Box(
        modifier = modifier
            .then(depthModifier)
            .clip(shape)
            .background(brush = surfaceBrush)
            .border(
                border = BorderStroke(
                    width = if (isHighlighted) 1.5.dp else 1.dp,
                    brush = borderBrush,
                ),
                shape = shape,
            )
            .then(
                if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
            ),
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            content = content,
        )
    }
}

@Composable
fun GlassPillBadge(
    text: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = LTTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = accentColor.copy(alpha = if (colors.isDark) 0.16f else 0.12f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
    ) {
        androidx.compose.material3.Text(
            text = text,
            color = accentColor,
            style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
