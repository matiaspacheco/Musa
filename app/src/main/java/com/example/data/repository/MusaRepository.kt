package com.example.data.repository

import android.net.Uri
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.database.MusaDao
import com.example.data.database.PlaylistEntity
import com.example.data.database.PlaylistSongEntity
import com.example.data.database.SongEntity
import com.example.data.downloads.DownloadManagerRepository
import com.example.data.local.DuplicateGroup
import com.example.data.local.LibraryFilterConfig
import com.example.data.local.LocalMusicScanner
import com.example.data.model.DownloadRecord
import com.example.data.model.OnlineTrackResult
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import com.example.data.model.TrackSourceType
import com.example.data.remote.OnlineMusicRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

data class LibrarySyncReport(
    val activeLocalCount: Int,
    val removedOrUnavailableCount: Int
)

class MusaRepository(
    private val dao: MusaDao,
    private val localScanner: LocalMusicScanner,
    private val onlineRepo: OnlineMusicRepository,
    private val downloadRepo: DownloadManagerRepository,
    private val preferencesRepo: UserPreferencesRepository? = null
) {
    val allSongs: Flow<List<Track>> = dao.observeAllSongs().map { list -> list.map { it.toDomain() } }
    val offlineSongs: Flow<List<Track>> = dao.observeOfflineSongs().map { list -> list.map { it.toDomain() } }
    val favorites: Flow<List<Track>> = dao.observeFavorites().map { list -> list.map { it.toDomain() } }
    val recentlyPlayed: Flow<List<Track>> = dao.observeRecentlyPlayed().map { list -> list.map { it.toDomain() } }
    val mostPlayed: Flow<List<Track>> = dao.observeMostPlayed().map { list -> list.map { it.toDomain() } }
    val recentlyAdded: Flow<List<Track>> = dao.observeRecentlyAdded().map { list -> list.map { it.toDomain() } }
    val downloadedSongs: Flow<List<Track>> = dao.observeDownloadedSongs().map { list -> list.map { it.toDomain() } }
    val downloads: Flow<List<DownloadRecord>> = dao.observeDownloads().map { list -> list.map { it.toDomain() } }

    val playlists: Flow<List<PlaylistSummary>> = combine(
        dao.observePlaylists(),
        dao.observeAllPlaylistRefs(),
        dao.observeAllSongsIncludingUnavailable()
    ) { playlistEntities, refs, songEntities ->
        val songMap = songEntities.associate { it.id to it.toDomain() }
        playlistEntities.map { pl ->
            val orderedTracks = refs
                .filter { it.playlistId == pl.id }
                .sortedBy { it.sortOrder }
                .mapNotNull { songMap[it.songId] }
            val availableTracks = orderedTracks.filter { it.isAvailable }
            PlaylistSummary(
                id = pl.id,
                name = pl.name,
                coverUri = pl.coverUri ?: availableTracks.firstOrNull { !it.artworkUri.isNullOrBlank() }?.artworkUri,
                trackCount = orderedTracks.size,
                totalDurationMs = availableTracks.sumOf { it.durationMs },
                tracks = orderedTracks
            )
        }
    }

    suspend fun scanLocalLibrary(
        hasAudioPermission: Boolean = true,
        filterConfig: LibraryFilterConfig? = null
    ): Result<LibrarySyncReport> {
        return runCatching {
            val activeFilter = filterConfig
                ?: preferencesRepo?.preferencesFlow?.first()?.toLibraryFilterConfig()
                ?: LibraryFilterConfig()

            val existingLocalAndDownloaded = dao.getSongsBySourceTypes(
                listOf(TrackSourceType.LOCAL.name, TrackSourceType.DOWNLOADED.name)
            )
            val existingMediaStore = existingLocalAndDownloaded.filter { it.id.startsWith("local_") }
            val existingSaf = existingLocalAndDownloaded.filter { it.id.startsWith("saf_") }
            val existingDownloads = existingLocalAndDownloaded.filter {
                it.sourceType == TrackSourceType.DOWNLOADED.name
            }

            val activeSongs = mutableListOf<SongEntity>()
            val missingIds = mutableListOf<String>()

            if (hasAudioPermission) {
                val scanned = localScanner.scanDeviceAudio(activeFilter).getOrThrow()
                val scannedIds = scanned.map { it.id }.toSet()
                activeSongs += scanned
                for (old in existingMediaStore) {
                    if (old.id !in scannedIds) {
                        missingIds += old.id
                    }
                }
            } else {
                // Without MediaStore permission, validate previously indexed local_* URIs individually
                for (old in existingMediaStore) {
                    if (localScanner.isTrackAccessible(old)) {
                        activeSongs += old.copy(isAvailable = true)
                    } else {
                        missingIds += old.id
                    }
                }
            }

            val activeUris = activeSongs.map { it.uri }.toMutableSet()
            val safTreeSongs = localScanner.scanSafAllowedFolders(activeFilter)
            val safTreeSongIds = safTreeSongs.map { it.id }.toSet()
            for (treeSong in safTreeSongs) {
                if (treeSong.uri !in activeUris) {
                    activeSongs += treeSong
                    activeUris += treeSong.uri
                }
            }

            for (saf in existingSaf) {
                if (saf.id in safTreeSongIds) continue
                val validated = localScanner.validateExistingSafSong(saf, activeFilter)
                if (validated != null && validated.uri !in activeUris) {
                    activeSongs += validated
                    activeUris += validated.uri
                } else {
                    missingIds += saf.id
                }
            }

            for (dl in existingDownloads) {
                if (localScanner.isTrackAccessible(dl)) {
                    activeSongs += dl.copy(isAvailable = true)
                } else {
                    missingIds += dl.id
                }
            }

            val removedCount = dao.syncLocalAndDownloadedLibrary(
                activeSongs = activeSongs.distinctBy { it.id },
                missingSongIds = missingIds.filter { id -> activeSongs.none { it.id == id } }
            )
            LibrarySyncReport(
                activeLocalCount = activeSongs.count { it.sourceType == TrackSourceType.LOCAL.name },
                removedOrUnavailableCount = removedCount
            )
        }
    }

    suspend fun importLocalAudioUris(uris: List<Uri>): Result<Int> {
        return localScanner.importSafUris(uris).map { imported ->
            val existingAvailable = dao.getAllSongsSnapshot()
            val existingUris = existingAvailable.map { it.uri }.toSet()
            var addedOrUpdated = 0
            for (song in imported) {
                val existing = dao.getSongById(song.id)
                if (existing == null && song.uri !in existingUris) {
                    dao.upsertSong(song.copy(isAvailable = true))
                    addedOrUpdated++
                } else if (existing != null) {
                    dao.upsertSong(
                        song.copy(
                            isFavorite = existing.isFavorite,
                            playCount = existing.playCount,
                            lastPlayedAt = existing.lastPlayedAt,
                            dateAdded = existing.dateAdded,
                            isAvailable = true
                        )
                    )
                    addedOrUpdated++
                }
            }
            addedOrUpdated
        }
    }

    fun isTrackPlayableNow(track: Track): Boolean {
        if (!track.isAvailable) return false
        return when (track.sourceType) {
            TrackSourceType.LOCAL, TrackSourceType.DOWNLOADED ->
                localScanner.isTrackAccessible(SongEntity.fromDomain(track))
            else -> true
        }
    }

    suspend fun filterAccessibleTracks(tracks: List<Track>): List<Track> {
        return tracks.filter { isTrackPlayableNow(it) }
    }

    suspend fun findLocalDuplicates(): List<DuplicateGroup> {
        val songs = dao.getAllSongsSnapshot().map { it.toDomain() }
        return localScanner.findDuplicates(songs)
    }

    suspend fun deleteSong(songId: String) {
        dao.deleteSongById(songId)
    }

    suspend fun toggleFavorite(track: Track) {
        val existing = dao.getSongById(track.id)
        if (existing == null) {
            dao.upsertSong(SongEntity.fromDomain(track.copy(isFavorite = true)))
        } else {
            dao.setFavorite(track.id, !existing.isFavorite)
        }
    }

    suspend fun registerSongAndRecordPlay(track: Track) {
        val existing = dao.getSongById(track.id)
        if (existing == null) {
            dao.upsertSong(SongEntity.fromDomain(track.copy(playCount = 1, lastPlayedAt = System.currentTimeMillis())))
        } else {
            dao.recordPlay(track.id, System.currentTimeMillis())
        }
    }

    suspend fun saveQueue(tracks: List<Track>) {
        val playable = tracks.filter { it.isAvailable }
        for (t in playable) {
            dao.insertSongIgnore(SongEntity.fromDomain(t))
        }
        dao.saveQueue(playable.map { it.id })
    }

    suspend fun loadPersistedQueue(): List<Track> {
        return dao.getPersistedQueueSongs()
            .map { it.toDomain() }
            .filter { isTrackPlayableNow(it) }
    }

    suspend fun createPlaylist(name: String, coverUri: String? = null): Long {
        return dao.insertPlaylist(PlaylistEntity(name = name.trim(), coverUri = coverUri))
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String) {
        if (newName.isNotBlank()) {
            dao.renamePlaylist(playlistId, newName.trim())
        }
    }

    suspend fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        dao.updatePlaylistCover(playlistId, coverUri)
    }

    suspend fun deletePlaylist(playlistId: Long) {
        dao.deletePlaylist(playlistId)
    }

    suspend fun addSongToPlaylist(playlistId: Long, track: Track) {
        dao.insertSongIgnore(SongEntity.fromDomain(track))
        val nextOrder = dao.getMaxPlaylistOrder(playlistId) + 1
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = track.id, sortOrder = nextOrder))
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: String) {
        dao.removeSongFromPlaylistAndCleanup(playlistId, songId)
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedSongIds: List<String>) {
        dao.reorderPlaylistSongs(playlistId, orderedSongIds)
    }

    suspend fun searchInternetArchive(query: String): Result<List<OnlineTrackResult>> {
        return onlineRepo.searchInternetArchive(query)
    }

    suspend fun searchRadioStations(query: String): Result<List<OnlineTrackResult>> {
        return onlineRepo.searchRadioStations(query)
    }

    fun onlineResultToTrack(item: OnlineTrackResult): Track {
        return Track(
            id = item.id,
            uri = item.streamUrl,
            title = item.title,
            artist = item.artist,
            album = item.album,
            durationMs = item.durationMs,
            artworkUri = item.artworkUrl,
            sourceType = item.sourceType,
            remoteUrl = item.streamUrl,
            mimeType = item.formatLabel,
            licenseName = item.licenseName
        )
    }

    suspend fun addCustomStream(title: String, artist: String, streamUrl: String): Track {
        val cleanUrl = streamUrl.trim()
        val track = Track(
            id = "custom_${cleanUrl.hashCode().toUInt()}",
            uri = cleanUrl,
            title = title.trim().ifBlank { "Stream personalizado" },
            artist = artist.trim().ifBlank { "Servidor propio" },
            album = "Streams compatibles",
            durationMs = 0L,
            sourceType = TrackSourceType.CUSTOM_STREAM,
            remoteUrl = cleanUrl,
            mimeType = "stream"
        )
        dao.upsertSong(SongEntity.fromDomain(track))
        return track
    }

    fun startDownload(item: OnlineTrackResult) = downloadRepo.enqueueDownload(item)
    fun cancelDownload(downloadId: String) = downloadRepo.cancelDownload(downloadId)
    suspend fun retryDownload(downloadId: String) = downloadRepo.retryDownload(downloadId)
    suspend fun deleteDownload(downloadId: String) = downloadRepo.deleteDownload(downloadId)
    fun getDownloadsStorageBytes(): Long = downloadRepo.calculateDownloadsSizeBytes()
}
