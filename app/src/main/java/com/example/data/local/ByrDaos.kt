package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TopicCacheDao {
    @Query("SELECT * FROM cached_topic_summaries WHERE tabKey = :tabKey ORDER BY orderIndex ASC")
    fun observeTabTopics(tabKey: String): Flow<List<CachedTopicSummaryEntity>>

    @Query("SELECT * FROM cached_topic_summaries WHERE tabKey = :tabKey ORDER BY orderIndex ASC")
    suspend fun getTabTopics(tabKey: String): List<CachedTopicSummaryEntity>

    @Query("DELETE FROM cached_topic_summaries WHERE tabKey = :tabKey")
    suspend fun clearTab(tabKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTabTopics(items: List<CachedTopicSummaryEntity>)

    @Transaction
    suspend fun replaceTabTopics(tabKey: String, items: List<CachedTopicSummaryEntity>) {
        clearTab(tabKey)
        insertTabTopics(items)
    }

    @Query("SELECT * FROM cached_topic_details WHERE topicKey = :topicKey")
    suspend fun getTopicDetail(topicKey: String): CachedTopicDetailEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTopicDetail(detail: CachedTopicDetailEntity)

    @Query("SELECT * FROM cached_replies WHERE topicKey = :topicKey ORDER BY floor ASC")
    suspend fun getRepliesForTopic(topicKey: String): List<CachedReplyEntity>

    @Query("DELETE FROM cached_replies WHERE topicKey = :topicKey")
    suspend fun clearRepliesForTopic(topicKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReplies(replies: List<CachedReplyEntity>)

    @Transaction
    suspend fun saveTopicWithReplies(detail: CachedTopicDetailEntity, replies: List<CachedReplyEntity>) {
        insertTopicDetail(detail)
        clearRepliesForTopic(detail.topicKey)
        insertReplies(replies)
    }

    @Query("SELECT COUNT(*) FROM cached_topic_details")
    fun observeCachedTopicCount(): Flow<Int>

    @Query("DELETE FROM cached_topic_details")
    suspend fun clearAllTopicDetails()

    @Query("DELETE FROM cached_replies")
    suspend fun clearAllReplies()

    @Query("DELETE FROM cached_topic_summaries")
    suspend fun clearAllSummaries()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM browse_history ORDER BY visitedAt DESC LIMIT 200")
    fun observeBrowseHistory(): Flow<List<BrowseHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(item: BrowseHistoryEntity)

    @Query("DELETE FROM browse_history WHERE topicKey = :topicKey")
    suspend fun deleteHistoryItem(topicKey: String)

    @Query("DELETE FROM browse_history")
    suspend fun clearBrowseHistory()
}

@Dao
interface FavoriteNodeDao {
    @Query("SELECT * FROM favorite_nodes ORDER BY addedAt DESC")
    fun observeFavoriteNodes(): Flow<List<FavoriteNodeEntity>>

    @Query("SELECT * FROM favorite_nodes ORDER BY addedAt DESC")
    suspend fun getFavoriteNodes(): List<FavoriteNodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(node: FavoriteNodeEntity)

    @Query("DELETE FROM favorite_nodes WHERE nodeName = :nodeName")
    suspend fun removeFavorite(nodeName: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_nodes WHERE nodeName = :nodeName)")
    suspend fun isFavorite(nodeName: String): Boolean
}

@Dao
interface FavoriteTopicDao {
    @Query("SELECT * FROM favorite_topics ORDER BY savedAt DESC")
    fun observeFavoriteTopics(): Flow<List<FavoriteTopicEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFavoriteTopic(item: FavoriteTopicEntity)

    @Query("DELETE FROM favorite_topics WHERE topicKey = :topicKey")
    suspend fun removeFavoriteTopic(topicKey: String)

    @Query("SELECT EXISTS(SELECT 1 FROM favorite_topics WHERE topicKey = :topicKey)")
    suspend fun isFavorite(topicKey: String): Boolean
}
