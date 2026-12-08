package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.OfflineTrackEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ServerProfileDao
import com.example.data.offline.OfflineRepository
import com.example.model.Album
import com.example.model.OfflineAlbumProgress
import com.example.model.OfflineTrackState
import com.example.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class OfflineViewModel(
    private val offlineRepository: OfflineRepository,
    private val serverDao: ServerProfileDao,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    val offlineAlbums: StateFlow<List<Album>> = offlineRepository.offlineAlbumsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val completedTracks: StateFlow<List<Track>> = offlineRepository.completedTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allOfflineTracks: StateFlow<List<OfflineTrackEntity>> = offlineRepository.allOfflineTracksFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trackStates: StateFlow<Map<String, OfflineTrackState>> = offlineRepository.trackStatesByTrackIdFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val albumProgress: StateFlow<Map<String, OfflineAlbumProgress>> = offlineRepository.albumProgressFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val totalOfflineBytes: StateFlow<Long> = offlineRepository.totalOfflineBytesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun consumeMessage() {
        _message.value = null
    }

    fun downloadTrack(track: Track) {
        viewModelScope.launch {
            val profile = serverDao.getActive()
            if (profile == null) {
                _message.value = "Нет активного сервера для загрузки"
                return@launch
            }
            val prefs = preferencesRepository.preferencesFlow.first()
            offlineRepository.enqueueTrackDownload(profile, track, prefs.audioQuality)
            _message.value = "Загрузка трека «${track.title}»…"
        }
    }

    fun downloadAlbum(album: Album, tracks: List<Track>) {
        viewModelScope.launch {
            val profile = serverDao.getActive()
            if (profile == null) {
                _message.value = "Нет активного сервера для загрузки"
                return@launch
            }
            val prefs = preferencesRepository.preferencesFlow.first()
            if (tracks.isNotEmpty()) {
                offlineRepository.enqueueAlbumDownload(profile, album, tracks, prefs.audioQuality)
                _message.value = "Скачивание альбома «${album.name}» (${tracks.size} треков)…"
            } else {
                val res = offlineRepository.enqueueAlbumDownloadById(profile, album.id, prefs.audioQuality)
                res.onSuccess { count ->
                    _message.value = "Скачивание альбома «${album.name}» ($count треков)…"
                }.onFailure { err ->
                    _message.value = err.message ?: "Не удалось загрузить альбом"
                }
            }
        }
    }

    fun removeOfflineTrack(track: Track) {
        viewModelScope.launch {
            val serverId = track.serverId.takeIf { it > 0L } ?: serverDao.getActive()?.id ?: 0L
            offlineRepository.removeOfflineTrack(serverId, track.id)
            _message.value = "Трек «${track.title}» удален из офлайна"
        }
    }

    fun removeOfflineTrackEntity(entity: OfflineTrackEntity) {
        viewModelScope.launch {
            offlineRepository.removeOfflineTrack(entity.serverId, entity.trackId)
            _message.value = "Трек «${entity.title}» удален из офлайна"
        }
    }

    fun removeOfflineAlbum(albumId: String, serverId: Long = 0L, albumName: String? = null) {
        viewModelScope.launch {
            val sid = serverId.takeIf { it > 0L } ?: serverDao.getActive()?.id ?: 0L
            offlineRepository.removeOfflineAlbum(sid, albumId)
            _message.value = if (albumName != null) {
                "Альбом «$albumName» удален из офлайна"
            } else {
                "Альбом удален из офлайна"
            }
        }
    }

    fun retryTrack(entity: OfflineTrackEntity) {
        viewModelScope.launch {
            val profile = serverDao.getById(entity.serverId) ?: serverDao.getActive() ?: return@launch
            val prefs = preferencesRepository.preferencesFlow.first()
            offlineRepository.enqueueTrackDownload(profile, entity.toTrack(), prefs.audioQuality)
        }
    }

    fun clearAllOffline() {
        viewModelScope.launch {
            offlineRepository.clearAllOffline()
            _message.value = "Все офлайн-загрузки удалены"
        }
    }
}
