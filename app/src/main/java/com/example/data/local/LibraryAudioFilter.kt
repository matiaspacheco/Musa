package com.example.data.local

import android.net.Uri
import java.text.Normalizer
import java.util.Locale

data class LibraryFilterConfig(
    val excludeWhatsApp: Boolean = true,
    val excludeTelegram: Boolean = true,
    val excludeRecordings: Boolean = true,
    val excludeNotificationsAndTones: Boolean = true,
    val includePodcasts: Boolean = false,
    val includeOgg: Boolean = true,
    val includeOpus: Boolean = true,
    val customExcludedFolders: Set<String> = emptySet(),
    val allowedFolders: Set<String> = emptySet()
)

data class AudioCandidate(
    val mediaId: Long = 0L,
    val uri: String,
    val displayName: String,
    val title: String = "",
    val relativePath: String? = null,
    val fullPath: String? = null,
    val mimeType: String = "audio/mpeg",
    val sizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val isPending: Boolean = false,
    val isTrashed: Boolean = false,
    val isMusic: Boolean = true,
    val isRingtone: Boolean = false,
    val isAlarm: Boolean = false,
    val isNotification: Boolean = false,
    val isPodcast: Boolean = false,
    val isRecording: Boolean = false,
    val isAudiobook: Boolean = false
)

enum class FilterDecisionReason {
    INCLUDED,
    TRASHED_OR_PENDING,
    EMPTY_OR_CORRUPT,
    HIDDEN_OR_TEMP_FILE,
    UNSUPPORTED_MIME_OR_VOICE_CODEC,
    EXCLUDED_SYSTEM_OR_CACHE_FOLDER,
    EXCLUDED_WHATSAPP,
    EXCLUDED_TELEGRAM,
    EXCLUDED_RECORDINGS,
    EXCLUDED_NOTIFICATIONS_TONES,
    EXCLUDED_PODCAST,
    EXCLUDED_CUSTOM_FOLDER,
    EXCLUDED_VOICE_NOTE_PATTERN,
    EXCLUDED_OGG_SETTING,
    EXCLUDED_OPUS_SETTING,
    NOT_RECOGNIZED_AS_MUSIC
}

data class FilterEvaluation(
    val included: Boolean,
    val reason: FilterDecisionReason,
    val folderPriority: Int = 3
)

object LibraryAudioFilter {

    val DEFAULT_MUSIC_FOLDERS = listOf("Music/", "Download/", "Música/", "Albums/", "Artists/")

    private val PRIORITIZED_PRIMARY_ROOTS = setOf("music", "musica", "albums", "artists")
    private val PRIORITIZED_DOWNLOAD_ROOTS = setOf("download", "downloads")

    private val ALWAYS_EXCLUDED_PATH_PREFIXES = listOf(
        "android/data",
        "android/obb",
        "system/media/audio",
        "media/audio"
    )

    private val CACHE_AND_TEMP_SEGMENTS = setOf(
        "cache",
        ".cache",
        "tmp",
        "temp",
        ".tmp",
        ".temp",
        "thumbnails",
        ".thumbnails",
        "trash",
        ".trash",
        ".trashed",
        "lost.dir",
        "exo_cache",
        "audio_cache"
    )

    private val WHATSAPP_SEGMENTS = setOf(
        "whatsapp",
        "whatsapp audio",
        "whatsapp voice notes",
        "whatsapp documents",
        "whatsapp business",
        "whatsapp business audio",
        "whatsapp business voice notes",
        "whatsapp business documents",
        "com.whatsapp",
        "com.whatsapp.w4b"
    )

    private val TELEGRAM_SEGMENTS = setOf(
        "telegram",
        "telegram audio",
        "telegram documents",
        "telegram video",
        "org.telegram.messenger",
        "org.thunderdog.challegram"
    )

    private val OTHER_MESSAGING_APP_SEGMENTS = setOf(
        "viber",
        "signal",
        "messenger",
        "wechat",
        "line",
        "discord",
        "slack",
        "snapchat",
        "skype",
        "tiktok",
        "instagram",
        "com.facebook.orca",
        "com.viber.voip",
        "org.thoughtcrime.securesms",
        "com.discord",
        "jp.naver.line.android"
    )

    private val RECORDING_SEGMENTS = setOf(
        "recordings",
        "recording",
        "grabaciones",
        "grabacion",
        "sound_recorder",
        "soundrecorder",
        "voice recorder",
        "voicerecorder",
        "voice_recorder",
        "audiorecorders",
        "audio_recorder",
        "callrecordings",
        "call recordings",
        "call_recordings",
        "voice memos",
        "voicememos",
        "whatsapp voice notes",
        "whatsapp business voice notes"
    )

    private val NOTIFICATION_TONE_SEGMENTS = setOf(
        "notifications",
        "notificaciones",
        "ringtones",
        "tonos",
        "alarms",
        "alarmas"
    )

    private val PODCAST_SEGMENTS = setOf("podcasts", "podcast")

    private val TEMP_OR_INCOMPLETE_EXTENSIONS = setOf(
        "tmp", "temp", "part", "crdownload", "download", "partial", "incomplete",
        "bak", "cache", "exo", "nomedia", "lock", "lck"
    )

    private val SUPPORTED_AUDIO_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "oga", "opus",
        "wma", "alac", "aiff", "aif", "weba", "mka", "mp4"
    )

    private val VOICE_CODEC_EXTENSIONS = setOf("amr", "awb", "3gp", "3gpp", "qcp", "spx")

    private val WHATSAPP_PTT_REGEX = Regex("""^ptt-\d{6,}-wa\d+.*""", RegexOption.IGNORE_CASE)
    private val WHATSAPP_AUD_REGEX = Regex("""^aud-\d{6,}-wa\d+.*""", RegexOption.IGNORE_CASE)
    private val TELEGRAM_VN_REGEX = Regex("""^audio_\d+@\d{2}-\d{2}-\d{4}.*""", RegexOption.IGNORE_CASE)
    private val GENERIC_VOICE_NOTE_REGEX = Regex(
        """^(vn|voicenote|voice_note|nota_de_voz|notadevoz|grabacion|grabación|recording|voice_memo|voicememo)[_-]?\d{3,}.*""",
        RegexOption.IGNORE_CASE
    )
    private val TEMP_FILENAME_REGEX = Regex("""^(~|\.|cache_|tmp_|temp_|partial_).*|.*(\.tmp|_temp)$""", RegexOption.IGNORE_CASE)

    fun evaluate(candidate: AudioCandidate, config: LibraryFilterConfig): FilterEvaluation {
        if (candidate.isTrashed || candidate.isPending) {
            return FilterEvaluation(false, FilterDecisionReason.TRASHED_OR_PENDING)
        }
        if (candidate.sizeBytes <= 0L || (candidate.durationMs < 1000L && candidate.sizeBytes < 4096L)) {
            return FilterEvaluation(false, FilterDecisionReason.EMPTY_OR_CORRUPT)
        }

        val fileName = resolveFileName(candidate)
        val fileNameLower = fileName.lowercase(Locale.ROOT)
        val ext = fileNameLower.substringAfterLast('.', "").takeIf { fileNameLower.contains('.') } ?: ""
        val mimeLower = candidate.mimeType.lowercase(Locale.ROOT).trim()

        // Hidden or temp/incomplete files
        if (fileName.startsWith(".") || ext in TEMP_OR_INCOMPLETE_EXTENSIONS || TEMP_FILENAME_REGEX.matches(fileNameLower)) {
            return FilterEvaluation(false, FilterDecisionReason.HIDDEN_OR_TEMP_FILE)
        }

        val normalizedDir = extractNormalizedRelativeDir(candidate)
        val segments = normalizedDir.split('/').filter { it.isNotBlank() }

        // Hidden directory segment (e.g. .trash, .cache, .thumbnails, .hidden)
        if (segments.any { it.startsWith(".") } || segments.any { it in CACHE_AND_TEMP_SEGMENTS }) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_SYSTEM_OR_CACHE_FOLDER)
        }

        // Always exclude Android/data and Android/obb
        if (ALWAYS_EXCLUDED_PATH_PREFIXES.any { prefix ->
                normalizedDir == prefix || normalizedDir.startsWith("$prefix/")
            }
        ) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_SYSTEM_OR_CACHE_FOLDER)
        }

        // Custom user exclusions always win unless overridden by exact same allowed path? User exclusions should take precedence.
        val normalizedCustomExcluded = config.customExcludedFolders.mapNotNull(::normalizeFolderEntry)
        if (normalizedCustomExcluded.any { matchesFolderRule(normalizedDir, segments, it) }) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_CUSTOM_FOLDER)
        }

        val normalizedAllowed = config.allowedFolders.mapNotNull(::normalizeFolderEntry)
        val isUserAllowed = normalizedAllowed.any { matchesFolderRule(normalizedDir, segments, it) }

        // Category exclusions
        if (config.excludeWhatsApp && segments.any { it in WHATSAPP_SEGMENTS }) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_WHATSAPP)
        }
        if (config.excludeTelegram && segments.any { it in TELEGRAM_SEGMENTS }) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_TELEGRAM)
        }
        if (!isUserAllowed && segments.any { it in OTHER_MESSAGING_APP_SEGMENTS }) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_SYSTEM_OR_CACHE_FOLDER)
        }
        if (!isUserAllowed && segments.size >= 2 && segments[0] == "android" && segments[1] == "media") {
            val isExplicitlyUnblockedWhatsApp = !config.excludeWhatsApp && segments.any { it in WHATSAPP_SEGMENTS }
            val isExplicitlyUnblockedTelegram = !config.excludeTelegram && segments.any { it in TELEGRAM_SEGMENTS }
            if (!isExplicitlyUnblockedWhatsApp && !isExplicitlyUnblockedTelegram) {
                return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_SYSTEM_OR_CACHE_FOLDER)
            }
        }
        if (config.excludeRecordings && (candidate.isRecording || segments.any { it in RECORDING_SEGMENTS })) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_RECORDINGS)
        }
        if (config.excludeNotificationsAndTones && (
                candidate.isNotification || candidate.isRingtone || candidate.isAlarm ||
                    segments.any { it in NOTIFICATION_TONE_SEGMENTS }
                )
        ) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_NOTIFICATIONS_TONES)
        }
        if (!config.includePodcasts && (candidate.isPodcast || segments.any { it in PODCAST_SEGMENTS })) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_PODCAST)
        }

        // Check voice-only codecs and unsupported mime types
        if (ext in VOICE_CODEC_EXTENSIONS || mimeLower.contains("amr") || mimeLower.contains("3gpp")) {
            return FilterEvaluation(false, FilterDecisionReason.UNSUPPORTED_MIME_OR_VOICE_CODEC)
        }

        val isAudioMime = mimeLower.startsWith("audio/") ||
            mimeLower == "application/ogg" ||
            mimeLower == "application/x-ogg" ||
            ext in SUPPORTED_AUDIO_EXTENSIONS
        if (!isAudioMime) {
            return FilterEvaluation(false, FilterDecisionReason.UNSUPPORTED_MIME_OR_VOICE_CODEC)
        }

        // Voice-note filename patterns (even if moved into Download/ etc.)
        val baseName = fileNameLower.substringBeforeLast('.')
        val looksLikeVoiceNote = WHATSAPP_PTT_REGEX.matches(baseName) ||
            (config.excludeWhatsApp && WHATSAPP_AUD_REGEX.matches(baseName)) ||
            TELEGRAM_VN_REGEX.matches(baseName) ||
            GENERIC_VOICE_NOTE_REGEX.matches(baseName)
        if (looksLikeVoiceNote) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_VOICE_NOTE_PATTERN)
        }

        // Distinguish OPUS vs OGG carefully
        val isOpus = ext == "opus" || mimeLower.contains("opus")
        val isOgg = !isOpus && (ext == "ogg" || ext == "oga" || mimeLower == "audio/ogg" || mimeLower == "application/ogg" || mimeLower == "application/x-ogg")

        if (isOpus && !config.includeOpus) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_OPUS_SETTING)
        }
        if (isOgg && !config.includeOgg) {
            return FilterEvaluation(false, FilterDecisionReason.EXCLUDED_OGG_SETTING)
        }

        val firstSeg = segments.firstOrNull() ?: ""
        val inPrimaryMusicRoot = firstSeg in PRIORITIZED_PRIMARY_ROOTS
        val inDownloadRoot = firstSeg in PRIORITIZED_DOWNLOAD_ROOTS
        val inPrioritizedFolder = inPrimaryMusicRoot || inDownloadRoot || isUserAllowed

        val explicitlyEnabledCategory =
            (config.includePodcasts && (candidate.isPodcast || segments.any { it in PODCAST_SEGMENTS })) ||
                (!config.excludeRecordings && (candidate.isRecording || segments.any { it in RECORDING_SEGMENTS })) ||
                (!config.excludeNotificationsAndTones && (candidate.isNotification || candidate.isRingtone || candidate.isAlarm || segments.any { it in NOTIFICATION_TONE_SEGMENTS })) ||
                (!config.excludeWhatsApp && segments.any { it in WHATSAPP_SEGMENTS }) ||
                (!config.excludeTelegram && segments.any { it in TELEGRAM_SEGMENTS })

        // Do not blindly consider any OGG/OPUS anywhere on disk as music unless it is IS_MUSIC, in an allowed music folder, or an enabled category
        if ((isOgg || isOpus) && !candidate.isMusic && !inPrioritizedFolder && !explicitlyEnabledCategory) {
            return FilterEvaluation(false, FilterDecisionReason.NOT_RECOGNIZED_AS_MUSIC)
        }

        // For non-music, non-allowed folders, require MediaStore IS_MUSIC flag or an explicitly enabled category
        if (!inPrioritizedFolder && !candidate.isMusic && !explicitlyEnabledCategory) {
            return FilterEvaluation(false, FilterDecisionReason.NOT_RECOGNIZED_AS_MUSIC)
        }

        val priority = when {
            inPrimaryMusicRoot -> 0
            isUserAllowed -> 1
            inDownloadRoot -> 2
            else -> 3
        }
        return FilterEvaluation(true, FilterDecisionReason.INCLUDED, folderPriority = priority)
    }

    fun normalizeFolderEntry(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val decoded = if (trimmed.startsWith("content://")) {
            extractRelativePathFromSafTreeUri(trimmed) ?: return null
        } else {
            trimmed
        }
        return normalizePathString(decoded).trim('/').takeIf { it.isNotBlank() }
    }

    fun displayFolderLabel(raw: String): String {
        val normalized = normalizeFolderEntry(raw)
            ?: raw.trim().trim('/')
        return if (normalized.endsWith("/")) normalized else "$normalized/"
    }

    fun extractRelativePathFromSafTreeUri(uriString: String): String? {
        return runCatching {
            val uri = Uri.parse(uriString)
            val docOrTree = uri.path ?: return null
            val decoded = Uri.decode(docOrTree)
            val target = decoded.substringAfter("/tree/", decoded).substringBefore("/document/")
            val afterColon = target.substringAfter(':', target)
            afterColon.trim('/').takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun buildDefaultIgnoredSummary(config: LibraryFilterConfig): List<String> {
        val list = mutableListOf(
            "Android/data/",
            "Android/obb/",
            "Caché y temporales/"
        )
        if (config.excludeWhatsApp) {
            list += listOf(
                "WhatsApp/",
                "WhatsApp Audio/",
                "WhatsApp Voice Notes/",
                "WhatsApp Documents/"
            )
        }
        if (config.excludeTelegram) {
            list += "Telegram/"
        }
        if (config.excludeRecordings) {
            list += "Recordings/"
        }
        if (config.excludeNotificationsAndTones) {
            list += listOf("Notifications/", "Ringtones/", "Alarms/")
        }
        if (!config.includePodcasts) {
            list += "Podcasts/"
        }
        return list
    }

    private fun resolveFileName(candidate: AudioCandidate): String {
        if (candidate.displayName.isNotBlank()) return candidate.displayName.trim()
        val fromFull = candidate.fullPath?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        if (fromFull != null) return fromFull
        val fromUri = Uri.decode(candidate.uri).substringAfterLast('/').substringAfterLast(':')
        if (fromUri.isNotBlank()) return fromUri
        return candidate.title
    }

    private fun extractNormalizedRelativeDir(candidate: AudioCandidate): String {
        val rel = candidate.relativePath?.takeIf { it.isNotBlank() }
        if (rel != null) {
            return normalizePathString(rel).trim('/')
        }
        val full = candidate.fullPath?.takeIf { it.isNotBlank() }
        if (full != null) {
            val dirOnly = full.replace('\\', '/').substringBeforeLast('/', "")
            return normalizePathString(dirOnly).trim('/')
        }
        if (candidate.uri.startsWith("content://com.android.externalstorage.documents")) {
            val decoded = Uri.decode(candidate.uri)
            val docPart = decoded.substringAfter("/document/", "")
            val afterColon = docPart.substringAfter(':', "")
            val dirOnly = afterColon.substringBeforeLast('/', "")
            return normalizePathString(dirOnly).trim('/')
        }
        return ""
    }

    internal fun normalizePathString(raw: String): String {
        var p = raw.replace('\\', '/').trim()
        // Strip common Android external storage roots
        val rootPatterns = listOf(
            Regex("""^/storage/emulated/\d+/""", RegexOption.IGNORE_CASE),
            Regex("""^/storage/[0-9A-Za-z-]+/""", RegexOption.IGNORE_CASE),
            Regex("""^/mnt/sdcard/""", RegexOption.IGNORE_CASE),
            Regex("""^/sdcard/""", RegexOption.IGNORE_CASE),
            Regex("""^primary:""", RegexOption.IGNORE_CASE)
        )
        for (regex in rootPatterns) {
            p = regex.replace(p, "")
        }
        p = p.trimStart('/')
        val decomposed = Normalizer.normalize(p, Normalizer.Form.NFD)
        return decomposed.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .lowercase(Locale.ROOT)
    }

    private fun matchesFolderRule(
        normalizedDir: String,
        segments: List<String>,
        rule: String
    ): Boolean {
        if (normalizedDir.isBlank() || rule.isBlank()) return false
        if (normalizedDir == rule || normalizedDir.startsWith("$rule/")) return true
        return if (!rule.contains('/')) {
            segments.any { it == rule }
        } else {
            normalizedDir.contains("/$rule/") || normalizedDir.endsWith("/$rule")
        }
    }
}
