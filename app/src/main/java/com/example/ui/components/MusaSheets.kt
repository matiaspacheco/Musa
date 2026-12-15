package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.config.AppConfig
import com.example.core.utils.FormatUtils
import com.example.data.local.DuplicateGroup
import com.example.data.model.LibrarySortOrder
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import com.example.ui.theme.MusaHeartAccent

@Composable
fun MusaDrawerSheetContent(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    onCloseDrawer: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.background
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MusaLogo(
                modifier = Modifier.size(34.dp),
                color = MaterialTheme.colorScheme.primary,
                animated = false
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = AppConfig.APP_NAME,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }
        HorizontalDivider()
        Spacer(modifier = Modifier.height(8.dp))

        DrawerEntry("Biblioteca Local", Icons.Rounded.LibraryMusic, currentRoute == "library") {
            onNavigate("library"); onCloseDrawer()
        }
        DrawerEntry("Playlists y Favoritos", Icons.Rounded.QueueMusic, currentRoute == "playlists") {
            onNavigate("playlists"); onCloseDrawer()
        }
        DrawerEntry("Radio (FM y Online)", Icons.Rounded.Radio, currentRoute == "radio") {
            onNavigate("radio"); onCloseDrawer()
        }
        DrawerEntry("Música Online Legal", Icons.Rounded.CloudQueue, currentRoute == "online") {
            onNavigate("online"); onCloseDrawer()
        }
        DrawerEntry("Descargas Offline", Icons.Rounded.Download, currentRoute == "downloads") {
            onNavigate("downloads"); onCloseDrawer()
        }
        DrawerEntry("Ecualizador y Audio", Icons.Rounded.Equalizer, currentRoute == "equalizer") {
            onNavigate("equalizer"); onCloseDrawer()
        }
        DrawerEntry("Ajustes", Icons.Rounded.Settings, currentRoute == "settings") {
            onNavigate("settings"); onCloseDrawer()
        }
        DrawerEntry("Acerca de ${AppConfig.APP_NAME}", Icons.Rounded.Info, currentRoute == "about") {
            onNavigate("about"); onCloseDrawer()
        }
    }
}

@Composable
private fun DrawerEntry(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    NavigationDrawerItem(
        label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        icon = { Icon(icon, contentDescription = null) },
        selected = selected,
        onClick = onClick,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryOptionsSheet(
    currentSort: LibrarySortOrder,
    artists: List<String>,
    albums: List<String>,
    onDismiss: () -> Unit,
    onToggleSearch: () -> Unit,
    onScanLocal: () -> Unit,
    onImportAudio: () -> Unit,
    onSelectSort: (LibrarySortOrder) -> Unit,
    onSelectArtist: (String) -> Unit,
    onSelectAlbum: (String) -> Unit,
    onFindDuplicates: () -> Unit,
    onOpenEqualizer: () -> Unit = {}
) {
    var mode by remember { mutableStateOf("main") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            when (mode) {
                "main" -> {
                    Text(
                        text = "Opciones de biblioteca",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    OptionItem("Buscar canciones", Icons.Rounded.Search) {
                        onToggleSearch(); onDismiss()
                    }
                    OptionItem("Actualizar biblioteca local", Icons.Rounded.Refresh) {
                        onScanLocal(); onDismiss()
                    }
                    OptionItem("Importar MP3 / FLAC / M4A / WAV", Icons.Rounded.AudioFile) {
                        onImportAudio(); onDismiss()
                    }
                    OptionItem("Ordenar por: ${currentSort.label}", Icons.Rounded.Sort) {
                        mode = "sort"
                    }
                    OptionItem("Filtrar por artista (${artists.size})", Icons.Rounded.Person) {
                        mode = "artists"
                    }
                    OptionItem("Filtrar por álbum (${albums.size})", Icons.Rounded.Album) {
                        mode = "albums"
                    }
                    OptionItem("Detectar archivos duplicados", Icons.Rounded.FindReplace) {
                        onFindDuplicates(); onDismiss()
                    }
                    OptionItem("Ecualizador de audio", Icons.Rounded.Equalizer) {
                        onOpenEqualizer(); onDismiss()
                    }
                }
                "sort" -> {
                    Text(
                        text = "Ordenar canciones",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
                    )
                    LibrarySortOrder.entries.forEach { order ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectSort(order); onDismiss() }
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = currentSort == order, onClick = { onSelectSort(order); onDismiss() })
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(order.label)
                        }
                    }
                }
                "artists" -> {
                    FilterPickerList(
                        title = "Filtrar por artista",
                        items = artists,
                        onPick = { onSelectArtist(it); onDismiss() }
                    )
                }
                "albums" -> {
                    FilterPickerList(
                        title = "Filtrar por álbum",
                        items = albums,
                        onPick = { onSelectAlbum(it); onDismiss() }
                    )
                }
            }
        }
    }
}

@Composable
private fun FilterPickerList(
    title: String,
    items: List<String>,
    onPick: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
        )
        LazyColumn(modifier = Modifier.height(280.dp)) {
            items(items) { item ->
                ListItem(
                    headlineContent = { Text(item, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.clickable { onPick(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsSheet(
    track: Track,
    playlists: List<PlaylistSummary>,
    onDismiss: () -> Unit,
    onPlayTrack: (Track) -> Unit = {},
    onToggleFavorite: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onAddToPlaylist: (Long, Track) -> Unit,
    onCreatePlaylistWithTrack: (String, Track) -> Unit,
    onRemoveFromLibrary: ((Track) -> Unit)? = null,
    onOpenEqualizer: () -> Unit
) {
    var showPlaylistPicker by remember { mutableStateOf(false) }
    val heartScale by animateFloatAsState(
        targetValue = if (track.isFavorite) 1.22f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "heart_pop"
    )

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${track.artist} • ${track.album}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(
                    onClick = { onToggleFavorite(track) },
                    modifier = Modifier.testTag("sheet_favorite_button")
                ) {
                    Icon(
                        imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorito",
                        tint = if (track.isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.scale(heartScale)
                    )
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            if (!showPlaylistPicker) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                OptionItem(
                    label = "Reproducir",
                    icon = Icons.Rounded.PlayArrow,
                    modifier = Modifier.testTag("sheet_option_play")
                ) {
                    onPlayTrack(track); onDismiss()
                }
                OptionItem(
                    label = if (track.isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                    icon = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    modifier = Modifier.testTag("sheet_option_favorite")
                ) {
                    onToggleFavorite(track); onDismiss()
                }
                if (!track.isLiveStream) {
                    OptionItem(
                        label = "Agregar a playlist",
                        icon = Icons.Rounded.PlaylistAdd,
                        modifier = Modifier.testTag("sheet_option_playlist")
                    ) {
                        showPlaylistPicker = true
                    }
                    OptionItem(
                        label = "Agregar a la cola",
                        icon = Icons.Rounded.QueueMusic,
                        modifier = Modifier.testTag("sheet_option_queue")
                    ) {
                        onAddToQueue(track); onDismiss()
                    }
                }
                if (onRemoveFromLibrary != null && track.inLibrary && !track.isLiveStream) {
                    val removeSubtitle = when (track.sourceType) {
                        com.example.data.model.TrackSourceType.LOCAL,
                        com.example.data.model.TrackSourceType.DOWNLOADED ->
                            "No elimina el archivo del teléfono ni tus playlists"
                        else -> "Solo se quita de tu Biblioteca Online"
                    }
                    ListItem(
                        headlineContent = { Text("Quitar de la biblioteca") },
                        supportingContent = {
                            Text(
                                removeSubtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        leadingContent = {
                            Icon(Icons.Rounded.PlaylistRemove, contentDescription = null)
                        },
                        modifier = Modifier
                            .clickable {
                                onRemoveFromLibrary(track)
                                onDismiss()
                            }
                            .testTag("sheet_option_remove_from_library")
                    )
                }
                OptionItem(
                    label = "Ecualizador de audio",
                    icon = Icons.Rounded.GraphicEq,
                    modifier = Modifier.testTag("sheet_option_equalizer")
                ) {
                    onOpenEqualizer(); onDismiss()
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Detalles técnicos", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${track.mimeType} • ${if (track.bitrateKbps > 0) "${track.bitrateKbps} kbps" else "Stream/Auto"} • ${FormatUtils.formatBytes(track.fileSizeBytes)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                }
            } else {
                Text(
                    text = "Selecciona playlist",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
                if (playlists.isEmpty()) {
                    OptionItem("Crear playlist \"Mis Favoritas\"", Icons.Rounded.PlaylistAdd) {
                        onCreatePlaylistWithTrack("Mis Favoritas", track)
                        onDismiss()
                    }
                } else {
                    LazyColumn(modifier = Modifier.height(220.dp)) {
                        items(playlists, key = { it.id }) { pl ->
                            ListItem(
                                headlineContent = { Text(pl.name) },
                                supportingContent = { Text("${pl.trackCount} canciones") },
                                modifier = Modifier.clickable {
                                    onAddToPlaylist(pl.id, track)
                                    onDismiss()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<Track>,
    currentIndex: Int,
    currentTrack: Track?,
    onDismiss: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onOpenEqualizer: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cola de reproducción (${queue.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (currentTrack != null) {
                    IconButton(onClick = { onToggleFavorite(currentTrack) }) {
                        Icon(
                            imageVector = if (currentTrack.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (currentTrack.isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = { onOpenEqualizer(); onDismiss() }) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = "Ecualizador")
                }
            }
            HorizontalDivider()
            if (queue.isEmpty()) {
                Text(
                    text = "La cola está vacía.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    itemsIndexed(queue, key = { idx, t -> "${t.id}_$idx" }) { idx, track ->
                        val active = idx == currentIndex
                        ListItem(
                            headlineContent = {
                                Text(
                                    track.title,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            supportingContent = {
                                Text(track.artist, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            trailingContent = {
                                IconButton(onClick = { onRemoveIndex(idx) }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Quitar de cola")
                                }
                            },
                            modifier = Modifier.clickable { onJumpToIndex(idx) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DuplicateManagerDialog(
    groups: List<DuplicateGroup>,
    onDismiss: () -> Unit,
    onDeleteDuplicate: (String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Archivos duplicados (${groups.size} grupos)") },
        text = {
            if (groups.isEmpty()) {
                Text("No se detectaron canciones duplicadas en tu biblioteca local.")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(groups, key = { it.key }) { group ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                group.songs.forEachIndexed { idx, song ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(song.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${song.artist} • ${FormatUtils.formatBytes(song.fileSizeBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (idx > 0) {
                                            IconButton(onClick = { onDeleteDuplicate(song.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar duplicado")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
    )
}

@Composable
private fun OptionItem(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(label) },
        leadingContent = { Icon(icon, contentDescription = null) },
        modifier = modifier.clickable(onClick = onClick)
    )
}
