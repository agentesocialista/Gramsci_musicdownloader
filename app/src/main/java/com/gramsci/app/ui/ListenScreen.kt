package com.gramsci.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import coil.compose.AsyncImage
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.MetadataRecovery
import com.gramsci.app.data.MetadataStore
import com.gramsci.app.data.SafManager
import com.gramsci.app.data.Settings
import com.gramsci.app.data.SettingsStore
import com.gramsci.app.data.TrackEntity
import com.gramsci.app.player.PlayerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

data class AlbumView(
    val title: String,
    val artist: String,
    val coverPath: String?,
    val tracks: List<TrackEntity>,
)

private enum class AlbumSort(val label: String) {
    NUMBER("Numero traccia"),
    TITLE("Titolo"),
    ARTIST("Artista"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenScreen(
    repository: LibraryRepository,
    playerViewModel: PlayerViewModel,
    settings: Settings,
    settingsStore: SettingsStore,
) {
    val all by repository.all.collectAsState(emptyList())
    val favorites by repository.favorites.collectAsState(emptyList())
    val mostPlayed by repository.mostPlayed.collectAsState(emptyList())
    var query by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }
    var openAlbum by remember { mutableStateOf<AlbumView?>(null) }
    var scanMessage by remember { mutableStateOf<String?>(null) }
    var folderMessage by remember { mutableStateOf<String?>(null) }
    var tagsBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch {
            repository.removeUnavailable()
            repository.deduplicate()
        }
    }
    val context = LocalContext.current
    val saf = remember { SafManager(context) }
    val metadataStore = remember(settings.folderUri) {
        MetadataStore(context, saf, settings.folderUri)
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            scope.launch {
                if (saf.persist(uri)) {
                    settingsStore.setFolder(uri.toString())
                    folderMessage = "Cartella aggiornata: ${saf.displayName(uri.toString())}"
                } else {
                    folderMessage = "Impossibile usare la cartella selezionata"
                }
            }
        }
    }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val scanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            scope.launch {
                val removed = repository.removeUnavailable()
                val metadata = metadataStore.readAll()
                val count = repository.importDeviceMusic(metadata)
                val repaired = repository.repairMetadata(metadata)
                val merged = repository.deduplicate()
                val details = mutableListOf<String>()
                if (count > 0) details.add("$count brani importati")
                if (repaired > 0) details.add("$repaired titoli ripristinati")
                if (removed > 0) details.add("$removed brani mancanti rimossi")
                if (merged > 0) details.add("$merged duplicati uniti")
                scanMessage = if (details.isEmpty()) "Nessun nuovo brano trovato" else details.joinToString(", ")
            }
        } else {
            scanMessage = "Permesso di lettura negato"
        }
    }

    LaunchedEffect(scanMessage) {
        if (scanMessage != null) {
            delay(3000)
            scanMessage = null
        }
    }

    val albums = remember(all) {
        all.filter(::isRealAlbum)
            .groupBy { it.album.trim() }
            .map { (title, tracks) ->
                val artists = tracks.map { it.artist.trim() }.filter { it.isNotBlank() }.distinct()
                AlbumView(
                    title = title,
                    artist = if (artists.size == 1) artists.first() else "Artisti vari",
                    coverPath = tracks.firstNotNullOfOrNull { it.coverPath?.takeIf { path -> File(path).exists() } },
                    tracks = tracks.sortedWith(
                        compareBy<TrackEntity> {
                            if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE
                        }.thenBy { it.title.lowercase() },
                    ),
                )
            }
            .sortedBy { it.title.lowercase() }
    }

    val openTrackAlbum: (TrackEntity) -> Unit = { track ->
        val name = track.album.trim()
        albums.firstOrNull { it.title.equals(name, ignoreCase = true) }?.let { openAlbum = it }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            TopAppBar(
                title = { Text("Ascolto") },
                actions = {
                    IconButton(onClick = { scanLauncher.launch(audioPermission) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Scansiona musica")
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = "Impostazioni")
                    }
                },
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                label = { Text("Cerca nella libreria") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            )
        }

        if (query.isNotBlank()) {
            val filtered = all.filter { track ->
                track.title.contains(query, true) ||
                    track.artist.contains(query, true) ||
                    track.album.contains(query, true)
            }
            items(filtered, key = { it.id }) { track ->
                TrackRow(track, repository, playerViewModel, all, settings, openTrackAlbum)
            }
        } else if (all.isEmpty()) {
            item {
                Text(
                    "Nessun brano nella libreria. Usa la scheda Download per aggiungerne alcuni.",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            item {
                TrackSection("Continua ad ascoltare", mostPlayed.take(8), all, repository, playerViewModel, settings, openTrackAlbum)
                TrackSection("Più ascoltati", mostPlayed.take(12), all, repository, playerViewModel, settings, openTrackAlbum)
                TrackSection("Novità", all.take(12), all, repository, playerViewModel, settings, openTrackAlbum)
                TrackSection(
                    "Per te",
                    recommendations(all, mostPlayed),
                    all,
                    repository,
                    playerViewModel,
                    settings,
                    openTrackAlbum,
                )
                AlbumSection(albums, settings) { openAlbum = it }
                TrackSection("Brani", all.take(40), all, repository, playerViewModel, settings, openTrackAlbum)
                TrackSection("Preferiti", favorites, all, repository, playerViewModel, settings, openTrackAlbum)
                Spacer(Modifier.height(88.dp))
            }
        }
    }
        AnimatedVisibility(
            visible = scanMessage != null,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            enter = slideInVertically(initialOffsetY = { it / 2 }, animationSpec = tween(240)) +
                fadeIn(animationSpec = tween(180)),
            exit = slideOutVertically(targetOffsetY = { it / 2 }, animationSpec = tween(200)) +
                fadeOut(animationSpec = tween(140)),
        ) {
            scanMessage?.let { message -> Snackbar { Text(message) } }
        }
    AnimatedContent(
        targetState = openAlbum,
        transitionSpec = {
            val forward = targetState != null
            screenEnter(forward) togetherWith screenExit(forward)
        },
        label = "album",
    ) { album ->
        if (album != null) {
            BackHandler { openAlbum = null }
            AlbumScreen(
                album = album,
                repository = repository,
                playerViewModel = playerViewModel,
                settings = settings,
                onOpenAlbum = openTrackAlbum,
                onBack = { openAlbum = null },
            )
        }
    }
    }

    if (showSettings) {
        ModalBottomSheet(
            onDismissRequest = { showSettings = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Impostazioni", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("system" to "Sistema", "light" to "Chiaro", "dark" to "Scuro").forEach { (value, label) ->
                        FilterChip(
                            selected = settings.themeMode == value,
                            onClick = { scope.launch { settingsStore.setThemeMode(value) } },
                            label = { Text(label) },
                        )
                    }
                }
                SettingSwitch("Colori di sistema", settings.dynamicColor) {
                    scope.launch { settingsStore.setDynamicColor(it) }
                }
                SettingSwitch("Liste compatte", settings.compactList) {
                    scope.launch { settingsStore.setCompactList(it) }
                }
                SettingSwitch("Mostra copertine", settings.showCovers) {
                    scope.launch { settingsStore.setShowCovers(it) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cartella di download", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            if (settings.folderUri.isNotBlank()) saf.displayName(settings.folderUri) else "Non configurata",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { folderLauncher.launch(saf.suggestedFolderUri()) }) {
                        Text("Cambia")
                    }
                }
                folderMessage?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Metadati", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Titolo, artista, album, anno, numero traccia e copertina vengono scritti dentro " +
                            "il file audio, così gli altri lettori li mostrano correttamente. " +
                            "Una copia dei metadati resta accanto all'audio per sopravvivere a una reinstallazione.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            scope.launch {
                                val recovered = MetadataRecovery(repository, metadataStore).recoverMissing()
                                scanMessage = if (recovered > 0) {
                                    "$recovered brani recuperati da YouTube"
                                } else {
                                    "Nessun metadato da recuperare"
                                }
                            }
                        },
                    ) { Text("Recupera metadati mancanti") }
                    TextButton(
                        enabled = !tagsBusy,
                        onClick = {
                            tagsBusy = true
                            scope.launch {
                                val updated = metadataStore.tagExistingFiles()
                                scanMessage = if (updated > 0) {
                                    "$updated file aggiornati con titolo, artista, album e copertina"
                                } else {
                                    "Nessun file audio da aggiornare"
                                }
                                tagsBusy = false
                            }
                        },
                    ) {
                        Text(if (tagsBusy) "Scrittura in corso…" else "Scrivi tag nei file scaricati")
                    }
                    if (scanMessage != null) {
                        Text(
                            scanMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                UpdateSection(settings, settingsStore, scope)
            }
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun TrackSection(
    title: String,
    tracks: List<TrackEntity>,
    all: List<TrackEntity>,
    repository: LibraryRepository,
    playerViewModel: PlayerViewModel,
    settings: Settings,
    onOpenAlbum: (TrackEntity) -> Unit,
) {
    if (tracks.isEmpty()) return
    Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { playerViewModel.playAll(tracks) }) { Text("Riproduci") }
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(tracks, key = { it.id }) { track ->
                TrackCard(track, playerViewModel, all, settings, onOpenAlbum)
            }
        }
    }
}

@Composable
private fun AlbumSection(
    albums: List<AlbumView>,
    settings: Settings,
    onOpen: (AlbumView) -> Unit,
) {
    if (albums.isEmpty()) return
    Column(modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)) {
        Text(
            "Album",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
        ) {
            items(albums, key = { it.title }) { album ->
                Column(
                    modifier = Modifier
                        .width(140.dp)
                        .clickable { onOpen(album) },
                ) {
                    Cover(album.coverPath, settings)
                    Text(
                        album.title,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        album.artist,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlbumScreen(
    album: AlbumView,
    repository: LibraryRepository,
    playerViewModel: PlayerViewModel,
    settings: Settings,
    onOpenAlbum: (TrackEntity) -> Unit,
    onBack: () -> Unit,
) {
    var sort by remember(album.title) {
        mutableStateOf(
            if (album.tracks.any { it.trackNumber > 0 }) AlbumSort.NUMBER else AlbumSort.TITLE,
        )
    }
    val sortedTracks = remember(album.tracks, sort) {
        when (sort) {
            AlbumSort.NUMBER -> album.tracks.sortedWith(
                compareBy<TrackEntity> {
                    if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE
                }.thenBy { it.title.lowercase() },
            )
            AlbumSort.TITLE -> album.tracks.sortedBy { it.title.lowercase() }
            AlbumSort.ARTIST -> album.tracks.sortedWith(
                compareBy<TrackEntity> { it.artist.lowercase() }
                    .thenBy { it.title.lowercase() },
            )
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        TopAppBar(
            title = { Text("Album") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Indietro")
                }
            },
        )
        LazyColumn(modifier = Modifier.fillMaxSize().weight(1f)) {
            item {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(album.coverPath, settings)
                    Spacer(Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            album.title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            album.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            if (album.tracks.size == 1) "1 brano" else "${album.tracks.size} brani",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(modifier = Modifier.padding(horizontal = 16.dp)) {
                    TextButton(onClick = { playerViewModel.playAll(sortedTracks) }) {
                        Text("Riproduci tutto")
                    }
                    TextButton(onClick = { playerViewModel.addToQueue(sortedTracks) }) {
                        Text("Aggiungi alla coda")
                    }
                }
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AlbumSort.entries.forEach { option ->
                        FilterChip(
                            selected = sort == option,
                            onClick = { sort = option },
                            label = { Text(option.label) },
                        )
                    }
                }
            }
            items(sortedTracks, key = { it.id }) { track ->
                TrackRow(track, repository, playerViewModel, sortedTracks, settings, onOpenAlbum)
            }
            item { Spacer(Modifier.height(88.dp)) }
        }
    }
}

@Composable
private fun TrackCard(
    track: TrackEntity,
    playerViewModel: PlayerViewModel,
    all: List<TrackEntity>,
    settings: Settings,
    onOpenAlbum: (TrackEntity) -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier = Modifier.width(140.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { playerViewModel.playTrack(track, all) },
        ) {
            Cover(track.coverPath, settings)
            Text(
                track.title,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            Text(
                track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.Default.MoreVert,
                    contentDescription = "Opzioni brano",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TrackMenu(track, all, playerViewModel, menuOpen, onOpenAlbum) { menuOpen = false }
        }
    }
}

@Composable
private fun TrackMenu(
    track: TrackEntity,
    context: List<TrackEntity>,
    playerViewModel: PlayerViewModel,
    expanded: Boolean,
    onOpenAlbum: (TrackEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (isRealAlbum(track)) {
            DropdownMenuItem(
                text = { Text("Vai all'album") },
                onClick = {
                    onOpenAlbum(track)
                    onDismiss()
                },
            )
        }
        DropdownMenuItem(
            text = { Text("Riproduci ora") },
            onClick = {
                playerViewModel.playTrack(track, context)
                onDismiss()
            },
        )
        DropdownMenuItem(
            text = { Text("Riproduci dopo") },
            onClick = {
                playerViewModel.playNext(listOf(track))
                onDismiss()
            },
        )
        DropdownMenuItem(
            text = { Text("Aggiungi alla coda") },
            onClick = {
                playerViewModel.addToQueue(listOf(track))
                onDismiss()
            },
        )
    }
}

@Composable
private fun Cover(path: String?, settings: Settings) {
    val showCover = settings.showCovers && path != null && File(path).exists()
    BoxWithIcon(
        showCover = showCover,
        path = path,
    )
}

@Composable
private fun BoxWithIcon(showCover: Boolean, path: String?) {
    val boxModifier = Modifier
        .size(140.dp)
        .clip(RoundedCornerShape(8.dp))
    if (showCover) {
        AsyncImage(
            model = File(path!!),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = boxModifier,
        )
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = boxModifier,
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TrackRow(
    track: TrackEntity,
    repository: LibraryRepository,
    playerViewModel: PlayerViewModel,
    all: List<TrackEntity>,
    settings: Settings,
    onOpenAlbum: (TrackEntity) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { playerViewModel.playTrack(track, all) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallCover(track.coverPath, settings)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                track.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { scope.launch { repository.toggleFavorite(track.id, track.favorite) } }) {
            Icon(
                if (track.favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                contentDescription = if (track.favorite) "Rimuovi dai preferiti" else "Aggiungi ai preferiti",
                tint = if (track.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Box {
            IconButton(onClick = { menuOpen = true }) {
                Icon(Icons.Default.MoreVert, contentDescription = "Opzioni brano")
            }
            TrackMenu(track, all, playerViewModel, menuOpen, onOpenAlbum) { menuOpen = false }
        }
    }
}

@Composable
private fun SmallCover(path: String?, settings: Settings) {
    val showCover = settings.showCovers && path != null && File(path).exists()
    val modifier = Modifier.size(48.dp).clip(RoundedCornerShape(4.dp))
    if (showCover) {
        AsyncImage(model = File(path!!), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        androidx.compose.foundation.layout.Box(
            modifier = modifier,
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Esclude i falsi album: titoli dei video e valori segnaposto di MediaStore. */
private fun isRealAlbum(track: TrackEntity): Boolean {
    val album = track.album.trim()
    return album.isNotBlank() &&
        album.lowercase() !in setOf("null", "<unknown>", "unknown") &&
        !album.equals(track.title.trim(), ignoreCase = true)
}

private fun recommendations(all: List<TrackEntity>, mostPlayed: List<TrackEntity>): List<TrackEntity> {
    val seeds = mostPlayed.take(5)
    val artists = seeds.map { it.artist }.toSet()
    val albums = seeds.map { it.album }.filter { it.isNotBlank() }.toSet()
    return all.filter { it !in seeds && (it.artist in artists || it.album in albums) }.take(16)
}
