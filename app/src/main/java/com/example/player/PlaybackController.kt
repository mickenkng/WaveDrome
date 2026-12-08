package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.cache.RollingCacheManager
import com.example.data.local.PlaybackStateStore
import com.example.data.local.PreferencesRepository
import com.example.data.local.SavedPlaybackSnapshot
import com.example.data.local.SavedTrackSnapshot
import com.example.data.local.ServerProfileDao
import com.example.data.local.ServerProfileEntity
import com.example.data.offline.OfflineRepository
import com.example.data.remote.SubsonicAuth
import com.example.data.remote.SubsonicRepository
import com.example.model.AudioSourceType
import com.example.model.PlaybackUiState
import com.example.model.RepeatMode
import com.example.model.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class PlaybackController(
    private val context: Context,
    private val subsonicRepository: SubsonicRepository,
    private val offlineRepository: OfflineRepository,
    private val rollingCacheManager: RollingCacheManager,
    private val preferencesRepository: PreferencesRepository,
    private val playbackStateStore: PlaybackStateStore,
    private val serverDao: ServerProfileDao
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private var activeProfile: ServerProfileEntity? = null
    private var queueTracks: MutableList<Track> = mutableListOf()
    private var trackSources: MutableMap<String, AudioSourceType> = mutableMapOf()
    private var scrobbledTrackId: String? = null
    private var pendingPlayAction: (() -> Unit)? = null

    private var hasRestoredState = false
    private var isRestoring = false
    private var lastPersistTimestampMs = 0L

    init {
        connectController()
        startPositionTicker()
    }

    fun setActiveProfile(profile: ServerProfileEntity?) {
        activeProfile = profile
        if (profile != null && !hasRestoredState && !isRestoring && queueTracks.isEmpty()) {
            mediaController?.let { restoreSavedPlaybackIfNeeded(it) }
        }
    }

    private fun connectController() {
        val sessionToken = SessionToken(
            context,
            ComponentName(context, WaveDromePlaybackService::class.java)
        )
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { controller ->
                    mediaController = controller
                    controller.addListener(playerListener)
                    val pending = pendingPlayAction
                    pendingPlayAction = null
                    if (pending != null) {
                        hasRestoredState = true
                        pending.invoke()
                    } else if (controller.mediaItemCount == 0 && queueTracks.isEmpty()) {
                        restoreSavedPlaybackIfNeeded(controller)
                    } else {
                        syncFromPlayer(controller)
                    }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    private fun restoreSavedPlaybackIfNeeded(controller: MediaController) {
        if (hasRestoredState || isRestoring) return
        isRestoring = true
        scope.launch {
            try {
                val snapshot = withContext(Dispatchers.IO) { playbackStateStore.load() }
                if (snapshot == null || snapshot.queue.isEmpty()) {
                    hasRestoredState = true
                    syncFromPlayer(controller)
                    return@launch
                }

                // Ensure active profile is available even before ViewModel emits
                if (activeProfile == null) {
                    activeProfile = withContext(Dispatchers.IO) { serverDao.getActive() }
                }

                // Abort restore if user already started playback while loading snapshot
                if (queueTracks.isNotEmpty() || controller.mediaItemCount > 0) {
                    hasRestoredState = true
                    return@launch
                }

                val prefs = preferencesRepository.preferencesFlow.first()
                val restoredPairs = withContext(Dispatchers.IO) {
                    snapshot.queue.mapNotNull { saved ->
                        resolveMediaItem(saved.toTrack(), prefs.audioQuality)
                    }
                }
                if (restoredPairs.isEmpty()) {
                    hasRestoredState = true
                    return@launch
                }

                val resolvedTracks = restoredPairs.map { it.first }
                val resolvedItems = restoredPairs.map { it.second }
                val safeIndex = snapshot.currentIndex.coerceIn(0, resolvedTracks.lastIndex)
                val savedTrack = resolvedTracks[safeIndex]
                val maxSavedPos = if (savedTrack.durationSec > 0) {
                    (savedTrack.durationSec * 1000L - 1000L).coerceAtLeast(0L)
                } else {
                    snapshot.positionMs
                }
                val safePosition = snapshot.positionMs.coerceIn(0L, maxSavedPos.coerceAtLeast(snapshot.positionMs))

                queueTracks = resolvedTracks.toMutableList()
                controller.shuffleModeEnabled = snapshot.shuffleEnabled
                controller.repeatMode = snapshot.parsedRepeatMode().toExoRepeatMode()
                controller.setMediaItems(resolvedItems, safeIndex, safePosition)
                controller.playWhenReady = false
                controller.prepare()
                hasRestoredState = true

                val duration = controller.duration.takeIf { it > 0L }
                    ?: (savedTrack.durationSec * 1000L).coerceAtLeast(0L)
                _state.update {
                    it.copy(
                        currentTrack = savedTrack,
                        queue = queueTracks.toList(),
                        currentIndex = safeIndex,
                        isPlaying = false,
                        isBuffering = false,
                        positionMs = safePosition,
                        durationMs = duration,
                        shuffleEnabled = snapshot.shuffleEnabled,
                        repeatMode = snapshot.parsedRepeatMode(),
                        sourceType = trackSources[savedTrack.id] ?: AudioSourceType.STREAMING
                    )
                }
            } finally {
                isRestoring = false
            }
        }
    }

    private fun persistCurrentState(force: Boolean = false) {
        if (isRestoring) return
        val now = System.currentTimeMillis()
        if (!force && now - lastPersistTimestampMs < 4_500L) return

        val tracksCopy = queueTracks.toList()
        if (tracksCopy.isEmpty()) return

        val player = mediaController
        val currentState = _state.value
        val index = (player?.currentMediaItemIndex ?: currentState.currentIndex)
            .coerceIn(0, tracksCopy.lastIndex)
        val pos = (player?.currentPosition ?: currentState.positionMs).coerceAtLeast(0L)
        val shuffle = player?.shuffleModeEnabled ?: currentState.shuffleEnabled
        val repeat = player?.repeatMode?.toAppRepeatMode() ?: currentState.repeatMode
        val serverId = activeProfile?.id ?: tracksCopy[index].serverId

        lastPersistTimestampMs = now
        val snapshot = SavedPlaybackSnapshot(
            queue = tracksCopy.map { SavedTrackSnapshot.fromTrack(it) },
            currentIndex = index,
            positionMs = pos,
            shuffleEnabled = shuffle,
            repeatMode = repeat.name,
            serverId = serverId
        )
        scope.launch(Dispatchers.IO) {
            playbackStateStore.save(snapshot)
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            mediaController?.let { syncFromPlayer(it) }
            if (!isPlaying) {
                rollingCacheManager.refreshUsage()
                persistCurrentState(force = true)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            mediaController?.let { syncFromPlayer(it) }
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) {
                rollingCacheManager.refreshUsage()
                if (playbackState == Player.STATE_ENDED) {
                    persistCurrentState(force = true)
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            scrobbledTrackId = null
            mediaController?.let { syncFromPlayer(it) }
            persistCurrentState(force = true)
            val current = _state.value.currentTrack
            val profile = activeProfile
            if (current != null && profile != null) {
                scope.launch {
                    val prefs = preferencesRepository.preferencesFlow.first()
                    if (prefs.scrobbleEnabled) {
                        subsonicRepository.scrobble(profile, current.id, submission = false)
                    }
                }
            }
            rollingCacheManager.refreshUsage()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
            persistCurrentState(force = true)
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode.toAppRepeatMode()) }
            persistCurrentState(force = true)
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.update {
                it.copy(
                    isPlaying = false,
                    isBuffering = false,
                    playbackError = "Ошибка воспроизведения: ${error.localizedMessage ?: "нет доступа к аудио"}"
                )
            }
        }
    }

    private fun syncFromPlayer(player: Player) {
        val index = player.currentMediaItemIndex
        val track = queueTracks.getOrNull(index)
        val duration = player.duration.takeIf { it > 0 } ?: ((track?.durationSec ?: 0) * 1000L)
        val source = track?.let { trackSources[it.id] } ?: AudioSourceType.STREAMING

        _state.update {
            it.copy(
                currentTrack = track,
                queue = queueTracks.toList(),
                currentIndex = index,
                isPlaying = player.isPlaying,
                isBuffering = player.playbackState == Player.STATE_BUFFERING,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                bufferedPositionMs = player.bufferedPosition.coerceAtLeast(0L),
                durationMs = duration.coerceAtLeast(0L),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toAppRepeatMode(),
                sourceType = source
            )
        }
    }

    private fun startPositionTicker() {
        scope.launch {
            while (isActive) {
                val player = mediaController
                if (player != null && queueTracks.isNotEmpty()) {
                    val pos = player.currentPosition.coerceAtLeast(0L)
                    val buf = player.bufferedPosition.coerceAtLeast(0L)
                    val dur = player.duration.takeIf { it > 0 } ?: _state.value.durationMs
                    _state.update {
                        it.copy(
                            positionMs = pos,
                            bufferedPositionMs = buf,
                            durationMs = dur
                        )
                    }
                    if (player.isPlaying) {
                        persistCurrentState(force = false)
                    }
                    // Submit scrobble once >= 50% or >= 30s played
                    val track = _state.value.currentTrack
                    val profile = activeProfile
                    if (player.isPlaying && track != null && profile != null && scrobbledTrackId != track.id) {
                        val threshold = minOf(30_000L, (dur / 2L).coerceAtLeast(10_000L))
                        if (pos >= threshold && dur > 0L) {
                            scrobbledTrackId = track.id
                            launch {
                                val prefs = preferencesRepository.preferencesFlow.first()
                                if (prefs.scrobbleEnabled) {
                                    subsonicRepository.scrobble(profile, track.id, submission = true)
                                }
                            }
                        }
                    }
                }
                delay(500L)
            }
        }
    }

    fun playTracks(
        tracks: List<Track>,
        startIndex: Int = 0,
        shuffle: Boolean = false
    ) {
        if (tracks.isEmpty()) return
        scope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            val preparedList = withContext(Dispatchers.IO) {
                tracks.mapNotNull { track ->
                    resolveMediaItem(track, prefs.audioQuality)
                }
            }
            if (preparedList.isEmpty()) {
                _state.update {
                    it.copy(playbackError = "Нет доступного локального файла или активного сервера")
                }
                return@launch
            }

            val resolvedTracks = preparedList.map { it.first }
            val resolvedItems = preparedList.map { it.second }
            val safeIndex = startIndex.coerceIn(0, resolvedTracks.lastIndex)

            val action = {
                val controller = mediaController
                if (controller != null) {
                    hasRestoredState = true
                    queueTracks = resolvedTracks.toMutableList()
                    scrobbledTrackId = null
                    controller.shuffleModeEnabled = shuffle
                    controller.setMediaItems(resolvedItems, safeIndex, 0L)
                    controller.prepare()
                    controller.play()
                    _state.update { it.copy(playbackError = null) }
                    syncFromPlayer(controller)
                    persistCurrentState(force = true)
                }
            }

            if (mediaController != null) {
                action()
            } else {
                pendingPlayAction = action
                connectController()
            }
        }
    }

    fun addNextInQueue(track: Track) {
        scope.launch {
            val controller = mediaController ?: return@launch
            if (queueTracks.isEmpty()) {
                playTracks(listOf(track), 0)
                return@launch
            }
            val prefs = preferencesRepository.preferencesFlow.first()
            val resolved = withContext(Dispatchers.IO) {
                resolveMediaItem(track, prefs.audioQuality)
            } ?: return@launch

            val insertIndex = (controller.currentMediaItemIndex + 1).coerceIn(0, queueTracks.size)
            queueTracks.add(insertIndex, resolved.first)
            controller.addMediaItem(insertIndex, resolved.second)
            syncFromPlayer(controller)
            persistCurrentState(force = true)
        }
    }

    fun addToEndOfQueue(track: Track) {
        scope.launch {
            val controller = mediaController ?: return@launch
            if (queueTracks.isEmpty()) {
                playTracks(listOf(track), 0)
                return@launch
            }
            val prefs = preferencesRepository.preferencesFlow.first()
            val resolved = withContext(Dispatchers.IO) {
                resolveMediaItem(track, prefs.audioQuality)
            } ?: return@launch

            queueTracks.add(resolved.first)
            controller.addMediaItem(resolved.second)
            syncFromPlayer(controller)
            persistCurrentState(force = true)
        }
    }

    fun playQueueItemAt(index: Int) {
        val controller = mediaController ?: return
        if (index !in queueTracks.indices) return
        controller.seekToDefaultPosition(index)
        controller.play()
        syncFromPlayer(controller)
        persistCurrentState(force = true)
    }

    fun removeQueueItemAt(index: Int) {
        val controller = mediaController ?: return
        if (index !in queueTracks.indices) return
        queueTracks.removeAt(index)
        controller.removeMediaItem(index)
        syncFromPlayer(controller)
        if (queueTracks.isEmpty()) {
            scope.launch(Dispatchers.IO) { playbackStateStore.clear() }
        } else {
            persistCurrentState(force = true)
        }
    }

    fun clearQueue() {
        val controller = mediaController ?: return
        queueTracks.clear()
        trackSources.clear()
        controller.stop()
        controller.clearMediaItems()
        _state.value = PlaybackUiState()
        scope.launch(Dispatchers.IO) { playbackStateStore.clear() }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.isPlaying) {
            controller.pause()
            persistCurrentState(force = true)
        } else {
            if (controller.playbackState == Player.STATE_ENDED && controller.mediaItemCount > 0) {
                controller.seekTo(0, 0L)
            }
            controller.play()
        }
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        }
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.currentPosition > 3500L) {
            controller.seekTo(0L)
            persistCurrentState(force = true)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
            persistCurrentState(force = true)
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _state.update { it.copy(positionMs = clamped) }
        persistCurrentState(force = true)
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun updateStarredState(trackId: String, starred: Boolean) {
        queueTracks = queueTracks.map {
            if (it.id == trackId) it.copy(starred = starred) else it
        }.toMutableList()
        _state.update { current ->
            current.copy(
                currentTrack = current.currentTrack?.let {
                    if (it.id == trackId) it.copy(starred = starred) else it
                },
                queue = queueTracks.toList()
            )
        }
        persistCurrentState(force = true)
    }

    fun clearError() {
        _state.update { it.copy(playbackError = null) }
    }

    private suspend fun resolveMediaItem(
        track: Track,
        quality: com.example.model.AudioQuality
    ): Pair<Track, MediaItem>? {
        val profile = activeProfile
        val serverId = track.serverId.takeIf { it > 0L } ?: profile?.id ?: 0L

        // 1. Check permanent offline storage FIRST — plays directly via file:// bypassing Rolling Cache!
        val existingLocalPath = track.localAudioPath?.takeIf { File(it).exists() }
            ?: offlineRepository.getCompletedLocalAudioPath(serverId, track.id)

        if (existingLocalPath != null) {
            val localCover = track.localCoverPath?.takeIf { File(it).exists() }
                ?: offlineRepository.getCompletedLocalCoverPath(serverId, track.id)
            val updatedTrack = track.copy(
                localAudioPath = existingLocalPath,
                localCoverPath = localCover
            )
            trackSources[track.id] = AudioSourceType.OFFLINE

            val artworkUri = when {
                localCover != null -> Uri.fromFile(File(localCover))
                profile != null && !track.coverArtId.isNullOrBlank() ->
                    Uri.parse(subsonicRepository.coverArtUrl(profile, track.coverArtId, 600))
                else -> null
            }

            val metadata = MediaMetadata.Builder()
                .setTitle(updatedTrack.title)
                .setArtist(updatedTrack.artist)
                .setAlbumTitle(updatedTrack.album)
                .apply { if (artworkUri != null) setArtworkUri(artworkUri) }
                .build()

            val item = MediaItem.Builder()
                .setMediaId(updatedTrack.id)
                .setUri(Uri.fromFile(File(existingLocalPath)))
                .setMediaMetadata(metadata)
                .build()
            return updatedTrack to item
        }

        // 2. Otherwise stream from active Subsonic/Navidrome server through Rolling Cache!
        if (profile == null) return null
        val streamUrl = subsonicRepository.streamUrl(profile, track.id, quality)
        val cacheKey = SubsonicAuth.buildRollingCacheKey(profile.id, track.id, quality)
        val alreadyInRollingCache = rollingCacheManager.isTrackCached(profile.id, track.id, quality)
        trackSources[track.id] = if (alreadyInRollingCache) AudioSourceType.CACHED else AudioSourceType.STREAMING

        val artworkUri = subsonicRepository.coverArtUrl(profile, track.coverArtId, 600)
            ?.let { Uri.parse(it) }

        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
            .apply { if (artworkUri != null) setArtworkUri(artworkUri) }
            .build()

        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(Uri.parse(streamUrl))
            .setCustomCacheKey(cacheKey)
            .setMediaMetadata(metadata)
            .build()
        return track to item
    }

    private fun Int.toAppRepeatMode(): RepeatMode = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }

    private fun RepeatMode.toExoRepeatMode(): Int = when (this) {
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    }
}
