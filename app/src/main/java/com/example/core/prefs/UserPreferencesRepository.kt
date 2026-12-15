package com.example.core.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.local.LibraryFilterConfig
import com.example.data.model.EqualizerPresets
import com.example.data.model.LibrarySortOrder
import com.example.data.model.RepeatModeState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale

private val Context.musaDataStore by preferencesDataStore(name = "musa_preferences")

data class UserPreferences(
    val darkTheme: Boolean = false,
    val animationsEnabled: Boolean = true,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.TITLE_ASC,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeState = RepeatModeState.OFF,
    val lastTrackId: String? = null,
    val lastPositionMs: Long = 0L,
    val equalizerEnabled: Boolean = false,
    val equalizerPresetId: String = EqualizerPresets.PRESET_NORMAL,
    val equalizerBandLevelsDb: List<Float> = EqualizerPresets.FLAT_GAINS_DB,
    val customEqualizerBandLevelsDb: List<Float> = EqualizerPresets.FLAT_GAINS_DB,
    val hasCustomEqualizerSaved: Boolean = false,
    val gaplessEnabled: Boolean = true,
    val volume: Float = 1f,
    val excludeWhatsApp: Boolean = true,
    val excludeTelegram: Boolean = true,
    val excludeRecordings: Boolean = true,
    val excludeNotificationsAndTones: Boolean = true,
    val includePodcasts: Boolean = false,
    val includeOgg: Boolean = true,
    val includeOpus: Boolean = true,
    val customExcludedFolders: Set<String> = emptySet(),
    val allowedFolders: Set<String> = emptySet()
) {
    fun toLibraryFilterConfig(): LibraryFilterConfig = LibraryFilterConfig(
        excludeWhatsApp = excludeWhatsApp,
        excludeTelegram = excludeTelegram,
        excludeRecordings = excludeRecordings,
        excludeNotificationsAndTones = excludeNotificationsAndTones,
        includePodcasts = includePodcasts,
        includeOgg = includeOgg,
        includeOpus = includeOpus,
        customExcludedFolders = customExcludedFolders,
        allowedFolders = allowedFolders
    )
}

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val ANIMATIONS_ENABLED = booleanPreferencesKey("animations_enabled")
        val SORT_ORDER = stringPreferencesKey("sort_order")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val LAST_TRACK_ID = stringPreferencesKey("last_track_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val EQ_ENABLED = booleanPreferencesKey("eq_enabled")
        val EQ_PRESET_ID = stringPreferencesKey("eq_preset_id")
        val EQ_BANDS_DB = stringPreferencesKey("eq_bands_db")
        val EQ_CUSTOM_BANDS_DB = stringPreferencesKey("eq_custom_bands_db")
        val EQ_HAS_CUSTOM = booleanPreferencesKey("eq_has_custom")
        val GAPLESS = booleanPreferencesKey("gapless")
        val VOLUME = floatPreferencesKey("volume")

        val FILTER_EXCLUDE_WHATSAPP = booleanPreferencesKey("filter_exclude_whatsapp")
        val FILTER_EXCLUDE_TELEGRAM = booleanPreferencesKey("filter_exclude_telegram")
        val FILTER_EXCLUDE_RECORDINGS = booleanPreferencesKey("filter_exclude_recordings")
        val FILTER_EXCLUDE_NOTIF_TONES = booleanPreferencesKey("filter_exclude_notif_tones")
        val FILTER_INCLUDE_PODCASTS = booleanPreferencesKey("filter_include_podcasts")
        val FILTER_INCLUDE_OGG = booleanPreferencesKey("filter_include_ogg")
        val FILTER_INCLUDE_OPUS = booleanPreferencesKey("filter_include_opus")
        val FILTER_CUSTOM_EXCLUDED_FOLDERS = stringSetPreferencesKey("filter_custom_excluded_folders")
        val FILTER_ALLOWED_FOLDERS = stringSetPreferencesKey("filter_allowed_folders")
    }

    val preferencesFlow: Flow<UserPreferences> = context.musaDataStore.data.map { prefs ->
        val sort = runCatching {
            LibrarySortOrder.valueOf(prefs[Keys.SORT_ORDER] ?: LibrarySortOrder.TITLE_ASC.name)
        }.getOrDefault(LibrarySortOrder.TITLE_ASC)

        val repeat = runCatching {
            RepeatModeState.valueOf(prefs[Keys.REPEAT_MODE] ?: RepeatModeState.OFF.name)
        }.getOrDefault(RepeatModeState.OFF)

        val presetId = prefs[Keys.EQ_PRESET_ID]
            ?.takeIf { EqualizerPresets.findById(it) != null }
            ?: EqualizerPresets.PRESET_NORMAL

        val bandsDb = parseGainsList(prefs[Keys.EQ_BANDS_DB])
        val customBandsDb = parseGainsList(prefs[Keys.EQ_CUSTOM_BANDS_DB])

        UserPreferences(
            darkTheme = prefs[Keys.DARK_THEME] ?: false,
            animationsEnabled = prefs[Keys.ANIMATIONS_ENABLED] ?: true,
            sortOrder = sort,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = repeat,
            lastTrackId = prefs[Keys.LAST_TRACK_ID],
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            equalizerEnabled = prefs[Keys.EQ_ENABLED] ?: false,
            equalizerPresetId = presetId,
            equalizerBandLevelsDb = bandsDb,
            customEqualizerBandLevelsDb = customBandsDb,
            hasCustomEqualizerSaved = prefs[Keys.EQ_HAS_CUSTOM] ?: false,
            gaplessEnabled = prefs[Keys.GAPLESS] ?: true,
            volume = prefs[Keys.VOLUME] ?: 1f,
            excludeWhatsApp = prefs[Keys.FILTER_EXCLUDE_WHATSAPP] ?: true,
            excludeTelegram = prefs[Keys.FILTER_EXCLUDE_TELEGRAM] ?: true,
            excludeRecordings = prefs[Keys.FILTER_EXCLUDE_RECORDINGS] ?: true,
            excludeNotificationsAndTones = prefs[Keys.FILTER_EXCLUDE_NOTIF_TONES] ?: true,
            includePodcasts = prefs[Keys.FILTER_INCLUDE_PODCASTS] ?: false,
            includeOgg = prefs[Keys.FILTER_INCLUDE_OGG] ?: true,
            includeOpus = prefs[Keys.FILTER_INCLUDE_OPUS] ?: true,
            customExcludedFolders = prefs[Keys.FILTER_CUSTOM_EXCLUDED_FOLDERS] ?: emptySet(),
            allowedFolders = prefs[Keys.FILTER_ALLOWED_FOLDERS] ?: emptySet()
        )
    }

    private fun parseGainsList(raw: String?): List<Float> {
        if (raw.isNullOrBlank()) return EqualizerPresets.FLAT_GAINS_DB
        val parsed = raw.split(",").mapNotNull { it.trim().toFloatOrNull() }
        return if (parsed.isEmpty()) EqualizerPresets.FLAT_GAINS_DB else EqualizerPresets.normalizeGains(parsed)
    }

    private fun formatGainsList(gains: List<Float>): String =
        EqualizerPresets.normalizeGains(gains).joinToString(",") {
            String.format(Locale.US, "%.2f", it)
        }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.ANIMATIONS_ENABLED] = enabled }
    }

    suspend fun setSortOrder(order: LibrarySortOrder) {
        context.musaDataStore.edit { it[Keys.SORT_ORDER] = order.name }
    }

    suspend fun setPlaybackModes(shuffle: Boolean, repeat: RepeatModeState) {
        context.musaDataStore.edit {
            it[Keys.SHUFFLE_ENABLED] = shuffle
            it[Keys.REPEAT_MODE] = repeat.name
        }
    }

    suspend fun saveLastPlayback(trackId: String?, positionMs: Long) {
        context.musaDataStore.edit {
            if (trackId != null) it[Keys.LAST_TRACK_ID] = trackId
            it[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
        }
    }

    suspend fun setEqualizerConfig(
        enabled: Boolean,
        presetId: String,
        bandLevelsDb: List<Float>,
        customBandLevelsDb: List<Float>,
        hasCustomSaved: Boolean
    ) {
        context.musaDataStore.edit {
            it[Keys.EQ_ENABLED] = enabled
            it[Keys.EQ_PRESET_ID] = presetId
            it[Keys.EQ_BANDS_DB] = formatGainsList(bandLevelsDb)
            it[Keys.EQ_CUSTOM_BANDS_DB] = formatGainsList(customBandLevelsDb)
            it[Keys.EQ_HAS_CUSTOM] = hasCustomSaved
        }
    }

    suspend fun setGaplessEnabled(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.GAPLESS] = enabled }
    }

    suspend fun setVolume(volume: Float) {
        context.musaDataStore.edit { it[Keys.VOLUME] = volume.coerceIn(0f, 1f) }
    }

    suspend fun setExcludeWhatsApp(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_EXCLUDE_WHATSAPP] = enabled }
    }

    suspend fun setExcludeTelegram(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_EXCLUDE_TELEGRAM] = enabled }
    }

    suspend fun setExcludeRecordings(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_EXCLUDE_RECORDINGS] = enabled }
    }

    suspend fun setExcludeNotificationsAndTones(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_EXCLUDE_NOTIF_TONES] = enabled }
    }

    suspend fun setIncludePodcasts(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_INCLUDE_PODCASTS] = enabled }
    }

    suspend fun setIncludeOgg(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_INCLUDE_OGG] = enabled }
    }

    suspend fun setIncludeOpus(enabled: Boolean) {
        context.musaDataStore.edit { it[Keys.FILTER_INCLUDE_OPUS] = enabled }
    }

    suspend fun addCustomExcludedFolder(folder: String) {
        val clean = folder.trim()
        if (clean.isBlank()) return
        context.musaDataStore.edit { prefs ->
            val current = prefs[Keys.FILTER_CUSTOM_EXCLUDED_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            current.add(clean)
            prefs[Keys.FILTER_CUSTOM_EXCLUDED_FOLDERS] = current
        }
    }

    suspend fun removeCustomExcludedFolder(folder: String) {
        context.musaDataStore.edit { prefs ->
            val current = prefs[Keys.FILTER_CUSTOM_EXCLUDED_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            current.remove(folder)
            prefs[Keys.FILTER_CUSTOM_EXCLUDED_FOLDERS] = current
        }
    }

    suspend fun addAllowedFolder(folder: String) {
        val clean = folder.trim()
        if (clean.isBlank()) return
        context.musaDataStore.edit { prefs ->
            val current = prefs[Keys.FILTER_ALLOWED_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            current.add(clean)
            prefs[Keys.FILTER_ALLOWED_FOLDERS] = current
        }
    }

    suspend fun removeAllowedFolder(folder: String) {
        context.musaDataStore.edit { prefs ->
            val current = prefs[Keys.FILTER_ALLOWED_FOLDERS]?.toMutableSet() ?: mutableSetOf()
            current.remove(folder)
            prefs[Keys.FILTER_ALLOWED_FOLDERS] = current
        }
    }

    suspend fun resetAll() {
        context.musaDataStore.edit { it.clear() }
    }
}
