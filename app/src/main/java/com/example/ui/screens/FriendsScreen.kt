package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.ui.components.FlexAvatar
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

@Composable
fun FriendsScreen(
    state: FlexUiState,
    onOpenSettings: () -> Unit,
    onToggleFollow: (String) -> Unit,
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
    val friendPosts = remember(state.posts, mutualIds, state.blockedUsers) {
        state.posts
            .filter { it.parentPostId == null && it.authorId in mutualIds && it.authorId !in state.blockedUserIds }
            .sortedByDescending { it.createdAtMillis }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item(key = "friends_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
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
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
                }
            }
            HairlineDivider()
        }

        if (followBackProfiles.isNotEmpty()) {
            item(key = "follow_back_label") {
                Text(
                    text = "Follows you — follow back to add as Friend",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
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
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FlexAvatar(
                            avatarRes = profile.avatarRes,
                            initials = profile.avatarInitials,
                            colorIndex = profile.avatarColorIndex,
                            size = 42.dp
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
                text = "Friends timeline",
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
                        "When you and someone else follow each other, their posts appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlexThemeTokens.colors.mutedText
                    )
                }
            }
        } else {
            items(friendPosts, key = { "friend_${it.id}" }) { post ->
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

        item(key = "friends_version_footer") {
            VersionFooter()
        }
    }
}
