package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class SupportMessage(
    val id: String,
    val role: String,
    val content: String,
    val timestampLabel: String,
    val isStreaming: Boolean = false
) {
    val isFromUser: Boolean get() = role.equals("user", ignoreCase = true)
    val isFromAgent: Boolean get() = !isFromUser
}

data class SupportConversation(
    val id: String,
    val agentName: String,
    val messages: List<SupportMessage>
)

/**
 * Persists the active Base44 support conversation ID per signed-in user
 * so leaving and returning to Support Chat resumes the same thread.
 */
class Base44ConversationStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConversationId(userId: String): String? {
        val key = keyFor(userId)
        return prefs.getString(key, null)?.takeIf { it.isNotBlank() }
    }

    fun saveConversationId(userId: String, conversationId: String) {
        val clean = conversationId.trim()
        if (clean.isBlank()) return
        prefs.edit().putString(keyFor(userId), clean).apply()
    }

    fun clearConversationId(userId: String) {
        prefs.edit().remove(keyFor(userId)).apply()
    }

    private fun keyFor(userId: String): String =
        "conversation_${userId.ifBlank { "guest" }}"

    private companion object {
        const val PREFS_NAME = "base44_support_agent"
    }
}

/**
 * Native Kotlin client for Base44's Agents API (mirrors `@base44/sdk` createClient({ appId }).agents).
 * Uses ONLY the public Base44 App ID from BuildConfig — never embeds any secret keys.
 * Never fabricates or mocks agent replies; all failures return Result.failure with a friendly message.
 */
class Base44SupportClient(
    private val appIdProvider: () -> String = { ServiceConfig.base44AppId },
    private val serverUrl: String = ServiceConfig.base44ServerUrl,
    private val agentName: String = ServiceConfig.base44AgentName,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    val isConfigured: Boolean
        get() = ServiceConfig.isValidBase44AppId(appIdProvider())

    private fun requireAppId(): String {
        val appId = appIdProvider().trim()
        if (!ServiceConfig.isValidBase44AppId(appId)) {
            throw IllegalStateException(
                "Support assistant isn't connected yet. Please add your Base44 App ID in AI Studio Secrets."
            )
        }
        return appId
    }

    private fun baseConversationsUrl(appId: String): String =
        "${serverUrl.trimEnd('/')}/api/apps/$appId/agents/conversations"

    suspend fun createConversation(
        userId: String,
        username: String
    ): Result<SupportConversation> = withContext(Dispatchers.IO) {
        runCatching {
            val appId = requireAppId()
            val payload = JSONObject()
                .put("agent_name", agentName)
                .put(
                    "metadata",
                    JSONObject()
                        .put("user_id", userId)
                        .put("username", username)
                        .put("source", "flex_android")
                )

            val request = Request.Builder()
                .url(baseConversationsUrl(appId))
                .addHeader("Accept", "application/json")
                .addHeader("X-App-Id", appId)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            httpClient.newCall(request).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IllegalStateException(parseFriendlyError(res.code, raw))
                }
                val obj = runCatching { JSONObject(raw) }.getOrNull()
                    ?: throw IllegalStateException("Received an unexpected response from the support assistant.")
                val id = obj.optString("id").ifBlank { obj.optString("conversation_id") }
                if (id.isBlank()) {
                    throw IllegalStateException("Could not start a support conversation. Please try again.")
                }
                SupportConversation(
                    id = id,
                    agentName = obj.optString("agent_name").ifBlank { agentName },
                    messages = parseMessages(obj.optJSONArray("messages"))
                )
            }
        }
    }

    suspend fun getConversation(conversationId: String): Result<SupportConversation> =
        withContext(Dispatchers.IO) {
            runCatching {
                val appId = requireAppId()
                val request = Request.Builder()
                    .url("${baseConversationsUrl(appId)}/$conversationId")
                    .addHeader("Accept", "application/json")
                    .addHeader("X-App-Id", appId)
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException(parseFriendlyError(res.code, raw))
                    }
                    val obj = runCatching { JSONObject(raw) }.getOrNull()
                        ?: throw IllegalStateException("Could not read your support conversation.")
                    SupportConversation(
                        id = obj.optString("id").ifBlank { conversationId },
                        agentName = obj.optString("agent_name").ifBlank { agentName },
                        messages = parseMessages(obj.optJSONArray("messages"))
                    )
                }
            }
        }

    /**
     * Sends the user's message to the Base44 agent and streams partial reply text via SSE
     * when supported by the server. Falls back to polling `getConversation()` if the server
     * returns a JSON acknowledgement instead of an event stream.
     */
    suspend fun sendMessageAndAwaitReply(
        conversationId: String,
        content: String,
        userId: String,
        username: String,
        existingAgentMessageCount: Int,
        onPartialReply: (String) -> Unit
    ): Result<SupportMessage> = withContext(Dispatchers.IO) {
        runCatching {
            val appId = requireAppId()
            val payload = JSONObject()
                .put("role", "user")
                .put("content", content)
                .put(
                    "metadata",
                    JSONObject()
                        .put("user_id", userId)
                        .put("username", username)
                )

            val request = Request.Builder()
                .url("${baseConversationsUrl(appId)}/$conversationId/messages")
                .addHeader("Accept", "text/event-stream, application/json")
                .addHeader("X-App-Id", appId)
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            httpClient.newCall(request).execute().use { res ->
                val contentType = res.header("Content-Type").orEmpty().lowercase()
                if (!res.isSuccessful) {
                    val errBody = res.body?.string().orEmpty()
                    throw IllegalStateException(parseFriendlyError(res.code, errBody))
                }

                // Case 1: Server streams Server-Sent Events (text/event-stream)
                if (contentType.contains("text/event-stream")) {
                    val stream = res.body?.byteStream()
                        ?: throw IllegalStateException("Empty stream from support assistant.")
                    val accumulated = StringBuilder()
                    var messageId: String? = null
                    BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                        while (true) {
                            val line = reader.readLine() ?: break
                            if (!line.startsWith("data:")) continue
                            val data = line.removePrefix("data:").trim()
                            if (data.isBlank() || data == "[DONE]") continue
                            val parsed = extractStreamDelta(data)
                            if (parsed.messageId != null) messageId = parsed.messageId
                            if (parsed.replaceFullText != null) {
                                accumulated.clear()
                                accumulated.append(parsed.replaceFullText)
                                onPartialReply(accumulated.toString())
                            } else if (!parsed.delta.isNullOrEmpty()) {
                                accumulated.append(parsed.delta)
                                onPartialReply(accumulated.toString())
                            }
                        }
                    }
                    val finalText = accumulated.toString().trim()
                    if (finalText.isBlank()) {
                        throw IllegalStateException("The support assistant did not send a reply. Please retry.")
                    }
                    return@runCatching SupportMessage(
                        id = messageId ?: "agent_${UUID.randomUUID().toString().take(8)}",
                        role = "assistant",
                        content = finalText,
                        timestampLabel = currentTimeLabel()
                    )
                }

                // Case 2: Standard JSON response
                val raw = res.body?.string().orEmpty()
                val directReply = extractImmediateAssistantReply(raw)
                if (directReply != null) {
                    onPartialReply(directReply.content)
                    return@runCatching directReply
                }
            }

            // Case 3: Async agent processing — poll conversation updates until the new assistant reply finishes
            var latestSeenText = ""
            var lastMessage: SupportMessage? = null
            var stableCount = 0
            repeat(POLL_MAX_ATTEMPTS) {
                delay(POLL_INTERVAL_MS)
                val convo = getConversation(conversationId).getOrNull() ?: return@repeat
                val agentMessages = convo.messages.filter { it.isFromAgent }
                if (agentMessages.size > existingAgentMessageCount) {
                    val newest = agentMessages.last()
                    if (newest.content.isNotBlank()) {
                        if (newest.content != latestSeenText) {
                            latestSeenText = newest.content
                            lastMessage = newest
                            stableCount = 0
                            onPartialReply(latestSeenText)
                        } else {
                            stableCount += 1
                            if (stableCount >= 2) {
                                return@runCatching newest
                            }
                        }
                    }
                }
            }

            lastMessage
                ?: throw IllegalStateException("The support assistant took too long to respond. Please try again.")
        }
    }

    private data class StreamChunk(
        val delta: String? = null,
        val replaceFullText: String? = null,
        val messageId: String? = null
    )

    private fun extractStreamDelta(data: String): StreamChunk {
        val obj = runCatching { JSONObject(data) }.getOrNull()
            ?: return StreamChunk(delta = data)
        val id = obj.optString("id").takeIf { it.isNotBlank() }
        val delta = obj.optString("delta").takeIf { it.isNotEmpty() }
            ?: obj.optString("token").takeIf { it.isNotEmpty() }
        if (delta != null) return StreamChunk(delta = delta, messageId = id)

        val messages = obj.optJSONArray("messages")
        if (messages != null) {
            val newestAgent = parseMessages(messages).lastOrNull { it.isFromAgent }
            if (newestAgent != null) {
                return StreamChunk(replaceFullText = newestAgent.content, messageId = newestAgent.id)
            }
        }

        val fullContent = obj.optString("content").takeIf { it.isNotEmpty() }
            ?: obj.optString("text").takeIf { it.isNotEmpty() }
        return StreamChunk(replaceFullText = fullContent, messageId = id)
    }

    private fun extractImmediateAssistantReply(raw: String): SupportMessage? {
        if (raw.isBlank()) return null
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val role = obj.optString("role")
        val content = obj.optString("content")
        if (role.equals("assistant", true) || role.equals("agent", true)) {
            if (content.isNotBlank()) {
                return SupportMessage(
                    id = obj.optString("id").ifBlank { "agent_${UUID.randomUUID().toString().take(8)}" },
                    role = "assistant",
                    content = content.trim(),
                    timestampLabel = currentTimeLabel()
                )
            }
        }
        val messages = obj.optJSONArray("messages")
        if (messages != null) {
            val lastAgent = parseMessages(messages).lastOrNull { it.isFromAgent }
            if (lastAgent != null && lastAgent.content.isNotBlank()) return lastAgent
        }
        val replyObj = obj.optJSONObject("reply") ?: obj.optJSONObject("assistant_message")
        if (replyObj != null) {
            val replyText = replyObj.optString("content").ifBlank { replyObj.optString("text") }
            if (replyText.isNotBlank()) {
                return SupportMessage(
                    id = replyObj.optString("id").ifBlank { "agent_${UUID.randomUUID().toString().take(8)}" },
                    role = "assistant",
                    content = replyText.trim(),
                    timestampLabel = currentTimeLabel()
                )
            }
        }
        return null
    }

    private fun parseMessages(array: JSONArray?): List<SupportMessage> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val role = obj.optString("role").ifBlank { "assistant" }
                val text = obj.optString("content").ifBlank { obj.optString("text") }.trim()
                if (text.isBlank()) continue
                add(
                    SupportMessage(
                        id = obj.optString("id").ifBlank { "msg_$i" },
                        role = role,
                        content = text,
                        timestampLabel = currentTimeLabel()
                    )
                )
            }
        }
    }

    private fun parseFriendlyError(statusCode: Int, rawBody: String): String {
        val serverMsg = runCatching {
            val o = JSONObject(rawBody)
            o.optString("error").ifBlank { o.optString("message") }.ifBlank { o.optString("detail") }
        }.getOrDefault("")
        return when {
            statusCode == 401 || statusCode == 403 ->
                "Unable to connect to the support assistant right now. Please verify the Base44 app settings."
            statusCode == 404 ->
                "The support assistant could not be found. Please check your Base44 App ID and agent name."
            statusCode in 500..599 ->
                "The support assistant is temporarily unavailable. Please try again in a moment."
            serverMsg.isNotBlank() && serverMsg.length <= 140 ->
                serverMsg
            else ->
                "Couldn't reach the support assistant right now. Please check your connection and try again."
        }
    }

    companion object {
        const val WELCOME_MESSAGE_TEXT =
            "Hi, I am the support assistant. I can help with lost usernames, account problems and app errors."
        const val WELCOME_MESSAGE_ID = "support_welcome"

        private const val POLL_INTERVAL_MS = 1000L
        private const val POLL_MAX_ATTEMPTS = 20

        fun currentTimeLabel(): String =
            SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

        fun welcomeMessage(): SupportMessage = SupportMessage(
            id = WELCOME_MESSAGE_ID,
            role = "assistant",
            content = WELCOME_MESSAGE_TEXT,
            timestampLabel = currentTimeLabel()
        )
    }
}
