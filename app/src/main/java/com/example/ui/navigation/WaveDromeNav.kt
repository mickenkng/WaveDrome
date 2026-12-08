package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.model.NavTab
import com.example.model.OfflineDownloadStatus
import com.example.model.Track
import com.example.model.UiState
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.AlbumsTabScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.ArtistsTabScreen
import com.example.ui.screens.BottomBarCustomizerScreen
import com.example.ui.screens.FavoritesTabScreen
import com.example.ui.screens.FloatingMiniPlayer
import com.example.ui.screens.FullPlayerModal
import com.example.ui.screens.OfflineScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.PlaylistsTabScreen
import com.example.ui.screens.SearchTabScreen
import com.example.ui.screens.ServerSetupScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ShowcaseScreen
import com.example.ui.screens.TracksTabScreen
import com.example.ui.screens.displayLabel
import com.example.ui.screens.icon
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.OfflineViewModel
import com.example.viewmodel.PlayerViewModel
import com.example.viewmodel.ServerViewModel
import com.example.viewmodel.SettingsViewModel
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object AlbumsRoute
@Serializable object TracksRoute
@Serializable object ArtistsRoute
@Serializable object PlaylistsRoute
@Serializable object FavoritesRoute
@Serializable object OfflineRoute
@Serializable object SearchRoute
@Serializable data class AlbumDetailRoute(val albumId: String, val preferOffline: Boolean = false)
@Serializable data class ArtistDetailRoute(val artistId: String)
@Serializable data class PlaylistDetailRoute(val playlistId: String)
@Serializable object SettingsRoute
@Serializable object NavCustomizerRoute
@Serializable data class ServerSetupRoute(val allowBack: Boolean = false)

private fun NavTab.toRouteObject(): Any = when (this) {
    NavTab.HOME -> HomeRoute
    NavTab.ALBUMS -> AlbumsRoute
    NavTab.TRACKS -> TracksRoute
    NavTab.ARTISTS -> ArtistsRoute
    NavTab.PLAYLISTS -> PlaylistsRoute
    NavTab.FAVORITES -> FavoritesRoute
    NavTab.OFFLINE -> OfflineRoute
    NavTab.SEARCH -> SearchRoute
}

@Composable
fun WaveDromeApp(
    serverViewModel: ServerViewModel,
    libraryViewModel: LibraryViewModel,
    offlineViewModel: OfflineViewModel,
    playerViewModel: PlayerViewModel,
    settingsViewModel: SettingsViewModel
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val activeServer by serverViewModel.activeServer.collectAsStateWithLifecycle()
    val servers by serverViewModel.servers.collectAsStateWithLifecycle()
    val hasCheckedServer by serverViewModel.hasCheckedInitialServer.collectAsStateWithLifecycle()
    val serverFormState by serverViewModel.formState.collectAsStateWithLifecycle()

    val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()
    val storageStats by settingsViewModel.storageStats.collectAsStateWithLifecycle()
    val settingsToast by settingsViewModel.toastMessage.collectAsStateWithLifecycle()

    val showcaseState by libraryViewModel.showcaseState.collectAsStateWithLifecycle()
    val syncState by libraryViewModel.syncState.collectAsStateWithLifecycle()
    val isRefreshingShowcase by libraryViewModel.isRefreshingShowcase.collectAsStateWithLifecycle()
    val albumSort by libraryViewModel.albumSort.collectAsStateWithLifecycle()
    val albumsState by libraryViewModel.albumsState.collectAsStateWithLifecycle()
    val tracksFilter by libraryViewModel.tracksFilter.collectAsStateWithLifecycle()
    val genres by libraryViewModel.genres.collectAsStateWithLifecycle()
    val selectedGenre by libraryViewModel.selectedGenre.collectAsStateWithLifecycle()
    val tracksState by libraryViewModel.tracksState.collectAsStateWithLifecycle()
    val artistsState by libraryViewModel.artistsState.collectAsStateWithLifecycle()
    val playlistsState by libraryViewModel.playlistsState.collectAsStateWithLifecycle()
    val favoritesState by libraryViewModel.favoritesState.collectAsStateWithLifecycle()
    val searchQuery by libraryViewModel.searchQuery.collectAsStateWithLifecycle()
    val searchState by libraryViewModel.searchState.collectAsStateWithLifecycle()
    val albumDetailState by libraryViewModel.albumDetailState.collectAsStateWithLifecycle()
    val artistDetailState by libraryViewModel.artistDetailState.collectAsStateWithLifecycle()
    val playlistDetailState by libraryViewModel.playlistDetailState.collectAsStateWithLifecycle()
    val libraryMessage by libraryViewModel.snackbarMessage.collectAsStateWithLifecycle()

    val offlineAlbums by offlineViewModel.offlineAlbums.collectAsStateWithLifecycle()
    val completedOfflineTracks by offlineViewModel.completedTracks.collectAsStateWithLifecycle()
    val allOfflineEntries by offlineViewModel.allOfflineTracks.collectAsStateWithLifecycle()
    val offlineTrackStates by offlineViewModel.trackStates.collectAsStateWithLifecycle()
    val offlineAlbumProgress by offlineViewModel.albumProgress.collectAsStateWithLifecycle()
    val totalOfflineBytes by offlineViewModel.totalOfflineBytes.collectAsStateWithLifecycle()
    val offlineMessage by offlineViewModel.message.collectAsStateWithLifecycle()

    val playbackState by playerViewModel.playbackState.collectAsStateWithLifecycle()
    val lyricsState by playerViewModel.lyricsState.collectAsStateWithLifecycle()

    var showFullPlayer by remember { mutableStateOf(false) }
    var trackPendingPlaylist by remember { mutableStateOf<Track?>(null) }
    var askedNotificationPermission by remember { mutableStateOf(false) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* playback works even if denied */ }

    val hasActiveDownloads = offlineTrackStates.values.any {
        it.status == OfflineDownloadStatus.QUEUED || it.status == OfflineDownloadStatus.DOWNLOADING
    }

    LaunchedEffect(playbackState.currentTrack, hasActiveDownloads) {
        if ((playbackState.currentTrack != null || hasActiveDownloads) &&
            !askedNotificationPermission &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            askedNotificationPermission = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(libraryMessage) {
        libraryMessage?.let {
            snackbarHostState.showSnackbar(it)
            libraryViewModel.consumeSnackbar()
        }
    }
    LaunchedEffect(offlineMessage) {
        offlineMessage?.let {
            snackbarHostState.showSnackbar(it)
            offlineViewModel.consumeMessage()
        }
    }
    LaunchedEffect(settingsToast) {
        settingsToast?.let {
            snackbarHostState.showSnackbar(it)
            settingsViewModel.consumeToast()
        }
    }
    LaunchedEffect(playbackState.playbackError) {
        playbackState.playbackError?.let {
            snackbarHostState.showSnackbar(it)
            playerViewModel.clearError()
        }
    }

    if (!hasCheckedServer) {
        return
    }

    val startDestination: Any = if (activeServer != null) {
        preferences.visibleTabs.firstOrNull()?.toRouteObject() ?: HomeRoute
    } else {
        ServerSetupRoute(allowBack = false)
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val isOnServerSetup = currentDest?.hasRoute<ServerSetupRoute>() == true

    val showChromeNavigation = !isOnServerSetup && activeServer != null
    val navigateToTab: (NavTab) -> Unit = { tab ->
        navController.navigate(tab.toRouteObject()) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isTabSelected: (NavTab) -> Boolean = { tab ->
        when (tab) {
            NavTab.HOME -> currentDest?.hasRoute<HomeRoute>() == true
            NavTab.ALBUMS -> currentDest?.hasRoute<AlbumsRoute>() == true
            NavTab.TRACKS -> currentDest?.hasRoute<TracksRoute>() == true
            NavTab.ARTISTS -> currentDest?.hasRoute<ArtistsRoute>() == true
            NavTab.PLAYLISTS -> currentDest?.hasRoute<PlaylistsRoute>() == true
            NavTab.FAVORITES -> currentDest?.hasRoute<FavoritesRoute>() == true
            NavTab.OFFLINE -> currentDest?.hasRoute<OfflineRoute>() == true
            NavTab.SEARCH -> currentDest?.hasRoute<SearchRoute>() == true
        }
    }

    val coverProvider: (String?, String?) -> Any? = remember(activeServer) {
        { coverId, localPath -> libraryViewModel.resolveCoverModel(coverId, localPath) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Box(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxSize()) {
                if (useRail && showChromeNavigation) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        preferences.visibleTabs.forEach { tab ->
                            NavigationRailItem(
                                selected = isTabSelected(tab),
                                onClick = { navigateToTab(tab) },
                                icon = { Icon(tab.icon(), contentDescription = tab.displayLabel()) },
                                label = {
                                    Text(
                                        text = tab.displayLabel(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    containerColor = MaterialTheme.colorScheme.background,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    bottomBar = {
                        Column {
                            if (playbackState.currentTrack != null && !isOnServerSetup) {
                                FloatingMiniPlayer(
                                    state = playbackState,
                                    coverModel = coverProvider(
                                        playbackState.currentTrack?.coverArtId,
                                        playbackState.currentTrack?.localCoverPath
                                    ),
                                    onExpand = { showFullPlayer = true },
                                    onTogglePlayPause = { playerViewModel.togglePlayPause() },
                                    onSkipNext = { playerViewModel.skipNext() },
                                    modifier = if (!showChromeNavigation || useRail) {
                                        Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                                    } else {
                                        Modifier
                                    }
                                )
                            }
                            if (!useRail && showChromeNavigation) {
                                NavigationBar(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    windowInsets = WindowInsets.navigationBars
                                ) {
                                    preferences.visibleTabs.forEach { tab ->
                                        NavigationBarItem(
                                            selected = isTabSelected(tab),
                                            onClick = { navigateToTab(tab) },
                                            icon = { Icon(tab.icon(), contentDescription = tab.displayLabel()) },
                                            label = {
                                                Text(
                                                    text = tab.displayLabel(),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            modifier = Modifier.testTag("nav_tab_${tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = startDestination,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<ServerSetupRoute> { entry ->
                            val args = entry.toRoute<ServerSetupRoute>()
                            ServerSetupScreen(
                                formState = serverFormState,
                                canNavigateBack = args.allowBack,
                                offlineTracksCount = completedOfflineTracks.size,
                                onBack = { navController.popBackStack() },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onNameChange = serverViewModel::updateName,
                                onUrlChange = serverViewModel::updateBaseUrl,
                                onUsernameChange = serverViewModel::updateUsername,
                                onPasswordChange = serverViewModel::updatePassword,
                                onLegacyAuthChange = serverViewModel::updateLegacyAuth,
                                onConnect = {
                                    serverViewModel.testAndSaveServer {
                                        if (args.allowBack) {
                                            navController.popBackStack()
                                        } else {
                                            val firstTab = preferences.visibleTabs.firstOrNull()?.toRouteObject() ?: HomeRoute
                                            navController.navigate(firstTab) {
                                                popUpTo<ServerSetupRoute> { inclusive = true }
                                            }
                                        }
                                    }
                                }
                            )
                        }

                        composable<HomeRoute> {
                            ShowcaseScreen(
                                activeServer = activeServer,
                                servers = servers,
                                syncState = syncState,
                                showcaseState = showcaseState,
                                isRefreshing = isRefreshingShowcase,
                                offlineTracksCount = completedOfflineTracks.size,
                                albumProgressMap = offlineAlbumProgress,
                                coverModelProvider = coverProvider,
                                onRefresh = { libraryViewModel.loadShowcase(isPullRefresh = true) },
                                onForceSync = { libraryViewModel.forceSyncAll() },
                                onRefreshRandom = { libraryViewModel.refreshRandomAlbums() },
                                onPlayRandomMix = { libraryViewModel.playRandomMix() },
                                onPlayFavoritesMix = { libraryViewModel.playFavoritesMix() },
                                onAlbumClick = { navController.navigate(AlbumDetailRoute(it)) },
                                onOpenSearch = { navController.navigate(SearchRoute) },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                onSwitchServer = { serverViewModel.switchServer(it) },
                                onAddServer = {
                                    serverViewModel.startAddServer()
                                    navController.navigate(ServerSetupRoute(allowBack = true))
                                },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<AlbumsRoute> {
                            AlbumsTabScreen(
                                albumsState = albumsState,
                                selectedSort = albumSort,
                                viewMode = preferences.albumsViewMode,
                                albumProgressMap = offlineAlbumProgress,
                                coverModelProvider = coverProvider,
                                onSelectSort = libraryViewModel::setAlbumSort,
                                onToggleViewMode = settingsViewModel::toggleAlbumsViewMode,
                                onRetry = { libraryViewModel.loadAlbums() },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onAlbumClick = { navController.navigate(AlbumDetailRoute(it)) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<TracksRoute> {
                            TracksTabScreen(
                                tracksState = tracksState,
                                filterMode = tracksFilter,
                                genres = genres,
                                selectedGenre = selectedGenre,
                                currentTrackId = playbackState.currentTrack?.id,
                                trackStates = offlineTrackStates,
                                coverModelProvider = coverProvider,
                                onFilterChange = libraryViewModel::setTracksFilter,
                                onRetry = { libraryViewModel.loadTracks() },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                onPlayNext = playerViewModel::playNext,
                                onAddToQueue = playerViewModel::addToQueue,
                                onToggleStar = libraryViewModel::toggleStarTrack,
                                onRequestAddToPlaylist = { trackPendingPlaylist = it },
                                onDownloadTrack = offlineViewModel::downloadTrack,
                                onRemoveOfflineTrack = offlineViewModel::removeOfflineTrack,
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<ArtistsRoute> {
                            ArtistsTabScreen(
                                artistsState = artistsState,
                                coverModelProvider = coverProvider,
                                onLoadIfNeeded = { libraryViewModel.loadArtists() },
                                onRetry = { libraryViewModel.loadArtists() },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onArtistClick = { navController.navigate(ArtistDetailRoute(it)) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<PlaylistsRoute> {
                            PlaylistsTabScreen(
                                playlistsState = playlistsState,
                                viewMode = preferences.playlistsViewMode,
                                coverModelProvider = coverProvider,
                                onToggleViewMode = settingsViewModel::togglePlaylistsViewMode,
                                onRetry = { libraryViewModel.loadPlaylists() },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onPlaylistClick = { navController.navigate(PlaylistDetailRoute(it)) },
                                onCreatePlaylist = libraryViewModel::createPlaylist,
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<FavoritesRoute> {
                            FavoritesTabScreen(
                                favoritesState = favoritesState,
                                currentTrackId = playbackState.currentTrack?.id,
                                trackStates = offlineTrackStates,
                                albumProgressMap = offlineAlbumProgress,
                                coverModelProvider = coverProvider,
                                onRetry = { libraryViewModel.loadFavorites() },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                onPlayNext = playerViewModel::playNext,
                                onAddToQueue = playerViewModel::addToQueue,
                                onToggleStarTrack = libraryViewModel::toggleStarTrack,
                                onRequestAddToPlaylist = { trackPendingPlaylist = it },
                                onDownloadTrack = offlineViewModel::downloadTrack,
                                onRemoveOfflineTrack = offlineViewModel::removeOfflineTrack,
                                onAlbumClick = { navController.navigate(AlbumDetailRoute(it)) },
                                onArtistClick = { navController.navigate(ArtistDetailRoute(it)) },
                                onOpenSettings = { navController.navigate(SettingsRoute) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<OfflineRoute> {
                            val isOfflinePinnedTab = NavTab.OFFLINE in preferences.visibleTabs
                            OfflineScreen(
                                offlineAlbums = offlineAlbums,
                                completedTracks = completedOfflineTracks,
                                allOfflineEntries = allOfflineEntries,
                                trackStates = offlineTrackStates,
                                albumProgressMap = offlineAlbumProgress,
                                totalOfflineBytes = totalOfflineBytes,
                                currentTrackId = playbackState.currentTrack?.id,
                                coverModelProvider = coverProvider,
                                showBackButton = !isOfflinePinnedTab,
                                onBack = { navController.popBackStack() },
                                onAlbumClick = { albumId ->
                                    navController.navigate(AlbumDetailRoute(albumId, preferOffline = true))
                                },
                                onPlayTracks = { list, idx, shuffle ->
                                    playerViewModel.playTracks(list, idx, shuffle)
                                },
                                onPlayNext = playerViewModel::playNext,
                                onAddToQueue = playerViewModel::addToQueue,
                                onRemoveTrack = offlineViewModel::removeOfflineTrack,
                                onRemoveEntity = offlineViewModel::removeOfflineTrackEntity,
                                onRetryEntity = offlineViewModel::retryTrack,
                                bottomPadding = innerPadding
                            )
                        }

                        composable<SearchRoute> {
                            SearchTabScreen(
                                query = searchQuery,
                                searchState = searchState,
                                currentTrackId = playbackState.currentTrack?.id,
                                trackStates = offlineTrackStates,
                                albumProgressMap = offlineAlbumProgress,
                                coverModelProvider = coverProvider,
                                onQueryChange = libraryViewModel::onSearchQueryChange,
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onPlayTracks = { list, idx -> playerViewModel.playTracks(list, idx) },
                                onPlayNext = playerViewModel::playNext,
                                onAddToQueue = playerViewModel::addToQueue,
                                onToggleStarTrack = libraryViewModel::toggleStarTrack,
                                onRequestAddToPlaylist = { trackPendingPlaylist = it },
                                onDownloadTrack = offlineViewModel::downloadTrack,
                                onRemoveOfflineTrack = offlineViewModel::removeOfflineTrack,
                                onAlbumClick = { navController.navigate(AlbumDetailRoute(it)) },
                                onArtistClick = { navController.navigate(ArtistDetailRoute(it)) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<AlbumDetailRoute> { entry ->
                            val args = entry.toRoute<AlbumDetailRoute>()
                            AlbumDetailScreen(
                                albumId = args.albumId,
                                preferOffline = args.preferOffline,
                                state = albumDetailState,
                                currentTrackId = playbackState.currentTrack?.id,
                                trackStates = offlineTrackStates,
                                albumProgress = offlineAlbumProgress[args.albumId],
                                coverModelProvider = coverProvider,
                                onLoad = { libraryViewModel.loadAlbumDetail(args.albumId, args.preferOffline) },
                                onBack = { navController.popBackStack() },
                                onArtistClick = { navController.navigate(ArtistDetailRoute(it)) },
                                onPlayTracks = { list, idx, shuffle ->
                                    playerViewModel.playTracks(list, idx, shuffle)
                                },
                                onPlayNext = playerViewModel::playNext,
                                onAddToQueue = playerViewModel::addToQueue,
                                onToggleStarAlbum = libraryViewModel::toggleStarAlbum,
                                onToggleStarTrack = libraryViewModel::toggleStarTrack,
                                onRequestAddToPlaylist = { trackPendingPlaylist = it },
                                onDownloadAlbum = offlineViewModel::downloadAlbum,
                                onRemoveOfflineAlbum = { album ->
                                    offlineViewModel.removeOfflineAlbum(album.id, album.serverId, album.name)
                                },
                                onDownloadTrack = offlineViewModel::downloadTrack,
                                onRemoveOfflineTrack = offlineViewModel::removeOfflineTrack,
                                bottomPadding = innerPadding
                            )
                        }

                        composable<ArtistDetailRoute> { entry ->
                            val args = entry.toRoute<ArtistDetailRoute>()
                            ArtistDetailScreen(
                                artistId = args.artistId,
                                state = artistDetailState,
                                albumProgressMap = offlineAlbumProgress,
                                coverModelProvider = coverProvider,
                                onLoad = { libraryViewModel.loadArtistDetail(args.artistId) },
                                onBack = { navController.popBackStack() },
                                onAlbumClick = { navController.navigate(AlbumDetailRoute(it)) },
                                bottomPadding = innerPadding
                            )
                        }

                        composable<PlaylistDetailRoute> { entry ->
                            val args = entry.toRoute<PlaylistDetailRoute>()
                            PlaylistDetailScreen(
                                playlistId = args.playlistId,
                                state = playlistDetailState,
                                currentTrackId = playbackState.currentTrack?.id,
                                trackStates = offlineTrackStates,
                                coverModelProvider = coverProvider,
                                onLoad = { libraryViewModel.loadPlaylistDetail(args.playlistId) },
                                onBack = { navController.popBackStack() },
                                onPlayTracks = { list, idx, shuffle ->
                                    playerViewModel.playTracks(list, idx, shuffle)
                                },
                                onPlayNext = playerViewModel::playNext,
                                onAddToQueue = playerViewModel::addToQueue,
                                onToggleStarTrack = libraryViewModel::toggleStarTrack,
                                onDownloadTrack = offlineViewModel::downloadTrack,
                                onRemoveOfflineTrack = offlineViewModel::removeOfflineTrack,
                                bottomPadding = innerPadding
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                preferences = preferences,
                                storageStats = storageStats,
                                servers = servers,
                                activeServerId = activeServer?.id,
                                onBack = { navController.popBackStack() },
                                onOpenNavCustomizer = { navController.navigate(NavCustomizerRoute) },
                                onOpenOffline = { navController.navigate(OfflineRoute) },
                                onRefreshStorage = settingsViewModel::refreshCacheStats,
                                onRollingCacheEnabledChange = settingsViewModel::setRollingCacheEnabled,
                                onRollingCacheSizeGbChange = settingsViewModel::setRollingCacheSizeGb,
                                onClearRollingCache = settingsViewModel::clearRollingCache,
                                onClearAllOffline = settingsViewModel::clearAllOffline,
                                onThemeModeChange = settingsViewModel::setThemeMode,
                                onDynamicColorChange = settingsViewModel::setUseDynamicColor,
                                onAudioQualityChange = settingsViewModel::setAudioQuality,
                                onScrobbleChange = settingsViewModel::setScrobbleEnabled,
                                onGeniusApiTokenChange = settingsViewModel::setGeniusApiToken,
                                onSwitchServer = serverViewModel::switchServer,
                                onAddServer = {
                                    serverViewModel.startAddServer()
                                    navController.navigate(ServerSetupRoute(allowBack = true))
                                },
                                onEditServer = { profile ->
                                    serverViewModel.startEditServer(profile)
                                    navController.navigate(ServerSetupRoute(allowBack = true))
                                },
                                onDeleteServer = serverViewModel::deleteServer,
                                bottomPadding = innerPadding
                            )
                        }

                        composable<NavCustomizerRoute> {
                            BottomBarCustomizerScreen(
                                visibleTabs = preferences.visibleTabs,
                                onBack = { navController.popBackStack() },
                                onToggleTab = settingsViewModel::toggleTab,
                                onMoveUp = settingsViewModel::moveTabUp,
                                onMoveDown = settingsViewModel::moveTabDown,
                                onReset = settingsViewModel::resetTabs,
                                bottomPadding = innerPadding
                            )
                        }
                    }
                }
            }

            // Full-screen expressive player overlay
            AnimatedVisibility(
                visible = showFullPlayer && playbackState.currentTrack != null,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                BackHandler { showFullPlayer = false }
                FullPlayerModal(
                    state = playbackState,
                    lyricsState = lyricsState,
                    geniusUrl = playbackState.currentTrack?.let { playerViewModel.geniusUrlFor(it) }.orEmpty(),
                    hasGeniusToken = preferences.geniusApiToken.isNotBlank(),
                    audioQuality = preferences.audioQuality,
                    activeServerName = activeServer?.name,
                    coverModelProvider = coverProvider,
                    offlineTrackState = playbackState.currentTrack?.let { offlineTrackStates[it.id] },
                    onDismiss = { showFullPlayer = false },
                    onLoadLyrics = playerViewModel::loadLyricsForCurrentTrack,
                    onTogglePlayPause = playerViewModel::togglePlayPause,
                    onSkipPrevious = playerViewModel::skipPrevious,
                    onSkipNext = playerViewModel::skipNext,
                    onSeekTo = playerViewModel::seekTo,
                    onToggleShuffle = playerViewModel::toggleShuffle,
                    onCycleRepeat = playerViewModel::cycleRepeatMode,
                    onToggleStar = libraryViewModel::toggleStarTrack,
                    onDownloadOffline = offlineViewModel::downloadTrack,
                    onRemoveOffline = offlineViewModel::removeOfflineTrack,
                    onSelectQueueItem = playerViewModel::playQueueItemAt,
                    onRemoveQueueItem = playerViewModel::removeQueueItemAt,
                    onClearQueue = playerViewModel::clearQueue
                )
            }

            trackPendingPlaylist?.let { pendingTrack ->
                val availablePlaylists = (playlistsState as? UiState.Success)?.data.orEmpty()
                AddToPlaylistDialog(
                    playlists = availablePlaylists,
                    track = pendingTrack,
                    onSelectPlaylist = { playlist ->
                        libraryViewModel.addTrackToPlaylist(playlist.id, playlist.name, pendingTrack)
                        trackPendingPlaylist = null
                    },
                    onDismiss = { trackPendingPlaylist = null }
                )
            }
        }
    }
}
