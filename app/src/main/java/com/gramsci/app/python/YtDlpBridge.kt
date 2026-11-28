package com.gramsci.app.python

import com.chaquo.python.Python
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class ProbeItem(
    val id: String,
    val title: String,
    val url: String,
    val duration: Long,
    val thumbnail: String?,
    val artist: String,
    val album: String,
)

sealed interface ProbeResult {
    data class Video(val item: ProbeItem) : ProbeResult
    data class Playlist(val title: String, val items: List<ProbeItem>) : ProbeResult
    data class Error(val message: String) : ProbeResult
}

data class DownloadMeta(
    val ok: Boolean,
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val thumbnail: String?,
    val message: String?,
)

data class ProgressInfo(
    val status: String,
    val downloadedBytes: Long,
    val totalBytes: Long,
    val filename: String?,
) {
    val fraction: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else -1f
}

object YtDlpBridge {
    // Chaquopy uses a single interpreter, so all Python calls are serialized.
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1)

    private fun module() = Python.getInstance().getModule("gramsci_downloader")

    suspend fun probe(url: String): ProbeResult = withContext(dispatcher) {
        try {
            parseProbe(module().callAttr("probe", url).toString())
        } catch (e: Exception) {
            ProbeResult.Error(e.message ?: "Errore durante la lettura del link")
        }
    }

    suspend fun download(
        url: String,
        directory: File,
        videoId: String,
        progressFile: File,
    ): DownloadMeta = withContext(dispatcher) {
        try {
            parseMeta(
                module().callAttr(
                    "download",
                    url,
                    directory.absolutePath,
                    videoId,
                    progressFile.absolutePath,
                ).toString(),
            )
        } catch (e: Exception) {
            DownloadMeta(false, "", "", "", 0, null, e.message ?: "Errore durante il download")
        }
    }

    fun readProgress(file: File): ProgressInfo? {
        if (!file.exists()) return null
        return try {
            val obj = JSONObject(file.readText())
            ProgressInfo(
                status = obj.optString("status"),
                downloadedBytes = obj.optLong("downloaded_bytes"),
                totalBytes = obj.optLong("total_bytes"),
                filename = if (obj.isNull("filename")) null else obj.optString("filename"),
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseProbe(json: String): ProbeResult {
        val obj = JSONObject(json)
        return when (obj.optString("type")) {
            "playlist" -> {
                val array = obj.optJSONArray("items")
                val items = mutableListOf<ProbeItem>()
                if (array != null) {
                    for (i in 0 until array.length()) {
                        items += parseItem(array.getJSONObject(i))
                    }
                }
                ProbeResult.Playlist(obj.optString("title", "Playlist"), items)
            }
            "video" -> ProbeResult.Video(parseItem(obj))
            else -> ProbeResult.Error(
                if (obj.isNull("message")) "Link non riconosciuto" else obj.optString("message"),
            )
        }
    }

    private fun parseItem(obj: JSONObject): ProbeItem {
        val id = obj.optString("id")
        return ProbeItem(
            id = id,
            title = obj.optString("title", id),
            url = obj.optString("url", "https://www.youtube.com/watch?v=$id"),
            duration = obj.optLong("duration"),
            thumbnail = if (obj.isNull("thumbnail")) null else obj.optString("thumbnail"),
            artist = obj.optString("uploader").ifBlank { obj.optString("channel") },
            album = obj.optString("album").ifBlank { obj.optString("track") },
        )
    }

    private fun parseMeta(json: String): DownloadMeta {
        val obj = JSONObject(json)
        return DownloadMeta(
            ok = obj.optBoolean("ok"),
            title = obj.optString("title"),
            artist = obj.optString("uploader").ifBlank { obj.optString("channel") },
            album = obj.optString("album"),
            duration = obj.optLong("duration"),
            thumbnail = if (obj.isNull("thumbnail")) null else obj.optString("thumbnail"),
            message = if (obj.isNull("message")) null else obj.optString("message"),
        )
    }
}
