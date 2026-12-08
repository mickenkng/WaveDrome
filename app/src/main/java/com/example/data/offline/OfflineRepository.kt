package com.example.data.offline

import android.content.Context
import com.example.data.cache.RollingCacheManager
import com.example.data.local.OfflineAlbumEntity
import com.example.data.local.OfflineDao
import com.example.data.local.OfflineTrackEntity
import com.example.data.local.ServerProfileEntity
import com.example.data.remote.SubsonicRepository
import com.example.model.Album
import com.example.model.AlbumDetail
import com.example.model.AudioQuality
import com.example.model.OfflineAlbumProgress
import com.example.model.OfflineDownloadStatus
import com.example.model.OfflineTrackState
import com.example.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class DownloadBatchState(
    val isActive: Boolean = false,
    val totalInBatch: Int = 0,
    val completedInBatch: Int = 0,
    val currentTrackTitle: String = "",
    val overallProgress: Float = 0f
)

class OfflineRepository(
    context: Context,
    private val offlineDao: OfflineDao,
    private val subsonicRepository: SubsonicRepository,
    private val rollingCacheManager: RollingCacheManager
) {
    private val appContext = context.applicationContext
    private val audioDir = File(appContext.filesDir, "offline_audio").apply { mkdirs() }
    private val coversDir = File(appContext.filesDir, "offline_covers").apply { mkdirs() }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val downloadSemaphore = Semaphore(3)
    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val activeCalls = ConcurrentHashMap<String, Call>()

    // Batch progress tracking for shade notification
    private val batchLock = Any()
    private val batchProgressMap = LinkedHashMap<String, Float>()
    private val batchTitlesMap = LinkedHashMap<String, String>()
    private val activeKeys = LinkedHashSet<String>()
    private var batchCompletedCount = 0

    private val _downloadNotificationState = MutableStateFlow(DownloadBatchState())
    val downloadNotificationState: StateFlow<DownloadBatchState> = _downloadNotificationState.asStateFlow()

    val allOfflineTracksFlow: Flow<List<OfflineTrackEntity>> = offlineDao.observeAllTracks()

    val completedTracksFlow: Flow<List<Track>> = offlineDao.observeCompletedTracks().map { list ->
        list.map { it.toTrack() }
    }

    val offlineAlbumsFlow: Flow<List<Album>> = offlineDao.observeAllAlbums().map { list ->
        list.map { it.toAlbum() }
    }

    val trackStatesByTrackIdFlow: Flow<Map<String, OfflineTrackState>> =
        offlineDao.observeAllTracks().map { tracks ->
            tracks.associate { it.trackId to it.toOfflineState() }
        }

    val albumProgressFlow: Flow<Map<String, OfflineAlbumProgress>> =
        offlineDao.observeAllTracks().map { tracks ->
            tracks.filter { it.albumId.isNotBlank() }
                .groupBy { it.albumId }
                .mapValues { (albumId, albumTracks) ->
                    val completed = albumTracks.count { it.status == OfflineDownloadStatus.COMPLETED.name }
                    val active = albumTracks.count {
                        it.status == OfflineDownloadStatus.QUEUED.name ||
                            it.status == OfflineDownloadStatus.DOWNLOADING.name
                    }
                    val failed = albumTracks.count { it.status == OfflineDownloadStatus.FAILED.name }
                    OfflineAlbumProgress(
                        albumId = albumId,
                        totalTracks = albumTracks.size,
                        completedTracks = completed,
                        activeTracks = active,
                        failedTracks = failed
                    )
                }
        }

    val totalOfflineBytesFlow: Flow<Long> = offlineDao.observeTotalOfflineBytes()

    suspend fun getCompletedLocalAudioPath(serverId: Long, trackId: String): String? = withContext(Dispatchers.IO) {
        val entry = (if (serverId > 0L) offlineDao.getCompletedTrack(serverId, trackId) else null)
            ?: offlineDao.getCompletedTrackById(trackId)
        val path = entry?.localAudioPath ?: return@withContext null
        val file = File(path)
        if (file.exists() && file.length() > 0L) path else null
    }

    suspend fun getCompletedLocalCoverPath(serverId: Long, trackId: String): String? = withContext(Dispatchers.IO) {
        val entry = (if (serverId > 0L) offlineDao.getCompletedTrack(serverId, trackId) else null)
            ?: offlineDao.getCompletedTrackById(trackId)
        val path = entry?.localCoverPath ?: return@withContext null
        val file = File(path)
        if (file.exists() && file.length() > 0L) path else null
    }

    suspend fun getOfflineAlbumDetail(albumId: String): AlbumDetail? = withContext(Dispatchers.IO) {
        val albumEntity = offlineDao.getAlbumById(albumId)
        val trackEntities = offlineDao.getCompletedTracksByAlbum(albumId)
        if (albumEntity == null && trackEntities.isEmpty()) return@withContext null
        val album = albumEntity?.toAlbum() ?: run {
            val first = trackEntities.first()
            Album(
                id = albumId,
                name = first.album.ifBlank { "Офлайн-альбом" },
                artist = first.artist,
                artistId = first.artistId,
                coverArtId = first.coverArtId,
                songCount = trackEntities.size,
                durationSec = trackEntities.sumOf { it.durationSec },
                year = first.year,
                genre = first.genre,
                localCoverPath = first.localCoverPath,
                serverId = first.serverId
            )
        }
        AlbumDetail(album = album, tracks = trackEntities.map { it.toTrack() })
    }

    fun enqueueTrackDownload(
        profile: ServerProfileEntity,
        track: Track,
        quality: AudioQuality
    ) {
        val trackKey = OfflineTrackEntity.key(profile.id, track.id)
        if (activeJobs[trackKey]?.isActive == true) return

        registerBatchTrack(trackKey, track.title)
        OfflineDownloadService.startIfNeeded(appContext)

        val job = scope.launch {
            try {
                val existing = offlineDao.getTrackByKey(trackKey)
                if (existing?.status == OfflineDownloadStatus.COMPLETED.name &&
                    existing.localAudioPath != null &&
                    File(existing.localAudioPath).exists()
                ) {
                    rollingCacheManager.evictTrackAllBitrates(profile.id, track.id)
                    markBatchTrackFinished(trackKey, succeeded = true)
                    return@launch
                }

                offlineDao.upsertTrack(
                    OfflineTrackEntity(
                        trackKey = trackKey,
                        serverId = profile.id,
                        trackId = track.id,
                        albumId = track.albumId,
                        title = track.title,
                        artist = track.artist,
                        artistId = track.artistId,
                        album = track.album,
                        coverArtId = track.coverArtId,
                        durationSec = track.durationSec,
                        trackNumber = track.trackNumber,
                        year = track.year,
                        genre = track.genre,
                        suffix = track.suffix,
                        bitRate = track.bitRate,
                        starred = track.starred,
                        status = OfflineDownloadStatus.QUEUED.name,
                        progress = 0f,
                        savedAt = System.currentTimeMillis()
                    )
                )

                val succeeded = downloadSemaphore.withPermit {
                    performTrackDownload(profile, track, trackKey, quality)
                }
                markBatchTrackFinished(trackKey, succeeded = succeeded)
            } catch (ce: CancellationException) {
                markBatchTrackFinished(trackKey, succeeded = false)
                throw ce
            }
        }
        activeJobs[trackKey] = job
        job.invokeOnCompletion {
            activeJobs.remove(trackKey)
            activeCalls.remove(trackKey)
        }
    }

    fun enqueueAlbumDownload(
        profile: ServerProfileEntity,
        album: Album,
        tracks: List<Track>,
        quality: AudioQuality
    ) {
        if (tracks.isEmpty()) return
        // Pre-register all tracks in batch so notification shows accurate total immediately (e.g., "1 из 12")
        tracks.forEach { track ->
            val key = OfflineTrackEntity.key(profile.id, track.id)
            if (activeJobs[key]?.isActive != true) {
                registerBatchTrack(key, track.title)
            }
        }
        OfflineDownloadService.startIfNeeded(appContext)

        scope.launch {
            val albumKey = OfflineAlbumEntity.key(profile.id, album.id)
            val coverPath = album.coverArtId?.let { downloadCoverArtIfNeeded(profile, it) }
            offlineDao.upsertAlbum(
                OfflineAlbumEntity(
                    albumKey = albumKey,
                    serverId = profile.id,
                    albumId = album.id,
                    name = album.name,
                    artist = album.artist,
                    artistId = album.artistId,
                    coverArtId = album.coverArtId,
                    year = album.year,
                    genre = album.genre,
                    songCount = tracks.size.coerceAtLeast(album.songCount),
                    durationSec = tracks.sumOf { it.durationSec }.takeIf { it > 0 } ?: album.durationSec,
                    localCoverPath = coverPath,
                    savedAt = System.currentTimeMillis()
                )
            )
            tracks.forEach { track ->
                enqueueTrackDownload(profile, track, quality)
            }
        }
    }

    suspend fun enqueueAlbumDownloadById(
        profile: ServerProfileEntity,
        albumId: String,
        quality: AudioQuality
    ): Result<Int> = runCatching {
        val detail = subsonicRepository.getAlbumDetail(profile, albumId)
        enqueueAlbumDownload(profile, detail.album, detail.tracks, quality)
        detail.tracks.size
    }

    suspend fun cancelAllActiveDownloads() = withContext(Dispatchers.IO) {
        activeCalls.values.forEach { runCatching { it.cancel() } }
        activeCalls.clear()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()

        // Remove temporary files & pending rows from Room
        audioDir.listFiles { file -> file.name.endsWith(".tmp") }
            ?.forEach { runCatching { it.delete() } }

        val pending = offlineDao.getPendingTracks()
        offlineDao.deletePendingTracks()

        // Clean up albums that had zero completed tracks
        pending.map { it.serverId to it.albumId }
            .distinct()
            .filter { it.second.isNotBlank() }
            .forEach { (serverId, albumId) ->
                if (offlineDao.countTracksInAlbum(serverId, albumId) == 0) {
                    offlineDao.deleteAlbumByKey(OfflineAlbumEntity.key(serverId, albumId))
                }
            }

        resetBatchState()
    }

    suspend fun removeOfflineTrack(serverId: Long, trackId: String) = withContext(Dispatchers.IO) {
        val trackKey = OfflineTrackEntity.key(serverId, trackId)
        activeCalls.remove(trackKey)?.cancel()
        activeJobs.remove(trackKey)?.cancel()
        markBatchTrackFinished(trackKey, succeeded = false)

        val entity = offlineDao.getTrackByKey(trackKey)
            ?: offlineDao.getCompletedTrackById(trackId)
        if (entity != null) {
            entity.localAudioPath?.let { safeDeleteFile(File(it), audioDir) }
            offlineDao.deleteTrackByKey(entity.trackKey)
            if (entity.albumId.isNotBlank()) {
                val remaining = offlineDao.countTracksInAlbum(entity.serverId, entity.albumId)
                if (remaining == 0) {
                    offlineDao.deleteAlbumByKey(OfflineAlbumEntity.key(entity.serverId, entity.albumId))
                }
            }
        }
    }

    suspend fun removeOfflineAlbum(serverId: Long, albumId: String) = withContext(Dispatchers.IO) {
        val allTracks = offlineDao.getAllTracksSnapshot()
            .filter { it.albumId == albumId && (serverId == 0L || it.serverId == serverId) }

        allTracks.forEach { entity ->
            activeCalls.remove(entity.trackKey)?.cancel()
            activeJobs.remove(entity.trackKey)?.cancel()
            markBatchTrackFinished(entity.trackKey, succeeded = false)
            entity.localAudioPath?.let { safeDeleteFile(File(it), audioDir) }
            offlineDao.deleteTrackByKey(entity.trackKey)
        }

        val targetServerId = serverId.takeIf { it > 0L } ?: allTracks.firstOrNull()?.serverId
        if (targetServerId != null) {
            offlineDao.deleteAlbumByKey(OfflineAlbumEntity.key(targetServerId, albumId))
        } else {
            offlineDao.getAlbumById(albumId)?.let { offlineDao.deleteAlbumByKey(it.albumKey) }
        }
    }

    suspend fun clearAllOffline() = withContext(Dispatchers.IO) {
        activeCalls.values.forEach { runCatching { it.cancel() } }
        activeCalls.clear()
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        resetBatchState()
        audioDir.listFiles()?.forEach { runCatching { it.delete() } }
        coversDir.listFiles()?.forEach { runCatching { it.delete() } }
        offlineDao.deleteAllTracks()
        offlineDao.deleteAllAlbums()
    }

    private suspend fun performTrackDownload(
        profile: ServerProfileEntity,
        track: Track,
        trackKey: String,
        quality: AudioQuality
    ): Boolean {
        offlineDao.updateTrackProgress(trackKey, OfflineDownloadStatus.DOWNLOADING.name, 0.02f)
        updateBatchTrackProgress(trackKey, track.title, 0.02f)

        val safeExt = sanitizeExtension(quality.defaultExtension ?: track.suffix)
        val fileBase = sha256Hex("${profile.id}_${track.id}")
        val targetFile = resolveSafeFile(audioDir, "$fileBase.$safeExt")
        val tempFile = resolveSafeFile(audioDir, "$fileBase.$safeExt.tmp")

        try {
            // 1. FAST PATH: If the full track is already in Rolling Cache, move it directly without re-downloading!
            val exportedBytes = rollingCacheManager.exportCompleteTrackToFile(
                serverId = profile.id,
                trackId = track.id,
                quality = quality,
                destinationFile = tempFile
            )

            if (exportedBytes != null && exportedBytes > 0L) {
                updateBatchTrackProgress(trackKey, track.title, 0.92f)
                offlineDao.updateTrackProgress(trackKey, OfflineDownloadStatus.DOWNLOADING.name, 0.92f)
            } else {
                // 2. NETWORK PATH: Reliable streaming download via stream.view with Content-Type validation & retries
                downloadAudioWithRetry(profile, track, trackKey, quality, tempFile)
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            val localCoverPath = track.coverArtId?.let { downloadCoverArtIfNeeded(profile, it) }

            offlineDao.markTrackCompleted(
                trackKey = trackKey,
                localAudioPath = targetFile.absolutePath,
                localCoverPath = localCoverPath,
                fileSizeBytes = targetFile.length()
            )

            if (track.albumId.isNotBlank() && localCoverPath != null) {
                val albumKey = OfflineAlbumEntity.key(profile.id, track.albumId)
                val existingAlbum = offlineDao.getAlbumByKey(albumKey)
                if (existingAlbum != null && existingAlbum.localCoverPath == null) {
                    offlineDao.updateAlbumCover(albumKey, localCoverPath)
                }
            }

            // CRITICAL: Evict rolling-cache entry after moving/saving offline so storage is never duplicated
            rollingCacheManager.evictTrackAllBitrates(profile.id, track.id)
            return true
        } catch (ce: CancellationException) {
            runCatching { tempFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            offlineDao.updateTrackProgress(
                trackKey = trackKey,
                status = OfflineDownloadStatus.FAILED.name,
                progress = 0f,
                errorMessage = e.localizedMessage ?: "Ошибка загрузки"
            )
            return false
        }
    }

    private suspend fun downloadAudioWithRetry(
        profile: ServerProfileEntity,
        track: Track,
        trackKey: String,
        quality: AudioQuality,
        tempFile: File
    ) {
        val maxAttempts = 3
        var lastError: Exception? = null

        for (attempt in 1..maxAttempts) {
            try {
                if (tempFile.exists()) tempFile.delete()
                val downloadUrl = subsonicRepository.offlineDownloadUrl(profile, track.id, quality)
                val request = Request.Builder()
                    .url(downloadUrl)
                    .header("User-Agent", "WaveDrome/1.0")
                    .header("Accept-Encoding", "identity")
                    .get()
                    .build()

                val call = subsonicRepository.downloadClient.newCall(request)
                activeCalls[trackKey] = call

                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val code = response.code
                        val err = IOException("Сервер вернул HTTP $code")
                        if (code in 400..499) throw NonRetryableDownloadException(err.message ?: "HTTP $code")
                        throw err
                    }

                    val contentType = response.header("Content-Type")?.lowercase().orEmpty()
                    if (contentType.startsWith("application/json") ||
                        contentType.startsWith("text/xml") ||
                        contentType.startsWith("application/xml") ||
                        contentType.startsWith("text/html")
                    ) {
                        throw NonRetryableDownloadException("Сервер вернул ответ API вместо аудиопотока")
                    }

                    val body = response.body ?: throw IOException("Пустой поток аудио")
                    val totalLength = body.contentLength()
                    var bytesCopied = 0L
                    var lastDbProgress = 0f
                    var lastDbTimeMs = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (!scope.isActive) throw CancellationException()
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesCopied += read

                                val now = System.currentTimeMillis()
                                val progress = if (totalLength > 0L) {
                                    (bytesCopied.toFloat() / totalLength.toFloat()).coerceIn(0.02f, 0.98f)
                                } else {
                                    // Smooth estimated progress when server streams chunked audio without Content-Length
                                    val estimatedBytes = (track.durationSec.coerceAtLeast(180) * 32_000L).toFloat()
                                    (bytesCopied.toFloat() / estimatedBytes).coerceIn(0.05f, 0.92f)
                                }

                                if (progress - lastDbProgress >= 0.05f || now - lastDbTimeMs >= 300L) {
                                    lastDbProgress = progress
                                    lastDbTimeMs = now
                                    updateBatchTrackProgress(trackKey, track.title, progress)
                                    offlineDao.updateTrackProgress(
                                        trackKey,
                                        OfflineDownloadStatus.DOWNLOADING.name,
                                        progress
                                    )
                                }
                            }
                            output.flush()
                        }
                    }

                    if (bytesCopied <= 0L) {
                        throw IOException("Загруженный файл пуст")
                    }
                    if (totalLength > 0L && bytesCopied < totalLength) {
                        throw IOException("Соединение прервано до завершения загрузки")
                    }
                }
                activeCalls.remove(trackKey)
                return
            } catch (ce: CancellationException) {
                activeCalls.remove(trackKey)
                throw ce
            } catch (nre: NonRetryableDownloadException) {
                activeCalls.remove(trackKey)
                throw nre
            } catch (e: Exception) {
                activeCalls.remove(trackKey)
                lastError = e
                if (attempt < maxAttempts) {
                    delay(700L * attempt)
                }
            }
        }
        throw lastError ?: IOException("Не удалось скачать трек")
    }

    private class NonRetryableDownloadException(message: String) : IOException(message)

    private fun registerBatchTrack(trackKey: String, title: String) {
        synchronized(batchLock) {
            if (activeKeys.isEmpty()) {
                batchProgressMap.clear()
                batchTitlesMap.clear()
                batchCompletedCount = 0
            }
            activeKeys.add(trackKey)
            batchProgressMap.putIfAbsent(trackKey, 0f)
            batchTitlesMap[trackKey] = title
            publishBatchStateLocked(preferredTitle = title)
        }
    }

    private fun updateBatchTrackProgress(trackKey: String, title: String, progress: Float) {
        synchronized(batchLock) {
            if (trackKey !in activeKeys) return
            batchProgressMap[trackKey] = progress.coerceIn(0f, 1f)
            batchTitlesMap[trackKey] = title
            publishBatchStateLocked(preferredTitle = title)
        }
    }

    private fun markBatchTrackFinished(trackKey: String, succeeded: Boolean) {
        synchronized(batchLock) {
            val removed = activeKeys.remove(trackKey)
            if (removed && succeeded) {
                batchProgressMap[trackKey] = 1f
                batchCompletedCount++
            } else if (removed) {
                batchProgressMap.remove(trackKey)
                batchTitlesMap.remove(trackKey)
            }
            if (activeKeys.isEmpty()) {
                batchProgressMap.clear()
                batchTitlesMap.clear()
                batchCompletedCount = 0
                _downloadNotificationState.value = DownloadBatchState(isActive = false)
            } else {
                val nextTitle = activeKeys.firstOrNull()?.let { batchTitlesMap[it] }.orEmpty()
                publishBatchStateLocked(preferredTitle = nextTitle)
            }
        }
    }

    private fun resetBatchState() {
        synchronized(batchLock) {
            activeKeys.clear()
            batchProgressMap.clear()
            batchTitlesMap.clear()
            batchCompletedCount = 0
            _downloadNotificationState.value = DownloadBatchState(isActive = false)
        }
    }

    private fun publishBatchStateLocked(preferredTitle: String) {
        val total = batchProgressMap.size.coerceAtLeast(activeKeys.size)
        if (total == 0 || activeKeys.isEmpty()) {
            _downloadNotificationState.value = DownloadBatchState(isActive = false)
            return
        }
        val avgProgress = (batchProgressMap.values.sum() / total.toFloat()).coerceIn(0f, 1f)
        _downloadNotificationState.value = DownloadBatchState(
            isActive = true,
            totalInBatch = total,
            completedInBatch = batchCompletedCount,
            currentTrackTitle = preferredTitle.ifBlank {
                activeKeys.firstOrNull()?.let { batchTitlesMap[it] }.orEmpty()
            },
            overallProgress = avgProgress
        )
    }

    private suspend fun downloadCoverArtIfNeeded(
        profile: ServerProfileEntity,
        coverArtId: String
    ): String? = withContext(Dispatchers.IO) {
        val fileName = "${sha256Hex("${profile.id}_$coverArtId")}.jpg"
        val coverFile = resolveSafeFile(coversDir, fileName)
        if (coverFile.exists() && coverFile.length() > 0L) {
            return@withContext coverFile.absolutePath
        }
        val url = subsonicRepository.coverArtUrl(profile, coverArtId, size = 600) ?: return@withContext null
        val tempFile = resolveSafeFile(coversDir, "$fileName.tmp")
        try {
            val request = Request.Builder().url(url).get().build()
            subsonicRepository.downloadClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return@withContext null
                val bytes = res.body?.bytes() ?: return@withContext null
                if (bytes.isEmpty()) return@withContext null
                tempFile.writeBytes(bytes)
                if (coverFile.exists()) coverFile.delete()
                if (!tempFile.renameTo(coverFile)) {
                    tempFile.copyTo(coverFile, overwrite = true)
                    tempFile.delete()
                }
                coverFile.absolutePath
            }
        } catch (_: Exception) {
            tempFile.delete()
            null
        }
    }

    private fun resolveSafeFile(baseDir: File, fileName: String): File {
        val baseCanonical = baseDir.canonicalPath
        val resolved = File(baseDir, fileName).canonicalFile
        require(resolved.path.startsWith(baseCanonical + File.separator)) {
            "Unsafe file path outside storage directory"
        }
        return resolved
    }

    private fun safeDeleteFile(file: File, expectedParent: File) {
        runCatching {
            val parentPath = expectedParent.canonicalPath + File.separator
            if (file.canonicalPath.startsWith(parentPath) && file.exists()) {
                file.delete()
            }
        }
    }

    private fun sanitizeExtension(raw: String?): String {
        val cleaned = raw?.lowercase()?.filter { it.isLetterOrDigit() }?.take(6)
        return if (cleaned.isNullOrBlank()) "audio" else cleaned
    }

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(32)
    }
}
