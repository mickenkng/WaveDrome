package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Cached
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ServerProfileEntity
import com.example.model.AppPreferences
import com.example.model.AudioQuality
import com.example.model.NavTab
import com.example.model.ThemeMode
import com.example.model.formatBytes
import com.example.viewmodel.StorageStatsUiState
import kotlin.math.roundToInt

fun NavTab.displayLabel(): String = when (this) {
    NavTab.HOME -> "Главная"
    NavTab.ALBUMS -> "Альбомы"
    NavTab.TRACKS -> "Треки"
    NavTab.ARTISTS -> "Артисты"
    NavTab.PLAYLISTS -> "Плейлисты"
    NavTab.FAVORITES -> "Избранное"
    NavTab.OFFLINE -> "Офлайн"
    NavTab.SEARCH -> "Поиск"
}

fun NavTab.icon(): ImageVector = when (this) {
    NavTab.HOME -> Icons.Rounded.Home
    NavTab.ALBUMS -> Icons.Rounded.Album
    NavTab.TRACKS -> Icons.Rounded.MusicNote
    NavTab.ARTISTS -> Icons.Rounded.Person
    NavTab.PLAYLISTS -> Icons.AutoMirrored.Rounded.QueueMusic
    NavTab.FAVORITES -> Icons.Rounded.Favorite
    NavTab.OFFLINE -> Icons.Rounded.OfflinePin
    NavTab.SEARCH -> Icons.Rounded.Search
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    storageStats: StorageStatsUiState,
    servers: List<ServerProfileEntity>,
    activeServerId: Long?,
    onBack: () -> Unit,
    onOpenNavCustomizer: () -> Unit,
    onOpenOffline: () -> Unit,
    onRefreshStorage: () -> Unit,
    onRollingCacheEnabledChange: (Boolean) -> Unit,
    onRollingCacheSizeGbChange: (Int) -> Unit,
    onClearRollingCache: () -> Unit,
    onClearAllOffline: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onAudioQualityChange: (AudioQuality) -> Unit,
    onScrobbleChange: (Boolean) -> Unit,
    onGeniusApiTokenChange: (String) -> Unit,
    onSwitchServer: (Long) -> Unit,
    onAddServer: () -> Unit,
    onEditServer: (ServerProfileEntity) -> Unit,
    onDeleteServer: (Long) -> Unit,
    bottomPadding: PaddingValues
) {
    var showConfirmClearOffline by remember { mutableStateOf(false) }
    var geniusTokenInput by remember(preferences.geniusApiToken) { mutableStateOf(preferences.geniusApiToken) }
    var showGeniusToken by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onRefreshStorage()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Настройки", style = MaterialTheme.typography.headlineSmall) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Bottom Navigation Bar Customization
            item {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                        .clickable(onClick = onOpenNavCustomizer)
                        .testTag("settings_open_nav_customizer")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Нижняя панель навигации",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = preferences.visibleTabs.joinToString(" • ") { it.displayLabel() },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // 2. Storage: Rolling Cache & Offline Downloads
            item {
                SettingsSectionCard(title = "Хранилище и кэш") {
                    // Rolling cache block
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Cached,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Кольцевой кэш (Rolling Cache)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                val statusText = if (!preferences.rollingCacheEnabled) {
                                    "Отключен"
                                } else {
                                    "Занято ${formatBytes(storageStats.rollingCacheUsedBytes)} из ${preferences.rollingCacheSizeGb} ГБ"
                                }
                                Text(
                                    text = statusText,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = preferences.rollingCacheEnabled,
                            onCheckedChange = onRollingCacheEnabledChange,
                            modifier = Modifier.testTag("settings_rolling_cache_switch")
                        )
                    }

                    if (preferences.rollingCacheEnabled) {
                        val limit = storageStats.rollingCacheLimitBytes.coerceAtLeast(1L)
                        val fraction = (storageStats.rollingCacheUsedBytes.toFloat() / limit.toFloat()).coerceIn(0f, 1f)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { fraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Треки кэшируются автоматически при прослушивании. Сохраненная офлайн-музыка исключена из кольцевого кэша для экономии места.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (preferences.rollingCacheEnabled) {
                        Spacer(Modifier.height(12.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Размер кэша",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                text = "${preferences.rollingCacheSizeGb} ГБ",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = preferences.rollingCacheSizeGb.toFloat(),
                            onValueChange = { onRollingCacheSizeGbChange(it.roundToInt()) },
                            valueRange = AppPreferences.MIN_CACHE_GB.toFloat()..AppPreferences.MAX_CACHE_GB.toFloat(),
                            steps = AppPreferences.MAX_CACHE_GB - AppPreferences.MIN_CACHE_GB - 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_rolling_cache_slider")
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "${AppPreferences.MIN_CACHE_GB} ГБ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${AppPreferences.MAX_CACHE_GB} ГБ",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        TextButton(
                            onClick = onClearRollingCache,
                            enabled = storageStats.rollingCacheUsedBytes > 0L,
                            modifier = Modifier.testTag("settings_clear_rolling_cache")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Очистить кэш")
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Spacer(Modifier.height(14.dp))

                    // Permanent Offline storage block
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OfflinePin,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Офлайн-загрузки",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${storageStats.offlineTracksCount} треков • ${storageStats.offlineAlbumsCount} альбомов • ${formatBytes(storageStats.offlineUsedBytes)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = onOpenOffline,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_open_offline")
                        ) {
                            Text("Открыть офлайн")
                        }
                        if (storageStats.offlineTracksCount > 0 || storageStats.offlineAlbumsCount > 0) {
                            OutlinedButton(
                                onClick = { showConfirmClearOffline = true },
                                shape = CircleShape,
                                modifier = Modifier.testTag("settings_clear_offline_button")
                            ) {
                                Text("Удалить все")
                            }
                        }
                    }
                }
            }

            // 3. Appearance & Monet Dynamic Color
            item {
                SettingsSectionCard(title = "Оформление") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Системные цвета (Monet)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                        "Адаптация палитры под обои смартфона"
                                    } else {
                                        "Требуется Android 12 или новее"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = preferences.useDynamicColor,
                            onCheckedChange = onDynamicColorChange,
                            enabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                            modifier = Modifier.testTag("settings_monet_switch")
                        )
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Тема оформления",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.SYSTEM to "Системная",
                            ThemeMode.LIGHT to "Светлая",
                            ThemeMode.DARK to "Темная"
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = preferences.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(label) },
                                shape = CircleShape,
                                modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                            )
                        }
                    }
                }
            }

            // 4. Playback & Streaming
            item {
                SettingsSectionCard(title = "Воспроизведение") {
                    Text(
                        text = "Качество стриминга и загрузок",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "От экономичного битрейта до Lossless FLAC и исходного файла без перекодирования.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AudioQuality.entries.forEach { option ->
                            FilterChip(
                                selected = preferences.audioQuality == option,
                                onClick = { onAudioQualityChange(option) },
                                label = { Text(option.label) },
                                shape = CircleShape,
                                modifier = Modifier.testTag("audio_quality_${option.id}")
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Скробблинг прослушиваний", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Отправлять историю прослушивания на Navidrome / Subsonic",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Switch(
                            checked = preferences.scrobbleEnabled,
                            onCheckedChange = onScrobbleChange,
                            modifier = Modifier.testTag("settings_scrobble_switch")
                        )
                    }
                }
            }

            // 4.5. Lyrics Sources & Optional Genius API Token
            item {
                SettingsSectionCard(title = "Тексты песен") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Genius API (Client Access Token)",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (preferences.geniusApiToken.isNotBlank()) {
                                    "Подключен • резервный источник после OpenSubsonic и LRCLIB"
                                } else {
                                    "Не задан • используются OpenSubsonic и LRCLIB"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Укажите свой Client Access Token с genius.com/api-clients, чтобы искать тексты через Genius API, если их нет на сервере и в LRCLIB.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = geniusTokenInput,
                        onValueChange = { geniusTokenInput = it },
                        label = { Text("Genius Access Token") },
                        placeholder = { Text("Вставьте токен доступа") },
                        singleLine = true,
                        visualTransformation = if (showGeniusToken) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { showGeniusToken = !showGeniusToken },
                                modifier = Modifier.testTag("settings_genius_token_visibility")
                            ) {
                                Icon(
                                    imageVector = if (showGeniusToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showGeniusToken) "Скрыть токен" else "Показать токен"
                                )
                            }
                        },
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_genius_token_input")
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(
                            onClick = { onGeniusApiTokenChange(geniusTokenInput) },
                            enabled = geniusTokenInput.trim() != preferences.geniusApiToken,
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("settings_genius_token_save")
                        ) {
                            Text("Сохранить токен")
                        }
                        if (preferences.geniusApiToken.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    geniusTokenInput = ""
                                    onGeniusApiTokenChange("")
                                },
                                shape = CircleShape,
                                modifier = Modifier.testTag("settings_genius_token_clear")
                            ) {
                                Text("Удалить")
                            }
                        }
                    }
                }
            }

            // 5. Servers Management
            item {
                SettingsSectionCard(title = "Серверы") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        servers.forEach { server ->
                            val isActive = server.id == activeServerId
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { onSwitchServer(server.id) }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isActive) Icons.Rounded.Check else Icons.Rounded.Dns,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = server.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = server.baseUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onEditServer(server) }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Редактировать")
                                    }
                                    if (servers.size > 1) {
                                        IconButton(onClick = { onDeleteServer(server.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Удалить")
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        FilledTonalButton(
                            onClick = onAddServer,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_add_server_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Добавить сервер")
                        }
                    }
                }
            }
        }
    }

    if (showConfirmClearOffline) {
        AlertDialog(
            onDismissRequest = { showConfirmClearOffline = false },
            shape = RoundedCornerShape(28.dp),
            title = { Text("Удалить все офлайн-загрузки?") },
            text = {
                Text(
                    "Будут удалены все сохраненные офлайн-треки и альбомы (${formatBytes(storageStats.offlineUsedBytes)}). Музыка останется на вашем сервере."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmClearOffline = false
                        onClearAllOffline()
                    },
                    shape = CircleShape
                ) {
                    Text("Удалить")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearOffline = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BottomBarCustomizerScreen(
    visibleTabs: List<NavTab>,
    onBack: () -> Unit,
    onToggleTab: (NavTab) -> Unit,
    onMoveUp: (NavTab) -> Unit,
    onMoveDown: (NavTab) -> Unit,
    onReset: () -> Unit,
    bottomPadding: PaddingValues
) {
    val orderedAllTabs = remember(visibleTabs) {
        visibleTabs + NavTab.entries.filter { it !in visibleTabs }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Нижняя панель", style = MaterialTheme.typography.headlineSmall) },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("nav_customizer_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
            },
            actions = {
                IconButton(onClick = onReset, modifier = Modifier.testTag("nav_customizer_reset")) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = "Сбросить по умолчанию")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = bottomPadding.calculateBottomPadding() + 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Text(
                    text = "Предпросмотр панели (${visibleTabs.size} из ${NavTab.MAX_TABS})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(26.dp))
                ) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        visibleTabs.forEachIndexed { idx, tab ->
                            NavigationBarItem(
                                selected = idx == 0,
                                onClick = {},
                                icon = { Icon(tab.icon(), contentDescription = tab.displayLabel()) },
                                label = {
                                    Text(
                                        text = tab.displayLabel(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Включите от ${NavTab.MIN_TABS} до ${NavTab.MAX_TABS} вкладок и расставьте их в удобном порядке.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                Spacer(Modifier.height(6.dp))
            }

            items(orderedAllTabs, key = { it.route }) { tab ->
                val activeIndex = visibleTabs.indexOf(tab)
                val isEnabled = activeIndex != -1

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = if (isEnabled) {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("customizer_tab_${tab.route}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(
                            imageVector = tab.icon(),
                            contentDescription = null,
                            tint = if (isEnabled) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            }
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.displayLabel(),
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isEnabled) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            if (isEnabled) {
                                Text(
                                    text = "Позиция ${activeIndex + 1}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isEnabled) {
                            IconButton(
                                onClick = { onMoveUp(tab) },
                                enabled = activeIndex > 0,
                                modifier = Modifier.testTag("customizer_up_${tab.route}")
                            ) {
                                Icon(Icons.Rounded.ArrowUpward, contentDescription = "Выше")
                            }
                            IconButton(
                                onClick = { onMoveDown(tab) },
                                enabled = activeIndex < visibleTabs.lastIndex,
                                modifier = Modifier.testTag("customizer_down_${tab.route}")
                            ) {
                                Icon(Icons.Rounded.ArrowDownward, contentDescription = "Ниже")
                            }
                        }

                        Switch(
                            checked = isEnabled,
                            onCheckedChange = { onToggleTab(tab) },
                            modifier = Modifier.testTag("customizer_switch_${tab.route}")
                        )
                    }
                }
            }
        }
    }
}
