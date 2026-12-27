package com.example.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.ByrBoard
import com.example.data.model.FavoriteBoardItem
import com.example.data.model.FavoriteTopicItem
import com.example.data.model.TopicSummary
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FavoritesViewModel(
    private val topicRepository: ByrTopicRepository
) : ViewModel() {

    private val _remoteTopics = MutableStateFlow<List<TopicSummary>>(emptyList())
    private val _remoteTopicsPage = MutableStateFlow(1)
    private val _hasNextRemoteTopicsPage = MutableStateFlow(false)
    val hasNextRemoteTopicsPage: StateFlow<Boolean> = _hasNextRemoteTopicsPage.asStateFlow()

    private val _isLoadingTopics = MutableStateFlow(false)
    val isLoadingTopics: StateFlow<Boolean> = _isLoadingTopics.asStateFlow()

    private val _isRefreshingTopics = MutableStateFlow(false)
    val isRefreshingTopics: StateFlow<Boolean> = _isRefreshingTopics.asStateFlow()

    private val _isLoadingMoreTopics = MutableStateFlow(false)
    val isLoadingMoreTopics: StateFlow<Boolean> = _isLoadingMoreTopics.asStateFlow()

    private val _remoteTopicsError = MutableStateFlow<String?>(null)
    val remoteTopicsError: StateFlow<String?> = _remoteTopicsError.asStateFlow()

    private val _remoteBoards = MutableStateFlow<List<ByrBoard>>(emptyList())
    private val _isLoadingBoards = MutableStateFlow(false)
    val isLoadingBoards: StateFlow<Boolean> = _isLoadingBoards.asStateFlow()

    private val _isRefreshingBoards = MutableStateFlow(false)
    val isRefreshingBoards: StateFlow<Boolean> = _isRefreshingBoards.asStateFlow()

    private val _remoteBoardsError = MutableStateFlow<String?>(null)
    val remoteBoardsError: StateFlow<String?> = _remoteBoardsError.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private var lastSyncedLoggedInState: Boolean? = null

    val favoriteTopics: StateFlow<List<FavoriteTopicItem>> = combine(
        topicRepository.observeFavoriteTopics(),
        _remoteTopics
    ) { localTopics, remoteTopics ->
        val dateFormatter = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        val remoteByKey = remoteTopics.associateBy { it.topicKey.lowercase() }
        val localKeys = localTopics.map { it.topicKey.lowercase() }.toSet()
        val merged = mutableListOf<FavoriteTopicItem>()

        localTopics.forEach { local ->
            val key = local.topicKey.lowercase()
            val remote = remoteByKey[key]
            val localTime = if (local.savedAt > 0L) {
                "收藏于 ${dateFormatter.format(Date(local.savedAt))}"
            } else {
                remote?.lastTouchedText.orEmpty()
            }
            merged.add(
                FavoriteTopicItem(
                    topicKey = local.topicKey,
                    boardName = local.nodeName.ifBlank { remote?.nodeName.orEmpty() },
                    boardTitle = local.nodeTitle.ifBlank { remote?.nodeTitle.orEmpty() },
                    topicId = local.topicId,
                    title = local.title.ifBlank { remote?.title.orEmpty() },
                    author = local.author.ifBlank { remote?.author.orEmpty() },
                    timeText = localTime,
                    isLocalFavorite = true,
                    isRemoteSynced = remote != null
                )
            )
        }

        remoteTopics.forEach { remote ->
            val key = remote.topicKey.lowercase()
            if (key !in localKeys) {
                merged.add(
                    FavoriteTopicItem(
                        topicKey = remote.topicKey,
                        boardName = remote.nodeName,
                        boardTitle = remote.nodeTitle,
                        topicId = remote.id,
                        title = remote.title,
                        author = remote.author,
                        timeText = remote.lastTouchedText,
                        isLocalFavorite = false,
                        isRemoteSynced = true
                    )
                )
            }
        }
        merged
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteBoards: StateFlow<List<FavoriteBoardItem>> = combine(
        topicRepository.observeFavoriteBoards(),
        _remoteBoards
    ) { localNodes, remoteNodes ->
        val remoteByKey = remoteNodes.associateBy { it.name.lowercase() }
        val localKeys = localNodes.map { it.nodeName.lowercase() }.toSet()
        val merged = mutableListOf<FavoriteBoardItem>()

        localNodes.forEach { local ->
            val key = local.nodeName.lowercase()
            val remote = remoteByKey[key]
            merged.add(
                FavoriteBoardItem(
                    name = local.nodeName,
                    title = local.nodeTitle.ifBlank { remote?.title.orEmpty() }.ifBlank { local.nodeName },
                    isLocalFavorite = true,
                    isRemoteSynced = remote != null
                )
            )
        }
        remoteNodes.forEach { remote ->
            val key = remote.name.lowercase()
            if (key !in localKeys) {
                merged.add(
                    FavoriteBoardItem(
                        name = remote.name,
                        title = remote.title.ifBlank { remote.name },
                        isLocalFavorite = false,
                        isRemoteSynced = true
                    )
                )
            }
        }
        merged
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun ensureSynced(isLoggedIn: Boolean) {
        if (lastSyncedLoggedInState == isLoggedIn) return
        lastSyncedLoggedInState = isLoggedIn
        if (isLoggedIn) {
            refreshRemoteTopics(isUserRefresh = false)
            refreshRemoteBoards(isUserRefresh = false)
        } else {
            _remoteTopics.value = emptyList()
            _remoteBoards.value = emptyList()
            _remoteTopicsError.value = null
            _remoteBoardsError.value = null
            _hasNextRemoteTopicsPage.value = false
        }
    }

    fun refreshRemoteTopics(isUserRefresh: Boolean = true) {
        viewModelScope.launch {
            val hasExisting = favoriteTopics.value.isNotEmpty()
            _isLoadingTopics.value = !hasExisting
            _isRefreshingTopics.value = isUserRefresh && hasExisting
            _remoteTopicsError.value = null

            topicRepository.fetchRemoteCollectedTopics(page = 1).fold(
                onSuccess = { paged ->
                    _remoteTopics.value = paged.items
                    _remoteTopicsPage.value = paged.page
                    _hasNextRemoteTopicsPage.value = paged.hasNextPage
                    _remoteTopicsError.value = null
                },
                onFailure = { err ->
                    _remoteTopicsError.value = err.message ?: "同步收藏主题失败，请稍后重试"
                }
            )

            _isLoadingTopics.value = false
            _isRefreshingTopics.value = false
        }
    }

    fun loadMoreRemoteTopics() {
        if (_isLoadingMoreTopics.value || !_hasNextRemoteTopicsPage.value) return
        viewModelScope.launch {
            _isLoadingMoreTopics.value = true
            val nextPage = _remoteTopicsPage.value + 1
            topicRepository.fetchRemoteCollectedTopics(page = nextPage).fold(
                onSuccess = { paged ->
                    _remoteTopics.value = (_remoteTopics.value + paged.items).distinctBy { it.topicKey.lowercase() }
                    _remoteTopicsPage.value = paged.page
                    _hasNextRemoteTopicsPage.value = paged.hasNextPage
                },
                onFailure = { err ->
                    _feedbackMessage.value = err.message ?: "加载更多收藏主题失败"
                }
            )
            _isLoadingMoreTopics.value = false
        }
    }

    fun refreshRemoteBoards(isUserRefresh: Boolean = true) {
        viewModelScope.launch {
            val hasExisting = favoriteBoards.value.isNotEmpty()
            _isLoadingBoards.value = !hasExisting
            _isRefreshingBoards.value = isUserRefresh && hasExisting
            _remoteBoardsError.value = null

            topicRepository.fetchRemoteFavoriteBoards().fold(
                onSuccess = { boards ->
                    _remoteBoards.value = boards
                    _remoteBoardsError.value = null
                },
                onFailure = { err ->
                    _remoteBoardsError.value = err.message ?: "同步收藏版块失败，请稍后重试"
                }
            )

            _isLoadingBoards.value = false
            _isRefreshingBoards.value = false
        }
    }

    fun removeFavoriteTopic(item: FavoriteTopicItem) {
        viewModelScope.launch {
            topicRepository.removeFavoriteTopic(
                topicKey = item.topicKey,
                boardName = item.boardName,
                topicId = item.topicId,
                removeFromServer = item.isRemoteSynced
            )
            if (item.isRemoteSynced) {
                _remoteTopics.value = _remoteTopics.value.filterNot {
                    it.topicKey.equals(item.topicKey, ignoreCase = true)
                }
            }
            _feedbackMessage.value = "已取消收藏主题"
        }
    }

    fun removeFavoriteBoard(board: FavoriteBoardItem) {
        viewModelScope.launch {
            topicRepository.removeFavoriteBoard(
                boardName = board.name,
                removeFromServer = board.isRemoteSynced
            )
            if (board.isRemoteSynced) {
                _remoteBoards.value = _remoteBoards.value.filterNot {
                    it.name.equals(board.name, ignoreCase = true)
                }
            }
            _feedbackMessage.value = "已取消收藏版块「${board.title}」"
        }
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    companion object {
        fun factory(topicRepository: ByrTopicRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FavoritesViewModel(topicRepository) as T
            }
        }
    }
}
