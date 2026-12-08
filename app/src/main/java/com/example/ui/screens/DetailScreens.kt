package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.Album
import com.example.model.AlbumDetail
import com.example.model.ArtistDetail
import com.example.model.OfflineAlbumProgress
import com.example.model.OfflineTrackState
import com.example.model.PlaylistDetail
import com.example.model.Track
import com.example.model.UiState
import com.example.model.formatDuration
import com.example.ui.components.AlbumCard
import com.example.ui.components.CoverArtImage
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingShimmerList
import com.example.ui.components.TrackRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlbumDetailScreen(
    albumId: String,
    preferOffline: Boolean,
    state: UiState<AlbumDetail>,
    currentTrackId: String?,
    trackStates: Map<String, OfflineTrackState>,
    albumProgress: OfflineAlbumProgress?,
    coverModelProvider: (String?, String?) -> Any?,
    onLoad: () -> Unit,
    onBack: () -> Unit,
    onArtistClick: (String) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleStarAlbum: (Album) -> Unit,
    onToggleStarTrack: (Track) -> Unit,
    onRequestAddToPlaylist: (Track) -> Unit,
    onDownloadAlbum: (Album, List<Track>) -> Unit,
    onRemoveOfflineAlbum: (Album) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    bottomPadding: PaddingValues
) {
    LaunchedEffect(albumId, preferOffline) {
        onLoad()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Альбом", style = MaterialTheme.typography.titleLarge) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("album_detail_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        when (state) {
            is UiState.Loading -> LoadingShimmerList(count = 7)
            is UiState.Error -> ErrorStateView(message = state.message, onRetry = onLoad)
            is UiState.Success -> {
                val album = state.data.album
                val tracks = state.data.tracks
                val isFullySaved = albumProgress?.isFullySaved == true
                val isDownloading = albumProgress?.isDownloading == true

                LazyColumn(
                    contentPadding = PaddingValues(
                        bottom = bottomPadding.calculateBottomPadding() + 28.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 8.dp)
                        ) {
                            CoverArtImage(
                                model = coverModelProvider(album.coverArtId, album.localCoverPath),
                                contentDescription = album.name,
                                modifier = Modifier.size(230.dp),
                                shape = RoundedCornerShape(30.dp)
                            )
                            Spacer(Modifier.height(18.dp))
                            Text(
                                text = album.name,
                                style = MaterialTheme.typography.headlineMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                onClick = { if (album.artistId.isNotBlank()) onArtistClick(album.artistId) }
                            ) {
                                Text(
                                    text = album.artist,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            val meta = buildList {
                                album.year?.takeIf { it > 0 }?.let { add(it.toString()) }
                                album.genre?.takeIf { it.isNotBlank() }?.let { add(it) }
                                add("${tracks.size} треков")
                                val dur = tracks.sumOf { it.durationSec }.takeIf { it > 0 } ?: album.durationSec
                                if (dur > 0) add(formatDuration(dur))
                            }.joinToString(" • ")
                            Text(
                                text = meta,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )

                            Spacer(Modifier.height(18.dp))

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onPlayTracks(tracks, 0, false) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("album_play_button")
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Слушать")
                                }
                                FilledTonalButton(
                                    onClick = { onPlayTracks(tracks, 0, true) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(50.dp)
                                        .testTag("album_shuffle_button")
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Перемешать")
                                }
                                FilledTonalIconButton(
                                    onClick = { onToggleStarAlbum(album) },
                                    modifier = Modifier
                                        .size(50.dp)
                                        .testTag("album_star_button")
                                ) {
                                    Icon(
                                        imageVector = if (album.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = "В избранное",
                                        tint = if (album.starred) {
                                            MaterialTheme.colorScheme.tertiary
                                        } else {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // Dedicated Save Offline Album control
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                if (isDownloading && albumProgress != null) {
                                    FilledTonalButton(
                                        onClick = { onRemoveOfflineAlbum(album) },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("album_downloading_button")
                                    ) {
                                        CircularProgressIndicator(
                                            progress = { albumProgress.progressFraction.coerceIn(0.1f, 1f) },
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Загрузка ${albumProgress.completedTracks} / ${albumProgress.totalTracks} • Отменить")
                                    }
                                } else if (isFullySaved) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.tertiaryContainer,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center,
                                            modifier = Modifier.fillMaxSize()
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.OfflinePin,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(
                                                text = "Альбом сохранен офлайн",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                    FilledTonalIconButton(
                                        onClick = { onRemoveOfflineAlbum(album) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("album_remove_offline_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Удалить альбом из офлайна"
                                        )
                                    }
                                } else {
                                    FilledTonalButton(
                                        onClick = { onDownloadAlbum(album, tracks) },
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("album_download_offline_button")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Скачать альбом офлайн")
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    itemsIndexed(tracks, key = { _, t -> t.id }) { index, track ->
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                            TrackRow(
                                track = track,
                                coverModel = coverModelProvider(track.coverArtId, track.localCoverPath),
                                isCurrentTrack = track.id == currentTrackId,
                                offlineState = trackStates[track.id],
                                trackIndexNumber = track.trackNumber.takeIf { it > 0 } ?: (index + 1),
                                onClick = { onPlayTracks(tracks, index, false) },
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArtistDetailScreen(
    artistId: String,
    state: UiState<ArtistDetail>,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    coverModelProvider: (String?, String?) -> Any?,
    onLoad: () -> Unit,
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    bottomPadding: PaddingValues
) {
    LaunchedEffect(artistId) { onLoad() }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                val title = (state as? UiState.Success)?.data?.artist?.name ?: "Исполнитель"
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        when (state) {
            is UiState.Loading -> LoadingShimmerList(count = 6)
            is UiState.Error -> ErrorStateView(message = state.message, onRetry = onLoad)
            is UiState.Success -> {
                val albums = state.data.albums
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
                    items(albums, key = { it.id }) { album ->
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
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistDetailScreen(
    playlistId: String,
    state: UiState<PlaylistDetail>,
    currentTrackId: String?,
    trackStates: Map<String, OfflineTrackState>,
    coverModelProvider: (String?, String?) -> Any?,
    onLoad: () -> Unit,
    onBack: () -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onToggleStarTrack: (Track) -> Unit,
    onDownloadTrack: (Track) -> Unit,
    onRemoveOfflineTrack: (Track) -> Unit,
    bottomPadding: PaddingValues
) {
    LaunchedEffect(playlistId) { onLoad() }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                val title = (state as? UiState.Success)?.data?.playlist?.name ?: "Плейлист"
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        when (state) {
            is UiState.Loading -> LoadingShimmerList(count = 6)
            is UiState.Error -> ErrorStateView(message = state.message, onRetry = onLoad)
            is UiState.Success -> {
                val playlist = state.data.playlist
                val tracks = state.data.tracks
                LazyColumn(
                    contentPadding = PaddingValues(bottom = bottomPadding.calculateBottomPadding() + 28.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 10.dp)
                        ) {
                            CoverArtImage(
                                model = coverModelProvider(playlist.coverArtId, null),
                                contentDescription = playlist.name,
                                modifier = Modifier.size(196.dp),
                                shape = RoundedCornerShape(28.dp)
                            )
                            Spacer(Modifier.height(14.dp))
                            Text(playlist.name, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${tracks.size} треков • ${formatDuration(playlist.durationSec)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(16.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = { onPlayTracks(tracks, 0, false) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Слушать")
                                }
                                FilledTonalButton(
                                    onClick = { onPlayTracks(tracks, 0, true) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Перемешать")
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }

                    itemsIndexed(tracks, key = { idx, t -> "${t.id}_$idx" }) { index, track ->
                        Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)) {
                            TrackRow(
                                track = track,
                                coverModel = coverModelProvider(track.coverArtId, track.localCoverPath),
                                isCurrentTrack = track.id == currentTrackId,
                                offlineState = trackStates[track.id],
                                onClick = { onPlayTracks(tracks, index, false) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onToggleStar = { onToggleStarTrack(track) },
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
