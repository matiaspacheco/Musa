package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val MusaLightColorScheme = lightColorScheme(
    primary = MusaCharcoal,
    onPrimary = MusaWhite,
    primaryContainer = MusaTrayLight,
    onPrimaryContainer = MusaInk,
    secondary = MusaMuted,
    onSecondary = MusaWhite,
    secondaryContainer = MusaSurfaceVariantLight,
    onSecondaryContainer = MusaInk,
    background = MusaWhite,
    onBackground = MusaInk,
    surface = MusaWhite,
    onSurface = MusaInk,
    surfaceVariant = MusaTrayLight,
    onSurfaceVariant = MusaMuted,
    outline = MusaTrackRing,
    outlineVariant = MusaSubtleGray
)

private val MusaDarkColorScheme = darkColorScheme(
    primary = MusaWhite,
    onPrimary = MusaCharcoal,
    primaryContainer = MusaDarkTray,
    onPrimaryContainer = MusaDarkOnSurface,
    secondary = MusaDarkMuted,
    onSecondary = MusaDarkBackground,
    secondaryContainer = MusaDarkSurface,
    onSecondaryContainer = MusaDarkOnSurface,
    background = MusaDarkBackground,
    onBackground = MusaDarkOnSurface,
    surface = MusaDarkSurface,
    onSurface = MusaDarkOnSurface,
    surfaceVariant = MusaDarkTray,
    onSurfaceVariant = MusaDarkMuted,
    outline = MusaDarkTrackRing,
    outlineVariant = Color(0xFF4B5566)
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
