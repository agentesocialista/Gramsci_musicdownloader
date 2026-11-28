package com.gramsci.app.download

import com.gramsci.app.python.ProbeItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class DownloadState {
    QUEUED,
    DOWNLOADING,
    COPYING,
    DONE,
    ERROR,
    CANCELLED,
}

data class DownloadItem(
    val id: String,
    val title: String,
    val url: String,
    val thumbnail: String?,
    val artist: String,
    val album: String,
    val duration: Long,
    val trackNumber: Int = 0,
    val trackCount: Int = 0,
    val state: DownloadState = DownloadState.QUEUED,
    val progress: Float = -1f,
    val error: String? = null,
) {
    companion object {
        fun from(item: ProbeItem) = DownloadItem(
            id = item.id,
            title = item.title,
            url = item.url,
            thumbnail = item.thumbnail,
            artist = item.artist,
            album = item.album,
            duration = item.duration,
            trackNumber = item.trackNumber,
            trackCount = item.trackCount,
        )
    }
}

object DownloadManager {
    private val _queue = MutableStateFlow<List<DownloadItem>>(emptyList())
    val queue: StateFlow<List<DownloadItem>> = _queue.asStateFlow()

    private var cancelRequested = false

    fun enqueue(items: List<DownloadItem>) {
        if (items.isEmpty()) return
        cancelRequested = false
        _queue.value = _queue.value + items
    }

    fun update(id: String, state: DownloadState, progress: Float = -1f, error: String? = null) {
        _queue.value = _queue.value.map { item ->
            if (item.id == id) item.copy(state = state, progress = progress, error = error) else item
        }
    }

    fun clearFinished() {
        _queue.value = _queue.value.filter {
            it.state == DownloadState.QUEUED ||
                it.state == DownloadState.DOWNLOADING ||
                it.state == DownloadState.COPYING
        }
    }

    fun requestCancel() {
        cancelRequested = true
        _queue.value = _queue.value.map { item ->
            if (item.state == DownloadState.QUEUED) item.copy(state = DownloadState.CANCELLED) else item
        }
    }

    fun isCancelled(): Boolean = cancelRequested

    fun resetCancel() {
        cancelRequested = false
    }
}
