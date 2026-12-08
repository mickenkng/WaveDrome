package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.model.AudioQuality
import com.example.model.AudioSourceType
import com.example.model.LyricsData
import com.example.model.OfflineDownloadStatus
import com.example.model.OfflineTrackState
import com.example.model.PlaybackUiState
import com.example.model.RepeatMode
import com.example.model.Track
import com.example.model.UiState
import com.example.model.formatDurationMs
import com.example.ui.components.CoverArtImage
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun FloatingMiniPlayer(
    state: PlaybackUiState,
    coverModel: Any?,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    val track = state.currentTrack ?: return
    val progress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val bufferedProgress = if (state.durationMs > 0L) {
        (state.bufferedPositionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 4.dp,
        shadowElevation = 2.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onExpand)
            .testTag("mini_player_card")
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
            ) {
                CoverArtImage(
                    model = coverModel,
                    contentDescription = track.title,
                    modifier = Modifier.size(46.dp),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (state.sourceType == AudioSourceType.OFFLINE) {
                            Icon(
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = "Офлайн",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(13.dp)
                            )
                        } else if (state.sourceType == AudioSourceType.CACHED) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = "Из кэша",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier.testTag("mini_player_play_pause")
                ) {
                    if (state.isBuffering) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaying) "Пауза" else "Воспроизвести"
                        )
                    }
                }
                IconButton(
                    onClick = onSkipNext,
                    modifier = Modifier.testTag("mini_player_next")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Следующий трек"
                    )
                }
            }

            // Dual played + buffered progress indicator
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bufferedProgress)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(3.dp)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FullPlayerModal(
    state: PlaybackUiState,
    lyricsState: UiState<LyricsData?>,
    geniusUrl: String,
    hasGeniusToken: Boolean,
    audioQuality: AudioQuality,
    activeServerName: String?,
    coverModelProvider: (String?, String?) -> Any?,
    offlineTrackState: OfflineTrackState?,
    onDismiss: () -> Unit,
    onLoadLyrics: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleStar: (Track) -> Unit,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit,
    onSelectQueueItem: (Int) -> Unit,
    onRemoveQueueItem: (Int) -> Unit,
    onClearQueue: () -> Unit
) {
    val track = state.currentTrack ?: return
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLyricsSheet by remember { mutableStateOf(false) }
    var showTrackDetailsSheet by remember { mutableStateOf(false) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }

    // Reload lyrics automatically if track changes while lyrics sheet is open
    LaunchedEffect(track.id, showLyricsSheet) {
        if (showLyricsSheet) {
            onLoadLyrics(false)
        }
    }

    // Smooth swipe-down gesture state
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 120.dp.toPx() }
    val dragOffsetY = remember { Animatable(0f) }

    val cornerRadius by animateDpAsState(
        targetValue = if (dragOffsetY.value > 4f) 28.dp else 0.dp,
        label = "player_drag_corner"
    )

    val artworkScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.93f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "artwork_scale"
    )

    val playButtonCorner by animateDpAsState(
        targetValue = if (state.isPlaying) 22.dp else 38.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "play_button_morph"
    )

    val currentPos = if (isScrubbing) scrubValue.toLong() else state.positionMs
    val maxDuration = state.durationMs.coerceAtLeast(1L)
    val offlineStatus = offlineTrackState?.status ?: OfflineDownloadStatus.NONE
    val coverModel = coverModelProvider(track.coverArtId, track.localCoverPath)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = cornerRadius, topEnd = cornerRadius),
        shadowElevation = if (dragOffsetY.value > 4f) 12.dp else 0.dp,
        modifier = Modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragOffsetY.value.roundToInt().coerceAtLeast(0)) }
            .draggable(
                orientation = Orientation.Vertical,
                state = rememberDraggableState { delta ->
                    scope.launch {
                        dragOffsetY.snapTo((dragOffsetY.value + delta).coerceAtLeast(0f))
                    }
                },
                onDragStopped = { velocity ->
                    if (dragOffsetY.value > dismissThresholdPx || velocity > 1100f) {
                        onDismiss()
                    } else {
                        scope.launch {
                            dragOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            )
                        }
                    }
                }
            )
            .testTag("full_player_surface")
    ) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            val isLandscape = maxWidth > maxHeight
            val landscapeArtworkSize = (maxHeight - 28.dp).coerceIn(160.dp, 360.dp)

            if (isLandscape) {
                // Landscape Split Layout: Artwork Left | Controls Right
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 10.dp)
                ) {
                    // Left Pane: Large Square Artwork scaled to fit height cleanly
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(0.42f)
                            .fillMaxHeight()
                    ) {
                        CoverArtImage(
                            model = coverModel,
                            contentDescription = track.title,
                            shape = RoundedCornerShape(28.dp),
                            modifier = Modifier
                                .size(landscapeArtworkSize)
                                .aspectRatio(1f)
                                .scale(artworkScale)
                        )
                    }

                    // Right Pane: Header, Track Info, Progress, Controls, Lyrics/Queue
                    Column(
                        verticalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                            .widthIn(max = 520.dp)
                    ) {
                        // Top bar with collapse, badges, and MoreVert (Metadata)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("full_player_collapse")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Свернуть плеер",
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            PlayerBadgesRow(
                                track = track,
                                sourceType = state.sourceType,
                                offlineStatus = offlineStatus
                            )
                            IconButton(
                                onClick = { showTrackDetailsSheet = true },
                                modifier = Modifier.testTag("full_player_more_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Подробности о треке"
                                )
                            }
                        }

                        TrackInfoActionRow(
                            track = track,
                            offlineStatus = offlineStatus,
                            offlineTrackState = offlineTrackState,
                            onDownloadOffline = onDownloadOffline,
                            onRemoveOffline = onRemoveOffline,
                            onToggleStar = onToggleStar,
                            compact = true
                        )

                        SeekSliderSection(
                            currentPos = currentPos,
                            maxDuration = maxDuration,
                            durationMs = state.durationMs,
                            onValueChange = {
                                isScrubbing = true
                                scrubValue = it
                            },
                            onValueChangeFinished = {
                                onSeekTo(scrubValue.toLong())
                                isScrubbing = false
                            }
                        )

                        PlaybackControlsRow(
                            state = state,
                            playButtonSize = 64.dp,
                            skipButtonSize = 48.dp,
                            playButtonCorner = playButtonCorner,
                            onToggleShuffle = onToggleShuffle,
                            onSkipPrevious = onSkipPrevious,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = onSkipNext,
                            onCycleRepeat = onCycleRepeat
                        )

                        BottomActionPillsRow(
                            queueSize = state.queue.size,
                            onOpenLyrics = { showLyricsSheet = true },
                            onOpenQueue = { showQueueSheet = true }
                        )
                    }
                }
            } else {
                // Portrait Vertical Stack Layout
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 6.dp)
                ) {
                    // Swipe-down drag pill indicator
                    Box(
                        modifier = Modifier
                            .padding(top = 4.dp, bottom = 6.dp)
                            .width(42.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                    )

                    // Header: Collapse | Album Title | MoreVert (Track Metadata)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("full_player_collapse")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Свернуть плеер",
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Сейчас играет",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (track.album.isNotBlank()) {
                                Text(
                                    text = track.album,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { showTrackDetailsSheet = true },
                            modifier = Modifier.testTag("full_player_more_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Подробности о треке"
                            )
                        }
                    }

                    Spacer(Modifier.weight(0.45f))

                    CoverArtImage(
                        model = coverModel,
                        contentDescription = track.title,
                        shape = RoundedCornerShape(32.dp),
                        modifier = Modifier
                            .fillMaxWidth(0.84f)
                            .aspectRatio(1f)
                            .scale(artworkScale)
                    )

                    Spacer(Modifier.height(18.dp))

                    PlayerBadgesRow(
                        track = track,
                        sourceType = state.sourceType,
                        offlineStatus = offlineStatus
                    )

                    Spacer(Modifier.height(12.dp))

                    TrackInfoActionRow(
                        track = track,
                        offlineStatus = offlineStatus,
                        offlineTrackState = offlineTrackState,
                        onDownloadOffline = onDownloadOffline,
                        onRemoveOffline = onRemoveOffline,
                        onToggleStar = onToggleStar,
                        compact = false
                    )

                    Spacer(Modifier.height(10.dp))

                    SeekSliderSection(
                        currentPos = currentPos,
                        maxDuration = maxDuration,
                        durationMs = state.durationMs,
                        onValueChange = {
                            isScrubbing = true
                            scrubValue = it
                        },
                        onValueChangeFinished = {
                            onSeekTo(scrubValue.toLong())
                            isScrubbing = false
                        }
                    )

                    Spacer(Modifier.height(14.dp))

                    PlaybackControlsRow(
                        state = state,
                        playButtonSize = 76.dp,
                        skipButtonSize = 54.dp,
                        playButtonCorner = playButtonCorner,
                        onToggleShuffle = onToggleShuffle,
                        onSkipPrevious = onSkipPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        onCycleRepeat = onCycleRepeat
                    )

                    Spacer(Modifier.height(18.dp))

                    BottomActionPillsRow(
                        queueSize = state.queue.size,
                        onOpenLyrics = { showLyricsSheet = true },
                        onOpenQueue = { showQueueSheet = true }
                    )

                    Spacer(Modifier.weight(0.35f))
                }
            }
        }
    }

    if (showTrackDetailsSheet) {
        TrackDetailsBottomSheet(
            track = track,
            durationMs = state.durationMs,
            sourceType = state.sourceType,
            audioQuality = audioQuality,
            offlineTrackState = offlineTrackState,
            activeServerName = activeServerName,
            coverModel = coverModel,
            onDismiss = { showTrackDetailsSheet = false }
        )
    }

    if (showLyricsSheet) {
        LyricsBottomSheet(
            track = track,
            positionMs = state.positionMs,
            lyricsState = lyricsState,
            geniusUrl = geniusUrl,
            hasGeniusToken = hasGeniusToken,
            onRefresh = { onLoadLyrics(true) },
            onSeekTo = onSeekTo,
            onDismiss = { showLyricsSheet = false }
        )
    }

    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "Очередь (${state.queue.size})",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    if (state.queue.isNotEmpty()) {
                        TextButton(onClick = {
                            onClearQueue()
                            showQueueSheet = false
                            onDismiss()
                        }) {
                            Text("Очистить")
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(state.queue, key = { idx, t -> "${t.id}_$idx" }) { index, item ->
                        val isCurrent = index == state.currentIndex
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectQueueItem(index) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                CoverArtImage(
                                    model = coverModelProvider(item.coverArtId, item.localCoverPath),
                                    contentDescription = item.title,
                                    modifier = Modifier.size(44.dp),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isCurrent) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCurrent) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Играет",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                } else {
                                    IconButton(onClick = { onRemoveQueueItem(index) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Удалить из очереди",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun PlayerBadgesRow(
    track: Track,
    sourceType: AudioSourceType,
    offlineStatus: OfflineDownloadStatus
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val (sourceIcon, sourceLabel, sourceBg, sourceFg) = when {
            offlineStatus == OfflineDownloadStatus.COMPLETED || sourceType == AudioSourceType.OFFLINE ->
                Quad(
                    Icons.Rounded.OfflinePin,
                    "Офлайн",
                    MaterialTheme.colorScheme.tertiaryContainer,
                    MaterialTheme.colorScheme.onTertiaryContainer
                )
            sourceType == AudioSourceType.CACHED ->
                Quad(
                    Icons.Rounded.Bolt,
                    "Из кэша",
                    MaterialTheme.colorScheme.secondaryContainer,
                    MaterialTheme.colorScheme.onSecondaryContainer
                )
            else ->
                Quad(
                    Icons.Rounded.CloudQueue,
                    "Поток",
                    MaterialTheme.colorScheme.surfaceContainerHigh,
                    MaterialTheme.colorScheme.onSurfaceVariant
                )
        }
        Surface(shape = CircleShape, color = sourceBg) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(sourceIcon, contentDescription = null, tint = sourceFg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(sourceLabel, style = MaterialTheme.typography.labelSmall, color = sourceFg)
            }
        }
        track.qualityBadge?.let { badge ->
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun TrackInfoActionRow(
    track: Track,
    offlineStatus: OfflineDownloadStatus,
    offlineTrackState: OfflineTrackState?,
    onDownloadOffline: (Track) -> Unit,
    onRemoveOffline: (Track) -> Unit,
    onToggleStar: (Track) -> Unit,
    compact: Boolean
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = track.artist,
                style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(
            onClick = {
                if (offlineStatus == OfflineDownloadStatus.COMPLETED) {
                    onRemoveOffline(track)
                } else if (offlineStatus != OfflineDownloadStatus.DOWNLOADING &&
                    offlineStatus != OfflineDownloadStatus.QUEUED
                ) {
                    onDownloadOffline(track)
                }
            },
            modifier = Modifier.testTag("full_player_offline_toggle")
        ) {
            when (offlineStatus) {
                OfflineDownloadStatus.COMPLETED -> Icon(
                    imageVector = Icons.Rounded.OfflinePin,
                    contentDescription = "Удалить из офлайна",
                    tint = MaterialTheme.colorScheme.tertiary
                )
                OfflineDownloadStatus.QUEUED, OfflineDownloadStatus.DOWNLOADING -> CircularProgressIndicator(
                    progress = { (offlineTrackState?.progress ?: 0.15f).coerceIn(0.1f, 1f) },
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp
                )
                else -> Icon(
                    imageVector = Icons.Rounded.Download,
                    contentDescription = "Сохранить трек офлайн",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        IconButton(
            onClick = { onToggleStar(track) },
            modifier = Modifier.testTag("full_player_star_button")
        ) {
            Icon(
                imageVector = if (track.starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Избранное",
                tint = if (track.starred) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
private fun SeekSliderSection(
    currentPos: Long,
    maxDuration: Long,
    durationMs: Long,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Slider(
            value = currentPos.toFloat().coerceIn(0f, maxDuration.toFloat()),
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = 0f..maxDuration.toFloat(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("full_player_slider")
        )

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = formatDurationMs(currentPos),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = formatDurationMs(durationMs),
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PlaybackControlsRow(
    state: PlaybackUiState,
    playButtonSize: Dp,
    skipButtonSize: Dp,
    playButtonCorner: Dp,
    onToggleShuffle: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onCycleRepeat: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        PlayerModeToggleButton(
            active = state.shuffleEnabled,
            icon = Icons.Rounded.Shuffle,
            contentDescription = if (state.shuffleEnabled) "Перемешивание включено" else "Перемешать",
            testTag = "full_player_shuffle",
            onClick = onToggleShuffle
        )

        FilledTonalIconButton(
            onClick = onSkipPrevious,
            modifier = Modifier
                .size(skipButtonSize)
                .testTag("full_player_previous")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Предыдущий трек",
                modifier = Modifier.size(28.dp)
            )
        }

        // Expressive morphing Play/Pause squircle <-> circle button
        Surface(
            onClick = onTogglePlayPause,
            shape = RoundedCornerShape(playButtonCorner),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .size(playButtonSize)
                .testTag("full_player_play_pause")
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (state.isBuffering) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) "Пауза" else "Воспроизвести",
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        FilledTonalIconButton(
            onClick = onSkipNext,
            modifier = Modifier
                .size(skipButtonSize)
                .testTag("full_player_next")
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Следующий трек",
                modifier = Modifier.size(28.dp)
            )
        }

        val repeatActive = state.repeatMode != RepeatMode.OFF
        val repeatIcon = if (state.repeatMode == RepeatMode.ONE) {
            Icons.Rounded.RepeatOne
        } else {
            Icons.Rounded.Repeat
        }
        val repeatDesc = when (state.repeatMode) {
            RepeatMode.OFF -> "Повтор выключен"
            RepeatMode.ALL -> "Повтор очереди включен"
            RepeatMode.ONE -> "Повтор одного трека включен"
        }
        PlayerModeToggleButton(
            active = repeatActive,
            icon = repeatIcon,
            contentDescription = repeatDesc,
            testTag = "full_player_repeat",
            onClick = onCycleRepeat
        )
    }
}

/**
 * High-contrast Material 3 Expressive toggle pill for Shuffle & Repeat.
 * Displays an unmistakable tonal container and active dot indicator across all Monet/light/dark themes.
 */
@Composable
private fun PlayerModeToggleButton(
    active: Boolean,
    icon: ImageVector,
    contentDescription: String,
    testTag: String,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        label = "mode_toggle_bg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onSecondaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "mode_toggle_fg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        tonalElevation = if (active) 2.dp else 0.dp,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize()
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(22.dp)
            )
            if (active) {
                Spacer(Modifier.height(3.dp))
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
        }
    }
}

@Composable
private fun BottomActionPillsRow(
    queueSize: Int,
    onOpenLyrics: () -> Unit,
    onOpenQueue: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        FilledTonalButton(
            onClick = onOpenLyrics,
            shape = CircleShape,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("full_player_lyrics_button")
        ) {
            Icon(Icons.Rounded.Lyrics, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Текст песни", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        FilledTonalButton(
            onClick = onOpenQueue,
            shape = CircleShape,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("full_player_queue_pill")
        ) {
            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Очередь ($queueSize)", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
