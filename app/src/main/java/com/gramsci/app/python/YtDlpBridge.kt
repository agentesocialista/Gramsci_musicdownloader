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
    val trackNumber: Int = 0,
    val trackCount: Int = 0,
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

    /** Writes embedded M4A tags into a local file. Safe to call on any audio file. */
    suspend fun tagFile(
        file: File,
        metadata: String,
        coverPath: String?,
    ): Boolean = withContext(dispatcher) {
        try {
            val result = module().callAttr(
                "tag_file",
                file.absolutePath,
                metadata,
                coverPath.orEmpty(),
            ).toString()
            JSONObject(result).optBoolean("ok")
        } catch (e: Exception) {
            false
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

    /** optString() returns the literal "null" for JSON null values on Android. */
    private fun jsonText(obj: JSONObject, key: String): String {
        val value = obj.opt(key) ?: return ""
        val text = value.toString()
        return if (text.equals("null", ignoreCase = true)) "" else text
    }

    private fun parseItem(obj: JSONObject): ProbeItem {
        val id = jsonText(obj, "id")
        return ProbeItem(
            id = id,
            title = jsonText(obj, "title").ifBlank { id },
            url = jsonText(obj, "url").ifBlank { "https://www.youtube.com/watch?v=$id" },
            duration = obj.optLong("duration"),
            thumbnail = jsonText(obj, "thumbnail").ifBlank { null },
            artist = preferredArtist(obj),
            album = jsonText(obj, "album"),
            trackNumber = obj.optInt("playlist_index", obj.optInt("track_number", 0)),
            trackCount = obj.optInt("playlist_count", 0),
        )
    }

    private fun preferredArtist(obj: JSONObject): String {
        val artists = obj.optJSONArray("artists")
        val first = if (artists != null && artists.length() > 0) {
            artists.opt(0)?.toString().orEmpty()
        } else {
            ""
        }
        return jsonText(obj, "artist")
            .ifBlank { first }
            .ifBlank { jsonText(obj, "uploader") }
            .ifBlank { jsonText(obj, "channel") }
    }

    private fun parseMeta(json: String): DownloadMeta {
        val obj = JSONObject(json)
        return DownloadMeta(
            ok = obj.optBoolean("ok"),
            title = jsonText(obj, "title"),
            artist = preferredArtist(obj),
            album = jsonText(obj, "album"),
            duration = obj.optLong("duration"),
            thumbnail = jsonText(obj, "thumbnail").ifBlank { null },
            message = jsonText(obj, "message").ifBlank { null },
        )
    }
}
