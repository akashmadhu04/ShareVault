package com.sharevault.app.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.sharevault.app.data.model.AutoRuleEntity
import com.sharevault.app.data.model.FolderEntity
import com.sharevault.app.data.model.ItemTagCrossRef
import com.sharevault.app.data.model.TagEntity
import com.sharevault.app.data.model.VaultItemEntity
import com.sharevault.app.data.model.VaultItemWithRelations
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {
    @Transaction
    @Query("SELECT * FROM vault_items WHERE isTrashed = 0 ORDER BY isPinned DESC, createdAt DESC")
    fun observeAllItems(): Flow<List<VaultItemWithRelations>>

    @Transaction
    @Query("SELECT * FROM vault_items WHERE isTrashed = 0 AND downloadStatus IN ('QUEUED','FETCHING','DOWNLOADING','MERGING') ORDER BY createdAt DESC")
    fun observeActiveDownloads(): Flow<List<VaultItemWithRelations>>

    @Transaction
    @Query("SELECT * FROM vault_items WHERE isTrashed = 0 AND downloadStatus = 'COMPLETED' AND itemType IN ('AUDIO','VIDEO') AND mediaLocalPath IS NOT NULL ORDER BY createdAt DESC")
    fun observePlayableMedia(): Flow<List<VaultItemWithRelations>>

    @Query("SELECT * FROM vault_items WHERE id = :id LIMIT 1")
    suspend fun getItemById(id: Long): VaultItemEntity?

    @Query("SELECT * FROM vault_items WHERE isTrashed = 0 ORDER BY createdAt DESC")
    suspend fun getAllItemsOnce(): List<VaultItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: VaultItemEntity): Long

    @Update
    suspend fun updateItem(item: VaultItemEntity)

    @Delete
    suspend fun deleteItem(item: VaultItemEntity)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteItemById(id: Long)

    @Query(
        """
        UPDATE vault_items 
        SET downloadStatus = :status, downloadProgress = :progress, 
            downloadSpeed = :speed, downloadEta = :eta, downloadError = :error,
            updatedAt = :updatedAt
        WHERE id = :id
        """
    )
    suspend fun updateProgress(
        id: Long,
        status: String,
        progress: Int,
        speed: String = "",
        eta: String = "",
        error: String? = null,
        updatedAt: Long = System.currentTimeMillis(),
    )

    @Query("UPDATE vault_items SET savedToMediaStoreUri = :uri WHERE id = :id")
    suspend fun updateMediaStoreUri(id: Long, uri: String)

    @Query("UPDATE vault_items SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE vault_items SET isArchived = :archived WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean)

    @Query("UPDATE vault_items SET folderId = :folderId WHERE id = :id")
    suspend fun setFolder(id: Long, folderId: Long?)

    @Query("UPDATE vault_items SET lastOpenedAt = :ts, openCount = openCount + 1 WHERE id = :id")
    suspend fun markOpened(id: Long, ts: Long = System.currentTimeMillis())

    // Folders
    @Query("SELECT * FROM folders ORDER BY sortOrder ASC, name ASC")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY sortOrder ASC, name ASC")
    suspend fun getFoldersOnce(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getFolderByName(name: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Delete
    suspend fun deleteFolder(folder: FolderEntity)

    // Tags
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    suspend fun getTagsOnce(): List<TagEntity>

    @Query("SELECT * FROM tags WHERE LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getTagByName(name: String): TagEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTag(tag: TagEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertItemTag(ref: ItemTagCrossRef)

    @Query("DELETE FROM item_tag_cross_ref WHERE itemId = :itemId AND tagId = :tagId")
    suspend fun removeItemTag(itemId: Long, tagId: Long)

    // Auto-rules
    @Query("SELECT * FROM auto_rules ORDER BY priority DESC, id ASC")
    fun observeAutoRules(): Flow<List<AutoRuleEntity>>

    @Query("SELECT * FROM auto_rules WHERE isEnabled = 1 ORDER BY priority DESC, id ASC")
    suspend fun getEnabledAutoRules(): List<AutoRuleEntity>

    @Query("SELECT * FROM auto_rules ORDER BY priority DESC, id ASC")
    suspend fun getAllAutoRulesOnce(): List<AutoRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAutoRule(rule: AutoRuleEntity): Long

    @Update
    suspend fun updateAutoRule(rule: AutoRuleEntity)

    @Delete
    suspend fun deleteAutoRule(rule: AutoRuleEntity)
}
