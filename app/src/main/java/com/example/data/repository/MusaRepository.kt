package com.example.data.repository

import android.net.Uri
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.database.MusaDao
import com.example.data.database.PlaylistEntity
import com.example.data.database.PlaylistSongEntity
import com.example.data.database.SongEntity
import com.example.data.local.DuplicateGroup
import com.example.data.local.LibraryFilterConfig
import com.example.data.local.LocalMusicScanner
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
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
    private val preferencesRepo: UserPreferencesRepository? = null
) {
    /** Biblioteca local visible (excluye canciones quitadas manualmente de la biblioteca). */
    val localLibrarySongs: Flow<List<Track>> = dao.observeLocalLibrarySongs().map { list ->
        list.map { it.toDomain() }
    }

    /** Todas las canciones locales disponibles (incluye las quitadas de biblioteca si siguen en playlists/cola). */
    val allSongs: Flow<List<Track>> = dao.observeAllAvailableSongs().map { list ->
        list.map { it.toDomain() }
    }

    val favorites: Flow<List<Track>> = dao.observeFavorites().map { list ->
        list.map { it.toDomain() }
    }
    val recentlyPlayed: Flow<List<Track>> = dao.observeRecentlyPlayed().map { list ->
        list.map { it.toDomain() }
    }
    val mostPlayed: Flow<List<Track>> = dao.observeMostPlayed().map { list ->
        list.map { it.toDomain() }
    }
    val recentlyAdded: Flow<List<Track>> = dao.observeRecentlyAdded().map { list ->
        list.map { it.toDomain() }
    }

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
        filterConfig: LibraryFilterConfig? = null,
        restoreHiddenOnManualScan: Boolean = false
    ): Result<LibrarySyncReport> {
        return runCatching {
            val activeFilter = filterConfig
                ?: preferencesRepo?.preferencesFlow?.first()?.toLibraryFilterConfig()
                ?: LibraryFilterConfig()

            val existingAll = dao.getAllSongsSnapshot()
            val existingById = existingAll.associateBy { it.id }
            val existingMediaStore = existingAll.filter { it.id.startsWith("local_") }
            val existingSaf = existingAll.filter { it.id.startsWith("saf_") }
            val existingOtherLocal = existingAll.filter {
                !it.id.startsWith("local_") && !it.id.startsWith("saf_")
            }

            val activeSongs = mutableListOf<SongEntity>()
            val missingIds = mutableListOf<String>()

            if (hasAudioPermission) {
                val scanned = localScanner.scanDeviceAudio(
                    filterConfig = activeFilter,
                    existingById = existingById,
                    forceDeepMetadataRefresh = restoreHiddenOnManualScan
                ).getOrThrow()
                val scannedIds = scanned.mapTo(HashSet(scanned.size)) { it.id }
                activeSongs += scanned
                for (old in existingMediaStore) {
                    if (old.id !in scannedIds) {
                        missingIds += old.id
                    }
                }
            } else {
                for (old in existingMediaStore) {
                    if (localScanner.isTrackAccessible(old)) {
                        activeSongs += old.copy(isAvailable = true)
                    } else {
                        missingIds += old.id
                    }
                }
            }

            val activeUris = activeSongs.mapTo(HashSet(activeSongs.size)) { it.uri }
            val safTreeSongs = localScanner.scanSafAllowedFolders(
                filterConfig = activeFilter,
                existingById = existingById
            )
            val safTreeSongIds = safTreeSongs.mapTo(HashSet(safTreeSongs.size)) { it.id }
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

            for (other in existingOtherLocal) {
                if (localScanner.isTrackAccessible(other)) {
                    activeSongs += other.copy(isAvailable = true)
                } else {
                    missingIds += other.id
                }
            }

            val removedCount = dao.syncLocalLibrary(
                activeSongs = activeSongs.distinctBy { it.id },
                missingSongIds = missingIds.filter { id -> activeSongs.none { it.id == id } },
                restoreHiddenOnManualScan = restoreHiddenOnManualScan
            )
            LibrarySyncReport(
                activeLocalCount = activeSongs.size,
                removedOrUnavailableCount = removedCount
            )
        }
    }

    suspend fun importLocalAudioUris(uris: List<Uri>): Result<Int> {
        return localScanner.importSafUris(uris).map { imported ->
            val existingAvailable = dao.getLocalLibrarySnapshot()
            val existingUris = existingAvailable.map { it.uri }.toSet()
            var addedOrUpdated = 0
            for (song in imported) {
                val existing = dao.getSongById(song.id)
                if (existing == null && song.uri !in existingUris) {
                    dao.upsertSong(song.copy(isAvailable = true, inLibrary = true))
                    addedOrUpdated++
                } else if (existing != null) {
                    dao.upsertSong(
                        song.copy(
                            isFavorite = existing.isFavorite,
                            playCount = existing.playCount,
                            lastPlayedAt = existing.lastPlayedAt,
                            dateAdded = existing.dateAdded,
                            isAvailable = true,
                            inLibrary = true
                        )
                    )
                    addedOrUpdated++
                }
            }
            addedOrUpdated
        }
    }

    /**
     * Quita una canción de la biblioteca de MUSA SIN borrar el archivo físico ni quitarla de playlists.
     * Un escaneo completo manual permite volver a incorporarla.
     */
    suspend fun removeSongFromLibrary(track: Track) {
        val existing = dao.getSongById(track.id)
        if (existing != null) {
            dao.setInLibrary(track.id, false)
        }
    }

    suspend fun restoreSongToLibrary(trackId: String) {
        dao.setInLibrary(trackId, true)
    }

    fun isTrackPlayableNow(track: Track): Boolean {
        if (!track.isAvailable) return false
        return localScanner.isTrackAccessible(SongEntity.fromDomain(track))
    }

    suspend fun findLocalDuplicates(): List<DuplicateGroup> {
        val songs = dao.getLocalLibrarySnapshot().map { it.toDomain() }
        return localScanner.findDuplicates(songs)
    }

    suspend fun deleteSongRecordFromLibrary(songId: String) {
        dao.setInLibrary(songId, false)
    }

    suspend fun toggleFavorite(track: Track) {
        val existing = dao.getSongById(track.id)
        if (existing == null) {
            dao.upsertSong(SongEntity.fromDomain(track.copy(isFavorite = true, inLibrary = true)))
        } else {
            dao.setFavorite(track.id, !existing.isFavorite)
        }
    }

    suspend fun registerSongAndRecordPlay(track: Track) {
        val now = System.currentTimeMillis()
        val existing = dao.getSongById(track.id)
        if (existing == null) {
            dao.upsertSong(
                SongEntity.fromDomain(
                    track.copy(
                        playCount = 1,
                        lastPlayedAt = now,
                        inLibrary = true
                    )
                )
            )
        } else {
            dao.recordPlay(track.id, now)
        }
    }

    suspend fun saveQueue(tracks: List<Track>) {
        val validQueue = tracks.filter { it.isAvailable }
        for (t in validQueue) {
            dao.insertSongIgnore(SongEntity.fromDomain(t))
        }
        dao.saveQueue(validQueue.map { it.id })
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
}
