package com.b13.mausepro.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// O app é sempre escuro por identidade visual, independente do tema do sistema.
private val B13DarkColorScheme = darkColorScheme(
    primary = AccentPurple,
    secondary = AccentPurpleMuted,
    background = BackgroundDeepBlack,
    surface = SurfaceGraphite,
    surfaceVariant = SurfaceGraphiteElevated,
    onPrimary = TextPrimary,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    outline = BorderSubtle,
)

@Composable
fun B13MauseProTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = B13DarkColorScheme,
        typography = B13Typography,
        content = content
    )
}
