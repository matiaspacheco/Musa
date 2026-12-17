package com.example.data.model

enum class TrackSourceType {
    LOCAL,
    ARCHIVE_ORG,
    RADIO_LIVE,
    CUSTOM_STREAM,
    DOWNLOADED
}

enum class RadioCategory(
    val label: String,
    val tagQuery: String
) {
    POP("Pop", "pop"),
    ROCK("Rock", "rock"),
    ELECTRONICA("Electrónica", "electronic"),
    REGGAETON("Reggaetón", "reggaeton"),
    MUSICA_LATINA("Música latina", "latin"),
    CUMBIA("Cumbia", "cumbia"),
    FOLKLORE("Folklore", "folklore"),
    CLASICA("Clásica", "classical"),
    JAZZ("Jazz", "jazz"),
    NOTICIAS("Noticias", "news"),
    DEPORTES("Deportes", "sports"),
    MUSICA_RETRO("Música retro", "retro"),
    MUSICA_INSTRUMENTAL("Música instrumental", "instrumental"),
    MUSICA_CRISTIANA("Música cristiana", "christian"),
    MUSICA_INTERNACIONAL("Música internacional", "world")
}

data class RadioSearchFilter(
    val query: String = "",
    val country: String = "",
    val city: String = "",
    val genre: String = "",
    val language: String = "",
    val category: RadioCategory? = null
) {
    val hasAnyFilter: Boolean
        get() = query.isNotBlank() ||
            country.isNotBlank() ||
            city.isNotBlank() ||
            genre.isNotBlank() ||
            language.isNotBlank() ||
            category != null
}

data class CustomRadioValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String,
    val detectedContentType: String? = null,
    val errorMessage: String? = null
)

data class RadioStation(
    val id: String,
    val name: String,
    val subtitle: String = "",
    val streamUrl: String,
    val country: String = "",
    val city: String = "",
    val genre: String = "",
    val language: String = "",
    val category: String = "",
    val artworkUrl: String? = null,
    val formatLabel: String = "",
    val isFavorite: Boolean = false,
    val isCustom: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis()
) {
    val metadataSummary: String
        get() = listOfNotNull(
            country.takeIf { it.isNotBlank() },
            city.takeIf { it.isNotBlank() },
            genre.ifBlank { category }.takeIf { it.isNotBlank() },
            formatLabel.takeIf { it.isNotBlank() }
        ).distinct().joinToString(" • ")

    fun toPlaybackTrack(): Track = Track(
        id = id,
        uri = streamUrl,
        title = name,
        artist = metadataSummary.ifBlank { subtitle.ifBlank { "Radio Online" } },
        album = "Radio Online",
        durationMs = 0L,
        artworkUri = artworkUrl,
        sourceType = TrackSourceType.RADIO_LIVE,
        remoteUrl = streamUrl,
        isFavorite = isFavorite,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        dateAdded = dateAdded,
        mimeType = formatLabel.ifBlank { "stream" },
        licenseName = "Emisión en directo",
        isAvailable = true,
        inLibrary = false
    )
}

enum class RepeatModeState {
    OFF,
    ALL,
    ONE
}

enum class LibrarySortOrder(val label: String) {
    TITLE_ASC("Nombre (A-Z)"),
    ARTIST_ASC("Artista (A-Z)"),
    DURATION_DESC("Duración"),
    RECENTLY_ADDED("Agregadas recientemente"),
    MOST_PLAYED("Más reproducidas")
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class Track(
    val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String? = null,
    val sourceType: TrackSourceType = TrackSourceType.LOCAL,
    val remoteUrl: String? = null,
    val localPath: String? = null,
    val isDownloaded: Boolean = false,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val mimeType: String = "audio/mpeg",
    val licenseName: String? = null,
    val isAvailable: Boolean = true,
    val inLibrary: Boolean = true
) {
    val isLiveStream: Boolean
        get() = sourceType == TrackSourceType.RADIO_LIVE && durationMs <= 0L

    val canDownload: Boolean
        get() = sourceType == TrackSourceType.ARCHIVE_ORG && !remoteUrl.isNullOrBlank() && !isDownloaded
}

data class PlaylistSummary(
    val id: Long,
    val name: String,
    val coverUri: String?,
    val trackCount: Int,
    val totalDurationMs: Long,
    val tracks: List<Track> = emptyList()
)

data class OnlineTrackResult(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val streamUrl: String,
    val artworkUrl: String?,
    val durationMs: Long,
    val sourceType: TrackSourceType,
    val licenseName: String?,
    val formatLabel: String,
    val isDownloadAllowed: Boolean,
    val country: String = "",
    val city: String = "",
    val genre: String = "",
    val language: String = ""
)

data class DownloadRecord(
    val id: String,
    val songId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val url: String,
    val status: DownloadStatus,
    val progress: Float,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localFilePath: String?,
    val errorMessage: String? = null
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
    val spectrumBars: List<Float> = List(9) { 0.14f },
    val equalizerSpectrumBars: List<Float> = List(EqualizerPresets.BAND_COUNT) { 0.10f },
    val isPcmActive: Boolean = false,
    val liveStreamMetadata: String? = null,
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
