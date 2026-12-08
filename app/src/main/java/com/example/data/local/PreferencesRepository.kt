package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AppPreferences
import com.example.model.AudioQuality
import com.example.model.CatalogViewMode
import com.example.model.NavTab
import com.example.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "wavedrome_prefs")

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val VISIBLE_TABS = stringPreferencesKey("visible_tabs")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val MAX_BITRATE_LEGACY = intPreferencesKey("max_bitrate")
        val AUDIO_QUALITY = stringPreferencesKey("audio_quality")
        val SCROBBLE_ENABLED = booleanPreferencesKey("scrobble_enabled")
        val ROLLING_CACHE_ENABLED = booleanPreferencesKey("rolling_cache_enabled")
        val ROLLING_CACHE_SIZE_GB = intPreferencesKey("rolling_cache_size_gb")
        val ALBUMS_VIEW_MODE = stringPreferencesKey("albums_view_mode")
        val PLAYLISTS_VIEW_MODE = stringPreferencesKey("playlists_view_mode")
        val GENIUS_API_TOKEN = stringPreferencesKey("genius_api_token")
    }

    val preferencesFlow: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val rawTabs = prefs[Keys.VISIBLE_TABS]
        val parsedTabs = rawTabs
            ?.split(",")
            ?.mapNotNull { NavTab.fromRoute(it.trim()) }
            ?.distinct()
            ?.take(NavTab.MAX_TABS)
            ?.takeIf { it.size >= NavTab.MIN_TABS }
            ?: NavTab.DEFAULT_TABS

        val themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        val quality = prefs[Keys.AUDIO_QUALITY]?.let { AudioQuality.fromId(it) }
            ?: AudioQuality.fromLegacyKbps(prefs[Keys.MAX_BITRATE_LEGACY])

        val albumsMode = prefs[Keys.ALBUMS_VIEW_MODE]?.let {
            runCatching { CatalogViewMode.valueOf(it) }.getOrNull()
        } ?: CatalogViewMode.GRID

        val playlistsMode = prefs[Keys.PLAYLISTS_VIEW_MODE]?.let {
            runCatching { CatalogViewMode.valueOf(it) }.getOrNull()
        } ?: CatalogViewMode.LIST

        val cacheGb = (prefs[Keys.ROLLING_CACHE_SIZE_GB] ?: 2)
            .coerceIn(AppPreferences.MIN_CACHE_GB, AppPreferences.MAX_CACHE_GB)

        AppPreferences(
            visibleTabs = parsedTabs,
            themeMode = themeMode,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: true,
            audioQuality = quality,
            scrobbleEnabled = prefs[Keys.SCROBBLE_ENABLED] ?: true,
            rollingCacheEnabled = prefs[Keys.ROLLING_CACHE_ENABLED] ?: true,
            rollingCacheSizeGb = cacheGb,
            albumsViewMode = albumsMode,
            playlistsViewMode = playlistsMode,
            geniusApiToken = prefs[Keys.GENIUS_API_TOKEN].orEmpty()
        )
    }

    suspend fun setVisibleTabs(tabs: List<NavTab>) {
        val sanitized = tabs.distinct().take(NavTab.MAX_TABS)
        if (sanitized.size < NavTab.MIN_TABS) return
        context.dataStore.edit { prefs ->
            prefs[Keys.VISIBLE_TABS] = sanitized.joinToString(",") { it.route }
        }
    }

    suspend fun resetVisibleTabs() {
        setVisibleTabs(NavTab.DEFAULT_TABS)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USE_DYNAMIC_COLOR] = enabled
        }
    }

    suspend fun setAudioQuality(quality: AudioQuality) {
        context.dataStore.edit { prefs ->
            prefs[Keys.AUDIO_QUALITY] = quality.id
        }
    }

    suspend fun setScrobbleEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SCROBBLE_ENABLED] = enabled
        }
    }

    suspend fun setRollingCacheEnabled(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ROLLING_CACHE_ENABLED] = enabled
        }
    }

    suspend fun setRollingCacheSizeGb(sizeGb: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ROLLING_CACHE_SIZE_GB] = sizeGb.coerceIn(AppPreferences.MIN_CACHE_GB, AppPreferences.MAX_CACHE_GB)
        }
    }

    suspend fun setAlbumsViewMode(mode: CatalogViewMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ALBUMS_VIEW_MODE] = mode.name
        }
    }

    suspend fun setPlaylistsViewMode(mode: CatalogViewMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PLAYLISTS_VIEW_MODE] = mode.name
        }
    }

    suspend fun setGeniusApiToken(token: String) {
        val sanitized = token.trim().replace("\n", "").replace("\r", "")
        context.dataStore.edit { prefs ->
            prefs[Keys.GENIUS_API_TOKEN] = sanitized
        }
    }
}
