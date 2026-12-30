package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.FlexUiState
import com.example.ui.components.FlexAvatar
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VerifiedBadge
import com.example.ui.theme.FlexThemeTokens

private enum class InboxTab(val label: String) {
    MESSAGES("Messages"),
    ACTIVITY("Activity")
}

private val ActiveGreen = Color(0xFF16A34A)

@Composable
fun InboxScreen(
    state: FlexUiState,
    onOpenSettings: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onMarkAllActivityRead: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onSendMessage: (String, String) -> Unit,
    onOpenSupportChat: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(InboxTab.MESSAGES) }
    var activeConversationId by remember { mutableStateOf<String?>(null) }

    val activeConversation = state.conversations.find { it.id == activeConversationId }
    if (activeConversation != null) {
        ChatDetailPane(
            conversation = activeConversation,
            isSignedIn = state.isSignedIn,
            onBack = { activeConversationId = null },
            onOpenProfile = { onOpenProfile(activeConversation.peerId) },
            onSend = { text -> onSendMessage(activeConversation.id, text) },
            modifier = modifier
        )
        return
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Inbox",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Row {
                if (selectedTab == InboxTab.ACTIVITY) {
                    IconButton(onClick = onMarkAllActivityRead) {
                        Icon(Icons.Rounded.DoneAll, contentDescription = "Mark all read", tint = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = stringResource(R.string.cd_settings))
                }
            }
        }

        val idx = InboxTab.entries.indexOf(selectedTab)
        SecondaryTabRow(
            selectedTabIndex = idx,
            containerColor = MaterialTheme.colorScheme.background,
            divider = { HairlineDivider() }
        ) {
            InboxTab.entries.forEachIndexed { index, tab ->
                Tab(
                    selected = index == idx,
                    onClick = { selectedTab = tab },
                    modifier = Modifier.testTag("inbox_tab_${tab.name.lowercase()}"),
                    text = {
                        Text(
                            tab.label,
                            fontWeight = if (index == idx) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                )
            }
        }

        when (selectedTab) {
            InboxTab.MESSAGES -> {
                val visibleConvos = state.conversations.filter { it.peerId !in state.blockedUserIds }
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 100.dp)
                ) {
                    items(visibleConvos, key = { it.id }) { convo ->
                        val lastMsg = convo.messages.lastOrNull()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onOpenConversation(convo.id)
                                    activeConversationId = convo.id
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("conversation_row_${convo.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                FlexAvatar(
                                    avatarRes = null,
                                    initials = convo.peerInitials,
                                    colorIndex = convo.peerColorIndex,
                                    size = 46.dp,
                                    hasActiveStory = state.hasActiveStory(convo.peerId),
                                    storyViewed = !state.hasUnviewedStory(convo.peerId)
                                )
                                if (convo.isActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(13.dp)
                                            .align(Alignment.BottomEnd)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.background)
                                            .padding(2.dp)
                                            .clip(CircleShape)
                                            .background(ActiveGreen)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(convo.peerName, style = MaterialTheme.typography.titleSmall)
                                    if (convo.peerVerified) VerifiedBadge(size = 14.dp)
                                    if (convo.isActive) {
                                        ActiveStatusBadge()
                                    }
                                }
                                if (convo.isPeerTyping) {
                                    Text(
                                        text = "typing...",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Medium
                                    )
                                } else if (lastMsg != null) {
                                    Text(
                                        text = lastMsg.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (convo.unreadCount > 0) MaterialTheme.colorScheme.onBackground
                                        else FlexThemeTokens.colors.mutedText,
                                        fontWeight = if (convo.unreadCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = lastMsg?.timestampLabel.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FlexThemeTokens.colors.mutedText
                                )
                                if (convo.unreadCount > 0) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                }
                            }
                        }
                        HairlineDivider()
                    }
                }
            }

            InboxTab.ACTIVITY -> {
                ActivityScreen(
                    state = state,
                    onMarkAllRead = onMarkAllActivityRead,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        }

        SupportAgentFab(
            onClick = onOpenSupportChat,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 18.dp)
        )
    }
}

@Composable
private fun SupportAgentFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "support_fab_glow")
    val ringRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(5200, easing = LinearEasing)),
        label = "fab_ring_rotation"
    )
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.65f,
        animationSpec = infiniteRepeatable(tween(1800), RepeatMode.Reverse),
        label = "fab_glow_alpha"
    )

    Box(
        modifier = modifier.size(64.dp),
        contentAlignment = Alignment.Center
    ) {
        // Soft luminous outer halo (Meta AI–style)
        Box(
            modifier = Modifier
                .size(64.dp)
                .alpha(glowAlpha)
                .rotate(ringRotation)
                .clip(CircleShape)
                .background(
                    Brush.sweepGradient(SupportGradientColors)
                )
        )
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            modifier = Modifier
                .size(56.dp)
                .shadow(8.dp, CircleShape, ambientColor = Color(0xFF3A7BD5), spotColor = Color(0xFF8B5CF6))
                .testTag("inbox_support_agent_fab")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(ringRotation)
                        .clip(CircleShape)
                        .background(Brush.sweepGradient(SupportGradientColors))
                )
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Open support assistant",
                        tint = Color(0xFF3A7BD5),
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveStatusBadge() {
    Surface(
        color = ActiveGreen.copy(alpha = 0.14f),
        shape = RoundedCornerShape(999.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(ActiveGreen)
            )
            Text(
                text = "Active",
                style = MaterialTheme.typography.labelSmall,
                color = ActiveGreen,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun TypingIndicatorBubble(peerName: String) {
    val transition = rememberInfiniteTransition(label = "typing_dots")
    val alpha1 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600), RepeatMode.Reverse),
        label = "dot1"
    )
    val alpha2 by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.3f,
        animationSpec = infiniteRepeatable(tween(600, delayMillis = 150), RepeatMode.Reverse),
        label = "dot2"
    )
    val alpha3 by transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(600, delayMillis = 300), RepeatMode.Reverse),
        label = "dot3"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("chat_typing_indicator"),
        horizontalArrangement = Arrangement.Start
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(alpha1, alpha2, alpha3).forEach { a ->
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(a)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                Text(
                    text = "$peerName is typing...",
                    style = MaterialTheme.typography.labelSmall,
                    color = FlexThemeTokens.colors.mutedText
                )
            }
        }
    }
}

@Composable
private fun ChatDetailPane(
    conversation: Conversation,
    isSignedIn: Boolean,
    onBack: () -> Unit,
    onOpenProfile: () -> Unit,
    onSend: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    var draft by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenProfile)
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlexAvatar(
                    avatarRes = null,
                    initials = conversation.peerInitials,
                    colorIndex = conversation.peerColorIndex,
                    size = 36.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(conversation.peerName, style = MaterialTheme.typography.titleSmall)
                        if (conversation.peerVerified) VerifiedBadge(size = 13.dp)
                        if (conversation.isActive) ActiveStatusBadge()
                    }
                    Text(
                        text = if (conversation.isPeerTyping) "typing..." else "@${conversation.peerHandle}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (conversation.isPeerTyping) MaterialTheme.colorScheme.primary else FlexThemeTokens.colors.mutedText
                    )
                }
            }
        }
        HairlineDivider()

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(conversation.messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isFromMe) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(
                            topStart = 18.dp,
                            topEnd = 18.dp,
                            bottomStart = if (msg.isFromMe) 18.dp else 4.dp,
                            bottomEnd = if (msg.isFromMe) 4.dp else 18.dp
                        ),
                        color = if (msg.isFromMe) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (msg.isFromMe) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = msg.timestampLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.isFromMe) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.78f)
                                else FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.align(Alignment.End)
                            )
                        }
                    }
                }
            }

            if (conversation.isPeerTyping) {
                item(key = "typing_indicator") {
                    TypingIndicatorBubble(peerName = conversation.peerName.substringBefore(" "))
                }
            }
        }

        HairlineDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { if (it.length <= 500) draft = it },
                placeholder = { Text(if (isSignedIn) "Write a message..." else "Sign in to message...") },
                singleLine = true,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .weight(1f)
                    .testTag("dm_input")
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = {
                    onSend(draft)
                    if (isSignedIn && draft.isNotBlank()) draft = ""
                },
                modifier = Modifier.testTag("dm_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = "Send message",
                    tint = if (draft.isNotBlank()) MaterialTheme.colorScheme.primary else FlexThemeTokens.colors.mutedText
                )
            }
        }
    }
}
