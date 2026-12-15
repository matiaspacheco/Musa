package com.example.features.equalizer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.prefs.UserPreferences
import com.example.data.model.EqualizerBandUi
import com.example.data.model.EqualizerPresets
import com.example.data.model.EqualizerUiState
import com.example.data.model.Track
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    equalizerState: EqualizerUiState,
    preferences: UserPreferences,
    currentTrack: Track?,
    isPlaying: Boolean,
    spectrumBars: List<Float>,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (String) -> Unit,
    onBandGainChange: (Int, Float) -> Unit,
    onSaveCustom: () -> Unit,
    onReset: () -> Unit
) {
    val animationsEnabled = preferences.animationsEnabled

    Scaffold(
        contentWindowInsets = WindowInsets.displayCutout,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = "Ecualizador",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("eq_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Estado principal y activación
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (preferences.equalizerEnabled) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.background
                                },
                                modifier = Modifier.size(42.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Equalizer,
                                        contentDescription = null,
                                        tint = if (preferences.equalizerEnabled) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Ecualizador gráfico de 10 bandas",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                val subtitle = when {
                                    currentTrack == null ->
                                        "Motor DSP PCM listo (${equalizerState.sampleRateHz} Hz)"
                                    equalizerState.isPcmActive && preferences.equalizerEnabled ->
                                        "DSP activo en ${currentTrack.title} • ${equalizerState.sampleRateHz} Hz"
                                    preferences.equalizerEnabled ->
                                        "Activado para ${currentTrack.title}"
                                    else ->
                                        "Desactivado (paso directo sin alterar el audio)"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = preferences.equalizerEnabled,
                                onCheckedChange = onToggleEnabled,
                                modifier = Modifier.testTag("eq_master_switch")
                            )
                        }

                        AnimatedVisibility(visible = equalizerState.dspStatusMessage != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.background,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Info,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = equalizerState.dspStatusMessage.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Visualizador real de espectro PCM por bandas (FFT)
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Espectro PCM en tiempo real",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.background
                            ) {
                                Text(
                                    text = if (isPlaying && equalizerState.isPcmActive) "En vivo" else "En reposo",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isPlaying && equalizerState.isPcmActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        MusaEqualizerSpectrumVisualizer(
                            bars = spectrumBars,
                            isPlaying = isPlaying,
                            animationsEnabled = animationsEnabled,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .testTag("eq_spectrum_visualizer")
                        )
                    }
                }

                // 3. Selector horizontal de presets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Perfiles de sonido",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val activePresetName = equalizerState.presets
                            .firstOrNull { it.id == equalizerState.selectedPresetId }
                            ?.name ?: "Normal"
                        Text(
                            text = activePresetName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("eq_active_preset_label")
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(equalizerState.presets, key = { it.id }) { preset ->
                            val selected = equalizerState.selectedPresetId == preset.id
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectPreset(preset.id) },
                                label = {
                                    Text(
                                        text = preset.name,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = MaterialTheme.colorScheme.onBackground
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier.testTag("eq_preset_${preset.id}")
                            )
                        }
                    }
                }

                // 4. Panel de 10 bandas verticales (31 Hz - 16 kHz)
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Bandas de frecuencia",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "-12 dB a +12 dB",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val fitAll = maxWidth >= 240.dp
                            val rowModifier = if (fitAll) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier.horizontalScroll(rememberScrollState())
                            }

                            Row(
                                modifier = rowModifier,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                equalizerState.bands.forEach { band ->
                                    VerticalBandColumn(
                                        band = band,
                                        enabled = preferences.equalizerEnabled,
                                        animationsEnabled = animationsEnabled,
                                        onGainChange = { newGain -> onBandGainChange(band.index, newGain) },
                                        modifier = if (fitAll) {
                                            Modifier.weight(1f)
                                        } else {
                                            Modifier.width(34.dp)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Acciones: Restablecer y Guardar personalizado
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onReset,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("eq_reset_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restablecer", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    Button(
                        onClick = onSaveCustom,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("eq_save_custom_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BookmarkAdded,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Guardar Custom", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun VerticalBandColumn(
    band: EqualizerBandUi,
    enabled: Boolean,
    animationsEnabled: Boolean,
    onGainChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragGain by remember(band.index) { mutableFloatStateOf(band.gainDb) }

    val targetGain = if (isDragging) dragGain else band.gainDb
    val displayedGain by animateFloatAsState(
        targetValue = targetGain,
        animationSpec = if (animationsEnabled && !isDragging) {
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
        } else {
            tween(0)
        },
        label = "band_gain_${band.index}"
    )

    val formattedDb = remember(displayedGain) {
        val rounded = (displayedGain * 2f).roundToInt() / 2f
        if (rounded > 0.05f) {
            String.format(Locale.US, "+%.1f", rounded)
        } else if (rounded < -0.05f) {
            String.format(Locale.US, "%.1f", rounded)
        } else {
            "0.0"
        }
    }

    Column(
        modifier = modifier.padding(horizontal = 1.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = formattedDb,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontFeatureSettings = "tnum",
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Normal
            ),
            color = if (enabled) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            textAlign = TextAlign.Center
        )

        val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
        val activeColor = if (enabled) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        }
        val thumbSurface = MaterialTheme.colorScheme.background

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(176.dp)
                .semantics {
                    contentDescription = "Banda ${band.label}"
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = displayedGain,
                        range = band.minGainDb..band.maxGainDb
                    )
                    setProgress { value ->
                        val snapped = ((value.coerceIn(band.minGainDb, band.maxGainDb)) * 2f).roundToInt() / 2f
                        onGainChange(snapped)
                        true
                    }
                }
                .pointerInput(band.index, band.minGainDb, band.maxGainDb) {
                    fun yToGain(yPx: Float): Float {
                        val pad = 12.dp.toPx()
                        val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                        val normFromBottom = 1f - ((yPx - pad) / usable).coerceIn(0f, 1f)
                        val raw = band.minGainDb + normFromBottom * (band.maxGainDb - band.minGainDb)
                        return (raw * 2f).roundToInt() / 2f
                    }

                    detectTapGestures { offset ->
                        val next = yToGain(offset.y)
                        dragGain = next
                        onGainChange(next)
                    }
                }
                .pointerInput(band.index, band.minGainDb, band.maxGainDb) {
                    fun yToGain(yPx: Float): Float {
                        val pad = 12.dp.toPx()
                        val usable = (size.height - pad * 2f).coerceAtLeast(1f)
                        val normFromBottom = 1f - ((yPx - pad) / usable).coerceIn(0f, 1f)
                        val raw = band.minGainDb + normFromBottom * (band.maxGainDb - band.minGainDb)
                        return (raw * 2f).roundToInt() / 2f
                    }

                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val next = yToGain(offset.y)
                            dragGain = next
                            onGainChange(next)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val next = yToGain(change.position.y)
                            dragGain = next
                            onGainChange(next)
                        },
                        onDragEnd = {
                            isDragging = false
                        },
                        onDragCancel = {
                            isDragging = false
                        }
                    )
                }
                .testTag("eq_band_slider_${band.index}"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 12.dp.toPx()
                val usableH = (size.height - pad * 2f).coerceAtLeast(1f)
                val centerX = size.width / 2f
                val zeroY = pad + usableH * 0.5f

                val frac = ((displayedGain - band.minGainDb) / (band.maxGainDb - band.minGainDb))
                    .coerceIn(0f, 1f)
                val thumbY = pad + usableH * (1f - frac)

                val trackWidth = 3.5.dp.toPx()
                // Pista completa
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(centerX - trackWidth / 2f, pad),
                    size = Size(trackWidth, usableH),
                    cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                )

                // Marca sutil del punto 0 dB
                drawLine(
                    color = trackColor,
                    start = Offset(centerX - 6.dp.toPx(), zeroY),
                    end = Offset(centerX + 6.dp.toPx(), zeroY),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Barra activa desde 0 dB hasta el nivel elegido
                val topY = minOf(zeroY, thumbY)
                val activeH = kotlin.math.abs(thumbY - zeroY)
                if (activeH > 1f) {
                    drawRoundRect(
                        color = activeColor,
                        topLeft = Offset(centerX - trackWidth / 2f, topY),
                        size = Size(trackWidth, activeH),
                        cornerRadius = CornerRadius(trackWidth / 2f, trackWidth / 2f)
                    )
                }

                // Perilla táctil limpia estilo MUSA
                val outerRadius = 7.dp.toPx()
                drawCircle(
                    color = thumbSurface,
                    radius = outerRadius,
                    center = Offset(centerX, thumbY)
                )
                drawCircle(
                    color = activeColor,
                    radius = outerRadius,
                    center = Offset(centerX, thumbY),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4.dp.toPx())
                )
            }
        }

        Text(
            text = band.shortLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun MusaEqualizerSpectrumVisualizer(
    bars: List<Float>,
    isPlaying: Boolean,
    animationsEnabled: Boolean,
    modifier: Modifier = Modifier
) {
    val count = EqualizerPresets.BAND_COUNT
    val animatedHeights = List(count) { idx ->
        val target = if (isPlaying) {
            bars.getOrElse(idx) { 0.08f }.coerceIn(0.08f, 1.0f)
        } else {
            0.10f
        }
        val value by animateFloatAsState(
            targetValue = target,
            animationSpec = if (animationsEnabled) {
                tween(durationMillis = if (isPlaying) 95 else 260, easing = FastOutSlowInEasing)
            } else {
                tween(0)
            },
            label = "eq_vis_bar_$idx"
        )
        value
    }

    val activeColor = MaterialTheme.colorScheme.primary
    val idleColor = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier = modifier) {
        val barWidth = (size.width / (count * 2.1f)).coerceIn(6.dp.toPx(), 12.dp.toPx())
        val totalBarsW = count * barWidth
        val gap = (size.width - totalBarsW) / (count - 1).coerceAtLeast(1)

        animatedHeights.forEachIndexed { idx, level ->
            val x = idx * (barWidth + gap)
            val bh = (size.height * level).coerceAtLeast(barWidth * 0.7f)
            val topY = size.height - bh
            drawRoundRect(
                color = if (isPlaying) activeColor.copy(alpha = 0.88f) else idleColor.copy(alpha = 0.7f),
                topLeft = Offset(x, topY),
                size = Size(barWidth, bh),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
