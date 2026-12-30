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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.model.EditProfileField
import com.example.data.model.FeedTab
import com.example.ui.EffectsViewModel
import com.example.ui.FlexViewModel
import com.example.ui.components.EffectPaymentConfirmSheet
import com.example.ui.screens.AddStoryDialog
import com.example.ui.screens.AdminEffectsScreen
import com.example.ui.screens.AuthSheet
import com.example.ui.screens.BlockListScreen
import com.example.ui.screens.ComposeThreadSheet
import com.example.ui.screens.CreateAiTabDialog
import com.example.ui.screens.EarnSettingsScreen
import com.example.ui.screens.EditProfileFieldScreen
import com.example.ui.screens.EditProfileScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.FeedScreen
import com.example.ui.screens.FlexLoginContent
import com.example.ui.screens.FriendsScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.LinkPhoneDialog
import com.example.ui.screens.MediaPostEditScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.ReportSheet
import com.example.ui.screens.ReportsHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SharePostSheet
import com.example.ui.SupportChatViewModel
import com.example.ui.screens.StoryViewerDialog
import com.example.ui.screens.SupportChatScreen
import com.example.ui.screens.ThreadDetailScreen
import com.example.ui.screens.UserProfilePreviewScreen
import com.example.ui.screens.VideoComposerScreen
import com.example.ui.screens.WalletScreen
import com.example.ui.theme.FlexTheme
import java.io.File

private const val ROUTE_FOR_YOU = "for_you"
private const val ROUTE_FRIENDS = "friends"
private const val ROUTE_INBOX = "inbox"
private const val ROUTE_PROFILE = "profile"
private const val ROUTE_EXPLORE = "explore"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_EDIT_PROFILE = "edit_profile"
private const val ROUTE_EDIT_PROFILE_FIELD = "edit_profile_field/{field}"
private const val ROUTE_BLOCK_LIST = "block_list"
private const val ROUTE_REPORTS = "reports"
private const val ROUTE_THREAD = "thread/{postId}"
private const val ROUTE_VIDEO_COMPOSER = "video_composer"
private const val ROUTE_MEDIA_POST_EDIT = "media_post_edit"
private const val ROUTE_USER_PROFILE = "user_profile/{userId}"
private const val ROUTE_EARN_SETTINGS = "earn_settings"
private const val ROUTE_WALLET = "wallet"
private const val ROUTE_ADMIN_EFFECTS = "admin_effects"
private const val ROUTE_SUPPORT_CHAT = "support_chat"

private data class FlexNavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

// 4-tab bottom navigation: For You | Friends | Inbox | Profile
// ("Following" remains inside the For You screen's horizontal feed tabs.)
private val topLevelDestinations = listOf(
    FlexNavDestination(ROUTE_FOR_YOU, "For You", Icons.Rounded.Home, Icons.Outlined.Home),
    FlexNavDestination(ROUTE_FRIENDS, "Friends", Icons.Rounded.Group, Icons.Outlined.Group),
    FlexNavDestination(ROUTE_INBOX, "Inbox", Icons.Rounded.Inbox, Icons.Outlined.Inbox),
    FlexNavDestination(ROUTE_PROFILE, "Profile", Icons.Rounded.Person, Icons.Outlined.PersonOutline)
)

class MainActivity : ComponentActivity() {
    private val flexViewModel: FlexViewModel by lazy {
        ViewModelProvider(this)[FlexViewModel::class.java]
    }
    private val effectsViewModel: EffectsViewModel by lazy {
        ViewModelProvider(this)[EffectsViewModel::class.java]
    }
    private val supportChatViewModel: SupportChatViewModel by lazy {
        ViewModelProvider(this)[SupportChatViewModel::class.java]
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Coil.setImageLoader(
            ImageLoader.Builder(applicationContext)
                .memoryCache {
                    MemoryCache.Builder(applicationContext)
                        .maxSizePercent(0.25)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(File(applicationContext.cacheDir, "flex_image_cache"))
                        .maxSizeBytes(60L * 1024 * 1024)
                        .build()
                }
                .respectCacheHeaders(false)
                .crossfade(true)
                .build()
        )
        enableEdgeToEdge()
        intent?.data?.let { uri ->
            if (uri.scheme == "com.aistudio.flexsocial.qxvktr" && uri.host == "post") {
                pendingSharedPostId.value = uri.lastPathSegment
            } else {
                flexViewModel.handleOAuthCallback(uri)
            }
        }
        setContent {
            val state by flexViewModel.uiState.collectAsStateWithLifecycle()
            FlexTheme(appearanceMode = state.preferences.appearanceMode) {
                FlexAppRoot(
                    viewModel = flexViewModel,
                    effectsViewModel = effectsViewModel,
                    supportChatViewModel = supportChatViewModel,
                    pendingSharedPostId = pendingSharedPostId.value,
                    onConsumeSharedPostId = { pendingSharedPostId.value = null }
                )
            }
        }
    }

    private val pendingSharedPostId = androidx.compose.runtime.mutableStateOf<String?>(null)

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.data?.let { uri ->
            if (uri.scheme == "com.aistudio.flexsocial.qxvktr" && uri.host == "post") {
                pendingSharedPostId.value = uri.lastPathSegment
            } else {
                flexViewModel.handleOAuthCallback(uri)
            }
        }
    }
}

@Composable
fun FlexAppRoot(
    viewModel: FlexViewModel,
    effectsViewModel: EffectsViewModel,
    supportChatViewModel: SupportChatViewModel,
    pendingSharedPostId: String? = null,
    onConsumeSharedPostId: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val effectsState by effectsViewModel.uiState.collectAsStateWithLifecycle()
    val supportState by supportChatViewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_FOR_YOU
    val snackbarHostState = remember { SnackbarHostState() }
    var showComposer by remember { mutableStateOf(false) }
    var showCreateAiTab by remember { mutableStateOf(false) }
    var showAddStory by remember { mutableStateOf(false) }
    var shareTargetPost by remember { mutableStateOf<com.example.data.model.FlexPost?>(null) }
    var pendingPickedMediaUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var pendingPickedMediaIsVideo by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val plusMediaPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
            pendingPickedMediaUri = uri
            pendingPickedMediaIsVideo = mime.startsWith("video/", ignoreCase = true)
            viewModel.clearUploadPostError()
            navController.navigate(ROUTE_MEDIA_POST_EDIT)
        }
    }

    LaunchedEffect(state.currentUser?.id) {
        effectsViewModel.bindUser(state.currentUser?.id)
    }

    LaunchedEffect(pendingSharedPostId, state.isSignedIn) {
        val postId = pendingSharedPostId ?: return@LaunchedEffect
        if (state.isSignedIn && postId.isNotBlank()) {
            navController.navigate("thread/$postId")
            onConsumeSharedPostId()
        }
    }

    if (!state.isSignedIn) {
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.DisposableEffect(view) {
            val window = (view.context as? android.app.Activity)?.window
            val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
            val prevLightStatus = controller?.isAppearanceLightStatusBars
            val prevLightNav = controller?.isAppearanceLightNavigationBars
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = true
            onDispose {
                if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
                if (prevLightNav != null) controller.isAppearanceLightNavigationBars = prevLightNav
            }
        }
        FlexLoginContent(
            authPrompt = state.authPrompt,
            onDismiss = viewModel::dismissAuthSheet,
            onClearFeedback = viewModel::clearAuthFeedback,
            onSignInEmail = viewModel::signInWithEmail,
            onSignUpEmail = viewModel::signUpWithEmail,
            onVerifyEmailOtp = viewModel::verifyEmailSignupCode,
            onResendEmailOtp = viewModel::resendEmailVerificationCode,
            onResetEmailVerification = viewModel::resetEmailVerification,
            onOpenForgotPassword = viewModel::openForgotPassword,
            onSendPasswordReset = viewModel::sendPasswordResetEmail,
            onVerifyRecoveryCode = viewModel::verifyPasswordRecoveryCode,
            onUpdatePassword = viewModel::updatePasswordAfterRecovery,
            onResetPasswordFlow = viewModel::resetPasswordFlow,
            onSendPhoneOtp = viewModel::sendSignInPhoneOtp,
            onVerifyPhoneOtp = viewModel::verifySignInPhoneOtp,
            onResetPhoneOtp = viewModel::resetAuthPhoneOtp,
            onGoogleSignIn = viewModel::signInWithGoogleToken,
            onGoogleOAuthFallback = viewModel::signInWithGoogleOAuthBrowser,
            onAuthError = viewModel::reportAuthError,
            onCheckSignupUsername = viewModel::checkUsernameAvailabilityForSignUp,
            onClearUsernameSuggestions = viewModel::clearUsernameSuggestions,
            showBackButton = false
        )
        return
    }

    val unreadInboxCount = remember(state.activityItems, state.conversations) {
        state.activityItems.count { it.isUnread } + state.conversations.sumOf { it.unreadCount }
    }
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
        if (route == ROUTE_FOR_YOU) {
            viewModel.selectFeedTab(FeedTab.FOR_YOU)
        }
        navController.navigate(route) {
            popUpTo(ROUTE_FOR_YOU) { saveState = true }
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
            bottomBar = {
                if (!useRail && showChrome) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(
                            thickness = 2.dp,
                            color = com.example.ui.theme.FlexThemeTokens.colors.brandLime
                        )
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
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        selectedIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    ),
                                    icon = {
                                        if (dest.route == ROUTE_INBOX && unreadInboxCount > 0) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = com.example.ui.theme.FlexThemeTokens.colors.brandPink,
                                                        contentColor = com.example.ui.theme.FlexLoginInk
                                                    ) {
                                                        Text(unreadInboxCount.toString())
                                                    }
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = dest.label
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    },
                                    label = { Text(dest.label) }
                                )
                            }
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
                                colors = androidx.compose.material3.NavigationRailItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                icon = {
                                    if (dest.route == ROUTE_INBOX && unreadInboxCount > 0) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = com.example.ui.theme.FlexThemeTokens.colors.brandPink,
                                                    contentColor = com.example.ui.theme.FlexLoginInk
                                                ) {
                                                    Text(unreadInboxCount.toString())
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label
                                        )
                                    }
                                },
                                label = { Text(dest.label) }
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
                        startDestination = ROUTE_FOR_YOU,
                        modifier = Modifier.widthIn(max = 680.dp).fillMaxSize()
                    ) {
                        composable(ROUTE_FOR_YOU) {
                            FeedScreen(
                                state = state,
                                onSelectCustomTab = viewModel::selectCustomTab,
                                onAddAiTabClick = { showCreateAiTab = true },
                                onRefresh = viewModel::refreshFeed,
                                onComposeClick = {
                                    if (viewModel.requireAuth("Sign in or create an account to post on Flex.")) {
                                        plusMediaPicker.launch(
                                            androidx.activity.result.PickVisualMediaRequest(
                                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                            )
                                        )
                                    }
                                },
                                onSearchClick = { navController.navigate(ROUTE_EXPLORE) },
                                onOpenAuth = { viewModel.openAuthSheet() },
                                onOpenProfile = { uid ->
                                    if (uid == state.currentUser?.id) navigateTopLevel(ROUTE_PROFILE)
                                    else navController.navigate("user_profile/$uid")
                                },
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = { post -> shareTargetPost = post },
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_FRIENDS) {
                            FriendsScreen(
                                state = state,
                                onToggleFollow = viewModel::toggleFollow,
                                onOpenProfile = { uid ->
                                    if (uid == state.currentUser?.id) navigateTopLevel(ROUTE_PROFILE)
                                    else navController.navigate("user_profile/$uid")
                                },
                                onOpenStory = viewModel::openStoryViewer,
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = { post -> shareTargetPost = post },
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_INBOX) {
                            InboxScreen(
                                state = state,
                                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                onOpenProfile = { uid ->
                                    if (uid == state.currentUser?.id) navigateTopLevel(ROUTE_PROFILE)
                                    else navController.navigate("user_profile/$uid")
                                },
                                onMarkAllActivityRead = viewModel::markAllActivityRead,
                                onOpenConversation = viewModel::markConversationRead,
                                onSendMessage = viewModel::sendDirectMessage,
                                onOpenSupportChat = { navController.navigate(ROUTE_SUPPORT_CHAT) }
                            )
                        }

                        composable(ROUTE_SUPPORT_CHAT) {
                            val currentUserId = state.currentUser?.id.orEmpty()
                            val currentUsername = state.currentUser?.handle.orEmpty()
                            LaunchedEffect(currentUserId, currentUsername) {
                                supportChatViewModel.ensureLoaded(currentUserId, currentUsername)
                            }
                            SupportChatScreen(
                                state = supportState,
                                onBack = { navController.popBackStack() },
                                onSendMessage = { text ->
                                    supportChatViewModel.sendMessage(text, currentUserId, currentUsername)
                                },
                                onRetry = {
                                    supportChatViewModel.retryLastMessage(currentUserId, currentUsername)
                                }
                            )
                        }

                        composable(ROUTE_EXPLORE) {
                            ExploreScreen(
                                state = state,
                                onSearchChange = viewModel::updateSearchQuery,
                                onToggleFollow = viewModel::toggleFollow,
                                onOpenProfile = { uid ->
                                    if (uid == state.currentUser?.id) navigateTopLevel(ROUTE_PROFILE)
                                    else navController.navigate("user_profile/$uid")
                                },
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = { post -> shareTargetPost = post },
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_PROFILE) {
                            ProfileScreen(
                                state = state,
                                onOpenAuth = { viewModel.openAuthSheet() },
                                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                onOpenEditProfile = { navController.navigate(ROUTE_EDIT_PROFILE) },
                                onAddStoryClick = {
                                    if (viewModel.requireAuth("Sign in to add a story on Flex.")) {
                                        showAddStory = true
                                    }
                                },
                                onViewStoryClick = viewModel::openStoryViewer,
                                onUpdateAvatar = viewModel::updateProfileAvatar,
                                onUpdateBanner = viewModel::updateProfileBanner,
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = { post -> shareTargetPost = post },
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p -> viewModel.blockUser(p.authorId, p.authorHandle, p.authorName) },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
                            )
                        }

                        composable(ROUTE_EDIT_PROFILE) {
                            val user = state.currentUser
                            if (user != null) {
                                EditProfileScreen(
                                    user = user,
                                    onBack = { navController.popBackStack() },
                                    onOpenField = { field ->
                                        navController.navigate("edit_profile_field/${field.routeKey}")
                                    },
                                    onUpdateAvatar = viewModel::updateProfileAvatar,
                                    onUpdateBanner = viewModel::updateProfileBanner,
                                    onUpdateSocialLink = viewModel::updateSocialLink,
                                    onOpenPhoneLink = viewModel::openPhoneLinkDialog,
                                    onRemoveVerification = viewModel::removeVerificationStatus
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }

                        composable(
                            route = ROUTE_EDIT_PROFILE_FIELD,
                            arguments = listOf(navArgument("field") { type = NavType.StringType })
                        ) { entry ->
                            val field = EditProfileField.fromKey(entry.arguments?.getString("field"))
                            val user = state.currentUser
                            if (user != null) {
                                EditProfileFieldScreen(
                                    field = field,
                                    user = user,
                                    onBack = { navController.popBackStack() },
                                    onSave = { value -> viewModel.updateProfileField(field, value) },
                                    takenHandles = viewModel.takenHandlesExcluding(user.id),
                                    onCheckHandleSuggestions = { candidate ->
                                        viewModel.suggestAvailableHandlesIfTaken(candidate, excludeUserId = user.id)
                                    }
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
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
                                onOpenEarn = { navController.navigate(ROUTE_EARN_SETTINGS) },
                                onOpenWallet = { navController.navigate(ROUTE_WALLET) },
                                walletBalanceCents = effectsState.wallet.availableCents,
                                onOpenAuth = { tab -> viewModel.openAuthSheet(tab) },
                                onOpenPhoneLink = viewModel::openPhoneLinkDialog,
                                onOpenEditProfile = { navController.navigate(ROUTE_EDIT_PROFILE) },
                                onRemoveVerification = viewModel::removeVerificationStatus,
                                onSignOut = viewModel::signOut
                            )
                        }

                        composable(ROUTE_EARN_SETTINGS) {
                            EarnSettingsScreen(
                                user = state.currentUser,
                                effectsState = effectsState,
                                onBack = { navController.popBackStack() },
                                onOpenWallet = { navController.navigate(ROUTE_WALLET) },
                                onOpenAdmin = { navController.navigate(ROUTE_ADMIN_EFFECTS) },
                                onOpenVerifyPhone = viewModel::openPhoneLinkDialog,
                                onUpdateEligibilityDraft = effectsViewModel::updateEligibilityDraft,
                                onToggleMaster = effectsViewModel::setMasterMonetizationEnabled,
                                onToggleEffect = effectsViewModel::toggleEffect,
                                onSetDailyLimitCents = effectsViewModel::setDailySpendLimitCents
                            )
                        }

                        composable(ROUTE_WALLET) {
                            WalletScreen(
                                effectsState = effectsState,
                                onBack = { navController.popBackStack() },
                                onRefresh = effectsViewModel::refresh,
                                onSetFilter = effectsViewModel::setWalletFilter,
                                onTopUp = effectsViewModel::initiateTopUp,
                                onWithdraw = effectsViewModel::requestWithdrawal
                            )
                        }

                        composable(ROUTE_ADMIN_EFFECTS) {
                            AdminEffectsScreen(
                                effectsState = effectsState,
                                onBack = { navController.popBackStack() },
                                onSaveConfig = effectsViewModel::adminSaveConfig,
                                onIssueRefund = { txId -> effectsViewModel.adminIssueRefund(txId) }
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
                                onOpenProfile = { uid ->
                                    if (uid == state.currentUser?.id) navigateTopLevel(ROUTE_PROFILE)
                                    else navController.navigate("user_profile/$uid")
                                },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = { post -> shareTargetPost = post },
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

                        composable(ROUTE_VIDEO_COMPOSER) {
                            VideoComposerScreen(
                                onBack = { navController.popBackStack() },
                                onGetVideoDuration = viewModel::getVideoDurationSeconds,
                                onPublish = viewModel::publishMediaPost
                            )
                        }

                        composable(ROUTE_MEDIA_POST_EDIT) {
                            val picked = pendingPickedMediaUri
                            if (picked != null) {
                                MediaPostEditScreen(
                                    initialMediaUri = picked,
                                    initialIsVideo = pendingPickedMediaIsVideo,
                                    isUploading = state.isUploadingPost,
                                    uploadError = state.uploadPostError,
                                    onClearError = viewModel::clearUploadPostError,
                                    onGetVideoDuration = viewModel::getVideoDurationSeconds,
                                    onBack = {
                                        pendingPickedMediaUri = null
                                        viewModel.clearUploadPostError()
                                        navController.popBackStack()
                                    },
                                    onPublish = viewModel::uploadAndPublishMediaPost
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }

                        composable(
                            route = ROUTE_USER_PROFILE,
                            arguments = listOf(navArgument("userId") { type = NavType.StringType })
                        ) { entry ->
                            val userId = entry.arguments?.getString("userId").orEmpty()
                            LaunchedEffect(userId) {
                                viewModel.loadUserProfileData(userId)
                            }
                            UserProfilePreviewScreen(
                                userId = userId,
                                state = state,
                                onBack = { navController.popBackStack() },
                                onToggleFollow = viewModel::toggleFollow,
                                onOpenStory = viewModel::openStoryViewer,
                                onOpenThread = { post -> navController.navigate("thread/${post.id}") },
                                onLike = viewModel::toggleLike,
                                onRepost = viewModel::toggleRepost,
                                onQuote = viewModel::openQuoteComposer,
                                onShare = { post -> shareTargetPost = post },
                                onBookmark = viewModel::toggleBookmark,
                                onBlock = { p ->
                                    viewModel.blockUser(p.authorId, p.authorHandle, p.authorName)
                                    navController.popBackStack()
                                },
                                onReport = viewModel::openReportSheet,
                                onDelete = viewModel::deletePost,
                                onPollVote = viewModel::voteInPoll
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
            onVerifyEmailOtp = viewModel::verifyEmailSignupCode,
            onResendEmailOtp = viewModel::resendEmailVerificationCode,
            onResetEmailVerification = viewModel::resetEmailVerification,
            onOpenForgotPassword = viewModel::openForgotPassword,
            onSendPasswordReset = viewModel::sendPasswordResetEmail,
            onVerifyRecoveryCode = viewModel::verifyPasswordRecoveryCode,
            onUpdatePassword = viewModel::updatePasswordAfterRecovery,
            onResetPasswordFlow = viewModel::resetPasswordFlow,
            onSendPhoneOtp = viewModel::sendSignInPhoneOtp,
            onVerifyPhoneOtp = viewModel::verifySignInPhoneOtp,
            onResetPhoneOtp = viewModel::resetAuthPhoneOtp,
            onGoogleSignIn = viewModel::signInWithGoogleToken,
            onGoogleOAuthFallback = viewModel::signInWithGoogleOAuthBrowser,
            onAuthError = viewModel::reportAuthError,
            onCheckSignupUsername = viewModel::checkUsernameAvailabilityForSignUp,
            onClearUsernameSuggestions = viewModel::clearUsernameSuggestions
        )
    }

    if (state.phoneLink.isDialogOpen) {
        LinkPhoneDialog(
            currentUser = state.currentUser,
            phoneLink = state.phoneLink,
            onDismiss = viewModel::dismissPhoneLinkDialog,
            onSaveOnly = viewModel::savePhoneNumberToAccount,
            onSendCode = { phone -> viewModel.sendPhoneLinkCode(phone, forUnbond = false) },
            onEnterCodeManually = { phone -> viewModel.openManualPinEntry(phone, forUnbond = state.phoneLink.unbondMode) },
            onVerifyCode = viewModel::verifyPhoneLinkCode,
            onResendCode = viewModel::resendPhoneLinkCode,
            onResetStep = viewModel::resetPhoneLinkStep,
            onStartVerifiedRemove = viewModel::startVerifiedPhoneRemoval,
            onRemovePhone = viewModel::removeLinkedPhoneNumber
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
            onOpenVideoComposer = {
                showComposer = false
                viewModel.clearQuoteTarget()
                navController.navigate(ROUTE_VIDEO_COMPOSER)
            },
            onPublish = { parts, topic, mediaUri, pollQ, pollOpts, quoted ->
                if (viewModel.publishThread(parts, topic, mediaUri, pollQ, pollOpts, quoted)) {
                    showComposer = false
                }
            }
        )
    }

    if (showCreateAiTab) {
        CreateAiTabDialog(
            isLiveAiAvailable = viewModel.aiTopicTabRepository.isLiveAiAvailable,
            onDismiss = { showCreateAiTab = false },
            onCreateTab = viewModel::createAiTopicTab
        )
    }

    if (showAddStory) {
        AddStoryDialog(
            onDismiss = { showAddStory = false },
            onPostStory = viewModel::addStory
        )
    }

    state.activeStoryViewerAuthorId?.let { authorId ->
        val stories = state.storiesForAuthor(authorId)
        if (stories.isNotEmpty()) {
            StoryViewerDialog(
                stories = stories,
                onMarkViewed = viewModel::markStoryViewed,
                onDismiss = viewModel::closeStoryViewer
            )
        }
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

    shareTargetPost?.let { target ->
        SharePostSheet(
            post = target,
            postLink = viewModel.postLinkFor(target),
            onCopyLink = { viewModel.copyPostLink(target) },
            onShareOtherApps = { viewModel.sharePost(target) },
            onDismiss = { shareTargetPost = null }
        )
    }

    effectsState.pendingConfirmation?.let { confirm ->
        EffectPaymentConfirmSheet(
            confirmation = confirm,
            platformFeeBps = effectsState.config.platformFeeBps,
            onDismiss = effectsViewModel::dismissConfirmation,
            onConfirm = { dontAsk ->
                effectsViewModel.confirmFirstTimeEffectPayment(confirm.effectType, dontAsk)
            }
        )
    }
}
