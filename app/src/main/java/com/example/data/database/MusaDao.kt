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
    // --- Biblioteca Local (exclusivamente archivos físicos en almacenamiento interno / SD / SAF) ---
    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeLocalLibrarySongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 ORDER BY title COLLATE NOCASE ASC")
    fun observeAllAvailableSongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY title COLLATE NOCASE ASC")
    fun observeAllSongsIncludingUnavailable(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY isAvailable DESC, title COLLATE NOCASE ASC")
    fun observeFavorites(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND lastPlayedAt > 0 ORDER BY lastPlayedAt DESC LIMIT 50")
    fun observeRecentlyPlayed(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND playCount > 0 ORDER BY playCount DESC LIMIT 50")
    fun observeMostPlayed(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1 ORDER BY dateAdded DESC LIMIT 50")
    fun observeRecentlyAdded(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 0 ORDER BY title COLLATE NOCASE ASC")
    fun observeHiddenFromLibrarySongs(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongById(id: String): SongEntity?

    @Query("SELECT * FROM songs WHERE isAvailable = 1 AND inLibrary = 1")
    suspend fun getLocalLibrarySnapshot(): List<SongEntity>

    @Query("SELECT * FROM songs")
    suspend fun getAllSongsSnapshot(): List<SongEntity>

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

    @Query("UPDATE songs SET inLibrary = 1 WHERE isAvailable = 1")
    suspend fun restoreAllAvailableToLibrary()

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

    @Query("SELECT playlistId, sortOrder FROM playlist_songs WHERE songId = :songId")
    suspend fun getPlaylistLinksForSong(songId: String): List<PlaylistLinkRow>

    @Query("UPDATE OR IGNORE playlist_songs SET songId = :newSongId WHERE songId = :oldSongId")
    suspend fun migratePlaylistReferences(oldSongId: String, newSongId: String)

    @Query("DELETE FROM playlist_songs WHERE songId = :oldSongId")
    suspend fun deletePlaylistReferencesForSong(oldSongId: String)

    /**
     * Sincroniza biblioteca local de forma segura:
     * - Actualiza metadatos conservando favoritos, reproducciones, fecha original y estado inLibrary
     *   (a menos que `restoreHiddenOnManualScan` sea true en un escaneo manual completo).
     * - Detecta archivos movidos o reindexados con otro ID y recupera favoritos/playlists.
     * - Marca como no disponibles (sin borrar) las canciones que estén en playlists o favoritos.
     * - Elimina de la tabla y de la cola los registros fantasma sin referencias.
     */
    @Transaction
    suspend fun syncLocalLibrary(
        activeSongs: List<SongEntity>,
        missingSongIds: List<String>,
        restoreHiddenOnManualScan: Boolean = false
    ): Int {
        val allExisting = getAllSongsSnapshot()
        val existingById = allExisting.associateBy { it.id }
        val referencedInPlaylists = getPlaylistReferencedSongIds().toSet()

        val activeIds = activeSongs.mapTo(HashSet(activeSongs.size)) { it.id }
        val unmatchedMissing = missingSongIds
            .distinct()
            .filter { it !in activeIds }
            .mapNotNull { existingById[it] }
            .toMutableList()

        // Índice rápido por firma de archivo (tamaño + duración redondeada a segundo) para recuperar archivos movidos
        fun fileSignature(s: SongEntity): String? {
            if (s.fileSizeBytes <= 0L || s.durationMs <= 0L) return null
            val durSec = s.durationMs / 1000L
            return "${s.fileSizeBytes}|$durSec|${s.title.trim().lowercase()}"
        }

        val movedCandidatesBySig = unmatchedMissing
            .mapNotNull { old -> fileSignature(old)?.let { it to old } }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toMutableList() }

        val migratedOldIds = mutableSetOf<String>()

        for (item in activeSongs) {
            val existing = existingById[item.id]
            if (existing != null) {
                updateSong(
                    item.copy(
                        isFavorite = existing.isFavorite,
                        playCount = existing.playCount,
                        lastPlayedAt = existing.lastPlayedAt,
                        dateAdded = existing.dateAdded,
                        isAvailable = true,
                        inLibrary = if (restoreHiddenOnManualScan) true else existing.inLibrary
                    )
                )
            } else {
                // Intentar recuperar asociación si el archivo se movió o cambió de ID en MediaStore
                val sig = fileSignature(item)
                val recovered = sig?.let { movedCandidatesBySig[it]?.removeFirstOrNull() }
                if (recovered != null) {
                    insertSongIgnore(
                        item.copy(
                            isFavorite = recovered.isFavorite,
                            playCount = recovered.playCount,
                            lastPlayedAt = recovered.lastPlayedAt,
                            dateAdded = recovered.dateAdded,
                            isAvailable = true,
                            inLibrary = if (restoreHiddenOnManualScan) true else recovered.inLibrary
                        )
                    )
                    if (recovered.id in referencedInPlaylists) {
                        migratePlaylistReferences(recovered.id, item.id)
                        deletePlaylistReferencesForSong(recovered.id)
                    }
                    migratedOldIds += recovered.id
                } else {
                    insertSongIgnore(item.copy(isAvailable = true, inLibrary = true))
                }
            }
        }

        if (migratedOldIds.isNotEmpty()) {
            deleteSongsByIds(migratedOldIds.toList())
            removeSongIdsFromQueue(migratedOldIds.toList())
        }

        val remainingMissingIds = missingSongIds
            .distinct()
            .filter { it !in activeIds && it !in migratedOldIds }

        if (remainingMissingIds.isEmpty()) return migratedOldIds.size

        val keepUnavailable = mutableListOf<String>()
        val deleteCompletely = mutableListOf<String>()
        for (id in remainingMissingIds) {
            val old = existingById[id] ?: continue
            if (id in referencedInPlaylists || old.isFavorite) {
                keepUnavailable += id
            } else {
                deleteCompletely += id
            }
        }

        if (keepUnavailable.isNotEmpty()) {
            markSongsUnavailable(keepUnavailable)
        }
        if (deleteCompletely.isNotEmpty()) {
            deleteSongsByIds(deleteCompletely)
        }

        removeSongIdsFromQueue(remainingMissingIds)
        return remainingMissingIds.size
    }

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
        if (song != null && !song.isAvailable && !song.isFavorite && countPlaylistReferencesForSong(songId) == 0) {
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
}

data class PlaylistLinkRow(
    val playlistId: Long,
    val sortOrder: Int
)
