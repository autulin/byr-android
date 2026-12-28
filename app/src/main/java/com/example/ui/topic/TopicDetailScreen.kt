package com.example.ui.topic

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import com.example.ui.components.ByrIcons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.ReplySortMode
import com.example.data.model.TopicDetail
import com.example.data.model.TopicReply
import com.example.data.network.ByrHtmlParser
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.components.UserAvatar
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.rememberScrollChromeState
import com.example.ui.components.scrollHideBottomBar
import com.example.ui.components.scrollHideTopBar
import com.example.ui.theme.EditorialMonoFamily
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopicDetailScreen(
    viewModel: TopicDetailViewModel,
    isLoggedIn: Boolean,
    authRefreshSignal: Int = 0,
    onBack: () -> Unit,
    onNodeClick: (nodeName: String, nodeTitle: String) -> Unit,
    onMemberClick: (username: String, avatarUrl: String) -> Unit,
    onLoginClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current

    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }
    val chromeState = rememberScrollChromeState()
    val pullToRefreshState = rememberPullToRefreshState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    val defaultBottomBarPx = with(density) { 68.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    var bottomBarHeightPx by remember { mutableFloatStateOf(defaultBottomBarPx) }
    val topBarHeightDp = with(density) { topBarHeightPx.toDp() }
    val bottomBarHeightDp = with(density) { bottomBarHeightPx.toDp() }
    val isImeVisible = WindowInsets.ime.getBottom(density) > 0
    val shouldLockExpanded = state.detail == null || state.replyInput.isNotBlank() || isImeVisible

    LaunchedEffect(topBarHeightPx, shouldLockExpanded) {
        chromeState.updateMaxOffset(topBarHeightPx)
        chromeState.isLockedExpanded = shouldLockExpanded
        chromeState.isHeaderAreaExposedProvider = {
            listState.isHeaderAreaExposed(topBarHeightPx)
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            val needsAuthAction = msg.contains("登录") || msg.contains("验证")
            val result = snackbarHostState.showSnackbar(
                message = msg,
                actionLabel = if (needsAuthAction) "去登录" else null
            )
            viewModel.clearFeedback()
            if (result == SnackbarResult.ActionPerformed) {
                onLoginClick()
            }
        }
    }

    // Automatically reload the topic once the user completes web login and returns
    var lastHandledAuthSignal by rememberSaveable { mutableIntStateOf(authRefreshSignal) }
    LaunchedEffect(isLoggedIn, authRefreshSignal) {
        val authUpdated = authRefreshSignal != lastHandledAuthSignal
        if (authUpdated) {
            lastHandledAuthSignal = authRefreshSignal
            if (state.detail != null && state.loadNextPageError != null) {
                viewModel.loadNextPage()
            } else {
                viewModel.loadTopic(page = 1, isRefresh = true)
            }
        } else if (isLoggedIn && state.detail == null && state.errorMessage != null && !state.isLoading) {
            viewModel.loadTopic(page = 1, isRefresh = true)
        }
    }

    // Automatically load the next page when scrolling near the bottom of the thread
    LaunchedEffect(listState, state.hasMorePages, state.isLoadingNextPage, state.loadNextPageError) {
        if (!state.hasMorePages || state.isLoadingNextPage || state.loadNextPageError != null) return@LaunchedEffect
        snapshotFlow {
            val layoutInfo = listState.layoutInfo
            val totalItems = layoutInfo.totalItemsCount
            val lastVisibleIndex = layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            totalItems > 0 && lastVisibleIndex >= totalItems - 3
        }
            .distinctUntilChanged()
            .filter { it }
            .collect {
                viewModel.loadNextPage()
            }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .nestedScroll(chromeState.nestedScrollConnection)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadTopic(isRefresh = true) },
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullToRefreshState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = topBarHeightDp)
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            when {
                state.isLoading && state.detail == null -> {
                    TopicSkeletonList(
                        count = 4,
                        modifier = Modifier.padding(top = topBarHeightDp)
                    )
                }

                state.detail == null && state.errorMessage != null -> {
                    val errMsg = state.errorMessage.orEmpty()
                    val needsLogin = errMsg.contains("登录") || errMsg.contains("权限")
                    EditorialEmptyState(
                        title = if (needsLogin) "需要登录查看该主题" else "主题加载失败",
                        subtitle = errMsg,
                        actionLabel = if (needsLogin) {
                            stringResource(R.string.action_web_login)
                        } else {
                            stringResource(R.string.action_retry)
                        },
                        onAction = if (needsLogin) {
                            onLoginClick
                        } else {
                            { viewModel.loadTopic(isRefresh = true) }
                        },
                        secondaryActionLabel = if (needsLogin) stringResource(R.string.action_refresh) else null,
                        onSecondaryAction = if (needsLogin) {
                            { viewModel.loadTopic(page = 1, isRefresh = true) }
                        } else {
                            null
                        },
                        modifier = Modifier.padding(top = topBarHeightDp)
                    )
                }

                state.detail != null -> {
                    val detail = state.detail!!
                    val displayedReplies = state.displayedReplies
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 760.dp),
                            contentPadding = PaddingValues(
                                top = topBarHeightDp,
                                bottom = bottomBarHeightDp + 24.dp
                            )
                        ) {
                            if (detail.isFromCache) {
                                item(key = "offline_notice") {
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
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "当前正在阅读本地离线缓存",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            item(key = "topic_article") {
                                TopicArticleHeaderAndBody(
                                    detail = detail,
                                    onAuthorClick = {
                                        if (detail.author.isNotBlank()) {
                                            onMemberClick(detail.author, detail.avatarUrl)
                                        }
                                    },
                                    onLikeTopicClick = viewModel::likeTopic,
                                    onImageClick = { images, idx -> lightboxState = images to idx }
                                )
                            }

                            item(key = "replies_toolbar") {
                                RepliesControlToolbar(
                                    totalCount = detail.replies.size,
                                    loadedMaxPage = state.loadedMaxPage,
                                    totalPages = detail.totalPages,
                                    likedCount = state.likedReplyCount,
                                    onlyOp = state.onlyOp,
                                    sortMode = state.sortMode,
                                    hasAnyMentions = state.hasAnyMentions,
                                    onToggleOnlyOp = viewModel::toggleOnlyOp,
                                    onSelectSort = viewModel::setSortMode
                                )
                            }

                            if (displayedReplies.isEmpty()) {
                                item(key = "empty_replies") {
                                    Text(
                                        text = if (state.onlyOp) "楼主暂未在已加载页发表回复" else "暂无回复，来抢沙发吧",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 24.dp)
                                    )
                                }
                            } else {
                                val mentionCounts = state.replyMentionCounts
                                val hotIds = state.hotReplyIds
                                val isPopularMode = state.sortMode == ReplySortMode.POPULAR
                                itemsIndexed(displayedReplies, key = { _, item -> item.id }) { index, reply ->
                                    ReplyItemRow(
                                        reply = reply,
                                        isHighlighted = state.highlightedFloor == reply.floor,
                                        isPopularMode = isPopularMode,
                                        isHotReply = reply.id in hotIds,
                                        mentionCount = mentionCounts[reply.id] ?: 0,
                                        showDivider = index < displayedReplies.lastIndex,
                                        onQuoteClick = { viewModel.quoteReply(reply) },
                                        onLikeClick = { viewModel.likeReply(reply) },
                                        onAuthorClick = {
                                            if (reply.author.isNotBlank()) {
                                                onMemberClick(reply.author, reply.avatarUrl)
                                            }
                                        },
                                        onMentionClick = { username ->
                                            viewModel.openMentionConversation(reply, username)
                                        },
                                        onImageClick = { imgs, idx -> lightboxState = imgs to idx }
                                    )
                                }
                            }

                            if (detail.totalPages > 1) {
                                item(key = "auto_load_footer") {
                                    TopicAutoLoadFooter(
                                        loadedMaxPage = state.loadedMaxPage,
                                        totalPages = detail.totalPages,
                                        isLoadingNextPage = state.isLoadingNextPage,
                                        errorMessage = state.loadNextPageError,
                                        onLoadNextPage = viewModel::loadNextPage,
                                        onLoginClick = onLoginClick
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
                val nodeTitle = state.detail?.nodeTitle ?: state.initialNodeTitle
                val nodeName = state.detail?.nodeName.orEmpty()
                if (nodeTitle.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = nodeName.isNotBlank()) {
                                onNodeClick(nodeName, nodeTitle)
                            }
                    ) {
                        Text(
                            text = nodeTitle,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text("主题详情", style = MaterialTheme.typography.titleMedium)
                }
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("topic_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back)
                    )
                }
            },
            actions = {
                val detail = state.detail
                if (detail == null) {
                    IconButton(
                        onClick = { viewModel.loadTopic(page = 1, isRefresh = true) },
                        enabled = !state.isLoading,
                        modifier = Modifier.testTag("topic_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = stringResource(R.string.action_refresh)
                        )
                    }
                } else {
                    IconButton(
                        onClick = viewModel::toggleFavorite,
                        modifier = Modifier.testTag("topic_favorite_button")
                    ) {
                        Icon(
                            imageVector = if (detail.isFavorited) ByrIcons.BookmarkFilled else ByrIcons.BookmarkBorder,
                            contentDescription = if (detail.isFavorited) "取消收藏主题" else "收藏主题",
                            tint = if (detail.isFavorited) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = viewModel::likeTopic,
                        modifier = Modifier.testTag("topic_like_button")
                    ) {
                        Icon(
                            imageVector = if (detail.isLiked) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "点赞主题",
                            tint = if (detail.isLiked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            val shareUrl = "https://bbs.byr.cn/#!article/${detail.nodeName}/${detail.id}"
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "${detail.title}\n$shareUrl")
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "分享北邮人论坛主题"))
                        },
                        modifier = Modifier.testTag("topic_share_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = "分享主题")
                    }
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

        if (state.detail != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            bottomBarHeightPx = size.height.toFloat()
                        }
                    }
                    .scrollHideBottomBar(chromeState) { bottomBarHeightPx }
            ) {
                ReplyInputBar(
                    isLoggedIn = isLoggedIn,
                    replyInput = state.replyInput,
                    isSubmitting = state.isSubmittingReply,
                    onInputChange = viewModel::updateReplyInput,
                    onSend = viewModel::submitReply,
                    onLoginClick = onLoginClick
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(
                    bottom = if (state.detail != null) {
                        with(density) { (bottomBarHeightPx * (1f - chromeState.collapseFraction)).toDp() }
                    } else {
                        0.dp
                    }
                )
        )
    }

    // @Mention conversation tracking modal bottom sheet
    val conversation = state.conversation
    if (conversation != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissConversation,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = ByrIcons.Forum,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "对话追踪 · @${conversation.targetUsername}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

                if (conversation.threadReplies.isEmpty()) {
                    Text(
                        text = "未在当前页找到 @${conversation.targetUsername} 的关联楼层。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 420.dp)
                    ) {
                        itemsIndexed(conversation.threadReplies, key = { _, it -> "conv_${it.id}" }) { idx, r ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.dismissConversation()
                                        viewModel.highlightFloor(r.floor)
                                        val targetIdx = state.displayedReplies.indexOfFirst { it.floor == r.floor }
                                        if (targetIdx >= 0) {
                                            coroutineScope.launch {
                                                // Offset accounts for article + toolbar + optional offline notice
                                                val offset = 2 + if (state.detail?.isFromCache == true) 1 else 0
                                                listState.animateScrollToItem(offset + targetIdx)
                                            }
                                        }
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable(enabled = r.author.isNotBlank()) {
                                                viewModel.dismissConversation()
                                                onMemberClick(r.author, r.avatarUrl)
                                            }
                                            .padding(vertical = 2.dp)
                                    ) {
                                        UserAvatar(r.avatarUrl, r.author, size = 22.dp)
                                        Text(
                                            text = r.author,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (r.isOp) {
                                            OpBadge()
                                        }
                                    }
                                    Text(
                                        text = "#${r.floor} · 定位",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                val parsedConv = remember(r.id, r.contentPlain) {
                                    ByrHtmlParser.parseReplyQuoteContent(r.contentPlain)
                                }
                                Column(
                                    modifier = Modifier.padding(start = 28.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (parsedConv.quote != null) {
                                        ReplyQuoteCard(
                                            quote = parsedConv.quote,
                                            onAuthorClick = {
                                                if (parsedConv.quote.author.isNotBlank()) {
                                                    viewModel.dismissConversation()
                                                    onMemberClick(parsedConv.quote.author, "")
                                                }
                                            }
                                        )
                                    }
                                    if (parsedConv.mainText.isNotBlank()) {
                                        Text(
                                            text = parsedConv.mainText,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                            if (idx < conversation.threadReplies.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 44.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Zoomable fullscreen image lightbox
    val activeLightbox = lightboxState
    if (activeLightbox != null) {
        ImageLightboxDialog(
            imageUrls = activeLightbox.first,
            initialIndex = activeLightbox.second,
            onDismiss = { lightboxState = null }
        )
    }
}

@Composable
private fun TopicArticleHeaderAndBody(
    detail: TopicDetail,
    onAuthorClick: () -> Unit,
    onLikeTopicClick: () -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SelectionContainer {
            Text(
                text = detail.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (detail.author.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onAuthorClick)
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .testTag("topic_author_header")
                ) {
                    UserAvatar(detail.avatarUrl, detail.author, size = 24.dp)
                    Text(
                        text = detail.author,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OpBadge()
            }
            val meta = listOf(detail.createdText, detail.clicksText)
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            if (meta.isNotBlank()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (detail.likesCount > 0 || detail.isLiked) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(
                            if (detail.isLiked) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
                            }
                        )
                        .clickable(onClick = onLikeTopicClick)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                        .testTag("topic_op_likes_pill"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "主楼点赞数",
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Text(
                        text = detail.likesCount.coerceAtLeast(1).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (detail.isLiked) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }
                    )
                }
            }
        }

        if (detail.contentPlain.isNotBlank() || detail.contentImages.isNotEmpty()) {
            Spacer(modifier = Modifier.height(2.dp))
            FormattedContentBlock(
                text = detail.contentPlain,
                images = detail.contentImages,
                isReply = false,
                onImageClick = onImageClick
            )
        }
    }
}

@Composable
private fun FormattedContentBlock(
    text: String,
    images: List<String>,
    isReply: Boolean = false,
    onImageClick: (List<String>, Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(if (isReply) 6.dp else 8.dp)) {
        if (text.isNotBlank()) {
            val segments = remember(text) { splitCodeBlocks(text) }
            segments.forEach { (isCode, segment) ->
                if (isCode) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                text = segment,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = EditorialMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(if (isReply) 8.dp else 10.dp)
                            )
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = segment,
                            style = if (isReply) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (images.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(images) { index, url ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier
                                .size(
                                    width = if (isReply) 136.dp else 196.dp,
                                    height = if (isReply) 96.dp else 136.dp
                                )
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onImageClick(images, index) }
                                .testTag("topic_image_$index")
                        ) {
                            SubcomposeAsyncImage(
                                model = url,
                                contentDescription = "帖子内嵌图片，点击放大预览",
                                contentScale = ContentScale.Crop,
                                loading = {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    }
                                },
                                error = {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text(
                                            text = "图片加载失败",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
                if (images.size > 1) {
                    Text(
                        text = "共 ${images.size} 张图 · 点击预览可左右滑动切换",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

@Composable
private fun RepliesControlToolbar(
    totalCount: Int,
    loadedMaxPage: Int,
    totalPages: Int,
    likedCount: Int,
    onlyOp: Boolean,
    sortMode: ReplySortMode,
    hasAnyMentions: Boolean,
    onToggleOnlyOp: () -> Unit,
    onSelectSort: (ReplySortMode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
    ) {
        HorizontalDivider(
            thickness = 4.dp,
            color = MaterialTheme.colorScheme.surfaceContainerLow
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (totalPages > 1) "回复 $totalCount ($loadedMaxPage/${totalPages}页)" else "回复 $totalCount",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (likedCount > 0) {
                    Text(
                        text = "♥ $likedCount",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ReplySortMode.entries.forEach { mode ->
                    val selected = sortMode == mode
                    CompactTogglePill(
                        label = mode.label,
                        selected = selected,
                        onClick = { onSelectSort(mode) },
                        testTag = "reply_sort_${mode.name.lowercase()}"
                    )
                }

                Spacer(modifier = Modifier.size(2.dp))

                CompactTogglePill(
                    label = stringResource(R.string.only_op),
                    selected = onlyOp,
                    onClick = onToggleOnlyOp,
                    isAccent = true,
                    testTag = "filter_only_op"
                )
            }
        }

        val statusHint = when {
            sortMode == ReplySortMode.POPULAR && totalCount > 0 && likedCount == 0 && hasAnyMentions ->
                stringResource(R.string.notice_popular_by_mentions)
            sortMode == ReplySortMode.POPULAR && totalCount > 0 && likedCount == 0 ->
                stringResource(R.string.notice_popular_no_likes)
            else -> null
        }

        if (statusHint != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 16.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = statusHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

@Composable
private fun CompactTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    isAccent: Boolean = false,
    testTag: String
) {
    val bgColor = when {
        selected && isAccent -> MaterialTheme.colorScheme.tertiaryContainer
        selected -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
    }
    val textColor = when {
        selected && isAccent -> MaterialTheme.colorScheme.onTertiaryContainer
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bgColor,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = textColor,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplyItemRow(
    reply: TopicReply,
    isHighlighted: Boolean,
    isPopularMode: Boolean,
    isHotReply: Boolean,
    mentionCount: Int,
    showDivider: Boolean,
    onQuoteClick: () -> Unit,
    onLikeClick: () -> Unit,
    onAuthorClick: () -> Unit,
    onMentionClick: (String) -> Unit,
    onImageClick: (List<String>, Int) -> Unit
) {
    val highLikes = reply.likesCount >= 3
    val hasLikes = reply.likesCount > 0 || reply.isLiked
    val showHotAccent = isPopularMode && isHotReply
    val accentBarColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    val rowBg = when {
        isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        showHotAccent -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.background
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .then(
                if (showHotAccent) {
                    Modifier.drawBehind {
                        val stroke = 2.5.dp.toPx()
                        drawLine(
                            color = accentBarColor,
                            start = Offset(stroke / 2f, 4.dp.toPx()),
                            end = Offset(stroke / 2f, size.height - 4.dp.toPx()),
                            strokeWidth = stroke
                        )
                    }
                } else {
                    Modifier
                }
            )
            .testTag("reply_card_${reply.floor}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            UserAvatar(
                avatarUrl = reply.avatarUrl,
                username = reply.author,
                size = 26.dp,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clickable(enabled = reply.author.isNotBlank(), onClick = onAuthorClick)
                    .testTag("reply_avatar_${reply.floor}")
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Single-line compact header with inline floor, like, and quote actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 4.dp)
                    ) {
                        Text(
                            text = reply.author,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .clickable(enabled = reply.author.isNotBlank(), onClick = onAuthorClick)
                                .testTag("reply_author_${reply.floor}")
                        )
                        if (reply.isOp) {
                            OpBadge()
                        }
                        if (isHotReply && (isPopularMode || highLikes)) {
                            HotReplyBadge()
                        }
                        if (reply.timeText.isNotBlank()) {
                            Text(
                                text = reply.timeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "#${reply.floor}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1
                        )
                        if (isPopularMode && reply.likesCount == 0 && mentionCount > 0) {
                            Text(
                                text = "· ${mentionCount}提及",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val likePillBg = when {
                            reply.isLiked || highLikes -> MaterialTheme.colorScheme.tertiaryContainer
                            reply.likesCount > 0 -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.12f)
                            else -> MaterialTheme.colorScheme.background.copy(alpha = 0f)
                        }
                        val likeTint = if (hasLikes) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                        }
                        val likeTextColor = if (reply.isLiked || highLikes) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiary
                        }

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(likePillBg)
                                .clickable(onClick = onLikeClick)
                                .padding(
                                    horizontal = if (hasLikes) 7.dp else 6.dp,
                                    vertical = 3.dp
                                )
                                .testTag("reply_like_${reply.floor}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (hasLikes) {
                                    Icons.Filled.Favorite
                                } else {
                                    Icons.Outlined.FavoriteBorder
                                },
                                contentDescription = "点赞此回复",
                                modifier = Modifier.size(13.dp),
                                tint = likeTint
                            )
                            if (reply.likesCount > 0) {
                                Text(
                                    text = "${reply.likesCount}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = likeTextColor
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onQuoteClick)
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = ByrIcons.Reply,
                                contentDescription = "引用回复",
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                            )
                        }
                    }
                }

                val parsedContent = remember(reply.id, reply.contentPlain) {
                    ByrHtmlParser.parseReplyQuoteContent(reply.contentPlain)
                }

                if (parsedContent.quote != null) {
                    ReplyQuoteCard(
                        quote = parsedContent.quote,
                        onAuthorClick = {
                            if (parsedContent.quote.author.isNotBlank()) {
                                onMentionClick(parsedContent.quote.author)
                            }
                        },
                        modifier = Modifier.testTag("reply_quote_card_${reply.floor}")
                    )
                }

                if (parsedContent.mainText.isNotBlank() || reply.images.isNotEmpty()) {
                    FormattedContentBlock(
                        text = parsedContent.mainText,
                        images = reply.images,
                        isReply = true,
                        onImageClick = onImageClick
                    )
                }

                if (reply.mentionedUsers.isNotEmpty()) {
                    FlowRow(
                        modifier = Modifier.padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        reply.mentionedUsers.forEach { mentioned ->
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onMentionClick(mentioned) }
                                    .testTag("mention_chip_${reply.floor}_$mentioned")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = ByrIcons.AlternateEmail,
                                        contentDescription = null,
                                        modifier = Modifier.size(12.dp),
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Text(
                                        text = mentioned,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 52.dp),
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)
            )
        }
    }
}

@Composable
private fun OpBadge() {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.tertiaryContainer
    ) {
        Text(
            text = "楼主",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onTertiaryContainer,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp)
        )
    }
}

@Composable
private fun HotReplyBadge() {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)
    ) {
        Text(
            text = stringResource(R.string.badge_hot_reply),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.tertiary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 0.5.dp)
        )
    }
}

@Composable
private fun ReplyInputBar(
    isLoggedIn: Boolean,
    replyInput: String,
    isSubmitting: Boolean,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onLoginClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 3.dp,
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
    ) {
        if (!isLoggedIn) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onLoginClick)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "登录北邮人论坛账号即可参与回复与点赞",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "去登录",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = replyInput,
                    onValueChange = onInputChange,
                    placeholder = { Text(stringResource(R.string.reply_hint)) },
                    maxLines = 4,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reply_text_input")
                )

                IconButton(
                    onClick = onSend,
                    enabled = replyInput.isNotBlank() && !isSubmitting,
                    modifier = Modifier
                        .size(48.dp)
                        .background(
                            color = if (replyInput.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            shape = RoundedCornerShape(14.dp)
                        )
                        .testTag("reply_send_button")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.action_send_reply),
                            tint = if (replyInput.isNotBlank()) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReplyQuoteCard(
    quote: ByrHtmlParser.ReplyQuote,
    onAuthorClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember(quote) { mutableStateOf(false) }
    var isEllipsized by remember(quote) { mutableStateOf(false) }
    val accentColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)

    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .drawBehind {
                val barWidth = 3.dp.toPx()
                drawLine(
                    color = accentColor,
                    start = Offset(barWidth / 2f, 6.dp.toPx()),
                    end = Offset(barWidth / 2f, size.height - 6.dp.toPx()),
                    strokeWidth = barWidth
                )
            }
            .clickable(enabled = isEllipsized || expanded) { expanded = !expanded }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 11.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (quote.author.isNotBlank()) {
                val authorDisplay = if (quote.nickname.isNotBlank()) {
                    "引用 @${quote.author} (${quote.nickname})"
                } else {
                    "引用 @${quote.author}"
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = authorDisplay,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(onClick = onAuthorClick)
                            .padding(vertical = 1.dp)
                    )
                    if (isEllipsized || expanded) {
                        Text(
                            text = if (expanded) "收起" else "展开",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp)
                        )
                    }
                }
            }

            if (quote.content.isNotBlank()) {
                Text(
                    text = quote.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { result ->
                        if (!expanded) {
                            isEllipsized = result.hasVisualOverflow
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun TopicAutoLoadFooter(
    loadedMaxPage: Int,
    totalPages: Int,
    isLoadingNextPage: Boolean,
    errorMessage: String?,
    onLoadNextPage: () -> Unit,
    onLoginClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag("topic_autoload_footer"),
        contentAlignment = Alignment.Center
    ) {
        when {
            isLoadingNextPage -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "正在加载第 ${loadedMaxPage + 1} / $totalPages 页…",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            errorMessage != null -> {
                val needsLogin = errorMessage.contains("登录") || errorMessage.contains("权限")
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                    if (needsLogin) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = onLoginClick,
                                modifier = Modifier.testTag("topic_retry_next_page")
                            ) {
                                Text(stringResource(R.string.action_web_login))
                            }
                            TextButton(
                                onClick = onLoadNextPage,
                                modifier = Modifier.testTag("topic_refresh_next_page")
                            ) {
                                Text(stringResource(R.string.action_refresh))
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onLoadNextPage,
                            modifier = Modifier.testTag("topic_retry_next_page")
                        ) {
                            Text("重试加载第 ${loadedMaxPage + 1} 页")
                        }
                    }
                }
            }

            loadedMaxPage < totalPages -> {
                OutlinedButton(
                    onClick = onLoadNextPage,
                    modifier = Modifier.testTag("topic_load_next_page")
                ) {
                    Text("加载下一页 ($loadedMaxPage / $totalPages)")
                }
            }

            else -> {
                Text(
                    text = "— 已加载全部 $totalPages 页 —",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
    }
}

private fun splitCodeBlocks(input: String): List<Pair<Boolean, String>> {
    val result = mutableListOf<Pair<Boolean, String>>()
    val parts = input.split("```")
    parts.forEachIndexed { idx, part ->
        val trimmed = part.trim()
        if (trimmed.isNotEmpty()) {
            val isCode = idx % 2 == 1
            result.add(isCode to trimmed)
        }
    }
    return result
}
