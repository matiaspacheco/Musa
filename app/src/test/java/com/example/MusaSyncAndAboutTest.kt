package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MusaDatabase
import com.example.data.database.PlaylistEntity
import com.example.data.database.PlaylistSongEntity
import com.example.data.database.SongEntity
import com.example.data.model.TrackSourceType
import com.example.features.about.AboutScreen
import com.example.ui.theme.MusaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MusaSyncAndAboutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var db: MusaDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MusaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `version bump matches release 1_0_3 build 4`() {
        assertEquals("1.0.3", BuildConfig.VERSION_NAME)
        assertEquals(4, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `syncLocalAndDownloadedLibrary removes ghost songs and preserves playlist entries as unavailable`() = runTest {
        val dao = db.musaDao()

        val songKeep = SongEntity(
            id = "local_1",
            uri = "content://media/external/audio/media/1",
            title = "Keep Me",
            artist = "Artist A",
            album = "Album A",
            durationMs = 120_000L,
            sourceType = TrackSourceType.LOCAL.name,
            isFavorite = true,
            playCount = 7
        )
        val songDeleteNoPlaylist = SongEntity(
            id = "local_2",
            uri = "content://media/external/audio/media/2",
            title = "Ghost Outside Playlist",
            artist = "Artist B",
            album = "Album B",
            durationMs = 180_000L,
            sourceType = TrackSourceType.LOCAL.name
        )
        val songDeleteInPlaylist = SongEntity(
            id = "local_3",
            uri = "content://media/external/audio/media/3",
            title = "Deleted Inside Playlist",
            artist = "Artist C",
            album = "Album C",
            durationMs = 200_000L,
            sourceType = TrackSourceType.LOCAL.name
        )

        dao.upsertSong(songKeep)
        dao.upsertSong(songDeleteNoPlaylist)
        dao.upsertSong(songDeleteInPlaylist)

        val playlistId = dao.insertPlaylist(PlaylistEntity(name = "Mi Mix"))
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_1", sortOrder = 0))
        dao.insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_3", sortOrder = 1))
        dao.saveQueue(listOf("local_1", "local_2", "local_3"))

        // Simulate re-scan where local_1 metadata updated and local_2 & local_3 were deleted from phone
        val updatedKeep = songKeep.copy(
            title = "Keep Me (Remastered)",
            isFavorite = false,
            playCount = 0
        )
        val prunedCount = dao.syncLocalAndDownloadedLibrary(
            activeSongs = listOf(updatedKeep),
            missingSongIds = listOf("local_2", "local_3")
        )
        assertEquals(2, prunedCount)

        // Library only shows local_1 with preserved favorite/playCount and updated title
        val library = dao.observeLocalLibrarySongs().first()
        assertEquals(1, library.size)
        assertEquals("Keep Me (Remastered)", library.first().title)
        assertTrue(library.first().isFavorite)
        assertEquals(7, library.first().playCount)

        // Ghost outside playlist is completely deleted
        assertNull(dao.getSongById("local_2"))

        // Song inside playlist remains in playlist with isAvailable = false
        val playlistSongs = dao.observePlaylistSongs(playlistId).first()
        assertEquals(2, playlistSongs.size)
        val unavailable = playlistSongs.first { it.id == "local_3" }
        assertFalse(unavailable.isAvailable)

        // Persisted queue no longer contains deleted songs
        val queue = dao.getPersistedQueueSongs()
        assertEquals(listOf("local_1"), queue.map { it.id })

        // Removing unavailable song from playlist cleans up the orphan row
        dao.removeSongFromPlaylistAndCleanup(playlistId, "local_3")
        assertNull(dao.getSongById("local_3"))
    }

    @Test
    fun `syncLocalAndDownloadedLibrary clears all local songs when storage has zero files`() = runTest {
        val dao = db.musaDao()
        dao.upsertSong(
            SongEntity(
                id = "local_99",
                uri = "content://media/external/audio/media/99",
                title = "Last Track",
                artist = "Artist",
                album = "Album",
                durationMs = 95_000L
            )
        )

        dao.syncLocalAndDownloadedLibrary(
            activeSongs = emptyList(),
            missingSongIds = listOf("local_99")
        )

        assertTrue(dao.observeLocalLibrarySongs().first().isEmpty())
    }

    @Test
    fun `aboutScreen displays version build and exact credit line`() {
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
        composeRule.onNodeWithText("Versión 1.0.3 (Build 4)").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Creada por Matías Pacheco con la asistencia de ChatGPT y Google AI Studio."
        ).assertIsDisplayed()
    }
}
