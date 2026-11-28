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
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.TrackEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File

data class QueueItem(
    val title: String,
    val coverPath: String?,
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
                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()
                    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = refresh()
                    override fun onRepeatModeChanged(repeatMode: Int) = refresh()
                }
                mediaController.addListener(listener!!)
                refresh()
            },
            ContextCompat.getMainExecutor(app),
        )
    }

    private fun refresh() {
        val controller = _controller.value ?: return
        val item = controller.currentMediaItem
        val queue = (0 until controller.mediaItemCount).mapNotNull { index ->
            val item = controller.getMediaItemAt(index)
            val title = item.mediaMetadata.title?.toString() ?: return@mapNotNull null
            val cover = item.mediaMetadata.artworkUri?.path?.takeIf { path ->
                path.isNotBlank() && File(path).exists()
            }
            QueueItem(title, cover)
        }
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
        val startIndex = tracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        controller.setMediaItems(tracks.map(::toMediaItem), startIndex, 0L)
        controller.prepare()
        controller.play()
        viewModelScope.launch { repository.incrementPlay(track.id) }
    }

    fun playAll(tracks: List<TrackEntity>, shuffle: Boolean = false) {
        val controller = _controller.value ?: return
        if (tracks.isEmpty()) return
        controller.setMediaItems(tracks.map(::toMediaItem), 0, 0L)
        controller.shuffleModeEnabled = shuffle
        controller.prepare()
        controller.play()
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
    }

    fun cycleRepeat() {
        val controller = _controller.value ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    fun skipToQueueItem(index: Int) = _controller.value?.seekTo(index, 0L)

    fun removeFromQueue(index: Int) = _controller.value?.removeMediaItem(index)

    fun moveInQueue(from: Int, to: Int) = _controller.value?.moveMediaItem(from, to)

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
