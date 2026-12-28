package com.example.ui.nodes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.FavoriteNodeEntity
import com.example.data.model.ByrBoard
import com.example.data.model.TopicSummary
import com.example.data.network.ByrHtmlParser
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class NodesUiState(
    val allNodes: List<ByrBoard> = emptyList(),
    val filteredNodes: List<ByrBoard> = emptyList(),
    val favoriteNodes: List<FavoriteNodeEntity> = emptyList(),
    val selectedCategory: String = "全部",
    val searchQuery: String = "",
    val isLoading: Boolean = true
)

class NodesViewModel(
    private val topicRepository: ByrTopicRepository
) : ViewModel() {

    val categories = listOf(
        "全部",
        "信息社会",
        "生活时尚",
        "学术科技",
        "北邮校园",
        "休闲娱乐",
        "人文艺术",
        "体育健身",
        "游戏对战",
        "乡亲乡爱",
        "本站站务"
    )

    private val _allNodes = MutableStateFlow<List<ByrBoard>>(emptyList())
    private val _selectedCategory = MutableStateFlow("全部")
    private val _searchQuery = MutableStateFlow("")
    private val _isLoading = MutableStateFlow(true)

    val uiState: StateFlow<NodesUiState> = combine(
        _allNodes,
        topicRepository.observeFavoriteBoards(),
        _selectedCategory,
        _searchQuery,
        _isLoading
    ) { nodes, favorites, category, query, loading ->
        val trimmed = query.trim().lowercase()
        val filtered = nodes.filter { node ->
            val matchCat = category == "全部" || node.category == category
            val matchQuery = trimmed.isEmpty() ||
                node.title.lowercase().contains(trimmed) ||
                node.name.lowercase().contains(trimmed) ||
                node.header.lowercase().contains(trimmed)
            matchCat && matchQuery
        }.take(160)

        NodesUiState(
            allNodes = nodes,
            filteredNodes = filtered,
            favoriteNodes = favorites,
            selectedCategory = category,
            searchQuery = query,
            isLoading = loading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = NodesUiState()
    )

    init {
        loadNodes(false)
    }

    fun loadNodes(forceRefresh: Boolean = true) {
        viewModelScope.launch {
            _isLoading.value = true
            _allNodes.value = topicRepository.fetchAllBoards(forceRefresh)
            _isLoading.value = false
        }
    }

    fun updateCategory(category: String) {
        _selectedCategory.value = category
    }

    fun updateQuery(query: String) {
        _searchQuery.value = query
    }

    fun toggleFavorite(nodeName: String, nodeTitle: String) {
        viewModelScope.launch {
            topicRepository.toggleFavoriteBoard(nodeName, nodeTitle)
        }
    }

    companion object {
        fun factory(topicRepository: ByrTopicRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return NodesViewModel(topicRepository) as T
            }
        }
    }
}

data class NodeTopicsUiState(
    val nodeName: String,
    val nodeTitle: String,
    val topics: List<TopicSummary> = emptyList(),
    val page: Int = 1,
    val totalPages: Int = 1,
    val hasMorePages: Boolean = false,
    val nextPageUrl: String? = null,
    val isLoading: Boolean = true,
    val isLoadingMore: Boolean = false,
    val isFromCache: Boolean = false,
    val isFavorite: Boolean = false,
    val errorMessage: String? = null,
    val loadMoreError: String? = null
)

class NodeTopicsViewModel(
    private val nodeName: String,
    private val nodeTitle: String,
    private val topicRepository: ByrTopicRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NodeTopicsUiState(nodeName = nodeName, nodeTitle = nodeTitle))
    val uiState: StateFlow<NodeTopicsUiState> = _uiState.asStateFlow()

    private var loadGeneration = 0

    init {
        observeFavorite()
        refresh()
    }

    private fun observeFavorite() {
        viewModelScope.launch {
            topicRepository.observeFavoriteBoards().collect { favs ->
                val isFav = favs.any { it.nodeName.equals(nodeName, ignoreCase = true) }
                _uiState.update { it.copy(isFavorite = isFav) }
            }
        }
    }

    fun refresh() {
        val generation = ++loadGeneration
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    isLoadingMore = false,
                    errorMessage = null,
                    loadMoreError = null,
                    page = 1,
                    nextPageUrl = null
                )
            }
            topicRepository.fetchBoardTopicsPage(nodeName, nodeTitle, page = 1).fold(
                onSuccess = { res ->
                    if (loadGeneration != generation) return@fold
                    val pageData = res.data
                    val canPaginate = !res.isFromCache && pageData.hasNextPage
                    _uiState.update {
                        it.copy(
                            topics = pageData.items,
                            isLoading = false,
                            isLoadingMore = false,
                            isFromCache = res.isFromCache,
                            page = pageData.page,
                            totalPages = pageData.totalPages,
                            hasMorePages = canPaginate,
                            nextPageUrl = if (canPaginate) pageData.nextPageUrl else null,
                            errorMessage = null,
                            loadMoreError = null
                        )
                    }
                },
                onFailure = { err ->
                    if (loadGeneration != generation) return@fold
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isLoadingMore = false,
                            errorMessage = err.message ?: "版块帖子加载失败"
                        )
                    }
                }
            )
        }
    }

    fun loadNextPage() {
        val current = _uiState.value
        if (current.isLoading || current.isLoadingMore || !current.hasMorePages || current.isFromCache) return
        val generation = loadGeneration
        val nextPage = current.page + 1
        val nextUrl = current.nextPageUrl
        // Synchronously mark in-flight before launching to prevent duplicate concurrent requests.
        _uiState.update { it.copy(isLoadingMore = true, loadMoreError = null) }
        viewModelScope.launch {
            topicRepository.fetchBoardTopicsPage(nodeName, nodeTitle, page = nextPage, pageUrl = nextUrl).fold(
                onSuccess = { res ->
                    if (loadGeneration != generation) return@fold
                    val pageData = res.data
                    _uiState.update { latest ->
                        val merged = ByrHtmlParser.mergeBoardTopics(
                            existing = latest.topics,
                            incoming = pageData.items,
                            isSubsequentPage = true
                        )
                        val addedCount = merged.size - latest.topics.size
                        val isStaleOrOverlap = pageData.items.isEmpty() ||
                            addedCount == 0 ||
                            (pageData.items.size >= 10 && addedCount <= 2)
                        if (isStaleOrOverlap) {
                            latest.copy(
                                topics = merged,
                                hasMorePages = false,
                                nextPageUrl = null,
                                isLoadingMore = false,
                                loadMoreError = null
                            )
                        } else {
                            val resolvedPage = pageData.page.coerceAtLeast(nextPage)
                            val resolvedTotal = maxOf(latest.totalPages, pageData.totalPages, resolvedPage)
                            val stillHasMore = pageData.hasNextPage
                            latest.copy(
                                topics = merged,
                                page = resolvedPage,
                                totalPages = resolvedTotal,
                                hasMorePages = stillHasMore,
                                nextPageUrl = if (stillHasMore) pageData.nextPageUrl else null,
                                isLoadingMore = false,
                                loadMoreError = null
                            )
                        }
                    }
                },
                onFailure = { err ->
                    if (loadGeneration != generation) return@fold
                    _uiState.update {
                        it.copy(
                            isLoadingMore = false,
                            loadMoreError = err.message ?: "加载第 $nextPage 页失败"
                        )
                    }
                }
            )
        }
    }

    fun toggleFavorite() {
        viewModelScope.launch {
            topicRepository.toggleFavoriteBoard(nodeName, nodeTitle)
        }
    }

    companion object {
        fun factory(nodeName: String, nodeTitle: String, repo: ByrTopicRepository) =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return NodeTopicsViewModel(nodeName, nodeTitle, repo) as T
                }
            }
    }
}
