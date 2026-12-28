package com.example.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ByrTab
import com.example.data.model.TopicSummary
import com.example.data.model.UserSession
import com.example.ui.components.ByrIcons
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.ListAutoLoadFooter
import com.example.ui.components.ScrollChromeState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.TopicSummaryCard
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.scrollHideFab
import com.example.ui.components.scrollHideTopBar
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: FeedViewModel,
    session: UserSession,
    authRefreshSignal: Int = 0,
    chromeState: ScrollChromeState,
    isActive: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
    onTopicClick: (TopicSummary) -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onCreateTopicClick: () -> Unit,
    onLoginClick: () -> Unit
) {
    val visibleTabs by viewModel.visibleTabs.collectAsStateWithLifecycle()
    val tabs = remember(visibleTabs) { visibleTabs.ifEmpty { ByrTab.defaultTabs } }
    val selectedTab by viewModel.selectedTab.collectAsStateWithLifecycle()
    val tabStates by viewModel.tabStates.collectAsStateWithLifecycle()
    var showCustomizeTabsSheet by rememberSaveable { mutableStateOf(false) }

    val pagerState = key(tabs) {
        rememberPagerState(
            initialPage = tabs.indexOf(selectedTab).coerceAtLeast(0),
            pageCount = { tabs.size }
        )
    }
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current

    val defaultTopHeaderPx = with(density) { 112.dp.toPx() }
    var topHeaderHeightPx by remember { mutableFloatStateOf(defaultTopHeaderPx) }
    val topHeaderHeightDp = with(density) { topHeaderHeightPx.toDp() }

    val listStates = remember { ByrTab.entries.associateWith { LazyListState() } }
    val safeCurrentPage = pagerState.currentPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val activeTab = tabs.getOrElse(safeCurrentPage) { tabs.first() }
    val activeTabState = tabStates[activeTab] ?: TabFeedState(isLoading = true)
    val activeListState = listStates.getValue(activeTab)
    val shouldLockExpanded = activeTabState.topics.isEmpty()

    LaunchedEffect(isActive, topHeaderHeightPx) {
        if (isActive) {
            chromeState.updateMaxOffset(topHeaderHeightPx)
        }
    }

    LaunchedEffect(isActive, shouldLockExpanded, activeListState, topHeaderHeightPx) {
        if (isActive) {
            chromeState.isLockedExpanded = shouldLockExpanded
            chromeState.isHeaderAreaExposedProvider = {
                activeListState.isHeaderAreaExposed(topHeaderHeightPx)
            }
        }
    }

    var lastHandledAuthSignal by rememberSaveable { mutableIntStateOf(authRefreshSignal) }
    LaunchedEffect(authRefreshSignal, isActive) {
        if (isActive && authRefreshSignal != lastHandledAuthSignal) {
            lastHandledAuthSignal = authRefreshSignal
            viewModel.loadTab(activeTab, forceRefresh = true)
        }
    }

    LaunchedEffect(pagerState.currentPage, tabs) {
        chromeState.expand(animate = true)
        val tab = tabs.getOrNull(pagerState.currentPage) ?: return@LaunchedEffect
        if (tab != selectedTab) {
            viewModel.selectTab(tab)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        HorizontalPager(
            state = pagerState,
            key = { page -> tabs.getOrNull(page)?.key ?: page },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val tab = tabs.getOrNull(page) ?: return@HorizontalPager
            val state = tabStates[tab] ?: TabFeedState(isLoading = true)
            val listState = listStates.getValue(tab)
            TabTopicPage(
                tab = tab,
                state = state,
                listState = listState,
                isActivePage = isActive && tab == activeTab,
                topContentPadding = topHeaderHeightDp,
                bottomContentPadding = bottomContentPadding,
                isLoggedIn = session.isLoggedIn,
                onRefresh = { viewModel.loadTab(tab, forceRefresh = true) },
                onLoadMore = { viewModel.loadNextPage(tab) },
                onTopicClick = onTopicClick,
                onNodeClick = onNodeClick,
                onMemberClick = onMemberClick,
                onLoginClick = onLoginClick
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        topHeaderHeightPx = size.height.toFloat()
                    }
                }
                .scrollHideTopBar(chromeState) { topHeaderHeightPx }
                .background(MaterialTheme.colorScheme.background)
        ) {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "北邮人论坛",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ScrollableTabRow(
                    selectedTabIndex = safeCurrentPage,
                    containerColor = MaterialTheme.colorScheme.background,
                    edgePadding = 12.dp,
                    divider = {},
                    modifier = Modifier.weight(1f)
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = safeCurrentPage == index
                        Tab(
                            selected = selected,
                            onClick = {
                                coroutineScope.launch {
                                    pagerState.animateScrollToPage(index)
                                }
                                viewModel.selectTab(tab)
                            },
                            modifier = Modifier.testTag("tab_${tab.key}"),
                            text = {
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        )
                    }
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(20.dp)
                        .width(0.5.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                IconButton(
                    onClick = { showCustomizeTabsSheet = true },
                    modifier = Modifier.testTag("explore_customize_tabs_button")
                ) {
                    Icon(
                        imageVector = ByrIcons.Tune,
                        contentDescription = stringResource(R.string.cd_customize_tabs),
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        }

        val fabSlideDistancePx = with(density) { (bottomContentPadding + 96.dp).toPx() }
        ExtendedFloatingActionButton(
            onClick = onCreateTopicClick,
            icon = {
                Icon(
                    imageVector = Icons.Filled.Edit,
                    contentDescription = stringResource(R.string.action_new_topic)
                )
            },
            text = { Text(stringResource(R.string.action_new_topic)) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = bottomContentPadding + 16.dp)
                .scrollHideFab(chromeState) { fabSlideDistancePx }
                .testTag("fab_create_topic")
        )
    }

    if (showCustomizeTabsSheet) {
        CustomizeTabsBottomSheet(
            currentTabs = tabs,
            onSave = { updated -> viewModel.saveVisibleTabs(updated) },
            onDismiss = { showCustomizeTabsSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabTopicPage(
    tab: ByrTab,
    state: TabFeedState,
    listState: LazyListState,
    isActivePage: Boolean,
    topContentPadding: Dp,
    bottomContentPadding: Dp,
    isLoggedIn: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onTopicClick: (TopicSummary) -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onLoginClick: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()
    var lastAutoLoadTopicCount by remember(tab) { mutableIntStateOf(-1) }

    LaunchedEffect(state.currentPage, state.isRefreshing, state.isLoading) {
        if (state.currentPage <= 1 && !state.isLoadingMore) {
            lastAutoLoadTopicCount = -1
        }
    }

    LaunchedEffect(
        listState,
        tab,
        isActivePage,
        state.hasMorePages,
        state.isLoading,
        state.isRefreshing,
        state.isFromCache,
        state.loadMoreError,
        state.topics.size
    ) {
        if (!isActivePage || !tab.isBoardTab || !state.hasMorePages || state.isLoading || state.isRefreshing || state.isFromCache || state.loadMoreError != null) {
            return@LaunchedEffect
        }
        val currentTopicCount = state.topics.size
        if (currentTopicCount < 6) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            val hasScrolled = listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            hasScrolled && totalItems > 0 && lastVisibleIndex >= totalItems - 3
        }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                if (lastAutoLoadTopicCount != currentTopicCount) {
                    lastAutoLoadTopicCount = currentTopicCount
                    onLoadMore()
                }
            }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        state = pullToRefreshState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullToRefreshState,
                isRefreshing = state.isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topContentPadding)
            )
        },
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            state.isLoading && state.topics.isEmpty() -> {
                TopicSkeletonList(
                    modifier = Modifier.padding(top = topContentPadding, bottom = bottomContentPadding)
                )
            }

            state.topics.isEmpty() && !isLoggedIn && tab == ByrTab.FAV -> {
                EditorialEmptyState(
                    title = "登录同步「${tab.label}」动态",
                    subtitle = "登录北邮人论坛账号或先在「版块」中收藏常用版块，即可在此聚合浏览最新主题。",
                    actionLabel = stringResource(R.string.action_login),
                    onAction = onLoginClick,
                    modifier = Modifier.padding(top = topContentPadding, bottom = bottomContentPadding)
                )
            }

            state.topics.isEmpty() && state.errorMessage != null -> {
                val requiresLogin = state.errorMessage.contains("登录") || state.errorMessage.contains("权限")
                EditorialEmptyState(
                    title = if (requiresLogin) "该版块需要登录后浏览" else "暂时无法加载帖子",
                    subtitle = state.errorMessage,
                    actionLabel = if (requiresLogin) stringResource(R.string.action_web_login) else stringResource(R.string.action_retry),
                    onAction = if (requiresLogin) onLoginClick else onRefresh,
                    secondaryActionLabel = if (requiresLogin) stringResource(R.string.action_refresh) else null,
                    onSecondaryAction = if (requiresLogin) onRefresh else null,
                    modifier = Modifier.padding(top = topContentPadding, bottom = bottomContentPadding)
                )
            }

            state.topics.isEmpty() -> {
                EditorialEmptyState(
                    title = "当前版块暂无主题",
                    subtitle = "下拉刷新或切换其他版块看看北邮人社区正在讨论什么。",
                    actionLabel = stringResource(R.string.action_refresh),
                    onAction = onRefresh,
                    modifier = Modifier.padding(top = topContentPadding, bottom = bottomContentPadding)
                )
            }

            else -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(
                            top = topContentPadding,
                            bottom = bottomContentPadding + 84.dp
                        )
                    ) {
                        if (state.isFromCache) {
                            item(key = "cache_banner_${tab.key}") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f))
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = ByrIcons.CloudOff,
                                        contentDescription = "离线缓存",
                                        modifier = Modifier.size(14.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = "正在展示本地离线缓存 · 下拉可尝试刷新最新内容",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }

                        itemsIndexed(
                            items = state.topics,
                            key = { _, it -> "${tab.key}_${it.topicKey}" }
                        ) { index, topic ->
                            TopicSummaryCard(
                                topic = topic,
                                showDivider = index < state.topics.lastIndex,
                                onClick = { onTopicClick(topic) },
                                onNodeClick = { onNodeClick(topic.nodeName, topic.nodeTitle) },
                                onAuthorClick = onMemberClick
                            )
                        }

                        if (tab.isBoardTab && !state.isFromCache && (state.hasMorePages || state.isLoadingMore || state.loadMoreError != null || state.currentPage > 1)) {
                            item(key = "autoload_footer_${tab.key}") {
                                ListAutoLoadFooter(
                                    currentPage = state.currentPage,
                                    totalPages = state.totalPages,
                                    hasMorePages = state.hasMorePages,
                                    isLoadingMore = state.isLoadingMore,
                                    errorMessage = state.loadMoreError,
                                    onLoadMore = onLoadMore,
                                    onLoginClick = onLoginClick,
                                    testTagPrefix = "tab_${tab.key}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
