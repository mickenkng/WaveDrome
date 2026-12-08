package com.example.model

enum class NavTab(val route: String) {
    HOME("home"),
    ALBUMS("albums"),
    TRACKS("tracks"),
    ARTISTS("artists"),
    PLAYLISTS("playlists"),
    FAVORITES("favorites"),
    OFFLINE("offline"),
    SEARCH("search");

    companion object {
        val DEFAULT_TABS = listOf(HOME, ALBUMS, TRACKS, FAVORITES)
        const val MIN_TABS = 2
        const val MAX_TABS = 5

        fun fromRoute(route: String): NavTab? = entries.firstOrNull { it.route == route }
    }
}

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class AudioQuality(
    val id: String,
    val label: String,
    val shortLabel: String,
    val maxBitRate: Int?,
    val format: String?,
    val defaultExtension: String?
) {
    KBPS_96("96", "96 kbps (Экономия)", "96 kbps", 96, null, "mp3"),
    KBPS_128("128", "128 kbps", "128 kbps", 128, null, "mp3"),
    KBPS_192("192", "192 kbps", "192 kbps", 192, null, "mp3"),
    KBPS_256("256", "256 kbps", "256 kbps", 256, null, "mp3"),
    KBPS_320("320", "320 kbps", "320 kbps", 320, null, "mp3"),
    LOSSLESS_FLAC("flac", "Lossless FLAC", "FLAC", null, "flac", "flac"),
    ORIGINAL("original", "Оригинал (Raw)", "Оригинал", null, "raw", null);

    companion object {
        fun fromId(id: String?): AudioQuality = entries.firstOrNull { it.id == id } ?: ORIGINAL
        fun fromLegacyKbps(kbps: Int?): AudioQuality = when (kbps) {
            96 -> KBPS_96
            128 -> KBPS_128
            192 -> KBPS_192
            256 -> KBPS_256
            320 -> KBPS_320
            else -> ORIGINAL
        }
    }
}

enum class CatalogViewMode {
    GRID, LIST
}

enum class ConnectionStatus {
    ONLINE,
    SYNCING,
    OFFLINE
}

data class ServerSyncState(
    val status: ConnectionStatus = ConnectionStatus.SYNCING,
    val lastSyncedAt: Long? = null,
    val errorMessage: String? = null
)

data class LyricsLine(
    val startMs: Long? = null,
    val text: String
)

data class LyricsData(
    val trackId: String,
    val lines: List<LyricsLine>,
    val isSynced: Boolean,
    val sourceLabel: String,
    val geniusUrl: String
)

data class AppPreferences(
    val visibleTabs: List<NavTab> = NavTab.DEFAULT_TABS,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = true,
    val audioQuality: AudioQuality = AudioQuality.ORIGINAL,
    val scrobbleEnabled: Boolean = true,
    val rollingCacheEnabled: Boolean = true,
    val rollingCacheSizeGb: Int = 2,
    val albumsViewMode: CatalogViewMode = CatalogViewMode.GRID,
    val playlistsViewMode: CatalogViewMode = CatalogViewMode.LIST,
    val geniusApiToken: String = ""
) {
    val effectiveRollingCacheMb: Int
        get() = if (rollingCacheEnabled) rollingCacheSizeGb.coerceIn(MIN_CACHE_GB, MAX_CACHE_GB) * 1024 else 0

    companion object {
        const val MIN_CACHE_GB = 1
        const val MAX_CACHE_GB = 10
    }
}

enum class OfflineDownloadStatus {
    NONE,
    QUEUED,
    DOWNLOADING,
    COMPLETED,
    FAILED;

    companion object {
        fun fromString(value: String?): OfflineDownloadStatus =
            entries.firstOrNull { it.name == value } ?: NONE
    }
}

enum class AudioSourceType {
    OFFLINE,
    CACHED,
    STREAMING
}

data class OfflineTrackState(
    val trackId: String,
    val albumId: String,
    val status: OfflineDownloadStatus,
    val progress: Float = 0f,
    val localAudioPath: String? = null,
    val localCoverPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val errorMessage: String? = null
)

data class OfflineAlbumProgress(
    val albumId: String,
    val totalTracks: Int,
    val completedTracks: Int,
    val activeTracks: Int,
    val failedTracks: Int
) {
    val isFullySaved: Boolean get() = totalTracks > 0 && completedTracks >= totalTracks
    val isDownloading: Boolean get() = activeTracks > 0
    val hasAnySaved: Boolean get() = completedTracks > 0 || activeTracks > 0
    val progressFraction: Float get() = if (totalTracks > 0) completedTracks.toFloat() / totalTracks else 0f
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String = "",
    val album: String = "",
    val albumId: String = "",
    val coverArtId: String? = null,
    val durationSec: Int = 0,
    val trackNumber: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val suffix: String? = null,
    val bitRate: Int? = null,
    val starred: Boolean = false,
    val localAudioPath: String? = null,
    val localCoverPath: String? = null,
    val serverId: Long = 0L
) {
    val qualityBadge: String?
        get() {
            val ext = suffix?.uppercase()
            val br = bitRate?.takeIf { it > 0 }
            return when {
                ext != null && br != null -> "$ext • $br kbps"
                ext != null -> ext
                br != null -> "$br kbps"
                else -> null
            }
        }
}

data class Album(
    val id: String,
    val name: String,
    val artist: String,
    val artistId: String = "",
    val coverArtId: String? = null,
    val songCount: Int = 0,
    val durationSec: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val starred: Boolean = false,
    val localCoverPath: String? = null,
    val serverId: Long = 0L
)

data class Artist(
    val id: String,
    val name: String,
    val coverArtId: String? = null,
    val albumCount: Int = 0,
    val starred: Boolean = false
)

data class Playlist(
    val id: String,
    val name: String,
    val comment: String? = null,
    val songCount: Int = 0,
    val durationSec: Int = 0,
    val coverArtId: String? = null,
    val owner: String? = null
)

data class AlbumDetail(
    val album: Album,
    val tracks: List<Track>
)

data class ArtistDetail(
    val artist: Artist,
    val albums: List<Album>
)

data class PlaylistDetail(
    val playlist: Playlist,
    val tracks: List<Track>
)

data class SearchResults(
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val tracks: List<Track> = emptyList()
) {
    val isEmpty: Boolean get() = artists.isEmpty() && albums.isEmpty() && tracks.isEmpty()
}

data class StarredCollection(
    val artists: List<Artist> = emptyList(),
    val albums: List<Album> = emptyList(),
    val tracks: List<Track> = emptyList()
)

data class ShowcaseData(
    val newest: List<Album> = emptyList(),
    val random: List<Album> = emptyList(),
    val recent: List<Album> = emptyList(),
    val frequent: List<Album> = emptyList()
)

data class ServerInfo(
    val apiVersion: String,
    val serverType: String?,
    val serverVersion: String?,
    val isOpenSubsonic: Boolean
)

enum class AlbumSortType(val apiType: String, val label: String) {
    NEWEST("newest", "Новые"),
    ALPHABETICAL("alphabeticalByName", "По алфавиту"),
    FREQUENT("frequent", "Частые"),
    RECENT("recent", "Недавние"),
    RANDOM("random", "Случайные"),
    STARRED("starred", "Избранные")
}

enum class RepeatMode {
    OFF, ALL, ONE
}

data class PlaybackUiState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sourceType: AudioSourceType = AudioSourceType.STREAMING,
    val playbackError: String? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

fun formatDuration(seconds: Int): String {
    if (seconds <= 0) return "0:00"
    val mins = seconds / 60
    val secs = seconds % 60
    val hours = mins / 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, mins % 60, secs)
    } else {
        "%d:%02d".format(mins, secs)
    }
}

fun formatDurationMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L).toInt()
    return formatDuration(totalSec)
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 МБ"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> "%.2f ГБ".format(gb)
        mb >= 1.0 -> "%.1f МБ".format(mb)
        else -> "%.0f КБ".format(kb.coerceAtLeast(1.0))
    }
}

fun formatRelativeSyncTime(timestampMs: Long?, nowMs: Long = System.currentTimeMillis()): String {
    if (timestampMs == null || timestampMs <= 0L) return "Еще не синхронизировано"
    val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 45L -> "Только что"
        diffSec < 3600L -> "${(diffSec / 60L).coerceAtLeast(1L)} мин. назад"
        diffSec < 86400L -> "${diffSec / 3600L} ч. назад"
        else -> "${diffSec / 86400L} дн. назад"
    }
}
