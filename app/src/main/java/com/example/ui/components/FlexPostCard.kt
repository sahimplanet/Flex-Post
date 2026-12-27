package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FormatQuote
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FlexPost
import com.example.data.model.PollData
import com.example.data.model.QuotedPost
import com.example.ui.theme.FlexThemeTokens

@Composable
fun FlexPostCard(
    post: FlexPost,
    isLiked: Boolean,
    isReposted: Boolean,
    isBookmarked: Boolean,
    isOwnPost: Boolean,
    likesCount: Int,
    repostsCount: Int,
    repliesCount: Int,
    canSeeLikesCount: Boolean,
    isAlreadyBlocked: Boolean,
    showThreadConnectorBelow: Boolean = false,
    compact: Boolean = false,
    onPostClick: () -> Unit,
    onLikeClick: () -> Unit,
    onReplyClick: () -> Unit,
    onRepostClick: () -> Unit,
    onQuoteClick: () -> Unit,
    onShareClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onBlockUserClick: () -> Unit,
    onReportClick: () -> Unit,
    onDeleteClick: () -> Unit,
    onPollVote: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val verticalPad = if (compact) 10.dp else 14.dp

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onPostClick)
            .padding(horizontal = 16.dp)
            .padding(top = verticalPad, bottom = if (showThreadConnectorBelow) 4.dp else verticalPad)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Left gutter: avatar + optional Threads-style vertical connector line
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.width(44.dp)
            ) {
                FlexAvatar(
                    avatarRes = post.authorAvatarRes,
                    initials = post.authorInitials,
                    colorIndex = post.authorColorIndex,
                    size = 40.dp,
                    avatarUriString = post.authorAvatarUriString
                )
                if (showThreadConnectorBelow) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(1.dp))
                            .background(FlexThemeTokens.colors.threadLine)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Right content column
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = post.authorName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (post.authorVerified) {
                            VerifiedBadge(size = 14.dp)
                        }
                        Text(
                            text = "@${post.authorHandle} · ${post.timestampLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.testTag("post_more_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = stringResource(R.string.cd_more_options),
                                tint = FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_quote)) },
                                leadingIcon = { Icon(Icons.Outlined.FormatQuote, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onQuoteClick()
                                }
                            )
                            if (isOwnPost) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(R.string.action_delete_post),
                                            color = FlexThemeTokens.colors.dangerCrimson
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = null,
                                            tint = FlexThemeTokens.colors.dangerCrimson
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteClick()
                                    }
                                )
                            } else {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            if (isAlreadyBlocked) "Already blocked"
                                            else "Block @${post.authorHandle}"
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Block,
                                            contentDescription = null,
                                            tint = if (isAlreadyBlocked) FlexThemeTokens.colors.mutedText
                                            else FlexThemeTokens.colors.dangerCrimson
                                        )
                                    },
                                    enabled = !isAlreadyBlocked,
                                    onClick = {
                                        menuExpanded = false
                                        onBlockUserClick()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Report post") },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Rounded.Flag,
                                            contentDescription = null,
                                            tint = FlexThemeTokens.colors.warningAmber
                                        )
                                    },
                                    onClick = {
                                        menuExpanded = false
                                        onReportClick()
                                    }
                                )
                            }
                        }
                    }
                }

                // Thread badge (e.g., 1/2) & topic chip
                if (post.threadPosition != null && post.threadTotal != null) {
                    Text(
                        text = "Thread ${post.threadPosition}/${post.threadTotal}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                Text(
                    text = post.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Attached drawable or picked photo URI
                if (post.mediaResId != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    val previewPainter = if (LocalInspectionMode.current) painterResource(post.mediaResId) else null
                    AsyncImage(
                        model = post.mediaResId,
                        contentDescription = stringResource(R.string.cd_post_image),
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                } else if (!post.mediaUriString.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    AsyncImage(
                        model = post.mediaUriString,
                        contentDescription = stringResource(R.string.cd_post_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }

                // Interactive poll
                if (post.poll != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    PollCard(poll = post.poll, onVote = onPollVote)
                }

                // Quoted post preview
                if (post.quotedPost != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    QuotedPostPreview(quoted = post.quotedPost)
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Action Row — strictly 1 like per user (including own posts)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LikeActionButton(
                        liked = isLiked,
                        count = likesCount,
                        showCount = canSeeLikesCount,
                        onClick = onLikeClick,
                        testTag = "like_button_${post.id}"
                    )

                    ActionMetricButton(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        contentDescription = stringResource(R.string.action_reply),
                        label = if (repliesCount > 0) repliesCount.toString() else "",
                        active = false,
                        activeColor = MaterialTheme.colorScheme.primary,
                        onClick = onReplyClick,
                        testTag = "reply_button_${post.id}"
                    )

                    ActionMetricButton(
                        icon = if (isReposted) Icons.Rounded.Repeat else Icons.Outlined.Repeat,
                        contentDescription = stringResource(R.string.action_repost),
                        label = if (repostsCount > 0) repostsCount.toString() else "",
                        active = isReposted,
                        activeColor = FlexThemeTokens.colors.repostEmerald,
                        onClick = onRepostClick,
                        testTag = "repost_button_${post.id}"
                    )

                    IconButton(
                        onClick = onBookmarkClick,
                        modifier = Modifier.testTag("bookmark_button_${post.id}")
                    ) {
                        Icon(
                            imageVector = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = stringResource(R.string.action_bookmark),
                            tint = if (isBookmarked) MaterialTheme.colorScheme.primary else FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    IconButton(
                        onClick = onShareClick,
                        modifier = Modifier.testTag("share_button_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = stringResource(R.string.action_share),
                            tint = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LikeActionButton(
    liked: Boolean,
    count: Int,
    showCount: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    val scale by animateFloatAsState(
        targetValue = if (liked) 1.14f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "like_scale"
    )
    val tint by animateColorAsState(
        targetValue = if (liked) FlexThemeTokens.colors.likeRose else FlexThemeTokens.colors.mutedText,
        label = "like_color"
    )

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = if (liked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
            contentDescription = stringResource(R.string.action_like),
            tint = tint,
            modifier = Modifier
                .size(19.dp)
                .scale(scale)
        )
        if (showCount) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.VisibilityOff,
                contentDescription = "Likes count hidden by privacy setting",
                tint = FlexThemeTokens.colors.mutedText.copy(alpha = 0.65f),
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun ActionMetricButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    label: String,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String
) {
    val tint = if (active) activeColor else FlexThemeTokens.colors.mutedText
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(19.dp)
        )
        if (label.isNotEmpty()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint
            )
        }
    }
}

@Composable
private fun QuotedPostPreview(quoted: QuotedPost) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = quoted.authorName,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (quoted.authorVerified) {
                    VerifiedBadge(size = 13.dp)
                }
                Text(
                    text = "@${quoted.authorHandle} · ${quoted.timestampLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = quoted.content,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PollCard(
    poll: PollData,
    onVote: (Int) -> Unit
) {
    val hasVoted = poll.userVotedIndex != null
    val total = poll.totalVotes.coerceAtLeast(1)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = poll.question,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            poll.options.forEachIndexed { idx, optionText ->
                val votes = poll.voteCounts.getOrElse(idx) { 0 }
                val fraction = if (hasVoted) (votes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                val isSelected = poll.userVotedIndex == idx
                val pct = if (hasVoted) ((votes * 100f) / total).toInt() else 0

                val barColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceVariant
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(enabled = !hasVoted) { onVote(idx) }
                ) {
                    if (hasVoted && fraction > 0f) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
                            drawRect(
                                color = barColor,
                                size = size.copy(width = size.width * fraction)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = optionText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (hasVoted) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "$pct%",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                }
            }
            Text(
                text = if (hasVoted) "${poll.totalVotes} votes · You voted once" else "${poll.totalVotes} votes · Tap to vote",
                style = MaterialTheme.typography.labelSmall,
                color = FlexThemeTokens.colors.mutedText
            )
        }
    }
}
