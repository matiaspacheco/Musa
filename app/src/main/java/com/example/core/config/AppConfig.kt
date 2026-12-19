package com.example.core.config

/**
 * Configuración centralizada de la aplicación (100 % local y sin conexión).
 * Cambia APP_NAME aquí (y en strings.xml / metadata.json) para renombrar la app fácilmente.
 */
object AppConfig {
    const val APP_NAME = "MUSA"
    const val ARTWORK_CACHE_SUBDIR = "musa_art"

    // Constantes visuales del reproductor
    const val VISUALIZER_BAR_COUNT = 26
    const val SPLASH_DURATION_MS = 1100L
    const val SEEK_STEP_MS = 10_000L
    const val VINYL_ROTATION_PERIOD_MS = 14_000
}
