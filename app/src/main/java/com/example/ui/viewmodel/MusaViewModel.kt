package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.MusaApplication
import com.example.core.prefs.UserPreferences
import com.example.data.local.DuplicateGroup
import com.example.data.model.DownloadRecord
import com.example.data.model.EqualizerPresets
import com.example.data.model.EqualizerUiState
import com.example.data.model.LibrarySortOrder
import com.example.data.model.OnlineTrackResult
import com.example.data.model.PlaybackUiState
import com.example.data.model.PlaylistSummary
import com.example.data.model.RadioCategory
import com.example.data.model.RadioSearchFilter
import com.example.data.model.RadioStation
import com.example.data.model.Track
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryCollectionFilter(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritos"),
    RECENT("Recientes"),
    MOST_PLAYED("Más reproducidas"),
    RECENTLY_ADDED("Agregadas"),
    OFFLINE("Offline")
}

enum class OnlineSourceTab(val label: String) {
    ARCHIVE("Explorar (Archive CC)"),
    MY_ONLINE("Mi Biblioteca Online")
}

enum class RadioSectionTab(val label: String) {
    EXPLORE("Explorar"),
    POPULAR("Populares"),
    RECOMMENDED("Recomendadas"),
    FAVORITES("Favoritas"),
    RECENTS("Recientes")
}

class MusaViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as MusaApplication
    private val repository = app.repository
    private val preferencesRepo = app.preferencesRepository
    private val playbackController = app.playbackController
    private val audioEffects = app.audioEffectsManager

    val preferences: StateFlow<UserPreferences> = preferencesRepo.preferencesFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        UserPreferences()
    )

    val playbackState: StateFlow<PlaybackUiState> = playbackController.playbackState
    val equalizerState: StateFlow<EqualizerUiState> = audioEffects.state

    /** LocalLibrary: exclusivamente archivos de audio físicos del teléfono / tarjeta SD. */
    val allSongs: StateFlow<List<Track>> = repository.localLibrarySongs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    /** OnlineLibrary: canciones online guardadas/administradas independientemente. */
    val onlineLibrarySongs: StateFlow<List<Track>> = repository.onlineLibrarySongs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    /** Todas las pistas musicales disponibles (sin radios) para picker de playlists y sync de cola. */
    val allAvailableMusicSongs: StateFlow<List<Track>> = repository.allSongs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    /** RadioLibrary: emisoras de Radio Online (todas, favoritas y recientes). */
    val onlineRadioStations: StateFlow<List<RadioStation>> = repository.onlineRadioStations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val favoriteRadioStations: StateFlow<List<RadioStation>> = repository.favoriteRadioStations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val recentRadioStations: StateFlow<List<RadioStation>> = repository.recentRadioStations.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val favorites: StateFlow<List<Track>> = repository.favorites.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val recentlyPlayed: StateFlow<List<Track>> = repository.recentlyPlayed.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val mostPlayed: StateFlow<List<Track>> = repository.mostPlayed.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val recentlyAdded: StateFlow<List<Track>> = repository.recentlyAdded.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val downloadedSongs: StateFlow<List<Track>> = repository.downloadedSongs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val playlists: StateFlow<List<PlaylistSummary>> = repository.playlists.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )
    val downloads: StateFlow<List<DownloadRecord>> = repository.downloads.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _collectionFilter = MutableStateFlow(LibraryCollectionFilter.ALL)
    val collectionFilter: StateFlow<LibraryCollectionFilter> = _collectionFilter.asStateFlow()

    private val _selectedArtist = MutableStateFlow<String?>(null)
    val selectedArtist: StateFlow<String?> = _selectedArtist.asStateFlow()

    private val _selectedAlbum = MutableStateFlow<String?>(null)
    val selectedAlbum: StateFlow<String?> = _selectedAlbum.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Online Music
    private val _onlineTab = MutableStateFlow(OnlineSourceTab.ARCHIVE)
    val onlineTab: StateFlow<OnlineSourceTab> = _onlineTab.asStateFlow()

    private val _onlineResults = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val onlineResults: StateFlow<List<OnlineTrackResult>> = _onlineResults.asStateFlow()

    private val _onlineLoading = MutableStateFlow(false)
    val onlineLoading: StateFlow<Boolean> = _onlineLoading.asStateFlow()

    private val _onlineError = MutableStateFlow<String?>(null)
    val onlineError: StateFlow<String?> = _onlineError.asStateFlow()

    // Radio Online completa
    private val _radioSectionTab = MutableStateFlow(RadioSectionTab.EXPLORE)
    val radioSectionTab: StateFlow<RadioSectionTab> = _radioSectionTab.asStateFlow()

    private val _radioSearchFilter = MutableStateFlow(RadioSearchFilter())
    val radioSearchFilter: StateFlow<RadioSearchFilter> = _radioSearchFilter.asStateFlow()

    private val _radioSearchResults = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val radioSearchResults: StateFlow<List<OnlineTrackResult>> = _radioSearchResults.asStateFlow()

    private val _popularRadios = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val popularRadios: StateFlow<List<OnlineTrackResult>> = _popularRadios.asStateFlow()

    private val _recommendedRadios = MutableStateFlow<List<OnlineTrackResult>>(emptyList())
    val recommendedRadios: StateFlow<List<OnlineTrackResult>> = _recommendedRadios.asStateFlow()

    private val _radioLoading = MutableStateFlow(false)
    val radioLoading: StateFlow<Boolean> = _radioLoading.asStateFlow()

    private val _radioError = MutableStateFlow<String?>(null)
    val radioError: StateFlow<String?> = _radioError.asStateFlow()

    private val _customRadioValidating = MutableStateFlow(false)
    val customRadioValidating: StateFlow<Boolean> = _customRadioValidating.asStateFlow()

    private val _customRadioError = MutableStateFlow<String?>(null)
    val customRadioError: StateFlow<String?> = _customRadioError.asStateFlow()

    val filteredSongs: StateFlow<List<Track>> = combine(
        allSongs,
        downloadedSongs,
        _collectionFilter,
        _searchQuery,
        _selectedArtist,
        _selectedAlbum,
        preferences
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val local = values[0] as List<Track>
        @Suppress("UNCHECKED_CAST")
        val downloaded = values[1] as List<Track>
        val filter = values[2] as LibraryCollectionFilter
        val query = values[3] as String
        val artistFilter = values[4] as String?
        val albumFilter = values[5] as String?
        val prefs = values[6] as UserPreferences

        val base = when (filter) {
            LibraryCollectionFilter.ALL -> local
            LibraryCollectionFilter.FAVORITES -> local.filter { it.isFavorite }
            LibraryCollectionFilter.RECENT -> local.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }
            LibraryCollectionFilter.MOST_PLAYED -> local.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
            LibraryCollectionFilter.RECENTLY_ADDED -> local.sortedByDescending { it.dateAdded }
            LibraryCollectionFilter.OFFLINE -> (local + downloaded).distinctBy { it.id }
        }

        val byArtistAlbum = base.filter { track ->
            (artistFilter == null || track.artist.equals(artistFilter, ignoreCase = true)) &&
                (albumFilter == null || track.album.equals(albumFilter, ignoreCase = true))
        }

        val byQuery = if (query.isBlank()) {
            byArtistAlbum
        } else {
            val q = query.trim().lowercase()
            byArtistAlbum.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q)
            }
        }

        if (filter == LibraryCollectionFilter.RECENT || filter == LibraryCollectionFilter.MOST_PLAYED) {
            byQuery
        } else {
            when (prefs.sortOrder) {
                LibrarySortOrder.TITLE_ASC -> byQuery.sortedBy { it.title.lowercase() }
                LibrarySortOrder.ARTIST_ASC -> byQuery.sortedBy { it.artist.lowercase() }
                LibrarySortOrder.DURATION_DESC -> byQuery.sortedByDescending { it.durationMs }
                LibrarySortOrder.RECENTLY_ADDED -> byQuery.sortedByDescending { it.dateAdded }
                LibrarySortOrder.MOST_PLAYED -> byQuery.sortedByDescending { it.playCount }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var lastSyncTimestampMs: Long = 0L
    private var hasCompletedSync: Boolean = false
    private var lastKnownAudioPermission: Boolean = false
    private var observerSyncJob: Job? = null

    private val mediaStoreObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            observerSyncJob?.cancel()
            observerSyncJob = viewModelScope.launch {
                delay(750L)
                syncLibraryInternal(
                    hasAudioPermission = lastKnownAudioPermission,
                    showFeedback = false,
                    force = true
                )
            }
        }
    }

    init {
        runCatching {
            app.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                mediaStoreObserver
            )
        }
        viewModelScope.launch {
            allAvailableMusicSongs.collect { songs ->
                playbackController.refreshTrackMetadata(
                    updatedTracks = songs,
                    pruneMissingLocal = hasCompletedSync
                )
            }
        }
        viewModelScope.launch {
            preferencesRepo.preferencesFlow.collect { prefs ->
                audioEffects.applyPreferences(prefs)
            }
        }
    }

    override fun onCleared() {
        observerSyncJob?.cancel()
        runCatching { app.contentResolver.unregisterContentObserver(mediaStoreObserver) }
        super.onCleared()
    }

    fun connectPlayback() = playbackController.connect()
    fun disconnectPlayback() = playbackController.disconnect()

    fun setSearchQuery(q: String) {
        _searchQuery.value = q
    }

    fun setCollectionFilter(filter: LibraryCollectionFilter) {
        _collectionFilter.value = filter
    }

    fun setArtistFilter(artist: String?) {
        _selectedArtist.value = artist
    }

    fun setAlbumFilter(album: String?) {
        _selectedAlbum.value = album
    }

    fun setSortOrder(order: LibrarySortOrder) {
        viewModelScope.launch { preferencesRepo.setSortOrder(order) }
    }

    fun onAppResumed(hasAudioPermission: Boolean) {
        lastKnownAudioPermission = hasAudioPermission
        syncLibraryInternal(
            hasAudioPermission = hasAudioPermission,
            showFeedback = false,
            force = false
        )
    }

    fun scanLocalLibrary(hasAudioPermission: Boolean = true, force: Boolean = true) {
        lastKnownAudioPermission = hasAudioPermission
        syncLibraryInternal(
            hasAudioPermission = hasAudioPermission,
            showFeedback = true,
            force = force
        )
    }

    private fun syncLibraryInternal(
        hasAudioPermission: Boolean,
        showFeedback: Boolean,
        force: Boolean
    ) {
        val now = System.currentTimeMillis()
        if (!force && hasCompletedSync && (now - lastSyncTimestampMs) < 4_000L) {
            return
        }
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val res = repository.scanLocalLibrary(hasAudioPermission = hasAudioPermission)
            _isScanning.value = false
            res.onSuccess { report ->
                lastSyncTimestampMs = System.currentTimeMillis()
                hasCompletedSync = true
                if (showFeedback) {
                    _statusMessage.value = when {
                        report.removedOrUnavailableCount > 0 && report.activeLocalCount > 0 ->
                            "Biblioteca sincronizada: ${report.activeLocalCount} pistas (${report.removedOrUnavailableCount} obsoleta(s) limpiadas)"
                        report.removedOrUnavailableCount > 0 ->
                            "Biblioteca sincronizada: se limpiaron ${report.removedOrUnavailableCount} pista(s) eliminadas"
                        report.activeLocalCount > 0 ->
                            "Biblioteca actualizada: ${report.activeLocalCount} pistas locales"
                        else ->
                            "No se encontraron archivos locales. Puedes importar audio manualmente."
                    }
                }
            }.onFailure { err ->
                if (showFeedback) {
                    _statusMessage.value = "No se pudo sincronizar audio local: ${err.message ?: "permiso requerido"}"
                }
            }
        }
    }

    fun notifyTrackUnavailable(track: Track) {
        _statusMessage.value = "\"${track.title}\" ya no existe en el teléfono. Puedes quitarla de la playlist."
    }

    fun importAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isScanning.value = true
            val res = repository.importLocalAudioUris(uris)
            _isScanning.value = false
            res.onSuccess { count ->
                _statusMessage.value = "$count archivo(s) importados a MUSA"
            }.onFailure {
                _statusMessage.value = "Error al leer algunos archivos de audio"
            }
        }
    }

    fun detectDuplicates() {
        viewModelScope.launch {
            _duplicateGroups.value = repository.findLocalDuplicates()
        }
    }

    fun removeDuplicateTrack(songId: String) {
        viewModelScope.launch {
            repository.deleteSong(songId)
            _duplicateGroups.value = repository.findLocalDuplicates()
            _statusMessage.value = "Duplicado eliminado de la biblioteca"
        }
    }

    fun removeFromLibrary(track: Track) {
        viewModelScope.launch {
            repository.removeSongFromLibrary(track)
            _statusMessage.value = when (track.sourceType) {
                TrackSourceType.LOCAL, TrackSourceType.DOWNLOADED ->
                    "\"${track.title}\" quitada de la biblioteca (archivo conservado en el teléfono)"
                TrackSourceType.ARCHIVE_ORG, TrackSourceType.CUSTOM_STREAM ->
                    "\"${track.title}\" quitada de la biblioteca online"
                TrackSourceType.RADIO_LIVE ->
                    "\"${track.title}\" quitada de Radio Online"
            }
        }
    }

    fun restoreToLibrary(trackId: String) {
        viewModelScope.launch {
            repository.restoreSongToLibrary(trackId)
        }
    }

    fun playTracks(tracks: List<Track>, index: Int) {
        playbackController.playQueue(tracks, index)
    }

    fun playSingleTrack(track: Track) {
        playbackController.playSingleTrack(track)
    }

    fun togglePlayPause() = playbackController.togglePlayPause()
    fun stopPlayback() = playbackController.stopPlayback()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekToFraction(fraction: Float) = playbackController.seekToFraction(fraction)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun addToQueue(track: Track) {
        playbackController.addToQueue(track)
        _statusMessage.value = "\"${track.title}\" añadida a la cola"
    }
    fun jumpToQueueIndex(index: Int) = playbackController.jumpToQueueIndex(index)
    fun removeFromQueue(index: Int) = playbackController.removeFromQueue(index)
    fun clearPlaybackError() = playbackController.clearError()

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            repository.toggleFavorite(track)
        }
    }

    // --- Playlists ---
    fun createPlaylist(name: String, initialTrack: Track? = null) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.createPlaylist(name)
            if (initialTrack != null) {
                repository.addSongToPlaylist(id, initialTrack)
            }
            _statusMessage.value = "Playlist \"$name\" creada"
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            repository.renamePlaylist(playlistId, newName)
        }
    }

    fun updatePlaylistCover(playlistId: Long, coverUri: String?) {
        viewModelScope.launch {
            repository.updatePlaylistCover(playlistId, coverUri)
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            _statusMessage.value = "Playlist eliminada"
        }
    }

    fun addSongToPlaylist(playlistId: Long, track: Track) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, track)
            _statusMessage.value = "\"${track.title}\" añadida a la playlist"
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: String) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
        }
    }

    fun movePlaylistSong(playlistId: Long, currentTracks: List<Track>, fromIndex: Int, toIndex: Int) {
        if (fromIndex !in currentTracks.indices || toIndex !in currentTracks.indices || fromIndex == toIndex) return
        val mutable = currentTracks.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        viewModelScope.launch {
            repository.reorderPlaylist(playlistId, mutable.map { it.id })
        }
    }

    // --- Online Music (OnlineLibrary independiente) ---
    fun setOnlineTab(tab: OnlineSourceTab) {
        _onlineTab.value = tab
    }

    fun searchOnline(query: String, tab: OnlineSourceTab = _onlineTab.value) {
        _onlineTab.value = tab
        if (tab != OnlineSourceTab.ARCHIVE) return
        viewModelScope.launch {
            _onlineLoading.value = true
            _onlineError.value = null
            val result = repository.searchInternetArchive(query)
            _onlineLoading.value = false
            result.onSuccess { list ->
                _onlineResults.value = list
            }.onFailure { err ->
                _onlineError.value = err.message ?: "Error al conectar con la fuente online"
            }
        }
    }

    fun playOnlineResult(item: OnlineTrackResult) {
        val track = repository.onlineResultToTrack(item, inLibrary = false)
        playbackController.playSingleTrack(track)
    }

    fun saveOnlineResultToLibrary(item: OnlineTrackResult) {
        viewModelScope.launch {
            repository.saveToOnlineLibrary(item)
            _statusMessage.value = "\"${item.title}\" guardada en Mi Biblioteca Online"
        }
    }

    fun downloadOnlineResult(item: OnlineTrackResult) {
        if (!item.isDownloadAllowed) {
            _statusMessage.value = "Esta fuente solo permite reproducción en streaming."
            return
        }
        repository.startDownload(item)
        _statusMessage.value = "Descargando \"${item.title}\"..."
    }

    fun addCustomStream(title: String, artist: String, streamUrl: String) {
        val clean = streamUrl.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
            _statusMessage.value = "Ingresa una URL HTTP o HTTPS válida."
            return
        }
        viewModelScope.launch {
            val track = repository.addCustomStream(title, artist, clean)
            playbackController.playSingleTrack(track)
            _statusMessage.value = "Stream añadido a Biblioteca Online"
        }
    }

    // --- Radio Online (Explorar, Populares, Recomendadas, Favoritas, Recientes, Personalizadas) ---
    fun selectRadioSectionTab(tab: RadioSectionTab) {
        _radioSectionTab.value = tab
        when (tab) {
            RadioSectionTab.EXPLORE -> {
                if (_radioSearchResults.value.isEmpty() && !_radioLoading.value) {
                    searchOnlineRadios(_radioSearchFilter.value)
                }
            }
            RadioSectionTab.POPULAR -> {
                if (_popularRadios.value.isEmpty() && !_radioLoading.value) {
                    loadPopularRadios()
                }
            }
            RadioSectionTab.RECOMMENDED -> {
                if (_recommendedRadios.value.isEmpty() && !_radioLoading.value) {
                    loadRecommendedRadios()
                }
            }
            RadioSectionTab.FAVORITES, RadioSectionTab.RECENTS -> Unit
        }
    }

    fun updateRadioFilter(filter: RadioSearchFilter, triggerSearch: Boolean = true) {
        _radioSearchFilter.value = filter
        if (triggerSearch) {
            if (_radioSectionTab.value != RadioSectionTab.EXPLORE) {
                _radioSectionTab.value = RadioSectionTab.EXPLORE
            }
            searchOnlineRadios(filter)
        }
    }

    fun selectRadioCategory(category: RadioCategory?) {
        val current = _radioSearchFilter.value
        val nextCat = if (current.category == category) null else category
        val updated = current.copy(category = nextCat)
        updateRadioFilter(updated, triggerSearch = true)
    }

    fun clearRadioFilters() {
        updateRadioFilter(RadioSearchFilter(), triggerSearch = true)
    }

    fun searchOnlineRadios(filter: RadioSearchFilter = _radioSearchFilter.value) {
        _radioSearchFilter.value = filter
        viewModelScope.launch {
            _radioLoading.value = true
            _radioError.value = null
            val result = repository.searchRadioStations(filter)
            _radioLoading.value = false
            result.onSuccess { list ->
                _radioSearchResults.value = list
            }.onFailure { err ->
                _radioError.value = err.message ?: "Error al consultar emisoras online"
            }
        }
    }

    fun loadPopularRadios(force: Boolean = false) {
        if (!force && _popularRadios.value.isNotEmpty()) return
        viewModelScope.launch {
            _radioLoading.value = true
            _radioError.value = null
            val result = repository.fetchPopularRadios()
            _radioLoading.value = false
            result.onSuccess { list ->
                _popularRadios.value = list
            }.onFailure { err ->
                _radioError.value = err.message ?: "No se pudieron cargar radios populares"
            }
        }
    }

    fun loadRecommendedRadios(force: Boolean = false) {
        if (!force && _recommendedRadios.value.isNotEmpty()) return
        viewModelScope.launch {
            _radioLoading.value = true
            _radioError.value = null
            val result = repository.fetchRecommendedRadios()
            _radioLoading.value = false
            result.onSuccess { list ->
                _recommendedRadios.value = list
            }.onFailure { err ->
                _radioError.value = err.message ?: "No se pudieron cargar radios recomendadas"
            }
        }
    }

    fun playOnlineRadioResult(item: OnlineTrackResult) {
        viewModelScope.launch {
            repository.cacheRadioStationMetadata(item)
            val track = repository.onlineResultToTrack(item, inLibrary = false)
            playbackController.playSingleTrack(track)
        }
    }

    fun playSavedRadioStation(station: RadioStation) {
        if (station.streamUrl.isBlank()) {
            _statusMessage.value = "Esta emisora no tiene URL válida."
            return
        }
        playbackController.playSingleTrack(station.toPlaybackTrack())
    }

    fun toggleOnlineRadioFavorite(item: OnlineTrackResult) {
        viewModelScope.launch {
            repository.toggleOnlineResultFavorite(item)
        }
    }

    fun addCustomOnlineRadio(
        name: String,
        streamUrl: String,
        country: String = "",
        genre: String = "",
        artworkUrl: String? = null,
        playNow: Boolean = true,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _customRadioValidating.value = true
            _customRadioError.value = null
            val res = repository.addCustomOnlineRadio(
                name = name,
                streamUrl = streamUrl,
                country = country,
                genre = genre,
                artworkUrl = artworkUrl,
                validateNetwork = true
            )
            _customRadioValidating.value = false
            res.onSuccess { station ->
                if (playNow) {
                    playbackController.playSingleTrack(station.toPlaybackTrack())
                }
                _statusMessage.value = "Emisora \"${station.name}\" guardada en Favoritas"
                onSuccess()
            }.onFailure { err ->
                _customRadioError.value = err.message ?: "La URL ingresada no es un stream de audio válido."
            }
        }
    }

    fun clearCustomRadioError() {
        _customRadioError.value = null
    }

    fun toggleRadioStationFavorite(station: RadioStation) {
        viewModelScope.launch {
            repository.toggleRadioStationFavorite(station)
        }
    }

    fun deleteRadioStation(stationId: String) {
        viewModelScope.launch {
            repository.deleteRadioStation(stationId)
            _statusMessage.value = "Emisora quitada de Radio Online"
        }
    }

    // --- Downloads ---
    fun cancelDownload(id: String) = repository.cancelDownload(id)
    fun retryDownload(id: String) {
        viewModelScope.launch { repository.retryDownload(id) }
    }
    fun deleteDownload(id: String) {
        viewModelScope.launch {
            repository.deleteDownload(id)
            _statusMessage.value = "Descarga eliminada"
        }
    }
    fun getDownloadsStorageBytes(): Long = repository.getDownloadsStorageBytes()

    // --- Equalizer (10 bandas DSP) ---
    fun setEqualizerEnabled(enabled: Boolean) {
        val current = preferences.value
        val activeGains = resolveActiveBandGains(current)
        val updated = current.copy(
            equalizerEnabled = enabled,
            equalizerBandLevelsDb = activeGains
        )
        audioEffects.applyPreferences(updated)
        viewModelScope.launch {
            preferencesRepo.setEqualizerConfig(
                enabled = enabled,
                presetId = updated.equalizerPresetId,
                bandLevelsDb = activeGains,
                customBandLevelsDb = updated.customEqualizerBandLevelsDb,
                hasCustomSaved = updated.hasCustomEqualizerSaved
            )
        }
    }

    fun selectEqualizerPreset(presetId: String) {
        val current = preferences.value
        val preset = EqualizerPresets.findById(presetId) ?: return
        val newGains = if (presetId == EqualizerPresets.PRESET_CUSTOM) {
            if (current.hasCustomEqualizerSaved) {
                EqualizerPresets.normalizeGains(current.customEqualizerBandLevelsDb)
            } else {
                resolveActiveBandGains(current)
            }
        } else {
            preset.gainsDb
        }
        val updated = current.copy(
            equalizerEnabled = true,
            equalizerPresetId = presetId,
            equalizerBandLevelsDb = newGains
        )
        audioEffects.applyPreferences(updated)
        viewModelScope.launch {
            preferencesRepo.setEqualizerConfig(
                enabled = true,
                presetId = presetId,
                bandLevelsDb = newGains,
                customBandLevelsDb = updated.customEqualizerBandLevelsDb,
                hasCustomSaved = updated.hasCustomEqualizerSaved
            )
        }
    }

    fun setEqualizerBandDb(bandIndex: Int, gainDb: Float) {
        if (bandIndex !in 0 until EqualizerPresets.BAND_COUNT) return
        val current = preferences.value
        val baseGains = resolveActiveBandGains(current).toMutableList()
        baseGains[bandIndex] = gainDb.coerceIn(EqualizerPresets.MIN_GAIN_DB, EqualizerPresets.MAX_GAIN_DB)
        val normalized = EqualizerPresets.normalizeGains(baseGains)

        val updated = current.copy(
            equalizerEnabled = true,
            equalizerPresetId = EqualizerPresets.PRESET_CUSTOM,
            equalizerBandLevelsDb = normalized
        )
        audioEffects.applyPreferences(updated)
        viewModelScope.launch {
            preferencesRepo.setEqualizerConfig(
                enabled = true,
                presetId = EqualizerPresets.PRESET_CUSTOM,
                bandLevelsDb = normalized,
                customBandLevelsDb = updated.customEqualizerBandLevelsDb,
                hasCustomSaved = updated.hasCustomEqualizerSaved
            )
        }
    }

    fun saveCustomEqualizerPreset() {
        val current = preferences.value
        val activeGains = resolveActiveBandGains(current)
        val updated = current.copy(
            equalizerEnabled = true,
            equalizerPresetId = EqualizerPresets.PRESET_CUSTOM,
            equalizerBandLevelsDb = activeGains,
            customEqualizerBandLevelsDb = activeGains,
            hasCustomEqualizerSaved = true
        )
        audioEffects.applyPreferences(updated)
        viewModelScope.launch {
            preferencesRepo.setEqualizerConfig(
                enabled = true,
                presetId = EqualizerPresets.PRESET_CUSTOM,
                bandLevelsDb = activeGains,
                customBandLevelsDb = activeGains,
                hasCustomSaved = true
            )
            _statusMessage.value = "Configuración personalizada del ecualizador guardada"
        }
    }

    fun resetEqualizer() {
        val current = preferences.value
        val flat = EqualizerPresets.FLAT_GAINS_DB
        val updated = current.copy(
            equalizerPresetId = EqualizerPresets.PRESET_NORMAL,
            equalizerBandLevelsDb = flat
        )
        audioEffects.applyPreferences(updated)
        viewModelScope.launch {
            preferencesRepo.setEqualizerConfig(
                enabled = current.equalizerEnabled,
                presetId = EqualizerPresets.PRESET_NORMAL,
                bandLevelsDb = flat,
                customBandLevelsDb = current.customEqualizerBandLevelsDb,
                hasCustomSaved = current.hasCustomEqualizerSaved
            )
            _statusMessage.value = "Ecualizador restablecido a Normal (0 dB)"
        }
    }

    private fun resolveActiveBandGains(prefs: UserPreferences): List<Float> {
        val preset = EqualizerPresets.findById(prefs.equalizerPresetId)
        return when {
            prefs.equalizerPresetId == EqualizerPresets.PRESET_CUSTOM ->
                EqualizerPresets.normalizeGains(
                    if (prefs.equalizerBandLevelsDb.size == EqualizerPresets.BAND_COUNT) {
                        prefs.equalizerBandLevelsDb
                    } else {
                        prefs.customEqualizerBandLevelsDb
                    }
                )
            preset != null -> preset.gainsDb
            else -> EqualizerPresets.normalizeGains(prefs.equalizerBandLevelsDb)
        }
    }

    // --- Settings ---
    fun setDarkTheme(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setDarkTheme(enabled) }
    }

    fun setAnimationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepo.setAnimationsEnabled(enabled) }
    }

    fun setVolume(volume: Float) {
        viewModelScope.launch { preferencesRepo.setVolume(volume) }
    }

    // --- Library Filters ---
    fun setExcludeWhatsApp(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setExcludeWhatsApp(enabled) }
    }

    fun setExcludeTelegram(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setExcludeTelegram(enabled) }
    }

    fun setExcludeRecordings(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setExcludeRecordings(enabled) }
    }

    fun setExcludeNotificationsAndTones(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setExcludeNotificationsAndTones(enabled) }
    }

    fun setIncludePodcasts(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setIncludePodcasts(enabled) }
    }

    fun setIncludeOgg(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setIncludeOgg(enabled) }
    }

    fun setIncludeOpus(enabled: Boolean) {
        updateFilterAndRescan { preferencesRepo.setIncludeOpus(enabled) }
    }

    fun addCustomExcludedFolder(folderPath: String) {
        val clean = com.example.data.local.LibraryAudioFilter.normalizeFolderEntry(folderPath)
            ?: return
        updateFilterAndRescan(message = "Carpeta \"$clean/\" agregada a exclusiones") {
            preferencesRepo.addCustomExcludedFolder(clean)
        }
    }

    fun addExcludedFolderFromTreeUri(treeUri: Uri) {
        val label = com.example.data.local.LibraryAudioFilter.extractRelativePathFromSafTreeUri(treeUri.toString())
        if (label.isNullOrBlank()) {
            _statusMessage.value = "No se pudo leer la ruta de la carpeta seleccionada"
            return
        }
        addCustomExcludedFolder(label)
    }

    fun removeCustomExcludedFolder(folder: String) {
        updateFilterAndRescan(message = "Carpeta quitada de exclusiones") {
            preferencesRepo.removeCustomExcludedFolder(folder)
        }
    }

    fun addAllowedFolder(folderPath: String) {
        val clean = com.example.data.local.LibraryAudioFilter.normalizeFolderEntry(folderPath)
            ?: return
        updateFilterAndRescan(message = "Carpeta \"$clean/\" agregada a permitidas") {
            preferencesRepo.addAllowedFolder(clean)
        }
    }

    fun addAllowedFolderFromTreeUri(treeUri: Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val label = com.example.data.local.LibraryAudioFilter.displayFolderLabel(treeUri.toString())
        updateFilterAndRescan(message = "Carpeta \"$label\" habilitada para escaneo") {
            preferencesRepo.addAllowedFolder(treeUri.toString())
        }
    }

    fun removeAllowedFolder(folder: String) {
        updateFilterAndRescan(message = "Carpeta quitada de permitidas") {
            preferencesRepo.removeAllowedFolder(folder)
        }
    }

    private fun updateFilterAndRescan(
        message: String? = null,
        block: suspend () -> Unit
    ) {
        viewModelScope.launch {
            block()
            if (message != null) {
                _statusMessage.value = message
            }
            syncLibraryInternal(
                hasAudioPermission = lastKnownAudioPermission,
                showFeedback = false,
                force = true
            )
        }
    }

    fun resetPreferences() {
        viewModelScope.launch {
            preferencesRepo.resetAll()
            _statusMessage.value = "Preferencias restauradas"
            syncLibraryInternal(
                hasAudioPermission = lastKnownAudioPermission,
                showFeedback = false,
                force = true
            )
        }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }
}
