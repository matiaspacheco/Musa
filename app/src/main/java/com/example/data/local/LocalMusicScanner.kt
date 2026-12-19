package com.example.data.local

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.core.config.AppConfig
import com.example.core.utils.FormatUtils
import com.example.data.database.SongEntity
import com.example.data.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class DuplicateGroup(
    val key: String,
    val songs: List<Track>
)

class LocalMusicScanner(private val context: Context) {

    private val artCacheDir: File by lazy {
        File(context.cacheDir, AppConfig.ARTWORK_CACHE_SUBDIR).apply { mkdirs() }
    }

    /**
     * Escaneo incremental de almacenamiento interno y tarjetas microSD vía MediaStore.
     * Reutiliza metadatos/portadas cacheados cuando tamaño y fecha de modificación no cambiaron.
     */
    suspend fun scanDeviceAudio(
        filterConfig: LibraryFilterConfig = LibraryFilterConfig(),
        existingById: Map<String, SongEntity> = emptyMap(),
        forceDeepMetadataRefresh: Boolean = false
    ): Result<List<SongEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            data class ScannedCandidate(
                val song: SongEntity,
                val dedupeKey: String?,
                val priority: Int
            )

            val candidates = mutableListOf<ScannedCandidate>()
            val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
            } else {
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
            }

            val projectionList = mutableListOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.ALBUM_ID,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.MIME_TYPE,
                MediaStore.Audio.Media.DATE_ADDED,
                MediaStore.Audio.Media.DATE_MODIFIED,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.IS_MUSIC,
                MediaStore.Audio.Media.IS_RINGTONE,
                MediaStore.Audio.Media.IS_ALARM,
                MediaStore.Audio.Media.IS_NOTIFICATION,
                MediaStore.Audio.Media.IS_PODCAST,
                @Suppress("DEPRECATION")
                MediaStore.Audio.Media.DATA
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                projectionList += MediaStore.Audio.Media.RELATIVE_PATH
                projectionList += MediaStore.Audio.Media.IS_PENDING
                projectionList += MediaStore.Audio.Media.IS_AUDIOBOOK
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                projectionList += MediaStore.Audio.Media.IS_TRASHED
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                projectionList += MediaStore.Audio.Media.IS_RECORDING
            }

            val baseAudioFilter = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 " +
                "OR ${MediaStore.Audio.Media.MIME_TYPE} LIKE 'audio/%' " +
                "OR ${MediaStore.Audio.Media.MIME_TYPE} = 'application/ogg')"
            val selection = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    "$baseAudioFilter AND ${MediaStore.Audio.Media.IS_TRASHED} = 0 AND ${MediaStore.Audio.Media.IS_PENDING} = 0"
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                    "$baseAudioFilter AND ${MediaStore.Audio.Media.IS_PENDING} = 0"
                else -> baseAudioFilter
            }
            val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

            context.contentResolver.query(
                collection,
                projectionList.toTypedArray(),
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val dateModifiedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_MODIFIED)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val isMusicCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                val isRingtoneCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_RINGTONE)
                val isAlarmCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_ALARM)
                val isNotificationCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_NOTIFICATION)
                val isPodcastCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_PODCAST)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else -1
                val pendingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_PENDING)
                } else -1
                val audiobookCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_AUDIOBOOK)
                } else -1
                val trashedCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_TRASHED)
                } else -1
                val recordingCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.IS_RECORDING)
                } else -1

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val durationMs = cursor.getLongSafe(durationCol)
                    val sizeBytes = cursor.getLongSafe(sizeCol)
                    if (sizeBytes <= 0L) continue

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    if (!isUriAccessible(contentUri.toString())) continue

                    val displayName = cursor.getStringSafe(displayNameCol)
                        ?: cursor.getStringSafe(dataCol)?.substringAfterLast('/')
                        ?: ""
                    val rawTitle = cursor.getStringSafe(titleCol)
                        ?.takeIf { it.isNotBlank() }
                        ?: displayName.substringBeforeLast('.').takeIf { it.isNotBlank() }
                        ?: "Pista $mediaId"
                    val mimeType = cursor.getStringSafe(mimeCol) ?: "audio/mpeg"
                    val relativePath = cursor.getStringSafe(relPathCol)
                    val fullPath = cursor.getStringSafe(dataCol)
                    val lastModified = cursor.getLongSafe(dateModifiedCol) * 1000L

                    val candidate = AudioCandidate(
                        mediaId = mediaId,
                        uri = contentUri.toString(),
                        displayName = displayName,
                        title = rawTitle,
                        relativePath = relativePath,
                        fullPath = fullPath,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        durationMs = durationMs,
                        isPending = cursor.getIntSafe(pendingCol) != 0,
                        isTrashed = cursor.getIntSafe(trashedCol) != 0,
                        isMusic = if (isMusicCol >= 0) cursor.getIntSafe(isMusicCol) != 0 else true,
                        isRingtone = cursor.getIntSafe(isRingtoneCol) != 0,
                        isAlarm = cursor.getIntSafe(isAlarmCol) != 0,
                        isNotification = cursor.getIntSafe(isNotificationCol) != 0,
                        isPodcast = cursor.getIntSafe(isPodcastCol) != 0,
                        isRecording = cursor.getIntSafe(recordingCol) != 0,
                        isAudiobook = cursor.getIntSafe(audiobookCol) != 0
                    )

                    val evaluation = LibraryAudioFilter.evaluate(candidate, filterConfig)
                    if (!evaluation.included) continue

                    val rawArtist = cursor.getStringSafe(artistCol)
                        ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                        ?: "Artista desconocido"
                    val rawAlbum = cursor.getStringSafe(albumCol)
                        ?.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                        ?: "Sin álbum"
                    val albumId = cursor.getLongSafe(albumIdCol)
                    val dateAdded = cursor.getLongSafe(dateAddedCol) * 1000L
                    val folderName = resolveFolderLabel(relativePath, fullPath)

                    val songId = "local_$mediaId"
                    val existing = existingById[songId]
                    val canReuseCache = !forceDeepMetadataRefresh &&
                        existing != null &&
                        existing.fileSizeBytes == sizeBytes &&
                        existing.lastModified > 0L &&
                        existing.lastModified == lastModified &&
                        existing.durationMs > 0L

                    val artUri = if (canReuseCache && !existing.artworkUri.isNullOrBlank() && isArtCacheValid(existing.artworkUri)) {
                        existing.artworkUri
                    } else {
                        resolveAlbumArtUri(contentUri, albumId, songId)
                    }

                    val audioSpecs = if (canReuseCache && existing.bitrateKbps > 0) {
                        AudioSpecs(
                            durationMs = if (durationMs > 0L) durationMs else existing.durationMs,
                            bitrateKbps = existing.bitrateKbps,
                            sampleRateHz = existing.sampleRateHz.ifZero(44100)
                        )
                    } else {
                        extractAudioSpecsSafe(contentUri)
                    }
                    val finalDuration = if (durationMs > 0L) durationMs else audioSpecs.durationMs

                    val song = SongEntity(
                        id = songId,
                        uri = contentUri.toString(),
                        title = rawTitle,
                        artist = rawArtist,
                        album = rawAlbum,
                        durationMs = finalDuration,
                        artworkUri = artUri,
                        localPath = fullPath,
                        folderName = folderName,
                        dateAdded = if (dateAdded > 0L) dateAdded else System.currentTimeMillis(),
                        lastModified = lastModified,
                        fileSizeBytes = sizeBytes,
                        bitrateKbps = audioSpecs.bitrateKbps,
                        sampleRateHz = audioSpecs.sampleRateHz,
                        mimeType = mimeType,
                        isAvailable = true
                    )

                    val baseFileKey = FormatUtils.normalizeKey(displayName.substringBeforeLast('.').ifBlank { rawTitle })
                    val dedupeKey = if (sizeBytes > 0L && finalDuration > 0L && baseFileKey.isNotBlank()) {
                        "$baseFileKey|$sizeBytes|${finalDuration / 1000L}"
                    } else null

                    candidates += ScannedCandidate(
                        song = song,
                        dedupeKey = dedupeKey,
                        priority = evaluation.folderPriority
                    )
                }
            }

            val sorted = candidates.sortedWith(
                compareBy<ScannedCandidate> { it.priority }
                    .thenBy { it.song.title.lowercase() }
            )

            val seenIds = HashSet<String>(sorted.size)
            val seenUris = HashSet<String>(sorted.size)
            val seenDedupeKeys = HashSet<String>(sorted.size)
            val uniqueSongs = ArrayList<SongEntity>(sorted.size)
            for (item in sorted) {
                if (!seenIds.add(item.song.id)) continue
                if (!seenUris.add(item.song.uri)) continue
                val dk = item.dedupeKey
                if (dk != null && !seenDedupeKeys.add(dk)) continue
                uniqueSongs += item.song
            }
            uniqueSongs
        }
    }

    suspend fun scanSafAllowedFolders(
        filterConfig: LibraryFilterConfig,
        existingById: Map<String, SongEntity> = emptyMap()
    ): List<SongEntity> = withContext(Dispatchers.IO) {
        val results = mutableListOf<SongEntity>()
        val treeUris = filterConfig.allowedFolders.filter { it.startsWith("content://") }
        for (treeUriStr in treeUris) {
            val treeUri = runCatching { Uri.parse(treeUriStr) }.getOrNull() ?: continue
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: continue
            val rootRel = LibraryAudioFilter.extractRelativePathFromSafTreeUri(treeUriStr) ?: ""
            collectSafTreeSongs(
                treeUri = treeUri,
                parentDocId = rootDocId,
                currentRelPath = rootRel,
                depth = 0,
                filterConfig = filterConfig,
                existingById = existingById,
                out = results
            )
        }
        results.distinctBy { it.id }
    }

    private fun collectSafTreeSongs(
        treeUri: Uri,
        parentDocId: String,
        currentRelPath: String,
        depth: Int,
        filterConfig: LibraryFilterConfig,
        existingById: Map<String, SongEntity>,
        out: MutableList<SongEntity>
    ) {
        if (depth > 5) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val docId = cursor.getStringSafe(idCol) ?: continue
                    val name = cursor.getStringSafe(nameCol) ?: continue
                    if (name.startsWith(".")) continue
                    val mime = cursor.getStringSafe(mimeCol) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        val subPath = if (currentRelPath.isBlank()) name else "$currentRelPath/$name"
                        collectSafTreeSongs(treeUri, docId, subPath, depth + 1, filterConfig, existingById, out)
                    } else {
                        val size = cursor.getLongSafe(sizeCol)
                        val modTime = cursor.getLongSafe(modCol)
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        val candidate = AudioCandidate(
                            uri = docUri.toString(),
                            displayName = name,
                            title = name.substringBeforeLast('.'),
                            relativePath = currentRelPath,
                            mimeType = mime.ifBlank { "audio/mpeg" },
                            sizeBytes = if (size > 0L) size else queryFileSize(docUri),
                            durationMs = 5000L,
                            isMusic = true
                        )
                        val evaluation = LibraryAudioFilter.evaluate(candidate, filterConfig)
                        if (evaluation.included) {
                            val expectedId = "saf_${docUri.toString().hashCode().toUInt()}"
                            val cached = existingById[expectedId]
                            val parsed = if (
                                cached != null &&
                                cached.fileSizeBytes == candidate.sizeBytes &&
                                modTime > 0L &&
                                cached.lastModified == modTime &&
                                cached.durationMs > 0L
                            ) {
                                cached.copy(
                                    folderName = resolveFolderLabel(currentRelPath, null),
                                    isAvailable = true
                                )
                            } else {
                                parseSafUri(
                                    uri = docUri,
                                    existingSong = cached,
                                    folderHint = resolveFolderLabel(currentRelPath, null),
                                    lastModifiedHint = modTime
                                )
                            }
                            if (parsed != null && (parsed.durationMs >= 1000L || parsed.fileSizeBytes >= 4096L)) {
                                out += parsed
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun importSafUris(uris: List<Uri>): Result<List<SongEntity>> = withContext(Dispatchers.IO) {
        runCatching {
            val imported = mutableListOf<SongEntity>()
            for (uri in uris.distinct()) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                val parsed = parseSafUri(uri, existingSong = null)
                if (parsed != null) {
                    imported += parsed
                }
            }
            imported.distinctBy { it.id }
        }
    }

    suspend fun validateExistingSafSong(
        existing: SongEntity,
        filterConfig: LibraryFilterConfig? = null
    ): SongEntity? = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(existing.uri) }.getOrNull() ?: return@withContext null
        if (!isUriAccessible(existing.uri)) return@withContext null
        if (filterConfig != null) {
            val displayName = queryDisplayName(uri) ?: "${existing.title}.mp3"
            val candidate = AudioCandidate(
                uri = existing.uri,
                displayName = displayName,
                title = existing.title,
                mimeType = existing.mimeType,
                sizeBytes = existing.fileSizeBytes.coerceAtLeast(1L),
                durationMs = existing.durationMs.coerceAtLeast(1000L),
                isMusic = true
            )
            val eval = LibraryAudioFilter.evaluate(candidate, filterConfig)
            if (!eval.included && eval.reason != FilterDecisionReason.NOT_RECOGNIZED_AS_MUSIC) {
                return@withContext null
            }
        }
        val currentSize = queryFileSize(uri)
        if (currentSize > 0L && currentSize == existing.fileSizeBytes && existing.durationMs > 0L) {
            return@withContext existing.copy(isAvailable = true)
        }
        parseSafUri(uri, existingSong = existing) ?: existing.copy(isAvailable = true)
    }

    fun isTrackAccessible(song: SongEntity): Boolean {
        if (!song.localPath.isNullOrBlank()) {
            val file = File(song.localPath)
            if (file.exists() && file.isFile && file.length() > 0L) return true
        }
        return isUriAccessible(song.uri)
    }

    fun isUriAccessible(uriString: String): Boolean {
        if (uriString.isBlank()) return false
        if (uriString.startsWith("/")) {
            val f = File(uriString)
            return f.exists() && f.isFile && f.length() > 0L
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        return when (uri.scheme?.lowercase()) {
            "file" -> {
                val path = uri.path ?: return false
                val f = File(path)
                f.exists() && f.isFile && f.length() > 0L
            }
            "content" -> {
                try {
                    context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                        afd.length != 0L
                    } ?: false
                } catch (_: Throwable) {
                    false
                }
            }
            else -> false
        }
    }

    private fun isArtCacheValid(artUri: String): Boolean {
        return if (artUri.startsWith("file://")) {
            val path = Uri.parse(artUri).path ?: return false
            val f = File(path)
            f.exists() && f.length() > 0L
        } else {
            true
        }
    }

    private fun parseSafUri(
        uri: Uri,
        existingSong: SongEntity?,
        folderHint: String? = null,
        lastModifiedHint: Long = 0L
    ): SongEntity? {
        if (!isUriAccessible(uri.toString())) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val fallbackName = queryDisplayName(uri) ?: "Audio importado"
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.takeIf { it.isNotBlank() }
                ?: fallbackName.substringBeforeLast('.')
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.takeIf { it.isNotBlank() }
                ?: "Artista local"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.takeIf { it.isNotBlank() }
                ?: "Archivos importados"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val bitrateKbps = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                ?.toIntOrNull() ?: 0) / 1000
            val sampleRateHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                    ?.toIntOrNull() ?: 44100
            } else {
                44100
            }
            val mimeType = context.contentResolver.getType(uri)
                ?: retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
                ?: "audio/mpeg"

            val songId = existingSong?.id ?: "saf_${uri.toString().hashCode().toUInt()}"
            val embeddedArt = retriever.embeddedPicture
            val artUri = if (embeddedArt != null && embeddedArt.isNotEmpty()) {
                saveEmbeddedArtwork(songId, embeddedArt)
            } else {
                existingSong?.artworkUri
            }
            val fileSize = queryFileSize(uri)
            val folder = folderHint
                ?: existingSong?.folderName
                ?: resolveFolderLabel(LibraryAudioFilter.extractRelativePathFromSafTreeUri(uri.toString()), null)

            SongEntity(
                id = songId,
                uri = uri.toString(),
                title = title,
                artist = artist,
                album = album,
                durationMs = durationMs,
                artworkUri = artUri,
                folderName = folder,
                isFavorite = existingSong?.isFavorite ?: false,
                playCount = existingSong?.playCount ?: 0,
                lastPlayedAt = existingSong?.lastPlayedAt ?: 0L,
                dateAdded = existingSong?.dateAdded ?: System.currentTimeMillis(),
                lastModified = if (lastModifiedHint > 0L) lastModifiedHint else existingSong?.lastModified ?: 0L,
                fileSizeBytes = fileSize,
                bitrateKbps = bitrateKbps,
                sampleRateHz = sampleRateHz,
                mimeType = mimeType,
                isAvailable = true
            )
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun findDuplicates(tracks: List<Track>): List<DuplicateGroup> {
        return tracks
            .filter { it.isAvailable }
            .groupBy { track ->
                val titleKey = FormatUtils.normalizeKey(track.title)
                val artistKey = FormatUtils.normalizeKey(track.artist)
                val durationBucket = (track.durationMs / 2000L)
                "$titleKey|$artistKey|$durationBucket"
            }
            .filter { it.value.size > 1 }
            .map { (key, list) -> DuplicateGroup(key = key, songs = list) }
    }

    private fun resolveFolderLabel(relativePath: String?, fullPath: String?): String {
        val rawDir = when {
            !relativePath.isNullOrBlank() -> relativePath.replace('\\', '/').trim('/')
            !fullPath.isNullOrBlank() -> fullPath.replace('\\', '/').substringBeforeLast('/', "").trim('/')
            else -> ""
        }
        if (rawDir.isBlank()) return "Almacenamiento local"
        val isSdCard = fullPath != null &&
            fullPath.startsWith("/storage/") &&
            !fullPath.startsWith("/storage/emulated/")
        val lastSeg = rawDir.substringAfterLast('/').trim().ifBlank { "Música" }
        return if (isSdCard) "SD · $lastSeg" else lastSeg
    }

    private fun resolveAlbumArtUri(contentUri: Uri, albumId: Long, songId: String): String? {
        val cached = File(artCacheDir, "$songId.jpg")
        if (cached.exists() && cached.length() > 0L) {
            return Uri.fromFile(cached).toString()
        }
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, contentUri)
            val bytes = retriever.embeddedPicture
            if (bytes != null && bytes.isNotEmpty()) {
                return saveEmbeddedArtwork(songId, bytes)
            }
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }
        return if (albumId > 0L) {
            ContentUris.withAppendedId(
                Uri.parse("content://media/external/audio/albumart"),
                albumId
            ).toString()
        } else {
            null
        }
    }

    private fun saveEmbeddedArtwork(songId: String, bytes: ByteArray): String? {
        return runCatching {
            val outFile = File(artCacheDir, "$songId.jpg")
            FileOutputStream(outFile).use { it.write(bytes) }
            Uri.fromFile(outFile).toString()
        }.getOrNull()
    }

    private data class AudioSpecs(
        val durationMs: Long = 0L,
        val bitrateKbps: Int = 0,
        val sampleRateHz: Int = 44100
    )

    private fun extractAudioSpecsSafe(contentUri: Uri): AudioSpecs {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, contentUri)
            val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val bitrate = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0) / 1000
            val sampleRate = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 44100
            } else {
                44100
            }
            AudioSpecs(durationMs = dur, bitrateKbps = bitrate, sampleRateHz = sampleRate)
        } catch (_: Throwable) {
            AudioSpecs()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
        }.getOrNull()
    }

    private fun queryFileSize(uri: Uri): Long {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { c ->
                    if (c.moveToFirst()) c.getLong(0) else 0L
                } ?: 0L
        }.getOrDefault(0L)
    }

    private fun Int.ifZero(fallback: Int): Int = if (this == 0) fallback else this

    private fun Cursor.getStringSafe(col: Int): String? {
        if (col < 0 || isNull(col)) return null
        return runCatching { getString(col) }.getOrNull()
    }

    private fun Cursor.getLongSafe(col: Int): Long {
        if (col < 0 || isNull(col)) return 0L
        return runCatching { getLong(col) }.getOrDefault(0L)
    }

    private fun Cursor.getIntSafe(col: Int): Int {
        if (col < 0 || isNull(col)) return 0
        return runCatching { getInt(col) }.getOrDefault(0)
    }
}
