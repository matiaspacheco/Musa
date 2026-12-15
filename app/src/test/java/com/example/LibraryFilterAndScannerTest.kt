package com.example

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.prefs.UserPreferences
import com.example.core.prefs.UserPreferencesRepository
import com.example.data.database.MusaDatabase
import com.example.data.database.PlaylistEntity
import com.example.data.database.PlaylistSongEntity
import com.example.data.database.SongEntity
import com.example.data.downloads.DownloadManagerRepository
import com.example.data.local.LibraryFilterConfig
import com.example.data.local.LocalMusicScanner
import com.example.data.model.TrackSourceType
import com.example.data.remote.OnlineMusicRepository
import com.example.data.repository.MusaRepository
import com.example.features.settings.SettingsScreen
import com.example.ui.theme.MusaTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryFilterAndScannerTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: MusaDatabase
    private lateinit var tempAudioDir: File

    data class FakeMediaRow(
        val id: Long,
        val title: String,
        val artist: String,
        val album: String,
        val displayName: String,
        val relativePath: String,
        val mimeType: String,
        val sizeBytes: Long,
        val durationMs: Long,
        val isMusic: Int = 1,
        val isRingtone: Int = 0,
        val isAlarm: Int = 0,
        val isNotification: Int = 0,
        val isPodcast: Int = 0,
        val isPending: Int = 0,
        val isTrashed: Int = 0,
        val isRecording: Int = 0,
        val createBackingFile: Boolean = true
    )

    class FakeMediaStoreProvider : ContentProvider() {
        var rows: List<FakeMediaRow> = emptyList()
        var backingFiles: Map<Long, File> = emptyMap()

        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?
        ): Cursor {
            val cols = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.IS_MUSIC,
                MediaStore.Audio.Media.IS_RINGTONE,
                MediaStore.Audio.Media.IS_ALARM,
                MediaStore.Audio.Media.IS_NOTIFICATION,
                MediaStore.Audio.Media.IS_PODCAST,
                @Suppress("DEPRECATION")
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.RELATIVE_PATH,
                MediaStore.Audio.Media.IS_PENDING,
                MediaStore.Audio.Media.IS_AUDIOBOOK,
                MediaStore.Audio.Media.IS_TRASHED,
                MediaStore.Audio.Media.IS_RECORDING
            )
            val cursor = MatrixCursor(cols)
            for (r in rows) {
                // Respect SQL selection for IS_TRASHED = 0 / IS_PENDING = 0 if requested
                if (selection?.contains("IS_TRASHED", ignoreCase = true) == true && r.isTrashed != 0) continue
                if (selection?.contains("IS_PENDING", ignoreCase = true) == true && r.isPending != 0) continue

                cursor.addRow(
                    arrayOf<Any?>(
                        r.id,
                        r.title,
                        r.artist,
                        r.album,
                        100L,
                        r.durationMs,
                        r.sizeBytes,
                        r.mimeType,
                        1700000000L,
                        r.displayName,
                        r.isMusic,
                        r.isRingtone,
                        r.isAlarm,
                        r.isNotification,
                        r.isPodcast,
                        "/storage/emulated/0/${r.relativePath}${r.displayName}",
                        r.relativePath,
                        r.isPending,
                        0,
                        r.isTrashed,
                        r.isRecording
                    )
                )
            }
            return cursor
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            val id = uri.lastPathSegment?.toLongOrNull() ?: return null
            val file = backingFiles[id] ?: return null
            if (!file.exists()) return null
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }

        override fun getType(uri: Uri): String = "audio/mpeg"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    }

    private lateinit var mediaProvider: FakeMediaStoreProvider

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MusaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempAudioDir = File(context.cacheDir, "test_audio_files").apply {
            deleteRecursively()
            mkdirs()
        }
        mediaProvider = Robolectric.setupContentProvider(FakeMediaStoreProvider::class.java, MediaStore.AUTHORITY)
        ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, mediaProvider)
    }

    @After
    fun tearDown() {
        tempAudioDir.deleteRecursively()
        db.close()
    }

    @Test
    fun `mandatory scan filters Music and Download while excluding WhatsApp Telegram Recordings tones cache hidden and duplicates`() = runTest {
        val testRows = listOf(
            // Allowed music files
            FakeMediaRow(1L, "Cancion Rock", "Banda Uno", "Album 1", "Cancion_Rock.mp3", "Music/", "audio/mpeg", 512_000L, 185_000L, isMusic = 1),
            FakeMediaRow(2L, "Tema OGG", "Artista Indie", "Album OGG", "Tema_Legitimo.ogg", "Music/Indie/", "audio/ogg", 420_000L, 210_000L, isMusic = 1),
            FakeMediaRow(3L, "Pista OPUS", "Synth Artist", "Neon", "Pista_HiRes.opus", "Music/", "audio/opus", 380_000L, 195_000L, isMusic = 0),
            FakeMediaRow(4L, "Single Descargado", "DJ Dos", "Singles", "Single_Descargado.mp3", "Download/", "audio/mpeg", 610_000L, 240_000L, isMusic = 1),
            // Exact duplicate in Download/ of Music/Cancion_Rock.mp3 -> should keep Music/ only
            FakeMediaRow(5L, "Cancion Rock", "Banda Uno", "Album 1", "Cancion_Rock.mp3", "Download/", "audio/mpeg", 512_000L, 185_000L, isMusic = 1),
            // WhatsApp folders (Audio, Voice Notes, Documents)
            FakeMediaRow(6L, "Audio WA", "Contacto", "WA", "AUD-20261215-WA0001.mp3", "WhatsApp/Media/WhatsApp Audio/", "audio/mpeg", 200_000L, 65_000L, isMusic = 1),
            FakeMediaRow(7L, "Nota de voz WA", "Contacto", "WA", "PTT-20261215-WA0002.opus", "WhatsApp/Media/WhatsApp Voice Notes/", "audio/opus", 45_000L, 18_000L, isMusic = 0),
            FakeMediaRow(8L, "Doc WA", "Contacto", "WA", "DocAudio.mp3", "WhatsApp/Media/WhatsApp Documents/", "audio/mpeg", 300_000L, 120_000L, isMusic = 1),
            // Telegram
            FakeMediaRow(9L, "Audio Telegram", "Canal", "TG", "AudioTelegram.mp3", "Telegram/Telegram Audio/", "audio/mpeg", 350_000L, 150_000L, isMusic = 1),
            // Recordings
            FakeMediaRow(10L, "Grabacion Reunion", "Grabadora", "Rec", "Grabacion_Reunion.m4a", "Recordings/", "audio/mp4", 700_000L, 300_000L, isMusic = 0, isRecording = 1),
            // Notifications / Ringtones / Alarms / Podcasts
            FakeMediaRow(11L, "Ding", "System", "Sys", "Notificacion.ogg", "Notifications/", "audio/ogg", 24_000L, 2_000L, isMusic = 0, isNotification = 1),
            FakeMediaRow(12L, "Ring", "System", "Sys", "Tono.mp3", "Ringtones/", "audio/mpeg", 80_000L, 22_000L, isMusic = 0, isRingtone = 1),
            FakeMediaRow(13L, "Alarma", "System", "Sys", "Alarma.mp3", "Alarms/", "audio/mpeg", 90_000L, 25_000L, isMusic = 0, isAlarm = 1),
            FakeMediaRow(14L, "Episodio 1", "Podcaster", "Show", "Episodio1.mp3", "Podcasts/", "audio/mpeg", 900_000L, 600_000L, isMusic = 0, isPodcast = 1),
            // System / Cache / Hidden / Incomplete / Trashed / Pending / No-access
            FakeMediaRow(15L, "App Data", "App", "App", "internal.mp3", "Android/data/com.app/files/", "audio/mpeg", 150_000L, 50_000L, isMusic = 1),
            FakeMediaRow(16L, "Hidden", "Hidden", "H", ".oculto.mp3", "Music/", "audio/mpeg", 150_000L, 50_000L, isMusic = 1),
            FakeMediaRow(17L, "Temp Download", "Tmp", "T", "incompleto.mp3.part", "Download/", "audio/mpeg", 150_000L, 50_000L, isMusic = 1),
            FakeMediaRow(18L, "Random OGG", "Game", "SFX", "click_sfx.ogg", "SomeGame/sfx/", "audio/ogg", 16_000L, 2_500L, isMusic = 0),
            FakeMediaRow(19L, "Pending", "P", "P", "pending.mp3", "Download/", "audio/mpeg", 150_000L, 50_000L, isMusic = 1, isPending = 1),
            FakeMediaRow(20L, "Trashed", "T", "T", "trashed.mp3", "Music/", "audio/mpeg", 150_000L, 50_000L, isMusic = 1, isTrashed = 1),
            FakeMediaRow(21L, "No Access", "Ghost", "G", "ghost.mp3", "Music/", "audio/mpeg", 150_000L, 50_000L, isMusic = 1, createBackingFile = false),
            // Custom user folder (initially not in prioritized folders & IS_MUSIC = 0)
            FakeMediaRow(22L, "Especial Personal", "Local", "Custom", "Especial.mp3", "MiMusicaPersonal/", "audio/mpeg", 400_000L, 160_000L, isMusic = 0)
        )

        val backingMap = mutableMapOf<Long, File>()
        for (row in testRows) {
            if (row.createBackingFile) {
                val f = File(tempAudioDir, "file_${row.id}.bin")
                f.writeBytes(ByteArray(128) { 1 })
                backingMap[row.id] = f
            }
        }
        mediaProvider.rows = testRows
        mediaProvider.backingFiles = backingMap

        val scanner = LocalMusicScanner(context)
        val repo = MusaRepository(
            dao = db.musaDao(),
            localScanner = scanner,
            onlineRepo = OnlineMusicRepository(),
            downloadRepo = DownloadManagerRepository(context, db.musaDao())
        )

        // Preserve online track & playlist across scans (Rule 6)
        val onlineSong = SongEntity(
            id = "archive_test_1",
            uri = "https://archive.org/download/test/track.mp3",
            title = "Online CC Song",
            artist = "Archive Artist",
            album = "Public Domain",
            durationMs = 180_000L,
            sourceType = TrackSourceType.ARCHIVE_ORG.name,
            remoteUrl = "https://archive.org/download/test/track.mp3"
        )
        db.musaDao().upsertSong(onlineSong)
        val playlistId = db.musaDao().insertPlaylist(PlaylistEntity(name = "Favoritas MUSA"))

        // 1) Default scan
        val defaultReport = repo.scanLocalLibrary(
            hasAudioPermission = true,
            filterConfig = LibraryFilterConfig()
        ).getOrThrow()
        assertEquals(4, defaultReport.activeLocalCount)

        val afterDefaultLocal = db.musaDao().observeLocalLibrarySongs().first()
        val defaultLocalIds = afterDefaultLocal.map { it.id }.toSet()
        assertEquals(setOf("local_1", "local_2", "local_3", "local_4"), defaultLocalIds)
        assertEquals(setOf("archive_test_1"), db.musaDao().observeOnlineLibrarySongs().first().map { it.id }.toSet())
        // Add local_1 to playlist and confirm playlist survives later filter changes
        db.musaDao().insertPlaylistSong(PlaylistSongEntity(playlistId = playlistId, songId = "local_1", sortOrder = 0))

        // 2) Exclude OGG & OPUS
        repo.scanLocalLibrary(
            hasAudioPermission = true,
            filterConfig = LibraryFilterConfig(includeOgg = false, includeOpus = false)
        ).getOrThrow()
        val afterNoOggOpus = db.musaDao().observeLocalLibrarySongs().first().map { it.id }.toSet()
        assertEquals(setOf("local_1", "local_4"), afterNoOggOpus)
        assertEquals(setOf("archive_test_1"), db.musaDao().observeOnlineLibrarySongs().first().map { it.id }.toSet())

        // 3) Re-enable WhatsApp Audio (not Voice Notes!), Telegram, Recordings, Podcasts, custom allowed & custom excluded folder
        repo.scanLocalLibrary(
            hasAudioPermission = true,
            filterConfig = LibraryFilterConfig(
                excludeWhatsApp = false,
                excludeTelegram = false,
                excludeRecordings = false,
                includePodcasts = true,
                includeOgg = true,
                includeOpus = true,
                allowedFolders = setOf("MiMusicaPersonal/"),
                customExcludedFolders = setOf("Download/")
            )
        ).getOrThrow()
        val afterCustom = db.musaDao().observeLocalLibrarySongs().first().map { it.id }.toSet()
        assertTrue(afterCustom.contains("local_1"))  // Music/
        assertTrue(afterCustom.contains("local_6"))  // WhatsApp Audio allowed when excludeWhatsApp=false
        assertFalse(afterCustom.contains("local_7")) // PTT voice note still excluded!
        assertTrue(afterCustom.contains("local_9"))  // Telegram allowed when excludeTelegram=false
        assertTrue(afterCustom.contains("local_10")) // Recordings allowed when excludeRecordings=false
        assertTrue(afterCustom.contains("local_14")) // Podcasts allowed when includePodcasts=true
        assertTrue(afterCustom.contains("local_22")) // MiMusicaPersonal allowed manually
        assertFalse(afterCustom.contains("local_4")) // Download excluded by customExcludedFolders
        assertFalse(afterCustom.contains("archive_test_1")) // Online song never enters LocalLibrary
        assertEquals(setOf("archive_test_1"), db.musaDao().observeOnlineLibrarySongs().first().map { it.id }.toSet())

        // Playlist still exists with local_1 intact
        val playlists = db.musaDao().observePlaylists().first()
        assertEquals(1, playlists.size)
        val playlistSongs = db.musaDao().observePlaylistSongs(playlistId).first()
        assertEquals(listOf("local_1"), playlistSongs.map { it.id })
    }

    @Test
    fun `filter preferences persist in UserPreferencesRepository`() = runTest {
        val prefsRepo = UserPreferencesRepository(context)
        prefsRepo.resetAll()

        prefsRepo.setExcludeWhatsApp(false)
        prefsRepo.setExcludeTelegram(false)
        prefsRepo.setExcludeRecordings(false)
        prefsRepo.setExcludeNotificationsAndTones(false)
        prefsRepo.setIncludePodcasts(true)
        prefsRepo.setIncludeOgg(false)
        prefsRepo.setIncludeOpus(false)
        prefsRepo.addCustomExcludedFolder("AudiosTrabajo")
        prefsRepo.addAllowedFolder("MiMusica")

        val stored = prefsRepo.preferencesFlow.first()
        assertFalse(stored.excludeWhatsApp)
        assertFalse(stored.excludeTelegram)
        assertFalse(stored.excludeRecordings)
        assertFalse(stored.excludeNotificationsAndTones)
        assertTrue(stored.includePodcasts)
        assertFalse(stored.includeOgg)
        assertFalse(stored.includeOpus)
        assertTrue("AudiosTrabajo" in stored.customExcludedFolders)
        assertTrue("MiMusica" in stored.allowedFolders)
        assertNotNull(stored.toLibraryFilterConfig())
    }

    @Test
    fun `settings screen renders Filtros de biblioteca section and handles custom excluded folders`() {
        var addedExclusion: String? = null
        var toggledOgg: Boolean? = null

        composeRule.setContent {
            MusaTheme(darkTheme = false) {
                SettingsScreen(
                    preferences = UserPreferences(customExcludedFolders = setOf("MiExclusion")),
                    storageBytes = 0L,
                    totalSongsCount = 5,
                    onBack = {},
                    onToggleDarkTheme = {},
                    onToggleAnimations = {},
                    onVolumeChange = {},
                    onToggleExcludeWhatsApp = {},
                    onToggleExcludeTelegram = {},
                    onToggleExcludeRecordings = {},
                    onToggleExcludeNotificationsAndTones = {},
                    onToggleIncludePodcasts = {},
                    onToggleIncludeOgg = { toggledOgg = it },
                    onToggleIncludeOpus = {},
                    onAddCustomExcludedFolder = { addedExclusion = it },
                    onRemoveCustomExcludedFolder = {},
                    onPickCustomExcludedFolder = {},
                    onAddAllowedFolder = {},
                    onRemoveAllowedFolder = {},
                    onPickAllowedFolder = {},
                    onRescanLibrary = {},
                    onOpenEqualizer = {},
                    onOpenDownloads = {},
                    onOpenAbout = {},
                    onResetPreferences = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Filtros de biblioteca").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("filter_include_ogg").performScrollTo().performClick()
        assertEquals(false, toggledOgg)

        composeRule.onNodeWithTag("filter_manage_ignored_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("filter_custom_exclude_input").performScrollTo().performTextInput("TempAudios/")
        composeRule.onNodeWithTag("filter_custom_exclude_add").performScrollTo().performClick()
        assertEquals("TempAudios/", addedExclusion)
    }
}
