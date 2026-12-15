package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MusaDatabase
import com.example.data.database.SongEntity
import com.example.data.downloads.DownloadManagerRepository
import com.example.data.local.LocalMusicScanner
import com.example.data.model.FmBandRegion
import com.example.data.model.FmHardwareAvailability
import com.example.data.model.FmRadioDiagnosticReport
import com.example.data.model.FmRadioUiState
import com.example.data.model.OnlineTrackResult
import com.example.data.model.RadioKind
import com.example.data.model.RadioStation
import com.example.data.model.Track
import com.example.data.model.TrackSourceType
import com.example.data.remote.OnlineMusicRepository
import com.example.data.repository.MusaRepository
import com.example.features.radio.RadioScreen
import com.example.service.radio.AndroidBroadcastRadioDriver
import com.example.service.radio.FmDriverEvent
import com.example.service.radio.FmRadioController
import com.example.service.radio.FmTunerDriver
import com.example.ui.components.TrackOptionsSheet
import com.example.ui.theme.MusaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IndependentLibrariesAndFmRadioTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MusaDatabase
    private lateinit var repo: MusaRepository
    private lateinit var tempDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MusaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "musa_lib_test").apply {
            deleteRecursively()
            mkdirs()
        }
        repo = MusaRepository(
            dao = db.musaDao(),
            localScanner = LocalMusicScanner(context),
            onlineRepo = OnlineMusicRepository(),
            downloadRepo = DownloadManagerRepository(context, db.musaDao())
        )
    }

    @After
    fun tearDown() {
        tempDir.deleteRecursively()
        db.close()
    }

    @Test
    fun `playing online track and online radio never contaminates LocalLibrary or OnlineLibrary`() = runTest {
        val localTrack = SongEntity(
            id = "local_10",
            uri = "content://media/external/audio/media/10",
            title = "Local Canción",
            artist = "Artista Local",
            album = "Disco Local",
            durationMs = 190_000L,
            sourceType = TrackSourceType.LOCAL.name,
            inLibrary = true
        )
        db.musaDao().upsertSong(localTrack)

        // Reproduce an online song transiently (without saving to OnlineLibrary)
        val onlineResult = OnlineTrackResult(
            id = "archive_99",
            title = "Tema Online CC",
            artist = "Archive Artist",
            album = "Netlabel",
            streamUrl = "https://archive.org/download/demo/song.mp3",
            artworkUrl = null,
            durationMs = 210_000L,
            sourceType = TrackSourceType.ARCHIVE_ORG,
            licenseName = "CC-BY",
            formatLabel = "MP3",
            isDownloadAllowed = true
        )
        val onlineTransientTrack = repo.onlineResultToTrack(onlineResult, inLibrary = false)
        repo.registerSongAndRecordPlay(onlineTransientTrack)
        repo.saveQueue(listOf(onlineTransientTrack))

        // Listen to & save an online radio station
        val radioResult = OnlineTrackResult(
            id = "radio_ar_1",
            title = "FM Nacional Test",
            artist = "Argentina",
            album = "Radio Online",
            streamUrl = "https://stream.example.org/radio.mp3",
            artworkUrl = null,
            durationMs = 0L,
            sourceType = TrackSourceType.RADIO_LIVE,
            licenseName = "Live",
            formatLabel = "MP3",
            isDownloadAllowed = false
        )
        val radioTrack = repo.onlineResultToTrack(radioResult, inLibrary = false)
        repo.registerSongAndRecordPlay(radioTrack)
        repo.saveQueue(listOf(radioTrack))
        repo.saveOnlineRadioStation(radioResult, favorite = true)

        // Verify LocalLibrary has ONLY the local song
        val localLib = repo.localLibrarySongs.first()
        assertEquals(listOf("local_10"), localLib.map { it.id })

        // Verify transient online track did NOT enter OnlineLibrary until explicitly saved
        assertTrue(repo.onlineLibrarySongs.first().isEmpty())

        // Verify Radio NEVER touched songs, allSongs, favorites, recentlyPlayed, mostPlayed, or recentlyAdded
        assertNull(db.musaDao().getSongById("radio_ar_1"))
        assertFalse(repo.allSongs.first().any { it.id == "radio_ar_1" })
        assertFalse(repo.recentlyPlayed.first().any { it.id == "radio_ar_1" })
        assertFalse(repo.mostPlayed.first().any { it.id == "radio_ar_1" })
        assertFalse(repo.recentlyAdded.first().any { it.id == "radio_ar_1" })
        assertEquals(listOf("radio_ar_1"), repo.onlineRadioStations.first().map { it.id })

        // Explicit save puts online song exclusively in OnlineLibrary, NOT LocalLibrary
        repo.saveToOnlineLibrary(onlineResult)
        assertEquals(listOf("archive_99"), repo.onlineLibrarySongs.first().map { it.id })
        assertEquals(listOf("local_10"), repo.localLibrarySongs.first().map { it.id })
    }

    @Test
    fun `removing local song hides it from LocalLibrary without deleting physical file or playlists and survives rescans`() = runTest {
        val physicalMp3 = File(tempDir, "cancion_fisica.mp3").apply {
            writeBytes(ByteArray(256) { 7 })
        }
        assertTrue(physicalMp3.exists())

        val localEntity = SongEntity(
            id = "local_77",
            uri = physicalMp3.toURI().toString(),
            title = "Cancion Guardada",
            artist = "Banda Real",
            album = "Disco Real",
            durationMs = 175_000L,
            sourceType = TrackSourceType.LOCAL.name,
            localPath = physicalMp3.absolutePath,
            inLibrary = true,
            isAvailable = true
        )
        db.musaDao().upsertSong(localEntity)

        val playlistId = repo.createPlaylist("Viaje")
        repo.addSongToPlaylist(playlistId, localEntity.toDomain())

        // Remove from MUSA library
        repo.removeSongFromLibrary(localEntity.toDomain())

        // Hidden from LocalLibrary
        assertTrue(repo.localLibrarySongs.first().isEmpty())
        // Physical MP3 file STILL exists on storage
        assertTrue(physicalMp3.exists())
        // Playlist STILL has the song intact and marked available
        val playlist = repo.playlists.first().single { it.id == playlistId }
        assertEquals(listOf("local_77"), playlist.tracks.map { it.id })
        assertTrue(playlist.tracks.first().isAvailable)

        // Subsequent rescan updates file metadata while preserving inLibrary = false
        db.musaDao().syncLocalAndDownloadedLibrary(
            activeSongs = listOf(localEntity.copy(title = "Cancion Guardada (Edit)")),
            missingSongIds = emptyList()
        )
        assertTrue(repo.localLibrarySongs.first().isEmpty())
        assertEquals("Cancion Guardada (Edit)", db.musaDao().getSongById("local_77")?.title)

        // Explicit restore brings it back to LocalLibrary
        repo.restoreSongToLibrary("local_77")
        assertEquals(listOf("local_77"), repo.localLibrarySongs.first().map { it.id })
    }

    @Test
    fun `room MIGRATION_2_3 preserves playlists and local songs while migrating leaked radios into radio_stations`() {
        val dbFile = File(tempDir, "migration_v2_test.db")
        val callback = object : SupportSQLiteOpenHelper.Callback(2) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS songs (
                        id TEXT NOT NULL PRIMARY KEY,
                        uri TEXT NOT NULL,
                        title TEXT NOT NULL,
                        artist TEXT NOT NULL,
                        album TEXT NOT NULL,
                        durationMs INTEGER NOT NULL,
                        artworkUri TEXT,
                        sourceType TEXT NOT NULL,
                        remoteUrl TEXT,
                        localPath TEXT,
                        isDownloaded INTEGER NOT NULL,
                        isFavorite INTEGER NOT NULL,
                        playCount INTEGER NOT NULL,
                        lastPlayedAt INTEGER NOT NULL,
                        dateAdded INTEGER NOT NULL,
                        fileSizeBytes INTEGER NOT NULL,
                        bitrateKbps INTEGER NOT NULL,
                        sampleRateHz INTEGER NOT NULL,
                        mimeType TEXT NOT NULL,
                        licenseName TEXT,
                        isAvailable INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlists (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        name TEXT NOT NULL,
                        coverUri TEXT,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS playlist_songs (
                        playlistId INTEGER NOT NULL,
                        songId TEXT NOT NULL,
                        sortOrder INTEGER NOT NULL,
                        PRIMARY KEY(playlistId, songId)
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        val sqlite = helper.writableDatabase
        sqlite.execSQL(
            """
            INSERT INTO songs VALUES (
                'local_1', 'content://local/1', 'Mi Tema', 'Artista', 'Album', 180000, NULL,
                'LOCAL', NULL, NULL, 0, 1, 5, 100, 100, 1024, 320, 44100, 'audio/mpeg', NULL, 1
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO songs VALUES (
                'radio_free', 'https://stream.radio/1', 'Radio Suelta', 'Pais', 'Radio Online', 0, NULL,
                'RADIO_LIVE', 'https://stream.radio/1', NULL, 0, 1, 3, 200, 200, 0, 0, 44100, 'MP3', 'Live', 1
            )
            """.trimIndent()
        )
        sqlite.execSQL(
            """
            INSERT INTO songs VALUES (
                'radio_in_pl', 'https://stream.radio/2', 'Radio En Playlist', 'Pais', 'Radio Online', 0, NULL,
                'RADIO_LIVE', 'https://stream.radio/2', NULL, 0, 0, 1, 200, 200, 0, 0, 44100, 'MP3', 'Live', 1
            )
            """.trimIndent()
        )
        sqlite.execSQL("INSERT INTO playlists (id, name, coverUri, createdAt, updatedAt) VALUES (1, 'Mi Mix', NULL, 1, 1)")
        sqlite.execSQL("INSERT INTO playlist_songs (playlistId, songId, sortOrder) VALUES (1, 'local_1', 0)")
        sqlite.execSQL("INSERT INTO playlist_songs (playlistId, songId, sortOrder) VALUES (1, 'radio_in_pl', 1)")

        MusaDatabase.MIGRATION_2_3.migrate(sqlite)

        // Verify local_1 kept inLibrary = 1
        sqlite.query("SELECT inLibrary FROM songs WHERE id = 'local_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        // Verify unreferenced radio_free deleted from songs
        sqlite.query("SELECT COUNT(*) FROM songs WHERE id = 'radio_free'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        // Verify playlist-referenced radio hidden with inLibrary = 0
        sqlite.query("SELECT inLibrary FROM songs WHERE id = 'radio_in_pl'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        // Verify both radios migrated into dedicated radio_stations table
        sqlite.query("SELECT id, kind FROM radio_stations ORDER BY id ASC").use { c ->
            assertEquals(2, c.count)
            assertTrue(c.moveToFirst())
            assertEquals("radio_free", c.getString(0))
            assertEquals("ONLINE", c.getString(1))
        }
        helper.close()
    }

    @Test
    fun `AndroidBroadcastRadioDriver honestly reports missing FM hardware without faking power on`() {
        val controller = FmRadioController(
            context = context,
            repository = repo,
            driver = AndroidBroadcastRadioDriver()
        )
        val initial = controller.uiState.value
        assertFalse(initial.diagnostic.canTuneHardware)
        assertFalse(initial.isPoweredOn)

        controller.togglePower()
        val afterToggle = controller.uiState.value
        assertFalse(afterToggle.isPoweredOn)
        assertNotNull(afterToggle.statusMessage)
    }

    @Test
    fun `FmRadioController tunes Argentina FM band, scans stations, and saves favorites solely to RadioLibrary`() = runTest {
        var driverCallback: ((FmDriverEvent) -> Unit)? = null
        var lastTunedFreq = 0
        var lastMuted = false

        val fakeDriver = object : FmTunerDriver {
            override fun probeHardware(context: Context): FmRadioDiagnosticReport = FmRadioDiagnosticReport(
                availability = FmHardwareAvailability.AVAILABLE_READY,
                hasBroadcastRadioFeature = true,
                hasRadioSystemService = true,
                hasBroadcastRadioPermission = true,
                detectedModulesCount = 1,
                supportedBandsSummary = "87.5–108.0 MHz (paso 100 kHz)",
                isWiredAntennaConnected = true,
                technicalDetail = "Hardware FM listo"
            )

            override fun openAndPowerOn(
                context: Context,
                region: FmBandRegion,
                initialFreqKhz: Int,
                onEvent: (FmDriverEvent) -> Unit
            ): Result<Unit> {
                driverCallback = onEvent
                lastTunedFreq = initialFreqKhz
                onEvent(FmDriverEvent.Tuned(frequencyKhz = initialFreqKhz, signalQualityPercent = 84, isStereo = true))
                return Result.success(Unit)
            }

            override fun tune(frequencyKhz: Int): Result<Unit> {
                lastTunedFreq = frequencyKhz
                driverCallback?.invoke(
                    FmDriverEvent.Tuned(frequencyKhz = frequencyKhz, stationName = "Rock & Pop", signalQualityPercent = 92, isStereo = true)
                )
                return Result.success(Unit)
            }

            override fun step(up: Boolean): Result<Unit> {
                lastTunedFreq += if (up) 100 else -100
                return Result.success(Unit)
            }

            override fun scan(up: Boolean): Result<Unit> {
                val found = RadioStation(
                    id = "fm_95900",
                    kind = RadioKind.FM,
                    name = "FM 95.9 Rock & Pop",
                    subtitle = "Buenos Aires • Estéreo",
                    frequencyKhz = 95_900,
                    formatLabel = "FM"
                )
                driverCallback?.invoke(FmDriverEvent.ScanStationFound(found))
                driverCallback?.invoke(FmDriverEvent.ScanFinished(stationsFound = 1))
                return Result.success(Unit)
            }

            override fun cancelScan(): Result<Unit> = Result.success(Unit)

            override fun setMuted(muted: Boolean): Result<Unit> {
                lastMuted = muted
                return Result.success(Unit)
            }

            override fun close() = Unit
        }

        val controller = FmRadioController(context, repo, fakeDriver)
        controller.togglePower()
        assertTrue(controller.uiState.value.isPoweredOn)

        controller.setBandRegion(FmBandRegion.ARGENTINA_200KHZ)
        controller.tuneFrequency(95_900)
        assertEquals(95_900, lastTunedFreq)
        assertEquals(95_900, controller.uiState.value.currentFrequencyKhz)

        controller.stepFrequency(up = true)
        assertEquals(96_100, controller.uiState.value.currentFrequencyKhz)

        controller.toggleMute()
        assertTrue(lastMuted)
        assertTrue(controller.uiState.value.isMuted)

        controller.toggleScan()
        assertFalse(controller.uiState.value.isScanning)
        assertEquals(1, controller.uiState.value.discoveredStations.size)

        // Save FM favorite -> persists into RadioLibrary ONLY, never songs
        repo.saveFmRadioStation(frequencyKhz = 95_900, name = "FM 95.9 Rock & Pop")
        val fmSaved = repo.fmRadioStations.first()
        assertEquals(listOf("fm_95900"), fmSaved.map { it.id })
        assertTrue(repo.localLibrarySongs.first().isEmpty())
        assertTrue(repo.onlineLibrarySongs.first().isEmpty())
    }

    @Test
    fun `TrackOptionsSheet exposes all 5 library actions and triggers safe removal`() {
        var removedTrack: Track? = null
        val sampleTrack = Track(
            id = "local_55",
            uri = "content://media/55",
            title = "Tema Propio",
            artist = "Banda Local",
            album = "Disco 1",
            durationMs = 180_000L,
            sourceType = TrackSourceType.LOCAL,
            inLibrary = true
        )

        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                TrackOptionsSheet(
                    track = sampleTrack,
                    playlists = emptyList(),
                    onDismiss = {},
                    onPlayTrack = {},
                    onToggleFavorite = {},
                    onAddToQueue = {},
                    onAddToPlaylist = { _, _ -> },
                    onCreatePlaylistWithTrack = { _, _ -> },
                    onRemoveFromLibrary = { removedTrack = it },
                    onOpenEqualizer = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sheet_option_play").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_option_favorite").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_option_playlist").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_option_queue").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_option_remove_from_library").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("No elimina el archivo del teléfono ni tus playlists").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("sheet_option_remove_from_library").performScrollTo().performClick()
        assertEquals("local_55", removedTrack?.id)
    }

    @Test
    fun `RadioScreen displays FM diagnostics tuner controls and switches to Radio Online tab`() {
        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                RadioScreen(
                    fmState = FmRadioUiState(
                        diagnostic = FmRadioDiagnosticReport(
                            availability = FmHardwareAvailability.PERMISSION_RESTRICTED,
                            hasBroadcastRadioFeature = true,
                            hasRadioSystemService = true,
                            hasBroadcastRadioPermission = false,
                            technicalDetail = "Android protege ACCESS_BROADCAST_RADIO."
                        ),
                        currentFrequencyKhz = 99_900
                    ),
                    fmFavoriteStations = emptyList(),
                    onlineStations = emptyList(),
                    onlineSearchResults = emptyList(),
                    isRadioLoading = false,
                    radioError = null,
                    onBack = {},
                    onRefreshFmDiagnostics = {},
                    onToggleFmPower = {},
                    onTuneFmFrequency = {},
                    onStepFmFrequency = {},
                    onToggleFmScan = {},
                    onToggleFmMute = {},
                    onSelectFmBand = {},
                    onSaveFmFavorite = {},
                    onPlaySavedStation = {},
                    onToggleStationFavorite = {},
                    onDeleteSavedStation = {},
                    onSearchOnlineRadios = {},
                    onPlayOnlineRadioResult = {},
                    onSaveOnlineRadioResult = {},
                    onAddCustomOnlineRadio = { _, _, _ -> }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fm_diagnostic_card").assertIsDisplayed()
        composeRule.onNodeWithTag("fm_frequency_text").assertIsDisplayed()
        composeRule.onNodeWithText("99.9 MHz (Apagada)").assertIsDisplayed()
        composeRule.onNodeWithText("AR 100 kHz").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("AR 200 kHz").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("radio_tab_online").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("radio_online_search_input").assertIsDisplayed()
    }
}
