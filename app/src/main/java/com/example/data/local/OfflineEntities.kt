package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.model.Album
import com.example.model.OfflineDownloadStatus
import com.example.model.OfflineTrackState
import com.example.model.Track

@Entity(tableName = "offline_tracks")
data class OfflineTrackEntity(
    @PrimaryKey val trackKey: String,
    val serverId: Long,
    val trackId: String,
    val albumId: String,
    val title: String,
    val artist: String,
    val artistId: String,
    val album: String,
    val coverArtId: String?,
    val durationSec: Int,
    val trackNumber: Int,
    val year: Int?,
    val genre: String?,
    val suffix: String?,
    val bitRate: Int?,
    val starred: Boolean,
    val localAudioPath: String? = null,
    val localCoverPath: String? = null,
    val fileSizeBytes: Long = 0L,
    val status: String = OfflineDownloadStatus.QUEUED.name,
    val progress: Float = 0f,
    val errorMessage: String? = null,
    val savedAt: Long = System.currentTimeMillis()
) {
    fun toTrack(): Track = Track(
        id = trackId,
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

    fun toOfflineState(): OfflineTrackState = OfflineTrackState(
        trackId = trackId,
        albumId = albumId,
        status = OfflineDownloadStatus.fromString(status),
        progress = progress,
        localAudioPath = localAudioPath,
        localCoverPath = localCoverPath,
        fileSizeBytes = fileSizeBytes,
        errorMessage = errorMessage
    )

    companion object {
        fun key(serverId: Long, trackId: String): String = "$serverId:$trackId"
    }
}

@Entity(tableName = "offline_albums")
data class OfflineAlbumEntity(
    @PrimaryKey val albumKey: String,
    val serverId: Long,
    val albumId: String,
    val name: String,
    val artist: String,
    val artistId: String,
    val coverArtId: String?,
    val year: Int?,
    val genre: String?,
    val songCount: Int,
    val durationSec: Int,
    val localCoverPath: String? = null,
    val savedAt: Long = System.currentTimeMillis()
) {
    fun toAlbum(): Album = Album(
        id = albumId,
        name = name,
        artist = artist,
        artistId = artistId,
        coverArtId = coverArtId,
        songCount = songCount,
        durationSec = durationSec,
        year = year,
        genre = genre,
        localCoverPath = localCoverPath,
        serverId = serverId
    )

    companion object {
        fun key(serverId: Long, albumId: String): String = "$serverId:$albumId"
    }
}
