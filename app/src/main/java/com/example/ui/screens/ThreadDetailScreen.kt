package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.FlexPost
import com.example.data.model.FlexUiState
import com.example.ui.components.FlexPostCard
import com.example.ui.components.HairlineDivider
import com.example.ui.theme.FlexThemeTokens

@Composable
fun ThreadDetailScreen(
    rootPostId: String,
    state: FlexUiState,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onLike: (FlexPost) -> Unit,
    onRepost: (FlexPost) -> Unit,
    onQuote: (FlexPost) -> Unit,
    onShare: (FlexPost) -> Unit,
    onBookmark: (FlexPost) -> Unit,
    onBlock: (FlexPost) -> Unit,
    onReport: (FlexPost) -> Unit,
    onDelete: (FlexPost) -> Unit,
    onPollVote: (String, Int) -> Unit,
    onSendReply: (FlexPost, String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val rootPost = state.posts.find { it.id == rootPostId }
    val replies = remember(state.posts, rootPostId, state.blockedUsers) {
        state.posts
            .filter { it.parentPostId == rootPostId && it.authorId !in state.blockedUserIds }
            .sortedBy { it.createdAtMillis }
    }
    var replyDraft by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("thread_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back)
                )
            }
            Text(
                text = "Thread",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        HairlineDivider()

        if (rootPost == null) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("This thread is no longer available.", style = MaterialTheme.typography.titleMedium)
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp)
        ) {
            item(key = "root_${rootPost.id}") {
                FlexPostCard(
                    post = rootPost,
                    isLiked = state.likedPostIds.contains(rootPost.id),
                    isReposted = state.repostedPostIds.contains(rootPost.id),
                    isBookmarked = state.bookmarkedPostIds.contains(rootPost.id),
                    isOwnPost = state.currentUser?.id == rootPost.authorId,
                    likesCount = state.likesCountFor(rootPost),
                    repostsCount = state.repostsCountFor(rootPost),
                    repliesCount = state.repliesCountFor(rootPost),
                    canSeeLikesCount = state.canSeeLikesCount(rootPost),
                    isAlreadyBlocked = state.blockedUserIds.contains(rootPost.authorId),
                    showThreadConnectorBelow = replies.isNotEmpty(),
                    hasActiveStory = state.hasActiveStory(rootPost.authorId),
                    storyViewed = !state.hasUnviewedStory(rootPost.authorId),
                    onAuthorClick = { onOpenProfile(rootPost.authorId) },
                    onPostClick = {},
                    onLikeClick = { onLike(rootPost) },
                    onReplyClick = {},
                    onRepostClick = { onRepost(rootPost) },
                    onQuoteClick = { onQuote(rootPost) },
                    onShareClick = { onShare(rootPost) },
                    onBookmarkClick = { onBookmark(rootPost) },
                    onBlockUserClick = { onBlock(rootPost) },
                    onReportClick = { onReport(rootPost) },
                    onDeleteClick = {
                        onDelete(rootPost)
                        onBack()
                    },
                    onPollVote = { idx -> onPollVote(rootPost.id, idx) },
                    autoPlayVideo = state.preferences.autoPlayMedia
                )
                HairlineDivider()
            }

            if (replies.isNotEmpty()) {
                item(key = "replies_header") {
                    Text(
                        text = "${replies.size} ${if (replies.size == 1) "reply" else "replies"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = FlexThemeTokens.colors.mutedText,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            itemsIndexed(replies, key = { _, r -> r.id }) { index, reply ->
                FlexPostCard(
                    post = reply,
                    isLiked = state.likedPostIds.contains(reply.id),
                    isReposted = state.repostedPostIds.contains(reply.id),
                    isBookmarked = state.bookmarkedPostIds.contains(reply.id),
                    isOwnPost = state.currentUser?.id == reply.authorId,
                    likesCount = state.likesCountFor(reply),
                    repostsCount = state.repostsCountFor(reply),
                    repliesCount = 0,
                    canSeeLikesCount = state.canSeeLikesCount(reply),
                    isAlreadyBlocked = state.blockedUserIds.contains(reply.authorId),
                    showThreadConnectorBelow = index < replies.lastIndex && reply.authorId == rootPost.authorId,
                    hasActiveStory = state.hasActiveStory(reply.authorId),
                    storyViewed = !state.hasUnviewedStory(reply.authorId),
                    onAuthorClick = { onOpenProfile(reply.authorId) },
                    onPostClick = {},
                    onLikeClick = { onLike(reply) },
                    onReplyClick = {},
                    onRepostClick = { onRepost(reply) },
                    onQuoteClick = { onQuote(reply) },
                    onShareClick = { onShare(reply) },
                    onBookmarkClick = { onBookmark(reply) },
                    onBlockUserClick = { onBlock(reply) },
                    onReportClick = { onReport(reply) },
                    onDeleteClick = { onDelete(reply) },
                    onPollVote = { idx -> onPollVote(reply.id, idx) }
                )
                HairlineDivider()
            }
        }

        // Inline reply composer
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.navigationBarsPadding()) {
                HairlineDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { if (it.length <= 500) replyDraft = it },
                        placeholder = {
                            Text(
                                if (state.isSignedIn) "Reply to @${rootPost.authorHandle}..."
                                else "Sign in to reply..."
                            )
                        },
                        singleLine = false,
                        maxLines = 4,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("thread_reply_input")
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            onSendReply(rootPost, replyDraft)
                            if (state.isSignedIn && replyDraft.isNotBlank()) {
                                replyDraft = ""
                            }
                        },
                        modifier = Modifier.testTag("thread_reply_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send reply",
                            tint = if (replyDraft.isNotBlank()) MaterialTheme.colorScheme.primary
                            else FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}
