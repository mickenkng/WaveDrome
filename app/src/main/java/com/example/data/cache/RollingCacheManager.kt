package com.example.data.cache

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.io.FileOutputStream
import java.util.TreeSet

/**
 * LRU CacheEvictor whose maximum byte capacity can be updated live from App Settings
 * without releasing or recreating the underlying SimpleCache while ExoPlayer is active.
 */
@OptIn(UnstableApi::class)
class DynamicLruCacheEvictor(
    initialMaxBytes: Long,
    private val onUsageChanged: (Long) -> Unit
) : CacheEvictor {

    @Volatile
    var maxBytes: Long = initialMaxBytes.coerceAtLeast(0L)

    private val lock = Any()
    private val leastRecentlyUsed = TreeSet<CacheSpan> { a, b ->
        val diff = a.lastTouchTimestamp - b.lastTouchTimestamp
        if (diff == 0L) a.compareTo(b) else if (diff < 0L) -1 else 1
    }
    private var currentSize: Long = 0L

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() {
        synchronized(lock) {
            onUsageChanged(currentSize)
        }
    }

    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        if (length != -1L) {
            evictCache(cache, length)
        }
    }

    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            leastRecentlyUsed.add(span)
            currentSize += span.length
        }
        evictCache(cache, 0L)
        synchronized(lock) {
            onUsageChanged(currentSize)
        }
    }

    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        synchronized(lock) {
            leastRecentlyUsed.remove(span)
            currentSize = (currentSize - span.length).coerceAtLeast(0L)
            onUsageChanged(currentSize)
        }
    }

    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        onSpanRemoved(cache, oldSpan)
        onSpanAdded(cache, newSpan)
    }

    fun updateLimitAndEvict(cache: Cache, newMaxBytes: Long) {
        maxBytes = newMaxBytes.coerceAtLeast(0L)
        evictCache(cache, 0L)
        synchronized(lock) {
            onUsageChanged(currentSize)
        }
    }

    private fun evictCache(cache: Cache, requiredSpace: Long) {
        val limit = maxBytes
        while (true) {
            val spanToRemove: CacheSpan? = synchronized(lock) {
                if (currentSize + requiredSpace <= limit || leastRecentlyUsed.isEmpty()) {
                    null
                } else {
                    leastRecentlyUsed.first()
                }
            }
            if (spanToRemove == null) break
            try {
                cache.removeSpan(spanToRemove)
            } catch (_: Exception) {
                synchronized(lock) {
                    leastRecentlyUsed.remove(spanToRemove)
                }
            }
        }
    }
}

/**
 * Routes local offline audio files (`file://` / `content://`) directly to [directDataSource]
 * so offline-saved music NEVER enters the rolling cache, while remote HTTP(S) streams flow
 * through [cacheDataSource] when rolling cache is enabled.
 */
@OptIn(UnstableApi::class)
private class RoutingAudioDataSource(
    private val cacheDataSource: DataSource,
    private val directDataSource: DataSource,
    private val isRollingCacheEnabled: () -> Boolean,
    private val onStreamClosed: () -> Unit
) : DataSource {

    private var activeDataSource: DataSource? = null

    override fun addTransferListener(transferListener: TransferListener) {
        cacheDataSource.addTransferListener(transferListener)
        directDataSource.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val scheme = dataSpec.uri.scheme?.lowercase()
        val isLocal = scheme == "file" || scheme == "content" || scheme == "android.resource"
        val target = if (isLocal || !isRollingCacheEnabled()) {
            directDataSource
        } else {
            cacheDataSource
        }
        activeDataSource = target
        return target.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        return activeDataSource?.read(buffer, offset, length) ?: -1
    }

    override fun getUri(): Uri? = activeDataSource?.uri

    override fun getResponseHeaders(): Map<String, List<String>> {
        return activeDataSource?.responseHeaders ?: emptyMap()
    }

    override fun close() {
        try {
            activeDataSource?.close()
        } finally {
            activeDataSource = null
            onStreamClosed()
        }
    }
}

@OptIn(UnstableApi::class)
class RollingCacheManager(
    context: Context,
    initialLimitMb: Int = 2048
) {
    private val appContext = context.applicationContext
    private val cacheDir = File(appContext.cacheDir, "rolling_audio_cache").apply { mkdirs() }
    private val databaseProvider = StandaloneDatabaseProvider(appContext)

    private val _usageBytes = MutableStateFlow(0L)
    val usageBytes: StateFlow<Long> = _usageBytes.asStateFlow()

    private val _limitBytes = MutableStateFlow(initialLimitMb.toLong() * 1024L * 1024L)
    val limitBytes: StateFlow<Long> = _limitBytes.asStateFlow()

    private val evictor = DynamicLruCacheEvictor(
        initialMaxBytes = _limitBytes.value,
        onUsageChanged = { bytes -> _usageBytes.value = bytes }
    )

    private val simpleCache: SimpleCache = SimpleCache(cacheDir, evictor, databaseProvider)

    private val httpDataSourceFactory: DefaultHttpDataSource.Factory = DefaultHttpDataSource.Factory()
        .setUserAgent("WaveDrome/1.0")
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(15_000)
        .setReadTimeoutMs(30_000)

    private val directDataSourceFactory: DataSource.Factory =
        DefaultDataSource.Factory(appContext, httpDataSourceFactory)

    private val cacheDataSourceFactory: CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(simpleCache)
        .setUpstreamDataSourceFactory(httpDataSourceFactory)
        .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

    init {
        refreshUsage()
    }

    fun createRoutingDataSourceFactory(): DataSource.Factory {
        return DataSource.Factory {
            RoutingAudioDataSource(
                cacheDataSource = cacheDataSourceFactory.createDataSource(),
                directDataSource = directDataSourceFactory.createDataSource(),
                isRollingCacheEnabled = { _limitBytes.value > 0L },
                onStreamClosed = { refreshUsage() }
            )
        }
    }

    fun updateLimitMb(sizeMb: Int) {
        val bytes = sizeMb.coerceAtLeast(0).toLong() * 1024L * 1024L
        _limitBytes.value = bytes
        evictor.updateLimitAndEvict(simpleCache, bytes)
        refreshUsage()
    }

    /**
     * Immediately removes any rolling-cache entries belonging to a track that has been
     * saved permanently for offline playback, preventing duplicate storage consumption.
     */
    fun evictTrackAllBitrates(serverId: Long, trackId: String) {
        val prefix = "wd_s${serverId}_t${trackId}_"
        val keysToRemove = simpleCache.keys.filter { it.startsWith(prefix) }
        keysToRemove.forEach { key ->
            runCatching { simpleCache.removeResource(key) }
        }
        refreshUsage()
    }

    fun isTrackCached(serverId: Long, trackId: String, quality: com.example.model.AudioQuality): Boolean {
        val key = "wd_s${serverId}_t${trackId}_q${quality.id}"
        return runCatching { simpleCache.getCachedSpans(key).isNotEmpty() }.getOrDefault(false)
    }

    /**
     * Checks whether the full audio stream for (serverId, trackId, quality) is already 100% cached
     * in Rolling Cache and copies it directly into [destinationFile] with zero network traffic.
     * Returns the number of bytes written if complete, or null if not fully cached.
     */
    fun exportCompleteTrackToFile(
        serverId: Long,
        trackId: String,
        quality: com.example.model.AudioQuality,
        destinationFile: File
    ): Long? {
        val key = "wd_s${serverId}_t${trackId}_q${quality.id}"
        return runCatching {
            val metadata = simpleCache.getContentMetadata(key)
            val contentLength = ContentMetadata.getContentLength(metadata)
            if (contentLength <= 0L) return@runCatching null

            val cachedBytes = simpleCache.getCachedBytes(key, 0L, contentLength)
            if (cachedBytes < contentLength) return@runCatching null

            val readOnlySource = CacheDataSource.Factory()
                .setCache(simpleCache)
                .setUpstreamDataSourceFactory(null)
                .setCacheWriteDataSinkFactory(null)
                .createDataSource()

            val dataSpec = DataSpec.Builder()
                .setUri(Uri.EMPTY)
                .setKey(key)
                .setPosition(0L)
                .setLength(contentLength)
                .build()

            var totalWritten = 0L
            try {
                readOnlySource.open(dataSpec)
                FileOutputStream(destinationFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = readOnlySource.read(buffer, 0, buffer.size)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        totalWritten += read
                    }
                    output.flush()
                }
            } finally {
                runCatching { readOnlySource.close() }
            }

            if (totalWritten == contentLength && totalWritten > 0L) {
                totalWritten
            } else {
                destinationFile.delete()
                null
            }
        }.onFailure {
            runCatching { destinationFile.delete() }
        }.getOrNull()
    }

    fun clearAll() {
        val allKeys = simpleCache.keys.toList()
        allKeys.forEach { key ->
            runCatching { simpleCache.removeResource(key) }
        }
        refreshUsage()
    }

    fun refreshUsage() {
        _usageBytes.value = runCatching { simpleCache.cacheSpace }.getOrDefault(0L)
    }

    fun release() {
        runCatching { simpleCache.release() }
    }
}
