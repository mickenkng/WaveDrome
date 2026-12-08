package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.cache.RollingCacheManager
import com.example.data.local.PreferencesRepository
import com.example.data.offline.OfflineRepository
import com.example.data.remote.LyricsRepository
import com.example.model.AppPreferences
import com.example.model.NavTab
import com.example.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class StorageStatsUiState(
    val rollingCacheUsedBytes: Long = 0L,
    val rollingCacheLimitBytes: Long = 512L * 1024L * 1024L,
    val offlineUsedBytes: Long = 0L,
    val offlineTracksCount: Int = 0,
    val offlineAlbumsCount: Int = 0
)

class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val rollingCacheManager: RollingCacheManager,
    private val offlineRepository: OfflineRepository,
    private val lyricsRepository: LyricsRepository
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppPreferences())

    val storageStats: StateFlow<StorageStatsUiState> = combine(
        rollingCacheManager.usageBytes,
        rollingCacheManager.limitBytes,
        offlineRepository.totalOfflineBytesFlow,
        offlineRepository.completedTracksFlow,
        offlineRepository.offlineAlbumsFlow
    ) { cacheUsed, cacheLimit, offlineBytes, offlineTracks, offlineAlbums ->
        StorageStatsUiState(
            rollingCacheUsedBytes = cacheUsed,
            rollingCacheLimitBytes = cacheLimit,
            offlineUsedBytes = offlineBytes,
            offlineTracksCount = offlineTracks.size,
            offlineAlbumsCount = offlineAlbums.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StorageStatsUiState())

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun toggleTab(tab: NavTab) {
        val current = preferences.value.visibleTabs.toMutableList()
        if (current.contains(tab)) {
            if (current.size <= NavTab.MIN_TABS) {
                _toastMessage.value = "Минимум ${NavTab.MIN_TABS} вкладки в нижней панели"
                return
            }
            current.remove(tab)
        } else {
            if (current.size >= NavTab.MAX_TABS) {
                _toastMessage.value = "Максимум ${NavTab.MAX_TABS} вкладок в нижней панели"
                return
            }
            current.add(tab)
        }
        viewModelScope.launch {
            preferencesRepository.setVisibleTabs(current)
        }
    }

    fun moveTabUp(tab: NavTab) {
        val current = preferences.value.visibleTabs.toMutableList()
        val index = current.indexOf(tab)
        if (index <= 0) return
        current.removeAt(index)
        current.add(index - 1, tab)
        viewModelScope.launch {
            preferencesRepository.setVisibleTabs(current)
        }
    }

    fun moveTabDown(tab: NavTab) {
        val current = preferences.value.visibleTabs.toMutableList()
        val index = current.indexOf(tab)
        if (index == -1 || index >= current.lastIndex) return
        current.removeAt(index)
        current.add(index + 1, tab)
        viewModelScope.launch {
            preferencesRepository.setVisibleTabs(current)
        }
    }

    fun resetTabs() {
        viewModelScope.launch {
            preferencesRepository.resetVisibleTabs()
            _toastMessage.value = "Вкладки сброшены по умолчанию"
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUseDynamicColor(enabled) }
    }

    fun setAudioQuality(quality: com.example.model.AudioQuality) {
        viewModelScope.launch { preferencesRepository.setAudioQuality(quality) }
    }

    fun setScrobbleEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setScrobbleEnabled(enabled) }
    }

    fun setRollingCacheEnabled(enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setRollingCacheEnabled(enabled)
            val effectiveMb = if (enabled) preferences.value.rollingCacheSizeGb * 1024 else 0
            rollingCacheManager.updateLimitMb(effectiveMb)
        }
    }

    fun setRollingCacheSizeGb(sizeGb: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val clamped = sizeGb.coerceIn(AppPreferences.MIN_CACHE_GB, AppPreferences.MAX_CACHE_GB)
            preferencesRepository.setRollingCacheSizeGb(clamped)
            if (preferences.value.rollingCacheEnabled) {
                rollingCacheManager.updateLimitMb(clamped * 1024)
            }
        }
    }

    fun toggleAlbumsViewMode() {
        val next = if (preferences.value.albumsViewMode == com.example.model.CatalogViewMode.GRID) {
            com.example.model.CatalogViewMode.LIST
        } else {
            com.example.model.CatalogViewMode.GRID
        }
        viewModelScope.launch { preferencesRepository.setAlbumsViewMode(next) }
    }

    fun togglePlaylistsViewMode() {
        val next = if (preferences.value.playlistsViewMode == com.example.model.CatalogViewMode.GRID) {
            com.example.model.CatalogViewMode.LIST
        } else {
            com.example.model.CatalogViewMode.GRID
        }
        viewModelScope.launch { preferencesRepository.setPlaylistsViewMode(next) }
    }

    fun clearRollingCache() {
        viewModelScope.launch(Dispatchers.IO) {
            rollingCacheManager.clearAll()
            _toastMessage.value = "Кольцевой кэш очищен"
        }
    }

    fun clearAllOffline() {
        viewModelScope.launch(Dispatchers.IO) {
            offlineRepository.clearAllOffline()
            _toastMessage.value = "Все офлайн-загрузки удалены"
        }
    }

    fun setGeniusApiToken(token: String) {
        viewModelScope.launch {
            preferencesRepository.setGeniusApiToken(token)
            lyricsRepository.clearCache()
            _toastMessage.value = if (token.isBlank()) {
                "Токен Genius API удален"
            } else {
                "Токен Genius API сохранен"
            }
        }
    }

    fun refreshCacheStats() {
        viewModelScope.launch(Dispatchers.IO) {
            rollingCacheManager.refreshUsage()
        }
    }
}
