package com.sharevault.app.ui.screens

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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Audiotrack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sharevault.app.data.model.DownloadStatus
import com.sharevault.app.data.model.FolderEntity
import com.sharevault.app.data.model.ItemType
import com.sharevault.app.data.model.SortOrder
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.data.model.VaultItemWithRelations
import com.sharevault.app.data.model.ViewMode
import com.sharevault.app.engine.UrlUtils

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    items: List<VaultItemWithRelations>,
    folders: List<FolderEntity>,
    onPlayAudio: (VaultItemEntity) -> Unit,
    onPlayVideo: (VaultItemEntity) -> Unit,
    onOpenFile: (VaultItemEntity) -> Unit,
    onShare: (VaultItemEntity) -> Unit,
    onExportGallery: (VaultItemEntity) -> Unit,
    onToggleFavorite: (VaultItemEntity) -> Unit,
    onToggleArchive: (VaultItemEntity) -> Unit,
    onMoveFolder: (VaultItemEntity, Long?) -> Unit,
    onRetry: (VaultItemEntity) -> Unit,
    onDelete: (VaultItemEntity) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("All") }
    var selectedFolderId by remember { mutableStateOf<Long?>(null) }
    var viewMode by remember { mutableStateOf(ViewMode.LIST) }
    var sortOrder by remember { mutableStateOf(SortOrder.NEWEST) }
    var activeItem by remember { mutableStateOf<VaultItemWithRelations?>(null) }

    val filters = listOf("All", "Audio", "Video", "Images", "Files", "Links", "Favorites", "Archived")

    val filtered = remember(items, query, selectedFilter, selectedFolderId, sortOrder) {
        val q = query.trim().lowercase()
        val list = items.filter { entry ->
            val it = entry.item
            val matchesArchive = if (selectedFilter == "Archived") it.isArchived else !it.isArchived
            val matchesFilter = when (selectedFilter) {
                "All", "Archived" -> true
                "Audio" -> it.typeEnum == ItemType.AUDIO
                "Video" -> it.typeEnum == ItemType.VIDEO
                "Images" -> it.typeEnum == ItemType.IMAGE
                "Files" -> it.typeEnum == ItemType.PDF || it.typeEnum == ItemType.FILE
                "Links" -> it.typeEnum == ItemType.LINK || it.statusEnum == DownloadStatus.NONE
                "Favorites" -> it.isFavorite
                else -> true
            }
            val matchesFolder = selectedFolderId == null || it.folderId == selectedFolderId
            val matchesQuery = q.isEmpty() ||
                it.title.lowercase().contains(q) ||
                it.platform.orEmpty().lowercase().contains(q) ||
                it.uploader.orEmpty().lowercase().contains(q) ||
                it.url.orEmpty().lowercase().contains(q) ||
                entry.tags.any { tag -> tag.name.lowercase().contains(q) }
            matchesArchive && matchesFilter && matchesFolder && matchesQuery
        }
        when (sortOrder) {
            SortOrder.NEWEST -> list.sortedByDescending { it.item.createdAt }
            SortOrder.OLDEST -> list.sortedBy { it.item.createdAt }
            SortOrder.TITLE -> list.sortedBy { it.item.title.lowercase() }
            SortOrder.SIZE -> list.sortedByDescending { it.item.fileSizeBytes }
            SortOrder.DURATION -> list.sortedByDescending { it.item.durationMs }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Header + Search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Vault Library", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${filtered.size} items saved offline & bookmarked",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row {
                IconButton(onClick = {
                    sortOrder = SortOrder.entries[(sortOrder.ordinal + 1) % SortOrder.entries.size]
                }) {
                    Text(
                        sortOrder.name.take(3),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = {
                    viewMode = if (viewMode == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST
                }) {
                    Icon(
                        if (viewMode == ViewMode.LIST) Icons.Rounded.GridView else Icons.Rounded.ViewList,
                        contentDescription = "Toggle view",
                    )
                }
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search title, channel, platform, tags...") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Rounded.Close, "Clear") }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(filters) { f ->
                FilterChip(
                    selected = selectedFilter == f,
                    onClick = { selectedFilter = f },
                    label = { Text(f) },
                )
            }
        }

        if (folders.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                item {
                    FilterChip(
                        selected = selectedFolderId == null,
                        onClick = { selectedFolderId = null },
                        label = { Text("All Folders") },
                    )
                }
                items(folders, key = { it.id }) { folder ->
                    FilterChip(
                        selected = selectedFolderId == folder.id,
                        onClick = {
                            selectedFolderId = if (selectedFolderId == folder.id) null else folder.id
                        },
                        label = { Text(folder.name) },
                        leadingIcon = { Icon(Icons.Rounded.Folder, null, modifier = Modifier.size(15.dp)) },
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text("No saved items yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Share any link to ShareVault or paste one in Download",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else if (viewMode == ViewMode.LIST) {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.item.id }) { entry ->
                    VaultListCard(
                        entry = entry,
                        onClick = {
                            val it = entry.item
                            when {
                                it.statusEnum == DownloadStatus.COMPLETED && it.typeEnum == ItemType.AUDIO -> onPlayAudio(it)
                                it.statusEnum == DownloadStatus.COMPLETED && it.typeEnum == ItemType.VIDEO -> onPlayVideo(it)
                                else -> onOpenFile(it)
                            }
                        },
                        onFavorite = { onToggleFavorite(entry.item) },
                        onMenu = { activeItem = entry },
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(filtered, key = { it.item.id }) { entry ->
                    VaultGridCard(
                        entry = entry,
                        onClick = {
                            val it = entry.item
                            when {
                                it.statusEnum == DownloadStatus.COMPLETED && it.typeEnum == ItemType.AUDIO -> onPlayAudio(it)
                                it.statusEnum == DownloadStatus.COMPLETED && it.typeEnum == ItemType.VIDEO -> onPlayVideo(it)
                                else -> onOpenFile(it)
                            }
                        },
                        onMenu = { activeItem = entry },
                    )
                }
            }
        }
    }

    activeItem?.let { entry ->
        val it = entry.item
        ModalBottomSheet(onDismissRequest = { activeItem = null }) {
            Column(Modifier.padding(bottom = 28.dp)) {
                Text(
                    it.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                )
                HorizontalDivider()
                if (it.statusEnum == DownloadStatus.COMPLETED && (it.typeEnum == ItemType.AUDIO || it.typeEnum == ItemType.VIDEO)) {
                    ListItem(
                        headlineContent = { Text(if (it.typeEnum == ItemType.VIDEO) "Play Audio in Background (YMusic)" else "Play Audio") },
                        leadingContent = { Icon(Icons.Rounded.Headphones, null) },
                        modifier = Modifier.clickable { activeItem = null; onPlayAudio(it) },
                    )
                }
                if (it.statusEnum == DownloadStatus.COMPLETED && it.typeEnum == ItemType.VIDEO) {
                    ListItem(
                        headlineContent = { Text("Play Video") },
                        leadingContent = { Icon(Icons.Rounded.PlayArrow, null) },
                        modifier = Modifier.clickable { activeItem = null; onPlayVideo(it) },
                    )
                }
                ListItem(
                    headlineContent = { Text("Open / View") },
                    leadingContent = { Icon(Icons.Rounded.OpenInNew, null) },
                    modifier = Modifier.clickable { activeItem = null; onOpenFile(it) },
                )
                ListItem(
                    headlineContent = { Text("Share") },
                    leadingContent = { Icon(Icons.Rounded.Share, null) },
                    modifier = Modifier.clickable { activeItem = null; onShare(it) },
                )
                if (it.statusEnum == DownloadStatus.COMPLETED && !it.mediaLocalPath.isNullOrBlank()) {
                    ListItem(
                        headlineContent = { Text("Save to Gallery / Music / Downloads") },
                        leadingContent = { Icon(Icons.Rounded.SaveAlt, null) },
                        modifier = Modifier.clickable { activeItem = null; onExportGallery(it) },
                    )
                }
                if ((it.statusEnum == DownloadStatus.FAILED || it.statusEnum == DownloadStatus.CANCELLED || it.statusEnum == DownloadStatus.NONE) && !it.url.isNullOrBlank()) {
                    ListItem(
                        headlineContent = { Text("Download / Retry") },
                        leadingContent = { Icon(Icons.Rounded.Refresh, null) },
                        modifier = Modifier.clickable { activeItem = null; onRetry(it) },
                    )
                }
                if (folders.isNotEmpty()) {
                    Text(
                        "Move to Folder",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    ) {
                        folders.forEach { f ->
                            FilterChip(
                                selected = it.folderId == f.id,
                                onClick = {
                                    onMoveFolder(it, f.id)
                                    activeItem = null
                                },
                                label = { Text(f.name) },
                            )
                        }
                    }
                }
                ListItem(
                    headlineContent = { Text(if (it.isArchived) "Unarchive" else "Archive") },
                    leadingContent = { Icon(Icons.Rounded.Archive, null) },
                    modifier = Modifier.clickable { activeItem = null; onToggleArchive(it) },
                )
                ListItem(
                    headlineContent = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                    leadingContent = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                    modifier = Modifier.clickable { activeItem = null; onDelete(it) },
                )
            }
        }
    }
}

@Composable
private fun VaultListCard(
    entry: VaultItemWithRelations,
    onClick: () -> Unit,
    onFavorite: () -> Unit,
    onMenu: () -> Unit,
) {
    val item = entry.item
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 82.dp, height = 60.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val model = item.thumbnailPath ?: item.remoteThumbnailUrl
                if (!model.isNullOrBlank()) {
                    AsyncImage(
                        model = model,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(typeIcon(item.typeEnum), null, tint = MaterialTheme.colorScheme.primary)
                }
                if (item.durationMs > 0) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(4.dp),
                    ) {
                        Text(
                            UrlUtils.formatDuration(item.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                val meta = listOf(
                    item.platform.orEmpty(),
                    item.formatLabel.orEmpty(),
                    if (item.fileSizeBytes > 0) UrlUtils.formatBytes(item.fileSizeBytes) else "",
                ).filter { it.isNotBlank() }.joinToString(" • ")
                Text(
                    meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.folder != null || entry.tags.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        listOfNotNull(
                            entry.folder?.name?.let { "[$it]" },
                            entry.tags.take(2).joinToString(" ") { "#${it.name}" }.takeIf { it.isNotBlank() },
                        ).joinToString(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = onFavorite, modifier = Modifier.size(34.dp)) {
                Icon(
                    if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    "Favorite",
                    tint = if (item.isFavorite) Color(0xFFFF6B9D) else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onMenu, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.MoreVert, "More", modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun VaultGridCard(
    entry: VaultItemWithRelations,
    onClick: () -> Unit,
    onMenu: () -> Unit,
) {
    val item = entry.item
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 10f)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val model = item.thumbnailPath ?: item.remoteThumbnailUrl
                if (!model.isNullOrBlank()) {
                    AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(typeIcon(item.typeEnum), null, modifier = Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
                }
                if (item.durationMs > 0) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(5.dp),
                        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                    ) {
                        Text(
                            UrlUtils.formatDuration(item.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Row(
                modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(item.platform.orEmpty(), if (item.fileSizeBytes > 0) UrlUtils.formatBytes(item.fileSizeBytes) else "")
                            .filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                IconButton(onClick = onMenu, modifier = Modifier.size(30.dp)) {
                    Icon(Icons.Rounded.MoreVert, "More", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun typeIcon(type: ItemType) = when (type) {
    ItemType.AUDIO -> Icons.Rounded.Audiotrack
    ItemType.VIDEO -> Icons.Rounded.VideoLibrary
    ItemType.IMAGE -> Icons.Rounded.Image
    ItemType.PDF, ItemType.FILE -> Icons.Rounded.InsertDriveFile
    ItemType.LINK -> Icons.Rounded.Link
}
