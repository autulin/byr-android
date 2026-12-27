package com.example.ui.profile

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import com.example.BuildConfig
import com.example.ui.components.ByrIcons
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.SessionExpiryNotice
import com.example.data.model.ThemeMode
import com.example.data.model.UserSession
import com.example.ui.components.ScrollChromeState
import com.example.ui.components.UserAvatar
import com.example.ui.components.isHeaderAreaExposed
import com.example.ui.components.scrollHideTopBar
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel,
    chromeState: ScrollChromeState,
    isActive: Boolean = true,
    bottomContentPadding: Dp = 0.dp,
    onLoginClick: () -> Unit,
    onOpenOwnProfile: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val sessionExpiryNotice by viewModel.sessionExpiryNotice.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val history by viewModel.browseHistory.collectAsStateWithLifecycle()
    val favoriteTopics by viewModel.favoriteTopics.collectAsStateWithLifecycle()
    val favoriteNodes by viewModel.favoriteNodes.collectAsStateWithLifecycle()
    val cachedCount by viewModel.cachedTopicCount.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val density = LocalDensity.current

    val defaultTopBarPx = with(density) { 64.dp.toPx() }
    var topBarHeightPx by remember { mutableFloatStateOf(defaultTopBarPx) }
    val topBarHeightDp = with(density) { topBarHeightPx.toDp() }

    LaunchedEffect(isActive, topBarHeightPx) {
        if (isActive) {
            chromeState.updateMaxOffset(topBarHeightPx)
            chromeState.isLockedExpanded = false
            chromeState.isHeaderAreaExposedProvider = {
                listState.isHeaderAreaExposed(topBarHeightPx)
            }
        }
    }

    LaunchedEffect(isActive) {
        if (isActive) {
            viewModel.verifySessionOnForeground()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = topBarHeightDp + 16.dp,
                    bottom = bottomContentPadding + 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "account_card") {
                    AccountHeroCard(
                        session = session,
                        expiryNotice = sessionExpiryNotice,
                        onLoginClick = onLoginClick,
                        onOpenOwnProfile = onOpenOwnProfile,
                        onDismissExpiry = viewModel::dismissSessionExpiryNotice,
                        onLogoutClick = viewModel::logout
                    )
                }

                item(key = "messages_favorites_section") {
                    SectionCard(title = "消息与收藏") {
                        SettingsActionRow(
                            icon = ByrIcons.NotificationsActive,
                            title = stringResource(R.string.title_my_messages),
                            subtitle = if (!session.isLoggedIn) {
                                "登录后查看回复提醒、@我的与站内信"
                            } else if (session.unreadNotifications > 0) {
                                "有 ${session.unreadNotifications} 条未读提醒或新站内信"
                            } else {
                                "回复我的、@我的与站内信"
                            },
                            badgeCount = if (session.isLoggedIn) session.unreadNotifications else 0,
                            onClick = onOpenMessages,
                            testTag = "profile_messages_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsActionRow(
                            icon = ByrIcons.BookmarkBorder,
                            title = stringResource(R.string.title_my_favorites),
                            subtitle = if (session.isLoggedIn && favoriteTopics.isEmpty() && favoriteNodes.isEmpty()) {
                                "查看论坛云端同步及本地收藏的主题与版块"
                            } else if (session.isLoggedIn) {
                                "本地 ${favoriteTopics.size} 篇主题 · ${favoriteNodes.size} 个版块（点击同步论坛云端）"
                            } else {
                                "本地收藏 ${favoriteTopics.size} 篇主题 · ${favoriteNodes.size} 个版块（登录后可云端同步）"
                            },
                            onClick = onOpenFavorites,
                            testTag = "profile_favorites_row"
                        )
                    }
                }

                item(key = "reading_section") {
                    SectionCard(title = "阅读记录与离线缓存") {
                        SettingsActionRow(
                            icon = ByrIcons.History,
                            title = "浏览历史",
                            subtitle = "最近阅读的 ${history.size} 篇主题",
                            onClick = onOpenHistory,
                            testTag = "profile_history_row"
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsActionRow(
                            icon = ByrIcons.CleaningServices,
                            title = "清理离线缓存",
                            subtitle = "当前已缓存 $cachedCount 篇主题正文与回复（断网可读）",
                            onClick = viewModel::clearOfflineCache,
                            testTag = "profile_clear_cache_row"
                        )
                    }
                }

                item(key = "theme_section") {
                    SectionCard(title = "外观、暗黑模式与排版") {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = ByrIcons.DarkMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text("深浅色模式", style = MaterialTheme.typography.titleSmall)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = prefs.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(mode.label) },
                                        modifier = Modifier.testTag("theme_mode_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            SettingsToggleRow(
                                icon = ByrIcons.Palette,
                                title = "Material You 动态取色",
                                subtitle = "根据系统壁纸自动融合高雅阅读色板",
                                checked = prefs.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                                testTag = "switch_dynamic_color"
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        SettingsToggleRow(
                            icon = ByrIcons.DarkMode,
                            title = "纯黑 AMOLED 暗黑模式",
                            subtitle = "在深色模式下使用纯黑背景以降低 OLED 屏幕功耗",
                            checked = prefs.amoledDark,
                            onCheckedChange = viewModel::setAmoledDark,
                            testTag = "switch_amoled_dark"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = ByrIcons.FormatSize,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("阅读字号缩放", style = MaterialTheme.typography.titleSmall)
                                }
                                Text(
                                    text = "${(prefs.fontScale * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Slider(
                                value = prefs.fontScale,
                                onValueChange = { viewModel.setFontScale(it) },
                                valueRange = 0.85f..1.25f,
                                steps = 7,
                                modifier = Modifier.testTag("slider_font_scale")
                            )
                        }
                    }
                }

                item(key = "about_section") {
                    SectionCard(title = "关于") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("profile_version_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "北邮人论坛 (bbs.byr.cn) 原生阅读客户端",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.testTag("profile_version_text")
                            )
                        }
                    }
                }
            }
        }

        TopAppBar(
            windowInsets = WindowInsets(0),
            title = {
                Text(
                    text = stringResource(R.string.nav_profile),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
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
    }
}

@Composable
private fun AccountHeroCard(
    session: UserSession,
    expiryNotice: SessionExpiryNotice?,
    onLoginClick: () -> Unit,
    onOpenOwnProfile: () -> Unit,
    onDismissExpiry: () -> Unit,
    onLogoutClick: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (!session.isLoggedIn && expiryNotice != null) {
                MaterialTheme.colorScheme.error.copy(alpha = 0.6f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (!session.isLoggedIn) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (expiryNotice != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_session_expired_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = ByrIcons.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (expiryNotice.username.isNotBlank()) {
                                        "账号 @${expiryNotice.username} 登录已过期"
                                    } else {
                                        "北邮人论坛登录已过期"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Text(
                                    text = expiryNotice.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.9f)
                                )
                            }
                            TextButton(
                                onClick = onDismissExpiry,
                                modifier = Modifier.testTag("profile_dismiss_expiry_button")
                            ) {
                                Text(
                                    text = "忽略",
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
                Image(
                    painter = painterResource(id = R.drawable.img_editorial_hero_1796534929846),
                    contentDescription = stringResource(R.string.cd_hero_art),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7f)
                        .clip(MaterialTheme.shapes.medium)
                )
                Text(
                    text = if (expiryNotice != null) "重新登录你的北邮人论坛账号" else "登录你的北邮人论坛账号",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "通过 bbs.byr.cn 网页安全登录，解锁全站版块浏览、收藏版块同步、发帖、回复与点赞。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onLoginClick,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("profile_login_button")
                ) {
                    Text(if (expiryNotice != null) "重新网页登录" else "网页登录北邮人论坛")
                }
            }
        } else {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable(onClick = onOpenOwnProfile)
                        .padding(vertical = 4.dp)
                        .testTag("profile_own_member_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    UserAvatar(session.avatarUrl, session.username, size = 56.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = session.username,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (session.nickname.isNotBlank() && session.nickname != session.username) {
                            Text(
                                text = session.nickname,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        val stats = buildList {
                            if (session.level.isNotBlank()) add(session.level)
                            if (session.score > 0) add("积分 ${session.score}")
                            if (session.postCount > 0) add("发文 ${session.postCount}")
                            if (session.life > 0) add("生命力 ${session.life}")
                        }.joinToString(" · ")
                        if (stats.isNotBlank()) {
                            Text(
                                text = stats,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "查看我的论坛资料",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                OutlinedButton(
                    onClick = onLogoutClick,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_logout_button")
                ) {
                    Icon(
                        imageVector = ByrIcons.Logout,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text(stringResource(R.string.action_logout))
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp)
        )
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column { content() }
        }
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (badgeCount > 0) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.error
            ) {
                Text(
                    text = if (badgeCount > 99) "99+" else badgeCount.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onError,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}
