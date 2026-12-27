package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.draw.clip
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
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

private enum class InboxTab(val label: String) {
    MESSAGES("Messages"),
    ACTIVITY("Activity")
}

@Composable
fun InboxScreen(
    state: FlexUiState,
    onOpenSettings: () -> Unit,
    onMarkAllActivityRead: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onSendMessage: (String, String) -> Unit,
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
            onSend = { text -> onSendMessage(activeConversation.id, text) },
            modifier = modifier
        )
        return
    }

    Column(modifier = modifier.fillMaxSize()) {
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
                            FlexAvatar(
                                avatarRes = null,
                                initials = convo.peerInitials,
                                colorIndex = convo.peerColorIndex,
                                size = 46.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(convo.peerName, style = MaterialTheme.typography.titleSmall)
                                    if (convo.peerVerified) VerifiedBadge(size = 14.dp)
                                    Text(
                                        "@${convo.peerHandle}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FlexThemeTokens.colors.mutedText
                                    )
                                }
                                if (lastMsg != null) {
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
                    item(key = "inbox_messages_footer") {
                        VersionFooter()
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
}

@Composable
private fun ChatDetailPane(
    conversation: Conversation,
    isSignedIn: Boolean,
    onBack: () -> Unit,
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
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(conversation.peerName, style = MaterialTheme.typography.titleSmall)
                    if (conversation.peerVerified) VerifiedBadge(size = 13.dp)
                }
                Text(
                    "@${conversation.peerHandle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = FlexThemeTokens.colors.mutedText
                )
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
            item(key = "chat_version_footer") {
                VersionFooter()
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
