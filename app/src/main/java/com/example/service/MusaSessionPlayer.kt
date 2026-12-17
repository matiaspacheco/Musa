package com.example.service

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.source.ForwardingTimeline
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Envoltorio de Player para MediaSession que garantiza:
 * 1. Duración válida en getDuration(), getContentDuration(), getMediaMetadata() y getCurrentTimeline() (Window + Period)
 *    para pistas finitas (especialmente MP3 locales), manteniendo C.TIME_UNSET para streams en vivo.
 * 2. Capacidad de búsqueda (COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM / ACTION_SEEK_TO) y clamping en todos los métodos seekTo.
 * 3. Orden de despacho consistente hacia MediaSession (metadatos + timeline + comandos antes del estado PLAYING/READY)
 *    para que Android MediaStyle muestre la barra de progreso y controles desde el inicio.
 * 4. Propagación limpia de posición/velocidad sin sobrescribir duración resuelta cuando llegan tags ID3 o ICY.
 */
@OptIn(UnstableApi::class)
class MusaSessionPlayer(delegate: Player) : ForwardingPlayer(delegate) {

    private val sessionListeners = CopyOnWriteArraySet<Player.Listener>()
    private var bridgeAttached = false
    private var lastDispatchedDurationMs: Long = C.TIME_UNSET
    private var lastDispatchedMediaId: String? = null
    private var lastDispatchedMetadataSignature: Int = 0

    private val bridgeListener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            sessionListeners.forEach { it.onEvents(this@MusaSessionPlayer, events) }
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            val patched = getCurrentTimeline()
            sessionListeners.forEach { it.onTimelineChanged(patched, reason) }
            dispatchMetadataIfResolved()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            lastDispatchedDurationMs = C.TIME_UNSET
            lastDispatchedMediaId = mediaItem?.mediaId
            lastDispatchedMetadataSignature = 0
            dispatchMetadataIfResolved(force = true)
            sessionListeners.forEach { it.onMediaItemTransition(mediaItem, reason) }
        }

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
            val enriched = getMediaMetadata()
            lastDispatchedMetadataSignature = enriched.hashCode()
            sessionListeners.forEach { it.onMediaMetadataChanged(enriched) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == STATE_READY) {
                dispatchMetadataIfResolved(force = true)
            }
            sessionListeners.forEach { it.onPlaybackStateChanged(playbackState) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            sessionListeners.forEach { it.onPlayWhenReadyChanged(playWhenReady, reason) }
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            sessionListeners.forEach { it.onPlaybackSuppressionReasonChanged(playbackSuppressionReason) }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) {
                dispatchMetadataIfResolved()
            }
            sessionListeners.forEach { it.onIsPlayingChanged(isPlaying) }
        }

        override fun onIsLoadingChanged(isLoading: Boolean) {
            sessionListeners.forEach { it.onIsLoadingChanged(isLoading) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            sessionListeners.forEach { it.onRepeatModeChanged(repeatMode) }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            sessionListeners.forEach { it.onShuffleModeEnabledChanged(shuffleModeEnabled) }
        }

        override fun onPlayerError(error: PlaybackException) {
            sessionListeners.forEach { it.onPlayerError(error) }
        }

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int
        ) {
            sessionListeners.forEach { it.onPositionDiscontinuity(oldPosition, newPosition, reason) }
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            sessionListeners.forEach { it.onPlaybackParametersChanged(playbackParameters) }
        }

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) {
            sessionListeners.forEach { it.onAvailableCommandsChanged(getAvailableCommands()) }
        }

        override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) {
            sessionListeners.forEach { it.onSeekBackIncrementChanged(seekBackIncrementMs) }
        }

        override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) {
            sessionListeners.forEach { it.onSeekForwardIncrementChanged(seekForwardIncrementMs) }
        }

        override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) {
            sessionListeners.forEach { it.onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs) }
        }
    }

    fun resolveDurationMs(): Long {
        if (super.isCurrentMediaItemLive()) return C.TIME_UNSET
        val raw = super.getDuration()
        if (raw != C.TIME_UNSET && raw > 0L) return raw
        val metaDur = super.getMediaMetadata().durationMs
        if (metaDur != null && metaDur > 0L) return metaDur
        val itemDur = currentMediaItem?.mediaMetadata?.durationMs
        if (itemDur != null && itemDur > 0L) return itemDur
        return C.TIME_UNSET
    }

    override fun getDuration(): Long = resolveDurationMs()

    override fun getContentDuration(): Long {
        if (super.isCurrentMediaItemLive()) return C.TIME_UNSET
        val raw = super.getContentDuration()
        if (raw != C.TIME_UNSET && raw > 0L) return raw
        return resolveDurationMs()
    }

    override fun getMediaMetadata(): MediaMetadata {
        val base = super.getMediaMetadata()
        if (isCurrentMediaItemLive) {
            return if (base.durationMs != null) {
                base.buildUpon().setDurationMs(null).build()
            } else {
                base
            }
        }
        val resolved = resolveDurationMs()
        return if (resolved != C.TIME_UNSET && resolved > 0L && base.durationMs != resolved) {
            base.buildUpon().setDurationMs(resolved).build()
        } else {
            base
        }
    }

    override fun isCurrentMediaItemSeekable(): Boolean {
        if (isCurrentMediaItemLive) return false
        if (super.isCurrentMediaItemSeekable()) return true
        return resolveDurationMs() > 0L
    }

    override fun isCommandAvailable(command: Int): Boolean {
        if (command == COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM && !isCurrentMediaItemLive && resolveDurationMs() > 0L) {
            return true
        }
        return super.isCommandAvailable(command)
    }

    override fun getAvailableCommands(): Player.Commands {
        val base = super.getAvailableCommands()
        return if (!isCurrentMediaItemLive && resolveDurationMs() > 0L && !base.contains(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) {
            base.buildUpon().add(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM).build()
        } else {
            base
        }
    }

    override fun getCurrentTimeline(): Timeline {
        val raw = super.getCurrentTimeline()
        if (raw.isEmpty) return raw
        val idx = currentMediaItemIndex
        if (idx !in 0 until raw.windowCount) return raw

        val window = raw.getWindow(idx, Timeline.Window())
        val resolved = resolveDurationMs()
        val needsPatch = !window.isLive &&
            resolved > 0L &&
            (window.durationUs == C.TIME_UNSET || window.durationUs <= 0L || !window.isSeekable)
        if (!needsPatch) return raw

        val durationUs = Util.msToUs(resolved)
        return object : ForwardingTimeline(raw) {
            override fun getWindow(
                windowIndex: Int,
                window: Timeline.Window,
                defaultPositionProjectionUs: Long
            ): Timeline.Window {
                super.getWindow(windowIndex, window, defaultPositionProjectionUs)
                if (windowIndex == idx) {
                    window.durationUs = durationUs
                    window.isSeekable = true
                    window.isDynamic = false
                }
                return window
            }

            override fun getPeriod(
                periodIndex: Int,
                period: Timeline.Period,
                setIds: Boolean
            ): Timeline.Period {
                super.getPeriod(periodIndex, period, setIds)
                if (period.windowIndex == idx && period.durationUs <= 0L) {
                    period.durationUs = durationUs
                }
                return period
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        val dur = resolveDurationMs()
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        super.seekTo(clamped)
        notifyPositionSyncTick()
    }

    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        val dur = if (mediaItemIndex == currentMediaItemIndex) resolveDurationMs() else C.TIME_UNSET
        val clamped = if (dur > 0L) positionMs.coerceIn(0L, dur) else positionMs.coerceAtLeast(0L)
        super.seekTo(mediaItemIndex, clamped)
        notifyPositionSyncTick()
    }

    override fun seekToDefaultPosition() {
        super.seekToDefaultPosition()
        notifyPositionSyncTick()
    }

    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        super.seekToDefaultPosition(mediaItemIndex)
        notifyPositionSyncTick()
    }

    override fun addListener(listener: Player.Listener) {
        if (!bridgeAttached) {
            bridgeAttached = true
            super.addListener(bridgeListener)
        }
        sessionListeners.add(listener)
    }

    override fun removeListener(listener: Player.Listener) {
        sessionListeners.remove(listener)
        if (sessionListeners.isEmpty() && bridgeAttached) {
            bridgeAttached = false
            super.removeListener(bridgeListener)
        }
    }

    fun notifyPositionSyncTick() {
        dispatchMetadataIfResolved()
        val pos = currentPosition.coerceAtLeast(0L)
        val contentPos = contentPosition.coerceAtLeast(0L)
        val posInfo = Player.PositionInfo(
            /* windowUid = */ null,
            /* mediaItemIndex = */ currentMediaItemIndex,
            /* mediaItem = */ currentMediaItem,
            /* periodUid = */ null,
            /* periodIndex = */ currentPeriodIndex,
            /* positionMs = */ pos,
            /* contentPositionMs = */ contentPos,
            /* adGroupIndex = */ currentAdGroupIndex,
            /* adIndexInAdGroup = */ currentAdIndexInAdGroup
        )
        sessionListeners.forEach {
            it.onPositionDiscontinuity(posInfo, posInfo, DISCONTINUITY_REASON_INTERNAL)
        }
    }

    private fun dispatchMetadataIfResolved(force: Boolean = false) {
        val curId = currentMediaItem?.mediaId
        val resolved = resolveDurationMs()
        val enriched = getMediaMetadata()
        val sig = enriched.hashCode()
        val changed = force ||
            curId != lastDispatchedMediaId ||
            (resolved > 0L && resolved != lastDispatchedDurationMs) ||
            sig != lastDispatchedMetadataSignature
        if (changed) {
            lastDispatchedMediaId = curId
            lastDispatchedDurationMs = resolved
            lastDispatchedMetadataSignature = sig
            val timeline = getCurrentTimeline()
            val commands = getAvailableCommands()
            sessionListeners.forEach { listener ->
                listener.onMediaMetadataChanged(enriched)
                listener.onTimelineChanged(timeline, TIMELINE_CHANGE_REASON_SOURCE_UPDATE)
                listener.onAvailableCommandsChanged(commands)
            }
        }
    }
}
