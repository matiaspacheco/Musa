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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.example.R
import com.example.core.config.AppConfig
import com.example.ui.theme.MusaLavenderGlow
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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
        remember { mutableFloatStateOf(1f) }
    }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = w * 0.085f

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
 * Icono de menú minimalista de tres líneas limpias (esquina superior izquierda).
 */
@Composable
fun StaggeredMenuIcon(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground
) {
    Canvas(modifier = modifier.size(22.dp)) {
        val stroke = 2.3.dp.toPx()
        drawLine(
            color = color,
            start = Offset(0f, size.height * 0.24f),
            end = Offset(size.width * 0.94f, size.height * 0.24f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(0f, size.height * 0.50f),
            end = Offset(size.width * 0.94f, size.height * 0.50f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(0f, size.height * 0.76f),
            end = Offset(size.width * 0.94f, size.height * 0.76f),
            strokeWidth = stroke,
            cap = StrokeCap.Round
        )
    }
}

/**
 * Miniatura cuadrada redondeada para filas de canciones y mini reproductor (memoria optimizada).
 */
@Composable
fun TrackThumbnail(
    artworkUri: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    cornerRadius: Dp = 10.dp
) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer)
    ) {
        if (!artworkUri.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artworkUri)
                    .size(128, 128)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build(),
                contentDescription = contentDescription,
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
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Indicador de reproducción animado compacto (solo anima cuando se reproduce).
 */
@Composable
fun MiniWaveIndicator(
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    color: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    val heights = if (isPlaying && animationsEnabled) {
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
 * Portada principal en forma de arco U invertido superior (sin vinilo ni anillo interno).
 * Con `useFrostedBanner = true` muestra un banner translúcido esmerilado integrado
 * en la parte inferior de la curva para el reproductor ampliado.
 */
@Composable
fun ArchAlbumArtwork(
    artworkUri: String?,
    title: String,
    artist: String,
    showBottomLabels: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier,
    elevation: Dp = 18.dp,
    useFrostedBanner: Boolean = false,
    onBannerClick: (() -> Unit)? = null
) {
    val archShape = RoundedCornerShape(bottomStartPercent = 50, bottomEndPercent = 50)
    val context = LocalContext.current
    val shadowTone = MaterialTheme.colorScheme.secondary

    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = archShape,
                ambientColor = shadowTone.copy(alpha = 0.18f),
                spotColor = shadowTone.copy(alpha = 0.28f)
            )
            .clip(archShape)
            .background(MaterialTheme.colorScheme.secondary)
    ) {
        AnimatedContent(
            targetState = artworkUri,
            transitionSpec = {
                if (animationsEnabled) {
                    (fadeIn(tween(320)) + scaleIn(initialScale = 1.03f, animationSpec = tween(320))) togetherWith
                        (fadeOut(tween(220)) + scaleOut(targetScale = 0.98f, animationSpec = tween(220)))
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
                        .size(560, 780)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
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

        if (showBottomLabels) {
            if (useFrostedBanner) {
                // Banner translúcido oscuro integrado en la curva inferior de la portada
                val bannerModifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color(0xFF1A1730).copy(alpha = 0.54f),
                            0.38f to Color(0xFF141126).copy(alpha = 0.78f),
                            1.0f to Color(0xFF0C0A1A).copy(alpha = 0.90f)
                        )
                    )
                    .let { base ->
                        if (onBannerClick != null) {
                            base.clickable(onClick = onBannerClick)
                        } else {
                            base
                        }
                    }
                    .testTag("player_frosted_banner")

                Column(
                    modifier = bannerModifier,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    HorizontalDivider(
                        thickness = 0.75.dp,
                        color = Color.White.copy(alpha = 0.24f)
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = if (title.length > 26) 14.5.sp else 17.sp,
                                lineHeight = 19.sp
                            ),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = artist,
                            color = Color.White.copy(alpha = 0.84f),
                            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.55f to Color.Black.copy(alpha = 0.08f),
                                1.0f to Color(0xFF100F22).copy(alpha = 0.72f)
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 18.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = title,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.80f),
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

/**
 * Disco de vinilo translúcido esmerilado con surcos concéntricos y brillo especular lavanda.
 * Gira únicamente mientras `isPlaying && animationsEnabled && isResumed` y se detiene
 * exactamente en el ángulo actual sin provocar recomposiciones del padre.
 */
@Composable
fun RotatingVinylDisc(
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    isResumed: Boolean,
    modifier: Modifier = Modifier
) {
    val angleState = remember { mutableFloatStateOf(0f) }
    val shouldSpin = isPlaying && animationsEnabled && isResumed

    LaunchedEffect(shouldSpin) {
        if (!shouldSpin) return@LaunchedEffect
        var lastNanos = 0L
        val degPerMs = 360f / AppConfig.VINYL_ROTATION_PERIOD_MS.toFloat()
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastNanos != 0L) {
                    val deltaMs = ((frameNanos - lastNanos) / 1_000_000f).coerceIn(0f, 64f)
                    angleState.floatValue = (angleState.floatValue + deltaMs * degPerMs) % 360f
                }
                lastNanos = frameNanos
            }
        }
    }

    val accentColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.background
    val isDarkSurface = surfaceColor.red < 0.25f && surfaceColor.green < 0.25f

    Box(
        modifier = modifier
            .testTag("vinyl_disc")
            .graphicsLayer {
                rotationZ = angleState.floatValue
            }
            .drawWithCache {
                val radius = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)
                val discRadius = radius * 0.96f

                val haloBrush = Brush.radialGradient(
                    0.76f to accentColor.copy(alpha = if (isDarkSurface) 0.14f else 0.08f),
                    0.95f to accentColor.copy(alpha = if (isDarkSurface) 0.26f else 0.16f),
                    1.0f to Color.Transparent,
                    center = center,
                    radius = radius
                )

                val bodyBrush = if (isDarkSurface) {
                    Brush.radialGradient(
                        0.0f to Color(0xFF332D52).copy(alpha = 0.92f),
                        0.45f to Color(0xFF282342).copy(alpha = 0.86f),
                        0.78f to Color(0xFF221E39).copy(alpha = 0.80f),
                        0.95f to Color(0xFF3D3564).copy(alpha = 0.72f),
                        1.0f to Color(0xFFC3B2FF).copy(alpha = 0.45f),
                        center = center,
                        radius = discRadius
                    )
                } else {
                    Brush.radialGradient(
                        0.0f to Color(0xFFF7F5FF).copy(alpha = 0.94f),
                        0.45f to Color(0xFFE9E4F8).copy(alpha = 0.86f),
                        0.78f to Color(0xFFDAD4EF).copy(alpha = 0.76f),
                        0.95f to Color(0xFFCBC3EA).copy(alpha = 0.66f),
                        1.0f to Color.White.copy(alpha = 0.90f),
                        center = center,
                        radius = discRadius
                    )
                }

                val sheenBrush = Brush.sweepGradient(
                    0.0f to Color.White.copy(alpha = 0.0f),
                    0.08f to Color.White.copy(alpha = if (isDarkSurface) 0.22f else 0.58f),
                    0.18f to accentColor.copy(alpha = if (isDarkSurface) 0.22f else 0.13f),
                    0.28f to Color.White.copy(alpha = 0.0f),
                    0.55f to Color.White.copy(alpha = if (isDarkSurface) 0.18f else 0.46f),
                    0.68f to accentColor.copy(alpha = if (isDarkSurface) 0.20f else 0.15f),
                    0.78f to Color.White.copy(alpha = 0.0f),
                    1.0f to Color.White.copy(alpha = 0.0f),
                    center = center
                )

                val grooveStart = discRadius * 0.48f
                val grooveEnd = discRadius * 0.95f
                val grooveCount = 20
                val step = (grooveEnd - grooveStart) / grooveCount
                val accentStroke = Stroke(width = 1.1.dp.toPx())
                val fineStroke = Stroke(width = 0.7.dp.toPx())
                val rimStroke = Stroke(width = 1.6.dp.toPx())
                val accentGrooveColor = accentColor.copy(alpha = if (isDarkSurface) 0.24f else 0.15f)
                val fineGrooveColor = if (isDarkSurface) {
                    Color.White.copy(alpha = 0.09f)
                } else {
                    Color(0xFF5A527A).copy(alpha = 0.09f)
                }
                val rimColor = Color.White.copy(alpha = if (isDarkSurface) 0.30f else 0.85f)

                onDrawBehind {
                    drawCircle(brush = haloBrush, radius = radius, center = center)
                    drawCircle(brush = bodyBrush, radius = discRadius, center = center)
                    drawArc(
                        brush = sheenBrush,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = true,
                        topLeft = Offset(center.x - discRadius, center.y - discRadius),
                        size = Size(discRadius * 2f, discRadius * 2f)
                    )
                    for (i in 0..grooveCount) {
                        val r = grooveStart + i * step
                        val isAccentGroove = i % 4 == 0
                        drawCircle(
                            color = if (isAccentGroove) accentGrooveColor else fineGrooveColor,
                            radius = r,
                            center = center,
                            style = if (isAccentGroove) accentStroke else fineStroke
                        )
                    }
                    drawCircle(color = rimColor, radius = discRadius, center = center, style = rimStroke)
                    drawCircle(
                        color = surfaceColor.copy(alpha = 0.70f),
                        radius = discRadius * 0.07f,
                        center = center
                    )
                }
            }
    )
}

/**
 * Único indicador de progreso en forma de SEMICÍRCULO INFERIOR exacto de 180°.
 * - Empieza exactamente en el extremo izquierdo del disco (9 o'clock = 180°).
 * - Desciende siguiendo toda la curva inferior pasando por 6 o'clock (90°).
 * - Termina exactamente en el extremo derecho del disco (3 o'clock = 0°).
 * Avanza de izquierda a derecha con toque y arrastre real sincronizado con ExoPlayer.
 */
@Composable
fun VinylCircularSeekRing(
    progress: Float,
    enabled: Boolean,
    ringRadius: Dp,
    onSeekStart: () -> Unit = {},
    onSeekFraction: (Float) -> Unit,
    onSeekFinish: (Float) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f)
    val activeColor = MaterialTheme.colorScheme.primary
    val glowColor = MusaLavenderGlow
    val thumbFill = MaterialTheme.colorScheme.background
    val thumbBorder = MaterialTheme.colorScheme.primary

    val clampedProgress = progress.coerceIn(0f, 1f)
    // 180° (extremo izquierdo / 9 o'clock) -> barrido antihorario -180° por la base (6 o'clock) -> 0° (extremo derecho / 3 o'clock)
    val startAngle = 180f
    val totalSweep = -180f

    fun angleToFraction(offset: Offset, width: Int, height: Int): Float {
        val dx = offset.x - width / 2f
        val dy = offset.y - height / 2f
        return if (dy >= 0f) {
            val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            ((180f - deg) / 180f).coerceIn(0f, 1f)
        } else {
            if (dx < 0f) 0f else 1f
        }
    }

    fun isNearBottomArc(offset: Offset, width: Int, height: Int, targetRadiusPx: Float, tolerancePx: Float): Boolean {
        val dx = offset.x - width / 2f
        val dy = offset.y - height / 2f
        if (dy < -tolerancePx * 0.65f) return false
        val dist = hypot(dx, dy)
        return dist in (targetRadiusPx - tolerancePx)..(targetRadiusPx + tolerancePx)
    }

    Box(
        modifier = modifier
            .testTag("vinyl_seek_ring")
            .semantics {
                contentDescription = "Progreso semicircular de la canción"
                stateDescription = "${(clampedProgress * 100f).toInt()} %"
                progressBarRangeInfo = ProgressBarRangeInfo(clampedProgress, 0f..1f)
            }
            .pointerInput(enabled, ringRadius) {
                if (!enabled) return@pointerInput
                val radiusPx = ringRadius.toPx()
                val tolerancePx = 36.dp.toPx()
                detectTapGestures { offset ->
                    if (!isNearBottomArc(offset, size.width, size.height, radiusPx, tolerancePx)) return@detectTapGestures
                    val frac = angleToFraction(offset, size.width, size.height)
                    onSeekStart()
                    onSeekFraction(frac)
                    onSeekFinish(frac)
                }
            }
            .pointerInput(enabled, ringRadius) {
                if (!enabled) return@pointerInput
                val radiusPx = ringRadius.toPx()
                val tolerancePx = 38.dp.toPx()
                var dragging = false
                var latestFrac = clampedProgress
                detectDragGestures(
                    onDragStart = { offset ->
                        if (!isNearBottomArc(offset, size.width, size.height, radiusPx, tolerancePx)) {
                            dragging = false
                            return@detectDragGestures
                        }
                        dragging = true
                        latestFrac = angleToFraction(offset, size.width, size.height)
                        onSeekStart()
                        onSeekFraction(latestFrac)
                    },
                    onDrag = { change, _ ->
                        if (!dragging) return@detectDragGestures
                        change.consume()
                        latestFrac = angleToFraction(change.position, size.width, size.height)
                        onSeekFraction(latestFrac)
                    },
                    onDragEnd = {
                        if (dragging) {
                            dragging = false
                            onSeekFinish(latestFrac)
                        }
                    },
                    onDragCancel = {
                        if (dragging) {
                            dragging = false
                            onSeekFinish(latestFrac)
                        }
                    }
                )
            }
            .drawWithCache {
                val radius = ringRadius.toPx()
                val centerX = size.width / 2f
                val centerY = size.height / 2f
                val topLeft = Offset(centerX - radius, centerY - radius)
                val arcSize = Size(radius * 2f, radius * 2f)
                val trackStroke = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                val glowStroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                val activeStroke = Stroke(width = 3.4.dp.toPx(), cap = StrokeCap.Round)
                val thumbBorderStroke = Stroke(width = 2.6.dp.toPx())
                val thumbRadius = 7.dp.toPx()
                val thumbHaloRadius = thumbRadius + 4.dp.toPx()
                val activeBrush = Brush.horizontalGradient(
                    0.0f to glowColor.copy(alpha = 0.90f),
                    0.5f to activeColor,
                    1.0f to activeColor.copy(alpha = 0.95f),
                    startX = centerX - radius,
                    endX = centerX + radius
                )

                onDrawBehind {
                    // Pista semicircular inferior completa de izquierda (180°) a derecha (0°)
                    drawArc(
                        color = trackColor,
                        startAngle = startAngle,
                        sweepAngle = totalSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = trackStroke
                    )

                    val activeSweep = totalSweep * clampedProgress
                    if (activeSweep < -0.5f) {
                        // Halo lavanda luminoso
                        drawArc(
                            color = glowColor.copy(alpha = 0.36f),
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = glowStroke
                        )
                        // Arco activo lavanda nítido
                        drawArc(
                            brush = activeBrush,
                            startAngle = startAngle,
                            sweepAngle = activeSweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = activeStroke
                        )
                    }

                    // Perilla circular blanca con borde lavanda sobre la posición exacta actual
                    val thumbAngleRad = ((startAngle + activeSweep) * PI / 180.0)
                    val thumbX = centerX + radius * cos(thumbAngleRad).toFloat()
                    val thumbY = centerY + radius * sin(thumbAngleRad).toFloat()

                    drawCircle(
                        color = activeColor.copy(alpha = 0.24f),
                        radius = thumbHaloRadius,
                        center = Offset(thumbX, thumbY)
                    )
                    drawCircle(
                        color = thumbFill,
                        radius = thumbRadius,
                        center = Offset(thumbX, thumbY)
                    )
                    drawCircle(
                        color = thumbBorder,
                        radius = thumbRadius,
                        center = Offset(thumbX, thumbY),
                        style = thumbBorderStroke
                    )
                }
            }
    )
}

/**
 * Visualizador de onda lavanda (26 barras simétricas) impulsado por el espectro FFT PCM real.
 * Usa `drawWithCache` para evitar asignar gradientes en cada fotograma de audio.
 */
@Composable
fun AudioVisualizerOverlay(
    bars: List<Float>,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val barCount = bars.size.coerceAtLeast(AppConfig.VISUALIZER_BAR_COUNT)
    val activeColor = MaterialTheme.colorScheme.primary
    val glowColor = MaterialTheme.colorScheme.tertiary

    val idleEnvelope = remember(barCount) {
        List(barCount) { idx ->
            val center = (barCount - 1) / 2f
            val dist = kotlin.math.abs(idx - center) / center.coerceAtLeast(1f)
            (0.28f - dist * 0.14f).coerceAtLeast(0.12f)
        }
    }

    val animatedHeights = List(barCount) { idx ->
        val raw = if (isPlaying) bars.getOrElse(idx) { 0.14f } else idleEnvelope[idx]
        val animated by animateFloatAsState(
            targetValue = raw,
            animationSpec = if (animationsEnabled && isPlaying) {
                spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
            } else {
                tween(if (animationsEnabled) 260 else 0)
            },
            label = "vis_bar_$idx"
        )
        animated
    }

    Box(
        modifier = modifier
            .testTag("lavender_visualizer")
            .drawWithCache {
                val barBrush = Brush.verticalGradient(
                    0.0f to activeColor,
                    0.55f to activeColor.copy(alpha = 0.76f),
                    1.0f to glowColor.copy(alpha = 0.42f)
                )
                val barWidth = (size.width / (barCount * 2.1f)).coerceIn(3.dp.toPx(), 6.dp.toPx())
                val totalBarsWidth = barCount * barWidth
                val spacing = (size.width - totalBarsWidth) / (barCount - 1).coerceAtLeast(1)
                val centerY = size.height * 0.50f
                val maxUpperH = size.height * 0.46f
                val maxLowerH = size.height * 0.36f
                val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

                onDrawBehind {
                    animatedHeights.forEachIndexed { idx, level ->
                        val x = idx * (barWidth + spacing)
                        val upperH = (maxUpperH * level).coerceAtLeast(barWidth)
                        val lowerH = (maxLowerH * level).coerceAtLeast(barWidth * 0.75f)
                        drawRoundRect(
                            brush = barBrush,
                            topLeft = Offset(x, centerY - upperH),
                            size = Size(barWidth, upperH + lowerH),
                            cornerRadius = radius
                        )
                    }
                }
            }
    )
}

/**
 * Botón circular Play/Pause con anillo de progreso opcional.
 */
@Composable
fun CircularPlayProgressButton(
    isPlaying: Boolean,
    progress: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trackColor = MaterialTheme.colorScheme.outline
    val activeColor = MaterialTheme.colorScheme.secondary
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
            val stroke = 2.6.dp.toPx()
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
