package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.ServerProfileEntity
import com.example.model.Album
import com.example.model.ConnectionStatus
import com.example.model.OfflineAlbumProgress
import com.example.model.ServerSyncState
import com.example.model.ShowcaseData
import com.example.model.UiState
import com.example.model.formatRelativeSyncTime
import com.example.ui.components.AlbumCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ErrorStateView
import com.example.ui.components.LoadingShimmerCarousel
import com.example.ui.theme.StatusOnlineColor
import com.example.ui.theme.StatusSyncingColor
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShowcaseScreen(
    activeServer: ServerProfileEntity?,
    servers: List<ServerProfileEntity>,
    syncState: ServerSyncState,
    showcaseState: UiState<ShowcaseData>,
    isRefreshing: Boolean,
    offlineTracksCount: Int,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    coverModelProvider: (String?, String?) -> Any?,
    onRefresh: () -> Unit,
    onForceSync: () -> Unit,
    onRefreshRandom: () -> Unit,
    onPlayRandomMix: () -> Unit,
    onPlayFavoritesMix: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchServer: (Long) -> Unit,
    onAddServer: () -> Unit,
    bottomPadding: PaddingValues = PaddingValues(0.dp)
) {
    var showServerSheet by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = "WaveDrome",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (activeServer != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .clip(CircleShape)
                                .clickable { showServerSheet = true }
                                .testTag("showcase_server_switcher")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                ConnectionStatusDot(
                                    status = syncState.status,
                                    size = 8.dp,
                                    modifier = Modifier.testTag("showcase_status_dot")
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = activeServer.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Статус и выбор сервера",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = onOpenOffline,
                    modifier = Modifier.testTag("showcase_offline_button")
                ) {
                    Icon(Icons.Rounded.OfflinePin, contentDescription = "Офлайн-музыка")
                }
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.testTag("showcase_search_button")
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = "Поиск")
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("showcase_settings_button")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Настройки")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize()
        ) {
            LazyColumn(
                contentPadding = PaddingValues(
                    top = 8.dp,
                    bottom = bottomPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(22.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                // Expressive quick action pills
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            FilledTonalButton(
                                onClick = onPlayRandomMix,
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_random_mix_button")
                            ) {
                                Icon(Icons.Rounded.Shuffle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Случайный микс")
                            }
                        }
                        item {
                            FilledTonalButton(
                                onClick = onPlayFavoritesMix,
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_favorites_mix_button")
                            ) {
                                Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Избранное")
                            }
                        }
                        item {
                            FilledTonalButton(
                                onClick = onOpenOffline,
                                shape = CircleShape,
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_offline_button")
                            ) {
                                Icon(Icons.Rounded.OfflinePin, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (offlineTracksCount > 0) "Офлайн ($offlineTracksCount)" else "Офлайн"
                                )
                            }
                        }
                    }
                }

                when (showcaseState) {
                    is UiState.Loading -> {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                SectionHeader(title = "Недавно добавленные")
                                LoadingShimmerCarousel()
                                SectionHeader(title = "Случайные альбомы")
                                LoadingShimmerCarousel()
                            }
                        }
                    }

                    is UiState.Error -> {
                        item {
                            if (offlineTracksCount > 0) {
                                OfflineFallbackBanner(
                                    offlineTracksCount = offlineTracksCount,
                                    errorMessage = showcaseState.message,
                                    onOpenOffline = onOpenOffline,
                                    onRetry = onRefresh,
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                            } else {
                                ErrorStateView(
                                    message = showcaseState.message,
                                    onRetry = onRefresh,
                                    onOpenOffline = onOpenOffline
                                )
                            }
                        }
                    }

                    is UiState.Success -> {
                        val data = showcaseState.data
                        val allEmpty = data.newest.isEmpty() && data.random.isEmpty() &&
                            data.recent.isEmpty() && data.frequent.isEmpty()
                        if (allEmpty) {
                            item {
                                EmptyStateView(
                                    title = "Библиотека пуста",
                                    subtitle = "Добавьте музыку на ваш сервер Subsonic / Navidrome и потяните вниз для обновления",
                                    actionLabel = "Обновить",
                                    onAction = onRefresh
                                )
                            }
                        } else {
                            if (data.newest.isNotEmpty()) {
                                item {
                                    AlbumCarouselSection(
                                        title = "Недавно добавленные",
                                        albums = data.newest,
                                        albumProgressMap = albumProgressMap,
                                        coverModelProvider = coverModelProvider,
                                        onAlbumClick = onAlbumClick
                                    )
                                }
                            }
                            if (data.random.isNotEmpty()) {
                                item {
                                    AlbumCarouselSection(
                                        title = "Случайные альбомы",
                                        albums = data.random,
                                        albumProgressMap = albumProgressMap,
                                        coverModelProvider = coverModelProvider,
                                        onAlbumClick = onAlbumClick,
                                        trailingActionIcon = Icons.Rounded.Refresh,
                                        trailingActionContentDescription = "Обновить случайные альбомы",
                                        onTrailingAction = onRefreshRandom
                                    )
                                }
                            }
                            if (data.recent.isNotEmpty()) {
                                item {
                                    AlbumCarouselSection(
                                        title = "Недавно слушали",
                                        albums = data.recent,
                                        albumProgressMap = albumProgressMap,
                                        coverModelProvider = coverModelProvider,
                                        onAlbumClick = onAlbumClick
                                    )
                                }
                            }
                            if (data.frequent.isNotEmpty()) {
                                item {
                                    AlbumCarouselSection(
                                        title = "Часто слушаете",
                                        albums = data.frequent,
                                        albumProgressMap = albumProgressMap,
                                        coverModelProvider = coverModelProvider,
                                        onAlbumClick = onAlbumClick
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showServerSheet) {
        var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
        LaunchedEffect(showServerSheet) {
            while (showServerSheet) {
                nowMs = System.currentTimeMillis()
                delay(15_000L)
            }
        }

        ModalBottomSheet(
            onDismissRequest = { showServerSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp)
            ) {
                Text(
                    text = "Сервер и синхронизация",
                    style = MaterialTheme.typography.headlineSmall
                )

                // Detailed status card for the currently active server
                if (activeServer != null) {
                    val lastSyncTimestamp = syncState.lastSyncedAt ?: activeServer.lastSyncedAt
                    val statusLabel = when (syncState.status) {
                        ConnectionStatus.ONLINE -> "Подключено"
                        ConnectionStatus.SYNCING -> "Синхронизация…"
                        ConnectionStatus.OFFLINE -> "Нет подключения"
                    }
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ConnectionStatusDot(status = syncState.status, size = 10.dp)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Spacer(Modifier.weight(1f))
                                activeServer.serverType?.takeIf { it.isNotBlank() }?.let { type ->
                                    val version = activeServer.serverVersion?.let { " $it" }.orEmpty()
                                    Text(
                                        text = "$type$version",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = "Последняя синхронизация: ${formatRelativeSyncTime(lastSyncTimestamp, nowMs)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("server_last_sync_text")
                            )

                            if (syncState.status == ConnectionStatus.OFFLINE && !syncState.errorMessage.isNullOrBlank()) {
                                Text(
                                    text = syncState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Button(
                                onClick = onForceSync,
                                enabled = syncState.status != ConnectionStatus.SYNCING,
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("server_force_sync_button")
                            ) {
                                if (syncState.status == ConnectionStatus.SYNCING) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text("Синхронизация библиотеки…")
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Синхронизировать сейчас")
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Все серверы",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )

                servers.forEach { server ->
                    val isCurrent = server.id == activeServer?.id
                    val rowLastSync = if (isCurrent) {
                        syncState.lastSyncedAt ?: server.lastSyncedAt
                    } else {
                        server.lastSyncedAt
                    }
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                onSwitchServer(server.id)
                                showServerSheet = false
                            }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            if (isCurrent) {
                                ConnectionStatusDot(status = syncState.status, size = 10.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = server.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                Text(
                                    text = server.baseUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Синхр.: ${formatRelativeSyncTime(rowLastSync, nowMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isCurrent) {
                                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isCurrent) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Активный сервер",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                FilledTonalButton(
                    onClick = {
                        showServerSheet = false
                        onAddServer()
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Добавить сервер")
                }
            }
        }
    }
}

@Composable
private fun ConnectionStatusDot(
    status: ConnectionStatus,
    size: Dp = 8.dp,
    modifier: Modifier = Modifier
) {
    val dotColor = when (status) {
        ConnectionStatus.ONLINE -> StatusOnlineColor
        ConnectionStatus.SYNCING -> StatusSyncingColor
        ConnectionStatus.OFFLINE -> MaterialTheme.colorScheme.error
    }
    val alpha = if (status == ConnectionStatus.SYNCING) {
        val transition = rememberInfiniteTransition(label = "sync_dot_pulse")
        val animated by transition.animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sync_dot_alpha"
        )
        animated
    } else {
        1f
    }
    Box(
        modifier = modifier
            .size(size)
            .alpha(alpha)
            .clip(CircleShape)
            .background(dotColor)
    )
}

@Composable
private fun OfflineFallbackBanner(
    offlineTracksCount: Int,
    errorMessage: String,
    onOpenOffline: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Нет связи с сервером",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$errorMessage. У вас сохранено $offlineTracksCount треков для прослушивания офлайн.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.88f)
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onOpenOffline,
                    shape = CircleShape,
                    modifier = Modifier.testTag("offline_banner_open_button")
                ) {
                    Icon(Icons.Rounded.OfflinePin, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Слушать офлайн")
                }
                FilledTonalButton(
                    onClick = onRetry,
                    shape = CircleShape
                ) {
                    Text("Повторить")
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    trailingActionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailingActionContentDescription: String? = null,
    onTrailingAction: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        if (trailingActionIcon != null && onTrailingAction != null) {
            IconButton(onClick = onTrailingAction) {
                Icon(
                    imageVector = trailingActionIcon,
                    contentDescription = trailingActionContentDescription,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun AlbumCarouselSection(
    title: String,
    albums: List<Album>,
    albumProgressMap: Map<String, OfflineAlbumProgress>,
    coverModelProvider: (String?, String?) -> Any?,
    onAlbumClick: (String) -> Unit,
    trailingActionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    trailingActionContentDescription: String? = null,
    onTrailingAction: (() -> Unit)? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionHeader(
            title = title,
            trailingActionIcon = trailingActionIcon,
            trailingActionContentDescription = trailingActionContentDescription,
            onTrailingAction = onTrailingAction
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(albums, key = { "${title}_${it.id}" }) { album ->
                AlbumCard(
                    album = album,
                    coverModel = coverModelProvider(album.coverArtId, album.localCoverPath),
                    offlineProgress = albumProgressMap[album.id],
                    onClick = { onAlbumClick(album.id) },
                    cardWidth = 156.dp
                )
            }
        }
    }
}
