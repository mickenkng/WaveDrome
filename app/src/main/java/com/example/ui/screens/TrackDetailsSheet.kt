package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AudioQuality
import com.example.model.AudioSourceType
import com.example.model.OfflineDownloadStatus
import com.example.model.OfflineTrackState
import com.example.model.Track
import com.example.model.formatBytes
import com.example.model.formatDuration
import com.example.model.formatDurationMs
import com.example.ui.components.CoverArtImage
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackDetailsBottomSheet(
    track: Track,
    durationMs: Long,
    sourceType: AudioSourceType,
    audioQuality: AudioQuality,
    offlineTrackState: OfflineTrackState?,
    activeServerName: String?,
    coverModel: Any?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isOfflineSaved = offlineTrackState?.status == OfflineDownloadStatus.COMPLETED ||
        sourceType == AudioSourceType.OFFLINE

    val localFileSizeBytes = rememberLocalFileSize(track, offlineTrackState)
    val formattedDuration = if (durationMs > 0L) {
        formatDurationMs(durationMs)
    } else if (track.durationSec > 0) {
        formatDuration(track.durationSec)
    } else {
        "—"
    }

    val sourceDescription = when {
        isOfflineSaved -> "Офлайн-хранилище (локальный файл)"
        sourceType == AudioSourceType.CACHED -> "Кольцевой кэш (Rolling Cache)"
        else -> "Потоковое воспроизведение с сервера"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("track_details_sheet")
        ) {
            Text(
                text = "Сведения о треке",
                style = MaterialTheme.typography.headlineSmall
            )

            // Compact Track Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CoverArtImage(
                    model = coverModel,
                    contentDescription = track.title,
                    modifier = Modifier.size(56.dp),
                    shape = RoundedCornerShape(16.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Metadata Section
            val metadataRows = buildList {
                add("Название" to track.title)
                add("Исполнитель" to track.artist)
                if (track.album.isNotBlank()) add("Альбом" to track.album)
                track.year?.takeIf { it > 0 }?.let { add("Год" to it.toString()) }
                track.genre?.takeIf { it.isNotBlank() }?.let { add("Жанр" to it) }
                if (track.trackNumber > 0) add("Номер трека" to track.trackNumber.toString())
                add("Длительность" to formattedDuration)
            }
            MetadataGroupCard(title = "Метаданные", rows = metadataRows)

            // File & Playback Parameters Section
            val fileRows = buildList {
                add("Источник" to sourceDescription)
                track.suffix?.takeIf { it.isNotBlank() }?.let { add("Формат файла" to it.uppercase()) }
                track.bitRate?.takeIf { it > 0 }?.let { add("Битрейт оригинала" to "$it kbps") }
                add("Качество в настройках" to audioQuality.label)
                if (localFileSizeBytes > 0L) {
                    add("Размер на устройстве" to formatBytes(localFileSizeBytes))
                }
                activeServerName?.takeIf { it.isNotBlank() }?.let { add("Сервер" to it) }
                add("ID трека" to track.id)
            }
            MetadataGroupCard(title = "Параметры файла", rows = fileRows)
        }
    }
}

@Composable
private fun rememberLocalFileSize(track: Track, offlineState: OfflineTrackState?): Long {
    val stateBytes = offlineState?.fileSizeBytes ?: 0L
    if (stateBytes > 0L) return stateBytes
    val path = offlineState?.localAudioPath ?: track.localAudioPath ?: return 0L
    val file = File(path)
    return if (file.exists()) file.length() else 0L
}

@Composable
private fun MetadataGroupCard(
    title: String,
    rows: List<Pair<String, String>>
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(10.dp))
            rows.forEachIndexed { index, (label, value) ->
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(0.44f)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(0.56f)
                    )
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        }
    }
}
