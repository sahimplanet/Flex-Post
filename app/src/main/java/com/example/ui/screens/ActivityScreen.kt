package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.model.ActivityType
import com.example.data.model.FlexUiState
import com.example.ui.components.FlexAvatar
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

private enum class ActivityFilter(val label: String) {
    ALL("All"),
    LIKES("Likes"),
    REPLIES("Replies"),
    REPOSTS("Reposts"),
    FOLLOWS("Follows")
}

@Composable
fun ActivityScreen(
    state: FlexUiState,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf(ActivityFilter.ALL) }
    val blockedHandles = remember(state.blockedUsers) {
        state.blockedUsers.map { it.handle.lowercase() }.toSet()
    }
    val items = remember(state.activityItems, selectedFilter, blockedHandles) {
        state.activityItems
            .filter { it.actorHandle.lowercase() !in blockedHandles }
            .filter { item ->
                when (selectedFilter) {
                    ActivityFilter.ALL -> true
                    ActivityFilter.LIKES -> item.type == ActivityType.LIKE
                    ActivityFilter.REPLIES -> item.type == ActivityType.REPLY || item.type == ActivityType.MENTION
                    ActivityFilter.REPOSTS -> item.type == ActivityType.REPOST
                    ActivityFilter.FOLLOWS -> item.type == ActivityType.FOLLOW
                }
            }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 100.dp)
    ) {
        item(key = "activity_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Activity",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                IconButton(
                    onClick = onMarkAllRead,
                    modifier = Modifier.testTag("mark_all_read_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoneAll,
                        contentDescription = "Mark all activity as read",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        item(key = "activity_filters") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                items(ActivityFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        shape = RoundedCornerShape(50),
                        modifier = Modifier.testTag("activity_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        items(items, key = { it.id }) { item ->
            val (badgeIcon, badgeTint, actionVerb) = when (item.type) {
                ActivityType.LIKE -> Triple(Icons.Rounded.Favorite, FlexThemeTokens.colors.likeRose, "liked your post")
                ActivityType.REPLY -> Triple(Icons.Rounded.ChatBubble, MaterialTheme.colorScheme.primary, "replied to you")
                ActivityType.REPOST -> Triple(Icons.Rounded.Repeat, FlexThemeTokens.colors.repostEmerald, "reposted your thread")
                ActivityType.FOLLOW -> Triple(Icons.Rounded.PersonAdd, MaterialTheme.colorScheme.primary, "followed you")
                ActivityType.MENTION -> Triple(Icons.Rounded.AlternateEmail, MaterialTheme.colorScheme.primary, "mentioned you")
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (item.isUnread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
                        else MaterialTheme.colorScheme.background
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(modifier = Modifier.size(44.dp)) {
                    FlexAvatar(
                        avatarRes = null,
                        initials = item.actorInitials,
                        colorIndex = item.actorColorIndex,
                        size = 40.dp
                    )
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(badgeTint),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                                append(item.actorName)
                            }
                            append(" $actionVerb")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (!item.postPreview.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = item.postPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText,
                            maxLines = 2
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.timestampLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = FlexThemeTokens.colors.mutedText
                )
            }
            HairlineDivider()
        }

        item(key = "activity_version_footer") {
            VersionFooter()
        }
    }
}
