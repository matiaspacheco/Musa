package com.example.features.radio

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.OnlineTrackResult
import com.example.data.model.PlaybackUiState
import com.example.data.model.RadioCategory
import com.example.data.model.RadioSearchFilter
import com.example.data.model.RadioStation
import com.example.ui.theme.MusaHeartAccent
import com.example.ui.viewmodel.RadioSectionTab

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioScreen(
    selectedTab: RadioSectionTab,
    searchFilter: RadioSearchFilter,
    exploreResults: List<OnlineTrackResult>,
    popularResults: List<OnlineTrackResult>,
    recommendedResults: List<OnlineTrackResult>,
    favoriteStations: List<RadioStation>,
    recentStations: List<RadioStation>,
    playbackState: PlaybackUiState,
    isRadioLoading: Boolean,
    radioError: String?,
    isCustomRadioValidating: Boolean,
    customRadioError: String?,
    onBack: () -> Unit,
    onSelectTab: (RadioSectionTab) -> Unit,
    onUpdateFilter: (RadioSearchFilter, Boolean) -> Unit,
    onSelectCategory: (RadioCategory?) -> Unit,
    onClearFilters: () -> Unit,
    onRefreshCurrentTab: () -> Unit,
    onPlayOnlineRadioResult: (OnlineTrackResult) -> Unit,
    onToggleOnlineResultFavorite: (OnlineTrackResult) -> Unit,
    onPlaySavedStation: (RadioStation) -> Unit,
    onToggleStationFavorite: (RadioStation) -> Unit,
    onDeleteSavedStation: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onExpandFullPlayer: () -> Unit,
    onAddCustomOnlineRadio: (
        name: String,
        streamUrl: String,
        country: String,
        genre: String,
        artworkUrl: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onClearCustomRadioError: () -> Unit
) {
    var showFiltersPanel by rememberSaveable { mutableStateOf(false) }
    var showAddRadioDialog by remember { mutableStateOf(false) }

    var queryDraft by remember(searchFilter.query) { mutableStateOf(searchFilter.query) }
    var countryDraft by remember(searchFilter.country) { mutableStateOf(searchFilter.country) }
    var cityDraft by remember(searchFilter.city) { mutableStateOf(searchFilter.city) }
    var genreDraft by remember(searchFilter.genre) { mutableStateOf(searchFilter.genre) }
    var languageDraft by remember(searchFilter.language) { mutableStateOf(searchFilter.language) }

    LaunchedEffect(Unit) {
        if (selectedTab == RadioSectionTab.EXPLORE && exploreResults.isEmpty() && !isRadioLoading) {
            onRefreshCurrentTab()
        }
    }

    val favoriteIds = remember(favoriteStations) { favoriteStations.map { it.id }.toSet() }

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
                        text = "Radio Online",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("radio_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showFiltersPanel = !showFiltersPanel },
                        modifier = Modifier.testTag("radio_filter_toggle_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Filtros avanzados",
                            tint = if (showFiltersPanel || searchFilter.hasAnyFilter) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                    IconButton(
                        onClick = onRefreshCurrentTab,
                        modifier = Modifier.testTag("radio_refresh_btn")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualizar emisoras")
                    }
                    IconButton(
                        onClick = {
                            onClearCustomRadioError()
                            showAddRadioDialog = true
                        },
                        modifier = Modifier.testTag("add_custom_radio_btn")
                    ) {
                        Icon(Icons.Rounded.AddLink, contentDescription = "Agregar radio")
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
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                // 1. Mini panel de Radio en Vivo activa (solo si hay una radio reproduciéndose)
                val activeTrack = playbackState.currentTrack
                if (activeTrack != null && activeTrack.isLiveStream) {
                    item(key = "active_radio_banner") {
                        val isFav = activeTrack.id in favoriteIds || activeTrack.isFavorite
                        ActiveRadioPlayerCard(
                            stationTitle = activeTrack.title,
                            stationSubtitle = activeTrack.artist,
                            artworkUri = activeTrack.artworkUri,
                            isPlaying = playbackState.isPlaying,
                            isBuffering = playbackState.isBuffering,
                            liveIcyMetadata = playbackState.liveStreamMetadata,
                            isFavorite = isFav,
                            onTogglePlayPause = onTogglePlayPause,
                            onToggleFavorite = {
                                val existing = favoriteStations.firstOrNull { it.id == activeTrack.id }
                                    ?: recentStations.firstOrNull { it.id == activeTrack.id }
                                if (existing != null) {
                                    onToggleStationFavorite(existing)
                                } else {
                                    onToggleStationFavorite(
                                        RadioStation(
                                            id = activeTrack.id,
                                            name = activeTrack.title,
                                            subtitle = activeTrack.artist,
                                            streamUrl = activeTrack.remoteUrl ?: activeTrack.uri,
                                            artworkUrl = activeTrack.artworkUri,
                                            formatLabel = activeTrack.mimeType,
                                            isFavorite = isFav
                                        )
                                    )
                                }
                            },
                            onExpand = onExpandFullPlayer
                        )
                    }
                }

                // 2. Navegación limpia de secciones: Explorar, Populares, Recomendadas, Favoritas, Recientes
                item(key = "radio_section_tabs") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(RadioSectionTab.entries, key = { it.name }) { tab ->
                            val selected = selectedTab == tab
                            val badge = when (tab) {
                                RadioSectionTab.FAVORITES -> favoriteStations.size.takeIf { it > 0 }
                                RadioSectionTab.RECENTS -> recentStations.size.takeIf { it > 0 }
                                else -> null
                            }
                            val label = if (badge != null) "${tab.label} ($badge)" else tab.label
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectTab(tab) },
                                label = {
                                    Text(
                                        text = label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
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
                                    borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier.testTag("radio_tab_${tab.name.lowercase()}")
                            )
                        }
                    }
                }

                // 3. Barra de búsqueda + botón rápido "Agregar radio" + filtros avanzados (en Explorar o al abrir filtros)
                if (selectedTab == RadioSectionTab.EXPLORE || showFiltersPanel) {
                    item(key = "radio_search_bar") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = queryDraft,
                                onValueChange = { queryDraft = it },
                                placeholder = { Text("Buscar por nombre, país, ciudad o género...") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        onUpdateFilter(
                                            searchFilter.copy(
                                                query = queryDraft,
                                                country = countryDraft,
                                                city = cityDraft,
                                                genre = genreDraft,
                                                language = languageDraft
                                            ),
                                            true
                                        )
                                    }
                                ),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (queryDraft.isNotEmpty()) {
                                            IconButton(
                                                onClick = {
                                                    queryDraft = ""
                                                    onUpdateFilter(searchFilter.copy(query = ""), true)
                                                }
                                            ) {
                                                Icon(Icons.Rounded.Close, contentDescription = "Limpiar búsqueda")
                                            }
                                        }
                                        IconButton(
                                            onClick = {
                                                onUpdateFilter(
                                                    searchFilter.copy(
                                                        query = queryDraft,
                                                        country = countryDraft,
                                                        city = cityDraft,
                                                        genre = genreDraft,
                                                        language = languageDraft
                                                    ),
                                                    true
                                                )
                                            },
                                            modifier = Modifier.testTag("radio_search_submit_btn")
                                        ) {
                                            Icon(Icons.Rounded.Search, contentDescription = "Buscar radios online")
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("radio_online_search_input")
                            )

                            AnimatedVisibility(visible = showFiltersPanel) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("radio_advanced_filters_panel")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = "Filtros avanzados",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = countryDraft,
                                                onValueChange = { countryDraft = it },
                                                label = { Text("País") },
                                                placeholder = { Text("Argentina, España...") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("radio_filter_country_input")
                                            )
                                            OutlinedTextField(
                                                value = cityDraft,
                                                onValueChange = { cityDraft = it },
                                                label = { Text("Ciudad") },
                                                placeholder = { Text("Buenos Aires...") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("radio_filter_city_input")
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = genreDraft,
                                                onValueChange = { genreDraft = it },
                                                label = { Text("Género / Tag") },
                                                placeholder = { Text("rock, jazz, noticias...") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("radio_filter_genre_input")
                                            )
                                            OutlinedTextField(
                                                value = languageDraft,
                                                onValueChange = { languageDraft = it },
                                                label = { Text("Idioma") },
                                                placeholder = { Text("spanish, english...") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("radio_filter_language_input")
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    queryDraft = ""
                                                    countryDraft = ""
                                                    cityDraft = ""
                                                    genreDraft = ""
                                                    languageDraft = ""
                                                    onClearFilters()
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("radio_filter_clear_btn")
                                            ) {
                                                Text("Limpiar")
                                            }
                                            Button(
                                                onClick = {
                                                    onUpdateFilter(
                                                        searchFilter.copy(
                                                            query = queryDraft,
                                                            country = countryDraft,
                                                            city = cityDraft,
                                                            genre = genreDraft,
                                                            language = languageDraft
                                                        ),
                                                        true
                                                    )
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("radio_filter_apply_btn")
                                            ) {
                                                Text("Aplicar")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 4. 15 Categorías sugeridas horizontales
                    item(key = "radio_categories_row") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "Categorías",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                items(RadioCategory.entries, key = { it.name }) { category ->
                                    val selected = searchFilter.category == category
                                    FilterChip(
                                        selected = selected,
                                        onClick = { onSelectCategory(category) },
                                        label = { Text(category.label, maxLines = 1) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            labelColor = MaterialTheme.colorScheme.onBackground
                                        ),
                                        border = FilterChipDefaults.filterChipBorder(
                                            enabled = true,
                                            selected = selected,
                                            borderColor = MaterialTheme.colorScheme.outline
                                        ),
                                        modifier = Modifier.testTag("radio_category_${category.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }

                // 5. Contenido principal por sección
                when (selectedTab) {
                    RadioSectionTab.EXPLORE -> {
                        remoteRadioListItems(
                            sectionTitle = if (searchFilter.hasAnyFilter) {
                                "Resultados de búsqueda (${exploreResults.size})"
                            } else {
                                "Explorar emisoras"
                            },
                            items = exploreResults,
                            favoriteIds = favoriteIds,
                            activeTrackId = activeTrack?.id,
                            isBuffering = playbackState.isBuffering,
                            isLoading = isRadioLoading,
                            errorMessage = radioError,
                            emptyMessage = "No se encontraron emisoras con esos filtros. Puedes ajustar la búsqueda o agregar una radio manual.",
                            onRetry = onRefreshCurrentTab,
                            onPlay = onPlayOnlineRadioResult,
                            onToggleFavorite = onToggleOnlineResultFavorite,
                            onAddCustomClick = {
                                onClearCustomRadioError()
                                showAddRadioDialog = true
                            }
                        )
                    }

                    RadioSectionTab.POPULAR -> {
                        remoteRadioListItems(
                            sectionTitle = "Emisoras populares (${popularResults.size})",
                            items = popularResults,
                            favoriteIds = favoriteIds,
                            activeTrackId = activeTrack?.id,
                            isBuffering = playbackState.isBuffering,
                            isLoading = isRadioLoading,
                            errorMessage = radioError,
                            emptyMessage = "No hay emisoras populares cargadas todavía.",
                            onRetry = onRefreshCurrentTab,
                            onPlay = onPlayOnlineRadioResult,
                            onToggleFavorite = onToggleOnlineResultFavorite,
                            onAddCustomClick = {
                                onClearCustomRadioError()
                                showAddRadioDialog = true
                            }
                        )
                    }

                    RadioSectionTab.RECOMMENDED -> {
                        remoteRadioListItems(
                            sectionTitle = "Emisoras recomendadas (${recommendedResults.size})",
                            items = recommendedResults,
                            favoriteIds = favoriteIds,
                            activeTrackId = activeTrack?.id,
                            isBuffering = playbackState.isBuffering,
                            isLoading = isRadioLoading,
                            errorMessage = radioError,
                            emptyMessage = "No hay emisoras recomendadas cargadas todavía.",
                            onRetry = onRefreshCurrentTab,
                            onPlay = onPlayOnlineRadioResult,
                            onToggleFavorite = onToggleOnlineResultFavorite,
                            onAddCustomClick = {
                                onClearCustomRadioError()
                                showAddRadioDialog = true
                            }
                        )
                    }

                    RadioSectionTab.FAVORITES -> {
                        item(key = "fav_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Radios favoritas (${favoriteStations.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = {
                                    onClearCustomRadioError()
                                    showAddRadioDialog = true
                                }) {
                                    Icon(Icons.Rounded.AddLink, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Agregar radio")
                                }
                            }
                        }

                        if (favoriteStations.isEmpty()) {
                            item(key = "fav_empty") {
                                EmptyRadioStateCard(
                                    title = "Sin emisoras favoritas",
                                    message = "Toca el corazón en cualquier radio o agrega una URL de streaming personalizada.",
                                    actionLabel = "Agregar radio",
                                    onAction = {
                                        onClearCustomRadioError()
                                        showAddRadioDialog = true
                                    }
                                )
                            }
                        } else {
                            items(favoriteStations, key = { "fav_${it.id}" }) { station ->
                                SavedRadioStationCard(
                                    station = station,
                                    isActive = activeTrack?.id == station.id,
                                    onPlay = { onPlaySavedStation(station) },
                                    onToggleFavorite = { onToggleStationFavorite(station) },
                                    onDelete = { onDeleteSavedStation(station.id) }
                                )
                            }
                        }
                    }

                    RadioSectionTab.RECENTS -> {
                        item(key = "recents_header") {
                            Text(
                                text = "Escuchadas recientemente (${recentStations.size})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        if (recentStations.isEmpty()) {
                            item(key = "recents_empty") {
                                EmptyRadioStateCard(
                                    title = "Sin historial reciente",
                                    message = "Las radios online que escuches aparecerán aquí para volver a reproducirlas al instante.",
                                    actionLabel = "Explorar radios",
                                    onAction = { onSelectTab(RadioSectionTab.EXPLORE) }
                                )
                            }
                        } else {
                            items(recentStations, key = { "recent_${it.id}" }) { station ->
                                SavedRadioStationCard(
                                    station = station,
                                    isActive = activeTrack?.id == station.id,
                                    showHistoryHint = true,
                                    onPlay = { onPlaySavedStation(station) },
                                    onToggleFavorite = { onToggleStationFavorite(station) },
                                    onDelete = { onDeleteSavedStation(station.id) }
                                )
                            }
                        }
                    }
                }

                item(key = "radio_bottom_spacer") {
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showAddRadioDialog) {
        AddCustomRadioDialog(
            isValidating = isCustomRadioValidating,
            serverError = customRadioError,
            onClearError = onClearCustomRadioError,
            onDismiss = {
                onClearCustomRadioError()
                showAddRadioDialog = false
            },
            onConfirm = { name, url, country, genre, logoUrl ->
                onAddCustomOnlineRadio(name, url, country, genre, logoUrl) {
                    showAddRadioDialog = false
                }
            }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.remoteRadioListItems(
    sectionTitle: String,
    items: List<OnlineTrackResult>,
    favoriteIds: Set<String>,
    activeTrackId: String?,
    isBuffering: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    emptyMessage: String,
    onRetry: () -> Unit,
    onPlay: (OnlineTrackResult) -> Unit,
    onToggleFavorite: (OnlineTrackResult) -> Unit,
    onAddCustomClick: () -> Unit
) {
    item(key = "header_$sectionTitle") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = sectionTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }

    when {
        isLoading && items.isEmpty() -> {
            item(key = "loading_$sectionTitle") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Buscando emisoras online...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        errorMessage != null && items.isEmpty() -> {
            item(key = "error_$sectionTitle") {
                EmptyRadioStateCard(
                    title = "No se pudo conectar",
                    message = errorMessage,
                    actionLabel = "Reintentar",
                    onAction = onRetry
                )
            }
        }

        items.isEmpty() -> {
            item(key = "empty_$sectionTitle") {
                EmptyRadioStateCard(
                    title = "Sin resultados",
                    message = emptyMessage,
                    actionLabel = "Agregar radio",
                    onAction = onAddCustomClick
                )
            }
        }

        else -> {
            items(items, key = { it.id }) { item ->
                OnlineRadioResultCard(
                    item = item,
                    isActive = activeTrackId == item.id,
                    isBuffering = activeTrackId == item.id && isBuffering,
                    isFavorite = item.id in favoriteIds,
                    onPlay = { onPlay(item) },
                    onToggleFavorite = { onToggleFavorite(item) }
                )
            }
        }
    }
}

@Composable
private fun ActiveRadioPlayerCard(
    stationTitle: String,
    stationSubtitle: String,
    artworkUri: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    liveIcyMetadata: String?,
    isFavorite: Boolean,
    onTogglePlayPause: () -> Unit,
    onToggleFavorite: () -> Unit,
    onExpand: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_radio_player_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioStationArtwork(
                    artworkUrl = artworkUri,
                    contentDescription = stationTitle,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primary
                        ) {
                            Text(
                                text = when {
                                    isBuffering -> "CONECTANDO"
                                    isPlaying -> "EN VIVO"
                                    else -> "PAUSADA"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stationTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stationSubtitle,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favorita",
                        tint = if (isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = onTogglePlayPause,
                        modifier = Modifier.testTag("active_radio_play_pause_btn")
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pausar radio" else "Reproducir radio",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onExpand,
                    modifier = Modifier.testTag("active_radio_expand_btn")
                ) {
                    Icon(Icons.Rounded.OpenInFull, contentDescription = "Abrir reproductor")
                }
            }

            if (!liveIcyMetadata.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sonando: $liveIcyMetadata",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("active_radio_icy_text")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SavedRadioStationCard(
    station: RadioStation,
    isActive: Boolean,
    showHistoryHint: Boolean = false,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        border = if (isActive) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radio_station_card_${station.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioStationArtwork(
                artworkUrl = station.artworkUrl,
                contentDescription = station.name,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = station.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (station.isCustom) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Text(
                                text = "Manual",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                val meta = station.metadataSummary.ifBlank { station.subtitle.ifBlank { "Radio Online" } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (showHistoryHint) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = onPlay) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = "Escuchar")
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (station.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Favorita",
                    tint = if (station.isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Eliminar emisora")
            }
        }
    }
}

@Composable
private fun OnlineRadioResultCard(
    item: OnlineTrackResult,
    isActive: Boolean,
    isBuffering: Boolean,
    isFavorite: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Card(
        onClick = onPlay,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        ),
        border = if (isActive) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("radio_result_card_${item.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioStationArtwork(
                artworkUrl = item.artworkUrl,
                contentDescription = item.title,
                modifier = Modifier.size(50.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildString {
                    append(item.artist)
                    if (item.formatLabel.isNotBlank()) {
                        append(" • ")
                        append(item.formatLabel)
                    }
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.language.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = item.language,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            IconButton(onClick = onPlay) {
                if (isBuffering) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Escuchar radio")
                }
            }
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = "Guardar en favoritas",
                    tint = if (isFavorite) MusaHeartAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun RadioStationArtwork(
    artworkUrl: String?,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    if (!artworkUrl.isNullOrBlank()) {
        SubcomposeAsyncImage(
            model = artworkUrl,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(RoundedCornerShape(14.dp)),
            error = {
                RadioFallbackBox(modifier = Modifier.fillMaxSize())
            },
            loading = {
                RadioFallbackBox(modifier = Modifier.fillMaxSize())
            }
        )
    } else {
        RadioFallbackBox(modifier = modifier.clip(RoundedCornerShape(14.dp)))
    }
}

@Composable
private fun RadioFallbackBox(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_default_cover),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alpha = 0.25f,
                modifier = Modifier.fillMaxSize()
            )
            Icon(
                imageVector = Icons.Rounded.Radio,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun EmptyRadioStateCard(
    title: String,
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Radio,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(34.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun AddCustomRadioDialog(
    isValidating: Boolean,
    serverError: String?,
    onClearError: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: (name: String, url: String, country: String, genre: String, logoUrl: String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var country by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var logoUrl by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = { if (!isValidating) onDismiss() },
        title = { Text("Agregar radio") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nombre de la emisora") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_radio_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = {
                        url = it
                        onClearError()
                    },
                    label = { Text("URL de streaming (http/https)") },
                    placeholder = { Text("https://servidor.com:8000/stream") },
                    singleLine = true,
                    isError = serverError != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_radio_url_input")
                )
                OutlinedTextField(
                    value = country,
                    onValueChange = { country = it },
                    label = { Text("País (opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_radio_country_input")
                )
                OutlinedTextField(
                    value = genre,
                    onValueChange = { genre = it },
                    label = { Text("Género (opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_radio_genre_input")
                )
                OutlinedTextField(
                    value = logoUrl,
                    onValueChange = { logoUrl = it },
                    label = { Text("URL de logo (opcional)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_radio_logo_input")
                )
                if (!serverError.isNullOrBlank()) {
                    Text(
                        text = serverError,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("custom_radio_error_text")
                    )
                }
                if (isValidating) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Verificando stream de audio...",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name,
                        url,
                        country,
                        genre,
                        logoUrl.takeIf { it.isNotBlank() }
                    )
                },
                enabled = url.isNotBlank() && !isValidating,
                modifier = Modifier.testTag("custom_radio_submit_btn")
            ) {
                Text("Guardar y escuchar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isValidating
            ) {
                Text("Cancelar")
            }
        },
        modifier = Modifier.testTag("add_custom_radio_dialog")
    )
}
