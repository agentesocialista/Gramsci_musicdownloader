package com.gramsci.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.Settings
import com.gramsci.app.data.TrackEntity
import com.gramsci.app.player.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerSheet(
    playerViewModel: PlayerViewModel,
    repository: LibraryRepository,
    settings: Settings,
) {
    val ui by playerViewModel.uiState.collectAsState()
    val controller by playerViewModel.controller.collectAsState()
    val all by repository.all.collectAsState(emptyList())
    val currentTrack = all.firstOrNull { it.id == controller?.currentMediaItem?.mediaId }

    var expanded by remember { mutableStateOf(false) }
    var position by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var dragPosition by remember { mutableLongStateOf(0L) }

    LaunchedEffect(ui.isPlaying, ui.currentIndex) {
        while (true) {
            position = controller?.currentPosition ?: 0L
            delay(250L)
        }
    }
    LaunchedEffect(ui.currentIndex) {
        dragging = false
        dragPosition = 0L
        position = 0L
    }

    if (!ui.hasTrack) return

    val duration = controller?.duration?.takeIf { it > 0 } ?: 0L
    val shownPosition = if (dragging) dragPosition else position.coerceAtMost(duration)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable { expanded = true },
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        shadowElevation = 2.dp,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SheetCover(currentTrack, settings, 44.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        ui.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        ui.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = { playerViewModel.togglePlayPause() }) {
                    Icon(
                        if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (ui.isPlaying) "Pausa" else "Riproduci",
                    )
                }
                IconButton(onClick = { playerViewModel.next() }) {
                    Icon(Icons.Default.SkipNext, contentDescription = "Brano successivo")
                }
            }
            if (duration > 0) {
                LinearProgressIndicator(
                    progress = { shownPosition.toFloat() / duration },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                )
            }
        }
    }

    if (expanded) {
        ModalBottomSheet(
            onDismissRequest = { expanded = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            ExpandedPlayer(
                playerViewModel = playerViewModel,
                repository = repository,
                settings = settings,
                currentTrack = currentTrack,
                ui = ui,
                position = shownPosition,
                duration = duration,
                onCollapse = { expanded = false },
                onDrag = { value ->
                    dragPosition = value.toLong()
                    dragging = true
                },
                onDragFinish = {
                    position = dragPosition
                    playerViewModel.seekTo(dragPosition)
                    dragging = false
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpandedPlayer(
    playerViewModel: PlayerViewModel,
    repository: LibraryRepository,
    settings: Settings,
    currentTrack: TrackEntity?,
    ui: com.gramsci.app.player.PlayerUiState,
    position: Long,
    duration: Long,
    onCollapse: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragFinish: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    val configuration = LocalConfiguration.current
    val coverSize = (configuration.screenWidthDp.dp - 72.dp)
        .coerceAtMost(configuration.screenHeightDp.dp * 0.34f)
        .coerceIn(180.dp, 320.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCollapse) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Chiudi player")
            }
            Text(
                "In riproduzione",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
            IconButton(onClick = { tab = 1 }) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Coda")
            }
        }

        if (tab == 0) {
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                SheetCover(currentTrack, settings, coverSize)
                Spacer(Modifier.height(16.dp))
                Text(
                    ui.title,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    ui.artist,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (ui.album.isNotBlank()) {
                    Text(
                        ui.album,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Spacer(Modifier.height(20.dp))
                Slider(
                    value = position.coerceAtMost(duration).toFloat(),
                    onValueChange = onDrag,
                    onValueChangeFinished = onDragFinish,
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(),
                    enabled = duration > 0,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(formatTime(position), style = MaterialTheme.typography.bodySmall)
                    Text(
                        "-${formatTime((duration - position).coerceAtLeast(0))}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { playerViewModel.toggleShuffle() }) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Ordine casuale",
                            tint = if (ui.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(onClick = { playerViewModel.previous() }) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Brano precedente")
                    }
                    FilledIconButton(
                        onClick = { playerViewModel.togglePlayPause() },
                        modifier = Modifier.size(72.dp),
                        shape = CircleShape,
                    ) {
                        Icon(
                            if (ui.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (ui.isPlaying) "Pausa" else "Riproduci",
                            modifier = Modifier.size(36.dp),
                        )
                    }
                    IconButton(onClick = { playerViewModel.next() }) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Brano successivo")
                    }
                    IconButton(onClick = { playerViewModel.cycleRepeat() }) {
                        Icon(
                            if (ui.repeatMode == Player.REPEAT_MODE_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                            contentDescription = "Ripeti",
                            tint = if (ui.repeatMode != Player.REPEAT_MODE_OFF) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    IconButton(
                        onClick = {
                            currentTrack?.let { track ->
                                scope.launch { repository.toggleFavorite(track.id, track.favorite) }
                            }
                        },
                    ) {
                        Icon(
                            if (currentTrack?.favorite == true) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Preferito",
                        )
                    }
                    IconButton(onClick = { tab = 1 }) {
                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Coda")
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Text(
                    "Coda",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(ui.queue) { index, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverBox(item.coverPath, settings, 48.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "${index + 1}. ${item.title}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (index == ui.currentIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { playerViewModel.skipToQueueItem(index) },
                            )
                            IconButton(onClick = { playerViewModel.moveInQueue(index, (index - 1).coerceAtLeast(0)) }) {
                                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Sposta su")
                            }
                            IconButton(
                                onClick = {
                                    playerViewModel.moveInQueue(index, (index + 1).coerceAtMost(ui.queue.lastIndex))
                                },
                            ) {
                                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Sposta giù")
                            }
                            IconButton(onClick = { playerViewModel.removeFromQueue(index) }) {
                                Icon(Icons.Default.Close, contentDescription = "Rimuovi dalla coda")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetCover(track: TrackEntity?, settings: Settings, size: androidx.compose.ui.unit.Dp) =
    CoverBox(track?.coverPath, settings, size)

@Composable
private fun CoverBox(path: String?, settings: Settings, size: androidx.compose.ui.unit.Dp) {
    val show = settings.showCovers && path != null && File(path).exists()
    val modifier = Modifier.size(size).clip(RoundedCornerShape(if (size > 100.dp) 12.dp else 4.dp))
    if (show) {
        AsyncImage(
            model = File(path!!),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.MusicNote,
                contentDescription = null,
                modifier = Modifier.size((size * 0.4f).coerceIn(20.dp, 96.dp)),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatTime(milliseconds: Long): String {
    val seconds = milliseconds / 1000
    return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
}
