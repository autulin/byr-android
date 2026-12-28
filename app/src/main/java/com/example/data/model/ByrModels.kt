package com.example.data.model

import kotlinx.serialization.Serializable

enum class ByrTab(
    val key: String,
    val label: String,
    val description: String,
    val isBoardTab: Boolean = false
) {
    TOPTEN("topten", "十大", "全站十大热门话题"),
    RECOMMEND("recommend", "热点活动", "官网近期热点活动"),
    TALKING("Talking", "谈天说地", "版块 · Talking", isBoardTab = true),
    FEELING("Feeling", "情感天空", "版块 · Feeling", isBoardTab = true),
    JOB("Job", "求职广场", "版块 · Job", isBoardTab = true),
    WORKLIFE("WorkLife", "职场人生", "版块 · WorkLife", isBoardTab = true),
    JOBINFO("JobInfo", "招聘信息", "版块 · JobInfo", isBoardTab = true),
    AIMGRADUATE("AimGraduate", "考研专版", "版块 · AimGraduate", isBoardTab = true),
    MARKET("Market", "二手市场", "版块 · Market", isBoardTab = true),
    PICTURE("Picture", "贴图秀", "版块 · Picture", isBoardTab = true),
    FRIENDS("Friends", "缘来如此", "版块 · Friends", isBoardTab = true),
    FAV("fav", "收藏版块", "已收藏版块最新动态");

    companion object {
        val defaultTabs: List<ByrTab> = entries.toList()

        fun fromKey(key: String): ByrTab? =
            entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }

        fun parseVisibleTabs(raw: String?): List<ByrTab> {
            if (raw.isNullOrBlank()) return defaultTabs
            val parsed = raw.split(',')
                .mapNotNull { fromKey(it) }
                .distinct()
            return parsed.ifEmpty { defaultTabs }
        }

        fun encodeVisibleTabs(tabs: List<ByrTab>): String {
            val sanitized = tabs.distinct().ifEmpty { defaultTabs }
            return sanitized.joinToString(",") { it.key }
        }
    }
}

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    LIGHT("浅色阅读"),
    DARK("深色护眼")
}

enum class ReplySortMode(val label: String) {
    ASC("顺序"),
    DESC("倒序"),
    POPULAR("热门")
}

data class TopicSummary(
    val id: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val replyCount: Int,
    val lastReplyBy: String = "",
    val lastTouchedText: String = "",
    val isPinned: Boolean = false
) {
    val topicKey: String
        get() = buildTopicKey(nodeName, id)
}

fun buildTopicKey(boardName: String, topicId: Int): String =
    "${boardName.trim().lowercase()}:$topicId"

data class TopicReply(
    val id: Long,
    val floor: Int,
    val author: String,
    val avatarUrl: String,
    val contentHtml: String,
    val contentPlain: String,
    val images: List<String> = emptyList(),
    val timeText: String = "",
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val isOp: Boolean = false,
    val mentionedUsers: List<String> = emptyList()
)

data class TopicDetail(
    val id: Int,
    val title: String,
    val author: String,
    val avatarUrl: String,
    val nodeName: String,
    val nodeTitle: String,
    val createdText: String,
    val clicksText: String,
    val contentHtml: String,
    val contentPlain: String,
    val contentImages: List<String> = emptyList(),
    val replies: List<TopicReply> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val likesCount: Int = 0,
    val isLiked: Boolean = false,
    val isFavorited: Boolean = false,
    val isFromCache: Boolean = false
) {
    val topicKey: String
        get() = buildTopicKey(nodeName, id)
}

enum class ByrMessageTab(
    val apiType: String,
    val label: String
) {
    REPLY("reply", "回复我的"),
    AT("at", "@我的"),
    MAIL("mail", "站内信")
}

data class ByrReferItem(
    val index: Int,
    val type: String,
    val boardName: String,
    val boardTitle: String,
    val topicId: Int,
    val title: String,
    val fromUser: String,
    val timeText: String,
    val isUnread: Boolean,
    val readUrl: String = ""
)

data class ByrMailItem(
    val index: Int,
    val title: String,
    val sender: String,
    val timeText: String,
    val isUnread: Boolean
)

data class ByrMailDetail(
    val index: Int,
    val title: String,
    val sender: String,
    val timeText: String,
    val contentPlain: String,
    val images: List<String> = emptyList()
)

data class PagedResult<T>(
    val items: List<T>,
    val page: Int = 1,
    val hasNextPage: Boolean = false,
    val totalPages: Int = page,
    val nextPageUrl: String? = null
)

data class FavoriteBoardItem(
    val name: String,
    val title: String,
    val isLocalFavorite: Boolean,
    val isRemoteSynced: Boolean
)

data class FavoriteTopicItem(
    val topicKey: String,
    val boardName: String,
    val boardTitle: String,
    val topicId: Int,
    val title: String,
    val author: String,
    val timeText: String,
    val isLocalFavorite: Boolean,
    val isRemoteSynced: Boolean
)

data class MemberProfile(
    val username: String,
    val nickname: String = "",
    val avatarUrl: String = "",
    val level: String = "",
    val lastLoginText: String = "",
    val website: String = "",
    val lastLoginIp: String = "",
    val astro: String = "",
    val gender: String = "",
    val life: Int = 0,
    val postCount: Int = 0,
    val score: Int = 0,
    val isOnline: Boolean = false
)

data class ByrBoard(
    val id: Int = 0,
    val name: String,
    val title: String,
    val header: String = "",
    val topics: Int = 0,
    val category: String = "精选"
)

data class UserSession(
    val isLoggedIn: Boolean = false,
    val username: String = "",
    val nickname: String = "",
    val avatarUrl: String = "",
    val level: String = "",
    val score: Int = 0,
    val postCount: Int = 0,
    val life: Int = 0,
    val unreadNotifications: Int = 0
)

data class SessionExpiryNotice(
    val username: String = "",
    val reason: String = "",
    val detectedAt: Long = 0L
)

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val amoledDark: Boolean = false,
    val fontScale: Float = 1.0f
)

@Serializable
data class StoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAt: Long = Long.MAX_VALUE,
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val hostOnly: Boolean = false
)
