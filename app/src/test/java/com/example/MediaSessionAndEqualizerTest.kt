package com.example

import android.content.Context
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.test.core.app.ApplicationProvider
import com.example.core.prefs.UserPreferences
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.model.EqualizerPresets
import com.example.data.model.EqualizerUiState
import com.example.data.model.PlaybackUiState
import com.example.data.model.Track
import com.example.data.model.TrackSourceType
import com.example.features.equalizer.EqualizerScreen
import com.example.features.player.FullPlayerScreen
import com.example.service.MusaAudioEffectsManager
import com.example.service.MusaEqualizerAudioProcessor
import com.example.service.MusaSessionPlayer
import com.example.service.MusaSpectrumBufferSink
import com.example.service.PlaybackController
import com.example.ui.theme.MusaTheme
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaSessionAndEqualizerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun generateSinePcm16Stereo(
        freqHz: Double,
        sampleRateHz: Int = 44100,
        frames: Int = 4410,
        amplitude: Double = 0.25
    ): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * freqHz * i / sampleRateHz) * amplitude * 32767.0)
                .roundToInt()
                .coerceIn(-32768, 32767)
                .toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        return buf
    }

    private fun measureTailRms(buffer: ByteBuffer, skipFrames: Int = 1000): Double {
        val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        val totalFrames = dup.remaining() / 4
        val start = skipFrames.coerceAtMost((totalFrames / 2).coerceAtLeast(0))
        var sumSq = 0.0
        var count = 0
        for (f in start until totalFrames) {
            val left = dup.getShort(dup.position() + f * 4) / 32768.0
            sumSq += left * left
            count++
        }
        return sqrt(sumSq / count.coerceAtLeast(1))
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `equalizer audio processor actually modifies PCM amplitude across presets and bypasses cleanly`() {
        val processor = MusaEqualizerAudioProcessor()
        val format = AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        val rawInput = generateSinePcm16Stereo(freqHz = 62.0, frames = 8820, amplitude = 0.22)
        val rawRms = measureTailRms(rawInput)

        // 1. Disabled -> bit-identical bypass
        processor.updateSettings(enabled = false, gainsDb = EqualizerPresets.findById("bass_boost")!!.gainsDb)
        processor.queueInput(rawInput.duplicate())
        val bypassOut = processor.getOutput()
        val bypassRms = measureTailRms(bypassOut)
        assertEquals(rawRms, bypassRms, 0.002)

        // 2. Bass Boost (+6.5 dB at 62 Hz) -> real measurable PCM amplification
        processor.updateSettings(enabled = true, gainsDb = EqualizerPresets.findById("bass_boost")!!.gainsDb)
        processor.queueInput(rawInput.duplicate())
        val boostedOut = processor.getOutput()
        val boostedRms = measureTailRms(boostedOut, skipFrames = 2500)
        assertTrue(
            "Expected Bass Boost to amplify 62 Hz PCM signal (raw=$rawRms, boosted=$boostedRms)",
            boostedRms > rawRms * 1.55
        )
        assertTrue(processor.isPcmFlowActive)

        // 3. Cut (-12 dB at 62 Hz) -> real measurable PCM attenuation
        val cutGains = List(10) { idx -> if (idx == 1) -12f else 0f }
        processor.updateSettings(enabled = true, gainsDb = cutGains)
        processor.queueInput(rawInput.duplicate())
        val cutOut = processor.getOutput()
        val cutRms = measureTailRms(cutOut, skipFrames = 2500)
        assertTrue(
            "Expected -12 dB cut to attenuate 62 Hz PCM signal (raw=$rawRms, cut=$cutRms)",
            cutRms < rawRms * 0.45
        )
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `spectrum sink FFT detects real frequency energy and resets cleanly on pause`() {
        val sink = MusaSpectrumBufferSink()
        sink.flush(sampleRateHz = 44100, channelCount = 2, encoding = C.ENCODING_PCM_16BIT)

        val sine1k = generateSinePcm16Stereo(freqHz = 1000.0, frames = 2048, amplitude = 0.6)
        sink.handleBuffer(sine1k)

        val bars = sink.equalizerSpectrumBars.value
        assertEquals(10, bars.size)
        assertTrue(sink.isPcmActive.value)
        // Band 5 = 1 kHz; bands 0 (31 Hz) and 9 (16 kHz) should be much smaller
        assertTrue(
            "Expected 1 kHz band (${bars[5]}) > 31 Hz (${bars[0]}) and 16 kHz (${bars[9]})",
            bars[5] > bars[0] * 1.8f && bars[5] > bars[9] * 1.8f
        )

        sink.resetIdle()
        assertFalse(sink.isPcmActive.value)
        assertTrue(sink.equalizerSpectrumBars.value.all { it <= 0.10f })
    }

    @Test
    fun `equalizer settings persist across DataStore repository reads`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo1 = UserPreferencesRepository(context)
        val customGains = listOf(4.5f, 3.0f, 1.5f, 0f, -1.5f, 2.0f, 3.5f, 4.0f, 2.5f, 1.0f)

        repo1.setEqualizerConfig(
            enabled = true,
            presetId = EqualizerPresets.PRESET_CUSTOM,
            bandLevelsDb = customGains,
            customBandLevelsDb = customGains,
            hasCustomSaved = true
        )

        val repo2 = UserPreferencesRepository(context)
        val loaded = repo2.preferencesFlow.first()
        assertTrue(loaded.equalizerEnabled)
        assertEquals(EqualizerPresets.PRESET_CUSTOM, loaded.equalizerPresetId)
        assertTrue(loaded.hasCustomEqualizerSaved)
        customGains.forEachIndexed { idx, expected ->
            assertEquals(expected, loaded.equalizerBandLevelsDb[idx], 0.05f)
            assertEquals(expected, loaded.customEqualizerBandLevelsDb[idx], 0.05f)
        }
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `mediaSession exposes metadata duration, PLAY_PAUSE, SEEK action, position updates, pause and seekTo`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakePlayer = FakeControllablePlayer()
        val sessionPlayer = MusaSessionPlayer(fakePlayer)
        val session = MediaSession.Builder(context, sessionPlayer)
            .setId("test_session_${UUID.randomUUID()}")
            .build()

        var controller: MediaController? = null
        try {
            val future = MediaController.Builder(context, session.token).buildAsync()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            controller = future.get()
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            // Verify listener events dispatched to MediaSession when STATE_READY resolves duration
            var metadataUpdates = 0
            var discontinuityUpdates = 0
            sessionPlayer.addListener(object : Player.Listener {
                override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                    if ((mediaMetadata.durationMs ?: 0L) > 0L) metadataUpdates++
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int
                ) {
                    discontinuityUpdates++
                }
            })

            // 1. Online stream initially starts buffering with TIME_UNSET duration
            fakePlayer.loadTrack(
                id = "archive_test_1",
                title = "Archive Symphony",
                artist = "Creative Commons",
                durationMs = C.TIME_UNSET,
                playbackState = Player.STATE_BUFFERING,
                playWhenReady = true
            )
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            // 2. Transitions to STATE_READY with resolved stream duration (210_000 ms)
            fakePlayer.resolveReadyDuration(durationMs = 210_000L, positionMs = 12_000L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertTrue("Expected MediaSession metadata duration dispatch", metadataUpdates > 0)
            assertEquals(210_000L, sessionPlayer.duration)
            assertEquals(210_000L, sessionPlayer.contentDuration)
            assertEquals(210_000L, sessionPlayer.mediaMetadata.durationMs)
            assertTrue(sessionPlayer.isCurrentMediaItemSeekable)
            assertTrue(sessionPlayer.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))

            val timelineWindow = sessionPlayer.currentTimeline.getWindow(0, Timeline.Window())
            assertEquals(210_000_000L, timelineWindow.durationUs)
            assertTrue(timelineWindow.isSeekable)

            assertEquals(210_000L, controller.duration)
            assertTrue(controller.isPlaying)
            assertTrue(controller.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
            assertEquals(12_000L, controller.currentPosition)
            assertEquals(1.0f, controller.playbackParameters.speed, 0.01f)

            // 3. Periodic sync advances position during playback
            fakePlayer.advancePosition(15_400L)
            sessionPlayer.notifyPositionSyncTick()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertTrue(discontinuityUpdates > 0)
            assertEquals(15_400L, controller.currentPosition)

            // 4. Seek from MediaController moves playback position
            controller.seekTo(95_000L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals(95_000L, fakePlayer.currentPositionMs)
            assertEquals(95_000L, controller.currentPosition)

            // 5. Pausing preserves position & duration, updates playing state to false
            controller.pause()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertFalse(controller.isPlaying)
            assertEquals(95_000L, controller.currentPosition)
            assertEquals(210_000L, controller.duration)

            // 6. Resuming continues from prior position (95_000 ms)
            controller.play()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertTrue(controller.isPlaying)
            assertEquals(95_000L, controller.currentPosition)
        } finally {
            controller?.release()
            session.release()
        }
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `real ExoPlayer local MP3 exposes platform MediaMetadata duration and PlaybackState seek bar actions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val mp3File = java.io.File(context.cacheDir, "diag_local_test.mp3")
        // Synthesize 150 valid MPEG-1 Layer III frames (128 kbps, 44100 Hz, 417 bytes/frame -> ~3918 ms)
        java.io.FileOutputStream(mp3File).use { fos ->
            val frame = ByteArray(417)
            frame[0] = 0xFF.toByte()
            frame[1] = 0xFB.toByte()
            frame[2] = 0x90.toByte()
            frame[3] = 0x00.toByte()
            repeat(150) { fos.write(frame) }
        }

        val extractorsFactory = androidx.media3.extractor.DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
        val exoPlayer = androidx.media3.exoplayer.ExoPlayer.Builder(context)
            .setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(context, extractorsFactory))
            .build()
        val sessionPlayer = MusaSessionPlayer(exoPlayer)
        val session = MediaSession.Builder(context, sessionPlayer)
            .setId("real_local_mp3_${UUID.randomUUID()}")
            .build()
        val notificationProvider = androidx.media3.session.DefaultMediaNotificationProvider.Builder(context)
            .setChannelId("musa_playback_channel")
            .setNotificationId(1001)
            .build()

        try {
            val trackItem = MediaItem.Builder()
                .setMediaId("local_diag_1")
                .setUri(android.net.Uri.fromFile(mp3File))
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle("Local MP3 Test")
                        .setArtist("Local Artist")
                        .setAlbumTitle("Local Album")
                        .setIsPlayable(true)
                        // Intentionally omit durationMs to test ExoPlayer-resolved duration as well!
                        .build()
                )
                .build()

            exoPlayer.setMediaItems(listOf(trackItem), 0, 0L)
            exoPlayer.prepare()
            exoPlayer.play()

            // Pump looper + short waits until ExoPlayer reaches STATE_READY or timeout
            val deadline = System.currentTimeMillis() + 5000L
            while (exoPlayer.playbackState != Player.STATE_READY && System.currentTimeMillis() < deadline) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(25))
                Thread.sleep(15)
            }
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))

            val media3Future = MediaController.Builder(context, session.token).buildAsync()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
            val media3Controller = media3Future.get()
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))

            try {
                assertEquals(Player.STATE_READY, exoPlayer.playbackState)
                assertTrue("Expected resolved ExoPlayer/SessionPlayer duration > 0, got ${sessionPlayer.duration}", sessionPlayer.duration > 2000L)
                assertTrue("Expected Media3 MediaController duration > 0, got ${media3Controller.duration}", media3Controller.duration > 2000L)
                assertTrue(
                    "Expected Media3 MediaController metadata.durationMs > 0, got ${media3Controller.mediaMetadata.durationMs}",
                    (media3Controller.mediaMetadata.durationMs ?: 0L) > 2000L
                )
                assertTrue("Expected COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM", media3Controller.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM))
                assertTrue("Expected isCurrentMediaItemSeekable=true", media3Controller.isCurrentMediaItemSeekable)
                assertEquals("Local MP3 Test", media3Controller.mediaMetadata.title?.toString())
                assertTrue("Expected isPlaying=true", media3Controller.isPlaying)
                assertEquals(1.0f, media3Controller.playbackParameters.speed, 0.01f)

                // Verify notification builds cleanly with MediaStyle
                val actionFactory = object : androidx.media3.session.MediaNotification.ActionFactory {
                    override fun createMediaAction(
                        mediaSession: MediaSession,
                        icon: androidx.core.graphics.drawable.IconCompat,
                        title: CharSequence,
                        command: Int
                    ) = androidx.core.app.NotificationCompat.Action(0, title, null)

                    override fun createCustomAction(
                        mediaSession: MediaSession,
                        icon: androidx.core.graphics.drawable.IconCompat,
                        title: CharSequence,
                        customAction: String,
                        extras: android.os.Bundle
                    ) = androidx.core.app.NotificationCompat.Action(0, title, null)

                    override fun createCustomActionFromCustomCommandButton(
                        mediaSession: MediaSession,
                        customCommandButton: androidx.media3.session.CommandButton
                    ) = androidx.core.app.NotificationCompat.Action(0, customCommandButton.displayName, null)

                    override fun createMediaActionPendingIntent(
                        mediaSession: MediaSession,
                        command: Long
                    ): android.app.PendingIntent {
                        return android.app.PendingIntent.getActivity(
                            context,
                            0,
                            android.content.Intent(),
                            android.app.PendingIntent.FLAG_IMMUTABLE
                        )
                    }
                }
                val mediaNotification = notificationProvider.createNotification(
                    session,
                    com.google.common.collect.ImmutableList.of(),
                    actionFactory
                ) {}
                assertNotNull(mediaNotification.notification)

                // Verify seekTo via MediaController
                media3Controller.seekTo(1500L)
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                assertTrue("Expected position after seekTo >= 1000ms, got ${exoPlayer.currentPosition}", exoPlayer.currentPosition >= 1000L)

                // Verify pause & resume via MediaController
                media3Controller.pause()
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                assertFalse(exoPlayer.isPlaying)
                assertFalse(media3Controller.isPlaying)

                media3Controller.play()
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
                assertTrue(exoPlayer.isPlaying)
                assertTrue(media3Controller.isPlaying)
            } finally {
                media3Controller.release()
            }
        } finally {
            exoPlayer.release()
            session.release()
            mp3File.delete()
        }
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `equalizerScreen displays 10 bands, 10 presets, visualizer, reset and save custom actions`() {
        var toggled: Boolean? = null
        var selectedPreset: String? = null
        var resetClicked = false
        var saveClicked = false

        val sampleTrack = Track(
            id = "local_1",
            uri = "content://media/external/audio/media/1",
            title = "Midnight Echo",
            artist = "Matías",
            album = "Sessions",
            durationMs = 180_000L,
            sourceType = TrackSourceType.LOCAL
        )
        val processor = MusaEqualizerAudioProcessor()
        val sink = MusaSpectrumBufferSink()
        val effectsManager = MusaAudioEffectsManager(processor, sink)
        effectsManager.applyPreferences(
            UserPreferences(
                equalizerEnabled = true,
                equalizerPresetId = "rock",
                equalizerBandLevelsDb = EqualizerPresets.findById("rock")!!.gainsDb
            )
        )

        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                EqualizerScreen(
                    equalizerState = effectsManager.state.value,
                    preferences = UserPreferences(
                        equalizerEnabled = true,
                        equalizerPresetId = "rock",
                        equalizerBandLevelsDb = EqualizerPresets.findById("rock")!!.gainsDb,
                        animationsEnabled = false
                    ),
                    currentTrack = sampleTrack,
                    isPlaying = true,
                    spectrumBars = List(10) { 0.5f },
                    onBack = {},
                    onToggleEnabled = { toggled = it },
                    onSelectPreset = { selectedPreset = it },
                    onBandGainChange = { _, _ -> },
                    onSaveCustom = { saveClicked = true },
                    onReset = { resetClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("eq_master_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("eq_spectrum_visualizer").assertIsDisplayed()
        composeRule.onNodeWithTag("eq_preset_bass_boost").performScrollTo().assertIsDisplayed().performClick()
        for (i in 0 until 10) {
            composeRule.onNodeWithTag("eq_band_slider_$i").performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithTag("eq_reset_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("eq_save_custom_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("eq_master_switch").performScrollTo().performClick()

        assertEquals("bass_boost", selectedPreset)
        assertTrue(resetClicked)
        assertTrue(saveClicked)
        assertEquals(false, toggled)
    }

    @Test
    fun `extractRealLiveStreamMetadata never invents placeholder metadata and emits only genuine stream tags`() {
        val radioTrack = Track(
            id = "radio_station_icy",
            uri = "https://stream.example.org/live.mp3",
            remoteUrl = "https://stream.example.org/live.mp3",
            title = "Estación Horizonte",
            artist = "Argentina · Pop",
            album = "Radio Online",
            durationMs = 0L,
            sourceType = TrackSourceType.RADIO_LIVE
        )
        val localTrack = radioTrack.copy(
            id = "local_song",
            sourceType = TrackSourceType.LOCAL,
            durationMs = 180_000L
        )

        val realIcy = MediaMetadata.Builder()
            .setTitle("Clocks")
            .setArtist("Coldplay")
            .build()
        val stationEcho = MediaMetadata.Builder()
            .setTitle("Estación Horizonte")
            .setArtist("Radio Online")
            .build()
        val unknownTag = MediaMetadata.Builder()
            .setTitle("unknown")
            .setArtist("null")
            .build()

        // Non-live track never returns live ICY overlay
        assertEquals(null, PlaybackController.extractRealLiveStreamMetadata(localTrack, realIcy))
        // Echoed station title/artist or placeholder tags -> null (no fabricated metadata)
        assertEquals(null, PlaybackController.extractRealLiveStreamMetadata(radioTrack, stationEcho))
        assertEquals(null, PlaybackController.extractRealLiveStreamMetadata(radioTrack, unknownTag))
        // Genuine ICY metadata -> formatted "Artist - Title"
        assertEquals("Coldplay - Clocks", PlaybackController.extractRealLiveStreamMetadata(radioTrack, realIcy))
    }

    @Test
    fun `fullPlayerScreen displays CONECTANDO, EN VIVO, and conditional real ICY metadata`() {
        val radioTrack = Track(
            id = "radio_ui_1",
            uri = "https://stream.example.org/jazz.mp3",
            remoteUrl = "https://stream.example.org/jazz.mp3",
            title = "Jazz Club 24",
            artist = "Francia · Jazz",
            album = "Radio Online",
            durationMs = 0L,
            sourceType = TrackSourceType.RADIO_LIVE
        )

        val uiState = androidx.compose.runtime.mutableStateOf(
            PlaybackUiState(
                currentTrack = radioTrack,
                isPlaying = false,
                isBuffering = true,
                durationMs = 0L,
                positionMs = 0L,
                liveStreamMetadata = null
            )
        )

        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                FullPlayerScreen(
                    playbackState = uiState.value,
                    animationsEnabled = false,
                    onCollapse = {},
                    onOpenTrackOptions = {},
                    onOpenQueueSheet = {},
                    onTogglePlayPause = {},
                    onSkipNext = {},
                    onSkipPrevious = {},
                    onSeekFraction = {},
                    onToggleShuffle = {},
                    onCycleRepeatMode = {},
                    onOpenEqualizer = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("0:00 ~ CONECTANDO...").assertIsDisplayed()
        composeRule.onNodeWithTag("player_live_icy_metadata").assertDoesNotExist()

        uiState.value = uiState.value.copy(
            isBuffering = false,
            isPlaying = true,
            liveStreamMetadata = "Miles Davis - So What"
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithText("0:00 ~ EN VIVO").assertIsDisplayed()
        composeRule.onNodeWithTag("player_live_icy_metadata").assertIsDisplayed()
        composeRule.onNodeWithText("Sonando: Miles Davis - So What").assertIsDisplayed()
    }

    @OptIn(UnstableApi::class)
    private class FakeControllablePlayer : SimpleBasePlayer(Looper.getMainLooper()) {
        private var trackId: String = "init"
        private var trackTitle: String = "Init"
        private var trackArtist: String = "Artist"
        private var durationMs: Long = C.TIME_UNSET
        var currentPositionMs: Long = 0L
            private set
        private var playbackState: Int = STATE_IDLE
        private var playWhenReady: Boolean = false

        fun loadTrack(
            id: String,
            title: String,
            artist: String,
            durationMs: Long,
            playbackState: Int,
            playWhenReady: Boolean
        ) {
            this.trackId = id
            this.trackTitle = title
            this.trackArtist = artist
            this.durationMs = durationMs
            this.currentPositionMs = 0L
            this.playbackState = playbackState
            this.playWhenReady = playWhenReady
            invalidateState()
        }

        fun resolveReadyDuration(durationMs: Long, positionMs: Long) {
            this.durationMs = durationMs
            this.currentPositionMs = positionMs
            this.playbackState = STATE_READY
            invalidateState()
        }

        fun advancePosition(positionMs: Long) {
            this.currentPositionMs = positionMs
            invalidateState()
        }

        override fun getState(): State {
            val metadata = MediaMetadata.Builder()
                .setTitle(trackTitle)
                .setArtist(trackArtist)
                .setIsPlayable(true)
                .build()
            val item = MediaItem.Builder()
                .setMediaId(trackId)
                .setUri("https://archive.org/download/test/audio.mp3")
                .setMediaMetadata(metadata)
                .build()
            val itemData = MediaItemData.Builder(trackId)
                .setMediaItem(item)
                .setMediaMetadata(metadata)
                .setDurationUs(if (durationMs > 0L) durationMs * 1000L else C.TIME_UNSET)
                .setIsSeekable(durationMs > 0L)
                .build()

            val commands = Player.Commands.Builder()
                .addAll(
                    COMMAND_PLAY_PAUSE,
                    COMMAND_PREPARE,
                    COMMAND_STOP,
                    COMMAND_GET_CURRENT_MEDIA_ITEM,
                    COMMAND_GET_TIMELINE,
                    COMMAND_GET_METADATA
                )
                .apply {
                    if (durationMs > 0L) {
                        add(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)
                    }
                }
                .build()

            return State.Builder()
                .setAvailableCommands(commands)
                .setPlayWhenReady(playWhenReady, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
                .setPlaybackState(playbackState)
                .setPlaylist(listOf(itemData))
                .setCurrentMediaItemIndex(0)
                .setContentPositionMs(currentPositionMs)
                .build()
        }

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            this.playWhenReady = playWhenReady
            invalidateState()
            return Futures.immediateVoidFuture()
        }

        override fun handleSeek(
            mediaItemIndex: Int,
            positionMs: Long,
            seekCommand: Int
        ): ListenableFuture<*> {
            this.currentPositionMs = if (durationMs > 0L) {
                positionMs.coerceIn(0L, durationMs)
            } else {
                positionMs.coerceAtLeast(0L)
            }
            invalidateState()
            return Futures.immediateVoidFuture()
        }
    }
}
