package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import android.webkit.CookieManager
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.data.network.NetworkClient
import com.example.data.network.PersistentCookieJar
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import com.example.data.network.ByrHtmlParser
import com.example.di.AppContainer
import com.example.ui.auth.AuthViewModel
import com.example.ui.auth.WebLoginScreen
import com.example.ui.components.ByrIcons
import com.example.ui.components.rememberScrollChromeState
import com.example.ui.components.scrollHideBottomBar
import com.example.ui.compose.CreateTopicScreen
import com.example.ui.compose.CreateTopicViewModel
import com.example.ui.favorites.FavoritesScreen
import com.example.ui.favorites.FavoritesViewModel
import com.example.ui.feed.ExploreScreen
import com.example.ui.feed.FeedViewModel
import com.example.ui.member.MemberProfileScreen
import com.example.ui.member.MemberProfileViewModel
import com.example.ui.messages.MessagesScreen
import com.example.ui.messages.MessagesViewModel
import com.example.ui.navigation.BrowseHistoryRoute
import com.example.ui.navigation.ByrDeepLink
import com.example.ui.navigation.CreateTopicRoute
import com.example.ui.navigation.ExploreRoute
import com.example.ui.navigation.FavoritesRoute
import com.example.ui.navigation.MemberProfileRoute
import com.example.ui.navigation.MessagesRoute
import com.example.ui.navigation.NodeTopicsRoute
import com.example.ui.navigation.NodesRoute
import com.example.ui.navigation.ProfileRoute
import com.example.ui.navigation.TopicDetailRoute
import com.example.ui.navigation.WebLoginRoute
import com.example.ui.nodes.NodeTopicsScreen
import com.example.ui.nodes.NodeTopicsViewModel
import com.example.ui.nodes.NodesScreen
import com.example.ui.nodes.NodesViewModel
import com.example.ui.profile.BrowseHistoryScreen
import com.example.ui.profile.ProfileScreen
import com.example.ui.profile.ProfileViewModel
import com.example.ui.topic.TopicDetailScreen
import com.example.ui.topic.TopicDetailViewModel

private data class TopLevelNavItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun ByrReaderApp(
    container: AppContainer,
    pendingDeepLink: ByrDeepLink? = null,
    onDeepLinkConsumed: () -> Unit = {}
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        when (link) {
            is ByrDeepLink.Topic -> {
                navController.navigate(
                    TopicDetailRoute(
                        boardName = link.boardName,
                        topicId = link.topicId,
                        initialNodeTitle = ByrHtmlParser.resolveBoardTitle(link.boardName)
                    )
                ) {
                    launchSingleTop = true
                }
            }
            is ByrDeepLink.Board -> {
                navController.navigate(
                    NodeTopicsRoute(
                        nodeName = link.boardName,
                        nodeTitle = ByrHtmlParser.resolveBoardTitle(link.boardName)
                    )
                ) {
                    launchSingleTop = true
                }
            }
            is ByrDeepLink.Member -> {
                navController.navigate(MemberProfileRoute(username = link.username)) {
                    launchSingleTop = true
                }
            }
        }
        onDeepLinkConsumed()
    }

    val feedViewModel: FeedViewModel = viewModel(
        factory = FeedViewModel.factory(
            topicRepository = container.topicRepository,
            preferencesRepository = container.preferencesRepository
        )
    )
    val nodesViewModel: NodesViewModel = viewModel(
        factory = NodesViewModel.factory(container.topicRepository)
    )
    val profileViewModel: ProfileViewModel = viewModel(
        factory = ProfileViewModel.factory(
            authRepository = container.authRepository,
            topicRepository = container.topicRepository,
            preferencesRepository = container.preferencesRepository
        )
    )

    val session by profileViewModel.session.collectAsStateWithLifecycle()
    val sessionExpiryNotice by profileViewModel.sessionExpiryNotice.collectAsStateWithLifecycle()
    val toastMessage by profileViewModel.toastMessage.collectAsStateWithLifecycle()
    var dismissedExpiryDialogAt by rememberSaveable { mutableLongStateOf(0L) }
    var loginSuccessVersion by rememberSaveable { mutableIntStateOf(0) }
    val appScope = rememberCoroutineScope()

    fun openWebLogin() {
        navController.navigate(WebLoginRoute) {
            launchSingleTop = true
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                profileViewModel.verifySessionOnForeground()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            profileViewModel.consumeToast()
        }
    }

    val topLevelItems = remember {
        listOf(
            TopLevelNavItem(ExploreRoute, R.string.nav_explore, ByrIcons.ExploreFilled, ByrIcons.ExploreOutlined, "nav_explore"),
            TopLevelNavItem(NodesRoute, R.string.nav_nodes, ByrIcons.GridViewFilled, ByrIcons.GridViewOutlined, "nav_nodes"),
            TopLevelNavItem(ProfileRoute, R.string.nav_profile, Icons.Filled.Person, Icons.Outlined.Person, "nav_profile")
        )
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isTopLevel = currentDestination?.let { dest ->
        dest.hasRoute<ExploreRoute>() ||
            dest.hasRoute<NodesRoute>() ||
            dest.hasRoute<ProfileRoute>()
    } ?: true

    val chromeState = rememberScrollChromeState()

    LaunchedEffect(currentDestination?.route) {
        chromeState.isLockedExpanded = false
        chromeState.isHeaderAreaExposedProvider = { false }
        chromeState.expand(animate = true)
    }

    fun navigateTopLevel(route: Any) {
        chromeState.expand(animate = true)
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val navBarsBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val defaultBottomBarPx = with(density) { 80.dp.toPx() } + navBarsBottomPx
    var measuredBottomBarPx by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
    ) {
        val useNavRail = maxWidth >= 600.dp
        val showBottomNav = isTopLevel && !useNavRail
        val effectiveBottomBarPx = if (measuredBottomBarPx > 0.5f) measuredBottomBarPx else defaultBottomBarPx
        val bottomOverlayPaddingDp = if (showBottomNav) {
            with(density) { effectiveBottomBarPx.toDp() }
        } else {
            0.dp
        }

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing
        ) { innerPadding ->
            val appliedPadding = if (showBottomNav) {
                PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding(),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                    bottom = 0.dp
                )
            } else {
                innerPadding
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(appliedPadding)
                    .consumeWindowInsets(appliedPadding)
                    .then(if (isTopLevel) Modifier.nestedScroll(chromeState.nestedScrollConnection) else Modifier)
            ) {
                if (isTopLevel && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        topLevelItems.forEach { item ->
                            val selected = currentDestination?.hasRoute(item.route::class) == true
                            val showExpiredBadge = item.route == ProfileRoute && sessionExpiryNotice != null && !session.isLoggedIn
                            val unreadCount = if (item.route == ProfileRoute && session.isLoggedIn) session.unreadNotifications else 0
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            when {
                                                showExpiredBadge -> {
                                                    Badge(containerColor = MaterialTheme.colorScheme.error)
                                                }
                                                unreadCount > 0 -> {
                                                    Badge(containerColor = MaterialTheme.colorScheme.error) {
                                                        Text(if (unreadCount > 99) "99+" else unreadCount.toString())
                                                    }
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = ExploreRoute
                    ) {
                        composable<ExploreRoute> {
                            ExploreScreen(
                                viewModel = feedViewModel,
                                session = session,
                                authRefreshSignal = loginSuccessVersion,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<ExploreRoute>() ?: true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onTopicClick = { topic ->
                                    navController.navigate(
                                        TopicDetailRoute(topic.nodeName, topic.id, topic.title, topic.nodeTitle)
                                    )
                                },
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                },
                                onCreateTopicClick = {
                                    navController.navigate(CreateTopicRoute())
                                },
                                onLoginClick = ::openWebLogin
                            )
                        }

                        composable<NodesRoute> {
                            NodesScreen(
                                viewModel = nodesViewModel,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<NodesRoute>() == true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                }
                            )
                        }

                        composable<ProfileRoute> {
                            ProfileScreen(
                                viewModel = profileViewModel,
                                chromeState = chromeState,
                                isActive = currentDestination?.hasRoute<ProfileRoute>() == true,
                                bottomContentPadding = bottomOverlayPaddingDp,
                                onLoginClick = ::openWebLogin,
                                onOpenOwnProfile = {
                                    if (session.isLoggedIn && session.username.isNotBlank()) {
                                        navController.navigate(MemberProfileRoute(session.username, session.avatarUrl))
                                    }
                                },
                                onOpenMessages = { navController.navigate(MessagesRoute) },
                                onOpenFavorites = { navController.navigate(FavoritesRoute) },
                                onOpenHistory = { navController.navigate(BrowseHistoryRoute) }
                            )
                        }

                        composable<TopicDetailRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<TopicDetailRoute>()
                            val detailViewModel: TopicDetailViewModel = viewModel(
                                key = "topic_${route.boardName}_${route.topicId}",
                                factory = TopicDetailViewModel.factory(
                                    boardName = route.boardName,
                                    topicId = route.topicId,
                                    initialTitle = route.initialTitle,
                                    initialNodeTitle = route.initialNodeTitle,
                                    repo = container.topicRepository
                                )
                            )
                            TopicDetailScreen(
                                viewModel = detailViewModel,
                                isLoggedIn = session.isLoggedIn,
                                authRefreshSignal = loginSuccessVersion,
                                onBack = { navController.popBackStack() },
                                onNodeClick = { name, title ->
                                    navController.navigate(NodeTopicsRoute(name, title))
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                },
                                onLoginClick = ::openWebLogin
                            )
                        }

                        composable<NodeTopicsRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<NodeTopicsRoute>()
                            val nodeTopicsViewModel: NodeTopicsViewModel = viewModel(
                                key = "node_${route.nodeName}",
                                factory = NodeTopicsViewModel.factory(
                                    nodeName = route.nodeName,
                                    nodeTitle = route.nodeTitle,
                                    repo = container.topicRepository
                                )
                            )
                            NodeTopicsScreen(
                                viewModel = nodeTopicsViewModel,
                                isLoggedIn = session.isLoggedIn,
                                authRefreshSignal = loginSuccessVersion,
                                onBack = { navController.popBackStack() },
                                onTopicClick = { topic ->
                                    navController.navigate(
                                        TopicDetailRoute(
                                            boardName = topic.nodeName.ifBlank { route.nodeName },
                                            topicId = topic.id,
                                            initialTitle = topic.title,
                                            initialNodeTitle = topic.nodeTitle.ifBlank { route.nodeTitle }
                                        )
                                    )
                                },
                                onMemberClick = { username, avatar ->
                                    navController.navigate(MemberProfileRoute(username, avatar))
                                },
                                onCreateInNode = { name, title ->
                                    navController.navigate(CreateTopicRoute(name, title))
                                },
                                onLoginClick = ::openWebLogin
                            )
                        }

                        composable<WebLoginRoute> {
                            val authViewModel: AuthViewModel = viewModel(
                                factory = AuthViewModel.factory(
                                    authRepository = container.authRepository
                                )
                            )
                            WebLoginScreen(
                                expiryReason = sessionExpiryNotice?.reason,
                                onUserAgentResolved = container::updateWebViewUserAgent,
                                onBack = {
                                    val cookies = runCatching {
                                        CookieManager.getInstance().getCookie(NetworkClient.BYR_BASE_URL).orEmpty()
                                    }.getOrDefault("")
                                    navController.popBackStack()
                                    if (PersistentCookieJar.hasByrAuthCookieHeader(cookies)) {
                                        appScope.launch {
                                            container.authRepository.syncSessionFromWebView().onSuccess {
                                                loginSuccessVersion += 1
                                            }
                                        }
                                    }
                                },
                                onSyncCookies = { cb -> authViewModel.syncFromWebView(cb) },
                                onLoginCompleted = {
                                    loginSuccessVersion += 1
                                    navController.popBackStack()
                                }
                            )
                        }

                        composable<CreateTopicRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<CreateTopicRoute>()
                            val composeViewModel: CreateTopicViewModel = viewModel(
                                factory = CreateTopicViewModel.factory(
                                    initialNodeName = route.initialNodeName,
                                    initialNodeTitle = route.initialNodeTitle,
                                    repo = container.topicRepository
                                )
                            )
                            CreateTopicScreen(
                                viewModel = composeViewModel,
                                isLoggedIn = session.isLoggedIn,
                                onBack = { navController.popBackStack() },
                                onLoginClick = ::openWebLogin,
                                onTopicPublished = { boardName, newId, title, nodeTitle ->
                                    if (newId > 0) {
                                        navController.navigate(TopicDetailRoute(boardName, newId, title, nodeTitle)) {
                                            popUpTo<CreateTopicRoute> { inclusive = true }
                                        }
                                    } else {
                                        navController.navigate(NodeTopicsRoute(boardName, nodeTitle)) {
                                            popUpTo<CreateTopicRoute> { inclusive = true }
                                        }
                                    }
                                }
                            )
                        }

                        composable<BrowseHistoryRoute> {
                            BrowseHistoryScreen(
                                viewModel = profileViewModel,
                                onBack = { navController.popBackStack() },
                                onTopicClick = { boardName, id, title, nodeTitle ->
                                    navController.navigate(TopicDetailRoute(boardName, id, title, nodeTitle))
                                }
                            )
                        }

                        composable<MessagesRoute> {
                            val messagesViewModel: MessagesViewModel = viewModel(
                                factory = MessagesViewModel.factory(
                                    topicRepository = container.topicRepository,
                                    authRepository = container.authRepository
                                )
                            )
                            MessagesScreen(
                                viewModel = messagesViewModel,
                                isLoggedIn = session.isLoggedIn,
                                onBack = { navController.popBackStack() },
                                onLoginClick = ::openWebLogin,
                                onTopicClick = { boardName, topicId, title, boardTitle ->
                                    navController.navigate(TopicDetailRoute(boardName, topicId, title, boardTitle))
                                },
                                onMemberClick = { username ->
                                    navController.navigate(MemberProfileRoute(username))
                                }
                            )
                        }

                        composable<FavoritesRoute> {
                            val favoritesViewModel: FavoritesViewModel = viewModel(
                                factory = FavoritesViewModel.factory(container.topicRepository)
                            )
                            FavoritesScreen(
                                viewModel = favoritesViewModel,
                                isLoggedIn = session.isLoggedIn,
                                onBack = { navController.popBackStack() },
                                onLoginClick = ::openWebLogin,
                                onTopicClick = { boardName, topicId, title, boardTitle ->
                                    navController.navigate(TopicDetailRoute(boardName, topicId, title, boardTitle))
                                },
                                onBoardClick = { boardName, boardTitle ->
                                    navController.navigate(NodeTopicsRoute(boardName, boardTitle))
                                }
                            )
                        }

                        composable<MemberProfileRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<MemberProfileRoute>()
                            val memberViewModel: MemberProfileViewModel = viewModel(
                                key = "member_${route.username}",
                                factory = MemberProfileViewModel.factory(
                                    username = route.username,
                                    initialAvatarUrl = route.initialAvatarUrl,
                                    repo = container.topicRepository
                                )
                            )
                            MemberProfileScreen(
                                viewModel = memberViewModel,
                                isLoggedIn = session.isLoggedIn,
                                currentUsername = session.username,
                                authRefreshSignal = loginSuccessVersion,
                                onBack = { navController.popBackStack() },
                                onLoginClick = ::openWebLogin
                            )
                        }
                    }
                }
            }
        }

        if (showBottomNav) {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .onSizeChanged { size ->
                        if (size.height > 0) {
                            measuredBottomBarPx = size.height.toFloat()
                        }
                    }
                    .scrollHideBottomBar(chromeState) { effectiveBottomBarPx }
            ) {
                topLevelItems.forEach { item ->
                    val selected = currentDestination?.hasRoute(item.route::class) == true
                    val showExpiredBadge = item.route == ProfileRoute && sessionExpiryNotice != null && !session.isLoggedIn
                    val unreadCount = if (item.route == ProfileRoute && session.isLoggedIn) session.unreadNotifications else 0
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateTopLevel(item.route) },
                        icon = {
                            BadgedBox(
                                badge = {
                                    when {
                                        showExpiredBadge -> {
                                            Badge(containerColor = MaterialTheme.colorScheme.error)
                                        }
                                        unreadCount > 0 -> {
                                            Badge(containerColor = MaterialTheme.colorScheme.error) {
                                                Text(if (unreadCount > 99) "99+" else unreadCount.toString())
                                            }
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = stringResource(item.labelRes)
                                )
                            }
                        },
                        label = { Text(stringResource(item.labelRes)) },
                        modifier = Modifier.testTag(item.testTag)
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .then(
                    if (showBottomNav) {
                        Modifier.padding(
                            bottom = with(density) {
                                (effectiveBottomBarPx * (1f - chromeState.collapseFraction)).toDp()
                            }
                        )
                    } else {
                        Modifier.navigationBarsPadding()
                    }
                )
        )

        val activeExpiry = sessionExpiryNotice
        val isOnWebLogin = currentDestination?.hasRoute<WebLoginRoute>() == true
        if (activeExpiry != null && !session.isLoggedIn && !isOnWebLogin && activeExpiry.detectedAt != dismissedExpiryDialogAt) {
            AlertDialog(
                onDismissRequest = { dismissedExpiryDialogAt = activeExpiry.detectedAt },
                icon = {
                    Icon(
                        imageVector = ByrIcons.Security,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = { Text("北邮人论坛登录已过期") },
                text = {
                    val accountPrefix = if (activeExpiry.username.isNotBlank()) {
                        "账号 @${activeExpiry.username} 的 "
                    } else {
                        ""
                    }
                    Text(
                        text = "${accountPrefix}北邮人论坛登录状态已失效（${activeExpiry.reason}）。\n\n重新登录后即可继续浏览热门版块、发帖、回复与点赞。"
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            dismissedExpiryDialogAt = activeExpiry.detectedAt
                            openWebLogin()
                        },
                        modifier = Modifier.testTag("session_expired_relogin_button")
                    ) {
                        Text("去网页登录")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { dismissedExpiryDialogAt = activeExpiry.detectedAt },
                        modifier = Modifier.testTag("session_expired_later_button")
                    ) {
                        Text("稍后再说")
                    }
                }
            )
        }
    }
}
