package com.gramsci.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import coil.compose.AsyncImage
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.Settings
import com.gramsci.app.download.DownloadItem
import com.gramsci.app.download.DownloadManager
import com.gramsci.app.download.DownloadService
import com.gramsci.app.download.DownloadState
import com.gramsci.app.python.ProbeResult
import com.gramsci.app.python.YtDlpBridge
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(repository: LibraryRepository, settings: Settings) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var playlist by remember { mutableStateOf<ProbeResult.Playlist?>(null) }
    val queue by DownloadManager.queue.collectAsState()

    fun startDownload(items: List<DownloadItem>) {
        DownloadManager.enqueue(items)
        DownloadService.start(context)
        playlist = null
        input = ""
    }

    fun analyse() {
        scope.launch {
            busy = true
            error = null
            val result = YtDlpBridge.probe(input.trim())
            busy = false
            when (result) {
                is ProbeResult.Video -> startDownload(listOf(DownloadItem.from(result.item)))
                is ProbeResult.Playlist -> playlist = result
                is ProbeResult.Error -> error = result.message
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Link del brano o della playlist") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (input.isNotBlank() && !busy) analyse() }),
            trailingIcon = {
                if (input.isNotEmpty()) {
                    IconButton(onClick = { input = "" }) {
                        Icon(Icons.Default.Close, contentDescription = "Cancella")
                    }
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(onClick = { analyse() }, enabled = input.isNotBlank() && !busy) {
                if (busy) CircularProgressIndicator(
                    modifier = androidx.compose.ui.Modifier.padding(end = 8.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Text(if (busy) "Analisi" else "Scarica")
            }
            if (queue.any { it.state == DownloadState.QUEUED || it.state == DownloadState.DOWNLOADING }) {
                TextButton(onClick = { DownloadService.cancel(context) }) { Text("Annulla coda") }
            }
            if (queue.any { it.state == DownloadState.DONE || it.state == DownloadState.ERROR }) {
                TextButton(onClick = { DownloadManager.clearFinished() }) { Text("Pulisci") }
            }
        }

        error?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Text(
            "Coda",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 20.dp, bottom = 8.dp),
        )
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(queue, key = { it.id }) { item -> QueueRow(item, settings) }
        }
        Spacer(Modifier.height(80.dp))
    }

    playlist?.let { selectedPlaylist ->
        PlaylistSelectionDialog(
            playlist = selectedPlaylist,
            repository = repository,
            settings = settings,
            onDismiss = { playlist = null },
            onDownload = { startDownload(it) },
        )
    }
}

@Composable
private fun DownloadCover(url: String?, settings: Settings, size: androidx.compose.ui.unit.Dp = 48.dp) {
    val modifier = Modifier.size(size).clip(RoundedCornerShape(4.dp))
    if (settings.showCovers && !url.isNullOrBlank()) {
        AsyncImage(
            model = url,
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

@Composable
private fun QueueRow(item: DownloadItem, settings: Settings) {
    Column(modifier = Modifier.fillMaxWidth().animateContentSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DownloadCover(item.thumbnail, settings)
            Spacer(Modifier.width(12.dp))
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f),
            )
            when (item.state) {
                DownloadState.DONE -> Icon(
                    Icons.Default.Check,
                    contentDescription = "Completato",
                    tint = MaterialTheme.colorScheme.primary,
                )
                DownloadState.ERROR -> IconButton(onClick = { }) {
                    Icon(Icons.Default.Close, contentDescription = "Errore", tint = MaterialTheme.colorScheme.error)
                }
                DownloadState.CANCELLED -> Text("Annullato", style = MaterialTheme.typography.bodySmall)
                else -> Text(
                    when (item.state) {
                        DownloadState.COPYING -> "Salvataggio"
                        DownloadState.DOWNLOADING -> "Download"
                        else -> "In coda"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        item.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (item.state == DownloadState.DOWNLOADING || item.state == DownloadState.COPYING) {
            if (item.progress >= 0f) {
                LinearProgressIndicator(progress = { item.progress }, modifier = Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PlaylistSelectionDialog(
    playlist: ProbeResult.Playlist,
    repository: LibraryRepository,
    settings: Settings,
    onDismiss: () -> Unit,
    onDownload: (List<DownloadItem>) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(playlist.items.map { it.id }.toSet()) }
    val alreadyDownloaded by produceState(initialValue = emptySet<String>(), playlist) {
        value = playlist.items.filter { repository.exists(it.id) }.map { it.id }.toSet()
    }
    LaunchedEffect(alreadyDownloaded) { selected -= alreadyDownloaded }
    val visible = playlist.items.filter { item ->
        query.isBlank() || item.title.contains(query, true) || item.artist.contains(query, true)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth().heightIn(max = 640.dp),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(playlist.title, style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    label = { Text("Cerca") },
                    singleLine = true,
                )
                Text(
                    "${selected.size}/${playlist.items.size} selezionati",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.animateContentSize().padding(top = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        selected = playlist.items.map { it.id }.toSet() - alreadyDownloaded
                    }) {
                        Text("Seleziona tutto")
                    }
                    TextButton(onClick = { selected = emptySet() }) { Text("Rimuovi tutto") }
                }
                LazyColumn(modifier = Modifier.weight(1f)) {
                    items(visible, key = { it.id }) { item ->
                        val disabled = item.id in alreadyDownloaded
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !disabled) {
                                    selected = if (item.id in selected) selected - item.id else selected + item.id
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = item.id in selected,
                                enabled = !disabled,
                                onCheckedChange = { checked ->
                                    selected = if (checked) selected + item.id else selected - item.id
                                },
                            )
                            DownloadCover(item.thumbnail, settings, 40.dp)
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, style = MaterialTheme.typography.bodyMedium)
                                if (disabled) {
                                    Text("Già scaricato", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) { Text("Annulla") }
                    Button(
                        onClick = {
                            onDownload(
                                playlist.items
                                    .filter { it.id in selected && it.id !in alreadyDownloaded }
                                    .map(DownloadItem::from),
                            )
                        },
                        enabled = selected.isNotEmpty(),
                    ) { Text("Scarica selezionati") }
                }
            }
        }
    }
}
