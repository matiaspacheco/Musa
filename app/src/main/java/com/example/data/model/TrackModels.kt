package com.example.data.model

enum class TrackSourceType {
    LOCAL,
    ARCHIVE_ORG,
    RADIO_LIVE,
    CUSTOM_STREAM,
    DOWNLOADED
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
    val isAvailable: Boolean = true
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
    val isDownloadAllowed: Boolean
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

data class EqualizerBandUi(
    val index: Int,
    val centerFreqHz: Int,
    val levelMb: Int,
    val minLevelMb: Int,
    val maxLevelMb: Int
)

data class EqualizerUiState(
    val isSupported: Boolean = false,
    val isEnabled: Boolean = false,
    val audioSessionId: Int = 0,
    val presets: List<String> = emptyList(),
    val selectedPresetIndex: Int = -1,
    val bands: List<EqualizerBandUi> = emptyList(),
    val bassBoostSupported: Boolean = false,
    val bassBoostStrength: Int = 0,
    val virtualizerSupported: Boolean = false,
    val virtualizerStrength: Int = 0,
    val loudnessSupported: Boolean = false,
    val loudnessEnabled: Boolean = false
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
    val errorMessage: String? = null
) {
    val progress: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}
