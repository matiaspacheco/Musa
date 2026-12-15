package com.example.data.remote

import com.example.core.config.AppConfig
import com.example.data.model.OnlineTrackResult
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class OnlineMusicRepository {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "${AppConfig.APP_NAME}/1.0 (Android Music Player)")
                .build()
            chain.proceed(req)
        }
        .build()

    /**
     * Busca música gratuita y legal bajo licencias Creative Commons / Dominio Público
     * en Internet Archive (archive.org).
     */
    suspend fun searchInternetArchive(query: String): Result<List<OnlineTrackResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanQuery = query.trim().ifBlank { "ambient electronic acoustic" }
            val encodedQ = URLEncoder.encode(
                "($cleanQuery) AND mediatype:(audio) AND (collection:(netlabels) OR collection:(opensource_audio) OR collection:(freemusicarchive) OR collection:(audio_music))",
                "UTF-8"
            )
            val url = "${AppConfig.INTERNET_ARCHIVE_BASE_URL}advancedsearch.php?q=$encodedQ" +
                "&fl[]=identifier,title,creator,licenseurl,downloads" +
                "&sort[]=downloads+desc&rows=16&page=1&output=json"

            val bodyStr = executeGet(url)
            val root = JSONObject(bodyStr)
            val docs = root.optJSONObject("response")?.optJSONArray("docs") ?: JSONArray()

            val results = mutableListOf<OnlineTrackResult>()
            val limit = minOf(docs.length(), 10)
            for (i in 0 until limit) {
                val doc = docs.optJSONObject(i) ?: continue
                val identifier = doc.optString("identifier")
                if (identifier.isBlank()) continue
                val docTitle = doc.optString("title", identifier)
                val creator = parseCreator(doc.opt("creator"))
                val licenseUrl = doc.optString("licenseurl", "")

                val itemMeta = fetchArchiveItemAudio(identifier, docTitle, creator, licenseUrl)
                if (itemMeta != null) {
                    results += itemMeta
                }
            }
            results
        }
    }

    private fun fetchArchiveItemAudio(
        identifier: String,
        fallbackTitle: String,
        fallbackArtist: String,
        docLicenseUrl: String
    ): OnlineTrackResult? {
        return runCatching {
            val metaStr = executeGet("${AppConfig.INTERNET_ARCHIVE_BASE_URL}metadata/$identifier")
            val metaJson = JSONObject(metaStr)
            val metadataObj = metaJson.optJSONObject("metadata")
            val files = metaJson.optJSONArray("files") ?: return null

            val effectiveLicense = docLicenseUrl.ifBlank {
                metadataObj?.optString("licenseurl", "").orEmpty()
            }
            val downloadAllowed = effectiveLicense.contains("creativecommons.org", ignoreCase = true) ||
                effectiveLicense.contains("publicdomain", ignoreCase = true) ||
                metadataObj?.optString("collection", "").orEmpty().contains("opensource_audio", ignoreCase = true) ||
                metadataObj?.optString("collection", "").orEmpty().contains("netlabels", ignoreCase = true)

            var chosenFile: JSONObject? = null
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name", "")
                val format = f.optString("format", "")
                if (name.endsWith(".mp3", ignoreCase = true) || format.contains("MP3", ignoreCase = true)) {
                    chosenFile = f
                    break
                }
                if (chosenFile == null && (name.endsWith(".ogg", ignoreCase = true) || name.endsWith(".flac", ignoreCase = true))) {
                    chosenFile = f
                }
            }

            val fileObj = chosenFile ?: return null
            val fileName = fileObj.optString("name")
            if (fileName.isBlank()) return null

            val encodedFile = URLEncoder.encode(fileName, "UTF-8").replace("+", "%20")
            val streamUrl = "https://archive.org/download/$identifier/$encodedFile"
            val artUrl = "https://archive.org/services/img/$identifier"
            val trackTitle = fileObj.optString("title").takeIf { it.isNotBlank() } ?: fallbackTitle
            val trackArtist = fileObj.optString("artist").takeIf { it.isNotBlank() } ?: fallbackArtist
            val album = fileObj.optString("album").takeIf { it.isNotBlank() }
                ?: metadataObj?.optString("title").orEmpty().ifBlank { "Internet Archive" }
            val durationSec = fileObj.optString("length").toDoubleOrNull() ?: 0.0
            val formatLabel = fileObj.optString("format", "MP3")

            OnlineTrackResult(
                id = "archive_${identifier}_${fileName.hashCode().toUInt()}",
                title = trackTitle,
                artist = trackArtist,
                album = album,
                streamUrl = streamUrl,
                artworkUrl = artUrl,
                durationMs = (durationSec * 1000.0).toLong().coerceAtLeast(0L),
                sourceType = TrackSourceType.ARCHIVE_ORG,
                licenseName = if (effectiveLicense.isNotBlank()) "Creative Commons / Dominio Público" else "Audio abierto (Archive.org)",
                formatLabel = formatLabel,
                isDownloadAllowed = downloadAllowed
            )
        }.getOrNull()
    }

    /**
     * Busca emisoras de radio online legales mediante la API pública de Radio Browser.
     */
    suspend fun searchRadioStations(query: String): Result<List<OnlineTrackResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            val url = if (clean.isBlank()) {
                "${AppConfig.RADIO_BROWSER_BASE_URL}json/stations/topclick/20"
            } else {
                val encoded = URLEncoder.encode(clean, "UTF-8")
                "${AppConfig.RADIO_BROWSER_BASE_URL}json/stations/search?name=$encoded&limit=20&hidebroken=true&order=clickcount&reverse=true"
            }

            val bodyStr = executeGet(url)
            val arr = JSONArray(bodyStr)
            val list = mutableListOf<OnlineTrackResult>()

            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val streamUrl = obj.optString("url_resolved").ifBlank { obj.optString("url") }
                if (streamUrl.isBlank() || (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://"))) {
                    continue
                }
                val uuid = obj.optString("stationuuid", streamUrl.hashCode().toString())
                val name = obj.optString("name", "Radio Online").trim()
                val country = obj.optString("country", "").ifBlank { "Radio en vivo" }
                val tags = obj.optString("tags", "")
                val codec = obj.optString("codec", "MP3").ifBlank { "STREAM" }
                val bitrate = obj.optInt("bitrate", 0)
                val favicon = obj.optString("favicon", "").takeIf { it.startsWith("http") }

                list += OnlineTrackResult(
                    id = "radio_$uuid",
                    title = name,
                    artist = if (tags.isNotBlank()) "$country • ${tags.take(32)}" else country,
                    album = "Radio Online",
                    streamUrl = streamUrl,
                    artworkUrl = favicon,
                    durationMs = 0L,
                    sourceType = TrackSourceType.RADIO_LIVE,
                    licenseName = "Emisión en directo",
                    formatLabel = if (bitrate > 0) "$codec ${bitrate}kbps" else codec,
                    isDownloadAllowed = false
                )
            }
            list
        }
    }

    private fun parseCreator(raw: Any?): String {
        return when (raw) {
            is String -> raw.ifBlank { "Artista independiente" }
            is JSONArray -> raw.optString(0, "Artista independiente")
            else -> "Artista independiente"
        }
    }

    private fun executeGet(url: String): String {
        val request = Request.Builder().url(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Error de red HTTP ${response.code}")
            }
            return response.body?.string() ?: throw IllegalStateException("Respuesta vacía del servidor")
        }
    }
}
