package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        CachedTopicSummaryEntity::class,
        CachedTopicDetailEntity::class,
        CachedReplyEntity::class,
        BrowseHistoryEntity::class,
        FavoriteNodeEntity::class,
        FavoriteTopicEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun topicCacheDao(): TopicCacheDao
    abstract fun historyDao(): HistoryDao
    abstract fun favoriteNodeDao(): FavoriteNodeDao
    abstract fun favoriteTopicDao(): FavoriteTopicDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Only rebuild cache tables; preserve browse_history, favorite_nodes, favorite_topics intact.
                db.execSQL("DROP TABLE IF EXISTS `cached_topic_details`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_topic_details` (
                        `topicKey` TEXT NOT NULL,
                        `topicId` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `nodeName` TEXT NOT NULL,
                        `nodeTitle` TEXT NOT NULL,
                        `createdText` TEXT NOT NULL,
                        `clicksText` TEXT NOT NULL,
                        `contentHtml` TEXT NOT NULL,
                        `contentPlain` TEXT NOT NULL,
                        `contentImagesJson` TEXT NOT NULL,
                        `totalPages` INTEGER NOT NULL,
                        `likesCount` INTEGER NOT NULL,
                        `cachedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`topicKey`)
                    )
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE IF EXISTS `cached_replies`")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_replies` (
                        `replyId` INTEGER NOT NULL,
                        `topicKey` TEXT NOT NULL,
                        `topicId` INTEGER NOT NULL,
                        `floor` INTEGER NOT NULL,
                        `author` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `contentHtml` TEXT NOT NULL,
                        `contentPlain` TEXT NOT NULL,
                        `imagesJson` TEXT NOT NULL,
                        `timeText` TEXT NOT NULL,
                        `likesCount` INTEGER NOT NULL,
                        `isLiked` INTEGER NOT NULL,
                        `isOp` INTEGER NOT NULL,
                        `mentionedUsersJson` TEXT NOT NULL,
                        PRIMARY KEY(`topicKey`, `replyId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_cached_replies_topicKey` ON `cached_replies` (`topicKey`)")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "byr_reader_cache.db"
                )
                    .addMigrations(MIGRATION_4_5)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
