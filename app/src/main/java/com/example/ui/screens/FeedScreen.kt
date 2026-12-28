package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.CustomFeedTab
import com.example.data.model.FeedTab
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedScreen(
    state: FlexUiState,
    onSelectCustomTab: (CustomFeedTab) -> Unit,
    onAddAiTabClick: () -> Unit,
    onRefresh: () -> Unit,
    onComposeClick: () -> Unit,
    onSearchClick: () -> Unit,
    onOpenAuth: () -> Unit,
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
    val blockedIds = state.blockedUserIds
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val activeCustomTab = remember(state.customFeedTabs, state.selectedCustomTabId) {
        state.customFeedTabs.firstOrNull { it.id == state.selectedCustomTabId }
    }

    val visiblePosts = remember(
        state.posts,
        state.selectedFeedTab,
        state.selectedTopicFilter,
        activeCustomTab,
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
                val filter = state.selectedTopicFilter
                if (filter == "All") true
                else {
                    val keywords = activeCustomTab?.keywords.orEmpty()
                    post.topic.equals(filter, ignoreCase = true) ||
                        post.content.contains(filter, ignoreCase = true) ||
                        keywords.any { kw ->
                            post.topic.equals(kw, ignoreCase = true) ||
                                post.content.contains(kw, ignoreCase = true)
                        }
                }
            }
            .sortedByDescending { it.createdAtMillis }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize()
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 100.dp)
        ) {
            // Top bar matching screenshot: [+] circular left, centered "Flex", search right
            item(key = "feed_header") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .size(48.dp)
                            .align(Alignment.CenterStart)
                    ) {
                        IconButton(
                            onClick = onComposeClick,
                            modifier = Modifier.testTag("top_left_compose_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.cd_compose_thread),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.app_name),
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 22.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                scope.launch { listState.animateScrollToItem(0) }
                                onRefresh()
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("feed_logo_refresh")
                    )

                    IconButton(
                        onClick = onSearchClick,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .testTag("top_right_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.cd_search),
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Horizontal feed tabs: For You | Following | [+ AI Topic Tab]
            item(key = "custom_feed_tabs") {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    items(state.customFeedTabs, key = { it.id }) { tab ->
                        val selected = state.selectedCustomTabId == tab.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clickable { onSelectCustomTab(tab) }
                                .padding(top = 8.dp)
                                .testTag("feed_custom_tab_${tab.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                if (tab.isSparkle || tab.isAiGenerated) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.onBackground
                                    else FlexThemeTokens.colors.mutedText
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .width(if (selected) 56.dp else 0.dp)
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }

                    item(key = "add_ai_topic_tab") {
                        IconButton(
                            onClick = onAddAiTabClick,
                            modifier = Modifier
                                .padding(bottom = 4.dp)
                                .testTag("add_ai_tab_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Create custom AI topic tab",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
                HairlineDivider()
            }

            // Full-width soft cyan banner matching screenshot when signed out
            if (!state.isSignedIn) {
                item(key = "public_timeline_banner") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clickable(onClick = onOpenAuth)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag("public_timeline_signin_banner"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Viewing public timeline · Tap here to sign in",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (visiblePosts.isEmpty()) {
                item(key = "empty_feed") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 36.dp, vertical = 96.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = null,
                            tint = FlexThemeTokens.colors.mutedText.copy(alpha = 0.85f),
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No posts yet",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Pull down to refresh, or tap + at the top left to share your first post.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FlexThemeTokens.colors.mutedText,
                            textAlign = TextAlign.Center
                        )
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
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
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
        }
    }
}
