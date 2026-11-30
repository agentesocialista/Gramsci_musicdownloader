package com.gramsci.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Reorder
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.Settings
import com.gramsci.app.data.TrackEntity
import com.gramsci.app.player.PlayerUiState
import com.gramsci.app.player.PlayerViewModel
import com.gramsci.app.player.QueueItem
import com.gramsci.app.player.QueueOrigin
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
                library = all,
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
    library: List<TrackEntity>,
    ui: PlayerUiState,
    position: Long,
    duration: Long,
    onCollapse: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragFinish: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var showAdd by remember { mutableStateOf(false) }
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
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { playerViewModel.toggleShuffle() }) {
                        Icon(
                            Icons.Default.Shuffle,
                            contentDescription = "Ordine casuale",
                            tint = if (ui.shuffle) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                    Text(
                        "Coda",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { showAdd = true }) { Text("Aggiungi brani") }
                }
                val upcoming = ui.queue.drop(1)
                val userItems = upcoming.filter { it.origin != QueueOrigin.AUTOMATIC }
                val autoItems = upcoming.filter { it.origin == QueueOrigin.AUTOMATIC }
                if (upcoming.isEmpty()) {
                    Text(
                        "Nessun brano in coda. Aggiungine alcuni dalla tua libreria.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                    if (userItems.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Aggiunti da te",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(onClick = { playerViewModel.clearUserQueue() }) {
                                    Text("Rimuovi tutti")
                                }
                            }
                        }
                        items(userItems, key = { it.key }) { item ->
                            QueueTrackRow(
                                item = item,
                                settings = settings,
                                playerViewModel = playerViewModel,
                                onReorder = { steps ->
                                    playerViewModel.moveQueueItem(item.key, steps, true)
                                },
                            )
                        }
                    }
                    if (autoItems.isNotEmpty()) {
                        item {
                            Text(
                                "Dalla tua libreria",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                        items(autoItems, key = { it.key }) { item ->
                            QueueTrackRow(
                                item = item,
                                settings = settings,
                                playerViewModel = playerViewModel,
                                onReorder = { steps ->
                                    playerViewModel.moveQueueItem(item.key, steps, false)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdd) {
        AddToQueueDialog(
            library = library,
            settings = settings,
            onDismiss = { showAdd = false },
            onPlayNext = { playerViewModel.playNext(listOf(it)) },
            onAdd = { playerViewModel.addToQueue(listOf(it)) },
        )
    }
}

@Composable
private fun QueueTrackRow(
    item: QueueItem,
    settings: Settings,
    playerViewModel: PlayerViewModel,
    onReorder: (Int) -> Unit,
) {
    val rowHeightPx = with(LocalDensity.current) { 60.dp.toPx() }
    var dragY by remember { mutableFloatStateOf(0f) }
    var lastSteps by remember { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = if (dragging) 0.45f else 0f,
                ),
            )
            .pointerInput(item.key) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dragging = true
                        dragY = 0f
                        lastSteps = 0
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragY += amount.y
                        val steps = (dragY / rowHeightPx).toInt()
                        if (steps != lastSteps) {
                            onReorder(steps - lastSteps)
                            lastSteps = steps
                        }
                    },
                    onDragEnd = {
                        dragging = false
                        dragY = 0f
                        lastSteps = 0
                    },
                    onDragCancel = {
                        dragging = false
                        dragY = 0f
                        lastSteps = 0
                    },
                )
            }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.Reorder,
            contentDescription = "Trascina per riordinare",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(12.dp))
        CoverBox(item.coverPath, settings, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clickable { playerViewModel.skipToQueueItem(item.index) },
            )
            Text(
                when (item.origin) {
                    QueueOrigin.PLAY_NEXT -> "Riproduci dopo"
                    QueueOrigin.USER -> "Aggiunto da te"
                    QueueOrigin.AUTOMATIC -> item.artist
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (item.origin == QueueOrigin.AUTOMATIC) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.primary
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { playerViewModel.removeFromQueue(item.index) }) {
            Icon(Icons.Default.Close, contentDescription = "Rimuovi dalla coda")
        }
    }
}

@Composable
private fun AddToQueueDialog(
    library: List<TrackEntity>,
    settings: Settings,
    onDismiss: () -> Unit,
    onPlayNext: (TrackEntity) -> Unit,
    onAdd: (TrackEntity) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var added by remember { mutableIntStateOf(0) }
    val visible = library.filter { track ->
        query.isBlank() || track.title.contains(query, true) || track.artist.contains(query, true)
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Aggiungi alla coda", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Cerca nella libreria") },
                    singleLine = true,
                )
                Text(
                    if (added == 0) "Scegli i brani da aggiungere" else "$added brani aggiunti",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(visible, key = { it.id }) { track ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CoverBox(track.coverPath, settings, 40.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            IconButton(onClick = { onPlayNext(track); added++ }) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Riproduci dopo")
                            }
                            IconButton(onClick = { onAdd(track); added++ }) {
                                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = "Aggiungi alla coda")
                            }
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                    Text("Chiudi")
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
                Icons.Default.PlayArrow,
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
