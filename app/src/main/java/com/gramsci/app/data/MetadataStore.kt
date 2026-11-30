package com.gramsci.app.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import com.gramsci.app.python.ProbeItem
import com.gramsci.app.python.YtDlpBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class TrackMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val duration: Long,
    val coverPath: String?,
    val trackNumber: Int = 0,
)

/**
 * Stores the information that must survive an uninstall next to the audio file,
 * in the SAF folder chosen by the user. The database and the private cover cache
 * are deleted with the app; these small sidecars are not.
 */
class MetadataStore(
    private val context: Context,
    private val saf: SafManager,
    private val folderUri: String?,
) {
    private fun tree(): Uri? = if (folderUri.isNullOrBlank()) null else saf.parse(folderUri)

    suspend fun readAll(): Map<String, TrackMetadata> = withContext(Dispatchers.IO) {
        val tree = tree() ?: return@withContext emptyMap()
        val result = mutableMapOf<String, TrackMetadata>()

        for (name in saf.listDocuments(tree)) {
            if (!name.startsWith(PREFIX) || !name.endsWith(INFO_SUFFIX)) continue
            val base = name.removePrefix(PREFIX).removeSuffix(INFO_SUFFIX)
            val text = saf.readBytes(tree, name)?.toString(Charsets.UTF_8) ?: continue
            val json = try {
                JSONObject(text)
            } catch (_: Exception) {
                continue
            }
            val title = json.optString("title").ifBlank { json.optString("track") }
            val album = json.optString("album")
            result[base] = TrackMetadata(
                title = title,
                artist = json.optString("artist")
                    .ifBlank { json.optString("uploader") }
                    .ifBlank { json.optString("channel") },
                // Some YouTube videos have no album: yt-dlp puts the track name there.
                // That is a single, not an album, so it must not appear in the album list.
                album = if (album.equals(title, ignoreCase = true)) "" else album,
                duration = json.optLong("duration"),
                coverPath = restoreCover(tree, base),
                trackNumber = json.optInt("playlist_index")
                    .takeIf { it > 0 } ?: json.optInt("track_number"),
            )
        }
        result
    }

    /** Writes a sidecar built from the metadata we already hold in the app. */
    suspend fun write(base: String, item: ProbeItem, coverPath: String?): Boolean {
        val json = JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("artist", item.artist)
            put("uploader", item.artist)
            put("album", item.album)
            put("duration", item.duration)
            if (item.trackNumber > 0) {
                put("playlist_index", item.trackNumber)
                put("track_number", item.trackNumber)
            }
            if (item.trackCount > 0) put("playlist_count", item.trackCount)
            if (!item.thumbnail.isNullOrBlank()) put("thumbnail", item.thumbnail)
        }
        return writeRaw(base, json.toString(), coverPath)
    }

    /** Writes the info.json produced by yt-dlp, keeping the full source metadata. */
    suspend fun writeRaw(base: String, jsonText: String, coverPath: String?): Boolean =
        withContext(Dispatchers.IO) {
            val tree = tree() ?: return@withContext false
            val written = saf.writeText(tree, "$PREFIX$base$INFO_SUFFIX", jsonText) != null
            if (written && !coverPath.isNullOrBlank()) {
                val source = File(coverPath)
                if (source.exists()) {
                    saf.copyIntoFolder(tree, source, "$PREFIX$base.jpg", "image/jpeg")
                }
            }
            written
        }

    /**
     * Adds embedded tags to audio files downloaded before tags were supported.
     * Uses the sidecar kept next to each file, so no network is needed.
     */
    suspend fun tagExistingFiles(): Int = withContext(Dispatchers.IO) {
        val tree = tree() ?: return@withContext 0
        val documents = saf.listDocuments(tree).toSet()
        val tempDir = File(context.cacheDir, "tag-existing").apply { mkdirs() }
        var count = 0
        for (name in saf.listDocuments(tree)) {
            if (!name.startsWith(PREFIX) || !name.endsWith(INFO_SUFFIX)) continue
            val base = name.removePrefix(PREFIX).removeSuffix(INFO_SUFFIX)
            val audio = MP4_EXTENSIONS.firstOrNull { "$base.$it" in documents } ?: continue
            val audioName = "$base.$audio"
            val jsonText = saf.readBytes(tree, name)?.toString(Charsets.UTF_8) ?: continue
            val temp = File(tempDir, audioName)
            try {
                if (!saf.readIntoFile(tree, audioName, temp)) continue
                if (!YtDlpBridge.tagFile(temp, jsonText, restoreCover(tree, base))) continue
                if (saf.replaceFrom(tree, audioName, temp)) {
                    saf.filePath(tree, audioName)?.let { path ->
                        MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("audio/mp4"), null)
                    }
                    count++
                }
            } finally {
                temp.delete()
            }
        }
        count
    }

    private fun restoreCover(tree: Uri, base: String): String? {
        val bytes = saf.readBytes(tree, "$PREFIX$base.jpg") ?: return null
        val dir = File(context.filesDir, "covers").apply { mkdirs() }
        val safe = base.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return CoverStore.writeJpeg(dir, "$safe.jpg", bytes)
    }

    companion object {
        private const val PREFIX = ".gramsci-"
        private const val INFO_SUFFIX = ".info.json"
        private val MP4_EXTENSIONS = listOf("m4a", "m4b", "aac", "mp4")
    }
}
