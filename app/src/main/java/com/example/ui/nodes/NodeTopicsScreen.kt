package com.example.ui.nodes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.TopicSummary
import com.example.ui.components.ByrIcons
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.ListAutoLoadFooter
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.TopicSummaryCard
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.rememberScrollChromeState
import com.example.ui.components.scrollHideFab
import com.example.ui.components.scrollHideTopBar
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeTopicsScreen(
    viewModel: NodeTopicsViewModel,
    isLoggedIn: Boolean = false,
    authRefreshSignal: Int = 0,
    onBack: () -> Unit,
    onTopicClick: (TopicSummary) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onCreateInNode: (nodeName: String, nodeTitle: String) -> Unit,
    onLoginClick: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val chromeState = rememberScrollChromeState()
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    val topBarHeightDp = with(density) { topBarHeightPx.toDp() }
    val fabSlideDistancePx = with(density) { 96.dp.toPx() }

    var lastHandledAuthSignal by rememberSaveable { mutableIntStateOf(authRefreshSignal) }
    LaunchedEffect(isLoggedIn, authRefreshSignal) {
        val authUpdated = authRefreshSignal != lastHandledAuthSignal
        if (authUpdated) {
            lastHandledAuthSignal = authRefreshSignal
            if (state.topics.isNotEmpty() && state.loadMoreError != null) {
                viewModel.loadNextPage()
            } else {
                viewModel.refresh()
            }
        } else if (isLoggedIn && state.topics.isEmpty() && !state.isLoading) {
            viewModel.refresh()
        }
    }

    LaunchedEffect(topBarHeightPx, state.topics.isEmpty()) {
        chromeState.updateMaxOffset(topBarHeightPx)
        chromeState.isLockedExpanded = state.topics.isEmpty()
        chromeState.isHeaderAreaExposedProvider = {
            listState.isHeaderAreaExposed(topBarHeightPx)
        }
    }

    var lastAutoLoadTopicCount by remember(state.nodeName) { mutableIntStateOf(-1) }

    LaunchedEffect(state.page, state.isLoading) {
        if (state.page <= 1 && !state.isLoadingMore) {
            lastAutoLoadTopicCount = -1
        }
    }

    LaunchedEffect(
        listState,
        state.hasMorePages,
        state.isLoading,
        state.isFromCache,
        state.loadMoreError,
        state.topics.size
    ) {
        if (!state.hasMorePages || state.isLoading || state.isFromCache || state.loadMoreError != null) {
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
                    viewModel.loadNextPage()
                }
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(chromeState.nestedScrollConnection)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isLoading && state.topics.isEmpty().not(),
            onRefresh = viewModel::refresh,
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = state.isLoading && state.topics.isNotEmpty(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarHeightDp)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.isLoading && state.topics.isEmpty() -> TopicSkeletonList(
                    modifier = Modifier.padding(top = topBarHeightDp)
                )
                state.topics.isEmpty() && state.errorMessage != null -> {
                    val errMsg = state.errorMessage.orEmpty()
                    val needsLogin = errMsg.contains("登录") || errMsg.contains("权限")
                    EditorialEmptyState(
                        title = if (needsLogin) "需要登录浏览该版块" else "无法获取版块帖子",
                        subtitle = errMsg,
                        actionLabel = if (needsLogin) {
                            stringResource(R.string.action_web_login)
                        } else {
                            stringResource(R.string.action_retry)
                        },
                        onAction = if (needsLogin) onLoginClick else viewModel::refresh,
                        secondaryActionLabel = if (needsLogin) stringResource(R.string.action_refresh) else null,
                        onSecondaryAction = if (needsLogin) viewModel::refresh else null,
                        modifier = Modifier.padding(top = topBarHeightDp)
                    )
                }
                state.topics.isEmpty() -> EditorialEmptyState(
                    title = "该版块暂无公开主题",
                    subtitle = if (isLoggedIn) {
                        "下拉即可重新同步该版块最新主题。"
                    } else {
                        "该版块可能需要登录北邮人论坛账号后才能浏览。"
                    },
                    actionLabel = if (isLoggedIn) {
                        stringResource(R.string.action_refresh)
                    } else {
                        stringResource(R.string.action_web_login)
                    },
                    onAction = if (isLoggedIn) viewModel::refresh else onLoginClick,
                    secondaryActionLabel = if (!isLoggedIn) stringResource(R.string.action_refresh) else null,
                    onSecondaryAction = if (!isLoggedIn) viewModel::refresh else null,
                    modifier = Modifier.padding(top = topBarHeightDp)
                )
                else -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp),
                            contentPadding = PaddingValues(top = topBarHeightDp, bottom = 84.dp)
                        ) {
                            itemsIndexed(state.topics, key = { _, it -> it.topicKey }) { index, topic ->
                                TopicSummaryCard(
                                    topic = topic,
                                    showDivider = index < state.topics.lastIndex,
                                    onClick = { onTopicClick(topic) },
                                    onAuthorClick = onMemberClick
                                )
                            }
                            if (!state.isFromCache && (state.hasMorePages || state.isLoadingMore || state.loadMoreError != null || state.page > 1)) {
                                item(key = "load_more") {
                                    ListAutoLoadFooter(
                                        currentPage = state.page,
                                        totalPages = state.totalPages,
                                        hasMorePages = state.hasMorePages,
                                        isLoadingMore = state.isLoadingMore,
                                        errorMessage = state.loadMoreError,
                                        onLoadMore = viewModel::loadNextPage,
                                        onLoginClick = onLoginClick,
                                        testTagPrefix = "node"
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                Column {
                    Text(
                        text = state.nodeTitle.ifBlank { state.nodeName },
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "/board/${state.nodeName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("node_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            actions = {
                IconButton(
                    onClick = viewModel::toggleFavorite,
                    modifier = Modifier.testTag("node_favorite_button")
                ) {
                    Icon(
                        imageVector = if (state.isFavorite) Icons.Filled.Star else ByrIcons.StarBorder,
                        contentDescription = if (state.isFavorite) "取消收藏" else "收藏版块",
                        tint = if (state.isFavorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            ),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .onSizeChanged { size ->
                    if (size.height > 0) {
                        topBarHeightPx = size.height.toFloat()
                    }
                }
                .scrollHideTopBar(chromeState) { topBarHeightPx }
                .background(MaterialTheme.colorScheme.background)
        )

        FloatingActionButton(
            onClick = { onCreateInNode(state.nodeName, state.nodeTitle) },
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .scrollHideFab(chromeState) { fabSlideDistancePx }
                .testTag("node_create_topic_fab")
        ) {
            Icon(Icons.Filled.Edit, contentDescription = "在此版块发帖")
        }
    }
}
