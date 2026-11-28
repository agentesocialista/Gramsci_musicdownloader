package com.gramsci.app.download

import android.app.PendingIntent
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.PendingIntentCompat
import com.gramsci.app.MainActivity
import com.gramsci.app.R
import com.gramsci.app.data.LibraryRepository
import com.gramsci.app.data.MetadataStore
import com.gramsci.app.data.SafManager
import com.gramsci.app.data.SettingsStore
import com.gramsci.app.python.ProbeItem
import com.gramsci.app.python.YtDlpBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var work: Job? = null

    private lateinit var settings: SettingsStore
    private lateinit var saf: SafManager
    private lateinit var repository: LibraryRepository

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        saf = SafManager(this)
        repository = LibraryRepository(this)
        createChannel()
        startForeground(NOTIFICATION_ID, buildNotification("Gramsci", null, true))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> DownloadManager.requestCancel()
            ACTION_PROCESS -> {
                if (work?.isActive != true) {
                    work = scope.launch { processQueue() }
                }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun processQueue() {
        val wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Gramsci::download")
        wakeLock.acquire(20 * 60 * 1000L)
        try {
            while (true) {
                val item = DownloadManager.queue.value.firstOrNull { it.state == DownloadState.QUEUED }
                    ?: break
                if (DownloadManager.isCancelled()) break
                try {
                    process(item)
                } catch (e: Exception) {
                    fail(item, e.message ?: "Errore imprevisto durante il download")
                }
            }
        } finally {
            if (wakeLock.isHeld) wakeLock.release()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private suspend fun process(item: DownloadItem) {
        val safeId = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val cache = File(cacheDir, "downloads").apply { mkdirs() }
        val progressFile = File(cache, "progress_$safeId.json")
        val staleInfo = File(cache, "$safeId.info.json")
        progressFile.delete()
        staleInfo.delete()
        val before = cache.listFiles()?.toSet().orEmpty()

        DownloadManager.update(item.id, DownloadState.DOWNLOADING)
        showProgress("Download: ${item.title}", -1f)

        val poller = scope.launch {
            while (isActive) {
                YtDlpBridge.readProgress(progressFile)?.let { progress ->
                    showProgress("Download: ${item.title}", progress.fraction)
                }
                delay(400)
            }
        }

        val meta = YtDlpBridge.download(item.url, cache, safeId, progressFile)
        poller.cancel()

        if (!meta.ok) {
            fail(item, meta.message ?: "Download non riuscito")
            progressFile.delete()
            return
        }

        val created = cache.listFiles { file ->
            file.isFile && file != progressFile && file !in before
        }.orEmpty()
        val produced = created.filter { it.extension.lowercase() in AUDIO_EXTENSIONS }
            .maxByOrNull { it.lastModified() }
            ?: cache.listFiles { file ->
                file.isFile && file.name.startsWith(safeId) && file.extension.lowercase() in AUDIO_EXTENSIONS
            }?.maxByOrNull { it.lastModified() }
        val nativeInfo = created.firstOrNull { it.name.endsWith(".info.json") }
            ?: File(cache, "$safeId.info.json").takeIf { it.exists() }

        if (produced == null) {
            fail(item, "File audio non trovato")
            progressFile.delete()
            return
        }

        DownloadManager.update(item.id, DownloadState.COPYING)
        showProgress("Salvataggio: ${item.title}", -1f)

        val folder = saf.parse(settings.settings.first().folderUri)
        if (folder == null) {
            fail(item, "Cartella musicale non configurata")
            produced.delete()
            nativeInfo?.delete()
            progressFile.delete()
            return
        }

        val extension = produced.extension.ifBlank { "m4a" }
        val uri = saf.copyIntoFolder(folder, produced, "$safeId.$extension")
        if (uri == null) {
            fail(item, "Impossibile scrivere nella cartella scelta")
        } else {
            val finalItem = ProbeItem(
                id = safeId,
                title = meta.title.ifBlank { item.title },
                url = item.url,
                duration = if (meta.duration > 0) meta.duration else item.duration,
                thumbnail = meta.thumbnail ?: item.thumbnail,
                artist = meta.artist.ifBlank { item.artist },
                album = meta.album.ifBlank { item.album },
            )
            val cover = repository.fetchCover(safeId, finalItem.thumbnail)
            repository.save(finalItem, uri.toString(), cover)

            // Keep a copy of the metadata outside the app-private data, so that
            // uninstalling and reinstalling Gramsci does not lose title/artist/cover.
            val metadataStore = MetadataStore(this, saf, settings.settings.first().folderUri)
            val sidecarWritten = if (nativeInfo != null) {
                metadataStore.writeRaw(safeId, nativeInfo.readText(), cover)
            } else {
                metadataStore.write(safeId, finalItem, cover)
            }

            DownloadManager.update(item.id, DownloadState.DONE)
            showProgress(
                if (sidecarWritten) "Scaricato: ${item.title}" else "Scaricato: ${item.title} (metadati non salvati)",
                1f,
            )
        }

        produced.delete()
        nativeInfo?.delete()
        progressFile.delete()
    }

    private fun fail(item: DownloadItem, message: String) {
        DownloadManager.update(item.id, DownloadState.ERROR, error = message)
        showProgress("Errore: ${item.title}", -1f)
    }

    private fun showProgress(title: String, fraction: Float) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager.notify(NOTIFICATION_ID, buildNotification(title, fraction, fraction < 0f))
    }

    private fun buildNotification(title: String, fraction: Float?, indeterminate: Boolean) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (indeterminate) "In corso" else "${(fraction?.times(100) ?: 0).toInt()}%")
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, ((fraction ?: 0f) * 100).toInt(), indeterminate)
            .setContentIntent(
                PendingIntentCompat.getActivity(
                    this,
                    0,
                    Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE,
                    false,
                ),
            )
            .build()

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.channel_download),
            NotificationManager.IMPORTANCE_LOW,
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private val AUDIO_EXTENSIONS = setOf(
            "m4a", "m4b", "mp3", "opus", "ogg", "oga", "webm", "wav", "aac", "flac",
        )
        private const val CHANNEL_ID = "gramsci_download"
        private const val NOTIFICATION_ID = 101
        const val ACTION_PROCESS = "com.gramsci.app.action.PROCESS_DOWNLOADS"
        const val ACTION_CANCEL = "com.gramsci.app.action.CANCEL_DOWNLOADS"

        fun start(context: Context) {
            val intent = Intent(context, DownloadService::class.java).setAction(ACTION_PROCESS)
            context.startForegroundService(intent)
        }

        fun cancel(context: Context) {
            val intent = Intent(context, DownloadService::class.java).setAction(ACTION_CANCEL)
            context.startForegroundService(intent)
        }
    }
}
