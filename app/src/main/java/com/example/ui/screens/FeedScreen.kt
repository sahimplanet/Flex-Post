package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import com.example.data.model.FeedTab
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.data.repository.FlexStarterData
import com.example.ui.components.FlexPostCard
import com.example.ui.components.FlexWordmark
import com.example.ui.components.HairlineDivider
import com.example.ui.components.SupabaseStatusBanner
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

@Composable
fun FeedScreen(
    state: FlexUiState,
    onSelectTab: (FeedTab) -> Unit,
    onSelectTopic: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAuth: () -> Unit,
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
    val blockedIds = state.blockedUserIds
    val visiblePosts = remember(
        state.posts,
        state.selectedFeedTab,
        state.selectedTopicFilter,
        state.followingUserIds,
        state.blockedUsers,
        state.currentUser
    ) {
        state.posts
            .filter { it.parentPostId == null }
            .filter { it.authorId !in blockedIds }
            .filter { post ->
                if (state.selectedFeedTab == FeedTab.FOLLOWING) {
                    post.authorId in state.followingUserIds || post.authorId == state.currentUser?.id
                } else {
                    true
                }
            }
            .filter { post ->
                state.selectedTopicFilter == "All" ||
                    post.topic.equals(state.selectedTopicFilter, ignoreCase = true)
            }
            .sortedByDescending { it.createdAtMillis }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item(key = "feed_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FlexWordmark()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!state.isSignedIn) {
                        Button(
                            onClick = onOpenAuth,
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("header_sign_in_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Login,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_sign_in))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("header_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_settings),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }

        item(key = "feed_tabs") {
            val selectedIndex = FeedTab.entries.indexOf(state.selectedFeedTab)
            SecondaryTabRow(
                selectedTabIndex = selectedIndex,
                containerColor = MaterialTheme.colorScheme.background,
                divider = { HairlineDivider() }
            ) {
                FeedTab.entries.forEachIndexed { index, tab ->
                    Tab(
                        selected = index == selectedIndex,
                        onClick = { onSelectTab(tab) },
                        modifier = Modifier.testTag("feed_tab_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (index == selectedIndex) MaterialTheme.colorScheme.onBackground
                                else FlexThemeTokens.colors.mutedText
                            )
                        }
                    )
                }
            }
        }

        item(key = "topic_filters") {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(FlexStarterData.topics) { topic ->
                    val selected = state.selectedTopicFilter == topic
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectTopic(topic) },
                        label = { Text(topic) },
                        shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.testTag("topic_chip_${topic.lowercase()}")
                    )
                }
            }
        }

        if (!state.isSupabaseConfigured) {
            item(key = "supabase_banner") {
                SupabaseStatusBanner(onConfigureInfoClick = onOpenSettings)
            }
        }

        if (!state.isSignedIn) {
            item(key = "guest_cta_card") {
                Surface(
                    onClick = onOpenAuth,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("guest_join_banner"),
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline)
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.auth_banner_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.auth_banner_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                        Text(
                            text = "Join →",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        if (visiblePosts.isEmpty()) {
            item(key = "empty_feed") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 64.dp, horizontal = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "No threads match this view yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Try switching back to For you or picking a different topic.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                }
            }
        } else {
            items(visiblePosts, key = { it.id }) { post ->
                val hasSelfContinuation = state.posts.any {
                    it.parentPostId == post.id && it.authorId == post.authorId && it.authorId !in blockedIds
                }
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
                    showThreadConnectorBelow = hasSelfContinuation,
                    compact = state.preferences.compactDensity,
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

                // Show first author-continuation line inline for a true Threads feel
                val inlineContinuation = state.posts.firstOrNull {
                    it.parentPostId == post.id && it.authorId == post.authorId && it.authorId !in blockedIds
                }
                if (inlineContinuation != null) {
                    Surface(
                        onClick = { onOpenThread(post) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 72.dp, end = 16.dp, bottom = 10.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = inlineContinuation.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "View full thread →",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                HairlineDivider()
            }
        }

        item(key = "feed_version_footer") {
            VersionFooter()
        }
    }
}
