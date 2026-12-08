package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.local.ServerProfileDao
import com.example.data.remote.LyricsRepository
import com.example.model.LyricsData
import com.example.model.PlaybackUiState
import com.example.model.Track
import com.example.model.UiState
import com.example.player.PlaybackController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class PlayerViewModel(
    private val playbackController: PlaybackController,
    private val lyricsRepository: LyricsRepository,
    private val serverDao: ServerProfileDao,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val playbackState: StateFlow<PlaybackUiState> = playbackController.state

    private val _lyricsState = MutableStateFlow<UiState<LyricsData?>>(UiState.Success(null))
    val lyricsState: StateFlow<UiState<LyricsData?>> = _lyricsState.asStateFlow()

    private var loadedLyricsTrackId: String? = null
    private var lyricsJob: Job? = null
    private var lyricsRequestSeq: Long = 0L

    fun playTracks(tracks: List<Track>, startIndex: Int = 0, shuffle: Boolean = false) {
        playbackController.playTracks(tracks, startIndex, shuffle)
    }

    fun playNext(track: Track) = playbackController.addNextInQueue(track)
    fun addToQueue(track: Track) = playbackController.addToEndOfQueue(track)
    fun playQueueItemAt(index: Int) = playbackController.playQueueItemAt(index)
    fun removeQueueItemAt(index: Int) = playbackController.removeQueueItemAt(index)
    fun clearQueue() = playbackController.clearQueue()
    fun togglePlayPause() = playbackController.togglePlayPause()
    fun skipNext() = playbackController.skipNext()
    fun skipPrevious() = playbackController.skipPrevious()
    fun seekTo(positionMs: Long) = playbackController.seekTo(positionMs)
    fun toggleShuffle() = playbackController.toggleShuffle()
    fun cycleRepeatMode() = playbackController.cycleRepeatMode()
    fun clearError() = playbackController.clearError()

    fun geniusUrlFor(track: Track): String = lyricsRepository.buildGeniusSearchUrl(track)

    fun loadLyricsForCurrentTrack(forceRefresh: Boolean = false) {
        val track = playbackState.value.currentTrack ?: return
        val isSameTrack = loadedLyricsTrackId == track.id
        if (!forceRefresh && isSameTrack) {
            // Avoid cancelling an active fetch or reloading already fetched lyrics for the same track
            if (lyricsJob?.isActive == true || _lyricsState.value is UiState.Success) {
                return
            }
        }

        val requestId = ++lyricsRequestSeq
        lyricsJob?.cancel()
        loadedLyricsTrackId = track.id
        _lyricsState.value = UiState.Loading

        lyricsJob = viewModelScope.launch {
            try {
                val profile = serverDao.getActive()
                val geniusToken = preferencesRepository.preferencesFlow.first().geniusApiToken
                val data = lyricsRepository.getLyrics(
                    profile = profile,
                    track = track,
                    geniusApiToken = geniusToken,
                    forceRefresh = forceRefresh
                )
                if (requestId == lyricsRequestSeq) {
                    _lyricsState.value = UiState.Success(data)
                }
            } catch (e: CancellationException) {
                // Never treat coroutine cancellation as a user-facing error
                throw e
            } catch (e: Exception) {
                if (requestId == lyricsRequestSeq) {
                    _lyricsState.value = UiState.Error(
                        e.message?.takeIf { it.isNotBlank() } ?: "Не удалось загрузить текст песни"
                    )
                }
            }
        }
    }
}
