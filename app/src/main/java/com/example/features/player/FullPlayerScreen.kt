package com.example.features.player

import android.content.Context
import android.database.ContentObserver
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.config.AppConfig
import com.example.core.utils.FormatUtils
import com.example.data.model.PlaybackUiState
import com.example.data.model.RepeatModeState
import com.example.data.model.Track
import com.example.ui.components.ArchAlbumArtwork
import com.example.ui.components.AudioVisualizerOverlay
import com.example.ui.components.RotatingVinylDisc
import com.example.ui.components.VinylCircularSeekRing
import com.example.ui.theme.MusaHeartAccent

@Composable
fun FullPlayerScreen(
    playbackState: PlaybackUiState,
    animationsEnabled: Boolean,
    onCollapse: () -> Unit,
    onOpenTrackOptions: (Track) -> Unit,
    onOpenQueueSheet: () -> Unit,
    onToggleFavorite: (Track) -> Unit = {},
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

    val context = LocalContext.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
    }
    var volumeFraction by remember(audioManager) {
        val current = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8
        mutableFloatStateOf((current.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f))
    }

    // Sincronización con los botones físicos de volumen del teléfono
    DisposableEffect(context, audioManager) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                val cur = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: return
                volumeFraction = (cur.toFloat() / maxVolume.toFloat()).coerceIn(0f, 1f)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(
                Settings.System.CONTENT_URI,
                true,
                observer
            )
        }
        onDispose {
            runCatching { context.contentResolver.unregisterContentObserver(observer) }
        }
    }

    // Pausa rotación del vinilo cuando la pantalla no está activa
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_DESTROY -> false
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val track = playbackState.currentTrack
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var pendingSeekFraction by remember { mutableStateOf<Float?>(null) }

    // Al cambiar de canción se limpia cualquier seek pendiente para reiniciar limpiamente
    LaunchedEffect(track?.id) {
        isScrubbing = false
        pendingSeekFraction = null
        scrubFraction = 0f
    }

    // Evita saltos mientras ExoPlayer procesa el seek tras soltar el arco semicircular
    LaunchedEffect(pendingSeekFraction, playbackState.progress) {
        val target = pendingSeekFraction ?: return@LaunchedEffect
        if (kotlin.math.abs(playbackState.progress - target) < 0.03f) {
            pendingSeekFraction = null
        } else {
            delay(450L)
            pendingSeekFraction = null
        }
    }

    val displayedProgress = when {
        isScrubbing -> scrubFraction
        pendingSeekFraction != null -> pendingSeekFraction!!
        else -> playbackState.progress
    }.coerceIn(0f, 1f)

    val displayedElapsedMs = if ((isScrubbing || pendingSeekFraction != null) && playbackState.durationMs > 0L) {
        (playbackState.durationMs * displayedProgress).toLong()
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val screenHeight = maxHeight
        val isShortScreen = screenHeight < 640.dp
        val maxHeroHeight = if (isShortScreen) {
            (screenHeight * 0.48f).coerceIn(190.dp, 285.dp)
        } else {
            (screenHeight * 0.54f).coerceAtMost(430.dp)
        }
        val waveformHeight = if (isShortScreen) 44.dp else 64.dp
        val bottomPad = if (isShortScreen) 8.dp else 18.dp
        val playButtonSize = if (isShortScreen) 58.dp else 68.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Zona superior: Vinilo translúcido bajado hacia el centro + Semicírculo inferior de 180° + Portada en arco U con banner integrado
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth()
            ) {
                val baseArchWidth = (maxWidth * 0.48f).coerceIn(160.dp, 224.dp)
                val maxArchHeight = (maxHeroHeight - 44.dp).coerceAtLeast(150.dp)
                val archHeight = (baseArchWidth * 1.50f).coerceAtMost(minOf(342.dp, maxArchHeight))
                val archWidth = minOf(baseArchWidth, (archHeight / 1.40f).coerceAtLeast(112.dp))
                val ringGap = 10.dp
                val ringCanvasPad = 42.dp // espacio para grosor del anillo, halo y perilla dentro de la pantalla
                val maxVinylForWidth = (maxWidth - 52.dp).coerceAtLeast(136.dp)
                val maxVinylForHeight = (maxHeroHeight - 52.dp).coerceAtLeast(132.dp)
                val vinylDiameter = minOf(
                    (archWidth * 1.46f),
                    maxVinylForWidth,
                    maxVinylForHeight
                )
                val ringRadius = (vinylDiameter / 2f) + ringGap
                // Se sitúa el centro del vinilo más abajo (alrededor de la curva inferior de la portada) para lucir su forma completa
                val vinylCenterY = (archHeight * 0.72f).coerceAtLeast(vinylDiameter / 2f + 28.dp)
                val vinylTopOffset = (vinylCenterY - vinylDiameter / 2f).coerceAtLeast(16.dp)
                val heroHeight = maxOf(
                    archHeight + 22.dp,
                    vinylTopOffset + vinylDiameter + ringGap + 24.dp
                )
                val ringCanvasSize = vinylDiameter + ringCanvasPad
                val ringTopOffset = (vinylCenterY - ringCanvasSize / 2f).coerceAtLeast(0.dp)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                ) {
                    // Disco de vinilo translúcido esmerilado detrás de la portada (gira independientemente del progreso)
                    RotatingVinylDisc(
                        isPlaying = playbackState.isPlaying,
                        animationsEnabled = animationsEnabled,
                        isResumed = isResumed,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = vinylTopOffset)
                            .size(vinylDiameter)
                    )

                    // Único indicador de progreso: semicírculo inferior exacto de 180° (de izquierda 180° a derecha 0°)
                    VinylCircularSeekRing(
                        progress = displayedProgress,
                        enabled = track != null && playbackState.durationMs > 0L,
                        ringRadius = ringRadius,
                        onSeekStart = {
                            isScrubbing = true
                            scrubFraction = displayedProgress
                        },
                        onSeekFraction = { frac ->
                            scrubFraction = frac
                        },
                        onSeekFinish = { frac ->
                            pendingSeekFraction = frac
                            isScrubbing = false
                            onSeekFraction(frac)
                        },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = ringTopOffset)
                            .size(ringCanvasSize)
                    )

                    // Portada central alargada en arco U con banner translúcido integrado (siempre delante del disco)
                    ArchAlbumArtwork(
                        artworkUri = track?.artworkUri,
                        title = track?.title ?: AppConfig.APP_NAME,
                        artist = track?.artist ?: "Reproductor local",
                        showBottomLabels = true,
                        animationsEnabled = animationsEnabled,
                        elevation = 20.dp,
                        useFrostedBanner = true,
                        onBannerClick = if (track != null) onOpenQueueSheet else null,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .width(archWidth)
                            .height(archHeight)
                    )

                    // Botón regresar (<-) arriba a la izquierda
                    IconButton(
                        onClick = onCollapse,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .windowInsetsPadding(
                                WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Start)
                            )
                            .padding(start = 10.dp, top = 8.dp)
                            .size(48.dp)
                            .testTag("collapse_player_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Volver a biblioteca",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                // Acciones superiores derechas: Corazón Favorito + Opciones (3 puntos verticales)
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.End)
                        )
                        .padding(end = 6.dp, top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (track != null) onToggleFavorite(track) },
                        enabled = track != null,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_favorite_button")
                    ) {
                        val isFav = track?.isFavorite == true
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isFav) "Quitar de favoritos" else "Agregar a favoritos",
                            tint = if (isFav) MusaHeartAccent else MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                    IconButton(
                        onClick = {
                            if (track != null) onOpenTrackOptions(track) else onOpenQueueSheet()
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("player_options_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Opciones de la canción",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Tiempos actual y total alineados a izquierda y derecha bajo el semicírculo inferior (sin barra recta duplicada)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 360.dp)
                .padding(horizontal = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = FormatUtils.formatDuration(displayedElapsedMs),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                    fontSize = 13.sp
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.testTag("player_elapsed_time")
            )
            Text(
                text = FormatUtils.formatDuration(playbackState.durationMs),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                    fontSize = 13.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("player_total_time")
            )
        }

        Spacer(modifier = Modifier.weight(0.55f))

        // Visualizador de onda lavanda real (FFT PCM)
        AudioVisualizerOverlay(
            bars = playbackState.spectrumBars,
            isPlaying = playbackState.isPlaying && isResumed,
            animationsEnabled = animationsEnabled,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .padding(horizontal = 28.dp)
                .height(waveformHeight)
        )

        Spacer(modifier = Modifier.weight(0.5f))

        // 5 controles de transporte: Aleatorio, Anterior, Play/Pause navy grande, Siguiente, Repetición
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 20.dp),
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
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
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
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.secondary,
                shape = CircleShape,
                shadowElevation = 10.dp,
                modifier = Modifier
                    .size(playButtonSize)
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
                            color = MaterialTheme.colorScheme.onSecondary,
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
                                tint = MaterialTheme.colorScheme.onSecondary,
                                modifier = Modifier.size(32.dp)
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
                    tint = MaterialTheme.colorScheme.secondary,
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
                        MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f)
                    },
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(modifier = Modifier.weight(0.35f))

        // Fila inferior de utilidades: Volumen real STREAM_MUSIC + Ecualizador
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .navigationBarsPadding()
                .windowInsetsPadding(
                    WindowInsets.displayCutout.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                )
                .padding(start = 16.dp, end = 16.dp, bottom = bottomPad),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    val am = audioManager ?: return@IconButton
                    val next = if (volumeFraction > 0.02f) 0f else 0.5f
                    volumeFraction = next
                    am.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (next * maxVolume).toInt().coerceIn(0, maxVolume),
                        0
                    )
                },
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_volume_mute_button")
            ) {
                val volIcon = when {
                    volumeFraction <= 0.01f -> Icons.AutoMirrored.Rounded.VolumeOff
                    volumeFraction < 0.5f -> Icons.AutoMirrored.Rounded.VolumeDown
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                }
                Icon(
                    imageVector = volIcon,
                    contentDescription = if (volumeFraction <= 0.01f) "Activar sonido" else "Silenciar",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }

            Slider(
                value = volumeFraction,
                onValueChange = { frac ->
                    volumeFraction = frac.coerceIn(0f, 1f)
                    audioManager?.setStreamVolume(
                        AudioManager.STREAM_MUSIC,
                        (volumeFraction * maxVolume).toInt().coerceIn(0, maxVolume),
                        0
                    )
                },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("player_volume_slider")
            )

            IconButton(
                onClick = onOpenEqualizer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("player_equalizer_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Tune,
                    contentDescription = "Abrir ecualizador",
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
    }
}
