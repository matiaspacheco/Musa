package com.example.data.model

enum class RepeatModeState {
    OFF,
    ALL,
    ONE
}

enum class LibrarySortOrder(val label: String) {
    TITLE_ASC("Nombre (A-Z)"),
    ARTIST_ASC("Artista (A-Z)"),
    ALBUM_ASC("Álbum (A-Z)"),
    RECENTLY_ADDED("Fecha de incorporación"),
    DURATION_DESC("Duración"),
    MOST_PLAYED("Más reproducidas")
}

data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String? = null,
    val localPath: String? = null,
    val folderName: String = "Almacenamiento local",
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = 0L,
    val lastModified: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val mimeType: String = "audio/mpeg",
    val isAvailable: Boolean = true,
    val inLibrary: Boolean = true
)

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val coverUri: String?,
    val trackCount: Int,
    val totalDurationMs: Long,
    val tracks: List<Track> = emptyList()
)

data class FolderSummary(
    val name: String,
    val trackCount: Int
)

data class EqualizerPresetDefinition(
    val id: String,
    val name: String,
    val gainsDb: List<Float>
)

object EqualizerPresets {
    const val MIN_GAIN_DB = -12f
    const val MAX_GAIN_DB = 12f
    const val BAND_COUNT = 10
    const val PRESET_NORMAL = "normal"
    const val PRESET_CUSTOM = "custom"

    val CENTER_FREQUENCIES_HZ = listOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)

    val FLAT_GAINS_DB = List(BAND_COUNT) { 0f }

    val ALL: List<EqualizerPresetDefinition> = listOf(
        EqualizerPresetDefinition(
            id = PRESET_NORMAL,
            name = "Normal",
            gainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        ),
        EqualizerPresetDefinition(
            id = "bass_boost",
            name = "Bass Boost",
            gainsDb = listOf(7.5f, 6.5f, 4.5f, 2.0f, 0.0f, -0.5f, 0.0f, 0.5f, 1.0f, 1.5f)
        ),
        EqualizerPresetDefinition(
            id = "pop",
            name = "Pop",
            gainsDb = listOf(-1.5f, 0.5f, 2.5f, 4.0f, 4.5f, 2.0f, -1.0f, -1.5f, 1.0f, 2.0f)
        ),
        EqualizerPresetDefinition(
            id = "rock",
            name = "Rock",
            gainsDb = listOf(5.0f, 3.5f, 2.0f, -1.0f, -2.5f, -1.0f, 2.0f, 4.0f, 5.5f, 6.0f)
        ),
        EqualizerPresetDefinition(
            id = "jazz",
            name = "Jazz",
            gainsDb = listOf(3.0f, 2.0f, 1.0f, 2.0f, -1.5f, -1.5f, 0.0f, 1.5f, 3.0f, 4.0f)
        ),
        EqualizerPresetDefinition(
            id = "classical",
            name = "Classical",
            gainsDb = listOf(4.0f, 3.0f, 2.0f, 1.0f, -1.0f, -1.0f, 0.0f, 2.0f, 3.5f, 4.5f)
        ),
        EqualizerPresetDefinition(
            id = "vocal",
            name = "Vocal",
            gainsDb = listOf(-3.0f, -2.5f, -1.5f, 1.5f, 4.0f, 5.5f, 4.5f, 2.0f, -0.5f, -1.5f)
        ),
        EqualizerPresetDefinition(
            id = "electronic",
            name = "Electronic",
            gainsDb = listOf(6.0f, 5.0f, 2.5f, -1.0f, -2.0f, 1.0f, 2.5f, 4.5f, 5.5f, 6.0f)
        ),
        EqualizerPresetDefinition(
            id = "acoustic",
            name = "Acoustic",
            gainsDb = listOf(3.5f, 2.5f, 1.5f, 0.5f, 1.5f, 2.0f, 3.0f, 2.5f, 1.5f, 1.0f)
        ),
        EqualizerPresetDefinition(
            id = PRESET_CUSTOM,
            name = "Custom",
            gainsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        )
    )

    fun findById(id: String): EqualizerPresetDefinition? = ALL.firstOrNull { it.id == id }

    fun formatFreqLabel(freqHz: Int): String = if (freqHz >= 1000) {
        "${freqHz / 1000} kHz"
    } else {
        "$freqHz Hz"
    }

    fun formatFreqShortLabel(freqHz: Int): String = if (freqHz >= 1000) {
        "${freqHz / 1000}k"
    } else {
        "$freqHz"
    }

    fun normalizeGains(gains: List<Float>): List<Float> = List(BAND_COUNT) { idx ->
        (gains.getOrNull(idx) ?: 0f).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
    }
}

data class EqualizerBandUi(
    val index: Int,
    val centerFreqHz: Int,
    val label: String,
    val shortLabel: String,
    val gainDb: Float,
    val minGainDb: Float = EqualizerPresets.MIN_GAIN_DB,
    val maxGainDb: Float = EqualizerPresets.MAX_GAIN_DB
)

data class EqualizerUiState(
    val isSupported: Boolean = true,
    val isEnabled: Boolean = false,
    val selectedPresetId: String = EqualizerPresets.PRESET_NORMAL,
    val presets: List<EqualizerPresetDefinition> = EqualizerPresets.ALL,
    val bands: List<EqualizerBandUi> = EqualizerPresets.CENTER_FREQUENCIES_HZ.mapIndexed { idx, freq ->
        EqualizerBandUi(
            index = idx,
            centerFreqHz = freq,
            label = EqualizerPresets.formatFreqLabel(freq),
            shortLabel = EqualizerPresets.formatFreqShortLabel(freq),
            gainDb = 0f
        )
    },
    val customSavedGainsDb: List<Float> = EqualizerPresets.FLAT_GAINS_DB,
    val hasCustomSaved: Boolean = false,
    val isPcmActive: Boolean = false,
    val sampleRateHz: Int = 44100,
    val dspStatusMessage: String? = null
)

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val volume: Float = 1f,
    val spectrumBars: List<Float> = List(26) { 0.14f },
    val equalizerSpectrumBars: List<Float> = List(EqualizerPresets.BAND_COUNT) { 0.08f },
    val isPcmActive: Boolean = false,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
