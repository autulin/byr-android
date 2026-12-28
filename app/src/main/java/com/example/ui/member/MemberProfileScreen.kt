package com.example.ui.member

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.MemberProfile
import com.example.ui.components.EditorialEmptyState
import com.example.ui.components.UserAvatar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberProfileScreen(
    viewModel: MemberProfileViewModel,
    isLoggedIn: Boolean,
    currentUsername: String,
    authRefreshSignal: Int = 0,
    onBack: () -> Unit,
    onLoginClick: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val displayUsername = state.profile?.username ?: state.username
    val isSelf = currentUsername.isNotBlank() && displayUsername.equals(currentUsername, ignoreCase = true)

    var lastHandledAuthSignal by rememberSaveable { mutableIntStateOf(authRefreshSignal) }
    LaunchedEffect(isLoggedIn, authRefreshSignal) {
        val authUpdated = authRefreshSignal != lastHandledAuthSignal
        if (authUpdated) {
            lastHandledAuthSignal = authRefreshSignal
            viewModel.loadProfile(isRefresh = true)
        } else if (isLoggedIn && state.profile == null && state.errorMessage != null && !state.isLoading) {
            viewModel.loadProfile(isRefresh = true)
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                windowInsets = WindowInsets(0),
                title = {
                    Text(
                        text = "@$displayUsername",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("member_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                actions = {
                    if (!isSelf && displayUsername.isNotBlank()) {
                        IconButton(
                            onClick = {
                                if (isLoggedIn) {
                                    viewModel.openMailComposer()
                                } else {
                                    onLoginClick()
                                }
                            },
                            modifier = Modifier.testTag("member_send_mail_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Email,
                                contentDescription = "发送站内信"
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "@$displayUsername 的北邮人论坛主页\nhttps://bbs.byr.cn/#!user/query/$displayUsername"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "分享北邮人论坛用户"))
                        },
                        modifier = Modifier.testTag("member_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "分享成员主页"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.loadProfile(isRefresh = true) },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                state.isLoading && state.profile == null -> {
                    MemberHeaderSkeleton(
                        username = state.username,
                        avatarUrl = state.initialAvatarUrl
                    )
                }

                state.profile == null && state.errorMessage != null -> {
                    val errMsg = state.errorMessage.orEmpty()
                    val needsLogin = errMsg.contains("登录") || errMsg.contains("权限")
                    EditorialEmptyState(
                        title = if (needsLogin) "需要登录查看用户资料" else "无法加载成员资料",
                        subtitle = errMsg,
                        actionLabel = if (needsLogin) {
                            stringResource(R.string.action_web_login)
                        } else {
                            stringResource(R.string.action_retry)
                        },
                        onAction = if (needsLogin) {
                            onLoginClick
                        } else {
                            { viewModel.loadProfile(isRefresh = true) }
                        },
                        secondaryActionLabel = if (needsLogin) stringResource(R.string.action_refresh) else null,
                        onSecondaryAction = if (needsLogin) {
                            { viewModel.loadProfile(isRefresh = true) }
                        } else {
                            null
                        }
                    )
                }

                state.profile != null -> {
                    val profile = state.profile!!
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            item(key = "member_header") {
                                MemberProfileCard(
                                    profile = profile,
                                    fallbackAvatarUrl = state.initialAvatarUrl,
                                    showSendMailButton = !isSelf,
                                    isLoggedIn = isLoggedIn,
                                    onSendMailClick = {
                                        if (isLoggedIn) viewModel.openMailComposer() else onLoginClick()
                                    },
                                    onOpenExternalUrl = { url ->
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showMailComposer) {
        ModalBottomSheet(
            onDismissRequest = viewModel::dismissMailComposer,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "发站内信给 @$displayUsername",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = state.mailTitle,
                    onValueChange = viewModel::updateMailTitle,
                    label = { Text("标题") },
                    placeholder = { Text("请输入站内信主题") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_mail_title_input")
                )
                OutlinedTextField(
                    value = state.mailContent,
                    onValueChange = viewModel::updateMailContent,
                    label = { Text("正文内容") },
                    placeholder = { Text("请输入想对 @$displayUsername 说的话…") },
                    minLines = 4,
                    maxLines = 8,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("member_mail_content_input")
                )
                Button(
                    onClick = viewModel::sendMail,
                    enabled = state.mailContent.isNotBlank() && !state.isSendingMail,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("member_mail_send_button")
                ) {
                    if (state.isSendingMail) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text("发送中…")
                    } else {
                        Text("发送站内信")
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberHeaderSkeleton(
    username: String,
    avatarUrl: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        UserAvatar(avatarUrl = avatarUrl, username = username, size = 54.dp)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = username,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "正在加载用户资料…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberProfileCard(
    profile: MemberProfile,
    fallbackAvatarUrl: String,
    showSendMailButton: Boolean,
    isLoggedIn: Boolean,
    onSendMailClick: () -> Unit,
    onOpenExternalUrl: (String) -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box {
                    UserAvatar(
                        avatarUrl = profile.avatarUrl.ifBlank { fallbackAvatarUrl },
                        username = profile.username,
                        size = 58.dp
                    )
                    if (profile.isOnline) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                                .padding(2.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = profile.username,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (profile.isOnline) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "在线",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val metaLine = listOf(profile.nickname, profile.level)
                        .filter { it.isNotBlank() && !it.equals(profile.username, ignoreCase = true) }
                        .joinToString(" · ")
                    if (metaLine.isNotBlank()) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (profile.lastLoginText.isNotBlank()) {
                Text(
                    text = profile.lastLoginText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            val stats = buildList {
                if (profile.life > 0) add("生命力" to profile.life.toString())
                if (profile.score > 0) add("积分" to profile.score.toString())
                if (profile.postCount > 0) add("发文数" to profile.postCount.toString())
            }
            if (stats.isNotEmpty()) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    stats.forEach { (label, value) ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = value,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            val badges = buildList {
                if (profile.gender.isNotBlank()) add(profile.gender)
                if (profile.astro.isNotBlank()) add(profile.astro)
                if (profile.lastLoginIp.isNotBlank()) add(profile.lastLoginIp)
            }

            if (badges.isNotEmpty() || profile.website.isNotBlank()) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    badges.forEach { badge ->
                        MemberMetaChip(label = badge)
                    }
                    if (profile.website.isNotBlank()) {
                        val cleanHost = profile.website
                            .removePrefix("https://")
                            .removePrefix("http://")
                            .trimEnd('/')
                        MemberMetaChip(
                            label = cleanHost,
                            onClick = { onOpenExternalUrl(profile.website) }
                        )
                    }
                }
            }

            if (showSendMailButton) {
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )
                OutlinedButton(
                    onClick = onSendMailClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("member_send_mail_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Email,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(if (isLoggedIn) "发站内信" else "登录后发站内信")
                }
            }
        }
    }
}

@Composable
private fun MemberMetaChip(
    label: String,
    onClick: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (onClick != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
