package com.shilapi.xcertplay.voice.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object VoiceColors {
    val background = Color(0xFF0B0F14)
    val backgroundLift = Color(0xFF101A22)
    val surface = Color(0xFF141D27)
    val surfaceHigh = Color(0xFF1D2936)
    val border = Color(0xFF2A3A4B)
    val text = Color(0xFFF1F5FC)
    val muted = Color(0xFFA8B6CA)
    val accent = Color(0xFF7FCD96)
    val onAccent = Color(0xFF0B1710)
    val warning = Color(0xFFFFC480)
    val danger = Color(0xFFE57373)
    val userBubble = Color(0xFF24384D)
    val scrim = Color(0xCC05080B)
}

private val scheme = darkColorScheme(
    primary = VoiceColors.accent,
    onPrimary = VoiceColors.onAccent,
    secondary = VoiceColors.muted,
    background = VoiceColors.background,
    onBackground = VoiceColors.text,
    surface = VoiceColors.surface,
    onSurface = VoiceColors.text,
    surfaceVariant = VoiceColors.surfaceHigh,
    onSurfaceVariant = VoiceColors.muted,
    outline = VoiceColors.border,
    error = VoiceColors.danger,
)

@Composable
fun VoiceTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
