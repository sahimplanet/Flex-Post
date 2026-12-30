package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.data.model.StoryItem
import com.example.ui.components.FlexAvatar
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.SocialLinksIconRow
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.FlexThemeTokens

private enum class ProfileTab(val label: String) {
    THREADS("Threads"),
    VIDEOS("Videos"),
    STORIES("Stories"),
    REPLIES("Replies"),
    REPOSTS("Reposts"),
    SAVED("Saved")
}

private val profileStoryCardColors = listOf(
    Color(0xFF2A1FD6),
    Color(0xFF12103A),
    Color(0xFF3E3880),
    Color(0xFF1E3A5F)
)

@Composable
internal fun ProfileStoriesGrid(
    stories: List<StoryItem>,
    onOpenStory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val rows = stories.chunked(2)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        rows.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                rowItems.forEach { story ->
                    val bgColor = profileStoryCardColors[story.backgroundColorIndex.coerceAtLeast(0) % profileStoryCardColors.size]
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(3f / 4f)
                            .background(bgColor, RoundedCornerShape(16.dp))
                            .clickable(onClick = onOpenStory)
                            .testTag("story_grid_item_${story.id}")
                    ) {
                        if (!story.mediaUriString.isNullOrBlank()) {
                            AsyncImage(
                                model = story.mediaUriString,
                                contentDescription = story.caption.ifBlank { "Story" },
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(bgColor, RoundedCornerShape(16.dp))
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                Color.Black.copy(alpha = 0.65f)
                                            )
                                        ),
                                        RoundedCornerShape(16.dp)
                                    )
                            )
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            if (story.caption.isNotBlank()) {
                                Text(
                                    text = story.caption,
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = story.timestampLabel,
                                color = Color.White.copy(alpha = 0.8f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(
    state: FlexUiState,
    onOpenAuth: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onAddStoryClick: () -> Unit,
    onViewStoryClick: (String) -> Unit,
    onUpdateAvatar: (Uri?) -> Unit,
    onUpdateBanner: (Uri?) -> Unit,
    onOpenThread: (FlexPost) -> Unit,
    onLike: (FlexPost) -> Unit,
    onRepost: (FlexPost) -> Unit,
    onQuote: (FlexPost) -> Unit,
    onShare: (FlexPost) -> Unit,
    onBookmark: (FlexPost) -> Unit,
    onBlock: (FlexPost) -> Unit,
    onReport: (FlexPost) -> Unit,
    onDelete: (FlexPost) -> Unit,
    onPollVote: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val user = state.currentUser
    var selectedTab by remember { mutableStateOf(ProfileTab.THREADS) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUpdateAvatar(uri)
    }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUpdateBanner(uri)
    }

    if (user == null) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onOpenAuth() }
        Box(modifier = modifier.fillMaxSize())
        return
    }

    val totalLikes = remember(state.posts, user.id, state.likedPostIds) {
        state.posts
            .filter { it.authorId == user.id }
            .sumOf { state.likesCountFor(it) }
    }

    val userStories = remember(state.stories, user.id) {
        state.storiesForAuthor(user.id).sortedByDescending { it.createdAtMillis }
    }

    val tabPosts = remember(state.posts, selectedTab, user.id, state.repostedPostIds, state.bookmarkedPostIds) {
        when (selectedTab) {
            ProfileTab.THREADS -> state.posts.filter { it.authorId == user.id && it.parentPostId == null }
            ProfileTab.VIDEOS -> state.posts.filter { it.authorId == user.id && !it.videoUriString.isNullOrBlank() }
            ProfileTab.STORIES -> emptyList()
            ProfileTab.REPLIES -> state.posts.filter { it.authorId == user.id && it.parentPostId != null }
            ProfileTab.REPOSTS -> state.posts.filter { it.id in state.repostedPostIds }
            ProfileTab.SAVED -> state.posts.filter { it.id in state.bookmarkedPostIds }
        }.sortedByDescending { it.createdAtMillis }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item(key = "profile_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Full-width editable profile background / cover banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(156.dp)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        )
                        .clickable {
                            bannerPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("profile_banner_area")
                ) {
                    if (!user.bannerUriString.isNullOrBlank()) {
                        AsyncImage(
                            model = user.bannerUriString,
                            contentDescription = stringResource(R.string.cd_profile_banner),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Subtle dark scrim so overlay icons stay readable on any photo
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Black.copy(alpha = 0.28f),
                                            Color.Transparent,
                                            Color.Black.copy(alpha = 0.22f)
                                        )
                                    )
                                )
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f)
                        ) {
                            IconButton(
                                onClick = {
                                    bannerPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("edit_banner_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = stringResource(R.string.cd_edit_banner),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.45f)
                        ) {
                            IconButton(
                                onClick = onOpenSettings,
                                modifier = Modifier.testTag("profile_settings_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Settings,
                                    contentDescription = stringResource(R.string.cd_settings),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Overlapping avatar + Edit Profile action row
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .offset(y = (-42).dp)
                                .size(92.dp)
                                .clickable {
                                    avatarPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("edit_avatar_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(88.dp)
                                    .align(Alignment.Center)
                                    .border(4.dp, MaterialTheme.colorScheme.background, CircleShape)
                                    .padding(4.dp)
                            ) {
                                FlexAvatar(
                                    avatarRes = user.avatarRes,
                                    initials = user.avatarInitials,
                                    colorIndex = user.avatarColorIndex,
                                    size = 80.dp,
                                    avatarUriString = user.avatarUriString,
                                    hasActiveStory = state.hasActiveStory(user.id),
                                    storyViewed = !state.hasUnviewedStory(user.id)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.background),
                                modifier = Modifier
                                    .size(28.dp)
                                    .align(Alignment.BottomEnd)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.PhotoCamera,
                                        contentDescription = stringResource(R.string.cd_edit_avatar),
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(top = 10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (state.hasActiveStory(user.id)) onViewStoryClick(user.id) else onAddStoryClick()
                                },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("profile_story_button")
                            ) {
                                Text(if (state.hasActiveStory(user.id)) "Story" else "+ Story")
                            }
                            OutlinedButton(
                                onClick = onOpenEditProfile,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Edit profile")
                            }
                        }
                    }

                    // Pull text section cleanly under overlapping avatar
                    Column(modifier = Modifier.offset(y = (-26).dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = user.displayName,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (user.isVerified) VerifiedBadge(size = 18.dp)
                        }
                        Text(
                            text = "@${user.handle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                        if (user.phoneVerified) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Sms,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = "Phone verified",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }
                        if (user.bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = user.bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = "${user.followersCount} followers",
                                style = MaterialTheme.typography.labelMedium,
                                color = FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.testTag("profile_followers_count")
                            )
                            Text(
                                text = "${state.followingUserIds.size} following",
                                style = MaterialTheme.typography.labelMedium,
                                color = FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.testTag("profile_following_count")
                            )
                            Text(
                                text = "$totalLikes ${if (totalLikes == 1) "like" else "likes"}",
                                style = MaterialTheme.typography.labelMedium,
                                color = FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.testTag("profile_total_likes_count")
                            )
                        }
                        if (user.socialLinks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            SocialLinksIconRow(socialLinks = user.socialLinks)
                        }
                    }
                }
            }
        }

        item(key = "profile_tabs") {
            val idx = ProfileTab.entries.indexOf(selectedTab)
            SecondaryScrollableTabRow(
                selectedTabIndex = idx,
                containerColor = MaterialTheme.colorScheme.background,
                edgePadding = 8.dp,
                divider = { HairlineDivider() }
            ) {
                ProfileTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = index == idx,
                        onClick = { selectedTab = tab },
                        modifier = Modifier.testTag("profile_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                tab.label,
                                fontWeight = if (index == idx) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }
        }

        if (selectedTab == ProfileTab.STORIES) {
            item(key = "own_profile_stories_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (userStories.isEmpty()) "Your stories" else "Your stories (${userStories.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Button(
                        onClick = onAddStoryClick,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("profile_stories_tab_create_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create story")
                    }
                }
            }
            if (userStories.isEmpty()) {
                item(key = "empty_profile_stories") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp, horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoStories,
                            contentDescription = null,
                            tint = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No stories yet",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                }
            } else {
                item(key = "profile_stories_grid") {
                    ProfileStoriesGrid(
                        stories = userStories,
                        onOpenStory = { onViewStoryClick(user.id) }
                    )
                }
            }
        } else if (tabPosts.isEmpty()) {
            item(key = "empty_profile_tab") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp, horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (selectedTab) {
                            ProfileTab.THREADS -> "You haven't posted any threads yet. Tap the + button to start!"
                            ProfileTab.VIDEOS -> "Videos you post will appear here with their like counts."
                            ProfileTab.STORIES -> "No stories yet"
                            ProfileTab.REPLIES -> "Replies you write will appear here."
                            ProfileTab.REPOSTS -> "Threads you repost will appear here."
                            ProfileTab.SAVED -> "Posts you bookmark will be saved here."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = FlexThemeTokens.colors.mutedText
                    )
                }
            }
        } else {
            items(tabPosts, key = { "prof_${selectedTab.name}_${it.id}" }) { post ->
                FlexPostCard(
                    post = post,
                    isLiked = state.likedPostIds.contains(post.id),
                    isReposted = state.repostedPostIds.contains(post.id),
                    isBookmarked = state.bookmarkedPostIds.contains(post.id),
                    isOwnPost = state.currentUser.id == post.authorId,
                    likesCount = state.likesCountFor(post),
                    repostsCount = state.repostsCountFor(post),
                    repliesCount = state.repliesCountFor(post),
                    canSeeLikesCount = state.canSeeLikesCount(post),
                    isAlreadyBlocked = state.blockedUserIds.contains(post.authorId),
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
