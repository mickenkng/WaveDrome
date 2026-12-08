package com.example

import android.app.Application
import com.example.data.cache.RollingCacheManager
import com.example.data.local.PreferencesRepository
import com.example.data.local.WaveDromeDatabase
import com.example.data.offline.OfflineRepository
import com.example.data.remote.SubsonicApiClient
import com.example.data.remote.SubsonicRepository
import com.example.player.PlaybackController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WaveDromeApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: WaveDromeDatabase
        private set

    lateinit var preferencesRepository: PreferencesRepository
        private set

    lateinit var playbackStateStore: com.example.data.local.PlaybackStateStore
        private set

    lateinit var apiClient: SubsonicApiClient
        private set

    lateinit var subsonicRepository: SubsonicRepository
        private set

    lateinit var lyricsRepository: com.example.data.remote.LyricsRepository
        private set

    lateinit var rollingCacheManager: RollingCacheManager
        private set

    lateinit var offlineRepository: OfflineRepository
        private set

    lateinit var playbackController: PlaybackController
        private set

    override fun onCreate() {
        super.onCreate()
        database = WaveDromeDatabase.getInstance(this)
        preferencesRepository = PreferencesRepository(this)
        playbackStateStore = com.example.data.local.PlaybackStateStore(this)
        apiClient = SubsonicApiClient()
        subsonicRepository = SubsonicRepository(apiClient)
        lyricsRepository = com.example.data.remote.LyricsRepository(subsonicRepository)
        rollingCacheManager = RollingCacheManager(this)
        offlineRepository = OfflineRepository(
            context = this,
            offlineDao = database.offlineDao(),
            subsonicRepository = subsonicRepository,
            rollingCacheManager = rollingCacheManager
        )
        playbackController = PlaybackController(
            context = this,
            subsonicRepository = subsonicRepository,
            offlineRepository = offlineRepository,
            rollingCacheManager = rollingCacheManager,
            preferencesRepository = preferencesRepository,
            playbackStateStore = playbackStateStore,
            serverDao = database.serverProfileDao()
        )

        // Keep RollingCacheManager capacity synchronized with user settings (1–10 GB or Off)
        appScope.launch {
            preferencesRepository.preferencesFlow
                .map { it.effectiveRollingCacheMb }
                .distinctUntilChanged()
                .collect { limitMb ->
                    rollingCacheManager.updateLimitMb(limitMb)
                }
        }
    }
}
