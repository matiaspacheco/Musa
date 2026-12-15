package com.example.data.downloads

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.example.core.config.AppConfig
import com.example.data.database.DownloadEntity
import com.example.data.database.MusaDao
import com.example.data.database.SongEntity
import com.example.data.model.DownloadStatus
import com.example.data.model.OnlineTrackResult
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class DownloadManagerRepository(
    private val context: Context,
    private val dao: MusaDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    fun getDownloadsDirectory(): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        return File(base, AppConfig.DOWNLOADS_SUBDIR).apply { mkdirs() }
    }

    fun calculateDownloadsSizeBytes(): Long {
        val dir = getDownloadsDirectory()
        return dir.listFiles()?.sumOf { it.length() } ?: 0L
    }

    fun enqueueDownload(item: OnlineTrackResult) {
        if (!item.isDownloadAllowed) return
        val downloadId = "dl_${item.id}"
        activeJobs[downloadId]?.cancel()

        val safeFileName = "${item.title}_${item.id}"
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .take(64)
        val extension = when {
            item.streamUrl.endsWith(".flac", ignoreCase = true) -> ".flac"
            item.streamUrl.endsWith(".ogg", ignoreCase = true) -> ".ogg"
            else -> ".mp3"
        }
        val targetFile = File(getDownloadsDirectory(), "$safeFileName$extension")

        val job = scope.launch {
            dao.upsertDownload(
                DownloadEntity(
                    id = downloadId,
                    songId = item.id,
                    title = item.title,
                    artist = item.artist,
                    artworkUrl = item.artworkUrl,
                    url = item.streamUrl,
                    status = DownloadStatus.DOWNLOADING.name,
                    progress = 0f,
                    bytesDownloaded = 0L,
                    totalBytes = 0L,
                    localFilePath = targetFile.absolutePath
                )
            )

            try {
                val request = Request.Builder()
                    .url(item.streamUrl)
                    .header("User-Agent", "${AppConfig.APP_NAME}/1.0")
                    .build()

                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Sin datos de audio")
                    val totalBytes = body.contentLength()
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastEmit = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(targetFile).use { output ->
                            while (true) {
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 180L) {
                                    lastEmit = now
                                    val progress = if (totalBytes > 0L) {
                                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    dao.upsertDownload(
                                        DownloadEntity(
                                            id = downloadId,
                                            songId = item.id,
                                            title = item.title,
                                            artist = item.artist,
                                            artworkUrl = item.artworkUrl,
                                            url = item.streamUrl,
                                            status = DownloadStatus.DOWNLOADING.name,
                                            progress = progress,
                                            bytesDownloaded = downloaded,
                                            totalBytes = totalBytes,
                                            localFilePath = targetFile.absolutePath
                                        )
                                    )
                                }
                            }
                        }
                    }

                    val finalSize = targetFile.length()
                    dao.upsertDownload(
                        DownloadEntity(
                            id = downloadId,
                            songId = item.id,
                            title = item.title,
                            artist = item.artist,
                            artworkUrl = item.artworkUrl,
                            url = item.streamUrl,
                            status = DownloadStatus.COMPLETED.name,
                            progress = 1f,
                            bytesDownloaded = finalSize,
                            totalBytes = finalSize,
                            localFilePath = targetFile.absolutePath
                        )
                    )

                    val songEntity = SongEntity(
                        id = item.id,
                        uri = Uri.fromFile(targetFile).toString(),
                        title = item.title,
                        artist = item.artist,
                        album = item.album,
                        durationMs = item.durationMs,
                        artworkUri = item.artworkUrl,
                        sourceType = TrackSourceType.DOWNLOADED.name,
                        remoteUrl = item.streamUrl,
                        localPath = targetFile.absolutePath,
                        isDownloaded = true,
                        fileSizeBytes = finalSize,
                        mimeType = if (extension == ".flac") "audio/flac" else "audio/mpeg",
                        licenseName = item.licenseName
                    )
                    dao.upsertSong(songEntity)
                }
            } catch (_: CancellationException) {
                targetFile.delete()
                dao.upsertDownload(
                    DownloadEntity(
                        id = downloadId,
                        songId = item.id,
                        title = item.title,
                        artist = item.artist,
                        artworkUrl = item.artworkUrl,
                        url = item.streamUrl,
                        status = DownloadStatus.CANCELLED.name,
                        progress = 0f,
                        bytesDownloaded = 0L,
                        totalBytes = 0L,
                        localFilePath = null
                    )
                )
            } catch (t: Throwable) {
                targetFile.delete()
                dao.upsertDownload(
                    DownloadEntity(
                        id = downloadId,
                        songId = item.id,
                        title = item.title,
                        artist = item.artist,
                        artworkUrl = item.artworkUrl,
                        url = item.streamUrl,
                        status = DownloadStatus.FAILED.name,
                        progress = 0f,
                        bytesDownloaded = 0L,
                        totalBytes = 0L,
                        localFilePath = null,
                        errorMessage = t.message ?: "Error al descargar archivo"
                    )
                )
            } finally {
                activeJobs.remove(downloadId)
            }
        }
        activeJobs[downloadId] = job
    }

    fun cancelDownload(downloadId: String) {
        activeJobs[downloadId]?.cancel()
    }

    suspend fun retryDownload(downloadId: String) {
        val existing = dao.getDownloadById(downloadId) ?: return
        enqueueDownload(
            OnlineTrackResult(
                id = existing.songId,
                title = existing.title,
                artist = existing.artist,
                album = "Descargas MUSA",
                streamUrl = existing.url,
                artworkUrl = existing.artworkUrl,
                durationMs = 0L,
                sourceType = TrackSourceType.ARCHIVE_ORG,
                licenseName = "Descarga autorizada",
                formatLabel = "MP3",
                isDownloadAllowed = true
            )
        )
    }

    suspend fun deleteDownload(downloadId: String) {
        activeJobs[downloadId]?.cancel()
        val existing = dao.getDownloadById(downloadId)
        existing?.localFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        if (existing != null) {
            dao.deleteSongById(existing.songId)
        }
        dao.deleteDownload(downloadId)
    }
}
