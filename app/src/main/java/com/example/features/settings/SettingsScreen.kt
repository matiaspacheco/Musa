package com.example.features.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.config.AppConfig
import com.example.core.prefs.UserPreferences
import com.example.core.utils.FormatUtils
import com.example.data.local.LibraryAudioFilter

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    storageBytes: Long,
    totalSongsCount: Int,
    onBack: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleAnimations: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onToggleExcludeWhatsApp: (Boolean) -> Unit,
    onToggleExcludeTelegram: (Boolean) -> Unit,
    onToggleExcludeRecordings: (Boolean) -> Unit,
    onToggleExcludeNotificationsAndTones: (Boolean) -> Unit,
    onToggleIncludePodcasts: (Boolean) -> Unit,
    onToggleIncludeOgg: (Boolean) -> Unit,
    onToggleIncludeOpus: (Boolean) -> Unit,
    onAddCustomExcludedFolder: (String) -> Unit,
    onRemoveCustomExcludedFolder: (String) -> Unit,
    onPickCustomExcludedFolder: () -> Unit,
    onAddAllowedFolder: (String) -> Unit,
    onRemoveAllowedFolder: (String) -> Unit,
    onPickAllowedFolder: () -> Unit,
    onRescanLibrary: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAbout: () -> Unit,
    onResetPreferences: () -> Unit
) {
    var showIgnoredManager by rememberSaveable { mutableStateOf(false) }
    var customExcludeInput by rememberSaveable { mutableStateOf("") }
    var customAllowedInput by rememberSaveable { mutableStateOf("") }

    val filterConfig = remember(preferences) { preferences.toLibraryFilterConfig() }
    val defaultIgnoredFolders = remember(filterConfig) {
        LibraryAudioFilter.buildDefaultIgnoredSummary(filterConfig)
    }

    Scaffold(
        contentWindowInsets = WindowInsets.displayCutout,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                title = { Text("Ajustes de ${AppConfig.APP_NAME}") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Tema oscuro", fontWeight = FontWeight.SemiBold)
                        Text(
                            "El tema claro blanco es el diseño principal de referencia",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = preferences.darkTheme, onCheckedChange = onToggleDarkTheme)
                }
            }

            SettingsCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Animaciones fluidas", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Transiciones de portadas, visualizador y listas",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = preferences.animationsEnabled, onCheckedChange = onToggleAnimations)
                }
            }

            SettingsCard {
                Column {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Volumen interno de reproducción", fontWeight = FontWeight.SemiBold)
                        Text("${(preferences.volume * 100).toInt()}%")
                    }
                    Slider(
                        value = preferences.volume,
                        onValueChange = onVolumeChange,
                        valueRange = 0f..1f
                    )
                }
            }

            // --- Filtros de biblioteca ---
            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "Filtros de biblioteca",
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Filtros de biblioteca",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Solo aplica a archivos locales. Conserva playlists y música online.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onRescanLibrary,
                            modifier = Modifier.testTag("filter_rescan_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reescanear biblioteca")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FilterSwitchRow(
                        title = "Excluir WhatsApp",
                        subtitle = "WhatsApp/, WhatsApp Audio/, Voice Notes y Documents",
                        checked = preferences.excludeWhatsApp,
                        onCheckedChange = onToggleExcludeWhatsApp,
                        testTag = "filter_exclude_whatsapp"
                    )

                    FilterSwitchRow(
                        title = "Excluir Telegram",
                        subtitle = "Telegram/, audios y notas recibidas",
                        checked = preferences.excludeTelegram,
                        onCheckedChange = onToggleExcludeTelegram,
                        testTag = "filter_exclude_telegram"
                    )

                    FilterSwitchRow(
                        title = "Excluir carpetas de grabaciones",
                        subtitle = "Recordings/, grabadoras y notas de voz",
                        checked = preferences.excludeRecordings,
                        onCheckedChange = onToggleExcludeRecordings,
                        testTag = "filter_exclude_recordings"
                    )

                    FilterSwitchRow(
                        title = "Excluir notificaciones y tonos",
                        subtitle = "Notifications/, Ringtones/ y Alarms/",
                        checked = preferences.excludeNotificationsAndTones,
                        onCheckedChange = onToggleExcludeNotificationsAndTones,
                        testTag = "filter_exclude_notifications"
                    )

                    FilterSwitchRow(
                        title = "Incluir Podcasts",
                        subtitle = "Habilitar audios en Podcasts/ e IS_PODCAST",
                        checked = preferences.includePodcasts,
                        onCheckedChange = onToggleIncludePodcasts,
                        testTag = "filter_include_podcasts"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FilterSwitchRow(
                        title = "Incluir formato OGG",
                        subtitle = "Solo música legítima (no notas de voz ni tonos)",
                        checked = preferences.includeOgg,
                        onCheckedChange = onToggleIncludeOgg,
                        testTag = "filter_include_ogg"
                    )

                    FilterSwitchRow(
                        title = "Incluir formato OPUS",
                        subtitle = "Solo música válida en carpetas permitidas",
                        checked = preferences.includeOpus,
                        onCheckedChange = onToggleIncludeOpus,
                        testTag = "filter_include_opus"
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Carpetas permitidas
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Carpetas permitidas (priorizadas)", fontWeight = FontWeight.SemiBold)
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LibraryAudioFilter.DEFAULT_MUSIC_FOLDERS.forEach { folder ->
                            SuggestionChip(
                                onClick = {},
                                label = { Text(folder, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                        preferences.allowedFolders.sorted().forEach { folder ->
                            InputChip(
                                selected = true,
                                onClick = {},
                                label = {
                                    Text(
                                        LibraryAudioFilter.displayFolderLabel(folder),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { onRemoveAllowedFolder(folder) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Quitar carpeta permitida",
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customAllowedInput,
                            onValueChange = { customAllowedInput = it },
                            label = { Text("Agregar carpeta de música") },
                            placeholder = { Text("Ej: MisCanciones/") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("filter_allowed_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                if (customAllowedInput.isNotBlank()) {
                                    onAddAllowedFolder(customAllowedInput)
                                    customAllowedInput = ""
                                }
                            },
                            modifier = Modifier.testTag("filter_allowed_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Agregar carpeta permitida")
                        }
                    }

                    OutlinedButton(
                        onClick = onPickAllowedFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("filter_pick_allowed_folder")
                    ) {
                        Icon(Icons.Rounded.CreateNewFolder, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Seleccionar carpeta del dispositivo")
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Administrar carpetas ignoradas
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text("Administrar carpetas ignoradas", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${defaultIgnoredFolders.size} predeterminadas • ${preferences.customExcludedFolders.size} personalizadas",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(
                            onClick = { showIgnoredManager = !showIgnoredManager },
                            modifier = Modifier.testTag("filter_manage_ignored_button")
                        ) {
                            Text(if (showIgnoredManager) "Ocultar" else "Gestionar")
                            Icon(
                                imageVector = if (showIgnoredManager) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null
                            )
                        }
                    }

                    AnimatedVisibility(visible = showIgnoredManager) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Exclusiones activas por defecto:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                defaultIgnoredFolders.forEach { folder ->
                                    SuggestionChip(
                                        onClick = {},
                                        label = { Text(folder, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            if (preferences.customExcludedFolders.isNotEmpty()) {
                                Text(
                                    text = "Carpetas personalizadas excluidas:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    preferences.customExcludedFolders.sorted().forEach { folder ->
                                        InputChip(
                                            selected = false,
                                            onClick = {},
                                            label = {
                                                Text(
                                                    LibraryAudioFilter.displayFolderLabel(folder),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            trailingIcon = {
                                                IconButton(
                                                    onClick = { onRemoveCustomExcludedFolder(folder) },
                                                    modifier = Modifier.size(20.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Rounded.Close,
                                                        contentDescription = "Quitar exclusión",
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = customExcludeInput,
                                    onValueChange = { customExcludeInput = it },
                                    label = { Text("Excluir carpeta personalizada") },
                                    placeholder = { Text("Ej: AudiosTrabajo/") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("filter_custom_exclude_input")
                                )
                                FilledTonalButton(
                                    onClick = {
                                        if (customExcludeInput.isNotBlank()) {
                                            onAddCustomExcludedFolder(customExcludeInput)
                                            customExcludeInput = ""
                                        }
                                    },
                                    modifier = Modifier.testTag("filter_custom_exclude_add")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Agregar exclusión")
                                }
                            }

                            OutlinedButton(
                                onClick = onPickCustomExcludedFolder,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("filter_pick_excluded_folder")
                            ) {
                                Icon(Icons.Rounded.FolderOff, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Elegir carpeta para ignorar")
                            }
                        }
                    }
                }
            }

            SettingsCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Audio y almacenamiento", fontWeight = FontWeight.SemiBold)
                    Text(
                        text = "$totalSongsCount pistas registradas • ${FormatUtils.formatBytes(storageBytes)} en descargas offline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onOpenEqualizer, modifier = Modifier.weight(1f)) {
                            Text("Ecualizador")
                        }
                        OutlinedButton(onClick = onOpenDownloads, modifier = Modifier.weight(1f)) {
                            Text("Descargas")
                        }
                    }
                }
            }

            SettingsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Acerca de ${AppConfig.APP_NAME}", fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Versión ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenAbout,
                        modifier = Modifier.testTag("settings_about_button")
                    ) {
                        Text("Ver créditos")
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = onResetPreferences,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Restaurar preferencias")
            }
        }
    }
}

@Composable
private fun FilterSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}
