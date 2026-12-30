package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.remote.Base44ConversationStore
import com.example.data.remote.Base44SupportClient
import com.example.data.remote.SupportMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

data class SupportChatUiState(
    val conversationId: String? = null,
    val messages: List<SupportMessage> = listOf(Base44SupportClient.welcomeMessage()),
    val isReplying: Boolean = false,
    val isLoadingHistory: Boolean = false,
    val errorMessage: String? = null,
    val lastFailedText: String? = null,
    val isConfigured: Boolean = false
)

class SupportChatViewModel(application: Application) : AndroidViewModel(application) {
    private val client = Base44SupportClient()
    private val store = Base44ConversationStore(application)

    private val _uiState = MutableStateFlow(
        SupportChatUiState(isConfigured = client.isConfigured)
    )
    val uiState: StateFlow<SupportChatUiState> = _uiState.asStateFlow()

    private var boundUserId: String? = null

    fun ensureLoaded(userId: String, username: String) {
        val normalizedUser = userId.ifBlank { "guest" }
        val userChanged = boundUserId != normalizedUser
        boundUserId = normalizedUser

        val savedId = store.loadConversationId(normalizedUser)
        if (!userChanged && _uiState.value.conversationId == savedId && _uiState.value.messages.size > 1) {
            return
        }

        _uiState.update {
            SupportChatUiState(
                conversationId = savedId,
                messages = listOf(Base44SupportClient.welcomeMessage()),
                isConfigured = client.isConfigured,
                isLoadingHistory = savedId != null && client.isConfigured
            )
        }

        if (savedId != null && client.isConfigured) {
            viewModelScope.launch {
                client.getConversation(savedId).fold(
                    onSuccess = { convo ->
                        _uiState.update {
                            it.copy(
                                conversationId = convo.id,
                                messages = listOf(Base44SupportClient.welcomeMessage()) + convo.messages,
                                isLoadingHistory = false,
                                errorMessage = null
                            )
                        }
                    },
                    onFailure = {
                        // Keep the welcome message ready; clear stale conversation ID only if user retries or sends.
                        _uiState.update {
                            it.copy(
                                isLoadingHistory = false
                            )
                        }
                    }
                )
            }
        }
    }

    fun sendMessage(rawText: String, userId: String, username: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _uiState.value.isReplying) return

        val userMsg = SupportMessage(
            id = "user_${UUID.randomUUID().toString().take(8)}",
            role = "user",
            content = text,
            timestampLabel = Base44SupportClient.currentTimeLabel()
        )
        _uiState.update {
            it.copy(
                messages = it.messages + userMsg,
                isReplying = true,
                errorMessage = null,
                lastFailedText = null
            )
        }
        dispatchToBase44(text, userId, username)
    }

    fun retryLastMessage(userId: String, username: String) {
        val retryText = _uiState.value.lastFailedText ?: return
        if (_uiState.value.isReplying) return
        _uiState.update {
            it.copy(
                isReplying = true,
                errorMessage = null,
                lastFailedText = null
            )
        }
        dispatchToBase44(retryText, userId, username)
    }

    private fun dispatchToBase44(text: String, userId: String, username: String) {
        val normalizedUser = userId.ifBlank { "guest" }
        val normalizedUsername = username.ifBlank { "unknown" }

        viewModelScope.launch {
            var activeConversationId = _uiState.value.conversationId
            if (activeConversationId.isNullOrBlank()) {
                val created = client.createConversation(normalizedUser, normalizedUsername)
                activeConversationId = created.getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isReplying = false,
                            errorMessage = err.message
                                ?: "Couldn't reach the support assistant right now. Please try again.",
                            lastFailedText = text
                        )
                    }
                    return@launch
                }.id
                store.saveConversationId(normalizedUser, activeConversationId)
                _uiState.update { it.copy(conversationId = activeConversationId) }
            }

            // Exclude the local welcome bubble when counting prior agent messages returned by Base44
            val existingRemoteAgentCount = _uiState.value.messages.count {
                it.isFromAgent && it.id != Base44SupportClient.WELCOME_MESSAGE_ID
            }
            val streamingId = "stream_${UUID.randomUUID().toString().take(8)}"

            val replyResult = client.sendMessageAndAwaitReply(
                conversationId = activeConversationId,
                content = text,
                userId = normalizedUser,
                username = normalizedUsername,
                existingAgentMessageCount = existingRemoteAgentCount,
                onPartialReply = { partial ->
                    if (partial.isNotBlank()) {
                        _uiState.update { state ->
                            val hasPlaceholder = state.messages.any { it.id == streamingId }
                            val updatedMessages = if (hasPlaceholder) {
                                state.messages.map {
                                    if (it.id == streamingId) it.copy(content = partial, isStreaming = true) else it
                                }
                            } else {
                                state.messages + SupportMessage(
                                    id = streamingId,
                                    role = "assistant",
                                    content = partial,
                                    timestampLabel = Base44SupportClient.currentTimeLabel(),
                                    isStreaming = true
                                )
                            }
                            state.copy(messages = updatedMessages)
                        }
                    }
                }
            )

            replyResult.fold(
                onSuccess = { finalMsg ->
                    _uiState.update { state ->
                        val hasPlaceholder = state.messages.any { it.id == streamingId }
                        val finalized = if (hasPlaceholder) {
                            state.messages.map {
                                if (it.id == streamingId) finalMsg.copy(isStreaming = false) else it
                            }
                        } else {
                            state.messages + finalMsg.copy(isStreaming = false)
                        }
                        state.copy(
                            messages = finalized,
                            isReplying = false,
                            errorMessage = null,
                            lastFailedText = null
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.filterNot { it.id == streamingId },
                            isReplying = false,
                            errorMessage = err.message
                                ?: "Couldn't get a reply from the support assistant. Please try again.",
                            lastFailedText = text
                        )
                    }
                }
            )
        }
    }
}
