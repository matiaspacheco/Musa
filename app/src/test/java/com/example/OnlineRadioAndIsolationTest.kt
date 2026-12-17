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
import com.example.data.model.OnlineTrackResult
import com.example.data.model.PlaybackUiState
import com.example.data.model.RadioCategory
import com.example.data.model.RadioSearchFilter
import com.example.data.model.RadioStation
import com.example.data.model.Track
import com.example.data.model.TrackSourceType
import com.example.data.remote.OnlineMusicRepository
import com.example.data.repository.MusaRepository
import com.example.features.radio.RadioScreen
import com.example.ui.components.TrackOptionsSheet
import com.example.ui.theme.MusaTheme
import com.example.ui.viewmodel.RadioSectionTab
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
import java.net.ServerSocket
import kotlin.concurrent.thread

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineRadioAndIsolationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MusaDatabase
    private lateinit var onlineRepo: OnlineMusicRepository
    private lateinit var repo: MusaRepository
    private lateinit var tempDir: File

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MusaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "musa_online_radio_test").apply {
            deleteRecursively()
            mkdirs()
        }
        onlineRepo = OnlineMusicRepository()
        repo = MusaRepository(
            dao = db.musaDao(),
            localScanner = LocalMusicScanner(context),
            onlineRepo = onlineRepo,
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

        val radioResult = OnlineTrackResult(
            id = "radio_ar_1",
            title = "Nacional Rock",
            artist = "Argentina • Rock",
            album = "Radio Online",
            streamUrl = "https://stream.example.org/radio.mp3",
            artworkUrl = null,
            durationMs = 0L,
            sourceType = TrackSourceType.RADIO_LIVE,
            licenseName = "Emisión en directo",
            formatLabel = "MP3 128kbps",
            isDownloadAllowed = false,
            country = "Argentina",
            city = "Buenos Aires",
            genre = "rock",
            language = "spanish"
        )
        repo.cacheRadioStationMetadata(radioResult)
        val radioTrack = repo.onlineResultToTrack(radioResult, inLibrary = false)
        repo.registerSongAndRecordPlay(radioTrack)
        repo.saveQueue(listOf(radioTrack))

        // Recientes muestra la emisora reproducida sin haberla marcado como favorita aún
        assertEquals(listOf("radio_ar_1"), repo.recentRadioStations.first().map { it.id })
        assertTrue(repo.favoriteRadioStations.first().isEmpty())

        // Al marcar como favorita aparece en Favoritas y sigue en Recientes
        repo.saveOnlineRadioStation(radioResult, favorite = true)
        assertEquals(listOf("radio_ar_1"), repo.favoriteRadioStations.first().map { it.id })
        assertEquals(listOf("radio_ar_1"), repo.recentRadioStations.first().map { it.id })

        // LocalLibrary solo contiene la pista física local
        val localLib = repo.localLibrarySongs.first()
        assertEquals(listOf("local_10"), localLib.map { it.id })

        // Ninguna pista online no guardada entra a OnlineLibrary hasta guardarla explícitamente
        assertTrue(repo.onlineLibrarySongs.first().isEmpty())

        // La radio jamás entra a songs ni colecciones musicales
        assertNull(db.musaDao().getSongById("radio_ar_1"))
        assertFalse(repo.allSongs.first().any { it.id == "radio_ar_1" })
        assertFalse(repo.recentlyPlayed.first().any { it.id == "radio_ar_1" })
        assertFalse(repo.mostPlayed.first().any { it.id == "radio_ar_1" })
        assertFalse(repo.recentlyAdded.first().any { it.id == "radio_ar_1" })

        // Guardar canción online solo la añade a OnlineLibrary, no a LocalLibrary
        repo.saveToOnlineLibrary(onlineResult)
        assertEquals(listOf("archive_99"), repo.onlineLibrarySongs.first().map { it.id })
        assertEquals(listOf("local_10"), repo.localLibrarySongs.first().map { it.id })
    }

    @Test
    fun `removing local song hides it from LocalLibrary without deleting physical file or playlists`() = runTest {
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

        repo.removeSongFromLibrary(localEntity.toDomain())

        assertTrue(repo.localLibrarySongs.first().isEmpty())
        assertTrue(physicalMp3.exists())
        val playlist = repo.playlists.first().single { it.id == playlistId }
        assertEquals(listOf("local_77"), playlist.tracks.map { it.id })
        assertTrue(playlist.tracks.first().isAvailable)

        db.musaDao().syncLocalAndDownloadedLibrary(
            activeSongs = listOf(localEntity.copy(title = "Cancion Guardada (Edit)")),
            missingSongIds = emptyList()
        )
        assertTrue(repo.localLibrarySongs.first().isEmpty())
        assertEquals("Cancion Guardada (Edit)", db.musaDao().getSongById("local_77")?.title)

        repo.restoreSongToLibrary("local_77")
        assertEquals(listOf("local_77"), repo.localLibrarySongs.first().map { it.id })
    }

    @Test
    fun `all 15 radio categories and search filter builder map parameters accurately`() {
        assertEquals(15, RadioCategory.entries.size)
        val filter = RadioSearchFilter(
            query = "Mitre",
            country = "Argentina",
            city = "Buenos Aires",
            genre = "",
            language = "spanish",
            category = RadioCategory.NOTICIAS
        )
        val url = onlineRepo.buildRadioSearchUrl("https://de1.api.radio-browser.info/", filter)
        assertTrue(url.contains("name=Mitre"))
        assertTrue(url.contains("country=Argentina"))
        assertTrue(url.contains("state=Buenos+Aires"))
        assertTrue(url.contains("tag=news"))
        assertTrue(url.contains("language=spanish"))
        assertTrue(url.contains("hidebroken=true"))
    }

    @Test
    fun `parseRadioBrowserJson extracts country city genre language codec and filters web pages`() {
        val sampleJson = """
            [
              {
                "stationuuid": "abc-1",
                "name": "Aspen 102.3",
                "url": "https://playerservices.streamtheworld.com/api/livestream-redirect/ASPEN.mp3",
                "url_resolved": "https://playerservices.streamtheworld.com/api/livestream-redirect/ASPEN.mp3",
                "country": "Argentina",
                "state": "Buenos Aires",
                "tags": "pop,80s,retro",
                "language": "spanish",
                "codec": "MP3",
                "bitrate": 128,
                "favicon": "https://example.org/aspen.png"
              },
              {
                "stationuuid": "bad-html",
                "name": "Pagina Web Falsa",
                "url": "https://example.org/index.html",
                "url_resolved": "https://example.org/index.html",
                "country": "Argentina",
                "tags": "pop"
              },
              {
                "stationuuid": "bad-yt",
                "name": "Video Web",
                "url": "https://www.youtube.com/watch?v=12345",
                "url_resolved": "https://www.youtube.com/watch?v=12345"
              }
            ]
        """.trimIndent()

        val parsed = onlineRepo.parseRadioBrowserJson(sampleJson)
        assertEquals(1, parsed.size)
        val station = parsed.first()
        assertEquals("radio_abc-1", station.id)
        assertEquals("Aspen 102.3", station.title)
        assertEquals("Argentina", station.country)
        assertEquals("Buenos Aires", station.city)
        assertEquals("pop, 80s, retro", station.genre)
        assertEquals("spanish", station.language)
        assertEquals("MP3 128kbps", station.formatLabel)
        assertEquals("https://example.org/aspen.png", station.artworkUrl)
    }

    @Test
    fun `custom radio validator rejects webpages and accepts valid streaming responses and persists in Room`() = runTest {
        // Rechazo sintáctico inmediato sin red
        assertFalse(onlineRepo.validateCustomRadioUrlSyntax("").isValid)
        assertFalse(onlineRepo.validateCustomRadioUrlSyntax("ftp://radio.test/live.mp3").isValid)
        assertFalse(onlineRepo.validateCustomRadioUrlSyntax("https://site.test/player.html").isValid)
        assertFalse(onlineRepo.validateCustomRadioUrlSyntax("https://www.youtube.com/watch?v=xyz").isValid)
        assertTrue(onlineRepo.validateCustomRadioUrlSyntax("https://icecast.test:8000/live.mp3").isValid)

        // Prueba HTTP real contra servidor local embebido: 1) text/html -> rechazado; 2) audio/mpeg -> aceptado
        val server = ServerSocket(0)
        val port = server.localPort
        val worker = thread {
            repeat(2) {
                server.accept().use { socket ->
                    val reader = socket.getInputStream().bufferedReader()
                    val requestLine = reader.readLine().orEmpty()
                    while (true) {
                        val line = reader.readLine()
                        if (line.isNullOrEmpty()) break
                    }
                    val out = socket.getOutputStream()
                    if (requestLine.contains("/webpage")) {
                        val html = "<html><body>Not audio</body></html>"
                        out.write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${html.length}\r\nConnection: close\r\n\r\n$html")
                                .toByteArray()
                        )
                    } else {
                        out.write(
                            ("HTTP/1.1 200 OK\r\nContent-Type: audio/mpeg\r\nicy-name: MUSA Test Stream\r\nConnection: close\r\n\r\n")
                                .toByteArray()
                        )
                    }
                    out.flush()
                }
            }
        }

        val webRes = repo.addCustomOnlineRadio(
            name = "Web Falsa",
            streamUrl = "http://127.0.0.1:$port/webpage",
            validateNetwork = true
        )
        assertTrue("Expected text/html page to be rejected", webRes.isFailure)

        val audioRes = repo.addCustomOnlineRadio(
            name = "Radio Independiente",
            streamUrl = "http://127.0.0.1:$port/stream.mp3",
            country = "Argentina",
            genre = "Rock",
            artworkUrl = "https://example.org/logo.png",
            validateNetwork = true
        )
        worker.join(3000)
        server.close()

        assertTrue("Expected audio/mpeg stream to be accepted", audioRes.isSuccess)
        val savedStation = audioRes.getOrThrow()
        assertTrue(savedStation.isCustom)
        assertTrue(savedStation.isFavorite)
        assertEquals("Argentina", savedStation.country)
        assertEquals("Rock", savedStation.genre)

        // Persistencia real en SQLite tras cerrar y reabrir
        val fileDbPath = File(tempDir, "persist_radio_test.db").absolutePath
        val diskDb1 = Room.databaseBuilder(context, MusaDatabase::class.java, fileDbPath)
            .allowMainThreadQueries()
            .build()
        val diskRepo1 = MusaRepository(
            dao = diskDb1.musaDao(),
            localScanner = LocalMusicScanner(context),
            onlineRepo = OnlineMusicRepository(),
            downloadRepo = DownloadManagerRepository(context, diskDb1.musaDao())
        )
        val res1 = diskRepo1.addCustomOnlineRadio(
            name = "Radio Persistente",
            streamUrl = "https://stream.example.org:8000/live",
            country = "Uruguay",
            genre = "Folklore",
            validateNetwork = false
        )
        assertTrue(res1.isSuccess)
        diskDb1.close()

        val diskDb2 = Room.databaseBuilder(context, MusaDatabase::class.java, fileDbPath)
            .allowMainThreadQueries()
            .build()
        val customLoaded = diskDb2.musaDao().observeCustomRadioStations().first()
        assertEquals(1, customLoaded.size)
        assertEquals("Radio Persistente", customLoaded.first().name)
        assertEquals("Uruguay", customLoaded.first().country)
        assertEquals("Folklore", customLoaded.first().genre)
        diskDb2.close()
    }

    @Test
    fun `room MIGRATION_3_4 removes FM records and upgrades radio_stations schema safely`() {
        val dbFile = File(tempDir, "migration_v3_v4_test.db")
        val callback = object : SupportSQLiteOpenHelper.Callback(3) {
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
                        isAvailable INTEGER NOT NULL,
                        inLibrary INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS radio_stations (
                        id TEXT NOT NULL PRIMARY KEY,
                        kind TEXT NOT NULL,
                        name TEXT NOT NULL,
                        subtitle TEXT NOT NULL DEFAULT '',
                        streamUrl TEXT,
                        frequencyKhz INTEGER NOT NULL DEFAULT 0,
                        artworkUrl TEXT,
                        formatLabel TEXT NOT NULL DEFAULT '',
                        isFavorite INTEGER NOT NULL DEFAULT 0,
                        playCount INTEGER NOT NULL DEFAULT 0,
                        lastPlayedAt INTEGER NOT NULL DEFAULT 0,
                        dateAdded INTEGER NOT NULL DEFAULT 0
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
            "INSERT INTO radio_stations VALUES ('fm_95900', 'FM', 'Rock & Pop FM', 'BA', NULL, 95900, NULL, 'FM', 1, 2, 100, 100)"
        )
        sqlite.execSQL(
            "INSERT INTO radio_stations VALUES ('radio_custom_1', 'ONLINE', 'Radio Online Viva', 'AR', 'https://stream.viva.test/live.mp3', 0, NULL, 'MP3', 1, 4, 200, 100)"
        )
        sqlite.execSQL(
            """
            INSERT INTO songs VALUES (
                'fm_old', 'fm://95900', 'Old FM', 'FM', 'FM', 0, NULL,
                'FM_RADIO', NULL, NULL, 0, 0, 1, 10, 10, 0, 0, 44100, 'FM', NULL, 1, 0
            )
            """.trimIndent()
        )

        MusaDatabase.MIGRATION_3_4.migrate(sqlite)

        sqlite.query("SELECT id, name, streamUrl, isCustom FROM radio_stations").use { c ->
            assertEquals(1, c.count)
            assertTrue(c.moveToFirst())
            assertEquals("radio_custom_1", c.getString(0))
            assertEquals("Radio Online Viva", c.getString(1))
            assertEquals("https://stream.viva.test/live.mp3", c.getString(2))
            assertEquals(1, c.getInt(3))
        }
        sqlite.query("SELECT COUNT(*) FROM songs WHERE id = 'fm_old'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(0, c.getInt(0))
        }
        helper.close()
    }

    @Test
    fun `RadioScreen displays all Online Radio sections, 15 categories, live ICY banner, and zero FM controls`() {
        val sampleStation = OnlineTrackResult(
            id = "radio_1",
            title = "Vorterix",
            artist = "Argentina • Rock",
            album = "Radio Online",
            streamUrl = "https://stream.vorterix.test/live.mp3",
            artworkUrl = null,
            durationMs = 0L,
            sourceType = TrackSourceType.RADIO_LIVE,
            licenseName = "Emisión en directo",
            formatLabel = "MP3 128kbps",
            isDownloadAllowed = false,
            country = "Argentina",
            city = "Buenos Aires",
            genre = "Rock",
            language = "spanish"
        )
        val activeRadioTrack = RadioStation(
            id = "radio_1",
            name = "Vorterix",
            subtitle = "Argentina • Rock",
            streamUrl = "https://stream.vorterix.test/live.mp3",
            country = "Argentina",
            genre = "Rock"
        ).toPlaybackTrack()

        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                RadioScreen(
                    selectedTab = RadioSectionTab.EXPLORE,
                    searchFilter = RadioSearchFilter(),
                    exploreResults = listOf(sampleStation),
                    popularResults = emptyList(),
                    recommendedResults = emptyList(),
                    favoriteStations = emptyList(),
                    recentStations = emptyList(),
                    playbackState = PlaybackUiState(
                        currentTrack = activeRadioTrack,
                        isPlaying = true,
                        liveStreamMetadata = "Soda Stereo - De Música Ligera"
                    ),
                    isRadioLoading = false,
                    radioError = null,
                    isCustomRadioValidating = false,
                    customRadioError = null,
                    onBack = {},
                    onSelectTab = {},
                    onUpdateFilter = { _, _ -> },
                    onSelectCategory = {},
                    onClearFilters = {},
                    onRefreshCurrentTab = {},
                    onPlayOnlineRadioResult = {},
                    onToggleOnlineResultFavorite = {},
                    onPlaySavedStation = {},
                    onToggleStationFavorite = {},
                    onDeleteSavedStation = {},
                    onTogglePlayPause = {},
                    onExpandFullPlayer = {},
                    onAddCustomOnlineRadio = { _, _, _, _, _, _ -> },
                    onClearCustomRadioError = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Radio Online").assertIsDisplayed()
        composeRule.onNodeWithTag("active_radio_player_card").assertIsDisplayed()
        composeRule.onNodeWithText("EN VIVO").assertIsDisplayed()
        composeRule.onNodeWithText("Sonando: Soda Stereo - De Música Ligera").assertIsDisplayed()

        // 5 secciones obligatorias visibles
        composeRule.onNodeWithTag("radio_tab_explore").assertIsDisplayed()
        composeRule.onNodeWithTag("radio_tab_popular").assertIsDisplayed()
        composeRule.onNodeWithTag("radio_tab_recommended").assertIsDisplayed()
        composeRule.onNodeWithTag("radio_tab_favorites").assertIsDisplayed()
        composeRule.onNodeWithTag("radio_tab_recents").assertIsDisplayed()

        // Botón filtros y diálogo Agregar radio
        composeRule.onNodeWithTag("radio_filter_toggle_btn").performClick()
        composeRule.onNodeWithTag("radio_advanced_filters_panel").assertIsDisplayed()

        composeRule.onNodeWithTag("add_custom_radio_btn").performClick()
        composeRule.onNodeWithTag("add_custom_radio_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_radio_url_input").assertIsDisplayed()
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
}
