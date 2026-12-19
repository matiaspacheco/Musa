package com.example.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.Track

@Entity(
    tableName = "songs",
    indices = [
        Index(value = ["isAvailable", "inLibrary"]),
        Index(value = ["artist"]),
        Index(value = ["album"]),
        Index(value = ["folderName"]),
        Index(value = ["isFavorite"]),
        Index(value = ["dateAdded"]),
        Index(value = ["lastPlayedAt"]),
        Index(value = ["playCount"])
    ]
)
data class SongEntity(
    @PrimaryKey val id: String,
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
    val dateAdded: Long = System.currentTimeMillis(),
    val lastModified: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val mimeType: String = "audio/mpeg",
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
        localPath = localPath,
        folderName = folderName,
        isFavorite = isFavorite,
        playCount = playCount,
        lastPlayedAt = lastPlayedAt,
        dateAdded = dateAdded,
        lastModified = lastModified,
        fileSizeBytes = fileSizeBytes,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        mimeType = mimeType,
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
            localPath = track.localPath,
            folderName = track.folderName,
            isFavorite = track.isFavorite,
            playCount = track.playCount,
            lastPlayedAt = track.lastPlayedAt,
            dateAdded = track.dateAdded,
            lastModified = track.lastModified,
            fileSizeBytes = track.fileSizeBytes,
            bitrateKbps = track.bitrateKbps,
            sampleRateHz = track.sampleRateHz,
            mimeType = track.mimeType,
            isAvailable = track.isAvailable,
            inLibrary = track.inLibrary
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
