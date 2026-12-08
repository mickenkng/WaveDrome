package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.Album
import com.example.model.AlbumSortType
import com.example.model.Artist
import com.example.model.CatalogViewMode
import com.example.model.OfflineAlbumProgress
import com.example.model.OfflineTrackState
import com.example.model.Playlist
import com.example.model.SearchResults
import com.example.model.StarredCollection
import com.example.model.Track
import com.example.model.UiState
import com.example.model.formatDuration
import com.example.ui.components.AlbumCard
import com.example.ui.components.CoverArtImage
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingShimmerList
import com.example.ui.components.TrackRow
import com.example.viewmodel.TracksFilterMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumsTabScreen(
    albumsState: UiState<List<Album>>,
    selectedSort: AlbumSortType,
    viewMode: CatalogViewMode,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    coverModelProvider: (String?, String?) -> Any?,
    onSelectSort: (AlbumSortType) -> Unit,
    onToggleViewMode: () -> Unit,
    onRetry: () -> Unit,
    onOpenOffline: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Альбомы", style = MaterialTheme.typography.headlineSmall) },
            actions = {
                IconButton(
                    onClick = onToggleViewMode,
                    modifier = Modifier.testTag("albums_toggle_view_mode")
                ) {
                    Icon(
                        imageVector = if (viewMode == CatalogViewMode.GRID) {
                            Icons.AutoMirrored.Rounded.ViewList
                        } else {
                            Icons.Rounded.GridView
                        },
                        contentDescription = if (viewMode == CatalogViewMode.GRID) {
                            "Показать списком"
                        } else {
                            "Показать сеткой"
                        }
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(AlbumSortType.entries) { sort ->
                FilterChip(
                    selected = sort == selectedSort,
                    onClick = { onSelectSort(sort) },
                    label = { Text(sort.label) },
                    shape = CircleShape,
                    modifier = Modifier.testTag("album_sort_${sort.apiType}")
                )
            }
        }

        when (albumsState) {
            is UiState.Loading -> LoadingShimmerList(count = 7)
            is UiState.Error -> ErrorStateView(
                message = albumsState.message,
                onRetry = onRetry,
                onOpenOffline = onOpenOffline
            )
            is UiState.Success -> {
                if (albumsState.data.isEmpty()) {
                    EmptyStateView(
                        title = "Альбомы не найдены",
                        subtitle = "Попробуйте выбрать другую категорию сортировки"
                    )
                } else if (viewMode == CatalogViewMode.GRID) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albumsState.data, key = { it.id }) { album ->
                            AlbumCard(
                                album = album,
                                coverModel = coverModelProvider(album.coverArtId, album.localCoverPath),
                                offlineProgress = albumProgressMap[album.id],
                                onClick = { onAlbumClick(album.id) }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(albumsState.data, key = { it.id }) { album ->
                            AlbumListRow(
                                album = album,
                                coverModel = coverModelProvider(album.coverArtId, album.localCoverPath),
                                offlineProgress = albumProgressMap[album.id],
                                onClick = { onAlbumClick(album.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumListRow(
    album: Album,
    coverModel: Any?,
    offlineProgress: OfflineAlbumProgress?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("album_list_row_${album.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(10.dp)
        ) {
            CoverArtImage(
                model = coverModel,
                contentDescription = album.name,
                modifier = Modifier.size(62.dp),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = album.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaParts = buildList {
                    album.year?.takeIf { it > 0 }?.let { add(it.toString()) }
                    if (album.songCount > 0) add("${album.songCount} треков")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (offlineProgress != null && offlineProgress.hasAnySaved) {
                Spacer(Modifier.width(8.dp))
                when {
                    offlineProgress.isDownloading -> {
                        CircularProgressIndicator(
                            progress = { offlineProgress.progressFraction },
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    offlineProgress.isFullySaved -> {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = "Сохранено офлайн",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TracksTabScreen(
    tracksState: UiState<List<Track>>,
    filterMode: TracksFilterMode,
    genres: List<String>,
    selectedGenre: String?,
    currentTrackId: String?,
    trackStates: Map<String, OfflineTrackState>,
    coverModelProvider: (String?, String?) -> Any?,
    onFilterChange: (TracksFilterMode, String?) -> Unit,
    onRetry: () -> Unit,
    onOpenOffline: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleStar: (Track) -> Unit,
    onRequestAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Треки", style = MaterialTheme.typography.headlineSmall) },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(TracksFilterMode.entries) { mode ->
                FilterChip(
                    selected = mode == filterMode,
                    onClick = { onFilterChange(mode, selectedGenre) },
                    label = { Text(mode.label) },
                    shape = CircleShape,
                    modifier = Modifier.testTag("tracks_filter_${mode.name.lowercase()}")
                )
            }
        }

        if (filterMode == TracksFilterMode.GENRE && genres.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(genres) { genre ->
                    FilterChip(
                        selected = genre == selectedGenre,
                        onClick = { onFilterChange(TracksFilterMode.GENRE, genre) },
                        label = { Text(genre) },
                        shape = CircleShape
                    )
                }
            }
        }

        when (tracksState) {
            is UiState.Loading -> LoadingShimmerList(count = 8)
            is UiState.Error -> ErrorStateView(
                message = tracksState.message,
                onRetry = onRetry,
                onOpenOffline = onOpenOffline
            )
            is UiState.Success -> {
                if (tracksState.data.isEmpty()) {
                    EmptyStateView(
                        title = "Треков пока нет",
                        subtitle = "Выберите другой фильтр или добавьте музыку на сервер"
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 6.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(tracksState.data, key = { _, t -> t.id }) { index, track ->
                            TrackRow(
                                track = track,
                                coverModel = coverModelProvider(track.coverArtId, track.localCoverPath),
                                isCurrentTrack = track.id == currentTrackId,
                                offlineState = trackStates[track.id],
                                onClick = { onPlayTracks(tracksState.data, index) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onToggleStar = { onToggleStar(track) },
                                onAddToPlaylist = { onRequestAddToPlaylist(track) },
                                onDownloadOffline = { onDownloadTrack(track) },
                                onRemoveOffline = { onRemoveOfflineTrack(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistsTabScreen(
    artistsState: UiState<List<Artist>>,
    coverModelProvider: (String?, String?) -> Any?,
    onLoadIfNeeded: () -> Unit,
    onRetry: () -> Unit,
    onOpenOffline: () -> Unit,
    onArtistClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues
) {
    LaunchedEffect(Unit) {
        if (artistsState is UiState.Loading) onLoadIfNeeded()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Исполнители", style = MaterialTheme.typography.headlineSmall) },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        when (artistsState) {
            is UiState.Loading -> LoadingShimmerList(count = 8)
            is UiState.Error -> ErrorStateView(
                message = artistsState.message,
                onRetry = onRetry,
                onOpenOffline = onOpenOffline
            )
            is UiState.Success -> {
                if (artistsState.data.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.Person,
                        title = "Исполнители не найдены",
                        subtitle = "Проверьте библиотеку на вашем сервере"
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 4.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(artistsState.data, key = { it.id }) { artist ->
                            ArtistRowCard(
                                artist = artist,
                                coverModel = coverModelProvider(artist.coverArtId, null),
                                onClick = { onArtistClick(artist.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ArtistRowCard(
    artist: Artist,
    coverModel: Any?,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("artist_row_${artist.id}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            CoverArtImage(
                model = coverModel,
                contentDescription = artist.name,
                modifier = Modifier.size(52.dp),
                shape = CircleShape
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artist.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Альбомов: ${artist.albumCount}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsTabScreen(
    playlistsState: UiState<List<Playlist>>,
    viewMode: CatalogViewMode,
    coverModelProvider: (String?, String?) -> Any?,
    onToggleViewMode: () -> Unit,
    onRetry: () -> Unit,
    onOpenOffline: () -> Unit,
    onPlaylistClick: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues
) {
    var showCreateDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Плейлисты", style = MaterialTheme.typography.headlineSmall) },
                actions = {
                    IconButton(
                        onClick = onToggleViewMode,
                        modifier = Modifier.testTag("playlists_toggle_view_mode")
                    ) {
                        Icon(
                            imageVector = if (viewMode == CatalogViewMode.GRID) {
                                Icons.AutoMirrored.Rounded.ViewList
                            } else {
                                Icons.Rounded.GridView
                            },
                            contentDescription = if (viewMode == CatalogViewMode.GRID) {
                                "Показать списком"
                            } else {
                                "Показать сеткой"
                            }
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )

            when (playlistsState) {
                is UiState.Loading -> LoadingShimmerList(count = 6)
                is UiState.Error -> ErrorStateView(
                    message = playlistsState.message,
                    onRetry = onRetry,
                    onOpenOffline = onOpenOffline
                )
                is UiState.Success -> {
                    if (playlistsState.data.isEmpty()) {
                        EmptyStateView(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            title = "Плейлистов пока нет",
                            subtitle = "Создайте новый плейлист, нажав кнопку «+»",
                            actionLabel = "Создать плейлист",
                            onAction = { showCreateDialog = true }
                        )
                    } else if (viewMode == CatalogViewMode.LIST) {
                        LazyColumn(
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 6.dp,
                                bottom = bottomPadding.calculateBottomPadding() + 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(playlistsState.data, key = { it.id }) { playlist ->
                                Surface(
                                    shape = RoundedCornerShape(22.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlaylistClick(playlist.id) }
                                        .testTag("playlist_card_${playlist.id}")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        CoverArtImage(
                                            model = coverModelProvider(playlist.coverArtId, null),
                                            contentDescription = playlist.name,
                                            modifier = Modifier.size(60.dp),
                                            shape = RoundedCornerShape(16.dp)
                                        )
                                        Spacer(Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = "${playlist.songCount} треков • ${formatDuration(playlist.durationSec)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 156.dp),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = bottomPadding.calculateBottomPadding() + 92.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(playlistsState.data, key = { it.id }) { playlist ->
                                PlaylistGridCard(
                                    playlist = playlist,
                                    coverModel = coverModelProvider(playlist.coverArtId, null),
                                    onClick = { onPlaylistClick(playlist.id) }
                                )
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showCreateDialog = true },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = bottomPadding.calculateBottomPadding() + 16.dp)
                .testTag("create_playlist_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Создать плейлист")
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Новый плейлист") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    label = { Text("Название") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName)
                            newPlaylistName = ""
                            showCreateDialog = false
                        }
                    },
                    shape = CircleShape
                ) {
                    Text("Создать")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun PlaylistGridCard(
    playlist: Playlist,
    coverModel: Any?,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("playlist_grid_card_${playlist.id}")
    ) {
        CoverArtImage(
            model = coverModel,
            contentDescription = playlist.name,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            shape = RoundedCornerShape(24.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = playlist.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${playlist.songCount} треков • ${formatDuration(playlist.durationSec)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesTabScreen(
    favoritesState: UiState<StarredCollection>,
    currentTrackId: String?,
    trackStates: Map<String, OfflineTrackState>,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    coverModelProvider: (String?, String?) -> Any?,
    onRetry: () -> Unit,
    onOpenOffline: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleStarTrack: (Track) -> Unit,
    onRequestAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onOpenSettings: () -> Unit,
    bottomPadding: PaddingValues
) {
    var selectedSegment by remember { mutableIntStateOf(0) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Избранное", style = MaterialTheme.typography.headlineSmall) },
            actions = {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            listOf("Треки", "Альбомы", "Артисты").forEachIndexed { idx, label ->
                FilterChip(
                    selected = selectedSegment == idx,
                    onClick = { selectedSegment = idx },
                    label = { Text(label) },
                    shape = CircleShape
                )
            }
        }

        when (favoritesState) {
            is UiState.Loading -> LoadingShimmerList(count = 7)
            is UiState.Error -> ErrorStateView(
                message = favoritesState.message,
                onRetry = onRetry,
                onOpenOffline = onOpenOffline
            )
            is UiState.Success -> {
                val data = favoritesState.data
                when (selectedSegment) {
                    0 -> {
                        if (data.tracks.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Rounded.FavoriteBorder,
                                title = "Нет избранных треков",
                                subtitle = "Отмечайте любимые треки сердечком — они появятся здесь"
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 4.dp,
                                    bottom = bottomPadding.calculateBottomPadding() + 24.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(data.tracks, key = { _, t -> t.id }) { index, track ->
                                    TrackRow(
                                        track = track,
                                        coverModel = coverModelProvider(track.coverArtId, track.localCoverPath),
                                        isCurrentTrack = track.id == currentTrackId,
                                        offlineState = trackStates[track.id],
                                        onClick = { onPlayTracks(data.tracks, index) },
                                        onPlayNext = { onPlayNext(track) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        onToggleStar = { onToggleStarTrack(track) },
                                        onAddToPlaylist = { onRequestAddToPlaylist(track) },
                                        onDownloadOffline = { onDownloadTrack(track) },
                                        onRemoveOffline = { onRemoveOfflineTrack(track) }
                                    )
                                }
                            }
                        }
                    }

                    1 -> {
                        if (data.albums.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Rounded.FavoriteBorder,
                                title = "Нет избранных альбомов",
                                subtitle = "Добавляйте альбомы в избранное с экрана альбома"
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 156.dp),
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = bottomPadding.calculateBottomPadding() + 24.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(data.albums, key = { it.id }) { album ->
                                    AlbumCard(
                                        album = album,
                                        coverModel = coverModelProvider(album.coverArtId, album.localCoverPath),
                                        offlineProgress = albumProgressMap[album.id],
                                        onClick = { onAlbumClick(album.id) }
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        if (data.artists.isEmpty()) {
                            EmptyStateView(
                                icon = Icons.Rounded.FavoriteBorder,
                                title = "Нет избранных артистов",
                                subtitle = "Здесь отображаются избранные исполнители с вашего сервера"
                            )
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(
                                    start = 16.dp,
                                    end = 16.dp,
                                    top = 8.dp,
                                    bottom = bottomPadding.calculateBottomPadding() + 24.dp
                                ),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(data.artists, key = { it.id }) { artist ->
                                    ArtistRowCard(
                                        artist = artist,
                                        coverModel = coverModelProvider(artist.coverArtId, null),
                                        onClick = { onArtistClick(artist.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchTabScreen(
    query: String,
    searchState: UiState<SearchResults>,
    currentTrackId: String?,
    trackStates: Map<String, OfflineTrackState>,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    coverModelProvider: (String?, String?) -> Any?,
    onQueryChange: (String) -> Unit,
    onOpenOffline: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleStarTrack: (Track) -> Unit,
    onRequestAddToPlaylist: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    bottomPadding: PaddingValues
) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Поиск", style = MaterialTheme.typography.headlineSmall) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Трек, альбом или исполнитель…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Очистить")
                    }
                }
            },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("search_input")
        )

        when (searchState) {
            is UiState.Loading -> LoadingShimmerList(count = 6)
            is UiState.Error -> ErrorStateView(
                message = searchState.message,
                onRetry = { onQueryChange(query) },
                onOpenOffline = onOpenOffline
            )
            is UiState.Success -> {
                val results = searchState.data
                if (query.isBlank()) {
                    EmptyStateView(
                        icon = Icons.Rounded.Search,
                        title = "Поиск по медиатеке",
                        subtitle = "Введите название трека, альбома или исполнителя на сервере"
                    )
                } else if (results.isEmpty) {
                    EmptyStateView(
                        icon = Icons.Rounded.Search,
                        title = "Ничего не найдено",
                        subtitle = "По запросу «$query» нет совпадений"
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            top = 8.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (results.artists.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Исполнители",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                            items(results.artists.take(5), key = { "sa_${it.id}" }) { artist ->
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    ArtistRowCard(
                                        artist = artist,
                                        coverModel = coverModelProvider(artist.coverArtId, null),
                                        onClick = { onArtistClick(artist.id) }
                                    )
                                }
                            }
                        }

                        if (results.albums.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Альбомы",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                            item {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    items(results.albums, key = { "sal_${it.id}" }) { album ->
                                        AlbumCard(
                                            album = album,
                                            coverModel = coverModelProvider(album.coverArtId, album.localCoverPath),
                                            offlineProgress = albumProgressMap[album.id],
                                            onClick = { onAlbumClick(album.id) },
                                            cardWidth = 148.dp
                                        )
                                    }
                                }
                            }
                        }

                        if (results.tracks.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Треки",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                            itemsIndexed(results.tracks, key = { _, t -> "st_${t.id}" }) { index, track ->
                                Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                                    TrackRow(
                                        track = track,
                                        coverModel = coverModelProvider(track.coverArtId, track.localCoverPath),
                                        isCurrentTrack = track.id == currentTrackId,
                                        offlineState = trackStates[track.id],
                                        onClick = { onPlayTracks(results.tracks, index) },
                                        onPlayNext = { onPlayNext(track) },
                                        onAddToQueue = { onAddToQueue(track) },
                                        onToggleStar = { onToggleStarTrack(track) },
                                        onAddToPlaylist = { onRequestAddToPlaylist(track) },
                                        onDownloadOffline = { onDownloadTrack(track) },
                                        onRemoveOffline = { onRemoveOfflineTrack(track) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
