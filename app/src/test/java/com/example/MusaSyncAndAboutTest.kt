package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MusaDatabase
import com.example.data.database.PlaylistEntity
import com.example.data.database.PlaylistSongEntity
import com.example.data.database.SongEntity
import com.example.features.about.AboutScreen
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
class MusaSyncAndAboutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MusaDatabase

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MusaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `version bump matches release 2_1_0 build 7`() {
        assertEquals("2.1.0", BuildConfig.VERSION_NAME)
        assertEquals(7, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `syncLocalLibrary removes ghost songs, preserves playlists and favorites`() = runTest {
        val dao = db.musaDao()

        val songKeep = SongEntity(
            id = "local_1",
            uri = "content://media/external/audio/media/1",
            title = "Keep Me",
            artist = "Artist A",
            album = "Album A",
            durationMs = 120_000L,
            isFavorite = true,
            playCount = 7
        )
        val songDeleteNoPlaylist = SongEntity(
            id = "local_2",
            uri = "content://media/external/audio/media/2",
            title = "Ghost Outside Playlist",
            artist = "Artist B",
            album = "Album B",
            durationMs = 180_000L
        )
        val songDeleteInPlaylist = SongEntity(
            id = "local_3",
            uri = "content://media/external/audio/media/3",
            title = "Deleted Inside Playlist",
            artist = "Artist C",
            album = "Album C",
            durationMs = 200_000L
        )

        dao.upsertSong(songKeep)
        dao.upsertSong(songDeleteNoPlaylist)
        dao.upsertSong(songDeleteInPlaylist)

        val playlistId = dao.insertPlaylist(PlaylistEntity(name = "Mi Mix"))
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_1", sortOrder = 0))
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_3", sortOrder = 1))
        dao.saveQueue(listOf("local_1", "local_2", "local_3"))

        val updatedKeep = songKeep.copy(
            title = "Keep Me (Remastered)",
            isFavorite = false,
            playCount = 0
        )
        val prunedCount = dao.syncLocalLibrary(
            activeSongs = listOf(updatedKeep),
            missingSongIds = listOf("local_2", "local_3"),
            restoreHiddenOnManualScan = false
        )
        assertEquals(2, prunedCount)

        val library = dao.observeLocalLibrarySongs().first()
        assertEquals(1, library.size)
        assertEquals("Keep Me (Remastered)", library.first().title)
        assertTrue(library.first().isFavorite)
        assertEquals(7, library.first().playCount)

        assertNull(dao.getSongById("local_2"))

        val playlistSongs = dao.observePlaylistSongs(playlistId).first()
        assertEquals(2, playlistSongs.size)
        val unavailable = playlistSongs.first { it.id == "local_3" }
        assertFalse(unavailable.isAvailable)

        val queue = dao.getPersistedQueueSongs()
        assertEquals(listOf("local_1"), queue.map { it.id })

        dao.removeSongFromPlaylistAndCleanup(playlistId, "local_3")
        assertNull(dao.getSongById("local_3"))
    }

    @Test
    fun `syncLocalLibrary recovers moved file metadata and playlist membership`() = runTest {
        val dao = db.musaDao()

        val original = SongEntity(
            id = "local_10",
            uri = "content://media/external/audio/media/10",
            localPath = "/storage/emulated/0/Music/track.mp3",
            title = "Moved Track",
            artist = "Artist M",
            album = "Album M",
            durationMs = 215_000L,
            fileSizeBytes = 5_120_000L,
            isFavorite = true,
            playCount = 11,
            folderName = "Music"
        )
        dao.upsertSong(original)
        val playlistId = dao.insertPlaylist(PlaylistEntity(name = "Roadtrip"))
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_10", sortOrder = 0))

        // Simulate file moved to SD card with new MediaStore ID
        val moved = original.copy(
            id = "local_42",
            uri = "content://media/external/audio/media/42",
            localPath = "/storage/SDCARD/Music/track.mp3",
            isFavorite = false,
            playCount = 0,
            folderName = "SD · Music"
        )
        dao.syncLocalLibrary(
            activeSongs = listOf(moved),
            missingSongIds = listOf("local_10"),
            restoreHiddenOnManualScan = false
        )

        val recovered = dao.getSongById("local_42")
        assertNotNull(recovered)
        assertTrue(recovered!!.isFavorite)
        assertEquals(11, recovered.playCount)
        assertEquals("SD · Music", recovered.folderName)

        val playlistSongs = dao.observePlaylistSongs(playlistId).first()
        assertEquals(listOf("local_42"), playlistSongs.map { it.id })
    }

    @Test
    fun `remove from library hides song without losing playlists and manual full rescan restores it`() = runTest {
        val dao = db.musaDao()
        val track = SongEntity(
            id = "local_7",
            uri = "content://media/external/audio/media/7",
            title = "Hidden Gem",
            artist = "Artist H",
            album = "Album H",
            durationMs = 190_000L,
            inLibrary = true,
            isAvailable = true
        )
        dao.upsertSong(track)
        val playlistId = dao.insertPlaylist(PlaylistEntity(name = "Keep Playlist"))
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_7", sortOrder = 0))

        dao.setInLibrary("local_7", false)
        assertTrue(dao.observeLocalLibrarySongs().first().isEmpty())
        assertEquals(listOf("local_7"), dao.observePlaylistSongs(playlistId).first().map { it.id })

        // Normal incremental scan keeps user choice
        dao.syncLocalLibrary(
            activeSongs = listOf(track),
            missingSongIds = emptyList(),
            restoreHiddenOnManualScan = false
        )
        assertTrue(dao.observeLocalLibrarySongs().first().isEmpty())

        // Manual full rescan restores it
        dao.syncLocalLibrary(
            activeSongs = listOf(track),
            missingSongIds = emptyList(),
            restoreHiddenOnManualScan = true
        )
        assertEquals(listOf("local_7"), dao.observeLocalLibrarySongs().first().map { it.id })
    }

    @Test
    fun `migration 4 to 5 drops online tables and preserves local songs and playlists`() = runTest {
        val dbFile = context.getDatabasePath("migration_4_5_test.db").apply {
            parentFile?.mkdirs()
            delete()
        }
        val localFile = File(context.cacheDir, "valid_local.mp3").apply { writeBytes(ByteArray(16)) }

        try {
            val rawDb = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
            rawDb.execSQL(
                """
                CREATE TABLE songs (
                    id TEXT NOT NULL PRIMARY KEY,
                    uri TEXT NOT NULL,
                    localPath TEXT,
                    title TEXT NOT NULL,
                    artist TEXT NOT NULL,
                    album TEXT NOT NULL,
                    durationMs INTEGER NOT NULL,
                    artworkUri TEXT,
                    sourceType TEXT NOT NULL,
                    remoteUrl TEXT,
                    mimeType TEXT NOT NULL,
                    bitrateKbps INTEGER NOT NULL,
                    sampleRateHz INTEGER NOT NULL DEFAULT 0,
                    fileSizeBytes INTEGER NOT NULL,
                    dateAdded INTEGER NOT NULL,
                    lastPlayedAt INTEGER NOT NULL,
                    playCount INTEGER NOT NULL,
                    isFavorite INTEGER NOT NULL,
                    isDownloaded INTEGER NOT NULL,
                    isAvailable INTEGER NOT NULL,
                    inLibrary INTEGER NOT NULL,
                    licenseName TEXT
                )
                """.trimIndent()
            )
            rawDb.execSQL(
                "CREATE TABLE playlists (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, coverUri TEXT, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)"
            )
            rawDb.execSQL(
                """
                CREATE TABLE playlist_songs (
                    playlistId INTEGER NOT NULL,
                    songId TEXT NOT NULL,
                    sortOrder INTEGER NOT NULL,
                    PRIMARY KEY(playlistId, songId),
                    FOREIGN KEY(playlistId) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE,
                    FOREIGN KEY(songId) REFERENCES songs(id) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            rawDb.execSQL("CREATE INDEX index_playlist_songs_songId ON playlist_songs (songId)")
            rawDb.execSQL("CREATE INDEX index_playlist_songs_playlistId ON playlist_songs (playlistId)")
            rawDb.execSQL("CREATE TABLE playback_queue (position INTEGER NOT NULL PRIMARY KEY, songId TEXT NOT NULL)")
            rawDb.execSQL("CREATE INDEX index_playback_queue_songId ON playback_queue (songId)")
            rawDb.execSQL("CREATE TABLE radio_stations (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
            rawDb.execSQL("CREATE TABLE downloads (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL)")

            rawDb.execSQL(
                "INSERT INTO songs VALUES ('local_1', 'content://1', '${localFile.absolutePath}', 'Local Song', 'Art', 'Alb', 120000, NULL, 'LOCAL', NULL, 'audio/mpeg', 128, 44100, 1000, 1, 0, 2, 1, 0, 1, 1, NULL)"
            )
            rawDb.execSQL(
                "INSERT INTO songs VALUES ('online_1', 'https://example.com/x.mp3', NULL, 'Online Song', 'Web', 'WebAlb', 120000, NULL, 'ARCHIVE_ORG', 'https://example.com/x.mp3', 'audio/mpeg', 128, 44100, 1000, 1, 0, 0, 0, 0, 1, 1, 'CC')"
            )
            rawDb.execSQL("INSERT INTO playlists VALUES (1, 'My List', NULL, 10, 10)")
            rawDb.execSQL("INSERT INTO playlist_songs VALUES (1, 'local_1', 0)")
            rawDb.execSQL("INSERT INTO playlist_songs VALUES (1, 'online_1', 1)")
            rawDb.execSQL("INSERT INTO playback_queue VALUES (0, 'local_1')")
            rawDb.execSQL("INSERT INTO playback_queue VALUES (1, 'online_1')")
            rawDb.version = 4
            rawDb.close()

            val migratedDb = Room.databaseBuilder(context, MusaDatabase::class.java, dbFile.name)
                .openHelperFactory(FrameworkSQLiteOpenHelperFactory())
                .addMigrations(MusaDatabase.MIGRATION_4_5)
                .allowMainThreadQueries()
                .build()
            try {
                val supportDb: SupportSQLiteDatabase = migratedDb.openHelper.writableDatabase
                val tablesCursor = supportDb.query("SELECT name FROM sqlite_master WHERE type='table'")
                val tableNames = mutableSetOf<String>()
                tablesCursor.use {
                    while (it.moveToNext()) tableNames += it.getString(0)
                }
                assertFalse("radio_stations" in tableNames)
                assertFalse("downloads" in tableNames)

                val songs = migratedDb.musaDao().observeAllAvailableSongs().first()
                assertEquals(listOf("local_1"), songs.map { it.id })
                assertTrue(songs.first().isFavorite)

                val plSongs = migratedDb.musaDao().observePlaylistSongs(1L).first()
                assertEquals(listOf("local_1"), plSongs.map { it.id })

                val queue = migratedDb.musaDao().getPersistedQueueSongs()
                assertEquals(listOf("local_1"), queue.map { it.id })
            } finally {
                migratedDb.close()
            }
        } finally {
            dbFile.delete()
            localFile.delete()
        }
    }

    @Test
    fun `aboutScreen displays version 2_1_0 build 7 offline subtitle and exact credit line`() {
        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                AboutScreen(
                    animationsEnabled = false,
                    onBack = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("about_version_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Versión 2.1.0 (Build 7)").assertIsDisplayed()
        composeRule.onNodeWithText("Reproductor musical local • 100 % sin conexión").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Creada por Matías Pacheco con la asistencia de ChatGPT y Google AI Studio."
        ).assertIsDisplayed()
    }
}
