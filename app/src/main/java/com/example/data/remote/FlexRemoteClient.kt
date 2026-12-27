package com.example.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SupabaseSession(
    val accessToken: String,
    val userId: String,
    val email: String?
)

/**
 * Lightweight Supabase REST + Auth + Edge Function client.
 * Communicates directly with Supabase PostgREST, GoTrue Auth, and server-side
 * Edge Functions for Twilio Verify & Mailchimp without ever bundling private
 * Twilio/Mailchimp secrets into the Android APK.
 */
class FlexRemoteClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    @Volatile
    var session: SupabaseSession? = null
        private set

    private fun isSafeHttpsUrl(url: String): Boolean =
        url.startsWith("https://") && !url.contains("localhost") && !url.contains("127.0.0.1")

    suspend fun signInWithEmail(email: String, password: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Supabase not configured" }
                val payload = JSONObject()
                    .put("email", email.trim())
                    .put("password", password)
                    .toString()
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/auth/v1/token?grant_type=password")
                    .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException(parseErrorMessage(body, "Sign in failed (${res.code})"))
                    }
                    parseSession(body).also { session = it }
                }
            }
        }

    suspend fun signUpWithEmail(email: String, password: String, displayName: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Supabase not configured" }
                val payload = JSONObject()
                    .put("email", email.trim())
                    .put("password", password)
                    .put("data", JSONObject().put("display_name", displayName.trim()))
                    .toString()
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/auth/v1/signup")
                    .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException(parseErrorMessage(body, "Sign up failed (${res.code})"))
                    }
                    parseSession(body).also { session = it }
                }
            }
        }

    suspend fun signInWithGoogleIdToken(idToken: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Supabase not configured" }
                val payload = JSONObject()
                    .put("provider", "google")
                    .put("id_token", idToken)
                    .toString()
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/auth/v1/token?grant_type=id_token")
                    .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException(parseErrorMessage(body, "Google sign in failed"))
                    }
                    parseSession(body).also { session = it }
                }
            }
        }

    suspend fun sendTwilioOtp(phoneE164: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val endpoint = ServiceConfig.twilioVerifyEndpoint
            require(ServiceConfig.isTwilioConfigured && isSafeHttpsUrl(endpoint)) {
                "Twilio Verify endpoint not configured"
            }
            val payload = JSONObject()
                .put("action", "send")
                .put("phone", phoneE164)
                .toString()
            val req = Request.Builder()
                .url(endpoint)
                .addHeader("Content-Type", "application/json")
                .applyAuthHeaders()
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Could not send verification code (${res.code})")
                }
            }
        }
    }

    suspend fun checkTwilioOtp(phoneE164: String, code: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            runCatching {
                val endpoint = ServiceConfig.twilioVerifyEndpoint
                require(ServiceConfig.isTwilioConfigured && isSafeHttpsUrl(endpoint)) {
                    "Twilio Verify endpoint not configured"
                }
                val payload = JSONObject()
                    .put("action", "check")
                    .put("phone", phoneE164)
                    .put("code", code)
                    .toString()
                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Content-Type", "application/json")
                    .applyAuthHeaders()
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) return@runCatching false
                    JSONObject(body).optBoolean("approved", false)
                }
            }
        }

    suspend fun syncMailchimpPreference(email: String, displayName: String, subscribed: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val endpoint = ServiceConfig.mailchimpSubscribeEndpoint
                require(ServiceConfig.isMailchimpConfigured && isSafeHttpsUrl(endpoint)) {
                    "Mailchimp sync endpoint not configured"
                }
                val payload = JSONObject()
                    .put("email", email)
                    .put("displayName", displayName)
                    .put("subscribed", subscribed)
                    .toString()
                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Content-Type", "application/json")
                    .applyAuthHeaders()
                    .post(payload.toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Mailchimp update failed (${res.code})")
                    }
                }
            }
        }

    suspend fun insertPost(content: String, topic: String?, parentPostId: String?): Result<Unit> =
        postRestRecord(
            table = "posts",
            json = JSONObject()
                .put("author_id", session?.userId.orEmpty())
                .put("content", content)
                .apply {
                    if (!topic.isNullOrBlank()) put("topic", topic)
                    if (!parentPostId.isNullOrBlank()) put("parent_post_id", parentPostId)
                }
        )

    suspend fun upsertBlock(blockedUserId: String, reason: String?): Result<Unit> =
        postRestRecord(
            table = "blocked_users",
            json = JSONObject()
                .put("blocker_id", session?.userId.orEmpty())
                .put("blocked_id", blockedUserId)
                .apply { if (!reason.isNullOrBlank()) put("reason", reason) }
        )

    suspend fun insertReport(
        targetUserId: String,
        targetPostId: String?,
        reason: String,
        details: String
    ): Result<Unit> = postRestRecord(
        table = "reports",
        json = JSONObject()
            .put("reporter_id", session?.userId.orEmpty())
            .put("target_user_id", targetUserId)
            .put("reason", reason)
            .put("details", details)
            .apply { if (!targetPostId.isNullOrBlank()) put("target_post_id", targetPostId) }
    )

    suspend fun toggleLike(postId: String, liked: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = session ?: return@runCatching
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching
                val base = "${ServiceConfig.supabaseUrl}/rest/v1/post_likes"
                val req = if (liked) {
                    val body = JSONObject()
                        .put("post_id", postId)
                        .put("user_id", active.userId)
                        .toString()
                    Request.Builder()
                        .url(base)
                        .applySupabaseHeaders(active.accessToken)
                        .post(body.toRequestBody(jsonMedia))
                        .build()
                } else {
                    Request.Builder()
                        .url("$base?post_id=eq.$postId&user_id=eq.${active.userId}")
                        .applySupabaseHeaders(active.accessToken)
                        .delete()
                        .build()
                }
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 409) {
                        throw IllegalStateException("Like sync failed (${res.code})")
                    }
                }
            }
        }

    fun signOut() {
        session = null
    }

    private suspend fun postRestRecord(table: String, json: JSONObject): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = session ?: return@runCatching
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/$table")
                    .applySupabaseHeaders(active.accessToken)
                    .addHeader("Prefer", "return=minimal")
                    .post(json.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 409) {
                        throw IllegalStateException("Sync to $table failed (${res.code})")
                    }
                }
            }
        }

    private fun Request.Builder.applySupabaseHeaders(accessToken: String): Request.Builder =
        addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $accessToken")
            .addHeader("Content-Type", "application/json")

    private fun Request.Builder.applyAuthHeaders(): Request.Builder {
        val token = session?.accessToken
        if (!token.isNullOrBlank()) {
            addHeader("Authorization", "Bearer $token")
        }
        return this
    }

    private fun parseSession(raw: String): SupabaseSession {
        val json = JSONObject(raw)
        val token = json.optString("access_token")
        val user = json.optJSONObject("user")
        val userId = user?.optString("id").orEmpty()
        val email = user?.optString("email")?.takeIf { it.isNotBlank() }
        if (token.isBlank() || userId.isBlank()) {
            throw IllegalStateException("Check your email to confirm your account before signing in.")
        }
        return SupabaseSession(accessToken = token, userId = userId, email = email)
    }

    private fun parseErrorMessage(raw: String, fallback: String): String = runCatching {
        val obj = JSONObject(raw)
        obj.optString("error_description")
            .ifBlank { obj.optString("msg") }
            .ifBlank { obj.optString("message") }
            .ifBlank { fallback }
    }.getOrDefault(fallback)
}
