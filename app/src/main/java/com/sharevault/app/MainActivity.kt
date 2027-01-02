package com.sharevault.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.sharevault.app.data.model.DownloadStatus
import com.sharevault.app.data.model.StorageStats
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.data.prefs.UserSettings
import com.sharevault.app.engine.DownloadMode
import com.sharevault.app.engine.DownloadRequestOptions
import com.sharevault.app.engine.ExtractedMediaInfo
import com.sharevault.app.engine.UrlUtils
import com.sharevault.app.ui.screens.DownloadScreen
import com.sharevault.app.ui.screens.FormatPickerSheet
import com.sharevault.app.ui.screens.InstagramLoginDialog
import com.sharevault.app.ui.screens.InstagramWebViewExtractorDialog
import com.sharevault.app.ui.screens.LibraryScreen
import com.sharevault.app.ui.screens.MiniPlayerBar
import com.sharevault.app.ui.screens.MusicScreen
import com.sharevault.app.ui.screens.NowPlayingSheet
import com.sharevault.app.ui.screens.SettingsScreen
import com.sharevault.app.ui.screens.VideoPlayerDialog
import com.sharevault.app.ui.theme.ShareVaultTheme
import com.sharevault.app.ui.util.FileActions
import com.sharevault.app.workers.SmartDownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : AppCompatActivity() {

    private val incomingUrlState = mutableStateOf<String?>(null)
    private val incomingWebViewUrlState = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        val app = application as ShareVaultApp

        setContent {
            val scope = rememberCoroutineScope()
            val settings by app.settings.settings.collectAsState(initial = UserSettings())
            val engineStatus by app.extractor.status.collectAsState()
            val allItems by app.repository.allItems.collectAsState(initial = emptyList())
            val activeDownloads by app.repository.activeDownloads.collectAsState(initial = emptyList())
            val playableMedia by app.repository.playableMedia.collectAsState(initial = emptyList())
            val folders by app.repository.folders.collectAsState(initial = emptyList())
            val autoRules by app.repository.autoRules.collectAsState(initial = emptyList())
            val playerState by app.playerController.state.collectAsState()

            var selectedTab by remember { mutableIntStateOf(0) }
            var urlText by remember { mutableStateOf("") }
            var clipboardUrl by remember { mutableStateOf<String?>(null) }
            var selectedMode by remember { mutableStateOf(DownloadMode.VIDEO) }
            var isFetching by remember { mutableStateOf(false) }
            var fetchError by remember { mutableStateOf<String?>(null) }
            var extractedInfo by remember { mutableStateOf<ExtractedMediaInfo?>(null) }
            var showNowPlaying by remember { mutableStateOf(false) }
            var showInstagramLogin by remember { mutableStateOf(false) }
            var igExtractorUrl by remember { mutableStateOf<String?>(null) }
            var videoItem by remember { mutableStateOf<VaultItemEntity?>(null) }
            var storageStats by remember { mutableStateOf(StorageStats()) }
            var isUpdatingYtDlp by remember { mutableStateOf(false) }
            var ytDlpMsg by remember { mutableStateOf<String?>(null) }
            var unlocked by remember { mutableStateOf(false) }

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) {}

            val cookiesPicker = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        val dest = File(filesDir, "cookies.txt")
                        contentResolver.openInputStream(uri)?.use { input ->
                            dest.outputStream().use { output -> input.copyTo(output) }
                        }
                        app.settings.update { it.copy(cookiesFilePath = dest.absolutePath) }
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@MainActivity, "Cookies imported", Toast.LENGTH_SHORT).show()
                        }
                    }.onFailure {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(this@MainActivity, "Failed to read cookies file", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            val backupExportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    val json = app.repository.exportBackupJson()
                    withContext(Dispatchers.IO) {
                        contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    }
                    Toast.makeText(this@MainActivity, "Backup exported", Toast.LENGTH_SHORT).show()
                }
            }

            val backupImportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                uri ?: return@rememberLauncherForActivityResult
                scope.launch {
                    runCatching {
                        val raw = withContext(Dispatchers.IO) {
                            contentResolver.openInputStream(uri)?.bufferedReader()?.readText().orEmpty()
                        }
                        val count = app.repository.importBackupJson(raw)
                        Toast.makeText(this@MainActivity, "Imported $count items", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this@MainActivity, "Import failed: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            fun triggerFetch(targetUrl: String) {
                val cleaned = UrlUtils.extractFirstUrl(targetUrl) ?: targetUrl.trim()
                if (!UrlUtils.isValidHttpUrl(cleaned)) {
                    fetchError = "Enter a valid http/https link"
                    return
                }
                isFetching = true
                fetchError = null
                scope.launch {
                    val st = app.settings.settings.first()
                    val result = app.extractor.fetchInfo(cleaned, st.cookiesFilePath, st.instagramUserAgent)
                    isFetching = false
                    result.onSuccess { info ->
                        extractedInfo = info
                    }.onFailure { err ->
                        if (UrlUtils.isInstagramUrl(cleaned)) {
                            // Automatically fall back to Chromium WebView media sniffer (real browser TLS + JS + cookies!)
                            igExtractorUrl = cleaned
                            fetchError = null
                        } else {
                            fetchError = err.message ?: "Could not extract media info from this link"
                        }
                    }
                }
            }

            // Ask POST_NOTIFICATIONS on Android 13+
            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                clipboardUrl = UrlUtils.extractFirstUrl(FileActions.getClipboardText(this@MainActivity))
            }

            // Handle deep link from ShareReceiverActivity -> Choose Format
            val incoming = incomingUrlState.value
            LaunchedEffect(incoming) {
                if (!incoming.isNullOrBlank()) {
                    selectedTab = 0
                    urlText = incoming
                    incomingUrlState.value = null
                    triggerFetch(incoming)
                }
            }

            // Handle deep link from ShareReceiverActivity -> Instagram Browser Extractor
            val incomingWebView = incomingWebViewUrlState.value
            LaunchedEffect(incomingWebView) {
                if (!incomingWebView.isNullOrBlank()) {
                    selectedTab = 0
                    urlText = incomingWebView
                    incomingWebViewUrlState.value = null
                    igExtractorUrl = incomingWebView
                }
            }

            // Refresh storage stats when entering Settings
            LaunchedEffect(selectedTab, allItems.size) {
                if (selectedTab == 3) {
                    storageStats = app.repository.computeStorageStats()
                }
            }

            // Check Biometric Lock
            val requiresLock = settings.biometricLock && !unlocked
            LaunchedEffect(requiresLock) {
                if (requiresLock) {
                    promptBiometric { unlocked = true }
                }
            }

            ShareVaultTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                if (requiresLock) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.Lock, null, modifier = Modifier.padding(bottom = 12.dp))
                            Text("ShareVault Locked")
                            Button(
                                onClick = { promptBiometric { unlocked = true } },
                                modifier = Modifier.padding(top = 16.dp),
                            ) { Text("Unlock") }
                        }
                    }
                } else {
                    Scaffold(
                        bottomBar = {
                            Column {
                                if (playerState.currentItem != null) {
                                    MiniPlayerBar(
                                        state = playerState,
                                        onExpand = { showNowPlaying = true },
                                        onTogglePlay = { app.playerController.togglePlayPause() },
                                        onNext = { app.playerController.next() },
                                        onClose = { app.playerController.stopAndClear() },
                                    )
                                }
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = selectedTab == 0,
                                        onClick = { selectedTab = 0 },
                                        icon = { Icon(Icons.Rounded.Download, null) },
                                        label = { Text("Download") },
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 1,
                                        onClick = { selectedTab = 1 },
                                        icon = { Icon(Icons.Rounded.FolderCopy, null) },
                                        label = { Text("Vault") },
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 2,
                                        onClick = { selectedTab = 2 },
                                        icon = { Icon(Icons.Rounded.Headphones, null) },
                                        label = { Text("Music") },
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 3,
                                        onClick = { selectedTab = 3 },
                                        icon = { Icon(Icons.Rounded.Settings, null) },
                                        label = { Text("Settings") },
                                    )
                                }
                            }
                        },
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding),
                        ) {
                            when (selectedTab) {
                                0 -> DownloadScreen(
                                    urlText = urlText,
                                    onUrlChange = { urlText = it; fetchError = null },
                                    clipboardUrl = clipboardUrl,
                                    selectedMode = selectedMode,
                                    onModeChange = { selectedMode = it },
                                    isFetching = isFetching,
                                    fetchError = fetchError,
                                    engineStatus = engineStatus,
                                    activeDownloads = activeDownloads,
                                    recentItems = allItems.filter { it.item.statusEnum !in listOf(DownloadStatus.QUEUED, DownloadStatus.FETCHING, DownloadStatus.DOWNLOADING, DownloadStatus.MERGING) },
                                    onFetchFormats = { triggerFetch(urlText) },
                                    onQuickDownload = { mode ->
                                        val clean = UrlUtils.extractFirstUrl(urlText) ?: urlText.trim()
                                        if (!UrlUtils.isValidHttpUrl(clean)) {
                                            fetchError = "Enter a valid http/https link"
                                            return@DownloadScreen
                                        }
                                        scope.launch {
                                            val st = app.settings.settings.first()
                                            val maxH = st.defaultVideoQuality.toIntOrNull()
                                            SmartDownloadWorker.enqueue(
                                                context = this@MainActivity,
                                                url = clean,
                                                options = DownloadRequestOptions(
                                                    mode = mode,
                                                    videoMaxHeight = maxH,
                                                    audioFormat = st.defaultAudioFormat,
                                                    audioBitrateKbps = st.defaultAudioBitrate,
                                                    formatLabel = when (mode) {
                                                        DownloadMode.AUDIO -> "${st.defaultAudioFormat.uppercase()} ${st.defaultAudioBitrate}k"
                                                        DownloadMode.DIRECT -> "DIRECT"
                                                        else -> "${maxH?.let { "${it}p" } ?: "Best"} MP4"
                                                    },
                                                    embedThumbnail = st.embedThumbnail,
                                                    embedMetadata = st.embedMetadata,
                                                    downloadSubtitles = st.downloadSubtitles,
                                                    subtitleLang = st.subtitleLang,
                                                    sponsorBlock = st.sponsorBlock,
                                                    useAria2c = st.useAria2c,
                                                    exportToMediaStore = st.autoExportMediaStore,
                                                    customArgs = st.customYtDlpArgs,
                                                    cookiesFilePath = st.cookiesFilePath,
                                                    instagramUserAgent = st.instagramUserAgent,
                                                ),
                                            )
                                            urlText = ""
                                            Toast.makeText(this@MainActivity, "Download queued", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onCancelDownload = { id ->
                                        SmartDownloadWorker.cancel(this@MainActivity, id)
                                    },
                                    onRetryDownload = { item ->
                                        scope.launch {
                                            val st = app.settings.settings.first()
                                            val mode = if (item.typeEnum == com.sharevault.app.data.model.ItemType.AUDIO) DownloadMode.AUDIO
                                            else DownloadMode.VIDEO
                                            SmartDownloadWorker.enqueueExisting(
                                                context = this@MainActivity,
                                                itemId = item.id,
                                                options = DownloadRequestOptions(
                                                    mode = mode,
                                                    videoMaxHeight = st.defaultVideoQuality.toIntOrNull(),
                                                    audioFormat = st.defaultAudioFormat,
                                                    audioBitrateKbps = st.defaultAudioBitrate,
                                                    embedThumbnail = st.embedThumbnail,
                                                    embedMetadata = st.embedMetadata,
                                                    exportToMediaStore = st.autoExportMediaStore,
                                                    customArgs = st.customYtDlpArgs,
                                                    cookiesFilePath = st.cookiesFilePath,
                                                    instagramUserAgent = st.instagramUserAgent,
                                                ),
                                            )
                                        }
                                    },
                                    onOpenItem = { item ->
                                        when (item.typeEnum) {
                                            com.sharevault.app.data.model.ItemType.AUDIO -> {
                                                app.playerController.playItem(item, playableMedia.map { it.item })
                                                showNowPlaying = true
                                            }
                                            com.sharevault.app.data.model.ItemType.VIDEO -> {
                                                videoItem = item
                                            }
                                            else -> FileActions.openFile(this@MainActivity, item)
                                        }
                                    },
                                    onInstagramLogin = { showInstagramLogin = true },
                                    onOpenBrowserExtractor = { igExtractorUrl = it },
                                )

                                1 -> LibraryScreen(
                                    items = allItems,
                                    folders = folders,
                                    onPlayAudio = { item ->
                                        app.playerController.playItem(item, playableMedia.map { it.item })
                                        showNowPlaying = true
                                    },
                                    onPlayVideo = { item -> videoItem = item },
                                    onOpenFile = { item ->
                                        scope.launch { app.repository.markOpened(item.id) }
                                        FileActions.openFile(this@MainActivity, item)
                                    },
                                    onShare = { FileActions.shareItem(this@MainActivity, it) },
                                    onExportGallery = { item ->
                                        scope.launch {
                                            val uri = withContext(Dispatchers.IO) { FileActions.exportToGallery(this@MainActivity, item) }
                                            if (uri != null) app.database.vaultDao().updateMediaStoreUri(item.id, uri)
                                        }
                                    },
                                    onToggleFavorite = { item ->
                                        scope.launch { app.repository.setFavorite(item.id, !item.isFavorite) }
                                    },
                                    onToggleArchive = { item ->
                                        scope.launch { app.repository.setArchived(item.id, !item.isArchived) }
                                    },
                                    onMoveFolder = { item, folderId ->
                                        scope.launch { app.repository.setFolder(item.id, folderId) }
                                    },
                                    onRetry = { item ->
                                        scope.launch {
                                            val st = app.settings.settings.first()
                                            val mode = if (item.typeEnum == com.sharevault.app.data.model.ItemType.AUDIO) DownloadMode.AUDIO
                                            else DownloadMode.VIDEO
                                            SmartDownloadWorker.enqueueExisting(
                                                this@MainActivity,
                                                item.id,
                                                DownloadRequestOptions(
                                                    mode = mode,
                                                    videoMaxHeight = st.defaultVideoQuality.toIntOrNull(),
                                                    audioFormat = st.defaultAudioFormat,
                                                    audioBitrateKbps = st.defaultAudioBitrate,
                                                    embedThumbnail = st.embedThumbnail,
                                                    embedMetadata = st.embedMetadata,
                                                    exportToMediaStore = st.autoExportMediaStore,
                                                    customArgs = st.customYtDlpArgs,
                                                    cookiesFilePath = st.cookiesFilePath,
                                                    instagramUserAgent = st.instagramUserAgent,
                                                ),
                                            )
                                        }
                                    },
                                    onDelete = { item ->
                                        scope.launch { app.repository.deleteItemAndFile(item) }
                                    },
                                )

                                2 -> MusicScreen(
                                    playableItems = playableMedia,
                                    playerState = playerState,
                                    onPlayTrack = { track, queue ->
                                        app.playerController.playItem(track, queue)
                                    },
                                    onShuffleAll = { queue ->
                                        val shuffled = queue.shuffled()
                                        shuffled.firstOrNull()?.let { app.playerController.playItem(it, shuffled) }
                                    },
                                )

                                3 -> SettingsScreen(
                                    settings = settings,
                                    hasInstagramSession = com.sharevault.app.ui.screens.InstagramCookieHelper.hasValidSessionCookie(
                                        settings.cookiesFilePath.ifBlank { File(filesDir, "cookies.txt").absolutePath }
                                    ),
                                    engineStatus = engineStatus,
                                    storageStats = storageStats,
                                    folders = folders,
                                    autoRules = autoRules,
                                    isUpdatingYtDlp = isUpdatingYtDlp,
                                    ytDlpUpdateMessage = ytDlpMsg,
                                    onUpdateSettings = { transform ->
                                        scope.launch { app.settings.update(transform) }
                                    },
                                    onUpdateYtDlp = { channel ->
                                        isUpdatingYtDlp = true
                                        ytDlpMsg = null
                                        scope.launch {
                                            val res = app.extractor.updateYtDlp(channel)
                                            isUpdatingYtDlp = false
                                            res.onSuccess { msg ->
                                                ytDlpMsg = msg
                                                app.settings.update { it.copy(ytDlpVersion = app.extractor.status.value.ytDlpVersion) }
                                            }.onFailure { err ->
                                                ytDlpMsg = "Update failed: ${err.message}"
                                            }
                                        }
                                    },
                                    onImportCookies = { cookiesPicker.launch(arrayOf("text/plain", "*/*")) },
                                    onInstagramLogin = { showInstagramLogin = true },
                                    onClearCookies = {
                                        com.sharevault.app.ui.screens.InstagramCookieHelper.clearInstagramCookies(this@MainActivity) {
                                            scope.launch {
                                                app.settings.update { it.copy(cookiesFilePath = "", instagramUserAgent = "") }
                                                Toast.makeText(this@MainActivity, "Instagram cookies cleared", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    onAddFolder = { name -> scope.launch { app.repository.createFolder(name) } },
                                    onDeleteFolder = { f -> scope.launch { app.repository.deleteFolder(f) } },
                                    onAddRule = { r -> scope.launch { app.repository.saveAutoRule(r) } },
                                    onToggleRule = { r -> scope.launch { app.repository.saveAutoRule(r.copy(isEnabled = !r.isEnabled)) } },
                                    onDeleteRule = { r -> scope.launch { app.repository.deleteAutoRule(r) } },
                                    onClearCache = {
                                        scope.launch {
                                            val freed = app.repository.clearCache()
                                            storageStats = app.repository.computeStorageStats()
                                            Toast.makeText(this@MainActivity, "Freed ${UrlUtils.formatBytes(freed)}", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    onExportBackup = {
                                        backupExportLauncher.launch("sharevault_backup_${System.currentTimeMillis()}.json")
                                    },
                                    onImportBackup = {
                                        backupImportLauncher.launch(arrayOf("application/json", "*/*"))
                                    },
                                )
                            }
                        }
                    }

                    // Format Picker Bottom Sheet (Seal + YMusic)
                    extractedInfo?.let { info ->
                        FormatPickerSheet(
                            info = info,
                            folders = folders,
                            settings = settings,
                            onDismiss = { extractedInfo = null },
                            onStartDownload = { dlUrl, opts ->
                                scope.launch {
                                    SmartDownloadWorker.enqueue(this@MainActivity, dlUrl, opts)
                                    urlText = ""
                                    Toast.makeText(this@MainActivity, "Download started", Toast.LENGTH_SHORT).show()
                                }
                            },
                            onStartPlaylist = { entries, opts ->
                                scope.launch {
                                    entries.forEach { (u, t) ->
                                        SmartDownloadWorker.enqueue(
                                            this@MainActivity,
                                            u,
                                            opts.copy(expectedTitle = t, isPlaylistSingleItem = true),
                                        )
                                    }
                                    urlText = ""
                                    Toast.makeText(this@MainActivity, "Queued ${entries.size} playlist items", Toast.LENGTH_SHORT).show()
                                }
                            },
                        )
                    }

                    // Full-screen Now Playing Sheet
                    if (showNowPlaying && playerState.currentItem != null) {
                        NowPlayingSheet(
                            state = playerState,
                            onDismiss = { showNowPlaying = false },
                            onTogglePlay = { app.playerController.togglePlayPause() },
                            onSeek = { app.playerController.seekTo(it) },
                            onNext = { app.playerController.next() },
                            onPrevious = { app.playerController.previous() },
                            onToggleShuffle = { app.playerController.toggleShuffle() },
                            onCycleRepeat = { app.playerController.cycleRepeat() },
                            onSetSpeed = { app.playerController.setSpeed(it) },
                            onSetSleepTimer = { app.playerController.setSleepTimer(it) },
                            onShare = { FileActions.shareItem(this@MainActivity, it) },
                        )
                    }

                    // Full-screen Video Player Dialog
                    videoItem?.let { item ->
                        VideoPlayerDialog(
                            item = item,
                            onDismiss = { videoItem = null },
                            onSwitchToBackgroundAudio = { v ->
                                app.playerController.playItem(v, playableMedia.map { it.item })
                                showNowPlaying = true
                            },
                        )
                    }

                    // In-app Instagram WebView Login for Cookies (Reels, Stories, Private Posts)
                    if (showInstagramLogin) {
                        InstagramLoginDialog(
                            onDismiss = { showInstagramLogin = false },
                            onCookiesSaved = { path, ua ->
                                scope.launch {
                                    app.settings.update { it.copy(cookiesFilePath = path, instagramUserAgent = ua) }
                                    fetchError = null
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Instagram login saved! You can now download Reels, Carousels, Stories & private posts.",
                                        Toast.LENGTH_LONG,
                                    ).show()
                                }
                            },
                        )
                    }

                    // Built-in Chromium WebView Extractor for Instagram (bypasses yt-dlp 429 & React-only embeds!)
                    igExtractorUrl?.let { target ->
                        InstagramWebViewExtractorDialog(
                            targetUrl = target,
                            onDismiss = { igExtractorUrl = null },
                            onExtracted = { info ->
                                igExtractorUrl = null
                                extractedInfo = info
                            },
                            onCookiesUpdated = { path, ua ->
                                scope.launch {
                                    app.settings.update { it.copy(cookiesFilePath = path, instagramUserAgent = ua) }
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_FETCH_URL -> incomingUrlState.value = intent.getStringExtra(EXTRA_URL)
            ACTION_IG_WEBVIEW_EXTRACT -> incomingWebViewUrlState.value = intent.getStringExtra(EXTRA_URL)
        }
    }

    private fun promptBiometric(onSuccess: () -> Unit) {
        val manager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onSuccess()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onSuccess()
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock ShareVault")
            .setSubtitle("Verify to access your saved media & links")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }

    companion object {
        const val ACTION_FETCH_URL = "com.sharevault.app.ACTION_FETCH_URL"
        const val ACTION_IG_WEBVIEW_EXTRACT = "com.sharevault.app.ACTION_IG_WEBVIEW_EXTRACT"
        const val EXTRA_URL = "extra_url"
    }
}
