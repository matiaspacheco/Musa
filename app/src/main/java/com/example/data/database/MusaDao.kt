package com.example.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MusaDao {
    // --- LocalLibrary (exclusively physical files on phone/SD card) ---
    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1 AND sourceType = 'LOCAL' ORDER BY title COLLATE NOCASE ASC")
    fun observeLocalLibrarySongs(): Flow<List<SongEntity>>

    // --- OnlineLibrary (saved/cached online tracks, strictly separated from LocalLibrary and RadioLibrary) ---
    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1 AND sourceType IN ('ARCHIVE_ORG', 'CUSTOM_STREAM') ORDER BY dateAdded DESC")
    fun observeOnlineLibrarySongs(): Flow<List<SongEntity>>

    // --- Available music songs across Local + Online + Downloads (excluding radios, used for playback metadata refresh & playlist picker) ---
    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND sourceType IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED') ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongsIncludingUnavailable(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND ((sourceType = 'LOCAL' AND inLibrary = 1) OR sourceType = 'DOWNLOADED') ORDER BY title COLLATE NOCASE ASC")
    fun observeOfflineSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND isFavorite = 1 AND sourceType IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED') ORDER BY title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND lastPlayedAt > 0 AND sourceType IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED') ORDER BY lastPlayedAt DESC LIMIT 40")
    fun observeRecentlyPlayed(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND playCount > 0 AND sourceType IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED') ORDER BY playCount DESC LIMIT 40")
    fun observeMostPlayed(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1 AND sourceType IN ('LOCAL', 'ARCHIVE_ORG', 'CUSTOM_STREAM', 'DOWNLOADED') ORDER BY dateAdded DESC LIMIT 40")
    fun observeRecentlyAdded(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND isDownloaded = 1 ORDER BY dateAdded DESC")
    fun observeDownloadedSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongById(id: String): SongEntity?

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1 AND sourceType = 'LOCAL'")
    suspend fun getLocalLibrarySnapshot(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE isAvailable = 1")
    suspend fun getAllSongsSnapshot(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE sourceType IN (:sourceTypes)")
    suspend fun getSongsBySourceTypes(sourceTypes: List<String>): List<SongEntity>

    @Query("SELECT DISTINCT songId FROM playlist_songs")
    suspend fun getPlaylistReferencedSongIds(): List<String>

    @Query("SELECT COUNT(*) FROM playlist_songs WHERE songId = :songId")
    suspend fun countPlaylistReferencesForSong(songId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongIgnore(song: SongEntity): Long

    @Update
    suspend fun updateSong(song: SongEntity)

    @Transaction
    suspend fun upsertSong(song: SongEntity) {
        if (insertSongIgnore(song) == -1L) {
            updateSong(song)
        }
    }

    @Query("UPDATE songs SET isFavorite = :favorite WHERE id = :songId")
    suspend fun setFavorite(songId: String, favorite: Boolean)

    @Query("UPDATE songs SET inLibrary = :inLibrary WHERE id = :songId")
    suspend fun setInLibrary(songId: String, inLibrary: Boolean)

    @Query("UPDATE songs SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :songId")
    suspend fun recordPlay(songId: String, playedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM songs WHERE id = :songId")
    suspend fun deleteSongById(songId: String)

    @Query("DELETE FROM songs WHERE id IN (:ids)")
    suspend fun deleteSongsByIds(ids: List<String>)

    @Query("UPDATE songs SET isAvailable = 0 WHERE id IN (:ids)")
    suspend fun markSongsUnavailable(ids: List<String>)

    @Query("DELETE FROM playback_queue WHERE songId IN (:ids)")
    suspend fun removeSongIdsFromQueue(ids: List<String>)

    @Query("DELETE FROM downloads WHERE songId IN (:songIds) AND status = 'COMPLETED'")
    suspend fun deleteCompletedDownloadsBySongIds(songIds: List<String>)

    @Transaction
    suspend fun syncLocalAndDownloadedLibrary(
        activeSongs: List<SongEntity>,
        missingSongIds: List<String>
    ): Int {
        for (item in activeSongs) {
            val existing = getSongById(item.id)
            if (existing == null) {
                insertSongIgnore(item.copy(isAvailable = true, inLibrary = true))
            } else {
                updateSong(
                    item.copy(
                        isFavorite = existing.isFavorite,
                        playCount = existing.playCount,
                        lastPlayedAt = existing.lastPlayedAt,
                        dateAdded = existing.dateAdded,
                        isAvailable = true,
                        inLibrary = existing.inLibrary
                    )
                )
            }
        }

        if (missingSongIds.isEmpty()) return 0

        val distinctMissing = missingSongIds.distinct()
        val referencedInPlaylists = getPlaylistReferencedSongIds().toSet()
        val inPlaylists = distinctMissing.filter { it in referencedInPlaylists }
        val notInPlaylists = distinctMissing.filter { it !in referencedInPlaylists }

        if (inPlaylists.isNotEmpty()) {
            markSongsUnavailable(inPlaylists)
        }
        if (notInPlaylists.isNotEmpty()) {
            deleteSongsByIds(notInPlaylists)
        }

        removeSongIdsFromQueue(distinctMissing)
        deleteCompletedDownloadsBySongIds(distinctMissing)
        return distinctMissing.size
    }

    // --- RadioLibrary (exclusively Online Radio, strictly independent from LocalLibrary & OnlineLibrary) ---
    @Query("SELECT * FROM radio_stations ORDER BY isFavorite DESC, lastPlayedAt DESC, name COLLATE NOCASE ASC")
    fun observeAllRadioStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE isFavorite = 1 ORDER BY lastPlayedAt DESC, name COLLATE NOCASE ASC")
    fun observeFavoriteRadioStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 30")
    fun observeRecentRadioStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE isCustom = 1 ORDER BY dateAdded DESC")
    fun observeCustomRadioStations(): Flow<List<RadioStationEntity>>

    @Query("SELECT * FROM radio_stations WHERE id = :id LIMIT 1")
    suspend fun getRadioStationById(id: String): RadioStationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRadioStation(station: RadioStationEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRadioStationIgnore(station: RadioStationEntity): Long

    @Query("UPDATE radio_stations SET isFavorite = :favorite WHERE id = :stationId")
    suspend fun setRadioFavorite(stationId: String, favorite: Boolean)

    @Query("UPDATE radio_stations SET playCount = playCount + 1, lastPlayedAt = :playedAt WHERE id = :stationId")
    suspend fun recordRadioPlay(stationId: String, playedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM radio_stations WHERE id = :stationId")
    suspend fun deleteRadioStationById(stationId: String)

    // --- Playlists ---
    @Query("SELECT * FROM playlists ORDER BY updatedAt DESC")
    fun observePlaylists(): Flow<List<PlaylistEntity>>

    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playlist_songs ps ON s.id = ps.songId
        WHERE ps.playlistId = :playlistId
        ORDER BY ps.sortOrder ASC
        """
    )
    fun observePlaylistSongs(playlistId: Long): Flow<List<SongEntity>>

    @Query("SELECT * FROM playlist_songs")
    fun observeAllPlaylistRefs(): Flow<List<PlaylistSongEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: PlaylistEntity): Long

    @Query("UPDATE playlists SET name = :name, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun renamePlaylist(playlistId: Long, name: String, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE playlists SET coverUri = :coverUri, updatedAt = :updatedAt WHERE id = :playlistId")
    suspend fun updatePlaylistCover(playlistId: Long, coverUri: String?, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: Long)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun getMaxPlaylistOrder(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlaylistSong(ref: PlaylistSongEntity)

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId AND songId = :songId")
    suspend fun removeSongFromPlaylist(playlistId: Long, songId: String)

    @Transaction
    suspend fun removeSongFromPlaylistAndCleanup(playlistId: Long, songId: String) {
        removeSongFromPlaylist(playlistId, songId)
        val song = getSongById(songId)
        if (song != null && !song.isAvailable && countPlaylistReferencesForSong(songId) == 0) {
            deleteSongById(songId)
        }
    }

    @Query("DELETE FROM playlist_songs WHERE playlistId = :playlistId")
    suspend fun clearPlaylistSongs(playlistId: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistSongs(refs: List<PlaylistSongEntity>)

    @Transaction
    suspend fun reorderPlaylistSongs(playlistId: Long, orderedSongIds: List<String>) {
        clearPlaylistSongs(playlistId)
        val refs = orderedSongIds.mapIndexed { index, songId ->
            PlaylistSongEntity(playlistId = playlistId, songId = songId, sortOrder = index)
        }
        if (refs.isNotEmpty()) {
            insertPlaylistSongs(refs)
        }
    }

    // --- Queue ---
    @Query(
        """
        SELECT s.* FROM songs s
        INNER JOIN playback_queue q ON s.id = q.songId
        WHERE s.isAvailable = 1
        ORDER BY q.position ASC
        """
    )
    suspend fun getPersistedQueueSongs(): List<SongEntity>

    @Query("DELETE FROM playback_queue")
    suspend fun clearQueue()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQueueItems(items: List<QueueItemEntity>)

    @Transaction
    suspend fun saveQueue(songIds: List<String>) {
        clearQueue()
        if (songIds.isNotEmpty()) {
            insertQueueItems(songIds.mapIndexed { idx, id -> QueueItemEntity(position = idx, songId = id) })
        }
    }

    // --- Downloads ---
    @Query("SELECT * FROM downloads ORDER BY updatedAt DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadEntity)

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getDownloadById(id: String): DownloadEntity?

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: String)
}
