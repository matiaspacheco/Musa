package com.example.core.config

/**
 * Configuración centralizada de la aplicación.
 * Cambia APP_NAME aquí (y en strings.xml / metadata.json) para renombrar la app fácilmente.
 */
object AppConfig {
    const val APP_NAME = "MUSA"
    const val DOWNLOADS_SUBDIR = "musa_downloads"
    const val ARTWORK_CACHE_SUBDIR = "musa_art"

    // Proveedores legales de audio gratuito / Creative Commons / Dominio Público
    const val INTERNET_ARCHIVE_BASE_URL = "https://archive.org/"
    const val RADIO_BROWSER_BASE_URL = "https://de1.api.radio-browser.info/"

    // Constantes visuales del reproductor
    const val VISUALIZER_BAR_COUNT = 9
    const val SPLASH_DURATION_MS = 1400L
    const val SEEK_STEP_MS = 10_000L
}
