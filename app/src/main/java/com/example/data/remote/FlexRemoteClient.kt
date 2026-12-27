package com.example.data.remote

import com.example.data.model.FlexPost
import com.example.data.model.PrivacySettings
import com.example.data.model.ReplyScope
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.SocketTimeoutException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class SupabaseSession(
    val accessToken: String,
    val userId: String,
    val email: String?,
    val displayName: String? = null,
    val phone: String? = null,
    val phoneVerified: Boolean = false,
    val provider: String? = null
)

data class PhoneVerifyResult(
    val approved: Boolean,
    val session: SupabaseSession? = null
)

data class SendOtpOutcome(
    val usedPhoneChange: Boolean,
    val uncertainTimeout: Boolean = false,
    val noticeMessage: String? = null
)

/**
 * Lightweight remote auth, database, and media client with OkHttp disk caching.
 * Private provider credentials stay strictly server-side and are never bundled into the APK.
 */
class FlexRemoteClient(httpCacheDir: File? = null) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .apply {
            if (httpCacheDir != null) {
                runCatching {
                    httpCacheDir.mkdirs()
                    cache(Cache(httpCacheDir, 15L * 1024 * 1024))
                }
            }
        }
        .build()

    @Volatile
    var session: SupabaseSession? = null
        private set

    fun restoreSession(saved: SupabaseSession?) {
        session = saved
    }

    private fun isSafeHttpsUrl(url: String): Boolean =
        url.startsWith("https://") && !url.contains("localhost") && !url.contains("127.0.0.1")

    suspend fun signInWithEmail(email: String, password: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Sign-in is temporarily unavailable." }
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
                        throw IllegalStateException(
                            parseErrorMessage(body, "Unable to sign in. Please check your email and password.")
                        )
                    }
                    parseSession(body).also { session = it }
                }
            }
        }

    suspend fun signUpWithEmail(email: String, password: String, displayName: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Account creation is temporarily unavailable." }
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
                        throw IllegalStateException(
                            parseErrorMessage(body, "Could not create your account. Please try again.")
                        )
                    }
                    parseSession(body).also { session = it }
                }
            }
        }

    suspend fun signInWithGoogleIdToken(idToken: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Google sign-in is temporarily unavailable." }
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
                        throw IllegalStateException(
                            parseErrorMessage(body, "Google sign-in failed. Please try again.")
                        )
                    }
                    parseSession(body).also { session = it }
                }
            }
        }

    suspend fun fetchCurrentUser(accessToken: String): Result<SupabaseSession> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(ServiceConfig.isSupabaseConfigured) { "Sign-in is temporarily unavailable." }
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/auth/v1/user")
                    .applySupabaseHeaders(accessToken)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException(
                            parseErrorMessage(body, "Could not load your account details. Please try again.")
                        )
                    }
                    val user = JSONObject(body)
                    parseUserToSession(user, accessToken).also { session = it }
                }
            }
        }

    /**
     * Sends a phone verification code.
     * Handles timeouts and delayed responses gracefully so if an SMS already arrived,
     * the caller still lets the user enter the PIN right away.
     */
    suspend fun sendPhoneOtp(phoneE164: String, isSignedIn: Boolean = false): Result<SendOtpOutcome> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (ServiceConfig.isSupabaseConfigured) {
                    val active = session
                    if (isSignedIn && active != null) {
                        val payload = JSONObject().put("phone", phoneE164).toString()
                        val req = Request.Builder()
                            .url("${ServiceConfig.supabaseUrl}/auth/v1/user")
                            .applySupabaseHeaders(active.accessToken)
                            .put(payload.toRequestBody(jsonMedia))
                            .build()
                        try {
                            client.newCall(req).execute().use { res ->
                                if (res.isSuccessful) {
                                    return@runCatching SendOtpOutcome(usedPhoneChange = true)
                                }
                                val body = res.body?.string().orEmpty()
                                return@runCatching SendOtpOutcome(
                                    usedPhoneChange = true,
                                    uncertainTimeout = true,
                                    noticeMessage = parseErrorMessage(
                                        body,
                                        "If you received a verification code, enter it below to confirm."
                                    )
                                )
                            }
                        } catch (_: SocketTimeoutException) {
                            return@runCatching SendOtpOutcome(
                                usedPhoneChange = true,
                                uncertainTimeout = true,
                                noticeMessage = "Request took longer than usual. If your SMS code arrived, enter it below."
                            )
                        }
                    } else {
                        val payload = JSONObject()
                            .put("phone", phoneE164)
                            .put("create_user", true)
                            .toString()
                        val req = Request.Builder()
                            .url("${ServiceConfig.supabaseUrl}/auth/v1/otp")
                            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                            .addHeader("Content-Type", "application/json")
                            .post(payload.toRequestBody(jsonMedia))
                            .build()
                        try {
                            client.newCall(req).execute().use { res ->
                                if (res.isSuccessful) {
                                    return@runCatching SendOtpOutcome(usedPhoneChange = false)
                                }
                                val body = res.body?.string().orEmpty()
                                return@runCatching SendOtpOutcome(
                                    usedPhoneChange = false,
                                    uncertainTimeout = true,
                                    noticeMessage = parseErrorMessage(
                                        body,
                                        "If you received a verification code, enter it below to confirm."
                                    )
                                )
                            }
                        } catch (_: SocketTimeoutException) {
                            return@runCatching SendOtpOutcome(
                                usedPhoneChange = false,
                                uncertainTimeout = true,
                                noticeMessage = "Request took longer than usual. If your SMS code arrived, enter it below."
                            )
                        }
                    }
                }
                val endpoint = ServiceConfig.twilioVerifyEndpoint
                require(ServiceConfig.isTwilioConfigured && isSafeHttpsUrl(endpoint)) {
                    "Phone verification is temporarily unavailable."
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
                try {
                    client.newCall(req).execute().use { res ->
                        if (res.isSuccessful) {
                            SendOtpOutcome(usedPhoneChange = false)
                        } else {
                            SendOtpOutcome(
                                usedPhoneChange = false,
                                uncertainTimeout = true,
                                noticeMessage = "If you received a verification code, enter it below to confirm."
                            )
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    SendOtpOutcome(
                        usedPhoneChange = false,
                        uncertainTimeout = true,
                        noticeMessage = "If your SMS code arrived, enter it below to confirm."
                    )
                }
            }
        }

    suspend fun verifyPhoneOtp(
        phoneE164: String,
        code: String,
        isPhoneChange: Boolean = false
    ): Result<PhoneVerifyResult> = withContext(Dispatchers.IO) {
        runCatching {
            if (ServiceConfig.isSupabaseConfigured) {
                val primaryType = if (isPhoneChange) "phone_change" else "sms"
                val primary = executeVerifyOtp(phoneE164, code, primaryType)
                if (primary.approved) {
                    primary.session?.let { session = it }
                    return@runCatching primary
                }
                val fallbackType = if (isPhoneChange) "sms" else "phone_change"
                val fallback = executeVerifyOtp(phoneE164, code, fallbackType)
                if (fallback.approved) {
                    fallback.session?.let { session = it }
                    return@runCatching fallback
                }
                return@runCatching PhoneVerifyResult(approved = false)
            }
            val endpoint = ServiceConfig.twilioVerifyEndpoint
            require(ServiceConfig.isTwilioConfigured && isSafeHttpsUrl(endpoint)) {
                "Phone verification is temporarily unavailable."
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
                if (!res.isSuccessful) return@runCatching PhoneVerifyResult(approved = false)
                PhoneVerifyResult(approved = JSONObject(body).optBoolean("approved", false))
            }
        }
    }

    private fun executeVerifyOtp(phoneE164: String, code: String, type: String): PhoneVerifyResult {
        val active = session
        val payload = JSONObject()
            .put("phone", phoneE164)
            .put("token", code)
            .put("type", type)
            .toString()
        val builder = Request.Builder()
            .url("${ServiceConfig.supabaseUrl}/auth/v1/verify")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toRequestBody(jsonMedia))
        if (type == "phone_change" && active != null) {
            builder.addHeader("Authorization", "Bearer ${active.accessToken}")
        }
        return client.newCall(builder.build()).execute().use { res ->
            if (!res.isSuccessful) return@use PhoneVerifyResult(approved = false)
            val body = res.body?.string().orEmpty()
            val parsedSession = runCatching { parseSession(body) }.getOrNull()
                ?: runCatching {
                    val obj = JSONObject(body)
                    val user = obj.optJSONObject("user") ?: obj
                    if (active != null && user.optString("id").isNotBlank()) {
                        parseUserToSession(user, active.accessToken)
                    } else null
                }.getOrNull()
            PhoneVerifyResult(approved = true, session = parsedSession)
        }
    }

    fun buildGoogleOAuthUrl(): String? {
        if (!ServiceConfig.isSupabaseConfigured) return null
        val redirect = java.net.URLEncoder.encode(OAUTH_REDIRECT_URI, "UTF-8")
        return "${ServiceConfig.supabaseUrl}/auth/v1/authorize?provider=google&redirect_to=$redirect"
    }

    suspend fun syncEmailUpdatesPreference(email: String, displayName: String, subscribed: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val endpoint = ServiceConfig.mailchimpSubscribeEndpoint
                require(ServiceConfig.isMailchimpConfigured && isSafeHttpsUrl(endpoint)) {
                    "Email updates are temporarily unavailable."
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
                        throw IllegalStateException("Could not update email preferences. Please try again.")
                    }
                }
            }
        }

    // -------------------------------------------------------------------------
    // Storage Uploads (Avatars & Profile Banners)
    // -------------------------------------------------------------------------

    suspend fun uploadProfileImage(
        bucket: String,
        fileBytes: ByteArray,
        contentType: String = "image/jpeg"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: throw IllegalStateException("Please sign in to upload photos.")
            require(ServiceConfig.isSupabaseConfigured) { "Photo upload is temporarily unavailable." }
            val ext = when {
                contentType.contains("png") -> "png"
                contentType.contains("webp") -> "webp"
                else -> "jpg"
            }
            val objectPath = "${active.userId}/${bucket}_latest.$ext"
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/storage/v1/object/$bucket/$objectPath")
                .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Content-Type", contentType)
                .addHeader("x-upsert", "true")
                .post(fileBytes.toRequestBody(contentType.toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    throw IllegalStateException(parseErrorMessage(body, "Could not upload photo."))
                }
                "${ServiceConfig.supabaseUrl}/storage/v1/object/public/$bucket/$objectPath?v=${System.currentTimeMillis()}"
            }
        }
    }

    // -------------------------------------------------------------------------
    // Profiles, Posts, Likes, Reposts, Bookmarks, Follows, Blocks, Reports
    // -------------------------------------------------------------------------

    suspend fun upsertProfile(profile: UserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching
            val payload = JSONObject()
                .put("id", active.userId)
                .put("handle", profile.handle)
                .put("display_name", profile.displayName)
                .put("bio", profile.bio)
                .put("website", profile.website ?: JSONObject.NULL)
                .put("phone_e164", profile.phoneE164 ?: JSONObject.NULL)
                .put("phone_verified", profile.phoneVerified)
                .put("is_verified", profile.isVerified)
                .put("is_private", profile.privacy.isPrivateProfile)
                .put("following_visibility", profile.privacy.followingVisibility.toDbValue())
                .put("followers_visibility", profile.privacy.followersVisibility.toDbValue())
                .put("likes_visibility", profile.privacy.likesVisibility.toDbValue())
                .put("reply_visibility", profile.privacy.replyVisibility.toDbValue())
                .apply {
                    val avatar = profile.avatarUriString
                    if (avatar == null || avatar.startsWith("https://")) {
                        put("avatar_url", avatar ?: JSONObject.NULL)
                    }
                    val banner = profile.bannerUriString
                    if (banner == null || banner.startsWith("https://")) {
                        put("banner_url", banner ?: JSONObject.NULL)
                    }
                }
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?on_conflict=id")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful && res.code != 409) {
                    val body = res.body?.string().orEmpty()
                    throw IllegalStateException(parseErrorMessage(body, "Could not save your profile changes."))
                }
            }
        }
    }

    suspend fun fetchProfiles(): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptyList()
            val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
            val req = Request.Builder()
                .url(
                    "${ServiceConfig.supabaseUrl}/rest/v1/profiles" +
                        "?select=id,handle,display_name,bio,avatar_url,banner_url,website,is_verified,phone_verified,phone_e164,is_private,following_visibility,followers_visibility,likes_visibility,reply_visibility" +
                        "&limit=200"
                )
                .applySupabaseHeaders(token)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching emptyList()
                val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val id = o.optString("id")
                        if (id.isBlank()) continue
                        val displayName = o.optString("display_name").ifBlank { "Flex Member" }
                        val initials = displayName.split(" ")
                            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                            .take(2)
                            .joinToString("")
                            .ifBlank { "FX" }
                        add(
                            UserProfile(
                                id = id,
                                handle = o.optString("handle", "flex"),
                                displayName = displayName,
                                bio = o.optString("bio", ""),
                                avatarUriString = o.optNullableString("avatar_url"),
                                bannerUriString = o.optNullableString("banner_url"),
                                avatarInitials = initials,
                                avatarColorIndex = (id.hashCode() and 0x7fffffff) % 6,
                                isVerified = o.optBoolean("is_verified", false),
                                phoneVerified = o.optBoolean("phone_verified", false),
                                phoneE164 = o.optNullableString("phone_e164"),
                                website = o.optNullableString("website"),
                                privacy = PrivacySettings(
                                    followingVisibility = visibilityFromDb(o.optString("following_visibility")),
                                    followersVisibility = visibilityFromDb(o.optString("followers_visibility")),
                                    likesVisibility = visibilityFromDb(o.optString("likes_visibility")),
                                    replyVisibility = replyScopeFromDb(o.optString("reply_visibility")),
                                    isPrivateProfile = o.optBoolean("is_private", false)
                                )
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun fetchPosts(profilesById: Map<String, UserProfile>): Result<List<FlexPost>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptyList()
                val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                val req = Request.Builder()
                    .url(
                        "${ServiceConfig.supabaseUrl}/rest/v1/posts" +
                            "?select=id,author_id,parent_post_id,content,topic,media_url,likes_count,reposts_count,replies_count,created_at" +
                            "&order=created_at.desc&limit=150"
                    )
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching emptyList()
                    val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val id = o.optString("id")
                            val authorId = o.optString("author_id")
                            if (id.isBlank() || authorId.isBlank()) continue
                            val author = profilesById[authorId]
                            val createdMillis = parseIsoMillis(o.optString("created_at"))
                            add(
                                FlexPost(
                                    id = id,
                                    authorId = authorId,
                                    authorName = author?.displayName ?: "Flex Member",
                                    authorHandle = author?.handle ?: "flex",
                                    authorAvatarRes = author?.avatarRes,
                                    authorAvatarUriString = author?.avatarUriString,
                                    authorInitials = author?.avatarInitials ?: "FX",
                                    authorColorIndex = author?.avatarColorIndex ?: ((authorId.hashCode() and 0x7fffffff) % 6),
                                    authorVerified = author?.isVerified ?: false,
                                    parentPostId = o.optNullableString("parent_post_id"),
                                    content = o.optString("content", ""),
                                    timestampLabel = formatRelativeTime(createdMillis),
                                    createdAtMillis = createdMillis,
                                    topic = o.optNullableString("topic"),
                                    mediaUriString = o.optNullableString("media_url"),
                                    baseLikesCount = o.optInt("likes_count", 0).coerceAtLeast(0),
                                    baseRepostsCount = o.optInt("reposts_count", 0).coerceAtLeast(0),
                                    baseRepliesCount = o.optInt("replies_count", 0).coerceAtLeast(0),
                                    authorLikesVisibility = author?.privacy?.likesVisibility ?: VisibilityScope.EVERYONE
                                )
                            )
                        }
                    }
                }
            }
        }

    suspend fun fetchUserPostIdsFromTable(table: String): Result<Set<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching emptySet()
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptySet()
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/$table?select=post_id&user_id=eq.${active.userId}")
                .applySupabaseHeaders(active.accessToken)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching emptySet()
                val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                buildSet {
                    for (i in 0 until arr.length()) {
                        val pid = arr.optJSONObject(i)?.optString("post_id").orEmpty()
                        if (pid.isNotBlank()) add(pid)
                    }
                }
            }
        }
    }

    suspend fun fetchUserFollowingIds(): Result<Set<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching emptySet()
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptySet()
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/follows?select=following_id&follower_id=eq.${active.userId}")
                .applySupabaseHeaders(active.accessToken)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching emptySet()
                val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                buildSet {
                    for (i in 0 until arr.length()) {
                        val fid = arr.optJSONObject(i)?.optString("following_id").orEmpty()
                        if (fid.isNotBlank()) add(fid)
                    }
                }
            }
        }
    }

    suspend fun insertPost(
        content: String,
        topic: String?,
        parentPostId: String?,
        mediaUrl: String? = null
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching null
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching null
            val json = JSONObject()
                .put("author_id", active.userId)
                .put("content", content)
                .apply {
                    if (!topic.isNullOrBlank()) put("topic", topic)
                    if (!parentPostId.isNullOrBlank()) put("parent_post_id", parentPostId)
                    if (!mediaUrl.isNullOrBlank()) put("media_url", mediaUrl)
                }
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/posts")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "return=representation")
                .post(json.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    throw IllegalStateException(parseErrorMessage(body, "Could not publish your post."))
                }
                val body = res.body?.string().orEmpty()
                runCatching { JSONArray(body).optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() } }.getOrNull()
            }
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/posts?id=eq.$postId&author_id=eq.${active.userId}")
                .applySupabaseHeaders(active.accessToken)
                .delete()
                .build()
            client.newCall(req).execute().use { }
        }
    }

    suspend fun upsertBlock(blockedUserId: String, reason: String?): Result<Unit> =
        postRestRecord(
            table = "blocked_users",
            json = JSONObject()
                .put("blocker_id", session?.userId.orEmpty())
                .put("blocked_id", blockedUserId)
                .apply { if (!reason.isNullOrBlank()) put("reason", reason) }
        )

    suspend fun deleteBlock(blockedUserId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/blocked_users?blocker_id=eq.${active.userId}&blocked_id=eq.$blockedUserId")
                .applySupabaseHeaders(active.accessToken)
                .delete()
                .build()
            client.newCall(req).execute().use { }
        }
    }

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
        togglePostUserJoinTable("post_likes", postId, liked)

    suspend fun toggleRepost(postId: String, reposted: Boolean): Result<Unit> =
        togglePostUserJoinTable("post_reposts", postId, reposted)

    suspend fun toggleBookmark(postId: String, bookmarked: Boolean): Result<Unit> =
        togglePostUserJoinTable("bookmarks", postId, bookmarked)

    private suspend fun togglePostUserJoinTable(table: String, postId: String, activeFlag: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = session ?: return@runCatching
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching
                val base = "${ServiceConfig.supabaseUrl}/rest/v1/$table"
                val req = if (activeFlag) {
                    val body = JSONObject()
                        .put("post_id", postId)
                        .put("user_id", active.userId)
                        .toString()
                    Request.Builder()
                        .url(base)
                        .applySupabaseHeaders(active.accessToken)
                        .addHeader("Prefer", "resolution=ignore-duplicates,return=minimal")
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
                        throw IllegalStateException("Could not save changes. Please try again.")
                    }
                }
            }
        }

    suspend fun toggleFollow(targetUserId: String, following: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = session ?: return@runCatching
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching
                val base = "${ServiceConfig.supabaseUrl}/rest/v1/follows"
                val req = if (following) {
                    val body = JSONObject()
                        .put("follower_id", active.userId)
                        .put("following_id", targetUserId)
                        .toString()
                    Request.Builder()
                        .url(base)
                        .applySupabaseHeaders(active.accessToken)
                        .addHeader("Prefer", "resolution=ignore-duplicates,return=minimal")
                        .post(body.toRequestBody(jsonMedia))
                        .build()
                } else {
                    Request.Builder()
                        .url("$base?follower_id=eq.${active.userId}&following_id=eq.$targetUserId")
                        .applySupabaseHeaders(active.accessToken)
                        .delete()
                        .build()
                }
                client.newCall(req).execute().use { }
            }
        }

    suspend fun updateAccountContact(email: String?, phoneE164: String?): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = session ?: return@runCatching
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching
                val payload = JSONObject().apply {
                    if (!email.isNullOrBlank()) put("email", email.trim())
                    if (!phoneE164.isNullOrBlank()) put("phone", phoneE164.trim())
                }
                if (payload.length() == 0) return@runCatching
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/auth/v1/user")
                    .applySupabaseHeaders(active.accessToken)
                    .put(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        val body = res.body?.string().orEmpty()
                        throw IllegalStateException(parseErrorMessage(body, "Could not update your account details."))
                    }
                }
            }
        }

    suspend fun updateProfileRecord(
        handle: String,
        displayName: String,
        bio: String,
        website: String?,
        phoneE164: String?,
        phoneVerified: Boolean,
        isVerified: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching
            val payload = JSONObject()
                .put("id", active.userId)
                .put("handle", handle)
                .put("display_name", displayName)
                .put("bio", bio)
                .put("website", website ?: JSONObject.NULL)
                .put("phone_e164", phoneE164 ?: JSONObject.NULL)
                .put("phone_verified", phoneVerified)
                .put("is_verified", isVerified)
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?on_conflict=id")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful && res.code != 409) {
                    val body = res.body?.string().orEmpty()
                    throw IllegalStateException(parseErrorMessage(body, "Could not save your profile changes."))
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
                        throw IllegalStateException("Could not save changes. Please try again.")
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
        if (token.isBlank() || user == null || user.optString("id").isBlank()) {
            throw IllegalStateException("Check your email to confirm your account before signing in.")
        }
        return parseUserToSession(user, token)
    }

    private fun parseUserToSession(user: JSONObject, accessToken: String): SupabaseSession {
        val userId = user.optString("id")
        val email = user.optString("email").takeIf { it.isNotBlank() && it != "null" }
        val phone = user.optString("phone").takeIf { it.isNotBlank() && it != "null" }
            ?.let { if (it.startsWith("+")) it else "+$it" }
        val phoneVerified = user.optString("phone_confirmed_at").let { it.isNotBlank() && it != "null" }
        val meta = user.optJSONObject("user_metadata")
        val displayName = meta?.optString("display_name")
            ?.takeIf { it.isNotBlank() && it != "null" }
            ?: meta?.optString("full_name")?.takeIf { it.isNotBlank() && it != "null" }
            ?: meta?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
        val appMeta = user.optJSONObject("app_metadata")
        val provider = appMeta?.optString("provider")?.takeIf { it.isNotBlank() && it != "null" }
        return SupabaseSession(
            accessToken = accessToken,
            userId = userId,
            email = email,
            displayName = displayName,
            phone = phone,
            phoneVerified = phoneVerified,
            provider = provider
        )
    }

    private fun JSONObject.optNullableString(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    private fun VisibilityScope.toDbValue(): String = when (this) {
        VisibilityScope.EVERYONE -> "everyone"
        VisibilityScope.FOLLOWERS -> "followers"
        VisibilityScope.ONLY_ME -> "only_me"
    }

    private fun ReplyScope.toDbValue(): String = when (this) {
        ReplyScope.EVERYONE -> "everyone"
        ReplyScope.FOLLOWING -> "following"
        ReplyScope.MENTIONED -> "mentioned"
    }

    private fun visibilityFromDb(raw: String?): VisibilityScope = when (raw) {
        "followers" -> VisibilityScope.FOLLOWERS
        "only_me" -> VisibilityScope.ONLY_ME
        else -> VisibilityScope.EVERYONE
    }

    private fun replyScopeFromDb(raw: String?): ReplyScope = when (raw) {
        "following" -> ReplyScope.FOLLOWING
        "mentioned" -> ReplyScope.MENTIONED
        else -> ReplyScope.EVERYONE
    }

    private fun parseIsoMillis(raw: String?): Long {
        if (raw.isNullOrBlank()) return System.currentTimeMillis()
        val normalized = raw.replace(Regex("\\.(\\d{3})\\d*"), ".$1")
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (p in patterns) {
            runCatching {
                val sdf = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                return sdf.parse(normalized)?.time ?: return@runCatching
            }
        }
        return System.currentTimeMillis()
    }

    private fun formatRelativeTime(createdAtMillis: Long): String {
        val diffSec = ((System.currentTimeMillis() - createdAtMillis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "now"
            diffSec < 3600 -> "${diffSec / 60}m"
            diffSec < 86400 -> "${diffSec / 3600}h"
            diffSec < 604800 -> "${diffSec / 86400}d"
            else -> SimpleDateFormat("MMM d", Locale.getDefault()).format(java.util.Date(createdAtMillis))
        }
    }

    private fun parseErrorMessage(raw: String, fallback: String): String {
        val extracted = runCatching {
            val obj = JSONObject(raw)
            obj.optString("error_description")
                .ifBlank { obj.optString("msg") }
                .ifBlank { obj.optString("message") }
        }.getOrDefault("")
        return sanitizeUserMessage(extracted, fallback)
    }

    companion object {
        const val OAUTH_REDIRECT_URI = "com.aistudio.flexsocial.qxvktr://login-callback"

        private val blockedBackendTerms = listOf(
            "supabase", "gotrue", "postgrest", "twilio", "mailchimp", "edge function",
            "ai studio", "secret", "supabase_url", "supabase_anon_key", "google_web_client_id",
            "apikey", "anon key", "service_role", "jwt", "rls", "pgrst", "postgres",
            "rest/v1", "auth/v1", "sql", "schema", "exception", "okhttp", "ssl", "http://"
        )

        fun sanitizeUserMessage(raw: String?, fallback: String): String {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank()) return fallback
            val lower = clean.lowercase()
            return when {
                "invalid login credentials" in lower -> "Incorrect email or password."
                "email not confirmed" in lower -> "Please confirm your email address before signing in."
                "already registered" in lower || "already exists" in lower -> "An account with this information already exists."
                "expired" in lower && ("otp" in lower || "token" in lower || "code" in lower) -> "That code has expired. Please request a new one."
                "invalid" in lower && ("otp" in lower || "token" in lower || "code" in lower) -> "Invalid verification code. Please try again."
                "rate limit" in lower || "too many" in lower -> "Too many attempts. Please wait a moment and try again."
                "unsupported phone provider" in lower || "phone logins are disabled" in lower -> "Phone sign-in is temporarily unavailable."
                "provider is not enabled" in lower -> "This sign-in method is temporarily unavailable."
                "invalid phone" in lower -> "Please enter a valid phone number with country code."
                "network" in lower || "timeout" in lower || "unable to resolve host" in lower -> "Connection issue. Please check your internet and try again."
                blockedBackendTerms.any { it in lower } -> fallback
                clean.startsWith("{") || clean.startsWith("<") -> fallback
                clean.length > 140 -> fallback
                else -> clean
            }
        }
    }
}
