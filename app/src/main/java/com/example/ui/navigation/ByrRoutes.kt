package com.example.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object ExploreRoute

@Serializable
data object NodesRoute

@Serializable
data object ProfileRoute

@Serializable
data class TopicDetailRoute(
    val boardName: String,
    val topicId: Int,
    val initialTitle: String = "",
    val initialNodeTitle: String = ""
)

@Serializable
data class NodeTopicsRoute(
    val nodeName: String,
    val nodeTitle: String = ""
)

@Serializable
data object WebLoginRoute

@Serializable
data class CreateTopicRoute(
    val initialNodeName: String = "",
    val initialNodeTitle: String = ""
)

@Serializable
data object BrowseHistoryRoute

@Serializable
data object MessagesRoute

@Serializable
data object FavoritesRoute

@Serializable
data class MemberProfileRoute(
    val username: String,
    val initialAvatarUrl: String = ""
)

sealed interface ByrDeepLink {
    data class Topic(val boardName: String, val topicId: Int) : ByrDeepLink
    data class Board(val boardName: String) : ByrDeepLink
    data class Member(val username: String) : ByrDeepLink
}

private val DEEP_LINK_HOST_REGEX = Regex("""^https?://(?:bbs|m)\.byr\.cn(?::\d+)?(?:/(.*))?$""", RegexOption.IGNORE_CASE)
private val DEEP_LINK_ARTICLE_REGEX = Regex("""^(?:n/)?article/([A-Za-z0-9_.\-]+)/(?:single/)?(\d+)(?:/\d+)?(?:[?#].*)?$""", RegexOption.IGNORE_CASE)
private val DEEP_LINK_BOARD_REGEX = Regex("""^(?:n/)?board/([A-Za-z0-9_.\-]+)(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)
private val DEEP_LINK_USER_REGEX = Regex("""^(?:n/)?user/query/([A-Za-z0-9_.\-]+)(?:[/?#].*)?$""", RegexOption.IGNORE_CASE)

fun parseByrDeepLink(rawUrl: String?): ByrDeepLink? {
    val trimmed = rawUrl?.trim().orEmpty()
    if (trimmed.isBlank()) return null
    val hostMatch = DEEP_LINK_HOST_REGEX.matchEntire(trimmed) ?: return null
    val remainder = hostMatch.groupValues.getOrNull(1).orEmpty().trimStart('/')

    // Desktop nForum uses hashbang URLs such as https://bbs.byr.cn/#!article/Talking/6458957
    val hashBangIdx = remainder.indexOf("#!")
    val candidate = if (hashBangIdx >= 0) {
        remainder.substring(hashBangIdx + 2).trimStart('/')
    } else {
        remainder.substringBefore('#').trimStart('/')
    }

    if (candidate.isBlank()) return null

    DEEP_LINK_ARTICLE_REGEX.matchEntire(candidate)?.let { m ->
        val board = m.groupValues[1]
        val topicId = m.groupValues[2].toIntOrNull() ?: return null
        if (board.isNotBlank() && topicId > 0) {
            return ByrDeepLink.Topic(boardName = board, topicId = topicId)
        }
    }

    DEEP_LINK_BOARD_REGEX.matchEntire(candidate)?.let { m ->
        val board = m.groupValues[1]
        if (board.isNotBlank()) {
            return ByrDeepLink.Board(boardName = board)
        }
    }

    DEEP_LINK_USER_REGEX.matchEntire(candidate)?.let { m ->
        val username = m.groupValues[1]
        if (username.isNotBlank()) {
            return ByrDeepLink.Member(username = username)
        }
    }

    return null
}
