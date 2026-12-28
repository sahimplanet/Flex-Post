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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.ui.components.FlexAvatar
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.FlexThemeTokens

@Composable
fun ExploreScreen(
    state: FlexUiState,
    onSearchChange: (String) -> Unit,
    onToggleFollow: (String) -> Unit,
    onOpenProfile: (String) -> Unit,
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
    val query = state.searchQuery.trim()
    val blockedIds = state.blockedUserIds

    val suggestedCreators = remember(state.profiles, state.currentUser, state.blockedUsers, query) {
        state.profiles
            .filter { it.id != state.currentUser?.id && it.id !in blockedIds }
            .filter {
                query.isBlank() ||
                    it.displayName.contains(query, ignoreCase = true) ||
                    it.handle.contains(query, ignoreCase = true) ||
                    it.bio.contains(query, ignoreCase = true)
            }
    }

    val matchingPosts = remember(state.posts, state.blockedUsers, query) {
        if (query.isBlank()) emptyList()
        else state.posts.filter {
            it.authorId !in blockedIds && (
                it.content.contains(query, ignoreCase = true) ||
                    it.authorHandle.contains(query, ignoreCase = true) ||
                    it.topic?.contains(query, ignoreCase = true) == true
                )
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item(key = "explore_header") {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Text(
                    text = "Explore",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("explore_search_input"),
                    placeholder = { Text("Search threads, #topics, or people") },
                    singleLine = true,
                    shape = RoundedCornerShape(50),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = FlexThemeTokens.colors.mutedText
                        )
                    },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = stringResource(R.string.cd_clear)
                                )
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedBorderColor = FlexThemeTokens.colors.hairline,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        }

        if (query.isBlank()) {
            item(key = "trending_title") {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TrendingUp,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Trending on Flex",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            items(state.trendingTopics, key = { it.tag }) { topic ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSearchChange(topic.tag.removePrefix("#")) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = topic.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                        Text(
                            text = topic.tag,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = topic.postCountLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
        }

        item(key = "creators_title") {
            Text(
                text = if (query.isBlank()) "Who to follow" else "Matching people",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp)
            )
        }

        items(suggestedCreators, key = { it.id }) { profile ->
            val isFollowing = profile.id in state.followingUserIds
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp)
                    .clickable { onOpenProfile(profile.id) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    FlexAvatar(
                        avatarRes = profile.avatarRes,
                        initials = profile.avatarInitials,
                        colorIndex = profile.avatarColorIndex,
                        size = 44.dp,
                        avatarUriString = profile.avatarUriString,
                        hasActiveStory = state.hasActiveStory(profile.id),
                        storyViewed = !state.hasUnviewedStory(profile.id)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (profile.isVerified) VerifiedBadge(size = 14.dp)
                        }
                        Text(
                            text = "@${profile.handle}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                        if (profile.bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = profile.bio,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 2
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${profile.followersCount} followers" +
                                if (state.canSeeFollowingList(profile)) " · ${profile.followingCount} following"
                                else " · Following private",
                            style = MaterialTheme.typography.labelSmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = { onToggleFollow(profile.id) },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        colors = if (isFollowing) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurface
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier.testTag("follow_button_${profile.id}")
                    ) {
                        Text(if (isFollowing) stringResource(R.string.action_following) else stringResource(R.string.action_follow))
                    }
                }
            }
        }

        if (matchingPosts.isNotEmpty()) {
            item(key = "matching_posts_title") {
                Text(
                    text = "Matching threads",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp)
                )
            }
            items(matchingPosts, key = { "search_${it.id}" }) { post ->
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
