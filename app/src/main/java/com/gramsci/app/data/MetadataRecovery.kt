package com.gramsci.app.data

import com.gramsci.app.python.ProbeResult
import com.gramsci.app.python.YtDlpBridge
import kotlinx.coroutines.flow.first

/** Rebuilds sidecars for tracks downloaded before the sidecar system existed. */
class MetadataRecovery(
    private val repository: LibraryRepository,
    private val metadataStore: MetadataStore,
) {
    suspend fun recoverMissing(): Int {
        val existing = metadataStore.readAll()
        var recovered = 0

        repository.all.first()
            .filter { it.id.startsWith("device:") }
            .forEach { track ->
                val base = baseName(track.title)
                if (base.isBlank() || existing.containsKey(base) || !VIDEO_ID.matches(base)) {
                    return@forEach
                }
                val result = YtDlpBridge.probe("https://www.youtube.com/watch?v=$base")
                if (result is ProbeResult.Video) {
                    val cover = repository.fetchCover(base, result.item.thumbnail)
                    if (metadataStore.write(base, result.item, cover)) recovered++
                }
            }

        repository.repairMetadata(metadataStore.readAll())
        return recovered
    }

    private fun baseName(title: String): String = title
        .substringBeforeLast('.')
        .takeIf { it.isNotBlank() } ?: title

    companion object {
        private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
    }
}
