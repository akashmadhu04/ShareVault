package com.sharevault.app.ui.screens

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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sharevault.app.data.model.FolderEntity
import com.sharevault.app.data.prefs.UserSettings
import com.sharevault.app.engine.DownloadMode
import com.sharevault.app.engine.DownloadRequestOptions
import com.sharevault.app.engine.ExtractedMediaInfo
import com.sharevault.app.engine.UrlUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatPickerSheet(
    info: ExtractedMediaInfo,
    folders: List<FolderEntity>,
    settings: UserSettings,
    onDismiss: () -> Unit,
    onStartDownload: (url: String, options: DownloadRequestOptions) -> Unit,
    onStartPlaylist: (urls: List<Pair<String, String>>, options: DownloadRequestOptions) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var embedThumb by remember { mutableStateOf(settings.embedThumbnail) }
    var embedMeta by remember { mutableStateOf(settings.embedMetadata) }
    var downloadSubs by remember { mutableStateOf(settings.downloadSubtitles) }
    var sponsorBlock by remember { mutableStateOf(settings.sponsorBlock) }
    var exportGallery by remember { mutableStateOf(settings.autoExportMediaStore) }
    var showAllFormats by remember { mutableStateOf(false) }

    val selectedPlaylistIds = remember(info.url) {
        mutableStateListOf<String>().apply {
            addAll(info.playlistEntries.map { it.id })
        }
    }

    fun baseOptions(
        mode: DownloadMode,
        maxH: Int? = null,
        audioFmt: String = settings.defaultAudioFormat,
        audioBitrate: Int = settings.defaultAudioBitrate,
        customSelector: String? = null,
        label: String = "",
    ) = DownloadRequestOptions(
        mode = mode,
        videoMaxHeight = maxH,
        audioFormat = audioFmt,
        audioBitrateKbps = audioBitrate,
        customFormatSelector = customSelector,
        formatLabel = label,
        embedThumbnail = embedThumb,
        embedMetadata = embedMeta,
        downloadSubtitles = downloadSubs,
        subtitleLang = settings.subtitleLang,
        sponsorBlock = sponsorBlock,
        useAria2c = settings.useAria2c,
        exportToMediaStore = exportGallery,
        folderId = selectedFolderId,
        customArgs = settings.customYtDlpArgs,
        cookiesFilePath = settings.cookiesFilePath,
        instagramUserAgent = settings.instagramUserAgent,
        expectedTitle = info.title,
        expectedUploader = info.uploader,
        expectedThumbnailUrl = info.thumbnailUrl,
        expectedDurationMs = info.durationSec * 1000L,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Header preview
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (info.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = info.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 104.dp, height = 64.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                        Spacer(Modifier.width(12.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Text(
                                    text = if (info.isPlaylist) "${info.platform} • PLAYLIST" else info.platform,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            if (info.durationSec > 0) {
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = UrlUtils.formatDuration(info.durationSec * 1000L),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = info.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (info.uploader.isNotBlank()) {
                            Text(
                                text = info.uploader,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }
            }

            if (info.isDirectFile) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                "Direct file detected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                listOf(
                                    info.directMimeType.ifBlank { "Binary file" },
                                    if (info.directFileSizeBytes > 0) UrlUtils.formatBytes(info.directFileSizeBytes) else "",
                                ).filter { it.isNotBlank() }.joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(12.dp))
                            Button(
                                onClick = {
                                    onStartDownload(info.url, baseOptions(DownloadMode.DIRECT, label = "DIRECT"))
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(Icons.Rounded.Download, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Download File Now")
                            }
                        }
                    }
                }
            } else if (info.isPlaylist) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.PlaylistPlay, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "${selectedPlaylistIds.size} / ${info.playlistEntries.size} selected",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        Row {
                            TextButton(onClick = {
                                selectedPlaylistIds.clear()
                                selectedPlaylistIds.addAll(info.playlistEntries.map { it.id })
                            }) { Text("All") }
                            TextButton(onClick = { selectedPlaylistIds.clear() }) { Text("None") }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                val chosen = info.playlistEntries
                                    .filter { it.id in selectedPlaylistIds }
                                    .map { it.url to it.title }
                                if (chosen.isNotEmpty()) {
                                    onStartPlaylist(chosen, baseOptions(DownloadMode.AUDIO, audioFmt = "mp3", audioBitrate = 192, label = "MP3 192k"))
                                    onDismiss()
                                }
                            },
                            enabled = selectedPlaylistIds.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.Audiotrack, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("All as MP3")
                        }
                        OutlinedButton(
                            onClick = {
                                val chosen = info.playlistEntries
                                    .filter { it.id in selectedPlaylistIds }
                                    .map { it.url to it.title }
                                if (chosen.isNotEmpty()) {
                                    val h = settings.defaultVideoQuality.toIntOrNull()
                                    onStartPlaylist(chosen, baseOptions(DownloadMode.VIDEO, maxH = h, label = "${h?.let { "${it}p" } ?: "Best"} MP4"))
                                    onDismiss()
                                }
                            },
                            enabled = selectedPlaylistIds.isNotEmpty(),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("All as Video")
                        }
                    }
                }

                items(info.playlistEntries, key = { it.id }) { entry ->
                    val checked = entry.id in selectedPlaylistIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (checked) selectedPlaylistIds.remove(entry.id)
                                else selectedPlaylistIds.add(entry.id)
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { isChecked ->
                                if (isChecked) {
                                    if (entry.id !in selectedPlaylistIds) selectedPlaylistIds.add(entry.id)
                                } else {
                                    selectedPlaylistIds.remove(entry.id)
                                }
                            },
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                entry.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOf(
                                entry.uploader,
                                if (entry.durationSec > 0) UrlUtils.formatDuration(entry.durationSec * 1000L) else "",
                            ).filter { it.isNotBlank() }.joinToString(" • ")
                            if (sub.isNotBlank()) {
                                Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            } else {
                // YMusic-style Audio Quick Presets
                item {
                    Text(
                        "Audio (YMusic Quick Save)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            Triple("MP3 320k", "mp3", 320),
                            Triple("MP3 192k", "mp3", 192),
                            Triple("MP3 128k", "mp3", 128),
                            Triple("M4A Best", "m4a", 256),
                            Triple("Opus", "opus", 160),
                            Triple("FLAC", "flac", 0),
                        ).forEach { (label, fmt, br) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.clickable {
                                    onStartDownload(
                                        info.url,
                                        baseOptions(
                                            mode = DownloadMode.AUDIO,
                                            audioFmt = fmt,
                                            audioBitrate = br.coerceAtLeast(128),
                                            label = label,
                                        ),
                                    )
                                    onDismiss()
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Audiotrack, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(5.dp))
                                    Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Seal-style Video Quality Presets
                item {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Video (FFmpeg Auto-Merge)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        listOf(
                            "Best" to null,
                            "2160p 4K" to 2160,
                            "1080p HD" to 1080,
                            "720p" to 720,
                            "480p" to 480,
                            "360p" to 360,
                        ).forEach { (label, height) ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                                modifier = Modifier.clickable {
                                    onStartDownload(
                                        info.url,
                                        baseOptions(
                                            mode = DownloadMode.VIDEO,
                                            maxH = height,
                                            label = "$label MP4",
                                        ),
                                    )
                                    onDismiss()
                                },
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.VideoLibrary, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                    Spacer(Modifier.width(5.dp))
                                    Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }

                // Expandable exact extracted format IDs
                if (info.formats.isNotEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showAllFormats = !showAllFormats },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "All Extracted Formats (${info.formats.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Icon(
                                    if (showAllFormats) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                )
                            }
                        }
                    }

                    if (showAllFormats) {
                        items(info.formats.take(30), key = { "${it.formatId}_${it.ext}" }) { fmt ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                                    .clickable {
                                        onStartDownload(
                                            info.url,
                                            baseOptions(
                                                mode = if (fmt.isAudioOnly) DownloadMode.AUDIO else DownloadMode.CUSTOM,
                                                customSelector = fmt.formatId,
                                                audioFmt = if (fmt.ext in listOf("mp3", "m4a", "opus")) fmt.ext else "m4a",
                                                label = fmt.label,
                                            ),
                                        )
                                        onDismiss()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        fmt.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val meta = listOf(
                                        "id:${fmt.formatId}",
                                        fmt.vcodec,
                                        fmt.acodec,
                                    ).filter { it.isNotBlank() }.joinToString(" • ")
                                    Text(
                                        meta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (fmt.filesizeBytes > 0) {
                                    Text(
                                        UrlUtils.formatBytes(fmt.filesizeBytes),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Options & folder assignment
            item {
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    "Save To Folder",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedFolderId == null,
                        onClick = { selectedFolderId = null },
                        label = { Text("Auto-Rule") },
                        leadingIcon = if (selectedFolderId == null) {
                            { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null,
                    )
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = folder.id },
                            label = { Text(folder.name) },
                        )
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    CompactToggleRow("Embed thumbnail & artwork", embedThumb) { embedThumb = it }
                    CompactToggleRow("Embed title / artist metadata", embedMeta) { embedMeta = it }
                    CompactToggleRow("Also save to Gallery / Music / Downloads", exportGallery) { exportGallery = it }
                    if (!info.isDirectFile) {
                        CompactToggleRow("Include subtitles (${settings.subtitleLang})", downloadSubs) { downloadSubs = it }
                        CompactToggleRow("SponsorBlock (skip sponsors/intros)", sponsorBlock) { sponsorBlock = it }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
