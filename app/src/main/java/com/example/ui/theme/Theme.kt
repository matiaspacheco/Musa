package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MusaLightColorScheme = lightColorScheme(
    primary = MusaLavenderAccent,
    onPrimary = Color.White,
    primaryContainer = MusaLavenderTint,
    onPrimaryContainer = MusaNavyInk,
    secondary = MusaNavyInk,
    onSecondary = Color.White,
    secondaryContainer = MusaLavenderSoft,
    onSecondaryContainer = MusaNavyInk,
    tertiary = MusaLavenderGlow,
    onTertiary = MusaNavyInk,
    background = MusaWhite,
    onBackground = MusaNavyInk,
    surface = MusaWhite,
    onSurface = MusaNavyInk,
    surfaceVariant = MusaLavenderTint,
    onSurfaceVariant = MusaMuted,
    outline = MusaTrackRing,
    outlineVariant = MusaSubtleGray
)

private val MusaDarkColorScheme = darkColorScheme(
    primary = MusaDarkLavenderAccent,
    onPrimary = MusaDarkBackground,
    primaryContainer = MusaDarkTray,
    onPrimaryContainer = MusaDarkOnSurface,
    secondary = MusaDarkOnSurface,
    onSecondary = MusaDarkBackground,
    secondaryContainer = MusaDarkSurface,
    onSecondaryContainer = MusaDarkOnSurface,
    tertiary = MusaDarkLavenderGlow,
    onTertiary = MusaDarkBackground,
    background = MusaDarkBackground,
    onBackground = MusaDarkOnSurface,
    surface = MusaDarkSurface,
    onSurface = MusaDarkOnSurface,
    surfaceVariant = MusaDarkTray,
    onSurfaceVariant = MusaDarkMuted,
    outline = MusaDarkTrackRing,
    outlineVariant = Color(0xFF4B456A)
)

@Composable
fun MusaTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MusaDarkColorScheme else MusaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MusaTypography,
        content = content
    )
}
