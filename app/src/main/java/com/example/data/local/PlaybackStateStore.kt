package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.RepeatMode
import com.example.model.Track
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.playbackDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wavedrome_playback_state"
)

@Serializable
data class SavedTrackSnapshot(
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
    fun toTrack(): Track = Track(
        id = id,
        title = title,
        artist = artist,
        artistId = artistId,
        album = album,
        albumId = albumId,
        coverArtId = coverArtId,
        durationSec = durationSec,
        trackNumber = trackNumber,
        year = year,
        genre = genre,
        suffix = suffix,
        bitRate = bitRate,
        starred = starred,
        localAudioPath = localAudioPath,
        localCoverPath = localCoverPath,
        serverId = serverId
    )

    companion object {
        fun fromTrack(track: Track): SavedTrackSnapshot = SavedTrackSnapshot(
            id = track.id,
            title = track.title,
            artist = track.artist,
            artistId = track.artistId,
            album = track.album,
            albumId = track.albumId,
            coverArtId = track.coverArtId,
            durationSec = track.durationSec,
            trackNumber = track.trackNumber,
            year = track.year,
            genre = track.genre,
            suffix = track.suffix,
            bitRate = track.bitRate,
            starred = track.starred,
            localAudioPath = track.localAudioPath,
            localCoverPath = track.localCoverPath,
            serverId = track.serverId
        )
    }
}

@Serializable
data class SavedPlaybackSnapshot(
    val queue: List<SavedTrackSnapshot> = emptyList(),
    val currentIndex: Int = 0,
    val positionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: String = RepeatMode.OFF.name,
    val serverId: Long = 0L
) {
    fun parsedRepeatMode(): RepeatMode =
        runCatching { RepeatMode.valueOf(repeatMode) }.getOrDefault(RepeatMode.OFF)
}

class PlaybackStateStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val keySnapshot = stringPreferencesKey("playback_snapshot_json")

    suspend fun save(snapshot: SavedPlaybackSnapshot) {
        val cappedQueue = if (snapshot.queue.size > MAX_SAVED_QUEUE) {
            val start = (snapshot.currentIndex - 100).coerceAtLeast(0)
            val end = (start + MAX_SAVED_QUEUE).coerceAtMost(snapshot.queue.size)
            snapshot.copy(
                queue = snapshot.queue.subList(start, end),
                currentIndex = (snapshot.currentIndex - start).coerceIn(0, (end - start - 1).coerceAtLeast(0))
            )
        } else {
            snapshot
        }
        val encoded = runCatching { json.encodeToString(cappedQueue) }.getOrNull() ?: return
        context.playbackDataStore.edit { prefs ->
            prefs[keySnapshot] = encoded
        }
    }

    suspend fun load(): SavedPlaybackSnapshot? {
        val raw = runCatching { context.playbackDataStore.data.first()[keySnapshot] }.getOrNull()
        if (raw.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<SavedPlaybackSnapshot>(raw) }.getOrNull()
    }

    suspend fun clear() {
        context.playbackDataStore.edit { prefs ->
            prefs.remove(keySnapshot)
        }
    }

    companion object {
        private const val MAX_SAVED_QUEUE = 500

        internal fun encodeForTest(snapshot: SavedPlaybackSnapshot): String =
            Json { encodeDefaults = true }.encodeToString(snapshot)

        internal fun decodeForTest(raw: String): SavedPlaybackSnapshot =
            Json { ignoreUnknownKeys = true }.decodeFromString(raw)
    }
}
