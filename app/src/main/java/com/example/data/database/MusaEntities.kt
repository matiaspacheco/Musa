package com.example.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.DownloadRecord
import com.example.data.model.DownloadStatus
import com.example.data.model.RadioStation
import com.example.data.model.Track
import com.example.data.model.TrackSourceType

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey val id: String,
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artworkUri: String? = null,
    val sourceType: String = TrackSourceType.LOCAL.name,
    val remoteUrl: String? = null,
    val localPath: String? = null,
    val isDownloaded: Boolean = false,
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val mimeType: String = "audio/mpeg",
    val licenseName: String? = null,
    val isAvailable: Boolean = true,
    val inLibrary: Boolean = true
) {
    fun toDomain(): Track = Track(
        id = id,
        uri = uri,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artworkUri = artworkUri,
        sourceType = runCatching { TrackSourceType.valueOf(sourceType) }.getOrDefault(TrackSourceType.LOCAL),
        remoteUrl = remoteUrl,
        localPath = localPath,
        isDownloaded = isDownloaded,
        isFavorite = isFavorite,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        dateAdded = dateAdded,
        fileSizeBytes = fileSizeBytes,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        mimeType = mimeType,
        licenseName = licenseName,
        isAvailable = isAvailable,
        inLibrary = inLibrary
    )

    companion object {
        fun fromDomain(track: Track): SongEntity = SongEntity(
            id = track.id,
            uri = track.uri,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            artworkUri = track.artworkUri,
            sourceType = track.sourceType.name,
            remoteUrl = track.remoteUrl,
            localPath = track.localPath,
            isDownloaded = track.isDownloaded,
            isFavorite = track.isFavorite,
            playCount = track.playCount,
            lastPlayedAt = track.lastPlayedAt,
            dateAdded = track.dateAdded,
            fileSizeBytes = track.fileSizeBytes,
            bitrateKbps = track.bitrateKbps,
            sampleRateHz = track.sampleRateHz,
            mimeType = track.mimeType,
            licenseName = track.licenseName,
            isAvailable = track.isAvailable,
            inLibrary = track.inLibrary
        )
    }
}

@Entity(tableName = "radio_stations")
data class RadioStationEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subtitle: String = "",
    val streamUrl: String = "",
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
    fun toDomain(): RadioStation = RadioStation(
        id = id,
        name = name,
        subtitle = subtitle,
        streamUrl = streamUrl,
        country = country,
        city = city,
        genre = genre,
        language = language,
        category = category,
        artworkUrl = artworkUrl,
        formatLabel = formatLabel,
        isFavorite = isFavorite,
        isCustom = isCustom,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        dateAdded = dateAdded
    )

    companion object {
        fun fromDomain(station: RadioStation): RadioStationEntity = RadioStationEntity(
            id = station.id,
            name = station.name,
            subtitle = station.subtitle,
            streamUrl = station.streamUrl,
            country = station.country,
            city = station.city,
            genre = station.genre,
            language = station.language,
            category = station.category,
            artworkUrl = station.artworkUrl,
            formatLabel = station.formatLabel,
            isFavorite = station.isFavorite,
            isCustom = station.isCustom,
            playCount = station.playCount,
            lastPlayedAt = station.lastPlayedAt,
            dateAdded = station.dateAdded
        )
    }
}

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val coverUri: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_songs",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("songId"), Index("playlistId")]
)
data class PlaylistSongEntity(
    val playlistId: Long,
    val songId: String,
    val sortOrder: Int
)

@Entity(
    tableName = "playback_queue",
    indices = [Index("songId")]
)
data class QueueItemEntity(
    @PrimaryKey val position: Int,
    val songId: String
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val songId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    val url: String,
    val status: String,
    val progress: Float,
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val localFilePath: String?,
    val errorMessage: String? = null,
    val updatedAt: Long = System.currentTimeMillis()
) {
    fun toDomain(): DownloadRecord = DownloadRecord(
        id = id,
        songId = songId,
        title = title,
        artist = artist,
        artworkUrl = artworkUrl,
        url = url,
        status = runCatching { DownloadStatus.valueOf(status) }.getOrDefault(DownloadStatus.QUEUED),
        progress = progress,
        bytesDownloaded = bytesDownloaded,
        totalBytes = totalBytes,
        localFilePath = localFilePath,
        errorMessage = errorMessage
    )
}
