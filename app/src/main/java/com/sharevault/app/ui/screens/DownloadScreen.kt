package com.sharevault.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sharevault.app.data.model.DownloadStatus
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.data.model.VaultItemWithRelations
import com.sharevault.app.engine.DownloadMode
import com.sharevault.app.engine.EngineStatus
import com.sharevault.app.engine.UrlUtils
import com.sharevault.app.ui.theme.SvMint
import com.sharevault.app.ui.theme.SvViolet
import com.sharevault.app.ui.util.FileActions

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DownloadScreen(
    urlText: String,
    onUrlChange: (String) -> Unit,
    clipboardUrl: String?,
    selectedMode: DownloadMode,
    onModeChange: (DownloadMode) -> Unit,
    isFetching: Boolean,
    fetchError: String?,
    engineStatus: EngineStatus,
    activeDownloads: List<VaultItemWithRelations>,
    recentItems: List<VaultItemWithRelations>,
    onFetchFormats: () -> Unit,
    onQuickDownload: (DownloadMode) -> Unit,
    onCancelDownload: (Long) -> Unit,
    onRetryDownload: (VaultItemEntity) -> Unit,
    onOpenItem: (VaultItemEntity) -> Unit,
    onInstagramLogin: () -> Unit,
    onOpenBrowserExtractor: (String) -> Unit,
) {
    val context = LocalContext.current
    val detectedUrl = UrlUtils.extractFirstUrl(urlText)
    val detectedPlatform = detectedUrl?.let { UrlUtils.detectPlatform(it) }
    val isDirect = detectedUrl?.let { UrlUtils.isLikelyDirectFile(it) } == true

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header + Engine Status Pill
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        "ShareVault",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        "Download any link • Seal + YMusic engine",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (engineStatus.ytDlpReady) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (engineStatus.ytDlpReady) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(SvMint)
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(10.dp),
                                strokeWidth = 1.6.dp,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (engineStatus.ytDlpReady) "yt-dlp ready" else "Loading engine",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Clipboard Auto-Detect Pill
        item {
            AnimatedVisibility(visible = !clipboardUrl.isNullOrBlank() && clipboardUrl != detectedUrl) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { clipboardUrl?.let(onUrlChange) },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.ContentPaste,
                            null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Link on clipboard • ${UrlUtils.detectPlatform(clipboardUrl)}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                clipboardUrl.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            "Paste",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
            }
        }

        // Main Hero URL Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    Brush.linearGradient(listOf(SvMint.copy(alpha = 0.35f), SvViolet.copy(alpha = 0.35f))),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    OutlinedTextField(
                        value = urlText,
                        onValueChange = onUrlChange,
                        placeholder = {
                            Text("Paste YouTube, Instagram, TikTok, X, Reddit, SoundCloud, or direct link...")
                        },
                        leadingIcon = { Icon(Icons.Rounded.Link, null, tint = MaterialTheme.colorScheme.primary) },
                        trailingIcon = {
                            if (urlText.isNotEmpty()) {
                                IconButton(onClick = { onUrlChange("") }) {
                                    Icon(Icons.Rounded.Clear, "Clear")
                                }
                            } else {
                                IconButton(onClick = {
                                    FileActions.getClipboardText(context)?.let { raw ->
                                        onUrlChange(UrlUtils.extractFirstUrl(raw) ?: raw)
                                    }
                                }) {
                                    Icon(Icons.Rounded.ContentPaste, "Paste")
                                }
                            }
                        },
                        singleLine = false,
                        maxLines = 3,
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (detectedPlatform != null) {
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (isDirect) MaterialTheme.colorScheme.tertiaryContainer
                                else MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = if (isDirect) "Direct File • $detectedPlatform" else "Detected • $detectedPlatform",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Mode Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            Triple(DownloadMode.VIDEO, "Video", Icons.Rounded.VideoLibrary),
                            Triple(DownloadMode.AUDIO, "Audio", Icons.Rounded.Audiotrack),
                            Triple(DownloadMode.DIRECT, "Direct", Icons.Rounded.InsertDriveFile),
                        ).forEach { (mode, label, icon) ->
                            FilterChip(
                                selected = selectedMode == mode,
                                onClick = { onModeChange(mode) },
                                label = { Text(label) },
                                leadingIcon = { Icon(icon, null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Primary Seal-style Fetch & Choose Format Button
                    Button(
                        onClick = onFetchFormats,
                        enabled = !isFetching && detectedUrl != null,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    ) {
                        if (isFetching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text("Extracting formats...", fontWeight = FontWeight.Bold)
                        } else {
                            Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Fetch & Choose Quality / Format", fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    // YMusic-style One-Tap Quick Download Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onQuickDownload(DownloadMode.AUDIO) },
                            enabled = detectedUrl != null && !isFetching,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Audiotrack, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Quick MP3", fontWeight = FontWeight.SemiBold)
                        }
                        OutlinedButton(
                            onClick = { onQuickDownload(if (isDirect) DownloadMode.DIRECT else DownloadMode.VIDEO) },
                            enabled = detectedUrl != null && !isFetching,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (isDirect) "Quick File" else "Quick Video", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (!fetchError.isNullOrBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.ErrorOutline, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        fetchError,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                                if (fetchError.contains("Instagram", ignoreCase = true) ||
                                    (detectedUrl != null && UrlUtils.isInstagramUrl(detectedUrl))
                                ) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (detectedUrl != null) {
                                            Button(onClick = { onOpenBrowserExtractor(detectedUrl) }) {
                                                Text("Browser Extract")
                                            }
                                        }
                                        OutlinedButton(onClick = onInstagramLogin) {
                                            Text("Sign in")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Downloads Queue
        if (activeDownloads.isNotEmpty()) {
            item {
                Text(
                    "Active Downloads (${activeDownloads.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(activeDownloads, key = { "active_${it.item.id}" }) { entry ->
                DownloadProgressCard(
                    item = entry.item,
                    onCancel = { onCancelDownload(entry.item.id) },
                    onRetry = { onRetryDownload(entry.item) },
                    onOpen = { onOpenItem(entry.item) },
                )
            }
        }

        // Supported Sites Badges
        item {
            Column {
                Text(
                    "Works With 1,000+ Sites & Direct Links",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(
                        "YouTube", "YT Music", "Playlists", "Instagram", "TikTok",
                        "X / Twitter", "Reddit", "SoundCloud", "Facebook", "Vimeo",
                        "Twitch", "Pinterest", "Dailymotion", "Direct MP4/MP3/PDF",
                    ).forEach { site ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Text(
                                site,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        // Recent Downloads / Failed items
        if (recentItems.isNotEmpty()) {
            item {
                Text(
                    "Recent Activity",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(recentItems.take(8), key = { "recent_${it.item.id}" }) { entry ->
                DownloadProgressCard(
                    item = entry.item,
                    onCancel = { onCancelDownload(entry.item.id) },
                    onRetry = { onRetryDownload(entry.item) },
                    onOpen = { onOpenItem(entry.item) },
                )
            }
        }
    }
}

@Composable
private fun DownloadProgressCard(
    item: VaultItemEntity,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onOpen: () -> Unit,
) {
    val status = item.statusEnum
    val isActive = status in listOf(
        DownloadStatus.QUEUED,
        DownloadStatus.FETCHING,
        DownloadStatus.DOWNLOADING,
        DownloadStatus.MERGING,
    )

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = status == DownloadStatus.COMPLETED) { onOpen() },
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    val thumbModel = item.thumbnailPath ?: item.remoteThumbnailUrl
                    if (!thumbModel.isNullOrBlank()) {
                        AsyncImage(
                            model = thumbModel,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            when (item.typeEnum) {
                                com.sharevault.app.data.model.ItemType.AUDIO -> Icons.Rounded.Audiotrack
                                com.sharevault.app.data.model.ItemType.VIDEO -> Icons.Rounded.VideoLibrary
                                else -> Icons.Rounded.Download
                            },
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = when (status) {
                        DownloadStatus.QUEUED -> "Queued • ${item.platform}"
                        DownloadStatus.FETCHING -> "Extracting stream info..."
                        DownloadStatus.DOWNLOADING -> listOf(
                            "${item.downloadProgress}%",
                            item.downloadSpeed,
                            if (item.downloadEta.isNotBlank()) "ETA ${item.downloadEta}" else "",
                        ).filter { it.isNotBlank() }.joinToString(" • ")
                        DownloadStatus.MERGING -> "Processing with FFmpeg..."
                        DownloadStatus.COMPLETED -> listOf(
                            item.formatLabel.orEmpty(),
                            UrlUtils.formatBytes(item.fileSizeBytes),
                            item.platform.orEmpty(),
                        ).filter { it.isNotBlank() }.joinToString(" • ")
                        DownloadStatus.FAILED -> item.downloadError ?: "Download failed"
                        DownloadStatus.CANCELLED -> "Cancelled"
                        DownloadStatus.NONE -> "Saved link"
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status == DownloadStatus.FAILED) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                when {
                    isActive -> IconButton(onClick = onCancel) {
                        Icon(Icons.Rounded.Cancel, "Cancel", tint = MaterialTheme.colorScheme.error)
                    }
                    status == DownloadStatus.FAILED || status == DownloadStatus.CANCELLED -> IconButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, "Retry", tint = MaterialTheme.colorScheme.primary)
                    }
                    status == DownloadStatus.COMPLETED -> Icon(
                        Icons.Rounded.CheckCircle,
                        "Done",
                        tint = SvMint,
                        modifier = Modifier.padding(end = 8.dp).size(22.dp),
                    )
                }
            }

            if (isActive) {
                Spacer(Modifier.height(8.dp))
                if (item.downloadProgress > 0 && status == DownloadStatus.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { item.downloadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp)),
                    )
                }
            }
        }
    }
}
