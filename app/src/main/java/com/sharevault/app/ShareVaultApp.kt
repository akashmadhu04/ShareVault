package com.sharevault.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.sharevault.app.data.VaultRepository
import com.sharevault.app.data.db.VaultDatabase
import com.sharevault.app.data.prefs.AppSettings
import com.sharevault.app.engine.MediaExtractorEngine
import com.sharevault.app.playback.PlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ShareVaultApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: VaultDatabase
        private set
    lateinit var settings: AppSettings
        private set
    lateinit var repository: VaultRepository
        private set
    lateinit var extractor: MediaExtractorEngine
        private set
    lateinit var playerController: PlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()

        database = VaultDatabase.getInstance(this)
        settings = AppSettings(this)
        repository = VaultRepository(this, database.vaultDao())
        extractor = MediaExtractorEngine(this)
        playerController = PlayerController(this)

        // Warm up yt-dlp + FFmpeg + aria2c asynchronously so launch is instant
        appScope.launch {
            val status = extractor.ensureInitialized()
            if (status.ytDlpVersion.isNotBlank()) {
                settings.update { it.copy(ytDlpVersion = status.ytDlpVersion) }
            }
        }
    }

    fun updateProgressAsync(itemId: Long, status: String, progress: Int, speed: String, eta: String) {
        appScope.launch {
            database.vaultDao().updateProgress(itemId, status, progress, speed, eta, null)
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val dlChannel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                "Media Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Shows progress for ShareVault yt-dlp and direct downloads"
            }
            nm.createNotificationChannel(dlChannel)
        }
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "sharevault_downloads"
    }
}
