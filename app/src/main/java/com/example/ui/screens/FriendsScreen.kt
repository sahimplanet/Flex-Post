package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.data.model.FriendActivityType
import com.example.ui.components.FlexAvatar
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.FlexThemeTokens

@Composable
fun FriendsScreen(
    state: FlexUiState,
    onToggleFollow: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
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
    onPollVote: (String, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val mutualIds = state.mutualFriendIds
    val mutualProfiles = remember(state.profiles, mutualIds) {
        state.profiles.filter { it.id in mutualIds }
    }
    val followBackProfiles = remember(state.profiles, state.followerUserIds, state.followingUserIds, state.blockedUsers) {
        state.profiles.filter {
            it.id in state.followerUserIds && it.id !in state.followingUserIds && it.id !in state.blockedUserIds
        }
    }
    // Strictly scoped to Friends tab: ONLY comments, stories, and video reposts from mutual friends.
    val mutualActivities = remember(state.friendActivities, mutualIds) {
        state.friendActivities.filter { it.friendId in mutualIds }
    }
    // Includes posts by mutual friends AND videos reposted by mutual friends.
    val friendPosts = remember(state.posts, mutualIds, state.blockedUsers) {
        state.posts
            .filter { post ->
                post.parentPostId == null &&
                    post.authorId !in state.blockedUserIds &&
                    (post.authorId in mutualIds || (post.repostedByFriendId != null && post.repostedByFriendId in mutualIds))
            }
            .sortedByDescending { it.createdAtMillis }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        // Header — Settings icon intentionally removed per user request
        item(key = "friends_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text(
                    text = "Friends",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "${mutualProfiles.size} mutual connections",
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText
                )
            }
            HairlineDivider()
        }

        // Mutual friends horizontal circle row with story rings
        if (mutualProfiles.isNotEmpty()) {
            item(key = "mutual_friends_row") {
                Text(
                    text = "Mutual friends",
                    style = MaterialTheme.typography.labelLarge,
                    color = FlexThemeTokens.colors.mutedText,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(mutualProfiles, key = { "mf_${it.id}" }) { friend ->
                        val hasStory = state.hasActiveStory(friend.id)
                        val hasUnviewed = state.hasUnviewedStory(friend.id)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(68.dp)
                                .clickable {
                                    if (hasStory) onOpenStory(friend.id) else onOpenProfile(friend.id)
                                }
                                .testTag("mutual_friend_${friend.id}")
                        ) {
                            FlexAvatar(
                                avatarRes = friend.avatarRes,
                                initials = friend.avatarInitials,
                                colorIndex = friend.avatarColorIndex,
                                size = 56.dp,
                                avatarUriString = friend.avatarUriString,
                                hasActiveStory = hasStory,
                                storyViewed = !hasUnviewed
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = friend.displayName.substringBefore(" "),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (hasStory) {
                                Text(
                                    text = "Story",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Friends-only activity cards: comments, stories, and video reposts (no watch/like history)
        if (mutualActivities.isNotEmpty()) {
            item(key = "friends_activity_section") {
                Text(
                    text = "Friend highlights",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 8.dp)
                )
            }
            items(mutualActivities, key = { it.id }) { item ->
                val icon = when (item.type) {
                    FriendActivityType.COMMENT -> Icons.Outlined.ChatBubbleOutline
                    FriendActivityType.STORY -> Icons.Rounded.AutoStories
                    FriendActivityType.VIDEO_REPOST -> Icons.Outlined.Repeat
                }
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable {
                            when {
                                item.targetStoryId != null -> onOpenStory(item.friendId)
                                item.targetPostId != null -> {
                                    state.posts.firstOrNull { it.id == item.targetPostId }?.let(onOpenThread)
                                }
                                else -> onOpenProfile(item.friendId)
                            }
                        }
                        .testTag("friend_activity_${item.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FlexAvatar(
                            avatarRes = item.friendAvatarRes,
                            initials = item.friendInitials,
                            colorIndex = item.friendColorIndex,
                            size = 38.dp,
                            avatarUriString = item.friendAvatarUriString,
                            hasActiveStory = item.type == FriendActivityType.STORY
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${item.friendName} · ${item.type.label}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Text(
                                    text = item.timestampLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FlexThemeTokens.colors.mutedText
                                )
                            }
                            Text(
                                text = item.previewText,
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = icon,
                            contentDescription = item.type.label,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (followBackProfiles.isNotEmpty()) {
            item(key = "follow_back_label") {
                Text(
                    text = "Follows you — follow back to add as Friend",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)
                )
            }
            items(followBackProfiles, key = { "fb_${it.id}" }) { profile ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                        .clickable { onOpenProfile(profile.id) }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlexAvatar(
                            avatarRes = profile.avatarRes,
                            initials = profile.avatarInitials,
                            colorIndex = profile.avatarColorIndex,
                            size = 42.dp,
                            avatarUriString = profile.avatarUriString
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(profile.displayName, style = MaterialTheme.typography.titleSmall)
                                if (profile.isVerified) VerifiedBadge(size = 14.dp)
                            }
                            Text(
                                "@${profile.handle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                        Button(
                            onClick = { onToggleFollow(profile.id) },
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("follow_back_${profile.id}")
                        ) {
                            Text("Follow back")
                        }
                    }
                }
            }
        }

        item(key = "friends_feed_label") {
            Text(
                text = "Friends feed",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 6.dp)
            )
        }

        if (friendPosts.isEmpty()) {
            item(key = "friends_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 56.dp, horizontal = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Group,
                        contentDescription = null,
                        tint = FlexThemeTokens.colors.mutedText,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("No mutual friend posts yet", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "When you and someone else follow each other, their posts, stories, and video reposts appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlexThemeTokens.colors.mutedText
                    )
                }
            }
        } else {
            items(friendPosts, key = { "friend_${it.id}" }) { post ->
                val repostLabel = if (post.repostedByFriendId != null && post.repostedByFriendId in mutualIds && !post.repostedByFriendName.isNullOrBlank()) {
                    "${post.repostedByFriendName} reposted"
                } else null
                FlexPostCard(
                    post = post,
                    isLiked = state.likedPostIds.contains(post.id),
                    isReposted = state.repostedPostIds.contains(post.id),
                    isBookmarked = state.bookmarkedPostIds.contains(post.id),
                    isOwnPost = state.currentUser?.id == post.authorId,
                    likesCount = state.likesCountFor(post),
                    repostsCount = state.repostsCountFor(post),
                    repliesCount = state.repliesCountFor(post),
                    canSeeLikesCount = state.canSeeLikesCount(post),
                    isAlreadyBlocked = state.blockedUserIds.contains(post.authorId),
                    hasActiveStory = state.hasActiveStory(post.authorId),
                    storyViewed = !state.hasUnviewedStory(post.authorId),
                    repostedByLabel = repostLabel,
                    onAuthorClick = { onOpenProfile(post.authorId) },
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
                    onPollVote = { idx -> onPollVote(post.id, idx) }
                )
                HairlineDivider()
            }
        }
    }
}
