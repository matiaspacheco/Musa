package com.example.features.playlists

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.R
import com.example.core.utils.FormatUtils
import com.example.data.model.PlaylistSummary
import com.example.data.model.Track
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    playlists: List<PlaylistSummary>,
    allSongs: List<Track>,
    favorites: List<Track>,
    recentlyPlayed: List<Track>,
    mostPlayed: List<Track>,
    recentlyAdded: List<Track>,
    onBack: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (Long, String) -> Unit,
    onUpdateCover: (Long, String?) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddSongToPlaylist: (Long, Track) -> Unit,
    onRemoveSongFromPlaylist: (Long, String) -> Unit,
    onMoveSong: (Long, List<Track>, Int, Int) -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onUnavailableTrackClick: (Track) -> Unit,
    onOpenSmartCollection: (String, List<Track>) -> Unit
) {
    var selectedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var smartCollectionTitle by remember { mutableStateOf<String?>(null) }
    var smartCollectionTracks by remember { mutableStateOf<List<Track>>(emptyList()) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<PlaylistSummary?>(null) }
    var showAddSongsDialog by remember { mutableStateOf(false) }

    val selectedPlaylist = playlists.firstOrNull { it.id == selectedPlaylistId }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val pl = selectedPlaylist
        if (uri != null && pl != null) {
            onUpdateCover(pl.id, uri.toString())
        }
    }

    BackHandler(enabled = selectedPlaylist != null || smartCollectionTitle != null) {
        if (selectedPlaylist != null) selectedPlaylistId = null
        else if (smartCollectionTitle != null) smartCollectionTitle = null
        else onBack()
    }

    Scaffold(
        contentWindowInsets = WindowInsets.displayCutout,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                title = {
                    Text(
                        text = selectedPlaylist?.name ?: smartCollectionTitle ?: "Playlists y Colecciones",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = {
                        when {
                            selectedPlaylist != null -> selectedPlaylistId = null
                            smartCollectionTitle != null -> smartCollectionTitle = null
                            else -> onBack()
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (selectedPlaylist != null) {
                        IconButton(onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }) {
                            Icon(Icons.Rounded.Image, contentDescription = "Cambiar portada")
                        }
                        IconButton(onClick = { renameTarget = selectedPlaylist }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Renombrar playlist")
                        }
                        IconButton(onClick = {
                            onDeletePlaylist(selectedPlaylist.id)
                            selectedPlaylistId = null
                        }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar playlist")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedPlaylist == null && smartCollectionTitle == null) {
                FloatingActionButton(
                    onClick = { showCreateDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("create_playlist_fab")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Crear playlist")
                }
            } else if (selectedPlaylist != null) {
                FloatingActionButton(
                    onClick = { showAddSongsDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Agregar canciones")
                }
            }
        }
    ) { innerPadding ->
        when {
            selectedPlaylist != null -> {
                PlaylistDetailContent(
                    playlist = selectedPlaylist,
                    onPlayAll = { shuffle ->
                        val playable = selectedPlaylist.tracks.filter { it.isAvailable }
                        val tracks = if (shuffle) playable.shuffled() else playable
                        if (tracks.isNotEmpty()) onPlayTracks(tracks, 0)
                    },
                    onPlayTrackAt = { idx ->
                        val clicked = selectedPlaylist.tracks.getOrNull(idx)
                        if (clicked == null || !clicked.isAvailable) {
                            if (clicked != null) onUnavailableTrackClick(clicked)
                        } else {
                            val playable = selectedPlaylist.tracks.filter { it.isAvailable }
                            val playableIdx = playable.indexOfFirst { it.id == clicked.id }.coerceAtLeast(0)
                            onPlayTracks(playable, playableIdx)
                        }
                    },
                    onRemoveTrack = { songId -> onRemoveSongFromPlaylist(selectedPlaylist.id, songId) },
                    onMoveTrack = { from, to ->
                        onMoveSong(selectedPlaylist.id, selectedPlaylist.tracks, from, to)
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            smartCollectionTitle != null -> {
                SmartCollectionDetailContent(
                    tracks = smartCollectionTracks,
                    onPlayTracks = onPlayTracks,
                    modifier = Modifier.padding(innerPadding)
                )
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    item {
                        Text(
                            text = "Colecciones inteligentes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SmartCollectionCard(
                                title = "Favoritos",
                                count = favorites.size,
                                icon = Icons.Rounded.Favorite,
                                onClick = {
                                    smartCollectionTitle = "Favoritos"
                                    smartCollectionTracks = favorites
                                    onOpenSmartCollection("Favoritos", favorites)
                                }
                            )
                            SmartCollectionCard(
                                title = "Reproducidas recientemente",
                                count = recentlyPlayed.size,
                                icon = Icons.Rounded.History,
                                onClick = {
                                    smartCollectionTitle = "Reproducidas recientemente"
                                    smartCollectionTracks = recentlyPlayed
                                }
                            )
                            SmartCollectionCard(
                                title = "Más reproducidas",
                                count = mostPlayed.size,
                                icon = Icons.Rounded.TrendingUp,
                                onClick = {
                                    smartCollectionTitle = "Más reproducidas"
                                    smartCollectionTracks = mostPlayed
                                }
                            )
                            SmartCollectionCard(
                                title = "Agregadas recientemente",
                                count = recentlyAdded.size,
                                icon = Icons.Rounded.QueueMusic,
                                onClick = {
                                    smartCollectionTitle = "Agregadas recientemente"
                                    smartCollectionTracks = recentlyAdded
                                }
                            )
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Tus playlists (${playlists.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (playlists.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Crea tu primera playlist",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Organiza tus canciones favoritas y reordénalas arrastrando.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Button(onClick = { showCreateDialog = true }) {
                                        Text("Nueva playlist")
                                    }
                                }
                            }
                        }
                    } else {
                        items(playlists, key = { it.id }) { pl ->
                            PlaylistRowCard(
                                playlist = pl,
                                onClick = { selectedPlaylistId = pl.id }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "Nueva playlist",
            initialName = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                onCreatePlaylist(name)
                showCreateDialog = false
            }
        )
    }

    renameTarget?.let { target ->
        PlaylistNameDialog(
            title = "Renombrar playlist",
            initialName = target.name,
            onDismiss = { renameTarget = null },
            onConfirm = { newName ->
                onRenamePlaylist(target.id, newName)
                renameTarget = null
            }
        )
    }

    if (showAddSongsDialog && selectedPlaylist != null) {
        AddSongsToPlaylistDialog(
            allSongs = allSongs,
            existingIds = selectedPlaylist.tracks.map { it.id }.toSet(),
            onDismiss = { showAddSongsDialog = false },
            onAddTrack = { track -> onAddSongToPlaylist(selectedPlaylist.id, track) }
        )
    }
}

@Composable
private fun SmartCollectionCard(
    title: String,
    count: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlaylistRowCard(
    playlist: PlaylistSummary,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!playlist.coverUri.isNullOrBlank()) {
                AsyncImage(
                    model = playlist.coverUri,
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.img_default_cover),
                    contentDescription = playlist.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${playlist.trackCount} canciones • ${FormatUtils.formatDuration(playlist.totalDurationMs)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PlaylistDetailContent(
    playlist: PlaylistSummary,
    onPlayAll: (Boolean) -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onRemoveTrack: (String) -> Unit,
    onMoveTrack: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val availableCount = playlist.tracks.count { it.isAvailable }
    val unavailableCount = playlist.tracks.size - availableCount

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onPlayAll(false) },
                enabled = availableCount > 0,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reproducir")
            }
            OutlinedButton(
                onClick = { onPlayAll(true) },
                enabled = availableCount > 0,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Aleatorio")
            }
        }

        val statusSuffix = if (unavailableCount > 0) " • $unavailableCount no disponible(s)" else ""
        Text(
            text = "${playlist.trackCount} canciones$statusSuffix • ${FormatUtils.formatDuration(playlist.totalDurationMs)} • Mantén el asa para reordenar",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        if (playlist.tracks.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Aún no hay canciones en esta playlist.\nToca + para añadir.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(playlist.tracks, key = { _, t -> t.id }) { idx, track ->
                    val isDragging = draggingIndex == idx
                    val elevation by animateDpAsState(if (isDragging) 8.dp else 1.dp, label = "drag_elev")
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        tonalElevation = elevation,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .zIndex(if (isDragging) 2f else 0f)
                            .offset { IntOffset(0, if (isDragging) dragOffsetY.roundToInt() else 0) }
                            .clickable { onPlayTrackAt(idx) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DragHandle,
                                contentDescription = "Arrastrar para reordenar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(32.dp)
                                    .pointerInput(playlist.tracks.size, idx) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                draggingIndex = idx
                                                dragOffsetY = 0f
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                dragOffsetY += dragAmount.y
                                                val stepPx = 135f
                                                val currentIdx = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                                if (dragOffsetY > stepPx && currentIdx < playlist.tracks.lastIndex) {
                                                    onMoveTrack(currentIdx, currentIdx + 1)
                                                    draggingIndex = currentIdx + 1
                                                    dragOffsetY -= stepPx
                                                } else if (dragOffsetY < -stepPx && currentIdx > 0) {
                                                    onMoveTrack(currentIdx, currentIdx - 1)
                                                    draggingIndex = currentIdx - 1
                                                    dragOffsetY += stepPx
                                                }
                                            },
                                            onDragEnd = {
                                                draggingIndex = null
                                                dragOffsetY = 0f
                                            },
                                            onDragCancel = {
                                                draggingIndex = null
                                                dragOffsetY = 0f
                                            }
                                        )
                                    }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = if (track.isAvailable) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (track.isAvailable) {
                                        "${track.artist} • ${FormatUtils.formatDuration(track.durationMs)}"
                                    } else {
                                        "No disponible • Archivo eliminado"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (track.isAvailable) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (idx > 0) {
                                IconButton(onClick = { onMoveTrack(idx, idx - 1) }) {
                                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Subir", modifier = Modifier.size(18.dp))
                                }
                            }
                            if (idx < playlist.tracks.lastIndex) {
                                IconButton(onClick = { onMoveTrack(idx, idx + 1) }) {
                                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Bajar", modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onRemoveTrack(track.id) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Quitar de playlist")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmartCollectionDetailContent(
    tracks: List<Track>,
    onPlayTracks: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    if (tracks.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "Todavía no hay pistas en esta colección.",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = modifier.fillMaxSize()
        ) {
            itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTracks(tracks, idx) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(track.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(FormatUtils.formatDuration(track.durationMs), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistNameDialog(
    title: String,
    initialName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nombre de la playlist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name) },
                enabled = name.isNotBlank()
            ) { Text("Guardar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun AddSongsToPlaylistDialog(
    allSongs: List<Track>,
    existingIds: Set<String>,
    onDismiss: () -> Unit,
    onAddTrack: (Track) -> Unit
) {
    val candidates = allSongs.filter { it.id !in existingIds }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir canciones") },
        text = {
            if (candidates.isEmpty()) {
                Text("No hay más canciones disponibles para añadir.")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(candidates, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onAddTrack(track) }
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(track.artist, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Listo") }
        }
    )
}
