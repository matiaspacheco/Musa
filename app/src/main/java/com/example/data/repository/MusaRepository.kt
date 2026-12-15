package com.example.data.repository

import android.net.Uri
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.database.MusaDao
import com.example.data.database.PlaylistEntity
import com.example.data.database.PlaylistSongEntity
import com.example.data.database.RadioStationEntity
import com.example.data.database.SongEntity
import com.example.data.downloads.DownloadManagerRepository
import com.example.data.local.DuplicateGroup
import com.example.data.local.LibraryFilterConfig
import com.example.data.local.LocalMusicScanner
import com.example.data.model.DownloadRecord
import com.example.data.model.OnlineTrackResult
import com.example.data.model.PlaylistSummary
import com.example.data.model.RadioKind
import com.example.data.model.RadioStation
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
    /** LocalLibrary: exclusively physical audio files stored on phone / SD card. */
    val localLibrarySongs: Flow<List<Track>> = dao.observeLocalLibrarySongs().map { list -> list.map { it.toDomain() } }

    /** OnlineLibrary: independently managed online tracks (Internet Archive / custom audio streams). */
    val onlineLibrarySongs: Flow<List<Track>> = dao.observeOnlineLibrarySongs().map { list -> list.map { it.toDomain() } }

    /** Combined available music tracks (excluding radios) for metadata sync & playlist song picker. */
    val allSongs: Flow<List<Track>> = dao.observeAllSongs().map { list -> list.map { it.toDomain() } }

    /** RadioLibrary: independent stations (FM & Online). */
    val radioStations: Flow<List<RadioStation>> = dao.observeAllRadioStations().map { list -> list.map { it.toDomain() } }
    val onlineRadioStations: Flow<List<RadioStation>> = dao.observeRadioStationsByKind(RadioKind.ONLINE.name)
        .map { list -> list.map { it.toDomain() } }
    val fmRadioStations: Flow<List<RadioStation>> = dao.observeRadioStationsByKind(RadioKind.FM.name)
        .map { list -> list.map { it.toDomain() } }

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
     * Quita una canción de la biblioteca de MUSA SIN borrar el archivo físico del teléfono ni eliminarla de playlists.
     * - Si es local: se oculta de la biblioteca (inLibrary = false) y permanece intacta en playlists y almacenamiento.
     * - Si es online: se quita de OnlineLibrary (si está en alguna playlist o descargada se conserva la referencia con inLibrary = false; si no, se limpia el registro).
     */
    suspend fun removeSongFromLibrary(track: Track) {
        val existing = dao.getSongById(track.id) ?: return
        when (track.sourceType) {
            TrackSourceType.LOCAL, TrackSourceType.DOWNLOADED -> {
                dao.setInLibrary(track.id, false)
            }
            TrackSourceType.ARCHIVE_ORG, TrackSourceType.CUSTOM_STREAM -> {
                val playlistRefs = dao.countPlaylistReferencesForSong(track.id)
                if (playlistRefs > 0 || existing.isDownloaded) {
                    dao.setInLibrary(track.id, false)
                } else {
                    dao.deleteSongById(track.id)
                }
            }
            TrackSourceType.RADIO_LIVE, TrackSourceType.FM_RADIO -> {
                dao.deleteRadioStationById(track.id)
            }
        }
    }

    suspend fun restoreSongToLibrary(trackId: String) {
        dao.setInLibrary(trackId, true)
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
        val songs = dao.getLocalLibrarySnapshot().map { it.toDomain() }
        return localScanner.findDuplicates(songs)
    }

    suspend fun deleteSong(songId: String) {
        dao.deleteSongById(songId)
    }

    suspend fun toggleFavorite(track: Track) {
        if (track.sourceType == TrackSourceType.RADIO_LIVE || track.sourceType == TrackSourceType.FM_RADIO) {
            val existingStation = dao.getRadioStationById(track.id)
            if (existingStation == null) {
                val kind = if (track.sourceType == TrackSourceType.FM_RADIO) RadioKind.FM else RadioKind.ONLINE
                dao.upsertRadioStation(
                    RadioStationEntity(
                        id = track.id,
                        kind = kind.name,
                        name = track.title,
                        subtitle = track.artist,
                        streamUrl = track.remoteUrl ?: track.uri.takeIf { it.startsWith("http") },
                        artworkUrl = track.artworkUri,
                        formatLabel = track.mimeType,
                        isFavorite = true
                    )
                )
            } else {
                dao.setRadioFavorite(track.id, !existingStation.isFavorite)
            }
            return
        }

        val existing = dao.getSongById(track.id)
        if (existing == null) {
            val shouldBeInLibrary = track.sourceType == TrackSourceType.LOCAL
            dao.upsertSong(
                SongEntity.fromDomain(
                    track.copy(isFavorite = true, inLibrary = shouldBeInLibrary)
                )
            )
        } else {
            dao.setFavorite(track.id, !existing.isFavorite)
        }
    }

    /**
     * Registra reproducción sin contaminar bibliotecas:
     * - Radios: actualiza solo radio_stations si ya estaba guardada, nunca inserta en songs.
     * - Online no guardado: si se inserta para estadísticas internas, usa inLibrary = false para no aparecer ni en LocalLibrary ni en OnlineLibrary.
     */
    suspend fun registerSongAndRecordPlay(track: Track) {
        val now = System.currentTimeMillis()
        if (track.sourceType == TrackSourceType.RADIO_LIVE || track.sourceType == TrackSourceType.FM_RADIO) {
            if (dao.getRadioStationById(track.id) != null) {
                dao.recordRadioPlay(track.id, now)
            }
            return
        }

        val existing = dao.getSongById(track.id)
        if (existing == null) {
            val belongsInLibrary = track.sourceType == TrackSourceType.LOCAL
            dao.upsertSong(
                SongEntity.fromDomain(
                    track.copy(
                        playCount = 1,
                        lastPlayedAt = now,
                        inLibrary = belongsInLibrary
                    )
                )
            )
        } else {
            dao.recordPlay(track.id, now)
        }
    }

    suspend fun saveQueue(tracks: List<Track>) {
        val musicQueue = tracks.filter {
            it.isAvailable &&
                it.sourceType != TrackSourceType.RADIO_LIVE &&
                it.sourceType != TrackSourceType.FM_RADIO
        }
        for (t in musicQueue) {
            val belongsInLibrary = t.sourceType == TrackSourceType.LOCAL
            dao.insertSongIgnore(SongEntity.fromDomain(t.copy(inLibrary = belongsInLibrary)))
        }
        dao.saveQueue(musicQueue.map { it.id })
    }

    suspend fun loadPersistedQueue(): List<Track> {
        return dao.getPersistedQueueSongs()
            .map { it.toDomain() }
            .filter {
                it.sourceType != TrackSourceType.RADIO_LIVE &&
                    it.sourceType != TrackSourceType.FM_RADIO &&
                    isTrackPlayableNow(it)
            }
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
        if (track.sourceType == TrackSourceType.RADIO_LIVE || track.sourceType == TrackSourceType.FM_RADIO) {
            return
        }
        val belongsInLibrary = track.sourceType == TrackSourceType.LOCAL
        dao.insertSongIgnore(SongEntity.fromDomain(track.copy(inLibrary = belongsInLibrary)))
        val nextOrder = dao.getMaxPlaylistOrder(playlistId) + 1
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = track.id, sortOrder = nextOrder))
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: String) {
        dao.removeSongFromPlaylistAndCleanup(playlistId, songId)
    }

    suspend fun reorderPlaylist(playlistId: Long, orderedSongIds: List<String>) {
        dao.reorderPlaylistSongs(playlistId, orderedSongIds)
    }

    // --- OnlineLibrary & Online Search ---
    suspend fun searchInternetArchive(query: String): Result<List<OnlineTrackResult>> {
        return onlineRepo.searchInternetArchive(query)
    }

    suspend fun searchRadioStations(query: String): Result<List<OnlineTrackResult>> {
        return onlineRepo.searchRadioStations(query)
    }

    fun onlineResultToTrack(item: OnlineTrackResult, inLibrary: Boolean = false): Track {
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
            licenseName = item.licenseName,
            inLibrary = inLibrary
        )
    }

    suspend fun saveToOnlineLibrary(item: OnlineTrackResult): Track {
        val existing = dao.getSongById(item.id)
        val track = onlineResultToTrack(item, inLibrary = true)
        if (existing == null) {
            dao.upsertSong(SongEntity.fromDomain(track))
        } else {
            dao.setInLibrary(item.id, true)
        }
        return track
    }

    suspend fun addCustomStream(title: String, artist: String, streamUrl: String): Track {
        val cleanUrl = streamUrl.trim()
        val track = Track(
            id = "custom_${cleanUrl.hashCode().toUInt()}",
            uri = cleanUrl,
            title = title.trim().ifBlank { "Stream personalizado" },
            artist = artist.trim().ifBlank { "Servidor propio" },
            album = "Biblioteca Online",
            durationMs = 0L,
            sourceType = TrackSourceType.CUSTOM_STREAM,
            remoteUrl = cleanUrl,
            mimeType = "stream",
            inLibrary = true
        )
        dao.upsertSong(SongEntity.fromDomain(track))
        return track
    }

    // --- RadioLibrary (FM + Online) ---
    fun onlineResultToRadioStation(item: OnlineTrackResult, favorite: Boolean = true): RadioStation {
        return RadioStation(
            id = item.id,
            kind = RadioKind.ONLINE,
            name = item.title,
            subtitle = item.artist,
            streamUrl = item.streamUrl,
            frequencyKhz = 0,
            artworkUrl = item.artworkUrl,
            formatLabel = item.formatLabel,
            isFavorite = favorite
        )
    }

    suspend fun saveOnlineRadioStation(item: OnlineTrackResult, favorite: Boolean = true): RadioStation {
        val existing = dao.getRadioStationById(item.id)?.toDomain()
        val station = existing?.copy(isFavorite = favorite) ?: onlineResultToRadioStation(item, favorite)
        dao.upsertRadioStation(RadioStationEntity.fromDomain(station))
        return station
    }

    suspend fun addCustomOnlineRadio(name: String, subtitle: String, streamUrl: String): RadioStation {
        val cleanUrl = streamUrl.trim()
        val station = RadioStation(
            id = "radio_custom_${cleanUrl.hashCode().toUInt()}",
            kind = RadioKind.ONLINE,
            name = name.trim().ifBlank { "Radio Online" },
            subtitle = subtitle.trim().ifBlank { "Emisora personalizada" },
            streamUrl = cleanUrl,
            formatLabel = "STREAM",
            isFavorite = true
        )
        dao.upsertRadioStation(RadioStationEntity.fromDomain(station))
        return station
    }

    suspend fun saveFmRadioStation(
        frequencyKhz: Int,
        name: String?,
        subtitle: String = "Radio FM • Argentina",
        favorite: Boolean = true
    ): RadioStation {
        val id = "fm_$frequencyKhz"
        val label = String.format(java.util.Locale.US, "%.1f MHz", frequencyKhz / 1000f)
        val existing = dao.getRadioStationById(id)?.toDomain()
        val station = (existing ?: RadioStation(
            id = id,
            kind = RadioKind.FM,
            name = name?.takeIf { it.isNotBlank() } ?: "FM $label",
            subtitle = subtitle,
            frequencyKhz = frequencyKhz,
            formatLabel = "FM",
            isFavorite = favorite
        )).copy(
            name = name?.takeIf { it.isNotBlank() } ?: existing?.name ?: "FM $label",
            isFavorite = favorite
        )
        dao.upsertRadioStation(RadioStationEntity.fromDomain(station))
        return station
    }

    suspend fun toggleRadioStationFavorite(station: RadioStation) {
        val existing = dao.getRadioStationById(station.id)
        if (existing == null) {
            dao.upsertRadioStation(RadioStationEntity.fromDomain(station.copy(isFavorite = true)))
        } else {
            dao.setRadioFavorite(station.id, !existing.isFavorite)
        }
    }

    suspend fun deleteRadioStation(stationId: String) {
        dao.deleteRadioStationById(stationId)
    }

    fun startDownload(item: OnlineTrackResult) = downloadRepo.enqueueDownload(item)
    fun cancelDownload(downloadId: String) = downloadRepo.cancelDownload(downloadId)
    suspend fun retryDownload(downloadId: String) = downloadRepo.retryDownload(downloadId)
    suspend fun deleteDownload(downloadId: String) = downloadRepo.deleteDownload(downloadId)
    fun getDownloadsStorageBytes(): Long = downloadRepo.calculateDownloadsSizeBytes()
}
