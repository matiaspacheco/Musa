package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.example.R
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * Logotipo original de MUSA dibujado de forma independiente en Canvas.
 */
@Composable
fun MusaLogo(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    animated: Boolean = true
) {
    val pulse by if (animated) {
        rememberInfiniteTransition(label = "logo_pulse").animateFloat(
            initialValue = 0.88f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_val"
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.085f

        // Onda M estilizada simétrica
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.56f)
            lineTo(w * 0.22f, h * (0.56f - 0.18f * pulse))
            lineTo(w * 0.32f, h * 0.72f)
            lineTo(w * 0.43f, h * (0.24f + (1f - pulse) * 0.08f))
            lineTo(w * 0.50f, h * 0.62f)
            lineTo(w * 0.57f, h * (0.24f + (1f - pulse) * 0.08f))
            lineTo(w * 0.68f, h * 0.72f)
            lineTo(w * 0.78f, h * (0.56f - 0.18f * pulse))
            lineTo(w * 0.90f, h * 0.56f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = strokeW, cap = StrokeCap.Round)
        )
    }
}

/**
 * Icono de menú minimalista de dos líneas asimétricas (fiel a la esquina superior izquierda).
 */
@Composable
fun StaggeredMenuIcon(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val stroke = 2.4.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height * 0.34f),
            end = Offset(size.width * 0.92f, size.height * 0.34f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(0f, size.height * 0.68f),
            end = Offset(size.width * 0.56f, size.height * 0.68f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Indicador de reproducción animado junto al título de la pista activa en la lista.
 */
@Composable
fun MiniWaveIndicator(
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "mini_wave")
    val bar1 by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "b1"
    )
    val bar2 by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(340, easing = LinearEasing), RepeatMode.Reverse),
        label = "b2"
    )
    val bar3 by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(490, easing = LinearEasing), RepeatMode.Reverse),
        label = "b3"
    )

    val heights = if (isPlaying && animationsEnabled) {
        listOf(bar1, bar2, bar3)
    } else if (isPlaying) {
        listOf(0.55f, 0.95f, 0.65f)
    } else {
        listOf(0.3f, 0.45f, 0.3f)
    }

    Canvas(modifier = modifier.size(width = 14.dp, height = 12.dp)) {
        val barWidth = 2.2.dp.toPx()
        val gap = (size.width - barWidth * 3) / 2f
        heights.forEachIndexed { idx, frac ->
            val bh = (size.height * frac).coerceAtLeast(3.dp.toPx())
            val x = idx * (barWidth + gap)
            val y = (size.height - bh) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Portada principal en forma de arco U invertido superior (idéntica a ambas imágenes de referencia).
 */
@Composable
fun ArchAlbumArtwork(
    artworkUri: String?,
    title: String,
    artist: String,
    showBottomLabels: Boolean,
    showVisualizer: Boolean,
    isPlaying: Boolean,
    spectrumBars: List<Float>,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val archShape = RoundedCornerShape(bottomStartPercent = 50, bottomEndPercent = 50)
    val context = LocalContext.current

    Box(
        modifier = modifier
            .shadow(
                elevation = 16.dp,
                shape = archShape,
                ambientColor = Color.Black.copy(alpha = 0.16f),
                spotColor = Color.Black.copy(alpha = 0.22f)
            )
            .clip(archShape)
            .background(Color(0xFF10181B))
    ) {
        AnimatedContent(
            targetState = artworkUri,
            transitionSpec = {
                if (animationsEnabled) {
                    (fadeIn(tween(340)) + scaleIn(initialScale = 1.04f, animationSpec = tween(340))) togetherWith
                        (fadeOut(tween(240)) + scaleOut(targetScale = 0.98f, animationSpec = tween(240)))
                } else {
                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                }
            },
            label = "arch_art_transition"
        ) { currentArt ->
            if (!currentArt.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(currentArt)
                        .crossfade(animationsEnabled)
                        .build(),
                    contentDescription = "Portada de $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    loading = {
                        Image(
                            painter = painterResource(id = R.drawable.img_default_cover),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    },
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
                Image(
                    painter = painterResource(id = R.drawable.img_default_cover),
                    contentDescription = "Portada predeterminada de $title",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Degradado inferior sutil para lectura de título/visualizador sobre la portada
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.52f to Color.Black.copy(alpha = 0.10f),
                        1.0f to Color.Black.copy(alpha = 0.68f)
                    )
                )
        )

        if (showBottomLabels) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 18.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 17.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = artist,
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (showVisualizer) {
            AudioVisualizerOverlay(
                bars = spectrumBars,
                isPlaying = isPlaying,
                animationsEnabled = animationsEnabled,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 24.dp, vertical = 34.dp)
                    .fillMaxWidth()
                    .height(82.dp)
            )
        }
    }
}

/**
 * Visualizador vertical simétrico con reflejo translúcido inferior (idéntico a la Imagen 2).
 */
@Composable
fun AudioVisualizerOverlay(
    bars: List<Float>,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val barCount = bars.size.coerceAtLeast(7)
    val animatedHeights = List(barCount) { idx ->
        val raw = bars.getOrElse(idx) { 0.14f }
        val animated by animateFloatAsState(
            targetValue = if (isPlaying) raw else 0.16f,
            animationSpec = if (animationsEnabled) {
                spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)
            } else {
                tween(0)
            },
            label = "vis_bar_$idx"
        )
        animated
    }

    Canvas(modifier = modifier) {
        val count = animatedHeights.size
        val barWidth = (size.width / (count * 2.15f)).coerceIn(4.dp.toPx(), 7.dp.toPx())
        val totalBarsWidth = count * barWidth
        val spacing = (size.width - totalBarsWidth) / (count - 1).coerceAtLeast(1)
        val centerY = size.height * 0.54f
        val maxUpperH = size.height * 0.50f
        val maxLowerH = size.height * 0.38f

        animatedHeights.forEachIndexed { idx, level ->
            val x = idx * (barWidth + spacing)
            val upperH = (maxUpperH * level).coerceAtLeast(barWidth)
            val lowerH = (maxLowerH * level).coerceAtLeast(barWidth * 0.9f)

            // Barra superior principal blanca brillante
            drawRoundRect(
                color = Color.White.copy(alpha = 0.95f),
                topLeft = Offset(x, centerY - upperH),
                size = Size(barWidth, upperH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )

            // Reflejo inferior suave
            drawRoundRect(
                color = Color.White.copy(alpha = 0.34f),
                topLeft = Offset(x, centerY + 3.dp.toPx()),
                size = Size(barWidth, lowerH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

/**
 * Barra de progreso curva en forma de U abrazando la base de la portada (Imagen 2).
 * Soporta arrastrar y tocar en cualquier punto del arco.
 */
@Composable
fun CurvedArcSeekBar(
    progress: Float,
    enabled: Boolean,
    archWidth: Dp,
    gapFromArch: Dp = 15.dp,
    onSeekStart: () -> Unit = {},
    onSeekFraction: (Float) -> Unit,
    onSeekFinish: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.outline
    val activeColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.background

    val clampedProgress = progress.coerceIn(0f, 1f)
    val startAngle = 166f
    val totalSweep = -152f // Recorre 166° -> 90° (base) -> 14° (derecha)

    Box(
        modifier = modifier
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val radiusPx = (archWidth.toPx() / 2f) + gapFromArch.toPx()
                val centerX = size.width / 2f
                val centerY = size.height - radiusPx - 12.dp.toPx()

                fun computeFraction(offset: Offset): Float {
                    val dx = offset.x - centerX
                    val dy = offset.y - centerY
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    if (deg < 0f) deg += 360f
                    // Manejo suave cerca de los extremos izquierdo/derecho
                    val normalized = when {
                        deg in 14f..166f -> (166f - deg) / 152f
                        deg > 166f && deg <= 220f -> 0f
                        deg < 14f || deg >= 320f -> 1f
                        else -> clampedProgress
                    }
                    return normalized.coerceIn(0f, 1f)
                }

                detectTapGestures { offset ->
                    val frac = computeFraction(offset)
                    onSeekStart()
                    onSeekFraction(frac)
                    onSeekFinish(frac)
                }
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                val radiusPx = (archWidth.toPx() / 2f) + gapFromArch.toPx()
                val centerX = size.width / 2f
                val centerY = size.height - radiusPx - 12.dp.toPx()

                fun computeFraction(offset: Offset): Float {
                    val dx = offset.x - centerX
                    val dy = offset.y - centerY
                    var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                    if (deg < 0f) deg += 360f
                    val normalized = when {
                        deg in 14f..166f -> (166f - deg) / 152f
                        deg > 166f && deg <= 220f -> 0f
                        deg < 14f || deg >= 320f -> 1f
                        else -> clampedProgress
                    }
                    return normalized.coerceIn(0f, 1f)
                }

                var latestFrac = clampedProgress
                detectDragGestures(
                    onDragStart = { offset ->
                        latestFrac = computeFraction(offset)
                        onSeekStart()
                        onSeekFraction(latestFrac)
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        latestFrac = computeFraction(change.position)
                        onSeekFraction(latestFrac)
                    },
                    onDragEnd = {
                        onSeekFinish(latestFrac)
                    },
                    onDragCancel = {
                        onSeekFinish(latestFrac)
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val radius = (archWidth.toPx() / 2f) + gapFromArch.toPx()
            val centerX = size.width / 2f
            val centerY = size.height - radius - 12.dp.toPx()
            val topLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // Pista del arco
            drawArc(
                color = trackColor,
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
            )

            // Progreso activo
            val activeSweep = totalSweep * clampedProgress
            drawArc(
                color = activeColor,
                startAngle = startAngle,
                sweepAngle = activeSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )

            // Perilla circular blanca con borde carbón
            val thumbAngleRad = ((startAngle + activeSweep) * PI / 180.0)
            val thumbX = centerX + radius * cos(thumbAngleRad).toFloat()
            val thumbY = centerY + radius * sin(thumbAngleRad).toFloat()
            val thumbRadius = 6.5.dp.toPx()

            drawCircle(
                color = surfaceColor,
                radius = thumbRadius,
                center = Offset(thumbX, thumbY)
            )
            drawCircle(
                color = activeColor,
                radius = thumbRadius,
                center = Offset(thumbX, thumbY),
                style = Stroke(width = 2.6.dp.toPx())
            )
        }
    }
}

/**
 * Botón Play/Pause con anillo de progreso circular (Mini reproductor de Imagen 1).
 */
@Composable
fun CircularPlayProgressButton(
    isPlaying: Boolean,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.outline
    val activeColor = MaterialTheme.colorScheme.primary
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(220),
        label = "mini_progress"
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            )
            .testTag("mini_play_pause_button"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
            val stroke = 2.8.dp.toPx()
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = activeColor,
                startAngle = -90f,
                sweepAngle = 360f * animatedProgress,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }

        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (scaleIn(tween(180)) + fadeIn(tween(150))) togetherWith
                    (scaleOut(tween(150)) + fadeOut(tween(150)))
            },
            label = "mini_icon_anim"
        ) { playing ->
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pausar" else "Reproducir",
                tint = activeColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
