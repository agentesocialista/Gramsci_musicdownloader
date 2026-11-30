package com.gramsci.app.player

import android.app.Application
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.TrackEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

enum class QueueOrigin { AUTOMATIC, USER, PLAY_NEXT }

data class QueueItem(
    val index: Int,
    val key: String,
    val title: String,
    val artist: String,
    val coverPath: String?,
    val origin: QueueOrigin,
)

data class PlayerUiState(
    val hasTrack: Boolean = false,
    val isPlaying: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val currentIndex: Int = 0,
    val queueSize: Int = 0,
    val queue: List<QueueItem> = emptyList(),
    val shuffle: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
)

class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = LibraryRepository(app)
    private val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))

    private val _controller = MutableStateFlow<MediaController?>(null)
    val controller: StateFlow<MediaController?> = _controller.asStateFlow()

    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private val userQueueIds = mutableSetOf<String>()
    private val playNextIds = mutableSetOf<String>()
    private var listener: Player.Listener? = null

    init {
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener(
            {
                val mediaController = future.get()
                _controller.value = mediaController
                listener = object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) = refresh()
                    override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        mediaItem?.let { item ->
                            val key = keyOf(item)
                            userQueueIds -= key
                            playNextIds -= key
                        }
                        refresh()
                    }
                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()
                    override fun onRepeatModeChanged(repeatMode: Int) = refresh()
                    override fun onTimelineChanged(timeline: Timeline, reason: Int) = refresh()
                }
                mediaController.addListener(listener!!)
                refresh()
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    /** Chiave univoca nella coda: due voci dello stesso video ma con titoli diversi restano distinte. */
    private fun keyOf(item: MediaItem) =
        item.mediaId + "|" + item.mediaMetadata.title?.toString().orEmpty()

    private fun refresh() {
        val controller = _controller.value ?: return
        val item = controller.currentMediaItem
        // Media3 mantiene la timeline nell'ordine originale: con lo shuffle attivo
        // seguiamo l'ordine di riproduzione reale, così la coda coincide con ciò che si sente.
        val timeline = controller.currentTimeline
        val playbackOrder = mutableListOf<Int>()
        var cursor = controller.currentMediaItemIndex
        while (cursor >= 0 && cursor < controller.mediaItemCount && cursor !in playbackOrder) {
            playbackOrder += cursor
            cursor = timeline.getNextWindowIndex(cursor, Player.REPEAT_MODE_OFF, controller.shuffleModeEnabled)
        }
        (0 until controller.mediaItemCount).forEach { index ->
            if (index !in playbackOrder) playbackOrder += index
        }
        val queue = playbackOrder.mapNotNull { index ->
            val mediaItem = controller.getMediaItemAt(index)
            val title = mediaItem.mediaMetadata.title?.toString() ?: return@mapNotNull null
            val key = keyOf(mediaItem)
            val cover = mediaItem.mediaMetadata.artworkUri?.path?.takeIf { path ->
                path.isNotBlank() && File(path).exists()
            }
            val origin = when (key) {
                in playNextIds -> QueueOrigin.PLAY_NEXT
                in userQueueIds -> QueueOrigin.USER
                else -> QueueOrigin.AUTOMATIC
            }
            QueueItem(
                index = index,
                key = key,
                title = title,
                artist = mediaItem.mediaMetadata.artist?.toString().orEmpty(),
                coverPath = cover,
                origin = origin,
            )
        }
        val presentKeys = queue.map { it.key }.toSet()
        userQueueIds.retainAll(presentKeys)
        playNextIds.retainAll(presentKeys)
        _uiState.value = PlayerUiState(
            hasTrack = item != null,
            isPlaying = controller.isPlaying,
            title = item?.mediaMetadata?.title?.toString().orEmpty(),
            artist = item?.mediaMetadata?.artist?.toString().orEmpty(),
            album = item?.mediaMetadata?.albumTitle?.toString().orEmpty(),
            currentIndex = controller.currentMediaItemIndex,
            queueSize = controller.mediaItemCount,
            queue = queue,
            shuffle = controller.shuffleModeEnabled,
            repeatMode = controller.repeatMode,
        )
    }

    fun playTrack(track: TrackEntity, tracks: List<TrackEntity>) {
        val controller = _controller.value ?: return
        viewModelScope.launch {
            if (!repository.isAvailable(track.id)) {
                repository.delete(track.id)
                return@launch
            }
            val missing = tracks.filterNot { repository.isAvailable(it.id) }
            missing.forEach { repository.delete(it.id) }
            val missingIds = missing.map { it.id }.toSet()
            val playable = tracks.filterNot { it.id in missingIds }
            if (playable.isEmpty()) return@launch
            clearMarkers()
            val startIndex = playable.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
            controller.setMediaItems(playable.map(::toMediaItem), startIndex, 0L)
            controller.prepare()
            controller.play()
            repository.incrementPlay(track.id)
        }
    }

    /** Senza parametro, mantiene lo stato dello shuffle scelto dall'utente. */
    fun playAll(tracks: List<TrackEntity>, shuffle: Boolean? = null) {
        val controller = _controller.value ?: return
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val missing = tracks.filterNot { repository.isAvailable(it.id) }
            missing.forEach { repository.delete(it.id) }
            val missingIds = missing.map { it.id }.toSet()
            val playable = tracks.filterNot { it.id in missingIds }
            if (playable.isEmpty()) return@launch
            clearMarkers()
            controller.setMediaItems(playable.map(::toMediaItem), 0, 0L)
            if (shuffle != null) controller.shuffleModeEnabled = shuffle
            controller.prepare()
            controller.play()
        }
    }

    /** Aggiunge brani in fondo alla coda, come "Aggiungi alla coda" di YouTube Music. */
    fun addToQueue(tracks: List<TrackEntity>) {
        val controller = _controller.value ?: return
        if (tracks.isEmpty()) return
        if (controller.mediaItemCount == 0) {
            playAll(tracks)
            return
        }
        val items = tracks.map(::toMediaItem)
        controller.addMediaItems(items)
        items.forEach { userQueueIds.add(keyOf(it)) }
        refresh()
    }

    /** Inserisce brani subito dopo quello in riproduzione. */
    fun playNext(tracks: List<TrackEntity>) {
        val controller = _controller.value ?: return
        if (tracks.isEmpty()) return
        if (controller.mediaItemCount == 0) {
            playAll(tracks)
            return
        }
        val at = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
        tracks.map(::toMediaItem).asReversed().forEach { item ->
            controller.addMediaItem(at, item)
            val key = keyOf(item)
            playNextIds.add(key)
            userQueueIds.add(key)
        }
        refresh()
    }

    fun clearUserQueue() {
        val controller = _controller.value ?: return
        val indices = (0 until controller.mediaItemCount).filter { index ->
            val key = keyOf(controller.getMediaItemAt(index))
            key in userQueueIds || key in playNextIds
        }
        indices.sortedDescending().forEach { controller.removeMediaItem(it) }
        clearMarkers()
        refresh()
    }

    private fun clearMarkers() {
        userQueueIds.clear()
        playNextIds.clear()
    }

    fun togglePlayPause() {
        val controller = _controller.value ?: return
        if (controller.isPlaying) controller.pause() else controller.play()
    }

    fun next() = _controller.value?.seekToNextMediaItem()

    fun previous() = _controller.value?.seekToPreviousMediaItem()

    fun seekTo(position: Long) {
        _controller.value?.seekTo(position)
    }

    fun toggleShuffle() {
        val controller = _controller.value ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        refresh()
    }

    fun cycleRepeat() {
        val controller = _controller.value ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun skipToQueueItem(index: Int) {
        val controller = _controller.value ?: return
        if (index !in 0 until controller.mediaItemCount) return
        val key = keyOf(controller.getMediaItemAt(index))
        userQueueIds -= key
        playNextIds -= key
        controller.seekTo(index, 0L)
    }

    fun removeFromQueue(index: Int) {
        val controller = _controller.value ?: return
        if (index !in 0 until controller.mediaItemCount) return
        val key = keyOf(controller.getMediaItemAt(index))
        userQueueIds -= key
        playNextIds -= key
        controller.removeMediaItem(index)
        refresh()
    }

    fun moveInQueue(from: Int, to: Int) {
        val controller = _controller.value ?: return
        if (from !in 0 until controller.mediaItemCount) return
        if (to !in 0 until controller.mediaItemCount || from == to) return
        controller.moveMediaItem(from, to)
        refresh()
    }

    /**
     * Riordina con il trascinamento senza fidarsi di indici memorizzati nella UI:
     * la coda può essere cambiata da un altro evento mentre il dito è ancora fermo.
     */
    fun moveQueueItem(key: String, steps: Int, onlyUserQueue: Boolean) {
        val controller = _controller.value ?: return
        val keys = (0 until controller.mediaItemCount).map { keyOf(controller.getMediaItemAt(it)) }
        val from = keys.indexOf(key)
        if (from <= controller.currentMediaItemIndex) return
        val allowed = (controller.currentMediaItemIndex + 1 until keys.size).filter { index ->
            val userItem = keys[index] in userQueueIds || keys[index] in playNextIds
            userItem == onlyUserQueue
        }
        val position = allowed.indexOf(from)
        if (position < 0 || steps == 0) return
        val target = (position + steps).coerceIn(0, allowed.lastIndex)
        if (target == position) return
        moveInQueue(from, allowed[target])
    }

    private fun toMediaItem(track: TrackEntity): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(track.artist)
            .setAlbumTitle(track.album)
        val cover = track.coverPath?.takeIf { it.isNotBlank() && File(it).exists() }
        if (cover != null) metadata.setArtworkUri(Uri.fromFile(File(cover)))
        return MediaItem.Builder()
            .setUri(Uri.parse(track.contentUri))
            .setMediaId(track.id)
            .setMediaMetadata(metadata.build())
            .build()
    }

    override fun onCleared() {
        _controller.value?.let { controller ->
            listener?.let { controller.removeListener(it) }
            controller.release()
        }
        super.onCleared()
    }
}
