package com.example.ui.messages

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.model.ByrMailItem
import com.example.data.model.ByrMessageTab
import com.example.data.model.ByrReferItem
import com.example.ui.components.ByrIcons
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.TopicSkeletonList
import com.example.ui.topic.ImageLightboxDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesScreen(
    viewModel: MessagesViewModel,
    isLoggedIn: Boolean,
    onBack: () -> Unit,
    onLoginClick: () -> Unit,
    onTopicClick: (boardName: String, topicId: Int, title: String, boardTitle: String) -> Unit,
    onMemberClick: (username: String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var lightboxState by remember { mutableStateOf<Pair<List<String>, Int>?>(null) }

    LaunchedEffect(isLoggedIn) {
        if (isLoggedIn) {
            viewModel.ensureInitialLoad(isLoggedIn = true)
        }
    }

    LaunchedEffect(state.feedbackMessage) {
        val msg = state.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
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
                        text = stringResource(R.string.title_my_messages),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("messages_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    if (isLoggedIn && state.selectedTab != ByrMessageTab.MAIL && state.currentRefers.isNotEmpty()) {
                        TextButton(
                            enabled = !state.isMarkingAllRead,
                            onClick = viewModel::markAllCurrentTabRead,
                            modifier = Modifier.testTag("messages_mark_all_read_button")
                        ) {
                            if (state.isMarkingAllRead) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("全部已读")
                            }
                        }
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
                selectedTabIndex = ByrMessageTab.entries.indexOf(state.selectedTab),
                containerColor = MaterialTheme.colorScheme.background
            ) {
                ByrMessageTab.entries.forEach { tab ->
                    val selected = state.selectedTab == tab
                    Tab(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab, isLoggedIn) },
                        text = {
                            Text(
                                text = tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                            )
                        },
                        modifier = Modifier.testTag("messages_tab_${tab.apiType}")
                    )
                }
            }

            if (!isLoggedIn) {
                EditorialEmptyState(
                    title = "登录查看我的消息",
                    subtitle = "登录北邮人论坛账号后，可查看回复提醒、@我的以及站内信。",
                    actionLabel = stringResource(R.string.action_web_login),
                    onAction = onLoginClick
                )
            } else {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refreshCurrentTab,
                    modifier = Modifier.fillMaxSize()
                ) {
                    val isCurrentEmpty = if (state.selectedTab == ByrMessageTab.MAIL) {
                        state.mailItems.isEmpty()
                    } else {
                        state.currentRefers.isEmpty()
                    }

                    when {
                        state.isLoading && isCurrentEmpty -> {
                            TopicSkeletonList(count = 6)
                        }

                        state.errorMessage != null && isCurrentEmpty -> {
                            val errMsg = state.errorMessage.orEmpty()
                            val needsLogin = errMsg.contains("登录")
                            EditorialEmptyState(
                                title = "无法加载${state.selectedTab.label}",
                                subtitle = errMsg,
                                actionLabel = if (needsLogin) stringResource(R.string.action_web_login) else stringResource(R.string.action_retry),
                                onAction = if (needsLogin) onLoginClick else viewModel::refreshCurrentTab
                            )
                        }

                        isCurrentEmpty -> {
                            val emptyTitle = when (state.selectedTab) {
                                ByrMessageTab.REPLY -> "暂无回复提醒"
                                ByrMessageTab.AT -> "暂无 @我的 消息"
                                ByrMessageTab.MAIL -> "收件箱暂无站内信"
                            }
                            EditorialEmptyState(
                                title = emptyTitle,
                                subtitle = "下拉即可重新同步北邮人论坛最新消息。",
                                actionLabel = stringResource(R.string.action_refresh),
                                onAction = viewModel::refreshCurrentTab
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
                                    if (state.selectedTab == ByrMessageTab.MAIL) {
                                        itemsIndexed(
                                            items = state.mailItems,
                                            key = { _, item -> "mail_${item.index}" }
                                        ) { index, mail ->
                                            MailInboxRow(
                                                mail = mail,
                                                onClick = { viewModel.openMail(mail) },
                                                onSenderClick = {
                                                    if (mail.sender.isNotBlank()) onMemberClick(mail.sender)
                                                }
                                            )
                                            if (index < state.mailItems.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(horizontal = 16.dp),
                                                    thickness = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = state.currentRefers,
                                            key = { idx, item -> "refer_${item.type}_${item.index}_${item.topicId}_$idx" }
                                        ) { index, item ->
                                            ReferMessageRow(
                                                tab = state.selectedTab,
                                                item = item,
                                                onClick = {
                                                    viewModel.openReferItem(item, onTopicClick)
                                                },
                                                onAuthorClick = {
                                                    if (item.fromUser.isNotBlank()) onMemberClick(item.fromUser)
                                                }
                                            )
                                            if (index < state.currentRefers.lastIndex) {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(horizontal = 16.dp),
                                                    thickness = 0.5.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                                )
                                            }
                                        }
                                    }

                                    if (state.currentHasNext) {
                                        item(key = "load_more") {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(vertical = 16.dp),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                OutlinedButton(
                                                    enabled = !state.isLoadingMore,
                                                    onClick = viewModel::loadNextPage,
                                                    modifier = Modifier.testTag("messages_load_more_button")
                                                ) {
                                                    if (state.isLoadingMore) {
                                                        CircularProgressIndicator(
                                                            modifier = Modifier.size(16.dp),
                                                            strokeWidth = 2.dp
                                                        )
                                                    } else {
                                                        Text("加载下一页")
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
        }
    }

    val mailPreview = state.selectedMailPreview
    if (mailPreview != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissMailDetail,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            val detail = state.activeMailDetail
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = detail?.title ?: mailPreview.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val sender = detail?.sender.orEmpty().ifBlank { mailPreview.sender }
                    if (sender.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    viewModel.dismissMailDetail()
                                    onMemberClick(sender)
                                }
                        ) {
                            Text(
                                text = "发件人: $sender",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    val time = detail?.timeText.orEmpty().ifBlank { mailPreview.timeText }
                    if (time.isNotBlank()) {
                        Text(
                            text = time,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                when {
                    state.isLoadingMailDetail -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    state.mailDetailError != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = state.mailDetailError.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(onClick = { viewModel.openMail(mailPreview) }) {
                                Text(stringResource(R.string.action_retry))
                            }
                        }
                    }

                    detail != null -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            SelectionContainer {
                                Text(
                                    text = detail.contentPlain.ifBlank { "（无正文内容）" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (detail.images.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    itemsIndexed(detail.images) { idx, url ->
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier
                                                .size(width = 160.dp, height = 112.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { lightboxState = detail.images to idx }
                                        ) {
                                            SubcomposeAsyncImage(
                                                model = url,
                                                contentDescription = "站内信图片，点击放大预览",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        val replyRecipient = detail.sender.ifBlank { mailPreview.sender }.trim()
                        if (replyRecipient.isNotBlank() && !replyRecipient.equals("deliver", ignoreCase = true)) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = state.mailReplyInput,
                                    onValueChange = viewModel::updateMailReplyInput,
                                    placeholder = { Text("回复 @$replyRecipient 的站内信…") },
                                    maxLines = 4,
                                    shape = MaterialTheme.shapes.large,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("mail_reply_input")
                                )
                                IconButton(
                                    onClick = viewModel::submitMailReply,
                                    enabled = state.mailReplyInput.isNotBlank() && !state.isSendingMailReply,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .background(
                                            color = if (state.mailReplyInput.isNotBlank()) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            },
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .testTag("mail_reply_send_button")
                                ) {
                                    if (state.isSendingMailReply) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "发送回复站内信",
                                            tint = if (state.mailReplyInput.isNotBlank()) {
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
            }
        }
    }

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
private fun ReferMessageRow(
    tab: ByrMessageTab,
    item: ByrReferItem,
    onClick: () -> Unit,
    onAuthorClick: () -> Unit
) {
    val actionIcon = when (tab) {
        ByrMessageTab.REPLY -> ByrIcons.Reply
        ByrMessageTab.AT -> ByrIcons.AlternateEmail
        ByrMessageTab.MAIL -> Icons.Outlined.Email
    }
    val actionDesc = when (tab) {
        ByrMessageTab.REPLY -> "回复了主题"
        ByrMessageTab.AT -> "在主题中 @了你"
        ByrMessageTab.MAIL -> "发来站内信"
    }
    val rowBg = if (item.isUnread) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
    } else {
        MaterialTheme.colorScheme.background
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("refer_item_${item.type}_${item.topicId}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (item.isUnread) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }
            Icon(
                imageVector = actionIcon,
                contentDescription = null,
                tint = if (item.isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
            if (item.fromUser.isNotBlank()) {
                Text(
                    text = item.fromUser,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable(onClick = onAuthorClick)
                )
            }
            Text(
                text = actionDesc,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (item.timeText.isNotBlank()) {
                Text(
                    text = item.timeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (item.isUnread) FontWeight.Bold else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (item.boardTitle.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Text(
                    text = item.boardTitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

@Composable
private fun MailInboxRow(
    mail: ByrMailItem,
    onClick: () -> Unit,
    onSenderClick: () -> Unit
) {
    val rowBg = if (mail.isUnread) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f)
    } else {
        MaterialTheme.colorScheme.background
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("mail_item_${mail.index}"),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (mail.isUnread) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (mail.isUnread) Icons.Filled.Email else Icons.Outlined.Email,
                contentDescription = if (mail.isUnread) "未读站内信" else "已读站内信",
                tint = if (mail.isUnread) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (mail.isUnread) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = mail.sender.ifBlank { "站内信" },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable(enabled = mail.sender.isNotBlank(), onClick = onSenderClick)
                    )
                }
                if (mail.timeText.isNotBlank()) {
                    Text(
                        text = mail.timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = mail.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (mail.isUnread) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
