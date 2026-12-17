package com.example.features.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.config.AppConfig
import com.example.core.utils.FormatUtils
import com.example.data.model.PlaybackUiState
import com.example.data.model.RepeatModeState
import com.example.data.model.Track
import com.example.ui.components.ArchAlbumArtwork
import com.example.ui.components.CurvedArcSeekBar

@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    animationsEnabled: Boolean,
    onCollapse: () -> Unit,
    onOpenTrackOptions: (Track) -> Unit,
    onOpenQueueSheet: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onOpenEqualizer: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onCollapse)

    val track = playbackState.currentTrack
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    val displayedProgress = if (isScrubbing) scrubFraction else playbackState.progress
    val displayedElapsedMs = if (isScrubbing && playbackState.durationMs > 0L) {
        (playbackState.durationMs * scrubFraction).toLong()
    } else {
        playbackState.positionMs
    }

    val playButtonScale by animateFloatAsState(
        targetValue = if (playbackState.isPlaying) 1.0f else 0.96f,
        animationSpec = if (animationsEnabled) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "full_play_scale"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Zona superior: Portada U grande centrada + visualizador + arco de progreso curvo (Fiel a Imagen 2)
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth()
        ) {
            val archWidth = (maxWidth * 0.56f).coerceIn(196.dp, 286.dp)
            val archHeight = (archWidth * 1.42f).coerceAtMost(356.dp)
            val arcContainerHeight = archHeight + 28.dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(arcContainerHeight)
            ) {
                // Portada en arco U centrada desde arriba
                ArchAlbumArtwork(
                    artworkUri = track?.artworkUri,
                    title = track?.title ?: AppConfig.APP_NAME,
                    artist = track?.artist ?: "",
                    showBottomLabels = false,
                    showVisualizer = true,
                    isPlaying = playbackState.isPlaying,
                    spectrumBars = playbackState.spectrumBars,
                    animationsEnabled = animationsEnabled,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(archWidth)
                        .height(archHeight)
                )

                // Barra de progreso curva rodeando la base de la portada
                CurvedArcSeekBar(
                    progress = displayedProgress,
                    enabled = track != null && playbackState.durationMs > 0L,
                    archWidth = archWidth,
                    gapFromArch = 15.dp,
                    onSeekStart = {
                        isScrubbing = true
                        scrubFraction = playbackState.progress
                    },
                    onSeekFraction = { frac ->
                        scrubFraction = frac
                    },
                    onSeekFinish = { frac ->
                        onSeekFraction(frac)
                        isScrubbing = false
                    },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .width(archWidth + 56.dp)
                        .height(arcContainerHeight)
                        .testTag("curved_arc_seekbar")
                )

                // Botón regresar (<) arriba a la izquierda
                IconButton(
                    onClick = onCollapse,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
                        )
                        .padding(start = 14.dp, top = 16.dp)
                        .size(48.dp)
                        .testTag("collapse_player_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Volver a biblioteca",
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(28.dp)
                    )
                }

                // Botón opciones (...) arriba a la derecha
                IconButton(
                    onClick = {
                        if (track != null) {
                            onOpenTrackOptions(track)
                        } else {
                            onOpenEqualizer()
                        }
                    },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                        )
                        .padding(end = 14.dp, top = 16.dp)
                        .size(48.dp)
                        .testTag("player_options_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Opciones de la canción",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tiempo transcurrido ~ Duración total (o estado EN VIVO / Conectando... para Radio Online)
        val totalLabel = when {
            track?.isLiveStream == true && playbackState.isBuffering -> "CONECTANDO..."
            track?.isLiveStream == true -> "EN VIVO"
            playbackState.durationMs > 0L -> FormatUtils.formatDuration(playbackState.durationMs)
            else -> "0:00"
        }
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onBackground,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(FormatUtils.formatDuration(displayedElapsedMs))
                }
                withStyle(
                    SpanStyle(
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Normal
                    )
                ) {
                    append(" ~ ")
                    append(totalLabel)
                }
            },
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 13.sp,
                fontFeatureSettings = "tnum"
            ),
            modifier = Modifier.testTag("player_time_or_live_label")
        )

        Spacer(modifier = Modifier.weight(0.55f))

        // Nombre de canción y artista centrados (y metadatos ICY reales si el stream los emite)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AnimatedContent(
                targetState = track?.title ?: "Sin reproducción",
                transitionSpec = {
                    if (animationsEnabled) {
                        fadeIn(tween(240)) togetherWith fadeOut(tween(180))
                    } else {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    }
                },
                label = "player_title_anim"
            ) { currentTitle ->
                Text(
                    text = currentTitle,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = track?.artist ?: "Selecciona una pista de tu biblioteca",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            val realIcy = playbackState.liveStreamMetadata
            if (track?.isLiveStream == true && !realIcy.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Sonando: $realIcy",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("player_live_icy_metadata")
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.65f))

        // Fila de 5 controles: Aleatorio, Anterior, Play/Pause circular grande, Siguiente, Repetición
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("shuffle_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Modo aleatorio",
                    tint = if (playbackState.shuffleEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("previous_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Canción anterior",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }

            // Botón Play / Pause circular grande (#28303E)
            Surface(
                color = MaterialTheme.colorScheme.primary,
                shape = CircleShape,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .size(66.dp)
                    .scale(playButtonScale)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true),
                        role = Role.Button,
                        onClick = onTogglePlayPause
                    )
                    .testTag("full_play_pause_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (playbackState.isBuffering) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp)
                        )
                    } else {
                        AnimatedContent(
                            targetState = playbackState.isPlaying,
                            transitionSpec = {
                                (scaleIn(tween(180)) + fadeIn(tween(150))) togetherWith
                                    (scaleOut(tween(150)) + fadeOut(tween(150)))
                            },
                            label = "full_play_icon"
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (playing) "Pausar" else "Reproducir",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }

            IconButton(
                onClick = onSkipNext,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("next_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Siguiente canción",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                )
            }

            IconButton(
                onClick = onCycleRepeatMode,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("repeat_button")
            ) {
                Icon(
                    imageVector = if (playbackState.repeatMode == RepeatModeState.ONE) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = "Repetir",
                    tint = if (playbackState.repeatMode != RepeatModeState.OFF) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.45f))

        // Chevron inferior centrado para abrir cola de reproducción y acciones rápidas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(bottom = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            IconButton(
                onClick = onOpenQueueSheet,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("open_queue_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Ver cola de reproducción",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
