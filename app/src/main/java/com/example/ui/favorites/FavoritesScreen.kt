package com.example.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.FavoriteBoardItem
import com.example.data.model.FavoriteTopicItem
import com.example.ui.components.ByrIcons
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    viewModel: FavoritesViewModel,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onLoginClick: () -> Unit,
    onTopicClick: (boardName: String, topicId: Int, title: String, boardTitle: String) -> Unit,
    onBoardClick: (boardName: String, boardTitle: String) -> Unit
) {
    val favoriteTopics by viewModel.favoriteTopics.collectAsStateWithLifecycle()
    val favoriteBoards by viewModel.favoriteBoards.collectAsStateWithLifecycle()
    val isLoadingTopics by viewModel.isLoadingTopics.collectAsStateWithLifecycle()
    val isRefreshingTopics by viewModel.isRefreshingTopics.collectAsStateWithLifecycle()
    val isLoadingMoreTopics by viewModel.isLoadingMoreTopics.collectAsStateWithLifecycle()
    val hasNextRemoteTopicsPage by viewModel.hasNextRemoteTopicsPage.collectAsStateWithLifecycle()
    val remoteTopicsError by viewModel.remoteTopicsError.collectAsStateWithLifecycle()
    val isLoadingBoards by viewModel.isLoadingBoards.collectAsStateWithLifecycle()
    val isRefreshingBoards by viewModel.isRefreshingBoards.collectAsStateWithLifecycle()
    val remoteBoardsError by viewModel.remoteBoardsError.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    LaunchedEffect(isLoggedIn) {
        viewModel.ensureSynced(isLoggedIn)
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        text = stringResource(R.string.title_my_favorites),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("favorites_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.background
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = "收藏主题 (${favoriteTopics.size})",
                            fontWeight = if (selectedTab == 0) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("favorites_tab_topics")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            text = "收藏版块 (${favoriteBoards.size})",
                            fontWeight = if (selectedTab == 1) FontWeight.SemiBold else FontWeight.Medium
                        )
                    },
                    modifier = Modifier.testTag("favorites_tab_boards")
                )
            }

            if (selectedTab == 0) {
                PullToRefreshBox(
                    isRefreshing = isRefreshingTopics,
                    onRefresh = { viewModel.refreshRemoteTopics(isUserRefresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    when {
                        isLoadingTopics && favoriteTopics.isEmpty() -> {
                            TopicSkeletonList(count = 5)
                        }
                        favoriteTopics.isEmpty() && remoteTopicsError != null -> {
                            val needsLogin = remoteTopicsError?.contains("登录") == true
                            EditorialEmptyState(
                                title = "同步收藏主题失败",
                                subtitle = remoteTopicsError.orEmpty(),
                                actionLabel = if (needsLogin) {
                                    stringResource(R.string.action_web_login)
                                } else {
                                    stringResource(R.string.action_retry)
                                },
                                onAction = if (needsLogin) {
                                    onLoginClick
                                } else {
                                    { viewModel.refreshRemoteTopics(isUserRefresh = true) }
                                }
                            )
                        }
                        favoriteTopics.isEmpty() -> {
                            EditorialEmptyState(
                                title = "暂无收藏的主题",
                                subtitle = if (isLoggedIn) {
                                    "当前未获取到论坛收藏主题；下拉可重新从 bbs.byr.cn 同步，或在帖子详情页点击右上角书签收藏。"
                                } else {
                                    "在主题详情页点击右上角书签即可本地收藏，登录北邮人账号后将自动同步论坛收藏夹。"
                                },
                                actionLabel = if (isLoggedIn) {
                                    stringResource(R.string.action_refresh)
                                } else {
                                    stringResource(R.string.action_web_login)
                                },
                                onAction = if (isLoggedIn) {
                                    { viewModel.refreshRemoteTopics(isUserRefresh = true) }
                                } else {
                                    onLoginClick
                                }
                            )
                        }
                        else -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 760.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp)
                                ) {
                                    itemsIndexed(
                                        items = favoriteTopics,
                                        key = { _, item -> item.topicKey.lowercase() }
                                    ) { index, item ->
                                        FavoriteTopicRow(
                                            item = item,
                                            onClick = {
                                                onTopicClick(
                                                    item.boardName,
                                                    item.topicId,
                                                    item.title,
                                                    item.boardTitle
                                                )
                                            },
                                            onRemove = { viewModel.removeFavoriteTopic(item) }
                                        )
                                        if (index < favoriteTopics.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            )
                                        }
                                    }
                                    if (hasNextRemoteTopicsPage) {
                                        item(key = "favorites_topics_load_more") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 16.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                OutlinedButton(
                                                    onClick = viewModel::loadMoreRemoteTopics,
                                                    enabled = !isLoadingMoreTopics,
                                                    modifier = Modifier.testTag("favorites_topics_load_more")
                                                ) {
                                                    if (isLoadingMoreTopics) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                        Spacer(modifier = Modifier.size(8.dp))
                                                    }
                                                    Text(if (isLoadingMoreTopics) "加载中..." else "加载下一页")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = isRefreshingBoards,
                    onRefresh = { viewModel.refreshRemoteBoards(isUserRefresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    when {
                        isLoadingBoards && favoriteBoards.isEmpty() -> {
                            TopicSkeletonList(count = 5)
                        }
                        favoriteBoards.isEmpty() && remoteBoardsError != null -> {
                            val needsLogin = remoteBoardsError?.contains("登录") == true
                            EditorialEmptyState(
                                title = "同步收藏版块失败",
                                subtitle = remoteBoardsError.orEmpty(),
                                actionLabel = if (needsLogin) {
                                    stringResource(R.string.action_web_login)
                                } else {
                                    stringResource(R.string.action_retry)
                                },
                                onAction = if (needsLogin) {
                                    onLoginClick
                                } else {
                                    { viewModel.refreshRemoteBoards(isUserRefresh = true) }
                                }
                            )
                        }
                        favoriteBoards.isEmpty() -> {
                            EditorialEmptyState(
                                title = "暂无收藏的版块",
                                subtitle = if (isLoggedIn) {
                                    "当前未获取到论坛收藏版块；下拉可重新从 bbs.byr.cn 同步，或在「版块」页点亮星标添加本地收藏。"
                                } else {
                                    "在「版块」页点亮星标可添加本地收藏，登录账号后还可自动同步论坛收藏版块。"
                                },
                                actionLabel = if (isLoggedIn) {
                                    stringResource(R.string.action_refresh)
                                } else {
                                    stringResource(R.string.action_web_login)
                                },
                                onAction = if (isLoggedIn) {
                                    { viewModel.refreshRemoteBoards(isUserRefresh = true) }
                                } else {
                                    onLoginClick
                                }
                            )
                        }
                        else -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 760.dp),
                                    contentPadding = PaddingValues(bottom = 24.dp)
                                ) {
                                    itemsIndexed(
                                        items = favoriteBoards,
                                        key = { _, item -> item.name.lowercase() }
                                    ) { index, board ->
                                        FavoriteBoardRow(
                                            board = board,
                                            onClick = { onBoardClick(board.name, board.title) },
                                            onRemove = { viewModel.removeFavoriteBoard(board) }
                                        )
                                        if (index < favoriteBoards.lastIndex) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoriteTopicRow(
    item: FavoriteTopicItem,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("favorite_topic_${item.topicId}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (item.boardTitle.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = item.boardTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                if (item.isRemoteSynced) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "论坛同步",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                val meta = buildList {
                    if (item.author.isNotBlank()) add(item.author)
                    if (item.timeText.isNotBlank()) add(item.timeText)
                }.joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier.testTag("favorite_topic_remove_${item.topicId}")
        ) {
            Icon(
                imageVector = ByrIcons.DeleteOutline,
                contentDescription = "取消收藏该主题",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FavoriteBoardRow(
    board: FavoriteBoardItem,
    onClick: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp)
            .testTag("favorite_board_${board.name}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = ByrIcons.Tag,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = board.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (board.isRemoteSynced) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = "论坛同步",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = board.name,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onRemove,
            modifier = Modifier.testTag("favorite_board_remove_${board.name}")
        ) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = "取消收藏版块",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
