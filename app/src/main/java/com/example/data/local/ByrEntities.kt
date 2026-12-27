package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_topic_summaries",
    primaryKeys = ["tabKey", "topicKey"],
    indices = [Index("tabKey")]
)
data class CachedTopicSummaryEntity(
    val tabKey: String,
    val topicKey: String,
    val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val lastReplyBy: String,
    val lastTouchedText: String,
    val isPinned: Boolean,
    val orderIndex: Int,
    val cachedAt: Long
)

@Entity(tableName = "cached_topic_details")
data class CachedTopicDetailEntity(
    @PrimaryKey val topicKey: String,
    val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val createdText: String,
    val clicksText: String,
    val contentHtml: String,
    val contentPlain: String,
    val contentImagesJson: String,
    val totalPages: Int,
    val likesCount: Int,
    val cachedAt: Long
)

@Entity(
    tableName = "cached_replies",
    primaryKeys = ["topicKey", "replyId"],
    indices = [Index("topicKey")]
)
data class CachedReplyEntity(
    val replyId: Long,
    val topicKey: String,
    val topicId: Int,
    val floor: Int,
    val author: String,
    val avatarUrl: String,
    val contentHtml: String,
    val contentPlain: String,
    val imagesJson: String,
    val timeText: String,
    val likesCount: Int,
    val isLiked: Boolean,
    val isOp: Boolean,
    val mentionedUsersJson: String
)

@Entity(tableName = "browse_history")
data class BrowseHistoryEntity(
    @PrimaryKey val topicKey: String,
    val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val visitedAt: Long
)

@Entity(tableName = "favorite_nodes")
data class FavoriteNodeEntity(
    @PrimaryKey val nodeName: String,
    val nodeTitle: String,
    val addedAt: Long
)

@Entity(tableName = "favorite_topics")
data class FavoriteTopicEntity(
    @PrimaryKey val topicKey: String,
    val topicId: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val savedAt: Long
)
