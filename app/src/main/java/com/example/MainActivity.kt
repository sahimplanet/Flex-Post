package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.FlexViewModel
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.AuthSheet
import com.example.ui.screens.BlockListScreen
import com.example.ui.screens.ComposeThreadSheet
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReportSheet
import com.example.ui.screens.ReportsHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ThreadDetailScreen
import com.example.ui.theme.FlexTheme

private const val ROUTE_FEED = "feed"
private const val ROUTE_EXPLORE = "explore"
private const val ROUTE_ACTIVITY = "activity"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_BLOCK_LIST = "block_list"
private const val ROUTE_REPORTS = "reports"
private const val ROUTE_THREAD = "thread/{postId}"

private data class FlexNavDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val topLevelDestinations = listOf(
    FlexNavDestination(ROUTE_FEED, R.string.tab_feed, Icons.Rounded.Home, Icons.Outlined.Home),
    FlexNavDestination(ROUTE_EXPLORE, R.string.tab_explore, Icons.Rounded.Search, Icons.Outlined.Search),
    FlexNavDestination(ROUTE_ACTIVITY, R.string.tab_activity, Icons.Rounded.Favorite, Icons.Outlined.FavoriteBorder),
    FlexNavDestination(ROUTE_PROFILE, R.string.tab_profile, Icons.Rounded.Person, Icons.Outlined.PersonOutline),
    FlexNavDestination(ROUTE_SETTINGS, R.string.tab_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: FlexViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            FlexTheme(appearanceMode = state.preferences.appearanceMode) {
                FlexAppRoot(viewModel = viewModel)
            }
        }
    }
}

@Composable
fun FlexAppRoot(viewModel: FlexViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_FEED
    val snackbarHostState = remember { SnackbarHostState() }
    var showComposer by remember { mutableStateOf(false) }

    val unreadCount = remember(state.activityItems) { state.activityItems.count { it.isUnread } }
    val showChrome = currentRoute in topLevelDestinations.map { it.route }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    LaunchedEffect(state.quoteTargetPost) {
        if (state.quoteTargetPost != null && state.isSignedIn) {
            showComposer = true
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(ROUTE_FEED) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                if (currentRoute == ROUTE_FEED || currentRoute == ROUTE_PROFILE) {
                    FloatingActionButton(
                        onClick = {
                            if (viewModel.requireAuth("Sign in or create an account to post on Flex.")) {
                                showComposer = true
                            }
                        },
                        shape = CircleShape,
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_compose")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = stringResource(R.string.cd_compose_thread)
                        )
                    }
                }
            },
            bottomBar = {
                if (!useRail && showChrome) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                                icon = {
                                    if (dest.route == ROUTE_ACTIVITY && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail && showChrome) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        topLevelDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    if (dest.route == ROUTE_ACTIVITY && unreadCount > 0) {
                                        BadgedBox(badge = { Badge { Text(unreadCount.toString()) } }) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = stringResource(dest.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(dest.labelRes)) }
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_FEED,
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()
                    ) {
                        composable(ROUTE_FEED) {
                            FeedScreen(
                                state = state,
                                onSelectTab = viewModel::selectFeedTab,
                                onSelectTopic = viewModel::selectTopicFilter,
                                onOpenSettings = { navigateTopLevel(ROUTE_SETTINGS) },
                                onOpenAuth = { viewModel.openAuthSheet() },
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = viewModel::sharePost,
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_EXPLORE) {
                            ExploreScreen(
                                state = state,
                                onSearchChange = viewModel::updateSearchQuery,
                                onToggleFollow = viewModel::toggleFollow,
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = viewModel::sharePost,
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_ACTIVITY) {
                            ActivityScreen(
                                state = state,
                                onMarkAllRead = viewModel::markAllActivityRead
                            )
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                state = state,
                                onOpenAuth = { viewModel.openAuthSheet() },
                                onOpenSettings = { navigateTopLevel(ROUTE_SETTINGS) },
                                onEditProfile = viewModel::updateProfileDetails,
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = viewModel::sharePost,
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                state = state,
                                onSetAppearanceMode = viewModel::setAppearanceMode,
                                onSetCompactDensity = viewModel::setCompactDensity,
                                onSetAutoPlayMedia = viewModel::setAutoPlayMedia,
                                onSetMailchimpOptIn = viewModel::setMailchimpOptIn,
                                onSetFollowingVisibility = viewModel::updateFollowingVisibility,
                                onSetFollowersVisibility = viewModel::updateFollowersVisibility,
                                onSetLikesVisibility = viewModel::updateLikesVisibility,
                                onSetReplyVisibility = viewModel::updateReplyVisibility,
                                onSetPrivateProfile = viewModel::setPrivateProfile,
                                onOpenBlockList = { navController.navigate(ROUTE_BLOCK_LIST) },
                                onOpenReports = { navController.navigate(ROUTE_REPORTS) },
                                onOpenAuth = { tab -> viewModel.openAuthSheet(tab) },
                                onSignOut = viewModel::signOut
                            )
                        }

                        composable(
                            route = ROUTE_THREAD,
                            arguments = listOf(navArgument("postId") { type = NavType.StringType })
                        ) { entry ->
                            val postId = entry.arguments?.getString("postId").orEmpty()
                            ThreadDetailScreen(
                                rootPostId = postId,
                                state = state,
                                onBack = { navController.popBackStack() },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = viewModel::sharePost,
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p ->
                                    viewModel.blockUser(p.authorId, p.authorHandle, p.authorName)
                                    navController.popBackStack()
                                },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll,
                                onSendReply = viewModel::addReply
                            )
                        }

                        composable(ROUTE_BLOCK_LIST) {
                            BlockListScreen(
                                blockedUsers = state.blockedUsers,
                                onBack = { navController.popBackStack() },
                                onUnblock = viewModel::unblockUser
                            )
                        }

                        composable(ROUTE_REPORTS) {
                            ReportsHistoryScreen(
                                reports = state.reports,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    if (state.authPrompt.isVisible) {
        AuthSheet(
            authPrompt = state.authPrompt,
            onDismiss = viewModel::dismissAuthSheet,
            onClearFeedback = viewModel::clearAuthFeedback,
            onSignInEmail = viewModel::signInWithEmail,
            onSignUpEmail = viewModel::signUpWithEmail,
            onGoogleSignIn = viewModel::signInWithGoogleToken,
            onSendTwilioCode = viewModel::sendTwilioCode,
            onVerifyTwilioCode = viewModel::verifyTwilioCode,
            onResetPhoneStep = viewModel::resetPhoneStep
        )
    }

    if (showComposer && state.currentUser != null) {
        ComposeThreadSheet(
            currentUser = state.currentUser!!,
            quotedPost = state.quoteTargetPost,
            onDismiss = {
                showComposer = false
                viewModel.clearQuoteTarget()
            },
            onPublish = { parts, topic, mediaUri, pollQ, pollOpts, quoted ->
                if (viewModel.publishThread(parts, topic, mediaUri, pollQ, pollOpts, quoted)) {
                    showComposer = false
                }
            }
        )
    }

    state.reportTargetPost?.let { target ->
        ReportSheet(
            post = target,
            onDismiss = viewModel::dismissReportSheet,
            onSubmit = { reason, details ->
                viewModel.submitReport(target, reason, details)
            }
        )
    }
}
