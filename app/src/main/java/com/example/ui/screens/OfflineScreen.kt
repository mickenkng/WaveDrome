package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.OfflineTrackEntity
import com.example.model.Album
import com.example.model.OfflineAlbumProgress
import com.example.model.OfflineDownloadStatus
import com.example.model.OfflineTrackState
import com.example.model.Track
import com.example.model.formatBytes
import com.example.ui.components.AlbumCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.TrackRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OfflineScreen(
    offlineAlbums: List<Album>,
    completedTracks: List<Track>,
    allOfflineEntries: List<OfflineTrackEntity>,
    trackStates: Map<String, OfflineTrackState>,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    totalOfflineBytes: Long,
    currentTrackId: String?,
    coverModelProvider: (String?, String?) -> Any?,
    showBackButton: Boolean,
    onBack: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onPlayTracks: (List<Track>, Int, Boolean) -> Unit,
    onPlayNext: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onRemoveTrack: (Track) -> Unit,
    onRemoveEntity: (OfflineTrackEntity) -> Unit,
    onRetryEntity: (OfflineTrackEntity) -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    var selectedSegment by remember { mutableIntStateOf(0) } // 0 = Альбомы, 1 = Треки, 2 = Загрузки
    val activeOrFailed = remember(allOfflineEntries) {
        allOfflineEntries.filter {
            it.status != OfflineDownloadStatus.COMPLETED.name
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Офлайн-музыка",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            navigationIcon = {
                if (showBackButton) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("offline_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        // Summary storage card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "${completedTracks.size} треков • ${offlineAlbums.size} альбомов",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Доступно без связи с сервером • ${formatBytes(totalOfflineBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (completedTracks.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onPlayTracks(completedTracks, 0, false) },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_play_all_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Слушать все")
                        }
                        FilledTonalButton(
                            onClick = { onPlayTracks(completedTracks, 0, true) },
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_shuffle_all_button")
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Перемешать")
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            FilterChip(
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                label = { Text("Альбомы (${offlineAlbums.size})") },
                shape = CircleShape,
                modifier = Modifier.testTag("offline_segment_albums")
            )
            FilterChip(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                label = { Text("Треки (${completedTracks.size})") },
                shape = CircleShape,
                modifier = Modifier.testTag("offline_segment_tracks")
            )
            if (activeOrFailed.isNotEmpty()) {
                FilterChip(
                    selected = selectedSegment == 2,
                    onClick = { selectedSegment = 2 },
                    label = { Text("Загрузки (${activeOrFailed.size})") },
                    shape = CircleShape,
                    modifier = Modifier.testTag("offline_segment_queue")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        when (selectedSegment) {
            0 -> {
                if (offlineAlbums.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.OfflinePin,
                        title = "Нет сохраненных альбомов",
                        subtitle = "Откройте любой альбом и нажмите «Скачать альбом», чтобы слушать его без подключения к серверу"
                    )
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 156.dp),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 6.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(offlineAlbums, key = { "${it.serverId}_${it.id}" }) { album ->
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

            1 -> {
                if (completedTracks.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Rounded.OfflinePin,
                        title = "Нет сохраненных треков",
                        subtitle = "Скачивайте треки через меню ⋮ — они хранятся отдельно и не занимают кольцевой кэш"
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 4.dp,
                            bottom = bottomPadding.calculateBottomPadding() + 24.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(completedTracks, key = { _, t -> "${t.serverId}_${t.id}" }) { index, track ->
                            TrackRow(
                                track = track,
                                coverModel = coverModelProvider(track.coverArtId, track.localCoverPath),
                                isCurrentTrack = track.id == currentTrackId,
                                offlineState = trackStates[track.id],
                                onClick = { onPlayTracks(completedTracks, index, false) },
                                onPlayNext = { onPlayNext(track) },
                                onAddToQueue = { onAddToQueue(track) },
                                onRemoveOffline = { onRemoveTrack(track) }
                            )
                        }
                    }
                }
            }

            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 6.dp,
                        bottom = bottomPadding.calculateBottomPadding() + 24.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(activeOrFailed, key = { it.trackKey }) { entity ->
                        val isFailed = entity.status == OfflineDownloadStatus.FAILED.name
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entity.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isFailed) {
                                                entity.errorMessage ?: "Ошибка загрузки"
                                            } else if (entity.status == OfflineDownloadStatus.QUEUED.name) {
                                                "В очереди • ${entity.artist}"
                                            } else {
                                                "Загрузка ${(entity.progress * 100).toInt()}% • ${entity.artist}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isFailed) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (isFailed) {
                                        IconButton(onClick = { onRetryEntity(entity) }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Повторить загрузку")
                                        }
                                    }
                                    IconButton(onClick = { onRemoveEntity(entity) }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Отменить")
                                    }
                                }
                                if (!isFailed) {
                                    Spacer(Modifier.height(8.dp))
                                    LinearProgressIndicator(
                                        progress = { entity.progress.coerceIn(0.05f, 1f) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                } else {
                                    Spacer(Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = "Нажмите повтор для повторной загрузки",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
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
}
