package com.example.features.radio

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BookmarkAdded
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.FmBandRegion
import com.example.data.model.FmHardwareAvailability
import com.example.data.model.FmRadioUiState
import com.example.data.model.OnlineTrackResult
import com.example.data.model.RadioStation
import com.example.ui.theme.MusaHeartAccent
import com.example.ui.viewmodel.RadioSectionTab
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioScreen(
    fmState: FmRadioUiState,
    fmFavoriteStations: List<RadioStation>,
    onlineStations: List<RadioStation>,
    onlineSearchResults: List<OnlineTrackResult>,
    isRadioLoading: Boolean,
    radioError: String?,
    onBack: () -> Unit,
    onRefreshFmDiagnostics: () -> Unit,
    onToggleFmPower: () -> Unit,
    onTuneFmFrequency: (Int) -> Unit,
    onStepFmFrequency: (Boolean) -> Unit,
    onToggleFmScan: () -> Unit,
    onToggleFmMute: () -> Unit,
    onSelectFmBand: (FmBandRegion) -> Unit,
    onSaveFmFavorite: (String?) -> Unit,
    onPlaySavedStation: (RadioStation) -> Unit,
    onToggleStationFavorite: (RadioStation) -> Unit,
    onDeleteSavedStation: (String) -> Unit,
    onSearchOnlineRadios: (String) -> Unit,
    onPlayOnlineRadioResult: (OnlineTrackResult) -> Unit,
    onSaveOnlineRadioResult: (OnlineTrackResult) -> Unit,
    onAddCustomOnlineRadio: (String, String, String) -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(RadioSectionTab.FM) }
    var radioQuery by rememberSaveable { mutableStateOf("") }
    var showAddRadioDialog by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTab) {
        if (selectedTab == RadioSectionTab.ONLINE && onlineSearchResults.isEmpty() && !isRadioLoading) {
            onSearchOnlineRadios(radioQuery)
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.displayCutout,
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                title = { Text("Radio") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    if (selectedTab == RadioSectionTab.ONLINE) {
                        IconButton(
                            onClick = { showAddRadioDialog = true },
                            modifier = Modifier.testTag("add_custom_radio_btn")
                        ) {
                            Icon(Icons.Rounded.AddLink, contentDescription = "Añadir emisora online")
                        }
                    } else {
                        IconButton(
                            onClick = onRefreshFmDiagnostics,
                            modifier = Modifier.testTag("fm_refresh_diag_top_btn")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Verificar hardware FM")
                        }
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
                RadioSectionTab.entries.forEach { tab ->
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        text = { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.testTag("radio_tab_${tab.name.lowercase()}")
                    )
                }
            }

            if (selectedTab == RadioSectionTab.FM) {
                FmRadioTabContent(
                    fmState = fmState,
                    fmFavorites = fmFavoriteStations,
                    onRefreshDiagnostics = onRefreshFmDiagnostics,
                    onTogglePower = onToggleFmPower,
                    onTuneFrequency = onTuneFmFrequency,
                    onStepFrequency = onStepFmFrequency,
                    onToggleScan = onToggleFmScan,
                    onToggleMute = onToggleFmMute,
                    onSelectBand = onSelectFmBand,
                    onSaveFavorite = onSaveFmFavorite,
                    onPlaySavedStation = onPlaySavedStation,
                    onDeleteStation = onDeleteSavedStation,
                    onSwitchToOnlineRadio = { selectedTab = RadioSectionTab.ONLINE }
                )
            } else {
                OnlineRadioTabContent(
                    query = radioQuery,
                    onQueryChange = { radioQuery = it },
                    savedStations = onlineStations,
                    searchResults = onlineSearchResults,
                    isLoading = isRadioLoading,
                    errorMessage = radioError,
                    onSearch = { onSearchOnlineRadios(radioQuery) },
                    onPlaySavedStation = onPlaySavedStation,
                    onToggleFavorite = onToggleStationFavorite,
                    onDeleteStation = onDeleteSavedStation,
                    onPlaySearchResult = onPlayOnlineRadioResult,
                    onSaveSearchResult = onSaveOnlineRadioResult
                )
            }
        }
    }

    if (showAddRadioDialog) {
        AddCustomRadioDialog(
            onDismiss = { showAddRadioDialog = false },
            onConfirm = { name, subtitle, url ->
                onAddCustomOnlineRadio(name, subtitle, url)
                showAddRadioDialog = false
            }
        )
    }
}

@Composable
private fun FmRadioTabContent(
    fmState: FmRadioUiState,
    fmFavorites: List<RadioStation>,
    onRefreshDiagnostics: () -> Unit,
    onTogglePower: () -> Unit,
    onTuneFrequency: (Int) -> Unit,
    onStepFrequency: (Boolean) -> Unit,
    onToggleScan: () -> Unit,
    onToggleMute: () -> Unit,
    onSelectBand: (FmBandRegion) -> Unit,
    onSaveFavorite: (String?) -> Unit,
    onPlaySavedStation: (RadioStation) -> Unit,
    onDeleteStation: (String) -> Unit,
    onSwitchToOnlineRadio: () -> Unit
) {
    val diag = fmState.diagnostic
    val currentFreqStr = fmState.selectedBand.formatMhz(fmState.currentFrequencyKhz)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Diagnóstico técnico honesto de hardware FM
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("fm_diagnostic_card")
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsInputAntenna,
                            contentDescription = null,
                            tint = if (diag.canTuneHardware) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when (diag.availability) {
                                    FmHardwareAvailability.AVAILABLE_READY -> "Sintonizador FM físico disponible"
                                    FmHardwareAvailability.PERMISSION_RESTRICTED -> "Acceso FM restringido por Android"
                                    FmHardwareAvailability.NO_ANTENNA_HEADSET -> "Conecta auriculares con cable (antena FM)"
                                    FmHardwareAvailability.NO_HARDWARE_OR_FEATURE -> "Hardware FM no disponible en este equipo"
                                    FmHardwareAvailability.RUNTIME_TUNER_UNAVAILABLE -> "Sintonizador FM no accesible"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = diag.technicalDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onRefreshDiagnostics,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fm_refresh_diag_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Re-verificar", maxLines = 1)
                        }
                        if (!diag.canTuneHardware) {
                            Button(
                                onClick = onSwitchToOnlineRadio,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("fm_fallback_online_button")
                            ) {
                                Icon(Icons.Rounded.Radio, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Radio Online", maxLines = 1)
                            }
                        }
                    }

                    Text(
                        text = "Estado técnico: feature=${diag.hasBroadcastRadioFeature} • servicio=${diag.hasRadioSystemService} • permiso=${diag.hasBroadcastRadioPermission} • módulos=${diag.detectedModulesCount} • antena=${diag.isWiredAntennaConnected}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Sintonizador FM real (Frecuencia MHz, Banda Argentina, Paso, Escaneo, Favorito)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (fmState.isPoweredOn) "$currentFreqStr MHz" else "$currentFreqStr MHz (Apagada)",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum",
                                    fontSize = 30.sp
                                ),
                                modifier = Modifier.testTag("fm_frequency_text")
                            )
                            Text(
                                text = fmState.stationName
                                    ?: if (fmState.isPoweredOn) "Sin datos RDS" else "Banda FM Argentina",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row {
                            IconButton(
                                onClick = { onSaveFavorite(fmState.stationName) },
                                modifier = Modifier.testTag("fm_save_favorite_button")
                            ) {
                                val isSaved = fmFavorites.any { it.frequencyKhz == fmState.currentFrequencyKhz }
                                Icon(
                                    imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                    contentDescription = "Guardar emisora FM",
                                    tint = if (isSaved) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onToggleMute,
                                enabled = fmState.isPoweredOn,
                                modifier = Modifier.testTag("fm_mute_button")
                            ) {
                                Icon(
                                    imageVector = if (fmState.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (fmState.isMuted) "Activar sonido" else "Silenciar"
                                )
                            }
                        }
                    }

                    if (fmState.signalQualityPercent != null) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "Señal: ${fmState.signalQualityPercent}% ${if (fmState.isStereo) "• Estéreo" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(
                                progress = { (fmState.signalQualityPercent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onStepFrequency(false) },
                            modifier = Modifier.testTag("fm_step_prev_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Frecuencia anterior")
                        }

                        Slider(
                            value = fmState.currentFrequencyKhz.toFloat(),
                            onValueChange = { onTuneFrequency(it.roundToInt()) },
                            valueRange = fmState.selectedBand.minFreqKhz.toFloat()..fmState.selectedBand.maxFreqKhz.toFloat(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fm_frequency_slider")
                        )

                        IconButton(
                            onClick = { onStepFrequency(true) },
                            modifier = Modifier.testTag("fm_step_next_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Frecuencia siguiente")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (fmState.isPoweredOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.size(48.dp)
                        ) {
                            IconButton(
                                onClick = onTogglePower,
                                modifier = Modifier.testTag("fm_power_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PowerSettingsNew,
                                    contentDescription = if (fmState.isPoweredOn) "Apagar FM" else "Encender FM",
                                    tint = if (fmState.isPoweredOn) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onToggleScan,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fm_scan_button")
                        ) {
                            Text(if (fmState.isScanning) "Detener escaneo" else "Escaneo automático")
                        }
                    }

                    // Selección de banda / paso (Argentina 100 / 200 kHz)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FmBandRegion.entries.forEach { band ->
                            FilterChip(
                                selected = fmState.selectedBand == band,
                                onClick = { onSelectBand(band) },
                                label = {
                                    Text(
                                        text = if (band == FmBandRegion.ARGENTINA_100KHZ) {
                                            "AR 100 kHz"
                                        } else {
                                            "AR 200 kHz"
                                        },
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (diag.isWiredAntennaConnected) {
                                "Antena con cable detectada"
                            } else {
                                "Antena con cable no detectada (los auriculares con cable suelen ser requeridos para FM)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (fmState.discoveredStations.isNotEmpty()) {
            item {
                Text(
                    text = "Emisoras FM detectadas (${fmState.discoveredStations.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(fmState.discoveredStations, key = { "scan_${it.id}" }) { station ->
                SavedRadioStationCard(
                    station = station,
                    onPlay = { onPlaySavedStation(station) },
                    onToggleFavorite = {},
                    onDelete = null
                )
            }
        }

        item {
            Text(
                text = "Emisoras FM guardadas (${fmFavorites.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (fmFavorites.isEmpty()) {
            item {
                Text(
                    text = "No tienes frecuencias FM guardadas aún. Toca el corazón para guardar una frecuencia.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(fmFavorites, key = { it.id }) { station ->
                SavedRadioStationCard(
                    station = station,
                    onPlay = { onPlaySavedStation(station) },
                    onToggleFavorite = null,
                    onDelete = { onDeleteStation(station.id) }
                )
            }
        }
    }
}

@Composable
private fun OnlineRadioTabContent(
    query: String,
    onQueryChange: (String) -> Unit,
    savedStations: List<RadioStation>,
    searchResults: List<OnlineTrackResult>,
    isLoading: Boolean,
    errorMessage: String?,
    onSearch: () -> Unit,
    onPlaySavedStation: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onDeleteStation: (String) -> Unit,
    onPlaySearchResult: (OnlineTrackResult) -> Unit,
    onSaveSearchResult: (OnlineTrackResult) -> Unit
) {
    val savedIds = remember(savedStations) { savedStations.map { it.id }.toSet() }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Buscar radios online (Argentina, rock, jazz...)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                trailingIcon = {
                    IconButton(onClick = onSearch) {
                        Icon(Icons.Rounded.Search, contentDescription = "Buscar radios")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("radio_online_search_input")
            )
        }

        if (savedStations.isNotEmpty()) {
            item {
                Text(
                    text = "Mis radios guardadas (${savedStations.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            items(savedStations, key = { "saved_${it.id}" }) { station ->
                SavedRadioStationCard(
                    station = station,
                    onPlay = { onPlaySavedStation(station) },
                    onToggleFavorite = { onToggleFavorite(station) },
                    onDelete = { onDeleteStation(station.id) }
                )
            }
        }

        item {
            Text(
                text = "Explorar radios online",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        when {
            isLoading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            errorMessage != null -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(errorMessage, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onSearch) { Text("Reintentar") }
                    }
                }
            }
            searchResults.isEmpty() -> {
                item {
                    Text(
                        text = "No se encontraron emisoras con esa búsqueda.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                items(searchResults, key = { it.id }) { item ->
                    OnlineRadioResultCard(
                        item = item,
                        isSaved = item.id in savedIds,
                        onPlay = { onPlaySearchResult(item) },
                        onSave = { onSaveSearchResult(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SavedRadioStationCard(
    station: RadioStation,
    onPlay: () -> Unit,
    onToggleFavorite: (() -> Unit)?,
    onDelete: (() -> Unit)?
) {
    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radio_station_card_${station.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Radio, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (station.frequencyKhz > 0) "${station.name} (${station.frequencyLabel})" else station.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (station.subtitle.isNotBlank()) {
                    Text(
                        text = station.subtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Sintonizar")
            }
            if (onToggleFavorite != null) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (station.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorita",
                        tint = if (station.isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar emisora")
                }
            }
        }
    }
}

@Composable
private fun OnlineRadioResultCard(
    item: OnlineTrackResult,
    isSaved: Boolean,
    onPlay: () -> Unit,
    onSave: () -> Unit
) {
    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(16.dp),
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
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp)),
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
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Radio, contentDescription = null)
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = "${item.artist} • ${item.formatLabel}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Escuchar radio")
            }
            IconButton(onClick = onSave) {
                Icon(
                    imageVector = if (isSaved) Icons.Rounded.BookmarkAdded else Icons.Rounded.BookmarkAdd,
                    contentDescription = "Guardar emisora",
                    tint = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun AddCustomRadioDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var subtitle by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar radio online") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la emisora") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = subtitle,
                    onValueChange = { subtitle = it },
                    label = { Text("País o género (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL HTTP/HTTPS de stream") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name, subtitle, url) },
                enabled = url.startsWith("http://") || url.startsWith("https://")
            ) { Text("Guardar y escuchar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
