package com.example.ui.topic

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ReplySortMode
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationDialogState(
    val targetUsername: String,
    val sourceAuthor: String,
    val threadReplies: List<TopicReply>
)

data class TopicDetailUiState(
    val boardName: String,
    val topicId: Int,
    val initialTitle: String = "",
    val initialNodeTitle: String = "",
    val detail: TopicDetail? = null,
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val loadedMaxPage: Int = 1,
    val isLoadingNextPage: Boolean = false,
    val loadNextPageError: String? = null,
    val errorMessage: String? = null,
    val onlyOp: Boolean = false,
    val sortMode: ReplySortMode = ReplySortMode.ASC,
    val highlightedFloor: Int? = null,
    val conversation: ConversationDialogState? = null,
    val replyInput: String = "",
    val replyTargetArticleId: Long? = null,
    val isSubmittingReply: Boolean = false,
    val feedbackMessage: String? = null
) {
    val hasMorePages: Boolean
        get() = detail != null && loadedMaxPage < detail.totalPages

    val replyMentionCounts: Map<Long, Int>
        get() = computeReplyMentionCounts(detail?.replies.orEmpty())

    val likedReplyCount: Int
        get() = detail?.replies?.count { it.likesCount > 0 } ?: 0

    val hasAnyLikes: Boolean
        get() = likedReplyCount > 0

    val hasAnyMentions: Boolean
        get() = replyMentionCounts.values.any { it > 0 }

    val hotReplyIds: Set<Long>
        get() {
            val replies = detail?.replies ?: return emptySet()
            val mentions = replyMentionCounts
            val strongLikes = replies.filter { it.likesCount >= 3 }.map { it.id }
            val topEngaged = replies
                .filter { it.likesCount > 0 || (mentions[it.id] ?: 0) >= 2 }
                .sortedWith(
                    compareByDescending<TopicReply> { it.likesCount }
                        .thenByDescending { mentions[it.id] ?: 0 }
                        .thenBy { it.floor }
                )
                .take(3)
                .map { it.id }
            return (strongLikes + topEngaged).toSet()
        }

    val displayedReplies: List<TopicReply>
        get() {
            val raw = detail?.replies ?: return emptyList()
            val filtered = if (onlyOp) raw.filter { it.isOp } else raw
            return when (sortMode) {
                ReplySortMode.ASC -> filtered.sortedBy { it.floor }
                ReplySortMode.DESC -> filtered.sortedByDescending { it.floor }
                ReplySortMode.POPULAR -> {
                    val mentions = replyMentionCounts
                    filtered.sortedWith(
                        compareByDescending<TopicReply> { it.likesCount }
                            .thenByDescending { mentions[it.id] ?: 0 }
                            .thenBy { it.floor }
                    )
                }
            }
        }
}

private val FLOOR_REF_REGEX = Regex("(?:#\\s*(\\d+)|(\\d+)\\s*[楼层FfLl])")

internal fun computeReplyMentionCounts(replies: List<TopicReply>): Map<Long, Int> {
    if (replies.isEmpty()) return emptyMap()
    val ordered = replies.sortedBy { it.floor }
    val floorToId = ordered.associate { it.floor to it.id }
    val latestAuthorReplyId = HashMap<String, Long>()
    val counts = HashMap<Long, Int>()

    for (reply in ordered) {
        val credited = HashSet<Long>()
        FLOOR_REF_REGEX.findAll(reply.contentPlain).forEach { match ->
            val refFloor = (match.groupValues[1].ifBlank { match.groupValues[2] }).toIntOrNull()
            if (refFloor != null && refFloor < reply.floor) {
                val targetId = floorToId[refFloor]
                if (targetId != null && targetId != reply.id && credited.add(targetId)) {
                    counts[targetId] = (counts[targetId] ?: 0) + 1
                }
            }
        }
        reply.mentionedUsers.forEach { mentioned ->
            if (!mentioned.equals(reply.author, ignoreCase = true)) {
                val targetId = latestAuthorReplyId[mentioned.lowercase()]
                if (targetId != null && targetId != reply.id && credited.add(targetId)) {
                    counts[targetId] = (counts[targetId] ?: 0) + 1
                }
            }
        }
        if (reply.author.isNotBlank()) {
            latestAuthorReplyId[reply.author.lowercase()] = reply.id
        }
    }
    return counts
}

class TopicDetailViewModel(
    private val boardName: String,
    private val topicId: Int,
    initialTitle: String,
    initialNodeTitle: String,
    private val topicRepository: ByrTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        TopicDetailUiState(
            boardName = boardName,
            topicId = topicId,
            initialTitle = initialTitle,
            initialNodeTitle = initialNodeTitle
        )
    )
    val uiState: StateFlow<TopicDetailUiState> = _uiState.asStateFlow()

    init {
        loadTopic(page = 1, isRefresh = false)
    }

    fun loadTopic(page: Int = 1, isRefresh: Boolean = true) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = it.detail == null,
                    isRefreshing = isRefresh && it.detail != null,
                    isLoadingNextPage = false,
                    loadNextPageError = null,
                    errorMessage = null
                )
            }
            topicRepository.fetchTopicDetail(
                boardName = boardName,
                topicId = topicId,
                page = page,
                fallbackBoardTitle = _uiState.value.initialNodeTitle
            ).fold(
                onSuccess = { detail ->
                    _uiState.update {
                        it.copy(
                            detail = detail,
                            loadedMaxPage = detail.currentPage,
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingNextPage = false,
                            loadNextPageError = null,
                            errorMessage = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            errorMessage = err.message ?: "主题加载失败，请检查网络连接"
                        )
                    }
                }
            )
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        val existing = current.detail ?: return
        if (current.isLoading || current.isRefreshing || current.isLoadingNextPage) return
        if (current.loadedMaxPage >= existing.totalPages) return

        val nextPage = current.loadedMaxPage + 1
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoadingNextPage = true,
                    loadNextPageError = null
                )
            }
            topicRepository.fetchTopicDetail(
                boardName = boardName,
                topicId = topicId,
                page = nextPage,
                fallbackBoardTitle = current.initialNodeTitle
            ).fold(
                onSuccess = { nextDetail ->
                    _uiState.update { state ->
                        val base = state.detail ?: return@update state.copy(
                            detail = nextDetail,
                            loadedMaxPage = nextDetail.currentPage,
                            isLoadingNextPage = false
                        )
                        val merged = mergeTopicPageReplies(base, nextDetail)
                        state.copy(
                            detail = merged,
                            loadedMaxPage = maxOf(state.loadedMaxPage, nextPage),
                            isLoadingNextPage = false,
                            loadNextPageError = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoadingNextPage = false,
                            loadNextPageError = err.message ?: "第 $nextPage 页加载失败"
                        )
                    }
                }
            )
        }
    }

    private fun mergeTopicPageReplies(base: TopicDetail, pageDetail: TopicDetail): TopicDetail {
        val opAuthor = base.author
        val mergedById = LinkedHashMap<Long, TopicReply>(base.replies.size + pageDetail.replies.size)
        base.replies.forEach { r ->
            mergedById[r.id] = r
        }
        pageDetail.replies.forEach { r ->
            val fixedIsOp = r.isOp || (opAuthor.isNotBlank() && r.author.equals(opAuthor, ignoreCase = true))
            mergedById[r.id] = r.copy(isOp = fixedIsOp)
        }
        return base.copy(
            replies = mergedById.values.sortedBy { it.floor },
            currentPage = maxOf(base.currentPage, pageDetail.currentPage),
            totalPages = maxOf(base.totalPages, pageDetail.totalPages),
            clicksText = pageDetail.clicksText.ifBlank { base.clicksText },
            isFromCache = false
        )
    }

    private fun refreshLatestPageAfterReply() {
        val current = _uiState.value
        val existing = current.detail
        if (existing == null) {
            loadTopic(page = 1, isRefresh = true)
            return
        }
        val targetPage = maxOf(current.loadedMaxPage, existing.totalPages)
        viewModelScope.launch {
            topicRepository.fetchTopicDetail(
                boardName = boardName,
                topicId = topicId,
                page = targetPage,
                fallbackBoardTitle = current.initialNodeTitle
            ).onSuccess { latest ->
                _uiState.update { state ->
                    val base = state.detail ?: return@update state
                    val merged = if (targetPage <= 1 && state.loadedMaxPage <= 1) {
                        latest.copy(isFavorited = base.isFavorited)
                    } else {
                        mergeTopicPageReplies(base, latest)
                    }
                    state.copy(
                        detail = merged,
                        loadedMaxPage = maxOf(state.loadedMaxPage, targetPage)
                    )
                }
                if (latest.totalPages > targetPage) {
                    topicRepository.fetchTopicDetail(
                        boardName = boardName,
                        topicId = topicId,
                        page = latest.totalPages,
                        fallbackBoardTitle = current.initialNodeTitle
                    ).onSuccess { spilledPage ->
                        _uiState.update { state ->
                            val base = state.detail ?: return@update state
                            state.copy(
                                detail = mergeTopicPageReplies(base, spilledPage),
                                loadedMaxPage = maxOf(state.loadedMaxPage, spilledPage.currentPage)
                            )
                        }
                    }
                }
            }
        }
    }

    fun toggleOnlyOp() {
        _uiState.update { it.copy(onlyOp = !it.onlyOp) }
    }

    fun setSortMode(mode: ReplySortMode) {
        _uiState.update { it.copy(sortMode = mode) }
    }

    fun highlightFloor(floor: Int?) {
        _uiState.update { it.copy(highlightedFloor = floor) }
    }

    fun openMentionConversation(sourceReply: TopicReply, targetUsername: String) {
        val allReplies = _uiState.value.detail?.replies ?: return
        val thread = allReplies.filter { r ->
            val isTargetAuthor = r.author.equals(targetUsername, ignoreCase = true)
            val isSourceAuthorMentioningTarget = r.author.equals(sourceReply.author, ignoreCase = true) &&
                (r.id == sourceReply.id || r.mentionedUsers.any { it.equals(targetUsername, ignoreCase = true) })
            val isTargetMentioningSource = isTargetAuthor &&
                (r.floor <= sourceReply.floor || r.mentionedUsers.any { it.equals(sourceReply.author, ignoreCase = true) })
            isTargetMentioningSource || isSourceAuthorMentioningTarget || (isTargetAuthor && r.floor <= sourceReply.floor)
        }.sortedBy { it.floor }

        _uiState.update {
            it.copy(
                conversation = ConversationDialogState(
                    targetUsername = targetUsername,
                    sourceAuthor = sourceReply.author,
                    threadReplies = thread
                )
            )
        }
    }

    fun dismissConversation() {
        _uiState.update { it.copy(conversation = null) }
    }

    fun updateReplyInput(text: String) {
        _uiState.update {
            it.copy(
                replyInput = text,
                replyTargetArticleId = if (text.isBlank()) null else it.replyTargetArticleId
            )
        }
    }

    fun quoteReply(reply: TopicReply) {
        val prefix = "@${reply.author} #${reply.floor} "
        _uiState.update { state ->
            val updated = if (state.replyInput.contains(prefix)) {
                state.replyInput
            } else {
                prefix + state.replyInput
            }
            state.copy(
                replyInput = updated,
                replyTargetArticleId = reply.id
            )
        }
    }

    fun submitReply() {
        val current = _uiState.value
        val content = current.replyInput.trim()
        if (content.isBlank() || current.isSubmittingReply) return
        val detail = current.detail

        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingReply = true) }
            topicRepository.postReply(
                boardName = boardName,
                topicId = topicId,
                topicTitle = detail?.title ?: current.initialTitle,
                content = content,
                replyTargetArticleId = current.replyTargetArticleId ?: topicId.toLong()
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            replyInput = "",
                            replyTargetArticleId = null,
                            isSubmittingReply = false,
                            feedbackMessage = "回复发表成功"
                        )
                    }
                    refreshLatestPageAfterReply()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmittingReply = false,
                            feedbackMessage = err.message ?: "回复发送失败"
                        )
                    }
                }
            )
        }
    }

    fun likeTopic() {
        val detail = _uiState.value.detail ?: return
        if (detail.isLiked) return
        viewModelScope.launch {
            topicRepository.likeArticle(boardName, detail.id, detail.id.toLong()).fold(
                onSuccess = { updatedLikes ->
                    _uiState.update {
                        it.copy(
                            detail = it.detail?.copy(
                                isLiked = true,
                                likesCount = updatedLikes ?: (it.detail.likesCount + 1)
                            ),
                            feedbackMessage = "已为主楼点赞"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message ?: "点赞失败") }
                }
            )
        }
    }

    fun likeReply(reply: TopicReply) {
        val detail = _uiState.value.detail ?: return
        if (reply.isLiked) return
        viewModelScope.launch {
            topicRepository.likeArticle(boardName, detail.id, reply.id).fold(
                onSuccess = { updatedLikes ->
                    _uiState.update { state ->
                        val updatedReplies = state.detail?.replies?.map { r ->
                            if (r.id == reply.id) {
                                r.copy(
                                    isLiked = true,
                                    likesCount = updatedLikes ?: (r.likesCount + 1)
                                )
                            } else r
                        }.orEmpty()
                        state.copy(
                            detail = state.detail?.copy(replies = updatedReplies),
                            feedbackMessage = "已赞 #${reply.floor} ${reply.author}"
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(feedbackMessage = err.message ?: "点赞失败") }
                }
            )
        }
    }

    fun toggleFavorite() {
        val detail = _uiState.value.detail ?: return
        viewModelScope.launch {
            val isNowFavorited = topicRepository.toggleFavoriteTopic(detail)
            _uiState.update { state ->
                state.copy(
                    detail = state.detail?.copy(isFavorited = isNowFavorited),
                    feedbackMessage = if (isNowFavorited) "已加入我的收藏" else "已取消收藏"
                )
            }
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }

    companion object {
        fun factory(
            boardName: String,
            topicId: Int,
            initialTitle: String,
            initialNodeTitle: String,
            repo: ByrTopicRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return TopicDetailViewModel(boardName, topicId, initialTitle, initialNodeTitle, repo) as T
            }
        }
    }
}
