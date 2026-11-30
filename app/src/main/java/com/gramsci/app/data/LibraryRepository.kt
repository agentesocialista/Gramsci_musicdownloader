package com.gramsci.app.data

import android.content.ContentUris
import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.gramsci.app.python.ProbeItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class LibraryRepository(context: Context) {
    private val dao = AppDatabase.get(context).trackDao()
    private val appContext = context.applicationContext

    val all: Flow<List<TrackEntity>> = dao.observeAll()
    val favorites: Flow<List<TrackEntity>> = dao.observeFavorites()
    val mostPlayed: Flow<List<TrackEntity>> = dao.observeMostPlayed()

    fun search(query: String): Flow<List<TrackEntity>> = dao.search(query)

    suspend fun save(item: ProbeItem, contentUri: String, coverPath: String?) {
        val existing = dao.get(item.id)
        dao.upsert(
            TrackEntity(
                id = item.id,
                title = item.title.ifBlank { item.id },
                artist = item.artist.ifBlank { "Sconosciuto" },
                album = item.album,
                genre = "",
                duration = item.duration,
                trackNumber = item.trackNumber,
                contentUri = contentUri,
                coverPath = coverPath ?: existing?.coverPath,
                dateAdded = existing?.dateAdded ?: System.currentTimeMillis(),
                playCount = existing?.playCount ?: 0,
                favorite = existing?.favorite ?: false,
            ),
        )
        deduplicate()
    }

    suspend fun exists(id: String): Boolean = dao.get(id) != null

    /** True when the audio behind a row is still readable. */
    suspend fun isAvailable(id: String): Boolean = withContext(Dispatchers.IO) {
        val track = dao.get(id) ?: return@withContext false
        isAvailable(track)
    }

    private fun isAvailable(track: TrackEntity): Boolean {
        val uri = Uri.parse(track.contentUri)
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return File(track.contentUri).exists()
        return try {
            appContext.contentResolver.openFileDescriptor(uri, "r")?.close()
            true
        } catch (_: SecurityException) {
            // The SAF folder permission may be temporarily revoked: keep the row.
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Drops rows whose audio file was deleted outside the app. */
    suspend fun removeUnavailable(): Int = withContext(Dispatchers.IO) {
        val missing = dao.observeAll().first().filterNot(::isAvailable).map { it.id }
        missing.forEach { dao.delete(it) }
        missing.size
    }

    /**
     * Merges rows pointing at the same audio file. A download and a later MediaStore
     * import of the same file must stay a single entry in the library.
     */
    suspend fun deduplicate(): Int = withContext(Dispatchers.IO) {
        val groups = dao.observeAll().first()
            .mapNotNull { track -> fileKey(track)?.let { it to track } }
            .groupBy({ it.first }, { it.second })
        var removed = 0
        groups.values.filter { it.size > 1 }.forEach { group ->
            val keeper = group.minWithOrNull(
                compareBy<TrackEntity> { !isAvailable(it) }
                    .thenBy { it.id.startsWith("device:") }
                    .thenByDescending { it.playCount }
                    .thenBy { it.dateAdded },
            ) ?: return@forEach
            dao.upsert(
                keeper.copy(
                    contentUri = group.firstOrNull(::isAvailable)?.contentUri ?: keeper.contentUri,
                    playCount = group.maxOf { it.playCount },
                    favorite = group.any { it.favorite },
                    dateAdded = group.minOf { it.dateAdded },
                    coverPath = keeper.coverPath ?: group.firstNotNullOfOrNull { it.coverPath },
                    trackNumber = group.firstOrNull { it.trackNumber > 0 }?.trackNumber
                        ?: keeper.trackNumber,
                ),
            )
            group.filter { it.id != keeper.id }.forEach { track ->
                dao.delete(track.id)
                removed++
            }
        }
        removed
    }

    /** Stable identity of the audio file, shared by downloads and device imports. */
    private fun fileKey(track: TrackEntity): String? {
        if (!track.id.startsWith("device:")) return track.id
        val mediaId = track.contentUri.substringAfterLast('/').toLongOrNull() ?: return null
        val name = appContext.contentResolver.query(
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, mediaId),
            arrayOf(MediaStore.Audio.Media.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { rows -> if (rows.moveToNext()) rows.getString(0) else null } ?: return null
        return name.substringBeforeLast('.')
    }

    suspend fun importDeviceMusic(metadata: Map<String, TrackMetadata> = emptyMap()): Int =
        withContext(Dispatchers.IO) {
            val pathColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Audio.Media.RELATIVE_PATH
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Audio.Media.DATA
            }
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.ALBUM,
                MediaStore.Audio.Media.DURATION,
                pathColumn,
            )
            val cursor = appContext.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                null,
            ) ?: return@withContext 0

            var count = 0
            cursor.use { rows ->
                val idColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val nameColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durationColumn = rows.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val pathIndex = rows.getColumnIndex(pathColumn)

                while (rows.moveToNext()) {
                    val mediaId = rows.getLong(idColumn)
                    val trackId = "device:$mediaId"
                    if (dao.get(trackId) != null) continue
                    val path = if (pathIndex >= 0) rows.getString(pathIndex) ?: "" else ""
                    if (isMessengerAudio(path)) continue

                    val fileName = rows.getString(nameColumn) ?: ""
                    val base = fileName.substringBeforeLast('.')
                    val meta = metadata[base]
                    if (meta != null) {
                        val known = dao.get(base)
                        if (known != null) {
                            // The file is already in the library under its YouTube id.
                            // A previous scan may have added a second "device:" row for
                            // the same audio: merge it and keep a single entry.
                            dao.get(trackId)?.let { duplicate ->
                                dao.upsert(
                                    known.copy(
                                        playCount = maxOf(known.playCount, duplicate.playCount),
                                        favorite = known.favorite || duplicate.favorite,
                                        dateAdded = minOf(known.dateAdded, duplicate.dateAdded),
                                    ),
                                )
                                dao.delete(trackId)
                            }
                            continue
                        }
                    }
                    val uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    )
                    dao.upsert(
                        TrackEntity(
                            id = trackId,
                            title = meta?.title
                                ?: (rows.getString(titleColumn) ?: "").ifBlank { fileName },
                            artist = meta?.artist
                                ?: (rows.getString(artistColumn) ?: "").ifBlank { "Sconosciuto" },
                            album = meta?.album ?: rows.getString(albumColumn) ?: "",
                            duration = meta?.duration?.takeIf { it > 0 }
                                ?: rows.getLong(durationColumn),
                            trackNumber = meta?.trackNumber ?: 0,
                            contentUri = uri.toString(),
                            coverPath = meta?.coverPath,
                        ),
                    )
                    count++
                }
            }
            deduplicate()
            count
        }

    /** Restores title/artist/cover on rows imported before sidecars existed. */
    suspend fun repairMetadata(metadata: Map<String, TrackMetadata>): Int {
        if (metadata.isEmpty()) return 0
        var count = 0
        dao.observeAll().first()
            .filter { it.id.startsWith("device:") }
            .forEach { track ->
                val base = track.title.substringBeforeLast('.')
                val meta = metadata[track.title] ?: metadata[base] ?: return@forEach
                if (track.title == meta.title &&
                    track.artist.equals(meta.artist, true) &&
                    track.coverPath != null
                ) {
                    return@forEach
                }
                dao.upsert(
                    track.copy(
                        title = meta.title.ifBlank { track.title },
                        artist = meta.artist.ifBlank { track.artist },
                        album = meta.album.ifBlank { track.album },
                        duration = if (meta.duration > 0) meta.duration else track.duration,
                        trackNumber = if (meta.trackNumber > 0) meta.trackNumber else track.trackNumber,
                        coverPath = meta.coverPath,
                    ),
                )
                count++
            }
        return count
    }

    suspend fun toggleFavorite(id: String, current: Boolean) = dao.setFavorite(id, !current)

    suspend fun incrementPlay(id: String) = dao.incrementPlay(id)

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun fetchCover(id: String, url: String?): String? = withContext(Dispatchers.IO) {
        if (url.isNullOrBlank()) return@withContext null
        val safeId = id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val dir = File(appContext.filesDir, "covers").apply { mkdirs() }
        val file = File(dir, "$safeId.jpg")
        if (file.exists() && file.length() > 0) return@withContext file.absolutePath
        try {
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.requestMethod = "GET"
            val bytes = connection.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return@withContext null
            CoverStore.writeJpeg(dir, "$safeId.jpg", bytes)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private val messengerFolders = listOf(
            "whatsapp", "telegram", "signal", "messenger",
            "wechat", "viber", "skype", "discord",
        )

        internal fun isMessengerAudio(path: String): Boolean {
            val lower = path.lowercase()
            return messengerFolders.any { lower.contains(it) }
        }
    }
}
