package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.navigation.WaveDromeApp
import com.example.ui.theme.WaveDromeTheme
import com.example.viewmodel.LibraryViewModel
import com.example.viewmodel.OfflineViewModel
import com.example.viewmodel.PlayerViewModel
import com.example.viewmodel.ServerViewModel
import com.example.viewmodel.SettingsViewModel

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as WaveDromeApplication

        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return when {
                    modelClass.isAssignableFrom(ServerViewModel::class.java) -> ServerViewModel(
                        serverDao = app.database.serverProfileDao(),
                        subsonicRepository = app.subsonicRepository,
                        playbackController = app.playbackController
                    ) as T

                    modelClass.isAssignableFrom(LibraryViewModel::class.java) -> LibraryViewModel(
                        serverDao = app.database.serverProfileDao(),
                        subsonicRepository = app.subsonicRepository,
                        offlineRepository = app.offlineRepository,
                        playbackController = app.playbackController
                    ) as T

                    modelClass.isAssignableFrom(OfflineViewModel::class.java) -> OfflineViewModel(
                        offlineRepository = app.offlineRepository,
                        serverDao = app.database.serverProfileDao(),
                        preferencesRepository = app.preferencesRepository
                    ) as T

                    modelClass.isAssignableFrom(PlayerViewModel::class.java) -> PlayerViewModel(
                        playbackController = app.playbackController,
                        lyricsRepository = app.lyricsRepository,
                        serverDao = app.database.serverProfileDao(),
                        preferencesRepository = app.preferencesRepository
                    ) as T

                    modelClass.isAssignableFrom(SettingsViewModel::class.java) -> SettingsViewModel(
                        preferencesRepository = app.preferencesRepository,
                        rollingCacheManager = app.rollingCacheManager,
                        offlineRepository = app.offlineRepository,
                        lyricsRepository = app.lyricsRepository
                    ) as T

                    else -> throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
        }

        setContent {
            val settingsViewModel: SettingsViewModel = viewModel(factory = factory)
            val serverViewModel: ServerViewModel = viewModel(factory = factory)
            val libraryViewModel: LibraryViewModel = viewModel(factory = factory)
            val offlineViewModel: OfflineViewModel = viewModel(factory = factory)
            val playerViewModel: PlayerViewModel = viewModel(factory = factory)

            val preferences by settingsViewModel.preferences.collectAsStateWithLifecycle()

            WaveDromeTheme(
                themeMode = preferences.themeMode,
                dynamicColor = preferences.useDynamicColor
            ) {
                WaveDromeApp(
                    serverViewModel = serverViewModel,
                    libraryViewModel = libraryViewModel,
                    offlineViewModel = offlineViewModel,
                    playerViewModel = playerViewModel,
                    settingsViewModel = settingsViewModel
                )
            }
        }
    }
}
