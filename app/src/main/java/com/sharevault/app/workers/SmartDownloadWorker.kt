package com.sharevault.app.workers

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.sharevault.app.MainActivity
import com.sharevault.app.ShareVaultApp
import com.sharevault.app.data.model.DownloadStatus
import com.sharevault.app.data.model.ItemType
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.engine.DownloadMode
import com.sharevault.app.engine.DownloadRequestOptions
import com.sharevault.app.engine.MediaStoreExporter
import com.sharevault.app.engine.UrlUtils
import kotlinx.coroutines.flow.first

class SmartDownloadWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override suspend fun doWork(): Result {
        val app = applicationContext as ShareVaultApp
        val dao = app.database.vaultDao()
        val itemId = inputData.getLong(KEY_ITEM_ID, -1L)
        if (itemId <= 0L) return Result.failure()

        val item = dao.getItemById(itemId) ?: return Result.failure()
        val url = item.url ?: return Result.failure()
        val settings = app.settings.settings.first()

        val mode = runCatching { DownloadMode.valueOf(inputData.getString(KEY_MODE) ?: "VIDEO") }
            .getOrDefault(DownloadMode.VIDEO)
        val maxHeight = inputData.getInt(KEY_MAX_HEIGHT, -1).takeIf { it > 0 }
        val audioFmt = inputData.getString(KEY_AUDIO_FORMAT) ?: settings.defaultAudioFormat
        val audioBitrate = inputData.getInt(KEY_AUDIO_BITRATE, settings.defaultAudioBitrate)
        val customSelector = inputData.getString(KEY_CUSTOM_FORMAT)
        val formatLabel = inputData.getString(KEY_FORMAT_LABEL).orEmpty()
        val exportToGallery = inputData.getBoolean(KEY_EXPORT_MEDIASTORE, settings.autoExportMediaStore)
        val embedThumb = inputData.getBoolean(KEY_EMBED_THUMB, settings.embedThumbnail)
        val embedMeta = inputData.getBoolean(KEY_EMBED_META, settings.embedMetadata)
        val subs = inputData.getBoolean(KEY_SUBTITLES, settings.downloadSubtitles)
        val sponsorBlock = inputData.getBoolean(KEY_SPONSORBLOCK, settings.sponsorBlock)

        val options = DownloadRequestOptions(
            mode = mode,
            videoMaxHeight = maxHeight,
            audioFormat = audioFmt,
            audioBitrateKbps = audioBitrate,
            customFormatSelector = customSelector,
            formatLabel = formatLabel,
            embedThumbnail = embedThumb,
            embedMetadata = embedMeta,
            downloadSubtitles = subs,
            subtitleLang = settings.subtitleLang,
            sponsorBlock = sponsorBlock,
            useAria2c = settings.useAria2c,
            exportToMediaStore = exportToGallery,
            customArgs = settings.customYtDlpArgs,
            cookiesFilePath = settings.cookiesFilePath.ifBlank {
                java.io.File(applicationContext.filesDir, "cookies.txt")
                    .takeIf { it.exists() && it.length() > 0L }?.absolutePath.orEmpty()
            },
            instagramUserAgent = settings.instagramUserAgent,
            expectedTitle = item.title.takeUnless { it.startsWith("http") || it == "Fetching..." },
            expectedUploader = item.uploader,
            expectedThumbnailUrl = item.remoteThumbnailUrl,
            expectedDurationMs = item.durationMs,
        )

        val notifId = NOTIF_BASE_ID + (itemId % 1000).toInt()
        val processId = "sv_dl_$itemId"
        setForeground(createForegroundInfo(notifId, item.title, "Starting...", 0, true))
        dao.updateProgress(itemId, DownloadStatus.FETCHING.name, 0, "", "", null)

        var lastNotifTime = 0L

        return try {
            val outcome = app.extractor.download(url, processId, options) { pct, speed, eta, stage ->
                val statusName = if (stage.contains("Merging") || stage.contains("Extracting") || stage.contains("Embedding")) {
                    DownloadStatus.MERGING.name
                } else {
                    DownloadStatus.DOWNLOADING.name
                }
                val now = System.currentTimeMillis()
                if (now - lastNotifTime > 350L || pct == 100) {
                    lastNotifTime = now
                    val detail = listOf(stage, speed, if (eta.isNotBlank()) "ETA $eta" else "")
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    notificationManager.notify(
                        notifId,
                        buildProgressNotification(outcomeTitle(item.title, options.expectedTitle), detail, pct, pct == 0),
                    )
                }
                // Fire-and-forget update via launch? Inside callback just runBlocking-free update via helper
                app.updateProgressAsync(itemId, statusName, pct, speed, eta)
            }

            val exportedUri = if (exportToGallery) {
                MediaStoreExporter.exportToGallery(
                    context = applicationContext,
                    sourceFile = outcome.file,
                    displayName = outcome.title,
                    mimeType = outcome.mimeType,
                    itemType = outcome.itemType,
                )
            } else null

            val latest = dao.getItemById(itemId) ?: item
            dao.updateItem(
                latest.copy(
                    title = outcome.title.ifBlank { latest.title },
                    uploader = outcome.uploader.ifBlank { latest.uploader },
                    formatLabel = outcome.formatLabel,
                    itemType = outcome.itemType.name,
                    mediaLocalPath = outcome.file.absolutePath,
                    thumbnailPath = outcome.thumbnailPath ?: latest.thumbnailPath,
                    remoteThumbnailUrl = outcome.remoteThumbnailUrl ?: latest.remoteThumbnailUrl,
                    mimeType = outcome.mimeType,
                    fileSizeBytes = outcome.file.length(),
                    width = outcome.width,
                    height = outcome.height,
                    durationMs = outcome.durationMs,
                    downloadStatus = DownloadStatus.COMPLETED.name,
                    downloadProgress = 100,
                    downloadSpeed = "",
                    downloadEta = "",
                    downloadError = null,
                    savedToMediaStoreUri = exportedUri ?: latest.savedToMediaStoreUri,
                    updatedAt = System.currentTimeMillis(),
                )
            )

            app.repository.applyAutoRules(itemId)

            postCompletionNotification(notifId, outcome.title, "${outcome.formatLabel} • ${UrlUtils.formatBytes(outcome.file.length())}")
            Result.success()
        } catch (t: Throwable) {
            if (isStopped) {
                app.extractor.cancelProcess(processId)
                dao.updateProgress(itemId, DownloadStatus.CANCELLED.name, 0, "", "", "Cancelled")
                return Result.failure()
            }
            val msg = (t.message ?: t.javaClass.simpleName).take(260)
            dao.updateProgress(itemId, DownloadStatus.FAILED.name, 0, "", "", msg)
            postErrorNotification(notifId, item.title, msg)
            Result.failure()
        }
    }

    private fun outcomeTitle(itemTitle: String, expected: String?): String =
        expected?.takeIf { it.isNotBlank() } ?: itemTitle

    private fun createForegroundInfo(
        notifId: Int,
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean,
    ): ForegroundInfo {
        val notif = buildProgressNotification(title, text, progress, indeterminate)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(notifId, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notifId, notif)
        }
    }

    private fun buildProgressNotification(
        title: String,
        text: String,
        progress: Int,
        indeterminate: Boolean,
    ) = NotificationCompat.Builder(applicationContext, ShareVaultApp.CHANNEL_DOWNLOADS)
        .setSmallIcon(android.R.drawable.stat_sys_download)
        .setContentTitle(title.take(64))
        .setContentText(text)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .setProgress(100, progress, indeterminate)
        .setContentIntent(openAppIntent())
        .build()

    private fun postCompletionNotification(notifId: Int, title: String, subtitle: String) {
        val notif = NotificationCompat.Builder(applicationContext, ShareVaultApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Saved: ${title.take(56)}")
            .setContentText(subtitle)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        notificationManager.notify(notifId + 10_000, notif)
    }

    private fun postErrorNotification(notifId: Int, title: String, error: String) {
        val notif = NotificationCompat.Builder(applicationContext, ShareVaultApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Failed: ${title.take(56)}")
            .setContentText(error)
            .setStyle(NotificationCompat.BigTextStyle().bigText(error))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent())
            .build()
        notificationManager.notify(notifId + 20_000, notif)
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            applicationContext,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    companion object {
        const val KEY_ITEM_ID = "item_id"
        const val KEY_MODE = "mode"
        const val KEY_MAX_HEIGHT = "max_height"
        const val KEY_AUDIO_FORMAT = "audio_format"
        const val KEY_AUDIO_BITRATE = "audio_bitrate"
        const val KEY_CUSTOM_FORMAT = "custom_format"
        const val KEY_FORMAT_LABEL = "format_label"
        const val KEY_EXPORT_MEDIASTORE = "export_mediastore"
        const val KEY_EMBED_THUMB = "embed_thumb"
        const val KEY_EMBED_META = "embed_meta"
        const val KEY_SUBTITLES = "subtitles"
        const val KEY_SPONSORBLOCK = "sponsorblock"
        private const val NOTIF_BASE_ID = 4100

        suspend fun enqueue(
            context: Context,
            url: String,
            options: DownloadRequestOptions,
            sourceApp: String? = null,
        ): Long {
            val app = context.applicationContext as ShareVaultApp
            val cleanUrl = UrlUtils.extractFirstUrl(url) ?: url.trim()
            val platform = UrlUtils.detectPlatform(cleanUrl)
            val guessedType = when (options.mode) {
                DownloadMode.AUDIO -> ItemType.AUDIO
                DownloadMode.DIRECT -> UrlUtils.itemTypeFromExtension(UrlUtils.guessDirectExtension(cleanUrl))
                else -> ItemType.VIDEO
            }
            val initialTitle = options.expectedTitle?.takeIf { it.isNotBlank() }
                ?: "$platform download"

            val itemId = app.repository.insertItem(
                VaultItemEntity(
                    title = initialTitle,
                    url = cleanUrl,
                    canonicalUrl = cleanUrl.substringBefore('?'),
                    domain = UrlUtils.domainOf(cleanUrl),
                    platform = platform,
                    uploader = options.expectedUploader,
                    formatLabel = options.formatLabel.ifBlank { options.mode.name },
                    sourceApp = sourceApp,
                    itemType = guessedType.name,
                    remoteThumbnailUrl = options.expectedThumbnailUrl,
                    durationMs = options.expectedDurationMs,
                    downloadStatus = DownloadStatus.QUEUED.name,
                    folderId = options.folderId,
                )
            )
            if (options.extraTagsCsv.isNotBlank()) {
                app.repository.attachTagsCsv(itemId, options.extraTagsCsv)
            }
            enqueueExisting(context, itemId, options)
            return itemId
        }

        fun enqueueExisting(context: Context, itemId: Long, options: DownloadRequestOptions) {
            val data = Data.Builder()
                .putLong(KEY_ITEM_ID, itemId)
                .putString(KEY_MODE, options.mode.name)
                .putInt(KEY_MAX_HEIGHT, options.videoMaxHeight ?: -1)
                .putString(KEY_AUDIO_FORMAT, options.audioFormat)
                .putInt(KEY_AUDIO_BITRATE, options.audioBitrateKbps)
                .putString(KEY_CUSTOM_FORMAT, options.customFormatSelector)
                .putString(KEY_FORMAT_LABEL, options.formatLabel)
                .putBoolean(KEY_EXPORT_MEDIASTORE, options.exportToMediaStore)
                .putBoolean(KEY_EMBED_THUMB, options.embedThumbnail)
                .putBoolean(KEY_EMBED_META, options.embedMetadata)
                .putBoolean(KEY_SUBTITLES, options.downloadSubtitles)
                .putBoolean(KEY_SPONSORBLOCK, options.sponsorBlock)
                .build()

            val request = OneTimeWorkRequestBuilder<SmartDownloadWorker>()
                .setInputData(data)
                .addTag("download_$itemId")
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "sharevault_dl_$itemId",
                ExistingWorkPolicy.REPLACE,
                request,
            )
        }

        fun cancel(context: Context, itemId: Long) {
            val app = context.applicationContext as ShareVaultApp
            app.extractor.cancelProcess("sv_dl_$itemId")
            WorkManager.getInstance(context).cancelUniqueWork("sharevault_dl_$itemId")
        }
    }
}
