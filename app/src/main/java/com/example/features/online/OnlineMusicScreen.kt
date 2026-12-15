package com.example.features.online

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistRemove
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.core.utils.FormatUtils
import com.example.data.model.OnlineTrackResult
import com.example.data.model.Track
import com.example.ui.theme.MusaHeartAccent
import com.example.ui.viewmodel.OnlineSourceTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnlineMusicScreen(
    selectedTab: OnlineSourceTab,
    results: List<OnlineTrackResult>,
    savedOnlineTracks: List<Track>,
    isLoading: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onOpenRadioSection: () -> Unit = {},
    onSelectTab: (OnlineSourceTab) -> Unit,
    onSearch: (String, OnlineSourceTab) -> Unit,
    onPlayItem: (OnlineTrackResult) -> Unit,
    onSaveItemToOnlineLibrary: (OnlineTrackResult) -> Unit,
    onDownloadItem: (OnlineTrackResult) -> Unit,
    onQueueItem: (OnlineTrackResult) -> Unit,
    onPlaySavedTrack: (Track) -> Unit,
    onQueueSavedTrack: (Track) -> Unit,
    onToggleFavoriteSavedTrack: (Track) -> Unit,
    onRemoveSavedTrack: (Track) -> Unit,
    onAddCustomStream: (String, String, String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showCustomStreamDialog by remember { mutableStateOf(false) }
    val savedIds = remember(savedOnlineTracks) { savedOnlineTracks.map { it.id }.toSet() }

    LaunchedEffect(Unit) {
        if (results.isEmpty() && !isLoading) {
            onSearch("", OnlineSourceTab.ARCHIVE)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.displayCutout,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                title = { Text("Biblioteca Online") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenRadioSection,
                        modifier = Modifier.testTag("online_open_radio_btn")
                    ) {
                        Icon(Icons.Rounded.Radio, contentDescription = "Ir a Radio FM y Online")
                    }
                    IconButton(
                        onClick = { showCustomStreamDialog = true },
                        modifier = Modifier.testTag("add_custom_stream_btn")
                    ) {
                        Icon(Icons.Rounded.AddLink, contentDescription = "Añadir stream propio")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(selectedTabIndex = selectedTab.ordinal) {
                OnlineSourceTab.entries.forEach { tab ->
                    val label = if (tab == OnlineSourceTab.MY_ONLINE) {
                        "${tab.label} (${savedOnlineTracks.size})"
                    } else {
                        tab.label
                    }
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        text = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }

            if (selectedTab == OnlineSourceTab.ARCHIVE) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text("Buscar en Internet Archive (jazz, ambient, rock...)")
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSearch(query, OnlineSourceTab.ARCHIVE) }),
                        trailingIcon = {
                            IconButton(onClick = { onSearch(query, OnlineSourceTab.ARCHIVE) }) {
                                Icon(Icons.Rounded.Search, contentDescription = "Buscar")
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Consultando Internet Archive...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    errorMessage != null -> {
                        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("No se pudo conectar", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(errorMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(14.dp))
                                Button(onClick = { onSearch(query, OnlineSourceTab.ARCHIVE) }) {
                                    Text("Reintentar")
                                }
                            }
                        }
                    }
                    results.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("No se encontraron resultados.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(results, key = { it.id }) { item ->
                                OnlineResultCard(
                                    item = item,
                                    isSavedInOnlineLibrary = item.id in savedIds,
                                    onPlay = { onPlayItem(item) },
                                    onSave = { onSaveItemToOnlineLibrary(item) },
                                    onQueue = { onQueueItem(item) },
                                    onDownload = { onDownloadItem(item) }
                                )
                            }
                        }
                    }
                }
            } else {
                if (savedOnlineTracks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Tu Biblioteca Online está vacía",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Guarda canciones desde Internet Archive o agrega streams propios sin mezclarlos con tu música local.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            OutlinedButton(onClick = { onSelectTab(OnlineSourceTab.ARCHIVE) }) {
                                Text("Explorar Internet Archive")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(savedOnlineTracks, key = { it.id }) { track ->
                            SavedOnlineTrackCard(
                                track = track,
                                onPlay = { onPlaySavedTrack(track) },
                                onQueue = { onQueueSavedTrack(track) },
                                onToggleFavorite = { onToggleFavoriteSavedTrack(track) },
                                onRemoveFromLibrary = { onRemoveSavedTrack(track) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCustomStreamDialog) {
        CustomStreamDialog(
            onDismiss = { showCustomStreamDialog = false },
            onConfirm = { title, artist, url ->
                onAddCustomStream(title, artist, url)
                showCustomStreamDialog = false
            }
        )
    }
}

@Composable
private fun OnlineResultCard(
    item: OnlineTrackResult,
    isSavedInOnlineLibrary: Boolean,
    onPlay: () -> Unit,
    onSave: () -> Unit,
    onQueue: () -> Unit,
    onDownload: () -> Unit
) {
    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!item.artworkUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = item.artworkUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    error = {
                        Image(
                            painter = painterResource(id = R.drawable.img_default_cover),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CloudQueue, contentDescription = null)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val meta = buildString {
                    append(item.formatLabel)
                    if (item.durationMs > 0L) {
                        append(" • ")
                        append(FormatUtils.formatDuration(item.durationMs))
                    }
                    if (!item.licenseName.isNullOrBlank()) {
                        append(" • ")
                        append(item.licenseName)
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Reproducir")
            }
            IconButton(onClick = onSave) {
                Icon(
                    imageVector = if (isSavedInOnlineLibrary) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                    contentDescription = "Guardar en Biblioteca Online",
                    tint = if (isSavedInOnlineLibrary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onQueue) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Añadir a cola")
            }
            if (item.isDownloadAllowed) {
                IconButton(onClick = onDownload) {
                    Icon(Icons.Rounded.Download, contentDescription = "Descargar pista autorizada")
                }
            }
        }
    }
}

@Composable
private fun SavedOnlineTrackCard(
    track: Track,
    onPlay: () -> Unit,
    onQueue: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveFromLibrary: () -> Unit
) {
    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("online_library_card_${track.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.CloudQueue, contentDescription = null)
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${track.mimeType}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (track.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (track.isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onQueue) {
                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Añadir a cola")
            }
            IconButton(
                onClick = onRemoveFromLibrary,
                modifier = Modifier.testTag("remove_online_track_${track.id}")
            ) {
                Icon(Icons.Rounded.PlaylistRemove, contentDescription = "Quitar de Biblioteca Online")
            }
        }
    }
}

@Composable
private fun CustomStreamDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Añadir stream compatible") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = artist,
                    onValueChange = { artist = it },
                    label = { Text("Emisora / Autor") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL HTTP/HTTPS (MP3, AAC, HLS)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, artist, url) },
                enabled = url.startsWith("http://") || url.startsWith("https://")
            ) { Text("Reproducir") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
