package com.sharevault.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.sharevault.app.data.model.DownloadStatus
import com.sharevault.app.data.model.ItemType
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.data.prefs.UserSettings
import com.sharevault.app.engine.DownloadMode
import com.sharevault.app.engine.DownloadRequestOptions
import com.sharevault.app.engine.UrlUtils
import com.sharevault.app.ui.theme.ShareVaultTheme
import com.sharevault.app.workers.SmartDownloadWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class ShareReceiverActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as ShareVaultApp

        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT)
        val sharedSubject = intent?.getStringExtra(Intent.EXTRA_SUBJECT)
        val rawExtracted = UrlUtils.extractFirstUrl(sharedText)
        val extractedUrl = rawExtracted?.let { UrlUtils.normalizeUrl(it) }

        // Handle direct shared files (images, videos, audio, PDFs) silently into vault
        if (extractedUrl == null && (intent?.action == Intent.ACTION_SEND || intent?.action == Intent.ACTION_SEND_MULTIPLE)) {
            val uris = collectSharedUris(intent)
            if (uris.isNotEmpty()) {
                lifecycleScope.launch {
                    saveSharedUris(app, uris, sharedSubject)
                    finish()
                }
                return
            }
        }

        if (extractedUrl == null) {
            Toast.makeText(this, "No downloadable link found", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val platform = UrlUtils.detectPlatform(extractedUrl)
        val isDirect = UrlUtils.isLikelyDirectFile(extractedUrl)

        setContent {
            val settings by app.settings.settings.collectAsState(initial = UserSettings())
            ShareVaultTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                        .clickable { finish() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = false) {},
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 18.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                    ) {
                                        Text(
                                            platform,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        "ShareVault",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.Rounded.Close, "Close")
                                }
                            }

                            if (!sharedSubject.isNullOrBlank()) {
                                Text(
                                    sharedSubject,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(2.dp))
                            }
                            Text(
                                extractedUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Spacer(Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = {
                                        lifecycleScope.launch {
                                            val st = app.settings.settings.first()
                                            SmartDownloadWorker.enqueue(
                                                context = this@ShareReceiverActivity,
                                                url = extractedUrl,
                                                options = DownloadRequestOptions(
                                                    mode = DownloadMode.AUDIO,
                                                    audioFormat = st.defaultAudioFormat,
                                                    audioBitrateKbps = st.defaultAudioBitrate,
                                                    formatLabel = "${st.defaultAudioFormat.uppercase()} ${st.defaultAudioBitrate}k",
                                                    embedThumbnail = st.embedThumbnail,
                                                    embedMetadata = st.embedMetadata,
                                                    sponsorBlock = st.sponsorBlock,
                                                    useAria2c = st.useAria2c,
                                                    exportToMediaStore = st.autoExportMediaStore,
                                                    customArgs = st.customYtDlpArgs,
                                                    cookiesFilePath = st.cookiesFilePath,
                                                    instagramUserAgent = st.instagramUserAgent,
                                                    expectedTitle = sharedSubject,
                                                ),
                                                sourceApp = platform,
                                            )
                                            Toast.makeText(this@ShareReceiverActivity, "Downloading audio in background...", Toast.LENGTH_SHORT).show()
                                            finish()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.Audiotrack, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Audio (${settings.defaultAudioFormat.uppercase()})")
                                }

                                Button(
                                    onClick = {
                                        lifecycleScope.launch {
                                            val st = app.settings.settings.first()
                                            val maxH = st.defaultVideoQuality.toIntOrNull()
                                            SmartDownloadWorker.enqueue(
                                                context = this@ShareReceiverActivity,
                                                url = extractedUrl,
                                                options = DownloadRequestOptions(
                                                    mode = if (isDirect) DownloadMode.DIRECT else DownloadMode.VIDEO,
                                                    videoMaxHeight = maxH,
                                                    formatLabel = if (isDirect) "DIRECT" else "${maxH?.let { "${it}p" } ?: "Best"} MP4",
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
                                                    expectedTitle = sharedSubject,
                                                ),
                                                sourceApp = platform,
                                            )
                                            Toast.makeText(this@ShareReceiverActivity, "Downloading in background...", Toast.LENGTH_SHORT).show()
                                            finish()
                                        }
                                    },
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        when {
                                            isDirect -> "Download"
                                            UrlUtils.isInstagramUrl(extractedUrl) -> "Reel / Post"
                                            else -> "Video"
                                        }
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val isIg = UrlUtils.isInstagramUrl(extractedUrl)
                                        val open = Intent(this@ShareReceiverActivity, MainActivity::class.java).apply {
                                            action = if (isIg) MainActivity.ACTION_IG_WEBVIEW_EXTRACT else MainActivity.ACTION_FETCH_URL
                                            putExtra(MainActivity.EXTRA_URL, extractedUrl)
                                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                        }
                                        startActivity(open)
                                        finish()
                                    },
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (UrlUtils.isInstagramUrl(extractedUrl)) "Browser Extract" else "Choose Format")
                                }

                                TextButton(
                                    onClick = {
                                        lifecycleScope.launch {
                                            val id = app.repository.insertItem(
                                                VaultItemEntity(
                                                    title = sharedSubject?.takeIf { it.isNotBlank() } ?: "$platform link",
                                                    url = extractedUrl,
                                                    canonicalUrl = extractedUrl.substringBefore('?'),
                                                    domain = UrlUtils.domainOf(extractedUrl),
                                                    platform = platform,
                                                    itemType = ItemType.LINK.name,
                                                    downloadStatus = DownloadStatus.NONE.name,
                                                )
                                            )
                                            app.repository.applyAutoRules(id)
                                            Toast.makeText(this@ShareReceiverActivity, "Saved link to Vault", Toast.LENGTH_SHORT).show()
                                            finish()
                                        }
                                    },
                                ) {
                                    Icon(Icons.Rounded.BookmarkAdd, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Save Link")
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun collectSharedUris(intent: Intent): List<Uri> {
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val u = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(u)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
                } else {
                    intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
                }
            }
            else -> emptyList()
        }
    }

    private suspend fun saveSharedUris(app: ShareVaultApp, uris: List<Uri>, subject: String?) = withContext(Dispatchers.IO) {
        val dir = File(filesDir, "media").apply { mkdirs() }
        var saved = 0
        uris.forEachIndexed { idx, uri ->
            runCatching {
                val mime = contentResolver.getType(uri) ?: "application/octet-stream"
                val type = UrlUtils.itemTypeFromMime(mime)
                val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "bin"
                val base = UrlUtils.sanitizeFileName(subject?.takeIf { it.isNotBlank() } ?: "shared_${System.currentTimeMillis()}_$idx")
                val out = File(dir, "$base.$ext")
                contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(out).use { output -> input.copyTo(output) }
                } ?: return@runCatching
                val id = app.repository.insertItem(
                    VaultItemEntity(
                        title = base,
                        platform = "Shared File",
                        itemType = type.name,
                        mediaLocalPath = out.absolutePath,
                        thumbnailPath = if (type == ItemType.IMAGE) out.absolutePath else null,
                        mimeType = mime,
                        fileSizeBytes = out.length(),
                        downloadStatus = DownloadStatus.COMPLETED.name,
                        downloadProgress = 100,
                        formatLabel = ext.uppercase(),
                    )
                )
                app.repository.applyAutoRules(id)
                saved++
            }
        }
        withContext(Dispatchers.Main) {
            Toast.makeText(
                this@ShareReceiverActivity,
                "Saved $saved file(s) to ShareVault",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }
}
