package com.example

import com.example.data.local.PlaybackStateStore
import com.example.data.local.SavedPlaybackSnapshot
import com.example.data.local.SavedTrackSnapshot
import com.example.model.RepeatMode
import com.example.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStateStoreTest {

    @Test
    fun snapshotRoundTrip_preservesQueueTrackPositionAndModes() {
        val track1 = Track(
            id = "t-1",
            title = "Midnight Wave",
            artist = "Neon Harbor",
            artistId = "ar-1",
            album = "Coastal Signal",
            albumId = "al-1",
            coverArtId = "cov-1",
            durationSec = 245,
            trackNumber = 3,
            year = 2024,
            genre = "Synthwave",
            suffix = "flac",
            bitRate = 1024,
            starred = true,
            localAudioPath = "/data/offline/t-1.flac",
            localCoverPath = "/data/offline/cov-1.jpg",
            serverId = 7L
        )
        val track2 = Track(
            id = "t-2",
            title = "Second Track",
            artist = "Neon Harbor",
            album = "Coastal Signal",
            durationSec = 198,
            trackNumber = 4,
            serverId = 7L
        )

        val original = SavedPlaybackSnapshot(
            queue = listOf(
                SavedTrackSnapshot.fromTrack(track1),
                SavedTrackSnapshot.fromTrack(track2)
            ),
            currentIndex = 1,
            positionMs = 83_450L,
            shuffleEnabled = true,
            repeatMode = RepeatMode.ONE.name,
            serverId = 7L
        )

        val encoded = PlaybackStateStore.encodeForTest(original)
        val decoded = PlaybackStateStore.decodeForTest(encoded)

        assertEquals(2, decoded.queue.size)
        assertEquals(track1, decoded.queue[0].toTrack())
        assertEquals(track2, decoded.queue[1].toTrack())
        assertEquals(1, decoded.currentIndex)
        assertEquals(83_450L, decoded.positionMs)
        assertTrue(decoded.shuffleEnabled)
        assertEquals(RepeatMode.ONE, decoded.parsedRepeatMode())
        assertEquals(7L, decoded.serverId)
    }

    @Test
    fun parsedRepeatMode_invalidValue_fallsBackToOff() {
        val snapshot = SavedPlaybackSnapshot(
            repeatMode = "UNKNOWN_MODE"
        )
        assertEquals(RepeatMode.OFF, snapshot.parsedRepeatMode())
    }
}
