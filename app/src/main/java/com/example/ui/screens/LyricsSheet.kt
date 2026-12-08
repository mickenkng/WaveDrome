package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.LyricsData
import com.example.model.Track
import com.example.model.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricsBottomSheet(
    track: Track,
    positionMs: Long,
    lyricsState: UiState<LyricsData?>,
    geniusUrl: String,
    hasGeniusToken: Boolean,
    onRefresh: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val openGenius: (String) -> Unit = { url ->
        if (url.startsWith("https://genius.com/", ignoreCase = true)) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("lyrics_refresh_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Обновить текст")
                }
            }

            Spacer(Modifier.height(10.dp))

            // Source pill + Genius shortcut row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val sourceLabel = (lyricsState as? UiState.Success)?.data?.sourceLabel
                if (sourceLabel != null) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = sourceLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(1.dp))
                }

                val targetGeniusUrl = (lyricsState as? UiState.Success)?.data?.geniusUrl ?: geniusUrl
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { openGenius(targetGeniusUrl) }
                        .testTag("lyrics_open_genius_chip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Открыть на Genius",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            when (lyricsState) {
                is UiState.Loading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (hasGeniusToken) {
                                    "Ищем текст в OpenSubsonic, LRCLIB и Genius…"
                                } else {
                                    "Ищем текст на сервере и в LRCLIB…"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                is UiState.Error -> {
                    LyricsNotFoundView(
                        title = "Не удалось загрузить текст",
                        subtitle = lyricsState.message,
                        geniusButtonLabel = "Открыть на Genius",
                        onOpenGenius = { openGenius(geniusUrl) },
                        onRetry = onRefresh,
                        modifier = Modifier.weight(1f)
                    )
                }

                is UiState.Success -> {
                    val data = lyricsState.data
                    if (data == null || data.lines.isEmpty()) {
                        val exactUrl = data?.geniusUrl?.takeIf { it.isNotBlank() } ?: geniusUrl
                        val hasExactSongPage = exactUrl != geniusUrl && exactUrl.startsWith("https://genius.com/", ignoreCase = true)
                        LyricsNotFoundView(
                            title = if (hasExactSongPage) "Страница найдена на Genius" else "Текст песни не найден",
                            subtitle = when {
                                hasExactSongPage -> "Genius ограничил автоматическую загрузку текста, но мы нашли точную страницу трека."
                                hasGeniusToken -> "Текст не найден на сервере, в LRCLIB и Genius API. Вы можете открыть поиск на Genius."
                                else -> "На сервере OpenSubsonic и в LRCLIB нет текста для этого трека. Можно добавить токен Genius API в Настройках или открыть Genius вручную."
                            },
                            geniusButtonLabel = if (hasExactSongPage) "Открыть песню на Genius" else "Открыть на Genius",
                            onOpenGenius = { openGenius(exactUrl) },
                            onRetry = onRefresh,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        val listState = rememberLazyListState()
                        val activeIndex = remember(positionMs, data.lines, data.isSynced) {
                            if (!data.isSynced) -1
                            else data.lines.indexOfLast { (it.startMs ?: Long.MAX_VALUE) <= positionMs + 250L }
                        }

                        LaunchedEffect(activeIndex) {
                            if (data.isSynced && activeIndex >= 0) {
                                val target = (activeIndex - 2).coerceAtLeast(0)
                                listState.animateScrollToItem(target)
                            }
                        }

                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("lyrics_lines_list")
                        ) {
                            itemsIndexed(data.lines) { idx, line ->
                                val isActive = data.isSynced && idx == activeIndex
                                val textColor by animateColorAsState(
                                    targetValue = when {
                                        !data.isSynced -> MaterialTheme.colorScheme.onSurface
                                        isActive -> MaterialTheme.colorScheme.primary
                                        idx < activeIndex -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                                    },
                                    label = "lyrics_line_color"
                                )

                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                    } else {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .then(
                                            if (line.startMs != null) {
                                                Modifier.clickable { onSeekTo(line.startMs) }
                                            } else Modifier
                                        )
                                ) {
                                    Text(
                                        text = line.text,
                                        style = if (isActive) {
                                            MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                                        } else {
                                            MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium)
                                        },
                                        color = textColor,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsNotFoundView(
    title: String,
    subtitle: String,
    geniusButtonLabel: String,
    onOpenGenius: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onOpenGenius,
            shape = CircleShape,
            modifier = Modifier.testTag("lyrics_empty_genius_button")
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(geniusButtonLabel)
        }
        Spacer(Modifier.height(8.dp))
        FilledTonalButton(onClick = onRetry, shape = CircleShape) {
            Text("Повторить поиск")
        }
    }
}
