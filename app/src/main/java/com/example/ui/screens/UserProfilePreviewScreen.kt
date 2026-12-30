package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.data.model.StoryItem
import com.example.ui.components.FlexAvatar
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.SocialLinksIconRow
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.FlexThemeTokens
import kotlinx.coroutines.delay

private val storyColors = listOf(
    Color(0xFF2A1FD6),
    Color(0xFF12103A),
    Color(0xFF3E3880),
    Color(0xFF1E3A5F)
)

private enum class UserPreviewTab(val label: String) {
    POSTS("Posts"),
    VIDEOS("Videos"),
    STORIES("Stories")
}

@Composable
fun UserProfilePreviewScreen(
    userId: String,
    state: FlexUiState,
    onBack: () -> Unit,
    onToggleFollow: (String) -> Unit,
    onOpenStory: (String) -> Unit,
    onOpenThread: (FlexPost) -> Unit,
    onLike: (FlexPost) -> Unit,
    onRepost: (FlexPost) -> Unit,
    onQuote: (FlexPost) -> Unit,
    onShare: (FlexPost) -> Unit,
    onBookmark: (FlexPost) -> Unit,
    onBlock: (FlexPost) -> Unit,
    onReport: (FlexPost) -> Unit,
    onDelete: (FlexPost) -> Unit,
    onPollVote: (String, Int) -> Unit
) {
    BackHandler(onBack = onBack)

    val profile = state.profiles.firstOrNull { it.id == userId }
    if (profile == null) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("Profile not found", style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onBack) { Text("Go back") }
        }
        return
    }

    val isMe = state.currentUser?.id == profile.id
    val isFollowing = profile.id in state.followingUserIds
    val hasStory = state.hasActiveStory(profile.id)
    val hasUnviewed = state.hasUnviewedStory(profile.id)
    val canSeeFollowers = state.canSeeFollowersList(profile)
    val canSeeFollowing = state.canSeeFollowingList(profile)
    val userPosts = remember(state.posts, profile.id, state.blockedUserIds) {
        state.posts.filter { it.authorId == profile.id && it.parentPostId == null && it.authorId !in state.blockedUserIds }
            .sortedByDescending { it.createdAtMillis }
    }
    val userVideos = remember(userPosts) {
        userPosts.filter { !it.videoUriString.isNullOrBlank() }
    }
    val userStories = remember(state.stories, profile.id) {
        state.storiesForAuthor(profile.id).sortedByDescending { it.createdAtMillis }
    }
    var selectedTab by remember { mutableStateOf(UserPreviewTab.POSTS) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 28.dp)
    ) {
        item(key = "preview_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                            )
                        )
                    )
            ) {
                if (!profile.bannerUriString.isNullOrBlank()) {
                    AsyncImage(
                        model = profile.bannerUriString,
                        contentDescription = "Profile banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                        .testTag("profile_preview_back")
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .clickable(enabled = hasStory) { onOpenStory(profile.id) }
                            .testTag("profile_preview_avatar")
                    ) {
                        FlexAvatar(
                            avatarRes = profile.avatarRes,
                            initials = profile.avatarInitials,
                            colorIndex = profile.avatarColorIndex,
                            size = 76.dp,
                            avatarUriString = profile.avatarUriString,
                            hasActiveStory = hasStory,
                            storyViewed = !hasUnviewed
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (hasStory) {
                            OutlinedButton(
                                onClick = { onOpenStory(profile.id) },
                                modifier = Modifier.testTag("profile_preview_view_story")
                            ) {
                                Icon(Icons.Rounded.AutoStories, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Story")
                            }
                        }
                        if (!isMe) {
                            if (isFollowing) {
                                OutlinedButton(
                                    onClick = { onToggleFollow(profile.id) },
                                    modifier = Modifier.testTag("profile_preview_follow_button")
                                ) { Text("Following") }
                            } else {
                                Button(
                                    onClick = { onToggleFollow(profile.id) },
                                    modifier = Modifier.testTag("profile_preview_follow_button")
                                ) { Text("Follow") }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = profile.displayName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (profile.isVerified) VerifiedBadge(size = 18.dp)
                    if (profile.isActive) {
                        Surface(
                            color = Color(0xFF16A34A).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF16A34A),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = "@${profile.handle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = FlexThemeTokens.colors.mutedText
                )

                if (profile.bio.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(text = profile.bio, style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (canSeeFollowers) {
                        Text(
                            text = "${profile.followersCount} followers",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = FlexThemeTokens.colors.mutedText)
                            Text("Followers hidden", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                        }
                    }
                    if (canSeeFollowing) {
                        Text(
                            text = "${profile.followingCount} following",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = FlexThemeTokens.colors.mutedText)
                            Text("Following hidden", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                        }
                    }
                    val totalLikes = userPosts.sumOf { state.likesCountFor(it) }
                    val canSeeAuthorLikes = userPosts.firstOrNull()?.let { state.canSeeLikesCount(it) } ?: true
                    if (canSeeAuthorLikes) {
                        Text(
                            text = "$totalLikes ${if (totalLikes == 1) "like" else "likes"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                }

                if (profile.socialLinks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    SocialLinksIconRow(socialLinks = profile.socialLinks)
                }

                Spacer(Modifier.height(10.dp))
            }
        }

        item(key = "preview_tabs") {
            val idx = UserPreviewTab.entries.indexOf(selectedTab)
            SecondaryTabRow(
                selectedTabIndex = idx,
                containerColor = MaterialTheme.colorScheme.background,
                divider = { HairlineDivider() }
            ) {
                UserPreviewTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = index == idx,
                        onClick = { selectedTab = tab },
                        modifier = Modifier.testTag("user_preview_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                tab.label,
                                fontWeight = if (index == idx) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }

        when (selectedTab) {
            UserPreviewTab.STORIES -> {
                if (userStories.isEmpty()) {
                    item(key = "preview_empty_stories") {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoStories,
                                contentDescription = null,
                                tint = FlexThemeTokens.colors.mutedText.copy(alpha = 0.7f),
                                modifier = Modifier.size(40.dp)
                            )
                            Text(
                                text = "No stories yet",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                } else {
                    item(key = "preview_stories_grid") {
                        ProfileStoriesGrid(
                            stories = userStories,
                            onOpenStory = { onOpenStory(profile.id) }
                        )
                    }
                }
            }

            UserPreviewTab.VIDEOS -> {
                if (userVideos.isEmpty()) {
                    item(key = "preview_empty_videos") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No videos yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                } else {
                    items(userVideos, key = { "pv_${it.id}" }) { post ->
                        FlexPostCard(
                            post = post,
                            isLiked = post.id in state.likedPostIds,
                            isReposted = post.id in state.repostedPostIds,
                            isBookmarked = post.id in state.bookmarkedPostIds,
                            isOwnPost = state.currentUser?.id == post.authorId,
                            likesCount = state.likesCountFor(post),
                            repostsCount = state.repostsCountFor(post),
                            repliesCount = state.repliesCountFor(post),
                            canSeeLikesCount = state.canSeeLikesCount(post),
                            isAlreadyBlocked = state.blockedUserIds.contains(post.authorId),
                            hasActiveStory = state.hasActiveStory(post.authorId),
                            storyViewed = !state.hasUnviewedStory(post.authorId),
                            onPostClick = { onOpenThread(post) },
                            onLikeClick = { onLike(post) },
                            onReplyClick = { onOpenThread(post) },
                            onRepostClick = { onRepost(post) },
                            onQuoteClick = { onQuote(post) },
                            onShareClick = { onShare(post) },
                            onBookmarkClick = { onBookmark(post) },
                            onBlockUserClick = { onBlock(post) },
                            onReportClick = { onReport(post) },
                            onDeleteClick = { onDelete(post) },
                            onPollVote = { idx -> onPollVote(post.id, idx) },
                            showVideoLikeOverlay = true
                        )
                        HairlineDivider()
                    }
                }
            }

            UserPreviewTab.POSTS -> {
                if (userPosts.isEmpty()) {
                    item(key = "preview_empty_posts") {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No posts yet.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                } else {
                    items(userPosts, key = { it.id }) { post ->
                        FlexPostCard(
                            post = post,
                            isLiked = post.id in state.likedPostIds,
                            isReposted = post.id in state.repostedPostIds,
                            isBookmarked = post.id in state.bookmarkedPostIds,
                            isOwnPost = state.currentUser?.id == post.authorId,
                            likesCount = state.likesCountFor(post),
                            repostsCount = state.repostsCountFor(post),
                            repliesCount = state.repliesCountFor(post),
                            canSeeLikesCount = state.canSeeLikesCount(post),
                            isAlreadyBlocked = state.blockedUserIds.contains(post.authorId),
                            hasActiveStory = state.hasActiveStory(post.authorId),
                            storyViewed = !state.hasUnviewedStory(post.authorId),
                            onPostClick = { onOpenThread(post) },
                            onLikeClick = { onLike(post) },
                            onReplyClick = { onOpenThread(post) },
                            onRepostClick = { onRepost(post) },
                            onQuoteClick = { onQuote(post) },
                            onShareClick = { onShare(post) },
                            onBookmarkClick = { onBookmark(post) },
                            onBlockUserClick = { onBlock(post) },
                            onReportClick = { onReport(post) },
                            onDeleteClick = { onDelete(post) },
                            onPollVote = { idx -> onPollVote(post.id, idx) },
                            showVideoLikeOverlay = true
                        )
                        HairlineDivider()
                    }
                }
            }
        }
    }
}

@Composable
fun StoryViewerDialog(
    stories: List<StoryItem>,
    onMarkViewed: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (stories.isEmpty()) return
    var currentIndex by remember { mutableIntStateOf(0) }
    val current = stories[currentIndex.coerceIn(0, stories.lastIndex)]
    val bgColor = storyColors[current.backgroundColorIndex.coerceAtLeast(0) % storyColors.size]

    LaunchedEffect(current.id) {
        onMarkViewed(current.id)
        delay(5000L)
        if (currentIndex < stories.lastIndex) {
            currentIndex++
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
        ) {
            if (!current.mediaUriString.isNullOrBlank()) {
                AsyncImage(
                    model = current.mediaUriString,
                    contentDescription = current.caption,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.28f))
                )
            }

            // Tap zones for previous / next story
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable {
                            if (currentIndex > 0) currentIndex--
                        }
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .clickable {
                            if (currentIndex < stories.lastIndex) currentIndex++ else onDismiss()
                        }
                )
            }

            // Top progress & author header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 16.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    stories.forEachIndexed { idx, _ ->
                        LinearProgressIndicator(
                            progress = { if (idx <= currentIndex) 1f else 0.25f },
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.35f),
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(999.dp))
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlexAvatar(
                        avatarRes = current.authorAvatarRes,
                        initials = current.authorInitials,
                        colorIndex = current.authorColorIndex,
                        size = 38.dp,
                        avatarUriString = current.authorAvatarUriString
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = current.authorName,
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "@${current.authorHandle} · ${current.timestampLabel}",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close story", tint = Color.White)
                    }
                }
            }

            // Caption overlay
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
            ) {
                Text(
                    text = current.caption,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
fun AddStoryDialog(
    onDismiss: () -> Unit,
    onPostStory: (caption: String, mediaUri: Uri?, colorIndex: Int) -> Boolean
) {
    var caption by remember { mutableStateOf("") }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var colorIndex by remember { mutableIntStateOf(0) }

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> mediaUri = uri }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add to your story", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(140) },
                    label = { Text("Story text") },
                    placeholder = { Text("Share a quick moment with friends...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (mediaUri != null) "Photo attached (change)" else "Attach photo (optional)")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    storyColors.forEachIndexed { idx, solidColor ->
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(solidColor)
                                .clickable { colorIndex = idx }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (onPostStory(caption, mediaUri, colorIndex)) onDismiss()
                },
                enabled = caption.isNotBlank() || mediaUri != null
            ) {
                Text("Share story")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
