package com.lt.videodownloader.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Dark Theme Palette (Exact Brand Spec)
val DarkBackground = Color(0xFF080B14)
val DarkSurface = Color(0xFF111827)
val DarkCard = Color(0xFF172235)
val DarkCardElevated = Color(0xFF1E2D45)
val DarkPrimary = Color(0xFF795BFF)
val DarkSecondary = Color(0xFF00D9FF)
val DarkSuccess = Color(0xFF20D69A)
val DarkError = Color(0xFFFF526B)
val DarkWarning = Color(0xFFFFB547)
val DarkTextPrimary = Color(0xFFFFFFFF)
val DarkTextSecondary = Color(0xFFA7B4CC)
val DarkBorder = Color(0x33795BFF)
val DarkCyanBorder = Color(0x4000D9FF)
val DarkGlassOverlay = Color(0xCC172235)

// Light Theme Palette (Crisp Studio Frost)
val LightBackground = Color(0xFFF3F6FC)
val LightSurface = Color(0xFFFFFFFF)
val LightCard = Color(0xFFEAF0FA)
val LightCardElevated = Color(0xFFFFFFFF)
val LightPrimary = Color(0xFF5D3CEB)
val LightSecondary = Color(0xFF0095BD)
val LightSuccess = Color(0xFF0E9F6E)
val LightError = Color(0xFFD92D48)
val LightWarning = Color(0xFFD98200)
val LightTextPrimary = Color(0xFF0B1120)
val LightTextSecondary = Color(0xFF4B5B78)
val LightBorder = Color(0x2E5D3CEB)
val LightCyanBorder = Color(0x380095BD)
val LightGlassOverlay = Color(0xE6FFFFFF)

@Immutable
data class LTExtendedColors(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val cardElevated: Color,
    val primary: Color,
    val secondary: Color,
    val success: Color,
    val error: Color,
    val warning: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val borderGlowPurple: Color,
    val borderGlowCyan: Color,
    val glassOverlay: Color,
)

val DarkLTColors = LTExtendedColors(
    isDark = true,
    background = DarkBackground,
    surface = DarkSurface,
    card = DarkCard,
    cardElevated = DarkCardElevated,
    primary = DarkPrimary,
    secondary = DarkSecondary,
    success = DarkSuccess,
    error = DarkError,
    warning = DarkWarning,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    borderGlowPurple = DarkBorder,
    borderGlowCyan = DarkCyanBorder,
    glassOverlay = DarkGlassOverlay,
)

val LightLTColors = LTExtendedColors(
    isDark = false,
    background = LightBackground,
    surface = LightSurface,
    card = LightCard,
    cardElevated = LightCardElevated,
    primary = LightPrimary,
    secondary = LightSecondary,
    success = LightSuccess,
    error = LightError,
    warning = LightWarning,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    borderGlowPurple = LightBorder,
    borderGlowCyan = LightCyanBorder,
    glassOverlay = LightGlassOverlay,
)

val LocalLTColors = staticCompositionLocalOf { DarkLTColors }
