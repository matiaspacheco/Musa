package com.example.features.equalizer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.prefs.UserPreferences
import com.example.data.model.EqualizerUiState
import com.example.data.model.Track

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    equalizerState: EqualizerUiState,
    preferences: UserPreferences,
    currentTrack: Track?,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onLoudnessChange: (Boolean) -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.displayCutout,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                title = { Text("Ecualizador y Audio") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Calidad de audio de la pista actual
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Calidad de audio activa", style = MaterialTheme.typography.labelMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = currentTrack?.title ?: "Sin reproducción activa",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val qualityLine = if (currentTrack != null) {
                        val bitrate = if (currentTrack.bitrateKbps > 0) "${currentTrack.bitrateKbps} kbps" else "Variable"
                        val rate = if (currentTrack.sampleRateHz > 0) "${currentTrack.sampleRateHz} Hz" else "44100 Hz"
                        "${currentTrack.mimeType} • $bitrate • $rate"
                    } else {
                        "Reproduce una pista para vincular la sesión de audio."
                    }
                    Text(
                        text = qualityLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Interruptor principal del ecualizador
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ecualizador gráfico", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (equalizerState.isSupported) {
                                "Sesión de audio #${equalizerState.audioSessionId}"
                            } else {
                                "Inicia una reproducción para activar el DSP del dispositivo"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = preferences.equalizerEnabled,
                        onCheckedChange = onToggleEnabled,
                        enabled = equalizerState.isSupported
                    )
                }
            }

            if (equalizerState.isSupported) {
                if (equalizerState.presets.isNotEmpty()) {
                    Text("Presets del dispositivo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        equalizerState.presets.forEachIndexed { idx, name ->
                            FilterChip(
                                selected = equalizerState.selectedPresetIndex == idx && preferences.equalizerEnabled,
                                onClick = { onSelectPreset(idx) },
                                label = { Text(name) }
                            )
                        }
                    }
                }

                // Bandas de frecuencia
                Text("Bandas de frecuencia", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        equalizerState.bands.forEach { band ->
                            val freqLabel = if (band.centerFreqHz >= 1000) {
                                "${band.centerFreqHz / 1000} kHz"
                            } else {
                                "${band.centerFreqHz} Hz"
                            }
                            val dbVal = band.levelMb / 100f
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(freqLabel, fontWeight = FontWeight.Medium)
                                    Text("${if (dbVal >= 0) "+" else ""}%.1f dB".format(dbVal), style = MaterialTheme.typography.labelMedium)
                                }
                                Slider(
                                    value = band.levelMb.toFloat(),
                                    onValueChange = { onBandLevelChange(band.index, it.toInt()) },
                                    valueRange = band.minLevelMb.toFloat()..band.maxLevelMb.toFloat(),
                                    enabled = preferences.equalizerEnabled
                                )
                            }
                        }
                    }
                }

                // Graves y Espacialización (solo si el dispositivo lo soporta)
                if (equalizerState.bassBoostSupported) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Refuerzo de graves (Bass Boost)", fontWeight = FontWeight.SemiBold)
                                Text("${preferences.bassBoostStrength / 10}%")
                            }
                            Slider(
                                value = preferences.bassBoostStrength.toFloat(),
                                onValueChange = { onBassBoostChange(it.toInt()) },
                                valueRange = 0f..1000f,
                                enabled = preferences.equalizerEnabled
                            )
                        }
                    }
                }

                if (equalizerState.virtualizerSupported) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Efecto envolvente / Agudos espaciales", fontWeight = FontWeight.SemiBold)
                                Text("${preferences.virtualizerStrength / 10}%")
                            }
                            Slider(
                                value = preferences.virtualizerStrength.toFloat(),
                                onValueChange = { onVirtualizerChange(it.toInt()) },
                                valueRange = 0f..1000f,
                                enabled = preferences.equalizerEnabled
                            )
                        }
                    }
                }

                if (equalizerState.loudnessSupported) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Normalización de sonoridad", fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Estabiliza el volumen mediante LoudnessEnhancer",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.loudnessEnabled,
                                onCheckedChange = onLoudnessChange
                            )
                        }
                    }
                }
            }
        }
    }
}
