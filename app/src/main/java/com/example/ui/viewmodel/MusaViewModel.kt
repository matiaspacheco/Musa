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
import com.example.data.local.LibraryAudioFilter
import com.example.data.model.EqualizerPresets
import com.example.data.model.EqualizerUiState
import com.example.data.model.FolderSummary
import com.example.data.model.LibrarySortOrder
import com.example.data.model.PlaybackUiState
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryCollectionFilter(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritos"),
    RECENT("Recientes"),
    MOST_PLAYED("Más reproducidas"),
    RECENTLY_ADDED("Agregadas"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas"),
    FOLDERS("Carpetas")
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

    /** Biblioteca local exclusivamente desde almacenamiento interno, tarjeta SD y SAF. */
    val allSongs: StateFlow<List<Track>> = repository.localLibrarySongs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val allAvailableMusicSongs: StateFlow<List<Track>> = repository.allSongs.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val folders: StateFlow<List<FolderSummary>> = allSongs.map { tracks ->
        tracks
            .filter { it.folderName.isNotBlank() }
            .groupBy { it.folderName }
            .map { (name, list) -> FolderSummary(name = name, trackCount = list.size) }
            .sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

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
    val playlists: StateFlow<List<PlaylistSummary>> = repository.playlists.stateIn(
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

    private val _selectedFolder = MutableStateFlow<String?>(null)
    val selectedFolder: StateFlow<String?> = _selectedFolder.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val filteredSongs: StateFlow<List<Track>> = combine(
        allSongs,
        _collectionFilter,
        _searchQuery,
        _selectedArtist,
        _selectedAlbum,
        _selectedFolder,
        preferences
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val local = values[0] as List<Track>
        val filter = values[1] as LibraryCollectionFilter
        val query = values[2] as String
        val artistFilter = values[3] as String?
        val albumFilter = values[4] as String?
        val folderFilter = values[5] as String?
        val prefs = values[6] as UserPreferences

        val base = when (filter) {
            LibraryCollectionFilter.ALL -> local
            LibraryCollectionFilter.FAVORITES -> local.filter { it.isFavorite }
            LibraryCollectionFilter.RECENT -> local.filter { it.lastPlayedAt > 0L }.sortedByDescending { it.lastPlayedAt }
            LibraryCollectionFilter.MOST_PLAYED -> local.filter { it.playCount > 0 }.sortedByDescending { it.playCount }
            LibraryCollectionFilter.RECENTLY_ADDED -> local.sortedByDescending { it.dateAdded }
            LibraryCollectionFilter.ALBUMS -> local.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
            LibraryCollectionFilter.ARTISTS -> local.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.title.lowercase() }))
            LibraryCollectionFilter.FOLDERS -> local.sortedWith(compareBy({ it.folderName.lowercase() }, { it.title.lowercase() }))
        }

        val bySpecific = base.filter { track ->
            (artistFilter == null || track.artist.equals(artistFilter, ignoreCase = true)) &&
                (albumFilter == null || track.album.equals(albumFilter, ignoreCase = true)) &&
                (folderFilter == null || track.folderName.equals(folderFilter, ignoreCase = true))
        }

        val byQuery = if (query.isBlank()) {
            bySpecific
        } else {
            val q = query.trim().lowercase()
            bySpecific.filter {
                it.title.lowercase().contains(q) ||
                    it.artist.lowercase().contains(q) ||
                    it.album.lowercase().contains(q) ||
                    it.folderName.lowercase().contains(q)
            }
        }

        when (filter) {
            LibraryCollectionFilter.RECENT,
            LibraryCollectionFilter.MOST_PLAYED,
            LibraryCollectionFilter.ALBUMS,
            LibraryCollectionFilter.ARTISTS,
            LibraryCollectionFilter.FOLDERS -> byQuery
            else -> when (prefs.sortOrder) {
                LibrarySortOrder.TITLE_ASC -> byQuery.sortedBy { it.title.lowercase() }
                LibrarySortOrder.ARTIST_ASC -> byQuery.sortedBy { it.artist.lowercase() }
                LibrarySortOrder.ALBUM_ASC -> byQuery.sortedWith(compareBy({ it.album.lowercase() }, { it.title.lowercase() }))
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
                // Debounce de 1s para agrupar cambios por lotes en MediaStore y ahorrar batería
                delay(1_000L)
                syncLibraryInternal(
                    hasAudioPermission = lastKnownAudioPermission,
                    showFeedback = false,
                    force = true,
                    restoreHiddenOnManualScan = false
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

    fun setCollectionFilterByKey(key: String) {
        val filter = runCatching { LibraryCollectionFilter.valueOf(key) }.getOrNull() ?: LibraryCollectionFilter.ALL
        _collectionFilter.value = filter
    }

    fun setArtistFilter(artist: String?) {
        _selectedArtist.value = artist
        if (artist != null) {
            _selectedAlbum.value = null
            _selectedFolder.value = null
        }
    }

    fun setAlbumFilter(album: String?) {
        _selectedAlbum.value = album
        if (album != null) {
            _selectedArtist.value = null
            _selectedFolder.value = null
        }
    }

    fun setFolderFilter(folder: String?) {
        _selectedFolder.value = folder
        if (folder != null) {
            _selectedArtist.value = null
            _selectedAlbum.value = null
        }
    }

    fun clearSpecificFilters() {
        _selectedArtist.value = null
        _selectedAlbum.value = null
        _selectedFolder.value = null
    }

    fun setSortOrder(order: LibrarySortOrder) {
        viewModelScope.launch { preferencesRepo.setSortOrder(order) }
    }

    fun onAppResumed(hasAudioPermission: Boolean) {
        lastKnownAudioPermission = hasAudioPermission
        syncLibraryInternal(
            hasAudioPermission = hasAudioPermission,
            showFeedback = false,
            force = false,
            restoreHiddenOnManualScan = false
        )
    }

    fun scanLocalLibrary(
        hasAudioPermission: Boolean = true,
        force: Boolean = true,
        restoreHiddenOnManualScan: Boolean = false
    ) {
        lastKnownAudioPermission = hasAudioPermission
        syncLibraryInternal(
            hasAudioPermission = hasAudioPermission,
            showFeedback = true,
            force = force,
            restoreHiddenOnManualScan = restoreHiddenOnManualScan
        )
    }

    private fun syncLibraryInternal(
        hasAudioPermission: Boolean,
        showFeedback: Boolean,
        force: Boolean,
        restoreHiddenOnManualScan: Boolean
    ) {
        val now = System.currentTimeMillis()
        if (!force && hasCompletedSync && (now - lastSyncTimestampMs) < 4_000L) {
            return
        }
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val res = repository.scanLocalLibrary(
                hasAudioPermission = hasAudioPermission,
                filterConfig = preferences.value.toLibraryFilterConfig(),
                restoreHiddenOnManualScan = restoreHiddenOnManualScan
            )
            _isScanning.value = false
            res.onSuccess { report ->
                lastSyncTimestampMs = System.currentTimeMillis()
                hasCompletedSync = true
                if (showFeedback) {
                    _statusMessage.value = when {
                        restoreHiddenOnManualScan && report.activeLocalCount > 0 ->
                            "Escaneo completo: ${report.activeLocalCount} canciones locales disponibles"
                        report.removedOrUnavailableCount > 0 && report.activeLocalCount > 0 ->
                            "Biblioteca sincronizada: ${report.activeLocalCount} pistas (${report.removedOrUnavailableCount} limpiada(s))"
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

    fun getLocalStorageBytes(): Long = allSongs.value.sumOf { it.fileSizeBytes }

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
            repository.deleteSongRecordFromLibrary(songId)
            _duplicateGroups.value = repository.findLocalDuplicates()
            _statusMessage.value = "Entrada duplicada ocultada de la biblioteca (archivo conservado)"
        }
    }

    fun removeFromLibrary(track: Track) {
        viewModelScope.launch {
            repository.removeSongFromLibrary(track)
            _statusMessage.value = "\"${track.title}\" quitada de la biblioteca (no borra el archivo ni playlists)"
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
        val clean = LibraryAudioFilter.normalizeFolderEntry(folderPath) ?: return
        updateFilterAndRescan(message = "Carpeta \"$clean/\" agregada a exclusiones") {
            preferencesRepo.addCustomExcludedFolder(clean)
        }
    }

    fun addExcludedFolderFromTreeUri(treeUri: Uri) {
        val label = LibraryAudioFilter.extractRelativePathFromSafTreeUri(treeUri.toString())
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
        val clean = LibraryAudioFilter.normalizeFolderEntry(folderPath) ?: return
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
        val label = LibraryAudioFilter.displayFolderLabel(treeUri.toString())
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
                force = true,
                restoreHiddenOnManualScan = false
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
                force = true,
                restoreHiddenOnManualScan = false
            )
        }
    }

    fun consumeStatusMessage() {
        _statusMessage.value = null
    }
}
