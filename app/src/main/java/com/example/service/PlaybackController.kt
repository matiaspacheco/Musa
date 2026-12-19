package com.example.service

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.core.config.AppConfig
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.model.PlaybackUiState
import com.example.data.model.RepeatModeState
import com.example.data.model.Track
import com.example.data.repository.MusaRepository
import com.example.widget.MusaWidgetUpdater
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class PlaybackController(
    private val context: Context,
    private val repository: MusaRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val spectrumSink: MusaSpectrumBufferSink,
    private val audioEffectsManager: MusaAudioEffectsManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var progressJob: Job? = null

    private var queueTracks: List<Track> = emptyList()

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    init {
        scope.launch {
            combine(
                spectrumSink.spectrumBars,
                spectrumSink.equalizerSpectrumBars,
                spectrumSink.isPcmActive
            ) { visBars, eqBars, pcmActive ->
                Triple(visBars, eqBars, pcmActive)
            }.collect { (visBars, eqBars, pcmActive) ->
                _playbackState.update { state ->
                    state.copy(
                        spectrumBars = if (state.isPlaying) visBars else List(AppConfig.VISUALIZER_BAR_COUNT) { 0.14f },
                        equalizerSpectrumBars = if (state.isPlaying) eqBars else List(eqBars.size) { 0.08f },
                        isPcmActive = pcmActive && state.isPlaying
                    )
                }
                audioEffectsManager.updatePlaybackStatus(
                    track = _playbackState.value.currentTrack,
                    isPlaying = _playbackState.value.isPlaying,
                    hasError = _playbackState.value.errorMessage != null
                )
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, MusaPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future

        future.addListener({
            runCatching {
                val mc = future.get()
                controller = mc
                attachPlayerListener(mc)
                scope.launch {
                    restoreQueueAndPrefs(mc)
                }
                if (mc.isPlaying) {
                    startProgressLoop()
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        stopProgressLoop()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    private suspend fun restoreQueueAndPrefs(mc: MediaController) {
        val prefs = preferencesRepository.preferencesFlow.first()
        mc.shuffleModeEnabled = prefs.shuffleEnabled
        mc.repeatMode = when (prefs.repeatMode) {
            RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
            RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
        }

        if (mc.mediaItemCount == 0) {
            val savedQueue = repository.loadPersistedQueue()
            if (savedQueue.isNotEmpty()) {
                queueTracks = savedQueue
                val startIdx = savedQueue.indexOfFirst { it.id == prefs.lastTrackId }.coerceAtLeast(0)
                mc.setMediaItems(savedQueue.map { it.toMediaItem() }, startIdx, prefs.lastPositionMs)
                mc.prepare()
            }
        } else {
            val all = repository.allSongs.first()
            val byId = all.associateBy { it.id }
            val activeIds = (0 until mc.mediaItemCount).mapNotNull { mc.getMediaItemAt(it).mediaId }
            val resolved = activeIds.mapNotNull { byId[it] }
            if (resolved.isNotEmpty()) {
                queueTracks = resolved
            }
        }
        syncStateFromPlayer(mc)
        if (mc.isPlaying) startProgressLoop() else stopProgressLoop()
    }

    private fun attachPlayerListener(mc: MediaController) {
        mc.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncStateFromPlayer(mc)
                if (isPlaying) {
                    startProgressLoop()
                } else {
                    stopProgressLoop()
                    val pos = mc.currentPosition.coerceAtLeast(0L)
                    val trackId = currentTrackFrom(mc)?.id
                    if (trackId != null) {
                        scope.launch {
                            preferencesRepository.saveLastPlayback(trackId, pos)
                        }
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                syncStateFromPlayer(mc)
                if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                    stopProgressLoop()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncStateFromPlayer(mc)
                val track = currentTrackFrom(mc)
                if (track != null) {
                    scope.launch {
                        repository.registerSongAndRecordPlay(track)
                    }
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                syncStateFromPlayer(mc)
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                syncStateFromPlayer(mc)
            }

            override fun onPlayerError(error: PlaybackException) {
                stopProgressLoop()
                val msg = when (error.errorCode) {
                    PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
                        "Archivo de audio no encontrado en el dispositivo."
                    PlaybackException.ERROR_CODE_DECODING_FAILED,
                    PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ->
                        "Formato de audio no compatible o archivo dañado."
                    else -> "Error al reproducir: ${error.localizedMessage ?: "desconocido"}"
                }
                _playbackState.update {
                    it.copy(
                        errorMessage = msg,
                        isPlaying = false,
                        isBuffering = false
                    )
                }
            }
        })
    }

    /**
     * Sondea posición solo mientras el reproductor está reproduciendo activamente
     * para evitar consumo innecesario de CPU/batería en pausa o reposo.
     */
    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            var saveTick = 0
            while (isActive) {
                val mc = controller ?: break
                if (!mc.isPlaying) break
                val pos = mc.currentPosition.coerceAtLeast(0L)
                val track = currentTrackFrom(mc)
                val dur = mc.duration.takeIf { it > 0L } ?: track?.durationMs ?: 0L
                _playbackState.update {
                    it.copy(
                        positionMs = pos,
                        durationMs = dur,
                        isPlaying = true,
                        isBuffering = mc.playbackState == Player.STATE_BUFFERING
                    )
                }
                saveTick++
                if (saveTick >= 8 && track != null) {
                    saveTick = 0
                    preferencesRepository.saveLastPlayback(track.id, pos)
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
    }

    fun playQueue(tracks: List<Track>, startIndex: Int = 0) {
        val mc = controller ?: return
        if (tracks.isEmpty()) return

        val requestedTarget = tracks.getOrNull(startIndex)
        val playableTracks = tracks.filter { repository.isTrackPlayableNow(it) }
        if (playableTracks.isEmpty()) {
            _playbackState.update {
                it.copy(errorMessage = "El archivo de audio ya no existe en el dispositivo.")
            }
            scope.launch { repository.scanLocalLibrary() }
            return
        }

        val safeIndex = if (requestedTarget != null) {
            playableTracks.indexOfFirst { it.id == requestedTarget.id }.coerceAtLeast(0)
        } else {
            startIndex.coerceIn(0, playableTracks.lastIndex)
        }

        queueTracks = playableTracks
        mc.setMediaItems(playableTracks.map { it.toMediaItem() }, safeIndex, 0L)
        mc.prepare()
        mc.play()
        _playbackState.update { it.copy(errorMessage = null) }
        syncStateFromPlayer(mc)
        startProgressLoop()

        val current = playableTracks[safeIndex]
        scope.launch {
            repository.saveQueue(playableTracks)
            repository.registerSongAndRecordPlay(current)
            preferencesRepository.saveLastPlayback(current.id, 0L)
        }
        MusaWidgetUpdater.updateAllWidgets(
            context = context,
            title = current.title,
            artist = current.artist,
            artworkUri = current.artworkUri,
            isPlaying = true
        )
    }

    fun playSingleTrack(track: Track) {
        if (!repository.isTrackPlayableNow(track)) {
            _playbackState.update {
                it.copy(errorMessage = "\"${track.title}\" ya no está disponible en el almacenamiento.")
            }
            scope.launch { repository.scanLocalLibrary() }
            return
        }
        val existingIdx = queueTracks.indexOfFirst { it.id == track.id }
        if (existingIdx >= 0) {
            playQueue(queueTracks, existingIdx)
        } else {
            val updated = listOf(track) + queueTracks
            playQueue(updated, 0)
        }
    }

    fun addToQueue(track: Track) {
        val mc = controller ?: return
        if (!repository.isTrackPlayableNow(track)) return
        if (queueTracks.any { it.id == track.id }) return
        val updated = queueTracks + track
        queueTracks = updated
        mc.addMediaItem(track.toMediaItem())
        if (mc.mediaItemCount == 1) {
            mc.prepare()
        }
        syncStateFromPlayer(mc)
        scope.launch { repository.saveQueue(updated) }
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) {
            mc.pause()
        } else {
            if (mc.playbackState == Player.STATE_IDLE && mc.mediaItemCount > 0) {
                mc.prepare()
            }
            mc.play()
        }
        syncStateFromPlayer(mc)
    }

    fun stopPlayback() {
        val mc = controller ?: return
        mc.pause()
        mc.seekTo(0L)
        stopProgressLoop()
        syncStateFromPlayer(mc)
    }

    fun seekTo(positionMs: Long) {
        val mc = controller ?: return
        val duration = mc.duration.takeIf { it > 0L } ?: _playbackState.value.durationMs
        val target = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
        mc.seekTo(target)
        _playbackState.update { it.copy(positionMs = target) }
        syncStateFromPlayer(mc)
    }

    fun seekToFraction(fraction: Float) {
        val dur = _playbackState.value.durationMs
        if (dur > 0L) {
            seekTo((dur * fraction.coerceIn(0f, 1f)).toLong())
        }
    }

    fun skipNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) {
            mc.seekToNextMediaItem()
            mc.play()
        } else if (queueTracks.isNotEmpty()) {
            mc.seekTo(0, 0L)
            mc.play()
        }
        syncStateFromPlayer(mc)
    }

    fun skipPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3500L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
            mc.play()
        } else {
            mc.seekTo(0L)
        }
        syncStateFromPlayer(mc)
    }

    fun jumpToQueueIndex(index: Int) {
        val mc = controller ?: return
        if (index in 0 until mc.mediaItemCount) {
            mc.seekTo(index, 0L)
            mc.play()
            syncStateFromPlayer(mc)
        }
    }

    fun removeFromQueue(index: Int) {
        val mc = controller ?: return
        if (index in queueTracks.indices && index < mc.mediaItemCount) {
            val updated = queueTracks.toMutableList().apply { removeAt(index) }
            queueTracks = updated
            mc.removeMediaItem(index)
            syncStateFromPlayer(mc)
            scope.launch { repository.saveQueue(updated) }
        }
    }

    fun toggleShuffle() {
        val mc = controller ?: return
        val newVal = !mc.shuffleModeEnabled
        mc.shuffleModeEnabled = newVal
        syncStateFromPlayer(mc)
        scope.launch {
            preferencesRepository.setPlaybackModes(newVal, _playbackState.value.repeatMode)
        }
    }

    fun cycleRepeatMode() {
        val mc = controller ?: return
        val next = when (mc.repeatMode) {
            Player.REPEAT_MODE_OFF -> RepeatModeState.ALL
            Player.REPEAT_MODE_ALL -> RepeatModeState.ONE
            else -> RepeatModeState.OFF
        }
        mc.repeatMode = when (next) {
            RepeatModeState.OFF -> Player.REPEAT_MODE_OFF
            RepeatModeState.ALL -> Player.REPEAT_MODE_ALL
            RepeatModeState.ONE -> Player.REPEAT_MODE_ONE
        }
        syncStateFromPlayer(mc)
        scope.launch {
            preferencesRepository.setPlaybackModes(mc.shuffleModeEnabled, next)
        }
    }

    fun clearError() {
        _playbackState.update { it.copy(errorMessage = null) }
    }

    fun refreshTrackMetadata(updatedTracks: List<Track>, pruneMissingLocal: Boolean = false) {
        if (queueTracks.isEmpty()) return
        val byId = updatedTracks.associateBy { it.id }
        val mc = controller

        if (pruneMissingLocal) {
            val indicesToRemove = mutableListOf<Int>()
            queueTracks.forEachIndexed { idx, tr ->
                if (tr.id !in byId) {
                    indicesToRemove += idx
                }
            }
            if (indicesToRemove.isNotEmpty()) {
                val mutable = queueTracks.toMutableList()
                for (idx in indicesToRemove.asReversed()) {
                    mutable.removeAt(idx)
                    if (mc != null && idx < mc.mediaItemCount) {
                        mc.removeMediaItem(idx)
                    }
                }
                queueTracks = mutable
                scope.launch { repository.saveQueue(mutable) }
            }
        }

        queueTracks = queueTracks.map { byId[it.id] ?: it }
        mc?.let { syncStateFromPlayer(it) }
    }

    private fun currentTrackFrom(mc: MediaController): Track? {
        val idx = mc.currentMediaItemIndex
        val mediaId = mc.currentMediaItem?.mediaId
        return queueTracks.firstOrNull { it.id == mediaId } ?: queueTracks.getOrNull(idx)
    }

    private fun syncStateFromPlayer(mc: MediaController) {
        val track = currentTrackFrom(mc)
        val dur = mc.duration.takeIf { it > 0L } ?: track?.durationMs ?: 0L
        val repeat = when (mc.repeatMode) {
            Player.REPEAT_MODE_ALL -> RepeatModeState.ALL
            Player.REPEAT_MODE_ONE -> RepeatModeState.ONE
            else -> RepeatModeState.OFF
        }
        _playbackState.update {
            it.copy(
                currentTrack = track,
                queue = queueTracks,
                currentIndex = mc.currentMediaItemIndex,
                isPlaying = mc.isPlaying,
                isBuffering = mc.playbackState == Player.STATE_BUFFERING,
                positionMs = mc.currentPosition.coerceAtLeast(0L),
                durationMs = dur,
                shuffleEnabled = mc.shuffleModeEnabled,
                repeatMode = repeat
            )
        }
        audioEffectsManager.updatePlaybackStatus(
            track = track,
            isPlaying = mc.isPlaying,
            hasError = _playbackState.value.errorMessage != null
        )
        if (track != null) {
            MusaWidgetUpdater.updateAllWidgets(
                context = context,
                title = track.title,
                artist = track.artist,
                artworkUri = track.artworkUri,
                isPlaying = mc.isPlaying
            )
        }
    }

    private fun Track.toMediaItem(): MediaItem {
        val targetUri = when {
            !localPath.isNullOrBlank() && uri.startsWith("/") -> Uri.fromFile(File(localPath))
            uri.startsWith("/") -> Uri.fromFile(File(uri))
            else -> Uri.parse(uri)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setIsPlayable(true)
            .apply {
                if (durationMs > 0L) {
                    setDurationMs(durationMs)
                }
                artworkUri?.let { setArtworkUri(Uri.parse(it)) }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(targetUri)
            .setMediaMetadata(metadata)
            .build()
    }
}
