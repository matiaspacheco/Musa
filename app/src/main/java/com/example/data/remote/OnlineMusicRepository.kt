package com.example.data.remote

import com.example.core.config.AppConfig
import com.example.data.model.CustomRadioValidationResult
import com.example.data.model.OnlineTrackResult
import com.example.data.model.RadioSearchFilter
import com.example.data.model.TrackSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ProtocolException
import java.net.URI
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

class OnlineMusicRepository(
    private val baseMirrors: List<String> = listOf(
        AppConfig.RADIO_BROWSER_BASE_URL,
        "https://at1.api.radio-browser.info/",
        "https://nl1.api.radio-browser.info/"
    )
) {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "${AppConfig.APP_NAME}/1.0.4 (Android Music Player)")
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
     * Búsqueda avanzada de emisoras de radio online mediante Radio Browser API
     * con soporte de nombre, país, ciudad/región, género/categoría e idioma.
     */
    suspend fun searchRadioStations(filter: RadioSearchFilter): Result<List<OnlineTrackResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyStr = executeAcrossMirrors { baseUrl -> buildRadioSearchUrl(baseUrl, filter) }
            parseRadioBrowserJson(bodyStr)
        }
    }

    suspend fun searchRadioStations(query: String): Result<List<OnlineTrackResult>> =
        searchRadioStations(RadioSearchFilter(query = query))

    suspend fun fetchPopularRadioStations(limit: Int = 30): Result<List<OnlineTrackResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyStr = executeAcrossMirrors { baseUrl -> "${baseUrl}json/stations/topclick/$limit" }
            parseRadioBrowserJson(bodyStr)
        }
    }

    suspend fun fetchRecommendedRadioStations(limit: Int = 30): Result<List<OnlineTrackResult>> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyStr = executeAcrossMirrors { baseUrl -> "${baseUrl}json/stations/topvote/$limit" }
            parseRadioBrowserJson(bodyStr)
        }
    }

    fun buildRadioSearchUrl(baseUrl: String, filter: RadioSearchFilter): String {
        val cleanBase = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        if (!filter.hasAnyFilter) {
            return "${cleanBase}json/stations/topclick/30"
        }
        val params = mutableListOf<String>()
        if (filter.query.isNotBlank()) {
            params += "name=${URLEncoder.encode(filter.query.trim(), "UTF-8")}"
        }
        if (filter.country.isNotBlank()) {
            params += "country=${URLEncoder.encode(filter.country.trim(), "UTF-8")}"
        }
        if (filter.city.isNotBlank()) {
            params += "state=${URLEncoder.encode(filter.city.trim(), "UTF-8")}"
        }
        val effectiveGenre = filter.genre.trim().ifBlank { filter.category?.tagQuery.orEmpty() }
        if (effectiveGenre.isNotBlank()) {
            params += "tag=${URLEncoder.encode(effectiveGenre.lowercase(Locale.ROOT), "UTF-8")}"
        }
        if (filter.language.isNotBlank()) {
            params += "language=${URLEncoder.encode(filter.language.trim().lowercase(Locale.ROOT), "UTF-8")}"
        }
        params += "limit=40"
        params += "hidebroken=true"
        params += "order=clickcount"
        params += "reverse=true"
        return "${cleanBase}json/stations/search?${params.joinToString("&")}"
    }

    fun parseRadioBrowserJson(jsonStr: String): List<OnlineTrackResult> {
        val arr = JSONArray(jsonStr)
        val list = mutableListOf<OnlineTrackResult>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val streamUrl = obj.optString("url_resolved").ifBlank { obj.optString("url") }.trim()
            if (streamUrl.isBlank() || (!streamUrl.startsWith("http://", ignoreCase = true) && !streamUrl.startsWith("https://", ignoreCase = true))) {
                continue
            }
            if (!validateCustomRadioUrlSyntax(streamUrl).isValid) {
                continue
            }

            val uuid = obj.optString("stationuuid").ifBlank { streamUrl.hashCode().toUInt().toString() }
            val name = obj.optString("name", "Radio Online").trim().ifBlank { "Radio Online" }
            val country = obj.optString("country", "").trim()
            val state = obj.optString("state", "").trim()
            val tags = obj.optString("tags", "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .take(3)
                .joinToString(", ")
            val language = obj.optString("language", "").trim()
            val codec = obj.optString("codec", "MP3").trim().ifBlank { "STREAM" }
            val bitrate = obj.optInt("bitrate", 0)
            val favicon = obj.optString("favicon", "").trim()
                .takeIf { it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true) }

            val subtitleParts = listOfNotNull(
                country.ifBlank { null },
                state.ifBlank { null },
                tags.ifBlank { null }
            )

            list += OnlineTrackResult(
                id = "radio_$uuid",
                title = name,
                artist = subtitleParts.joinToString(" • ").ifBlank { "Radio en vivo" },
                album = "Radio Online",
                streamUrl = streamUrl,
                artworkUrl = favicon,
                durationMs = 0L,
                sourceType = TrackSourceType.RADIO_LIVE,
                licenseName = "Emisión en directo",
                formatLabel = if (bitrate > 0) "$codec ${bitrate}kbps" else codec,
                isDownloadAllowed = false,
                country = country,
                city = state,
                genre = tags,
                language = language
            )
        }
        return list.distinctBy { it.streamUrl }
    }

    /**
     * Valida sintácticamente URLs de streaming para aceptar enlaces de audio HTTP/HTTPS
     * y rechazar páginas web o enlaces no reproducibles.
     */
    fun validateCustomRadioUrlSyntax(rawUrl: String): CustomRadioValidationResult {
        val clean = rawUrl.trim()
        if (clean.isBlank()) {
            return CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "Ingresa la URL del stream de radio."
            )
        }
        val uri = runCatching { URI(clean) }.getOrNull()
            ?: return CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "La URL tiene un formato inválido."
            )

        val scheme = uri.scheme?.lowercase(Locale.ROOT).orEmpty()
        if (scheme != "http" && scheme != "https") {
            return CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "La URL debe comenzar con http:// o https://."
            )
        }

        val host = uri.host?.lowercase(Locale.ROOT).orEmpty()
        if (host.isBlank() || (!host.contains('.') && host != "localhost")) {
            return CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "Ingresa un servidor o dominio válido."
            )
        }

        if (BLOCKED_WEB_HOSTS.any { host == it || host.endsWith(".$it") }) {
            return CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "Este enlace pertenece a una página web y no a un stream de audio directo."
            )
        }

        val pathLower = uri.path?.lowercase(Locale.ROOT).orEmpty()
        if (NON_STREAM_EXTENSIONS.any { pathLower.endsWith(it) }) {
            return CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "El enlace apunta a una página o archivo web no reproducible como radio."
            )
        }

        return CustomRadioValidationResult(
            isValid = true,
            normalizedUrl = clean
        )
    }

    /**
     * Valida una URL de radio personalizada combinando reglas sintácticas y verificación HTTP real
     * de cabeceras cuando `probeNetwork = true` (rechazando text/html o errores HTTP).
     */
    suspend fun validateCustomRadioStream(
        rawUrl: String,
        probeNetwork: Boolean = true
    ): CustomRadioValidationResult = withContext(Dispatchers.IO) {
        val syntax = validateCustomRadioUrlSyntax(rawUrl)
        if (!syntax.isValid || !probeNetwork) {
            return@withContext syntax
        }

        val clean = syntax.normalizedUrl
        val request = Request.Builder()
            .url(clean)
            .header("Icy-MetaData", "1")
            .header("Range", "bytes=0-1023")
            .get()
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                val contentType = response.header("Content-Type")?.lowercase(Locale.ROOT)?.substringBefore(';')?.trim()
                val hasIcyHeaders = response.headers.names().any { it.startsWith("icy-", ignoreCase = true) }

                if (!response.isSuccessful) {
                    return@use CustomRadioValidationResult(
                        isValid = false,
                        normalizedUrl = clean,
                        detectedContentType = contentType,
                        errorMessage = "El servidor respondió HTTP ${response.code}. Verifica la URL del stream."
                    )
                }

                val isWebDocument = contentType != null && (
                    contentType.startsWith("text/html") ||
                        contentType.startsWith("application/xhtml") ||
                        contentType.startsWith("text/javascript") ||
                        contentType.startsWith("application/javascript") ||
                        contentType.startsWith("image/") ||
                        contentType.startsWith("application/pdf")
                    )

                if (isWebDocument && !hasIcyHeaders) {
                    return@use CustomRadioValidationResult(
                        isValid = false,
                        normalizedUrl = clean,
                        detectedContentType = contentType,
                        errorMessage = "El enlace devuelve una página web ($contentType) en lugar de audio en streaming."
                    )
                }

                CustomRadioValidationResult(
                    isValid = true,
                    normalizedUrl = clean,
                    detectedContentType = contentType
                )
            }
        } catch (proto: ProtocolException) {
            // Servidores Shoutcast v1 antiguos responden "ICY 200 OK" en lugar de HTTP/1.x
            if (proto.message?.contains("ICY", ignoreCase = true) == true) {
                CustomRadioValidationResult(
                    isValid = true,
                    normalizedUrl = clean,
                    detectedContentType = "audio/mpeg"
                )
            } else {
                CustomRadioValidationResult(
                    isValid = false,
                    normalizedUrl = clean,
                    errorMessage = "Respuesta incompatible del servidor de radio."
                )
            }
        } catch (_: IOException) {
            CustomRadioValidationResult(
                isValid = false,
                normalizedUrl = clean,
                errorMessage = "No se pudo conectar al enlace. Comprueba tu conexión o verifica la URL."
            )
        }
    }

    private fun executeAcrossMirrors(urlBuilder: (String) -> String): String {
        var lastError: Throwable? = null
        for (mirror in baseMirrors) {
            try {
                return executeGet(urlBuilder(mirror))
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("No se pudo conectar con los servidores de Radio Online")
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

    companion object {
        private val BLOCKED_WEB_HOSTS = setOf(
            "youtube.com",
            "youtu.be",
            "music.youtube.com",
            "open.spotify.com",
            "spotify.com",
            "music.apple.com",
            "facebook.com",
            "instagram.com",
            "tiktok.com",
            "twitter.com",
            "x.com",
            "google.com",
            "wikipedia.org"
        )

        private val NON_STREAM_EXTENSIONS = listOf(
            ".html", ".htm", ".xhtml", ".php", ".asp", ".aspx", ".jsp",
            ".pdf", ".png", ".jpg", ".jpeg", ".webp", ".gif", ".svg",
            ".mp4", ".mkv", ".avi", ".mov", ".zip", ".rar"
        )
    }
}
