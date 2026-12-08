package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineDao {
    @Query("SELECT * FROM offline_tracks ORDER BY savedAt DESC")
    fun observeAllTracks(): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE status = 'COMPLETED' ORDER BY savedAt DESC")
    fun observeCompletedTracks(): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE serverId = :serverId ORDER BY savedAt DESC")
    fun observeTracksForServer(serverId: Long): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE albumId = :albumId ORDER BY trackNumber ASC, title ASC")
    fun observeTracksByAlbum(albumId: String): Flow<List<OfflineTrackEntity>>

    @Query("SELECT * FROM offline_tracks WHERE albumId = :albumId AND status = 'COMPLETED' ORDER BY trackNumber ASC, title ASC")
    suspend fun getCompletedTracksByAlbum(albumId: String): List<OfflineTrackEntity>

    @Query("SELECT * FROM offline_tracks WHERE trackKey = :trackKey LIMIT 1")
    suspend fun getTrackByKey(trackKey: String): OfflineTrackEntity?

    @Query("SELECT * FROM offline_tracks WHERE trackId = :trackId AND status = 'COMPLETED' LIMIT 1")
    suspend fun getCompletedTrackById(trackId: String): OfflineTrackEntity?

    @Query("SELECT * FROM offline_tracks WHERE serverId = :serverId AND trackId = :trackId AND status = 'COMPLETED' LIMIT 1")
    suspend fun getCompletedTrack(serverId: Long, trackId: String): OfflineTrackEntity?

    @Query("SELECT * FROM offline_tracks WHERE status IN ('QUEUED', 'DOWNLOADING') ORDER BY savedAt ASC")
    suspend fun getPendingTracks(): List<OfflineTrackEntity>

    @Query("SELECT COALESCE(SUM(fileSizeBytes), 0) FROM offline_tracks WHERE status = 'COMPLETED'")
    fun observeTotalOfflineBytes(): Flow<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTrack(track: OfflineTrackEntity)

    @Query("UPDATE offline_tracks SET status = :status, progress = :progress, errorMessage = :errorMessage WHERE trackKey = :trackKey")
    suspend fun updateTrackProgress(
        trackKey: String,
        status: String,
        progress: Float,
        errorMessage: String? = null
    )

    @Query(
        """
        UPDATE offline_tracks
        SET status = 'COMPLETED',
            progress = 1.0,
            localAudioPath = :localAudioPath,
            localCoverPath = :localCoverPath,
            fileSizeBytes = :fileSizeBytes,
            errorMessage = NULL
        WHERE trackKey = :trackKey
        """
    )
    suspend fun markTrackCompleted(
        trackKey: String,
        localAudioPath: String,
        localCoverPath: String?,
        fileSizeBytes: Long
    )

    @Query("DELETE FROM offline_tracks WHERE trackKey = :trackKey")
    suspend fun deleteTrackByKey(trackKey: String)

    @Query("DELETE FROM offline_tracks WHERE serverId = :serverId AND albumId = :albumId")
    suspend fun deleteTracksByAlbum(serverId: Long, albumId: String)

    @Query("DELETE FROM offline_tracks WHERE status IN ('QUEUED', 'DOWNLOADING')")
    suspend fun deletePendingTracks()

    @Query("DELETE FROM offline_tracks")
    suspend fun deleteAllTracks()

    @Query("SELECT * FROM offline_albums ORDER BY savedAt DESC")
    fun observeAllAlbums(): Flow<List<OfflineAlbumEntity>>

    @Query("SELECT * FROM offline_albums WHERE albumKey = :albumKey LIMIT 1")
    suspend fun getAlbumByKey(albumKey: String): OfflineAlbumEntity?

    @Query("SELECT * FROM offline_albums WHERE albumId = :albumId LIMIT 1")
    suspend fun getAlbumById(albumId: String): OfflineAlbumEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAlbum(album: OfflineAlbumEntity)

    @Query("UPDATE offline_albums SET localCoverPath = :localCoverPath WHERE albumKey = :albumKey")
    suspend fun updateAlbumCover(albumKey: String, localCoverPath: String?)

    @Query("DELETE FROM offline_albums WHERE albumKey = :albumKey")
    suspend fun deleteAlbumByKey(albumKey: String)

    @Query("DELETE FROM offline_albums")
    suspend fun deleteAllAlbums()

    @Query("SELECT COUNT(*) FROM offline_tracks WHERE serverId = :serverId AND albumId = :albumId")
    suspend fun countTracksInAlbum(serverId: Long, albumId: String): Int

    @Query("SELECT * FROM offline_tracks")
    suspend fun getAllTracksSnapshot(): List<OfflineTrackEntity>
}
