package com.example.features.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.AppConfig
import com.example.core.utils.FormatUtils
import com.example.data.model.PlaybackUiState
import com.example.data.model.Track
import com.example.ui.components.ArchAlbumArtwork
import com.example.ui.components.CircularPlayProgressButton
import com.example.ui.components.MiniWaveIndicator
import com.example.ui.components.StaggeredMenuIcon
import com.example.ui.theme.MusaHeartAccent
import com.example.ui.viewmodel.LibraryCollectionFilter

@Composable
fun LibraryScreen(
    songs: List<Track>,
    allSongsCount: Int,
    playbackState: PlaybackUiState,
    searchQuery: String,
    showSearchBar: Boolean,
    collectionFilter: LibraryCollectionFilter,
    selectedArtist: String?,
    selectedAlbum: String?,
    isScanning: Boolean,
    animationsEnabled: Boolean,
    hasAudioPermission: Boolean,
    onOpenDrawer: () -> Unit,
    onOpenOptions: () -> Unit,
    onToggleSearchBar: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectCollectionFilter: (LibraryCollectionFilter) -> Unit,
    onClearArtistAlbumFilter: () -> Unit,
    onRequestAudioPermission: () -> Unit,
    onImportAudioFiles: () -> Unit,
    onOpenOnlineMusic: () -> Unit,
    onPlayTrackAt: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onExpandPlayer: () -> Unit,
    onTrackLongPress: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTrack = playbackState.currentTrack ?: songs.firstOrNull()
    val hasActiveFilter = collectionFilter != LibraryCollectionFilter.ALL ||
        selectedArtist != null ||
        selectedAlbum != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Zona superior: Arco central con portada + botones laterales (Fiel a Imagen 1)
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            val archWidth = (maxWidth * 0.50f).coerceIn(176.dp, 248.dp)
            val archHeight = (archWidth * 1.38f).coerceAtMost(310.dp)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(archHeight)
            ) {
                // Portada en arco U pegada al borde superior
                ArchAlbumArtwork(
                    artworkUri = activeTrack?.artworkUri,
                    title = activeTrack?.title ?: AppConfig.APP_NAME,
                    artist = activeTrack?.artist ?: "Biblioteca musical",
                    showBottomLabels = true,
                    showVisualizer = false,
                    isPlaying = playbackState.isPlaying,
                    spectrumBars = playbackState.spectrumBars,
                    animationsEnabled = animationsEnabled,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(archWidth)
                        .height(archHeight)
                        .clickable {
                            if (playbackState.currentTrack != null) {
                                onExpandPlayer()
                            } else if (songs.isNotEmpty()) {
                                onPlayTrackAt(0)
                            }
                        }
                )

                // Botón menú superior izquierdo (dos líneas escalonadas)
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
                        )
                        .padding(start = 14.dp, top = 16.dp)
                        .size(48.dp)
                        .testTag("menu_button")
                ) {
                    StaggeredMenuIcon(color = MaterialTheme.colorScheme.onBackground)
                }

                // Botón opciones superior derecho (...)
                IconButton(
                    onClick = onOpenOptions,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                        )
                        .padding(end = 14.dp, top = 16.dp)
                        .size(48.dp)
                        .testTag("library_options_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Opciones de biblioteca",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        if (isScanning) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp, vertical = 6.dp)
                    .height(2.dp)
            )
        }

        // Buscador colapsable cuando el usuario lo activa desde opciones
        AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Buscar canción, artista o álbum...") },
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null)
                },
                trailingIcon = {
                    IconButton(onClick = {
                        if (searchQuery.isNotEmpty()) onSearchQueryChange("")
                        else onToggleSearchBar(false)
                    }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Cerrar búsqueda")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
                    .testTag("library_search_input")
            )
        }

        // Chips de filtro solo si hay filtro activo (mantiene la limpieza de Imagen 1)
        AnimatedVisibility(
            visible = hasActiveFilter,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LibraryCollectionFilter.entries) { filter ->
                    FilterChip(
                        selected = collectionFilter == filter,
                        onClick = { onSelectCollectionFilter(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
                if (selectedArtist != null || selectedAlbum != null) {
                    item {
                        FilterChip(
                            selected = true,
                            onClick = onClearArtistAlbumFilter,
                            label = {
                                Text(selectedArtist ?: selectedAlbum ?: "Filtro", maxLines = 1)
                            },
                            trailingIcon = {
                                Icon(Icons.Rounded.Close, contentDescription = "Quitar filtro", modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }
        }

        // Lista vertical de canciones (Fiel a Imagen 1)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (songs.isEmpty()) {
                EmptyLibraryState(
                    allSongsCount = allSongsCount,
                    hasAudioPermission = hasAudioPermission,
                    onRequestAudioPermission = onRequestAudioPermission,
                    onImportAudioFiles = onImportAudioFiles,
                    onOpenOnlineMusic = onOpenOnlineMusic,
                    onClearFilters = {
                        onSelectCollectionFilter(LibraryCollectionFilter.ALL)
                        onSearchQueryChange("")
                        onClearArtistAlbumFilter()
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 620.dp)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(horizontal = 26.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(
                        items = songs,
                        key = { _, item -> item.id }
                    ) { index, track ->
                        val isCurrent = playbackState.currentTrack?.id == track.id
                        SongListRow(
                            track = track,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && playbackState.isPlaying,
                            animationsEnabled = animationsEnabled,
                            onClick = {
                                if (isCurrent) onTogglePlayPause() else onPlayTrackAt(index)
                            },
                            onLongClick = { onTrackLongPress(track) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        // Mini reproductor inferior (Fiel a Imagen 1)
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = playbackState.currentTrack != null || songs.isNotEmpty()) {
                    if (playbackState.currentTrack == null && songs.isNotEmpty()) {
                        onPlayTrackAt(0)
                    }
                    onExpandPlayer()
                }
                .testTag("mini_player_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        if (playbackState.currentTrack == null && songs.isNotEmpty()) {
                            onPlayTrackAt(0)
                        }
                        onExpandPlayer()
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("expand_player_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Expandir reproductor",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = playbackState.currentTrack?.title
                            ?: songs.firstOrNull()?.title
                            ?: "Sin pista seleccionada",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = playbackState.currentTrack?.artist
                            ?: songs.firstOrNull()?.artist
                            ?: "Toca una canción para empezar",
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                CircularPlayProgressButton(
                    isPlaying = playbackState.isPlaying,
                    progress = playbackState.progress,
                    onClick = {
                        if (playbackState.currentTrack != null) {
                            onTogglePlayPause()
                        } else if (songs.isNotEmpty()) {
                            onPlayTrackAt(0)
                        }
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongListRow(
    track: Track,
    isCurrent: Boolean,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val titleColor by animateColorAsState(
        targetValue = if (isCurrent) {
            MaterialTheme.colorScheme.onBackground
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(if (animationsEnabled) 220 else 0),
        label = "row_title_color"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 8.dp, vertical = 14.dp)
            .testTag("song_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Icono izquierdo: Pausar oscuro si está sonando, triángulo sutil si no
        Icon(
            imageVector = if (isCurrent && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (isCurrent && isPlaying) "Pausar" else "Reproducir",
            tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.size(if (isCurrent) 18.dp else 16.dp)
        )

        Spacer(modifier = Modifier.width(14.dp))

        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 15.sp
                ),
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isCurrent) {
                Spacer(modifier = Modifier.width(10.dp))
                MiniWaveIndicator(
                    isPlaying = isPlaying,
                    animationsEnabled = animationsEnabled,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (track.isFavorite) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = "Favorita",
                tint = MusaHeartAccent,
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .size(14.dp)
            )
        } else {
            Spacer(modifier = Modifier.width(10.dp))
        }

        Text(
            text = if (track.isLiveStream) "EN VIVO" else FormatUtils.formatDuration(track.durationMs),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                fontFeatureSettings = "tnum",
                fontSize = 13.sp
            ),
            color = if (isCurrent) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
        )

        IconButton(
            onClick = onLongClick,
            modifier = Modifier
                .size(36.dp)
                .testTag("song_menu_${track.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Opciones de ${track.title}",
                tint = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    allSongsCount: Int,
    hasAudioPermission: Boolean,
    onRequestAudioPermission: () -> Unit,
    onImportAudioFiles: () -> Unit,
    onOpenOnlineMusic: () -> Unit,
    onClearFilters: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outlineVariant,
            modifier = Modifier.size(44.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (allSongsCount > 0) {
                "No hay canciones con el filtro actual"
            } else {
                "Tu biblioteca local está vacía"
            },
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (allSongsCount > 0) {
                "Prueba limpiar la búsqueda o cambiar la colección."
            } else {
                "Escanea tus MP3, FLAC, M4A o WAV del dispositivo o explora música gratuita legal."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(18.dp))

        if (allSongsCount > 0) {
            Button(
                onClick = onClearFilters,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                Text("Mostrar todas las canciones")
            }
        } else {
            if (!hasAudioPermission) {
                Button(
                    onClick = onRequestAudioPermission,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().testTag("grant_audio_permission_btn")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Escanear música del teléfono")
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onImportAudioFiles,
                modifier = Modifier.fillMaxWidth().testTag("import_audio_btn")
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Importar MP3 / FLAC / WAV")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenOnlineMusic,
                modifier = Modifier.fillMaxWidth().testTag("open_online_from_empty_btn")
            ) {
                Icon(Icons.Rounded.CloudQueue, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Explorar música online gratis")
            }
        }
    }
}
