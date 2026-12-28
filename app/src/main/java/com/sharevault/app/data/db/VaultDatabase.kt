package com.sharevault.app.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.sharevault.app.data.model.AutoRuleEntity
import com.sharevault.app.data.model.FolderEntity
import com.sharevault.app.data.model.ItemTagCrossRef
import com.sharevault.app.data.model.RuleMatchField
import com.sharevault.app.data.model.RuleMatchOperator
import com.sharevault.app.data.model.TagEntity
import com.sharevault.app.data.model.VaultItemEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        VaultItemEntity::class,
        FolderEntity::class,
        TagEntity::class,
        ItemTagCrossRef::class,
        AutoRuleEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class VaultDatabase : RoomDatabase() {
    abstract fun vaultDao(): VaultDao

    companion object {
        @Volatile
        private var INSTANCE: VaultDatabase? = null

        fun getInstance(context: Context): VaultDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: build(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun build(context: Context): VaultDatabase {
            return Room.databaseBuilder(
                context,
                VaultDatabase::class.java,
                "sharevault.db",
            )
                .fallbackToDestructiveMigration()
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaults(getInstance(context).vaultDao())
                        }
                    }
                })
                .build()
        }

        private suspend fun seedDefaults(dao: VaultDao) {
            if (dao.getFoldersOnce().isNotEmpty()) return
            val defaultFolders = listOf(
                FolderEntity(name = "Music", iconName = "music_note", colorHex = 0xFF00E5B8, sortOrder = 0),
                FolderEntity(name = "Videos", iconName = "movie", colorHex = 0xFF7C6BFF, sortOrder = 1),
                FolderEntity(name = "Reels & Shorts", iconName = "bolt", colorHex = 0xFFFF6B9D, sortOrder = 2),
                FolderEntity(name = "Images", iconName = "image", colorHex = 0xFFFFB84D, sortOrder = 3),
                FolderEntity(name = "Documents", iconName = "description", colorHex = 0xFF4DA6FF, sortOrder = 4),
                FolderEntity(name = "Links", iconName = "link", colorHex = 0xFF94A3B8, sortOrder = 5),
            )
            defaultFolders.forEach { dao.insertFolder(it) }

            val defaultRules = listOf(
                AutoRuleEntity(
                    name = "Audio tracks to Music",
                    priority = 10,
                    matchField = RuleMatchField.ITEM_TYPE.name,
                    matchOperator = RuleMatchOperator.EQUALS.name,
                    matchValue = "AUDIO",
                    actionFolderName = "Music",
                    actionTagsCsv = "audio,music",
                ),
                AutoRuleEntity(
                    name = "Instagram / TikTok Reels",
                    priority = 8,
                    matchField = RuleMatchField.PLATFORM.name,
                    matchOperator = RuleMatchOperator.CONTAINS.name,
                    matchValue = "Instagram",
                    actionFolderName = "Reels & Shorts",
                    actionTagsCsv = "reel,social",
                ),
                AutoRuleEntity(
                    name = "TikTok Videos",
                    priority = 8,
                    matchField = RuleMatchField.PLATFORM.name,
                    matchOperator = RuleMatchOperator.CONTAINS.name,
                    matchValue = "TikTok",
                    actionFolderName = "Reels & Shorts",
                    actionTagsCsv = "tiktok,social",
                ),
                AutoRuleEntity(
                    name = "YouTube Videos",
                    priority = 5,
                    matchField = RuleMatchField.PLATFORM.name,
                    matchOperator = RuleMatchOperator.CONTAINS.name,
                    matchValue = "YouTube",
                    actionFolderName = "Videos",
                    actionTagsCsv = "youtube",
                ),
            )
            defaultRules.forEach { dao.insertAutoRule(it) }
        }
    }
}
