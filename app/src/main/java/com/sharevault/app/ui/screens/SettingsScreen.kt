package com.sharevault.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Rule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sharevault.app.data.model.AutoRuleEntity
import com.sharevault.app.data.model.FolderEntity
import com.sharevault.app.data.model.RuleMatchField
import com.sharevault.app.data.model.StorageStats
import com.sharevault.app.data.model.ThemeMode
import com.sharevault.app.data.prefs.UserSettings
import com.sharevault.app.engine.EngineStatus
import com.sharevault.app.engine.UrlUtils

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    hasInstagramSession: Boolean,
    engineStatus: EngineStatus,
    storageStats: StorageStats,
    folders: List<FolderEntity>,
    autoRules: List<AutoRuleEntity>,
    isUpdatingYtDlp: Boolean,
    ytDlpUpdateMessage: String?,
    onUpdateSettings: ((UserSettings) -> UserSettings) -> Unit,
    onUpdateYtDlp: (String) -> Unit,
    onImportCookies: () -> Unit,
    onInstagramLogin: () -> Unit,
    onClearCookies: () -> Unit,
    onAddFolder: (String) -> Unit,
    onDeleteFolder: (FolderEntity) -> Unit,
    onAddRule: (AutoRuleEntity) -> Unit,
    onToggleRule: (AutoRuleEntity) -> Unit,
    onDeleteRule: (AutoRuleEntity) -> Unit,
    onClearCache: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
) {
    var showAddFolder by remember { mutableStateOf(false) }
    var showAddRule by remember { mutableStateOf(false) }
    var customArgsDraft by remember(settings.customYtDlpArgs) { mutableStateOf(settings.customYtDlpArgs) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text("ShareVault v3.0.3 • yt-dlp 2026.12.12 + WebView", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Engine Card (yt-dlp, FFmpeg, aria2c)
        item {
            SectionCard(title = "Download Engine (yt-dlp + FFmpeg)", icon = Icons.Rounded.SystemUpdate) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill("yt-dlp", engineStatus.ytDlpReady)
                    StatusPill("FFmpeg", engineStatus.ffmpegReady)
                    StatusPill("aria2c", engineStatus.aria2cReady)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Version: ${engineStatus.ytDlpVersion.ifBlank { settings.ytDlpVersion.ifBlank { "Bundled" } }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                engineStatus.initError?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.ytDlpChannel == "stable",
                        onClick = { onUpdateSettings { it.copy(ytDlpChannel = "stable") } },
                        label = { Text("Stable") },
                    )
                    FilterChip(
                        selected = settings.ytDlpChannel == "nightly",
                        onClick = { onUpdateSettings { it.copy(ytDlpChannel = "nightly") } },
                        label = { Text("Nightly") },
                    )
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { onUpdateYtDlp(settings.ytDlpChannel) },
                        enabled = !isUpdatingYtDlp,
                    ) {
                        if (isUpdatingYtDlp) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            Spacer(Modifier.width(6.dp))
                        }
                        Text("Update yt-dlp")
                    }
                }
                ytDlpUpdateMessage?.let {
                    Spacer(Modifier.height(4.dp))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Format Defaults
        item {
            SectionCard(title = "Default Formats & Extras") {
                Text("Default Video Quality", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("best" to "Best", "1080" to "1080p", "720" to "720p", "480" to "480p", "360" to "360p").forEach { (v, l) ->
                        FilterChip(
                            selected = settings.defaultVideoQuality == v,
                            onClick = { onUpdateSettings { it.copy(defaultVideoQuality = v) } },
                            label = { Text(l) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Default Audio Format", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("mp3", "m4a", "opus", "flac").forEach { fmt ->
                        FilterChip(
                            selected = settings.defaultAudioFormat == fmt,
                            onClick = { onUpdateSettings { it.copy(defaultAudioFormat = fmt) } },
                            label = { Text(fmt.uppercase()) },
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("Audio Bitrate", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(320, 256, 192, 128).forEach { br ->
                        FilterChip(
                            selected = settings.defaultAudioBitrate == br,
                            onClick = { onUpdateSettings { it.copy(defaultAudioBitrate = br) } },
                            label = { Text("${br} kbps") },
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SettingSwitch("Embed thumbnail & album art", settings.embedThumbnail) { v -> onUpdateSettings { it.copy(embedThumbnail = v) } }
                SettingSwitch("Embed title & artist metadata", settings.embedMetadata) { v -> onUpdateSettings { it.copy(embedMetadata = v) } }
                SettingSwitch("Auto-save to Gallery / Music / Downloads", settings.autoExportMediaStore) { v -> onUpdateSettings { it.copy(autoExportMediaStore = v) } }
                SettingSwitch("Download subtitles (${settings.subtitleLang})", settings.downloadSubtitles) { v -> onUpdateSettings { it.copy(downloadSubtitles = v) } }
                SettingSwitch("SponsorBlock (skip sponsors)", settings.sponsorBlock) { v -> onUpdateSettings { it.copy(sponsorBlock = v) } }
                SettingSwitch("Use aria2c multi-connection accelerator", settings.useAria2c) { v -> onUpdateSettings { it.copy(useAria2c = v) } }
            }
        }

        // Cookies & Power User CLI Args
        item {
            SectionCard(title = "Cookies & Custom yt-dlp Flags", icon = Icons.Rounded.Cookie) {
                Text(
                    when {
                        hasInstagramSession -> "✓ Active Instagram login session saved locally (enables Stories, private posts & bypasses anonymous limits)."
                        settings.cookiesFilePath.isNotBlank() -> "⚠ Saved cookies file has no active Instagram sessionid. Tap \"Sign in to Instagram\" to log in again."
                        else -> "Sign in to Instagram once inside ShareVault to download Stories, private posts, and bypass rate limits on Reels & Carousels."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (!hasInstagramSession && settings.cookiesFilePath.isNotBlank()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onInstagramLogin) {
                        Text(if (hasInstagramSession) "Re-login Instagram" else "Sign in to Instagram")
                    }
                    OutlinedButton(onClick = onImportCookies) { Text("Import cookies.txt") }
                    if (hasInstagramSession || settings.cookiesFilePath.isNotBlank()) {
                        TextButton(onClick = onClearCookies) { Text("Clear", color = MaterialTheme.colorScheme.error) }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = customArgsDraft,
                    onValueChange = { customArgsDraft = it },
                    label = { Text("Extra yt-dlp args (e.g. --geo-bypass)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = { onUpdateSettings { it.copy(customYtDlpArgs = customArgsDraft.trim()) } },
                    modifier = Modifier.align(Alignment.End),
                ) { Text("Save Flags") }
            }
        }

        // Folders
        item {
            SectionCard(title = "Vault Folders (${folders.size})", icon = Icons.Rounded.Folder) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    folders.forEach { f ->
                        FilterChip(
                            selected = false,
                            onClick = { },
                            label = { Text(f.name) },
                            trailingIcon = {
                                Icon(
                                    Icons.Rounded.Close,
                                    "Remove",
                                    modifier = Modifier.size(15.dp).clickable { onDeleteFolder(f) },
                                )
                            },
                        )
                    }
                    OutlinedButton(onClick = { showAddFolder = true }) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New")
                    }
                }
            }
        }

        // Auto-Rules
        item {
            SectionCard(title = "Auto-Rules (${autoRules.size})", icon = Icons.Rounded.Rule) {
                autoRules.forEach { rule ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(rule.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${rule.matchField} contains \"${rule.matchValue}\" → ${rule.actionFolderName ?: "Tag only"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = rule.isEnabled, onCheckedChange = { onToggleRule(rule) })
                        IconButton(onClick = { onDeleteRule(rule) }) {
                            Icon(Icons.Rounded.Delete, "Delete", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                TextButton(onClick = { showAddRule = true }) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Auto-Rule")
                }
            }
        }

        // Security & Backup
        item {
            SectionCard(title = "Security & Backup", icon = Icons.Rounded.Security) {
                SettingSwitch("Biometric / Device Lock", settings.biometricLock) { v -> onUpdateSettings { it.copy(biometricLock = v) } }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onExportBackup, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Upload, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(onClick = onImportBackup, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON")
                    }
                }
            }
        }

        // Storage & Theme
        item {
            SectionCard(title = "Storage & Appearance", icon = Icons.Rounded.Storage) {
                Text(
                    "${storageStats.offlineCount} offline files • ${UrlUtils.formatBytes(storageStats.totalMediaBytes)} total",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Audio: ${UrlUtils.formatBytes(storageStats.audioBytes)} • Video: ${UrlUtils.formatBytes(storageStats.videoBytes)} • Cache: ${UrlUtils.formatBytes(storageStats.cacheBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                OutlinedButton(onClick = onClearCache) { Text("Clear Temp Cache") }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Theme", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            label = { Text(mode.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                SettingSwitch("Material You dynamic colors (Android 12+)", settings.dynamicColor) { v -> onUpdateSettings { it.copy(dynamicColor = v) } }
            }
        }
    }

    if (showAddFolder) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddFolder = false },
            title = { Text("New Folder") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Folder name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { if (name.isNotBlank()) onAddFolder(name.trim()); showAddFolder = false }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddFolder = false }) { Text("Cancel") } },
        )
    }

    if (showAddRule) {
        var name by remember { mutableStateOf("") }
        var value by remember { mutableStateOf("") }
        var folder by remember { mutableStateOf("") }
        var tags by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRule = false },
            title = { Text("New Auto-Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Rule name") }, singleLine = true)
                    OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Platform contains (e.g. Reddit)") }, singleLine = true)
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Target folder name") }, singleLine = true)
                    OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("Tags (comma separated)") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (name.isNotBlank() && value.isNotBlank()) {
                        onAddRule(
                            AutoRuleEntity(
                                name = name.trim(),
                                matchField = RuleMatchField.PLATFORM.name,
                                matchValue = value.trim(),
                                actionFolderName = folder.trim().ifBlank { null },
                                actionTagsCsv = tags.trim(),
                            )
                        )
                    }
                    showAddRule = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddRule = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun StatusPill(label: String, ready: Boolean) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = if (ready) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Text(
            if (ready) "✓ $label" else "… $label",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}
