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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

private enum class ProfileTab(val label: String) {
    THREADS("Threads"),
    REPLIES("Replies"),
    REPOSTS("Reposts"),
    SAVED("Saved")
}

@Composable
fun ProfileScreen(
    state: FlexUiState,
    onOpenAuth: () -> Unit,
    onOpenSettings: () -> Unit,
    onEditProfile: (String, String, String) -> Unit,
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
    var showEditDialog by remember { mutableStateOf(false) }

    if (user == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(52.dp)
            )
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Sign in to build your Flex profile",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Sign in with Google, email, or Twilio phone verification to publish threads, control privacy visibility, and manage your block list.",
                style = MaterialTheme.typography.bodyMedium,
                color = FlexThemeTokens.colors.mutedText
            )
            Spacer(modifier = Modifier.height(22.dp))
            Button(
                onClick = onOpenAuth,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("profile_sign_in_button")
            ) {
                Icon(Icons.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Sign in or create account")
            }
            Spacer(modifier = Modifier.weight(1f))
            VersionFooter()
        }
        return
    }

    val tabPosts = remember(state.posts, selectedTab, user.id, state.repostedPostIds, state.bookmarkedPostIds) {
        when (selectedTab) {
            ProfileTab.THREADS -> state.posts.filter { it.authorId == user.id && it.parentPostId == null }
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
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    FlexAvatar(
                        avatarRes = user.avatarRes,
                        initials = user.avatarInitials,
                        colorIndex = user.avatarColorIndex,
                        size = 70.dp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showEditDialog = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit profile")
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("profile_settings_button")
                        ) {
                            Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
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
                    text = "@${user.handle} · Signed in via ${user.authProvider.label}",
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
                                text = "Phone verified via Twilio",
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
                Spacer(modifier = Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = "${user.followersCount} followers (${user.privacy.followersVisibility.shortLabel})",
                        style = MaterialTheme.typography.labelMedium,
                        color = FlexThemeTokens.colors.mutedText
                    )
                    Text(
                        text = "${state.followingUserIds.size} following (${user.privacy.followingVisibility.shortLabel})",
                        style = MaterialTheme.typography.labelMedium,
                        color = FlexThemeTokens.colors.mutedText
                    )
                }
            }
        }

        item(key = "profile_tabs") {
            val idx = ProfileTab.entries.indexOf(selectedTab)
            SecondaryTabRow(
                selectedTabIndex = idx,
                containerColor = MaterialTheme.colorScheme.background,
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
                                fontWeight = if (index == idx) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }
        }

        if (tabPosts.isEmpty()) {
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
                    onPollVote = { idx -> onPollVote(post.id, idx) }
                )
                HairlineDivider()
            }
        }

        item(key = "profile_version_footer") {
            VersionFooter()
        }
    }

    if (showEditDialog) {
        var name by remember { mutableStateOf(user.displayName) }
        var bio by remember { mutableStateOf(user.bio) }
        var website by remember { mutableStateOf(user.website.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = { Text("Edit Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Display name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = bio,
                        onValueChange = { if (it.length <= 160) bio = it },
                        label = { Text("Bio") },
                        minLines = 2
                    )
                    OutlinedTextField(
                        value = website,
                        onValueChange = { website = it },
                        label = { Text("Website") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditProfile(name, bio, website)
                        showEditDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
