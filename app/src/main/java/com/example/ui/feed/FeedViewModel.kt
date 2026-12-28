package com.example.ui.feed

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.PreferencesRepository
import com.example.data.model.ByrTab
import com.example.data.model.TopicSummary
import com.example.data.network.ByrHtmlParser
import com.example.data.repository.ByrTopicRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TabFeedState(
    val topics: List<TopicSummary> = emptyList(),
    val currentPage: Int = 1,
    val totalPages: Int = 1,
    val hasMorePages: Boolean = false,
    val nextPageUrl: String? = null,
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val isLoadingMore: Boolean = false,
    val isFromCache: Boolean = false,
    val errorMessage: String? = null,
    val loadMoreError: String? = null,
    val hasLoadedOnce: Boolean = false
)

class FeedViewModel(
    private val topicRepository: ByrTopicRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _visibleTabs = MutableStateFlow(ByrTab.defaultTabs)
    val visibleTabs: StateFlow<List<ByrTab>> = _visibleTabs.asStateFlow()

    private val _selectedTab = MutableStateFlow(ByrTab.TOPTEN)
    val selectedTab: StateFlow<ByrTab> = _selectedTab.asStateFlow()

    private val _tabStates = MutableStateFlow<Map<ByrTab, TabFeedState>>(emptyMap())
    val tabStates: StateFlow<Map<ByrTab, TabFeedState>> = _tabStates.asStateFlow()

    private var hasAppliedInitialTabs = false
    private val tabLoadGenerations = mutableMapOf<ByrTab, Int>()

    init {
        viewModelScope.launch {
            preferencesRepository.visibleTabsFlow.collect { tabs ->
                val safeTabs = tabs.distinct().ifEmpty { ByrTab.defaultTabs }
                _visibleTabs.value = safeTabs
                if (!hasAppliedInitialTabs) {
                    hasAppliedInitialTabs = true
                    val firstTab = safeTabs.first()
                    _selectedTab.value = firstTab
                    ensureTabLoaded(firstTab)
                } else if (_selectedTab.value !in safeTabs) {
                    val fallback = safeTabs.first()
                    _selectedTab.value = fallback
                    ensureTabLoaded(fallback)
                }
            }
        }
    }

    fun selectTab(tab: ByrTab) {
        if (tab !in _visibleTabs.value) return
        _selectedTab.value = tab
        ensureTabLoaded(tab)
    }

    fun saveVisibleTabs(tabs: List<ByrTab>) {
        val sanitized = tabs.distinct().ifEmpty { ByrTab.defaultTabs }
        _visibleTabs.value = sanitized
        if (_selectedTab.value !in sanitized) {
            val fallback = sanitized.first()
            _selectedTab.value = fallback
            ensureTabLoaded(fallback)
        }
        viewModelScope.launch {
            preferencesRepository.saveVisibleTabs(sanitized)
        }
    }

    fun resetVisibleTabs() {
        val defaults = ByrTab.defaultTabs
        _visibleTabs.value = defaults
        if (_selectedTab.value !in defaults) {
            val fallback = defaults.first()
            _selectedTab.value = fallback
            ensureTabLoaded(fallback)
        }
        viewModelScope.launch {
            preferencesRepository.resetVisibleTabs()
        }
    }

    private fun ensureTabLoaded(tab: ByrTab) {
        val existing = _tabStates.value[tab]
        if (existing == null || (!existing.hasLoadedOnce && !existing.isLoading)) {
            loadTab(tab, forceRefresh = false)
        }
    }

    fun loadTab(tab: ByrTab, forceRefresh: Boolean = true) {
        val generation = (tabLoadGenerations[tab] ?: 0) + 1
        tabLoadGenerations[tab] = generation
        viewModelScope.launch {
            val current = _tabStates.value[tab] ?: TabFeedState()
            if (!current.hasLoadedOnce) {
                val cached = topicRepository.getCachedTabTopics(tab.key)
                if (cached.isNotEmpty()) {
                    updateTabState(tab) {
                        it.copy(
                            topics = cached,
                            currentPage = 1,
                            totalPages = 1,
                            hasMorePages = false,
                            isFromCache = true,
                            isLoading = false,
                            isRefreshing = true,
                            isLoadingMore = false,
                            loadMoreError = null
                        )
                    }
                } else {
                    updateTabState(tab) {
                        it.copy(
                            isLoading = true,
                            isLoadingMore = false,
                            errorMessage = null,
                            loadMoreError = null
                        )
                    }
                }
            } else {
                updateTabState(tab) {
                    it.copy(
                        isRefreshing = forceRefresh || it.topics.isNotEmpty(),
                        isLoading = it.topics.isEmpty(),
                        isLoadingMore = false,
                        errorMessage = null,
                        loadMoreError = null
                    )
                }
            }

            val result = topicRepository.fetchTabTopicsPage(tab, page = 1)
            if (tabLoadGenerations[tab] != generation) return@launch
            result.fold(
                onSuccess = { payload ->
                    val pageData = payload.data
                    val canPaginate = tab.isBoardTab && !payload.isFromCache && pageData.hasNextPage
                    updateTabState(tab) {
                        it.copy(
                            topics = pageData.items,
                            currentPage = pageData.page,
                            totalPages = pageData.totalPages,
                            hasMorePages = canPaginate,
                            nextPageUrl = if (canPaginate) pageData.nextPageUrl else null,
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            isFromCache = payload.isFromCache,
                            errorMessage = null,
                            loadMoreError = null,
                            hasLoadedOnce = true
                        )
                    }
                },
                onFailure = { err ->
                    updateTabState(tab) {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            isLoadingMore = false,
                            errorMessage = err.message ?: "加载失败，请检查网络连接",
                            hasLoadedOnce = true
                        )
                    }
                }
            )
        }
    }

    fun loadNextPage(tab: ByrTab) {
        if (!tab.isBoardTab) return
        val current = _tabStates.value[tab] ?: return
        if (current.isLoading || current.isRefreshing || current.isLoadingMore || !current.hasMorePages || current.isFromCache) {
            return
        }
        val generation = tabLoadGenerations[tab] ?: 0
        val nextPage = current.currentPage + 1
        val nextUrl = current.nextPageUrl
        // Synchronously mark in-flight before launching to prevent duplicate concurrent requests.
        updateTabState(tab) { it.copy(isLoadingMore = true, loadMoreError = null) }
        viewModelScope.launch {
            val result = topicRepository.fetchTabTopicsPage(tab, page = nextPage, pageUrl = nextUrl)
            if (tabLoadGenerations[tab] != generation) return@launch
            result.fold(
                onSuccess = { payload ->
                    val pageData = payload.data
                    updateTabState(tab) { latest ->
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
                                currentPage = resolvedPage,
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
                    updateTabState(tab) {
                        it.copy(
                            isLoadingMore = false,
                            loadMoreError = err.message ?: "加载第 $nextPage 页失败"
                        )
                    }
                }
            )
        }
    }

    private fun updateTabState(tab: ByrTab, transform: (TabFeedState) -> TabFeedState) {
        _tabStates.update { map ->
            val prev = map[tab] ?: TabFeedState()
            map + (tab to transform(prev))
        }
    }

    companion object {
        fun factory(
            topicRepository: ByrTopicRepository,
            preferencesRepository: PreferencesRepository
        ) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                return FeedViewModel(topicRepository, preferencesRepository) as T
            }
        }
    }
}
