package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.model.Track
import com.example.features.about.AboutScreen
import com.example.features.downloads.DownloadsScreen
import com.example.features.equalizer.EqualizerScreen
import com.example.features.library.LibraryScreen
import com.example.features.online.OnlineMusicScreen
import com.example.features.player.FullPlayerScreen
import com.example.features.playlists.PlaylistsScreen
import com.example.features.radio.RadioScreen
import com.example.features.settings.SettingsScreen
import com.example.features.splash.SplashScreen
import com.example.ui.components.DuplicateManagerDialog
import com.example.ui.components.LibraryOptionsSheet
import com.example.ui.components.MusaDrawerSheetContent
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.TrackOptionsSheet
import com.example.ui.theme.MusaTheme
import com.example.ui.viewmodel.LibraryCollectionFilter
import com.example.ui.viewmodel.MusaViewModel
import kotlinx.coroutines.launch

object MusaRoutes {
    const val LIBRARY = "library"
    const val PLAYER = "player"
    const val PLAYLISTS = "playlists"
    const val RADIO = "radio"
    const val ONLINE = "online"
    const val DOWNLOADS = "downloads"
    const val EQUALIZER = "equalizer"
    const val SETTINGS = "settings"
    const val ABOUT = "about"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyImmersiveMode(window)
        setContent {
            MusaAppRoot(
                onEnforceImmersive = { applyImmersiveMode(window) }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        applyImmersiveMode(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveMode(window)
        }
    }

    override fun onStart() {
        super.onStart()
        (application as MusaApplication).playbackController.connect()
    }

    override fun onStop() {
        (application as MusaApplication).playbackController.disconnect()
        super.onStop()
    }

    private fun applyImmersiveMode(targetWindow: Window) {
        WindowCompat.setDecorFitsSystemWindows(targetWindow, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            targetWindow.attributes = targetWindow.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowInsetsControllerCompat(targetWindow, targetWindow.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
fun MusaAppRoot(
    onEnforceImmersive: () -> Unit = {},
    viewModel: MusaViewModel = viewModel()
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val equalizerState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val allSongs by viewModel.allSongs.collectAsStateWithLifecycle()
    val onlineLibrarySongs by viewModel.onlineLibrarySongs.collectAsStateWithLifecycle()
    val allAvailableMusicSongs by viewModel.allAvailableMusicSongs.collectAsStateWithLifecycle()
    val favoriteRadioStations by viewModel.favoriteRadioStations.collectAsStateWithLifecycle()
    val recentRadioStations by viewModel.recentRadioStations.collectAsStateWithLifecycle()
    val filteredSongs by viewModel.filteredSongs.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val recentlyPlayed by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val mostPlayed by viewModel.mostPlayed.collectAsStateWithLifecycle()
    val recentlyAdded by viewModel.recentlyAdded.collectAsStateWithLifecycle()
    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val collectionFilter by viewModel.collectionFilter.collectAsStateWithLifecycle()
    val selectedArtist by viewModel.selectedArtist.collectAsStateWithLifecycle()
    val selectedAlbum by viewModel.selectedAlbum.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val duplicateGroups by viewModel.duplicateGroups.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val onlineTab by viewModel.onlineTab.collectAsStateWithLifecycle()
    val onlineResults by viewModel.onlineResults.collectAsStateWithLifecycle()
    val onlineLoading by viewModel.onlineLoading.collectAsStateWithLifecycle()
    val onlineError by viewModel.onlineError.collectAsStateWithLifecycle()
    val radioSectionTab by viewModel.radioSectionTab.collectAsStateWithLifecycle()
    val radioSearchFilter by viewModel.radioSearchFilter.collectAsStateWithLifecycle()
    val radioSearchResults by viewModel.radioSearchResults.collectAsStateWithLifecycle()
    val popularRadios by viewModel.popularRadios.collectAsStateWithLifecycle()
    val recommendedRadios by viewModel.recommendedRadios.collectAsStateWithLifecycle()
    val radioLoading by viewModel.radioLoading.collectAsStateWithLifecycle()
    val radioError by viewModel.radioError.collectAsStateWithLifecycle()
    val customRadioValidating by viewModel.customRadioValidating.collectAsStateWithLifecycle()
    val customRadioError by viewModel.customRadioError.collectAsStateWithLifecycle()

    var showSplash by rememberSaveable { mutableStateOf(true) }
    var showSearchBar by rememberSaveable { mutableStateOf(false) }
    var showLibraryOptions by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showDuplicatesDialog by remember { mutableStateOf(false) }
    var trackForOptions by remember { mutableStateOf<Track?>(null) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasAudioPermission = granted
        onEnforceImmersive()
        if (granted) {
            viewModel.scanLocalLibrary(hasAudioPermission = true, force = true)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onEnforceImmersive()
    }

    val safImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        onEnforceImmersive()
        if (uris.isNotEmpty()) {
            viewModel.importAudioFiles(uris)
        }
    }

    val pickAllowedFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        onEnforceImmersive()
        if (treeUri != null) {
            viewModel.addAllowedFolderFromTreeUri(treeUri)
        }
    }

    val pickExcludedFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        onEnforceImmersive()
        if (treeUri != null) {
            viewModel.addExcludedFolderFromTreeUri(treeUri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val permNow = ContextCompat.checkSelfPermission(
                    context,
                    audioPermission
                ) == PackageManager.PERMISSION_GRANTED
                hasAudioPermission = permNow
                onEnforceImmersive()
                viewModel.onAppResumed(permNow)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(hasAudioPermission) {
        viewModel.onAppResumed(hasAudioPermission)
    }

    LaunchedEffect(playbackState.isPlaying) {
        if (playbackState.isPlaying && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeStatusMessage()
        }
    }
    LaunchedEffect(playbackState.errorMessage) {
        playbackState.errorMessage?.let { err ->
            snackbarHostState.showSnackbar(err)
            viewModel.clearPlaybackError()
        }
    }

    MusaTheme(darkTheme = preferences.darkTheme) {
        AnimatedContent(
            targetState = showSplash,
            transitionSpec = {
                fadeIn(tween(if (preferences.animationsEnabled) 320 else 0)) togetherWith
                    fadeOut(tween(if (preferences.animationsEnabled) 320 else 0))
            },
            label = "splash_to_app"
        ) { splashVisible ->
            if (splashVisible) {
                SplashScreen(
                    animationsEnabled = preferences.animationsEnabled,
                    onFinished = { showSplash = false }
                )
            } else {
                val navController = rememberNavController()
                val backStackEntry by navController.currentBackStackEntryAsState()
                val currentRoute = backStackEntry?.destination?.route ?: MusaRoutes.LIBRARY
                val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
                val scope = rememberCoroutineScope()

                LaunchedEffect(
                    currentRoute,
                    showSplash,
                    showLibraryOptions,
                    showQueueSheet,
                    showDuplicatesDialog,
                    trackForOptions
                ) {
                    onEnforceImmersive()
                }

                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = currentRoute == MusaRoutes.LIBRARY,
                    drawerContent = {
                        MusaDrawerSheetContent(
                            currentRoute = currentRoute,
                            onNavigate = { route ->
                                if (route == MusaRoutes.LIBRARY) {
                                    navController.popBackStack(MusaRoutes.LIBRARY, inclusive = false)
                                } else {
                                    navController.navigate(route) {
                                        launchSingleTop = true
                                    }
                                }
                            },
                            onCloseDrawer = {
                                scope.launch { drawerState.close() }
                            }
                        )
                    }
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets(0),
                        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.background
                    ) { _ ->
                        Box(
                            modifier = Modifier.fillMaxSize()
                        ) {
                            NavHost(
                                navController = navController,
                                startDestination = MusaRoutes.LIBRARY
                            ) {
                                composable(MusaRoutes.LIBRARY) {
                                    LibraryScreen(
                                        songs = filteredSongs,
                                        allSongsCount = allSongs.size,
                                        playbackState = playbackState,
                                        searchQuery = searchQuery,
                                        showSearchBar = showSearchBar,
                                        collectionFilter = collectionFilter,
                                        selectedArtist = selectedArtist,
                                        selectedAlbum = selectedAlbum,
                                        isScanning = isScanning,
                                        animationsEnabled = preferences.animationsEnabled,
                                        hasAudioPermission = hasAudioPermission,
                                        onOpenDrawer = { scope.launch { drawerState.open() } },
                                        onOpenOptions = { showLibraryOptions = true },
                                        onToggleSearchBar = { showSearchBar = it },
                                        onSearchQueryChange = viewModel::setSearchQuery,
                                        onSelectCollectionFilter = viewModel::setCollectionFilter,
                                        onClearArtistAlbumFilter = {
                                            viewModel.setArtistFilter(null)
                                            viewModel.setAlbumFilter(null)
                                        },
                                        onRequestAudioPermission = {
                                            audioPermissionLauncher.launch(audioPermission)
                                        },
                                        onImportAudioFiles = {
                                            safImportLauncher.launch(arrayOf("audio/*"))
                                        },
                                        onOpenOnlineMusic = {
                                            navController.navigate(MusaRoutes.ONLINE) { launchSingleTop = true }
                                        },
                                        onPlayTrackAt = { idx ->
                                            viewModel.playTracks(filteredSongs, idx)
                                        },
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onExpandPlayer = {
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onTrackLongPress = { track -> trackForOptions = track }
                                    )
                                }

                                composable(
                                    route = MusaRoutes.PLAYER,
                                    enterTransition = {
                                        if (preferences.animationsEnabled) {
                                            slideInVertically(tween(320)) { it / 3 } + fadeIn(tween(260))
                                        } else {
                                            fadeIn(tween(0))
                                        }
                                    },
                                    exitTransition = {
                                        if (preferences.animationsEnabled) {
                                            slideOutVertically(tween(280)) { it / 3 } + fadeOut(tween(220))
                                        } else {
                                            fadeOut(tween(0))
                                        }
                                    }
                                ) {
                                    FullPlayerScreen(
                                        playbackState = playbackState,
                                        animationsEnabled = preferences.animationsEnabled,
                                        onCollapse = { navController.popBackStack() },
                                        onOpenTrackOptions = { track -> trackForOptions = track },
                                        onOpenQueueSheet = { showQueueSheet = true },
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onSkipNext = viewModel::skipNext,
                                        onSkipPrevious = viewModel::skipPrevious,
                                        onSeekFraction = viewModel::seekToFraction,
                                        onToggleShuffle = viewModel::toggleShuffle,
                                        onCycleRepeatMode = viewModel::cycleRepeatMode,
                                        onOpenEqualizer = {
                                            navController.navigate(MusaRoutes.EQUALIZER) { launchSingleTop = true }
                                        }
                                    )
                                }

                                composable(MusaRoutes.PLAYLISTS) {
                                    PlaylistsScreen(
                                        playlists = playlists,
                                        allSongs = allAvailableMusicSongs,
                                        favorites = favorites,
                                        recentlyPlayed = recentlyPlayed,
                                        mostPlayed = mostPlayed,
                                        recentlyAdded = recentlyAdded,
                                        onBack = { navController.popBackStack() },
                                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                                        onRenamePlaylist = viewModel::renamePlaylist,
                                        onUpdateCover = viewModel::updatePlaylistCover,
                                        onDeletePlaylist = viewModel::deletePlaylist,
                                        onAddSongToPlaylist = viewModel::addSongToPlaylist,
                                        onRemoveSongFromPlaylist = viewModel::removeSongFromPlaylist,
                                        onMoveSong = viewModel::movePlaylistSong,
                                        onPlayTracks = { list, idx ->
                                            viewModel.playTracks(list, idx)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onUnavailableTrackClick = viewModel::notifyTrackUnavailable,
                                        onOpenSmartCollection = { _, _ -> }
                                    )
                                }

                                composable(MusaRoutes.RADIO) {
                                    RadioScreen(
                                        selectedTab = radioSectionTab,
                                        searchFilter = radioSearchFilter,
                                        exploreResults = radioSearchResults,
                                        popularResults = popularRadios,
                                        recommendedResults = recommendedRadios,
                                        favoriteStations = favoriteRadioStations,
                                        recentStations = recentRadioStations,
                                        playbackState = playbackState,
                                        isRadioLoading = radioLoading,
                                        radioError = radioError,
                                        isCustomRadioValidating = customRadioValidating,
                                        customRadioError = customRadioError,
                                        onBack = { navController.popBackStack() },
                                        onSelectTab = viewModel::selectRadioSectionTab,
                                        onUpdateFilter = viewModel::updateRadioFilter,
                                        onSelectCategory = viewModel::selectRadioCategory,
                                        onClearFilters = viewModel::clearRadioFilters,
                                        onRefreshCurrentTab = {
                                            when (radioSectionTab) {
                                                com.example.ui.viewmodel.RadioSectionTab.EXPLORE ->
                                                    viewModel.searchOnlineRadios(radioSearchFilter)
                                                com.example.ui.viewmodel.RadioSectionTab.POPULAR ->
                                                    viewModel.loadPopularRadios(force = true)
                                                com.example.ui.viewmodel.RadioSectionTab.RECOMMENDED ->
                                                    viewModel.loadRecommendedRadios(force = true)
                                                else -> Unit
                                            }
                                        },
                                        onPlayOnlineRadioResult = { item ->
                                            viewModel.playOnlineRadioResult(item)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onToggleOnlineResultFavorite = viewModel::toggleOnlineRadioFavorite,
                                        onPlaySavedStation = { station ->
                                            viewModel.playSavedRadioStation(station)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onToggleStationFavorite = viewModel::toggleRadioStationFavorite,
                                        onDeleteSavedStation = viewModel::deleteRadioStation,
                                        onTogglePlayPause = viewModel::togglePlayPause,
                                        onExpandFullPlayer = {
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onAddCustomOnlineRadio = { name, url, country, genre, artUrl, onSuccess ->
                                            viewModel.addCustomOnlineRadio(
                                                name = name,
                                                streamUrl = url,
                                                country = country,
                                                genre = genre,
                                                artworkUrl = artUrl,
                                                playNow = true,
                                                onSuccess = {
                                                    onSuccess()
                                                    navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                                }
                                            )
                                        },
                                        onClearCustomRadioError = viewModel::clearCustomRadioError
                                    )
                                }

                                composable(MusaRoutes.ONLINE) {
                                    OnlineMusicScreen(
                                        selectedTab = onlineTab,
                                        results = onlineResults,
                                        savedOnlineTracks = onlineLibrarySongs,
                                        isLoading = onlineLoading,
                                        errorMessage = onlineError,
                                        onBack = { navController.popBackStack() },
                                        onOpenRadioSection = {
                                            navController.navigate(MusaRoutes.RADIO) { launchSingleTop = true }
                                        },
                                        onSelectTab = viewModel::setOnlineTab,
                                        onSearch = viewModel::searchOnline,
                                        onPlayItem = { item ->
                                            viewModel.playOnlineResult(item)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onSaveItemToOnlineLibrary = viewModel::saveOnlineResultToLibrary,
                                        onDownloadItem = viewModel::downloadOnlineResult,
                                        onQueueItem = { item ->
                                            val track = Track(
                                                id = item.id,
                                                uri = item.streamUrl,
                                                title = item.title,
                                                artist = item.artist,
                                                album = item.album,
                                                durationMs = item.durationMs,
                                                artworkUri = item.artworkUrl,
                                                sourceType = item.sourceType,
                                                remoteUrl = item.streamUrl,
                                                mimeType = item.formatLabel,
                                                licenseName = item.licenseName,
                                                inLibrary = false
                                            )
                                            viewModel.addToQueue(track)
                                        },
                                        onPlaySavedTrack = { track ->
                                            viewModel.playSingleTrack(track)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        },
                                        onQueueSavedTrack = viewModel::addToQueue,
                                        onToggleFavoriteSavedTrack = viewModel::toggleFavorite,
                                        onRemoveSavedTrack = viewModel::removeFromLibrary,
                                        onAddCustomStream = { title, artist, url ->
                                            viewModel.addCustomStream(title, artist, url)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        }
                                    )
                                }

                                composable(MusaRoutes.DOWNLOADS) {
                                    DownloadsScreen(
                                        downloads = downloads,
                                        downloadedTracks = downloadedSongs,
                                        storageBytes = viewModel.getDownloadsStorageBytes(),
                                        onBack = { navController.popBackStack() },
                                        onCancel = viewModel::cancelDownload,
                                        onRetry = viewModel::retryDownload,
                                        onDelete = viewModel::deleteDownload,
                                        onPlayOfflineTrack = { track ->
                                            viewModel.playSingleTrack(track)
                                            navController.navigate(MusaRoutes.PLAYER) { launchSingleTop = true }
                                        }
                                    )
                                }

                                composable(MusaRoutes.EQUALIZER) {
                                    EqualizerScreen(
                                        equalizerState = equalizerState,
                                        preferences = preferences,
                                        currentTrack = playbackState.currentTrack,
                                        isPlaying = playbackState.isPlaying,
                                        spectrumBars = playbackState.equalizerSpectrumBars,
                                        onBack = { navController.popBackStack() },
                                        onToggleEnabled = viewModel::setEqualizerEnabled,
                                        onSelectPreset = viewModel::selectEqualizerPreset,
                                        onBandGainChange = viewModel::setEqualizerBandDb,
                                        onSaveCustom = viewModel::saveCustomEqualizerPreset,
                                        onReset = viewModel::resetEqualizer
                                    )
                                }

                                composable(MusaRoutes.SETTINGS) {
                                    SettingsScreen(
                                        preferences = preferences,
                                        storageBytes = viewModel.getDownloadsStorageBytes(),
                                        totalSongsCount = allSongs.size,
                                        onBack = { navController.popBackStack() },
                                        onToggleDarkTheme = viewModel::setDarkTheme,
                                        onToggleAnimations = viewModel::setAnimationsEnabled,
                                        onVolumeChange = viewModel::setVolume,
                                        onToggleExcludeWhatsApp = viewModel::setExcludeWhatsApp,
                                        onToggleExcludeTelegram = viewModel::setExcludeTelegram,
                                        onToggleExcludeRecordings = viewModel::setExcludeRecordings,
                                        onToggleExcludeNotificationsAndTones = viewModel::setExcludeNotificationsAndTones,
                                        onToggleIncludePodcasts = viewModel::setIncludePodcasts,
                                        onToggleIncludeOgg = viewModel::setIncludeOgg,
                                        onToggleIncludeOpus = viewModel::setIncludeOpus,
                                        onAddCustomExcludedFolder = viewModel::addCustomExcludedFolder,
                                        onRemoveCustomExcludedFolder = viewModel::removeCustomExcludedFolder,
                                        onPickCustomExcludedFolder = {
                                            pickExcludedFolderLauncher.launch(null)
                                        },
                                        onAddAllowedFolder = viewModel::addAllowedFolder,
                                        onRemoveAllowedFolder = viewModel::removeAllowedFolder,
                                        onPickAllowedFolder = {
                                            pickAllowedFolderLauncher.launch(null)
                                        },
                                        onRescanLibrary = {
                                            viewModel.scanLocalLibrary(
                                                hasAudioPermission = hasAudioPermission,
                                                force = true
                                            )
                                        },
                                        onOpenEqualizer = {
                                            navController.navigate(MusaRoutes.EQUALIZER) { launchSingleTop = true }
                                        },
                                        onOpenDownloads = {
                                            navController.navigate(MusaRoutes.DOWNLOADS) { launchSingleTop = true }
                                        },
                                        onOpenAbout = {
                                            navController.navigate(MusaRoutes.ABOUT) { launchSingleTop = true }
                                        },
                                        onResetPreferences = viewModel::resetPreferences
                                    )
                                }

                                composable(MusaRoutes.ABOUT) {
                                    AboutScreen(
                                        animationsEnabled = preferences.animationsEnabled,
                                        onBack = { navController.popBackStack() }
                                    )
                                }
                            }
                        }
                    }

                    if (showLibraryOptions) {
                        val artists = remember(allSongs) {
                            allSongs.map { it.artist }.distinct().sorted()
                        }
                        val albums = remember(allSongs) {
                            allSongs.map { it.album }.distinct().sorted()
                        }
                        LibraryOptionsSheet(
                            currentSort = preferences.sortOrder,
                            artists = artists,
                            albums = albums,
                            onDismiss = { showLibraryOptions = false },
                            onToggleSearch = { showSearchBar = !showSearchBar },
                            onScanLocal = {
                                if (hasAudioPermission) {
                                    viewModel.scanLocalLibrary(hasAudioPermission = true, force = true)
                                } else {
                                    viewModel.scanLocalLibrary(hasAudioPermission = false, force = true)
                                    audioPermissionLauncher.launch(audioPermission)
                                }
                            },
                            onImportAudio = {
                                safImportLauncher.launch(arrayOf("audio/*"))
                            },
                            onSelectSort = viewModel::setSortOrder,
                            onSelectArtist = { artist ->
                                viewModel.setCollectionFilter(LibraryCollectionFilter.ALL)
                                viewModel.setArtistFilter(artist)
                            },
                            onSelectAlbum = { album ->
                                viewModel.setCollectionFilter(LibraryCollectionFilter.ALL)
                                viewModel.setAlbumFilter(album)
                            },
                            onFindDuplicates = {
                                viewModel.detectDuplicates()
                                showDuplicatesDialog = true
                            },
                            onOpenEqualizer = {
                                navController.navigate(MusaRoutes.EQUALIZER) { launchSingleTop = true }
                            }
                        )
                    }

                    trackForOptions?.let { target ->
                        val liveTrack = allAvailableMusicSongs.firstOrNull { it.id == target.id } ?: target
                        TrackOptionsSheet(
                            track = liveTrack,
                            playlists = playlists,
                            onDismiss = { trackForOptions = null },
                            onPlayTrack = { tr -> viewModel.playSingleTrack(tr) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onAddToQueue = viewModel::addToQueue,
                            onAddToPlaylist = viewModel::addSongToPlaylist,
                            onCreatePlaylistWithTrack = { name, tr ->
                                viewModel.createPlaylist(name, tr)
                            },
                            onRemoveFromLibrary = viewModel::removeFromLibrary,
                            onOpenEqualizer = {
                                navController.navigate(MusaRoutes.EQUALIZER) { launchSingleTop = true }
                            }
                        )
                    }

                    if (showQueueSheet) {
                        QueueBottomSheet(
                            queue = playbackState.queue,
                            currentIndex = playbackState.currentIndex,
                            currentTrack = playbackState.currentTrack,
                            onDismiss = { showQueueSheet = false },
                            onJumpToIndex = viewModel::jumpToQueueIndex,
                            onRemoveIndex = viewModel::removeFromQueue,
                            onToggleFavorite = viewModel::toggleFavorite,
                            onOpenEqualizer = {
                                navController.navigate(MusaRoutes.EQUALIZER) { launchSingleTop = true }
                            }
                        )
                    }

                    if (showDuplicatesDialog) {
                        DuplicateManagerDialog(
                            groups = duplicateGroups,
                            onDismiss = { showDuplicatesDialog = false },
                            onDeleteDuplicate = viewModel::removeDuplicateTrack
                        )
                    }
                }
            }
        }
    }
}
