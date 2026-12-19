package com.example.features.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.AppConfig
import com.example.core.utils.FormatUtils
import com.example.data.model.PlaybackUiState
import com.example.data.model.Track
import com.example.ui.components.ArchAlbumArtwork
import com.example.ui.components.StaggeredMenuIcon
import com.example.ui.components.TrackThumbnail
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
    selectedFolder: String? = null,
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
    onPlayTrackAt: (Int) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onExpandPlayer: () -> Unit,
    onTrackLongPress: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTrack = playbackState.currentTrack ?: songs.firstOrNull()
    val hasActiveFilter = collectionFilter != LibraryCollectionFilter.ALL ||
        selectedArtist != null ||
        selectedAlbum != null ||
        selectedFolder != null

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Cabecera con portada en arco U (sin disco ni anillo circular) fiel al mockup izquierdo
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            val archWidth = (maxWidth * 0.48f).coerceIn(170.dp, 240.dp)
            val archHeight = (archWidth * 1.42f).coerceAtMost(310.dp)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(archHeight)
            ) {
                ArchAlbumArtwork(
                    artworkUri = activeTrack?.artworkUri,
                    title = activeTrack?.title ?: AppConfig.APP_NAME,
                    artist = activeTrack?.artist ?: "Biblioteca local",
                    showBottomLabels = true,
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

                // Menú lateral superior izquierdo
                IconButton(
                    onClick = onOpenDrawer,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
                        )
                        .padding(start = 12.dp, top = 8.dp)
                        .size(48.dp)
                        .testTag("menu_button")
                ) {
                    StaggeredMenuIcon(color = MaterialTheme.colorScheme.onBackground)
                }

                // Opciones de biblioteca superior derecho (3 puntos verticales)
                IconButton(
                    onClick = onOpenOptions,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                        )
                        .padding(end = 12.dp, top = 8.dp)
                        .size(48.dp)
                        .testTag("library_options_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Opciones de biblioteca",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        if (isScanning) {
            LinearProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 6.dp)
                    .height(2.dp)
            )
        }

        // Buscador colapsable cuando se activa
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
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .testTag("library_search_input")
            )
        }

        // Chips de filtro solo visibles cuando hay filtro activo
        AnimatedVisibility(
            visible = hasActiveFilter,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(LibraryCollectionFilter.entries) { filter ->
                    FilterChip(
                        selected = collectionFilter == filter,
                        onClick = { onSelectCollectionFilter(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) }
                    )
                }
                val activeSpecific = selectedArtist ?: selectedAlbum ?: selectedFolder
                if (activeSpecific != null) {
                    item {
                        FilterChip(
                            selected = true,
                            onClick = onClearArtistAlbumFilter,
                            label = { Text(activeSpecific, maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Quitar filtro",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        )
                    }
                }
            }
        }

        // Lista de canciones con fila activa en cápsula lavanda y miniaturas en inactivas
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            onMoreClick = { onTrackLongPress(track) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }

        // Mini reproductor inferior en cápsula lavanda suave con botones Prev / Play navy / Next / ^
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .windowInsetsPadding(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(22.dp),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .align(Alignment.Center)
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
                        .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackThumbnail(
                        artworkUri = activeTrack?.artworkUri,
                        contentDescription = activeTrack?.title ?: "Portada actual",
                        size = 44.dp,
                        cornerRadius = 11.dp
                    )

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = playbackState.currentTrack?.title
                                ?: songs.firstOrNull()?.title
                                ?: "Sin pista seleccionada",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(1.dp))
                        Text(
                            text = playbackState.currentTrack?.artist
                                ?: songs.firstOrNull()?.artist
                                ?: "Tu biblioteca local",
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = onSkipPrevious,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Canción anterior",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Botón Play/Pause circular índigo oscuro (#141326) dentro de área táctil de 48.dp
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                if (playbackState.currentTrack != null) {
                                    onTogglePlayPause()
                                } else if (songs.isNotEmpty()) {
                                    onPlayTrackAt(0)
                                }
                            }
                            .testTag("mini_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondary,
                            shape = CircleShape,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playbackState.isPlaying) "Pausar" else "Reproducir",
                                    tint = MaterialTheme.colorScheme.onSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mini_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Siguiente canción",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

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
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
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
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = tween(if (animationsEnabled) 220 else 0),
        label = "row_bg_color"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onMoreClick
            )
            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
            .testTag(if (isCurrent) "song_row_active_${track.id}" else "song_row_${track.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isCurrent) {
            // Fila activa: botón circular lavanda vibrante con Play/Pause blanco
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .testTag("active_row_play_badge"),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = CircleShape,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pausar ${track.title}" else "Reproducir ${track.title}",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        } else {
            // Fila inactiva: miniatura cuadrada redondeada de 44.dp
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center
            ) {
                TrackThumbnail(
                    artworkUri = track.artworkUri,
                    contentDescription = "Portada de ${track.title}",
                    size = 44.dp,
                    cornerRadius = 11.dp
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = track.artist,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.isFavorite) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = "Favorita",
                        tint = MusaHeartAccent,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        Text(
            text = FormatUtils.formatDuration(track.durationMs),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
                fontSize = 13.sp
            ),
            color = if (isCurrent) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant
        )

        IconButton(
            onClick = onMoreClick,
            modifier = Modifier
                .size(48.dp)
                .testTag("song_menu_${track.id}")
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Opciones de ${track.title}",
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.78f),
                modifier = Modifier.size(20.dp)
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
            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = if (allSongsCount > 0) {
                "No hay canciones con el filtro actual"
            } else {
                "Tu biblioteca local está vacía"
            },
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (allSongsCount > 0) {
                "Prueba limpiar la búsqueda o cambiar la colección."
            } else {
                "Escanea tus archivos MP3, FLAC, M4A o WAV almacenados en tu teléfono o tarjeta SD."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(20.dp))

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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("grant_audio_permission_btn")
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Escanear música del teléfono")
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
            OutlinedButton(
                onClick = onImportAudioFiles,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_audio_btn")
            ) {
                Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Importar MP3 / FLAC / WAV")
            }
        }
    }
}
