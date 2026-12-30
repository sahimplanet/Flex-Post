package com.example.data.remote

import com.example.data.model.FlexPost
import com.example.data.model.PrivacySettings
import com.example.data.model.ReplyScope
import com.example.data.model.SocialPlatform
import com.example.data.model.StoryItem
import com.example.data.model.UserProfile
import com.example.data.model.VisibilityScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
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

data class LikesSnapshot(
    val countsByPostId: Map<String, Int>,
    val myLikedPostIds: Set<String>
)

data class FollowEdgesSnapshot(
    val myFollowingIds: Set<String>,
    val myFollowerIds: Set<String>,
    val followersCountByUser: Map<String, Int>,
    val followingCountByUser: Map<String, Int>
)

/**
 * Lightweight remote auth, database, and media client with OkHttp disk caching.
 * Private provider credentials stay strictly server-side and are never bundled into the APK.
 */
class FlexRemoteClient(httpCacheDir: File? = null) {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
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
    // Storage Uploads (Public-read Supabase bucket: "media")
    // Path prefix is {userId}/{folder}/{filename} so auth.uid() RLS checks pass.
    // -------------------------------------------------------------------------

    suspend fun uploadMediaToBucket(
        folder: String,
        fileBytes: ByteArray,
        contentType: String = "image/jpeg",
        fileName: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: throw IllegalStateException("Please sign in to upload media.")
            require(ServiceConfig.isSupabaseConfigured) { "Media upload is temporarily unavailable." }
            require(fileBytes.isNotEmpty()) { "Selected file is empty." }
            val ext = extensionForContentType(contentType)
            val isVideo = contentType.startsWith("video/", ignoreCase = true)
            val safeFolder = folder.trim('/').lowercase().ifBlank { if (isVideo) "videos" else "posts" }
            val resolvedName = fileName?.takeIf { it.isNotBlank() }
                ?: "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}.$ext"
            val objectPath = "${active.userId}/$safeFolder/$resolvedName"
            val isOverwrite = !fileName.isNullOrBlank()
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/storage/v1/object/$MEDIA_BUCKET/$objectPath")
                .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Content-Type", contentType)
                .addHeader("x-upsert", if (isOverwrite) "true" else "false")
                .post(fileBytes.toRequestBody(contentType.toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    throw IllegalStateException(
                        formatSupabaseDiagnostic(
                            stage = if (isVideo) "Video upload to '$MEDIA_BUCKET'" else "Photo upload to '$MEDIA_BUCKET'",
                            httpCode = res.code,
                            rawBody = body
                        )
                    )
                }
                "${ServiceConfig.supabaseUrl}/storage/v1/object/public/$MEDIA_BUCKET/$objectPath"
            }
        }
    }

    suspend fun uploadMediaFileToBucket(
        folder: String,
        file: File,
        contentType: String = "video/mp4",
        fileName: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: throw IllegalStateException("Please sign in to upload media.")
            require(ServiceConfig.isSupabaseConfigured) { "Media upload is temporarily unavailable." }
            require(file.exists() && file.length() > 0L) { "Selected video file is empty." }
            val ext = extensionForContentType(contentType)
            val isVideo = contentType.startsWith("video/", ignoreCase = true)
            val safeFolder = folder.trim('/').lowercase().ifBlank { if (isVideo) "videos" else "posts" }
            val resolvedName = fileName?.takeIf { it.isNotBlank() }
                ?: "${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}.$ext"
            val objectPath = "${active.userId}/$safeFolder/$resolvedName"
            val isOverwrite = !fileName.isNullOrBlank()
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/storage/v1/object/$MEDIA_BUCKET/$objectPath")
                .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                .addHeader("Authorization", "Bearer ${active.accessToken}")
                .addHeader("Content-Type", contentType)
                .addHeader("x-upsert", if (isOverwrite) "true" else "false")
                .post(file.asRequestBody(contentType.toMediaType()))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val body = res.body?.string().orEmpty()
                    throw IllegalStateException(
                        formatSupabaseDiagnostic(
                            stage = if (isVideo) "Video upload to '$MEDIA_BUCKET'" else "Photo upload to '$MEDIA_BUCKET'",
                            httpCode = res.code,
                            rawBody = body
                        )
                    )
                }
                "${ServiceConfig.supabaseUrl}/storage/v1/object/public/$MEDIA_BUCKET/$objectPath"
            }
        }
    }

    private fun extensionForContentType(contentType: String): String = when {
        contentType.contains("quicktime", ignoreCase = true) -> "mov"
        contentType.contains("webm", ignoreCase = true) -> "webm"
        contentType.contains("3gpp", ignoreCase = true) -> "3gp"
        contentType.contains("matroska", ignoreCase = true) -> "mkv"
        contentType.contains("mp4", ignoreCase = true) -> "mp4"
        contentType.contains("m4v", ignoreCase = true) -> "m4v"
        contentType.contains("png", ignoreCase = true) -> "png"
        contentType.contains("webp", ignoreCase = true) -> "webp"
        else -> "jpg"
    }

    suspend fun uploadProfileImage(
        folder: String,
        fileBytes: ByteArray,
        contentType: String = "image/jpeg"
    ): Result<String> {
        val ext = when {
            contentType.contains("png", ignoreCase = true) -> "png"
            contentType.contains("webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        return uploadMediaToBucket(
            folder = folder,
            fileBytes = fileBytes,
            contentType = contentType,
            fileName = "latest.$ext"
        ).map { url -> "$url?v=${System.currentTimeMillis()}" }
    }

    // -------------------------------------------------------------------------
    // Profiles, Posts, Likes, Reposts, Bookmarks, Follows, Blocks, Reports
    // -------------------------------------------------------------------------

    suspend fun upsertProfile(profile: UserProfile): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching
            if (active.userId.isBlank() || !ServiceConfig.isSupabaseConfigured) return@runCatching
            val safeAvatar = sanitizeRemoteMediaUrl(profile.avatarUriString)
            val safeBanner = sanitizeRemoteMediaUrl(profile.bannerUriString)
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
                    if (profile.avatarUriString == null) {
                        put("avatar_url", JSONObject.NULL)
                    } else if (safeAvatar != null) {
                        put("avatar_url", safeAvatar)
                    }
                    if (profile.bannerUriString == null) {
                        put("banner_url", JSONObject.NULL)
                    } else if (safeBanner != null) {
                        put("banner_url", safeBanner)
                    }
                    if (profile.socialLinks.isNotEmpty()) {
                        put("social_links", socialLinksToJson(profile.socialLinks))
                    }
                }
            fun executeUpsert(body: JSONObject) = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?on_conflict=id")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "resolution=merge-duplicates,return=minimal")
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
                .let { req -> client.newCall(req).execute() }

            executeUpsert(payload).use { res ->
                if (!res.isSuccessful && res.code != 409) {
                    val body = res.body?.string().orEmpty()
                    if (payload.has("social_links") && body.contains("social_links", ignoreCase = true)) {
                        payload.remove("social_links")
                        executeUpsert(payload).use { retryRes ->
                            if (!retryRes.isSuccessful && retryRes.code != 409) {
                                val retryBody = retryRes.body?.string().orEmpty()
                                throw IllegalStateException(parseErrorMessage(retryBody, "Could not save your profile changes."))
                            }
                        }
                    } else {
                        throw IllegalStateException(parseErrorMessage(body, "Could not save your profile changes."))
                    }
                }
            }
        }
    }

    suspend fun saveSocialLinks(socialLinks: Map<SocialPlatform, String>): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val active = session ?: return@runCatching
                if (active.userId.isBlank() || !ServiceConfig.isSupabaseConfigured) return@runCatching
                val linksJson = socialLinksToJson(socialLinks)

                // 1. Always persist to Supabase Auth user_metadata so links survive logout/login
                //    even before the optional profiles.social_links SQL migration is applied.
                val authPayload = JSONObject().put("data", JSONObject().put("social_links", linksJson))
                val authReq = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/auth/v1/user")
                    .applySupabaseHeaders(active.accessToken)
                    .put(authPayload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(authReq).execute().use { res ->
                    if (!res.isSuccessful) {
                        val body = res.body?.string().orEmpty()
                        throw IllegalStateException(parseErrorMessage(body, "Could not save your social links."))
                    }
                }

                // 2. Also mirror into public.profiles.social_links when that column exists.
                val profilePayload = JSONObject().put("social_links", linksJson)
                val profileReq = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?id=eq.${active.userId}")
                    .applySupabaseHeaders(active.accessToken)
                    .addHeader("Prefer", "return=minimal")
                    .patch(profilePayload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(profileReq).execute().use { res ->
                    if (!res.isSuccessful && res.code != 400 && res.code != 404) {
                        val body = res.body?.string().orEmpty()
                        if (!body.contains("social_links", ignoreCase = true)) {
                            throw IllegalStateException(parseErrorMessage(body, "Could not sync your social links."))
                        }
                    }
                }
            }
        }

    private fun fetchAuthUserSocialLinks(accessToken: String): Map<SocialPlatform, String>? {
        return runCatching {
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/auth/v1/user")
                .applySupabaseHeaders(accessToken)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching null
                val root = JSONObject(res.body?.string().orEmpty().ifBlank { "{}" })
                val meta = root.optJSONObject("user_metadata") ?: return@runCatching null
                if (!meta.has("social_links")) return@runCatching null
                parseSocialLinksJson(meta.optJSONObject("social_links"))
            }
        }.getOrNull()
    }

    suspend fun fetchOwnProfile(): Result<UserProfile?> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching null
            if (active.userId.isBlank() || !ServiceConfig.isSupabaseConfigured) return@runCatching null
            val baseColumns = "id,handle,display_name,bio,avatar_url,banner_url,website,is_verified,phone_verified,phone_e164,is_private,following_visibility,followers_visibility,likes_visibility,reply_visibility"

            fun executeSelect(columns: String) = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?select=$columns&id=eq.${active.userId}&limit=1")
                .applySupabaseHeaders(active.accessToken)
                .get()
                .build()
                .let { req -> client.newCall(req).execute() }

            val profileJson = executeSelect("$baseColumns,social_links").use { res ->
                if (res.isSuccessful) {
                    val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    arr.optJSONObject(0)
                } else {
                    val errBody = res.body?.string().orEmpty()
                    if (res.code == 400 || res.code == 404 || errBody.contains("social_links", ignoreCase = true)) {
                        executeSelect(baseColumns).use { retryRes ->
                            if (!retryRes.isSuccessful) return@runCatching null
                            val arr = JSONArray(retryRes.body?.string().orEmpty().ifBlank { "[]" })
                            arr.optJSONObject(0)
                        }
                    } else {
                        null
                    }
                }
            } ?: return@runCatching null

            val id = profileJson.optString("id")
            if (id != active.userId) return@runCatching null
            val parsed = parseProfileJson(profileJson)
            val metaLinks = if (parsed.socialLinks.isEmpty()) {
                fetchAuthUserSocialLinks(active.accessToken)
            } else null
            if (metaLinks != null) {
                parsed.copy(socialLinks = metaLinks)
            } else {
                parsed
            }
        }
    }

    suspend fun fetchPublicProfilesByIds(ids: Set<String>): Result<Map<String, UserProfile>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptyMap()
                val validIds = ids.filter { it.isNotBlank() && isUuidFormat(it) }.distinct()
                if (validIds.isEmpty()) return@runCatching emptyMap()
                val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                val inClause = validIds.joinToString(",")
                val baseColumns = "id,handle,display_name,bio,avatar_url,banner_url,website,is_verified,is_private,following_visibility,followers_visibility,likes_visibility,reply_visibility"

                fun exec(columns: String) = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?select=$columns&id=in.($inClause)")
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                    .let { req -> client.newCall(req).execute() }

                val arr = exec("$baseColumns,social_links").use { res ->
                    if (res.isSuccessful) {
                        JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    } else {
                        exec(baseColumns).use { retryRes ->
                            if (!retryRes.isSuccessful) return@runCatching emptyMap()
                            JSONArray(retryRes.body?.string().orEmpty().ifBlank { "[]" })
                        }
                    }
                }
                buildMap {
                    for (i in 0 until arr.length()) {
                        val row = arr.optJSONObject(i) ?: continue
                        val parsed = parseProfileJson(row)
                        if (parsed.id.isNotBlank()) put(parsed.id, parsed)
                    }
                }
            }
        }

    suspend fun fetchProfiles(): Result<List<UserProfile>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptyList()
            val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
            val baseColumns = "id,handle,display_name,bio,avatar_url,banner_url,website,is_verified,is_private,following_visibility,followers_visibility,likes_visibility,reply_visibility"
            fun exec(columns: String) = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?select=$columns&limit=200")
                .applySupabaseHeaders(token)
                .get()
                .build()
                .let { req -> client.newCall(req).execute() }

            val arr = exec("$baseColumns,social_links").use { res ->
                if (res.isSuccessful) {
                    JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                } else {
                    exec(baseColumns).use { retryRes ->
                        if (!retryRes.isSuccessful) return@runCatching emptyList()
                        JSONArray(retryRes.body?.string().orEmpty().ifBlank { "[]" })
                    }
                }
            }
            buildList {
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val parsed = parseProfileJson(row)
                    if (parsed.id.isNotBlank()) add(parsed)
                }
            }
        }
    }

    suspend fun isHandleTaken(handle: String, excludeUserId: String? = null): Boolean =
        withContext(Dispatchers.IO) {
            val clean = handle.trim().removePrefix("@").lowercase()
            if (clean.length < 3 || !ServiceConfig.isSupabaseConfigured) return@withContext false
            runCatching {
                val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?select=id,handle&handle=ilike.$encoded&limit=5")
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching false
                    val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    for (i in 0 until arr.length()) {
                        val row = arr.optJSONObject(i) ?: continue
                        val rowId = row.optString("id")
                        if (excludeUserId == null || rowId != excludeUserId) {
                            return@runCatching true
                        }
                    }
                    false
                }
            }.getOrDefault(false)
        }

    suspend fun findExistingHandles(candidates: List<String>, excludeUserId: String? = null): Set<String> =
        withContext(Dispatchers.IO) {
            val cleaned = candidates
                .map { it.trim().removePrefix("@").lowercase() }
                .filter { it.matches(Regex("^[a-z0-9_]{3,30}$")) }
                .distinct()
            if (cleaned.isEmpty() || !ServiceConfig.isSupabaseConfigured) return@withContext emptySet()
            runCatching {
                val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                val inClause = cleaned.joinToString(",")
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?select=id,handle&handle=in.($inClause)&limit=50")
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching emptySet()
                    val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    buildSet {
                        for (i in 0 until arr.length()) {
                            val row = arr.optJSONObject(i) ?: continue
                            val rowId = row.optString("id")
                            val h = row.optString("handle").lowercase()
                            if (h.isNotBlank() && (excludeUserId == null || rowId != excludeUserId)) {
                                add(h)
                            }
                        }
                    }
                }
            }.getOrDefault(emptySet())
        }

    suspend fun isPhoneRegistered(phoneE164: String): Boolean =
        withContext(Dispatchers.IO) {
            val clean = phoneE164.trim()
            if (clean.isBlank() || !ServiceConfig.isSupabaseConfigured) return@withContext false
            runCatching {
                val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?select=id&phone_e164=eq.$encoded&limit=1")
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching false
                    val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    arr.length() > 0
                }
            }.getOrDefault(false)
        }

    private fun parseProfileJson(o: JSONObject): UserProfile {
        val id = o.optString("id")
        val displayName = o.optString("display_name").ifBlank { "Flex Member" }
        val initials = displayName.split(" ")
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .take(2)
            .joinToString("")
            .ifBlank { "FX" }
        return UserProfile(
            id = id,
            handle = o.optString("handle", "flex"),
            displayName = displayName,
            bio = o.optString("bio", ""),
            avatarUriString = sanitizeRemoteMediaUrl(o.optNullableString("avatar_url")),
            bannerUriString = sanitizeRemoteMediaUrl(o.optNullableString("banner_url")),
            avatarInitials = initials,
            avatarColorIndex = (id.hashCode() and 0x7fffffff) % 6,
            isVerified = o.optBoolean("is_verified", false),
            phoneVerified = o.optBoolean("phone_verified", false),
            phoneE164 = o.optNullableString("phone_e164"),
            website = o.optNullableString("website"),
            socialLinks = parseSocialLinksJson(o.optJSONObject("social_links")),
            privacy = PrivacySettings(
                followingVisibility = visibilityFromDb(o.optString("following_visibility")),
                followersVisibility = visibilityFromDb(o.optString("followers_visibility")),
                likesVisibility = visibilityFromDb(o.optString("likes_visibility")),
                replyVisibility = replyScopeFromDb(o.optString("reply_visibility")),
                isPrivateProfile = o.optBoolean("is_private", false)
            )
        )
    }

    private fun socialLinksToJson(links: Map<SocialPlatform, String>): JSONObject =
        JSONObject().apply {
            links.forEach { (platform, url) ->
                val clean = url.trim()
                if (clean.isNotBlank()) put(platform.name, clean)
            }
        }

    private fun parseSocialLinksJson(obj: JSONObject?): Map<SocialPlatform, String> {
        if (obj == null) return emptyMap()
        return buildMap {
            SocialPlatform.entries.forEach { platform ->
                val value = obj.optString(platform.name)
                if (value.isNotBlank() && value != "null") {
                    put(platform, value)
                }
            }
        }
    }

    suspend fun fetchPosts(profilesById: Map<String, UserProfile>): Result<List<FlexPost>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptyList()
                val initialToken = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                fun executeFetch(bearer: String, includeOrder: Boolean) = Request.Builder()
                    .url(
                        if (includeOrder) "${ServiceConfig.supabaseUrl}/rest/v1/posts?select=*&order=created_at.desc&limit=150"
                        else "${ServiceConfig.supabaseUrl}/rest/v1/posts?select=*&limit=150"
                    )
                    .applySupabaseHeaders(bearer)
                    .get()
                    .build()
                    .let { req -> client.newCall(req).execute() }

                val rawJson = executeFetch(initialToken, includeOrder = true).use { res ->
                    if (res.isSuccessful) {
                        res.body?.string().orEmpty().ifBlank { "[]" }
                    } else if (res.code == 401 && initialToken != ServiceConfig.supabaseAnonKey) {
                        res.close()
                        executeFetch(ServiceConfig.supabaseAnonKey, includeOrder = true).use { retryRes ->
                            if (!retryRes.isSuccessful) {
                                val errBody = retryRes.body?.string().orEmpty()
                                throw IllegalStateException(
                                    formatSupabaseDiagnostic("Load posts", retryRes.code, errBody)
                                )
                            }
                            retryRes.body?.string().orEmpty().ifBlank { "[]" }
                        }
                    } else if (res.code == 400) {
                        val errBody = res.body?.string().orEmpty()
                        if (errBody.contains("created_at", ignoreCase = true)) {
                            executeFetch(initialToken, includeOrder = false).use { retryRes ->
                                if (!retryRes.isSuccessful) {
                                    val retryErr = retryRes.body?.string().orEmpty()
                                    throw IllegalStateException(
                                        formatSupabaseDiagnostic("Load posts", retryRes.code, retryErr)
                                    )
                                }
                                retryRes.body?.string().orEmpty().ifBlank { "[]" }
                            }
                        } else {
                            throw IllegalStateException(
                                formatSupabaseDiagnostic("Load posts", res.code, errBody)
                            )
                        }
                    } else {
                        val errBody = res.body?.string().orEmpty()
                        throw IllegalStateException(
                            formatSupabaseDiagnostic("Load posts", res.code, errBody)
                        )
                    }
                }
                val arr = JSONArray(rawJson)
                buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val id = o.optString("id")
                            val authorId = o.optNullableString("user_id") ?: o.optNullableString("author_id").orEmpty()
                            if (id.isBlank() || authorId.isBlank()) continue
                            val author = profilesById[authorId]
                            val createdMillis = parseIsoMillis(o.optString("created_at"))
                            val rawMediaUrl = sanitizeRemoteMediaUrl(
                                o.optNullableString("media_url") ?: o.optNullableString("media")
                            )
                            val rawMediaType = o.optNullableString("media_type")?.lowercase()
                            val isVideo = when (rawMediaType) {
                                "video" -> true
                                "image" -> false
                                else -> isVideoUrl(rawMediaUrl)
                            }
                            val resolvedMediaType = when {
                                rawMediaUrl == null -> null
                                isVideo -> "video"
                                else -> "image"
                            }
                            val bodyText = o.optNullableString("caption") ?: o.optNullableString("content").orEmpty()
                            val songName = o.optNullableString("song")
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
                                    content = bodyText,
                                    timestampLabel = formatRelativeTime(createdMillis),
                                    createdAtMillis = createdMillis,
                                    topic = o.optNullableString("topic"),
                                    mediaUriString = if (isVideo) null else rawMediaUrl,
                                    videoUriString = if (isVideo) rawMediaUrl else null,
                                    videoDurationSeconds = if (isVideo) 30 else 0,
                                    mediaType = resolvedMediaType,
                                    song = songName,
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

    suspend fun fetchRawPostAuthorIds(): Set<String> = withContext(Dispatchers.IO) {
        if (!ServiceConfig.isSupabaseConfigured) return@withContext emptySet()
        runCatching {
            val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/posts?select=*&order=created_at.desc&limit=150")
                .applySupabaseHeaders(token)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return@runCatching emptySet()
                val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                buildSet {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val uid = o.optNullableString("user_id") ?: o.optNullableString("author_id")
                        if (!uid.isNullOrBlank()) add(uid)
                    }
                }
            }
        }.getOrDefault(emptySet())
    }

    suspend fun fetchLikesSnapshot(): Result<LikesSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ServiceConfig.isSupabaseConfigured) {
                return@runCatching LikesSnapshot(emptyMap(), emptySet())
            }
            val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
            val currentUserId = session?.userId

            fun fetchFromTable(table: String): JSONArray? {
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/$table?select=user_id,post_id&limit=10000")
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                return client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) {
                        JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    } else null
                }
            }

            val arr = fetchFromTable("likes") ?: fetchFromTable("post_likes") ?: JSONArray()
            val counts = HashMap<String, Int>()
            val mine = HashSet<String>()
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val pid = row.optString("post_id")
                val uid = row.optString("user_id")
                if (pid.isNotBlank() && uid.isNotBlank()) {
                    counts[pid] = (counts[pid] ?: 0) + 1
                    if (currentUserId != null && uid == currentUserId) {
                        mine.add(pid)
                    }
                }
            }
            LikesSnapshot(countsByPostId = counts, myLikedPostIds = mine)
        }
    }

    suspend fun fetchFollowEdges(): Result<FollowEdgesSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ServiceConfig.isSupabaseConfigured) {
                return@runCatching FollowEdgesSnapshot(emptySet(), emptySet(), emptyMap(), emptyMap())
            }
            val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
            val currentUserId = session?.userId
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/follows?select=follower_id,following_id&limit=10000")
                .applySupabaseHeaders(token)
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    throw IllegalStateException("Could not load follows.")
                }
                val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                val myFollowing = HashSet<String>()
                val myFollowers = HashSet<String>()
                val followersCount = HashMap<String, Int>()
                val followingCount = HashMap<String, Int>()
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val followerId = row.optString("follower_id")
                    val followingId = row.optString("following_id")
                    if (followerId.isBlank() || followingId.isBlank()) continue
                    followingCount[followerId] = (followingCount[followerId] ?: 0) + 1
                    followersCount[followingId] = (followersCount[followingId] ?: 0) + 1
                    if (currentUserId != null) {
                        if (followerId == currentUserId) myFollowing.add(followingId)
                        if (followingId == currentUserId) myFollowers.add(followerId)
                    }
                }
                FollowEdgesSnapshot(
                    myFollowingIds = myFollowing,
                    myFollowerIds = myFollowers,
                    followersCountByUser = followersCount,
                    followingCountByUser = followingCount
                )
            }
        }
    }

    suspend fun fetchStories(profilesById: Map<String, UserProfile>): Result<List<StoryItem>> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!ServiceConfig.isSupabaseConfigured) return@runCatching emptyList()
                val token = session?.accessToken ?: ServiceConfig.supabaseAnonKey
                val req = Request.Builder()
                    .url("${ServiceConfig.supabaseUrl}/rest/v1/stories?select=*&order=created_at.desc&limit=200")
                    .applySupabaseHeaders(token)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        return@runCatching emptyList()
                    }
                    val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
                    buildList {
                        for (i in 0 until arr.length()) {
                            val o = arr.optJSONObject(i) ?: continue
                            val id = o.optString("id")
                            val userId = o.optNullableString("user_id") ?: o.optNullableString("author_id").orEmpty()
                            if (id.isBlank() || userId.isBlank()) continue
                            val author = profilesById[userId]
                            val createdMillis = parseIsoMillis(o.optString("created_at"))
                            add(
                                StoryItem(
                                    id = id,
                                    authorId = userId,
                                    authorName = author?.displayName ?: "Flex Member",
                                    authorHandle = author?.handle ?: "flex",
                                    authorInitials = author?.avatarInitials ?: "FX",
                                    authorColorIndex = author?.avatarColorIndex ?: ((userId.hashCode() and 0x7fffffff) % 6),
                                    authorAvatarRes = author?.avatarRes,
                                    authorAvatarUriString = author?.avatarUriString,
                                    caption = o.optString("caption", ""),
                                    backgroundColorIndex = o.optInt("background_color_index", 0),
                                    mediaUriString = sanitizeRemoteMediaUrl(
                                        o.optNullableString("media_url") ?: o.optNullableString("media")
                                    ),
                                    timestampLabel = formatRelativeTime(createdMillis),
                                    createdAtMillis = createdMillis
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
        mediaUrl: String? = null,
        mediaType: String? = null,
        song: String? = null
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: throw IllegalStateException("Please sign in to publish a post.")
            require(ServiceConfig.isSupabaseConfigured) { "Publishing is temporarily unavailable." }
            val safeMediaUrl = requirePublicMediaUrlIfPresent(mediaUrl)
            val resolvedMediaType = mediaType?.lowercase()?.takeIf { it == "image" || it == "video" }
                ?: safeMediaUrl?.let { if (isVideoUrl(it)) "video" else "image" }
            val cleanSong = song?.trim()?.takeIf { it.isNotBlank() }

            fun executePost(payload: JSONObject) = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/posts")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
                .let { req -> client.newCall(req).execute() }

            val payload = JSONObject()
                .put("user_id", active.userId)
                .put("author_id", active.userId)
                .put("caption", content)
                .put("content", content)
                .apply {
                    if (!topic.isNullOrBlank()) put("topic", topic)
                    if (!parentPostId.isNullOrBlank()) put("parent_post_id", parentPostId)
                    if (!safeMediaUrl.isNullOrBlank()) put("media_url", safeMediaUrl)
                    if (resolvedMediaType != null) put("media_type", resolvedMediaType)
                    if (cleanSong != null) put("song", cleanSong)
                }

            val removableColumns = listOf("song", "topic", "media_type", "parent_post_id", "author_id", "user_id", "content", "caption")
            repeat(8) {
                executePost(payload).use { res ->
                    if (res.isSuccessful) {
                        val body = res.body?.string().orEmpty()
                        return@runCatching runCatching {
                            JSONArray(body).optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
                        }.getOrNull()
                    }
                    val errBody = res.body?.string().orEmpty()
                    val missingCol = extractMissingColumnName(errBody)
                    if (res.code == 400 && missingCol != null) {
                        if (missingCol == "media_url" && payload.has("media_url") && !payload.has("media")) {
                            val urlVal = payload.optString("media_url")
                            payload.remove("media_url")
                            payload.put("media", urlVal)
                            return@repeat
                        }
                        if (missingCol in removableColumns && payload.has(missingCol)) {
                            payload.remove(missingCol)
                            return@repeat
                        }
                    }
                    if (res.code == 400) {
                        val found = removableColumns.firstOrNull { payload.has(it) && errBody.contains("'$it'", ignoreCase = true) }
                        if (found != null) {
                            payload.remove(found)
                            return@repeat
                        }
                    }
                    throw IllegalStateException(
                        formatSupabaseDiagnostic("Save post to 'posts'", res.code, errBody)
                    )
                }
            }
            throw IllegalStateException("Save post to 'posts' failed after adjusting schema columns.")
        }
    }

    suspend fun insertStory(
        caption: String,
        mediaUrl: String?,
        backgroundColorIndex: Int
    ): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: throw IllegalStateException("Please sign in to share a story.")
            require(ServiceConfig.isSupabaseConfigured) { "Stories are temporarily unavailable." }
            val safeMediaUrl = requirePublicMediaUrlIfPresent(mediaUrl)

            fun exec(payload: JSONObject) = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/stories")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "return=representation")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
                .let { req -> client.newCall(req).execute() }

            val payload = JSONObject()
                .put("user_id", active.userId)
                .put("caption", caption)
                .put("background_color_index", backgroundColorIndex)
                .apply {
                    if (!safeMediaUrl.isNullOrBlank()) put("media_url", safeMediaUrl)
                }

            val optionalCols = listOf("caption", "background_color_index")
            repeat(4) {
                exec(payload).use { res ->
                    if (res.isSuccessful) {
                        val body = res.body?.string().orEmpty()
                        return@runCatching runCatching {
                            JSONArray(body).optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
                        }.getOrNull()
                    }
                    val errBody = res.body?.string().orEmpty()
                    val missingCol = extractMissingColumnName(errBody)
                    if (res.code == 400 && missingCol != null) {
                        if (missingCol == "user_id" && payload.has("user_id") && !payload.has("author_id")) {
                            payload.remove("user_id")
                            payload.put("author_id", active.userId)
                            return@repeat
                        }
                        if (missingCol in optionalCols && payload.has(missingCol)) {
                            payload.remove(missingCol)
                            return@repeat
                        }
                    }
                    throw IllegalStateException(
                        formatSupabaseDiagnostic("Save story to 'stories'", res.code, errBody)
                    )
                }
            }
            throw IllegalStateException("Save story to 'stories' failed after adjusting schema columns.")
        }
    }

    suspend fun deletePost(postId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val active = session ?: return@runCatching
            if (!ServiceConfig.isSupabaseConfigured) return@runCatching
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/posts?id=eq.$postId&user_id=eq.${active.userId}")
                .applySupabaseHeaders(active.accessToken)
                .delete()
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful && res.code == 400) {
                    val fallbackReq = Request.Builder()
                        .url("${ServiceConfig.supabaseUrl}/rest/v1/posts?id=eq.$postId&author_id=eq.${active.userId}")
                        .applySupabaseHeaders(active.accessToken)
                        .delete()
                        .build()
                    client.newCall(fallbackReq).execute().use { }
                }
            }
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
        togglePostUserJoinTable("likes", postId, liked)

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
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 409) {
                        val body = res.body?.string().orEmpty()
                        throw IllegalStateException(parseErrorMessage(body, "Could not update follow status."))
                    }
                }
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
            if (active.userId.isBlank() || !ServiceConfig.isSupabaseConfigured) return@runCatching
            val payload = JSONObject()
                .put("handle", handle)
                .put("display_name", displayName)
                .put("bio", bio)
                .put("website", website ?: JSONObject.NULL)
                .put("phone_e164", phoneE164 ?: JSONObject.NULL)
                .put("phone_verified", phoneVerified)
                .put("is_verified", isVerified)
            val req = Request.Builder()
                .url("${ServiceConfig.supabaseUrl}/rest/v1/profiles?id=eq.${active.userId}")
                .applySupabaseHeaders(active.accessToken)
                .addHeader("Prefer", "return=minimal")
                .patch(payload.toString().toRequestBody(jsonMedia))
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

    private fun extractMissingColumnName(rawBody: String): String? {
        val patterns = listOf(
            Regex("""Could not find the '([^']+)' column""", RegexOption.IGNORE_CASE),
            Regex("""column ["']?([a-zA-Z0-9_]+)["']? of relation""", RegexOption.IGNORE_CASE),
            Regex("""column ["']?([a-zA-Z0-9_]+)["']? does not exist""", RegexOption.IGNORE_CASE)
        )
        for (regex in patterns) {
            val match = regex.find(rawBody)?.groupValues?.getOrNull(1)
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    companion object {
        const val OAUTH_REDIRECT_URI = "com.aistudio.flexsocial.qxvktr://login-callback"
        const val MEDIA_BUCKET = "media"

        fun formatSupabaseDiagnostic(stage: String, httpCode: Int, rawBody: String): String {
            val parsed = runCatching {
                val obj = JSONObject(rawBody)
                val code = obj.optString("code").ifBlank { obj.optString("statusCode") }
                val message = obj.optString("message")
                    .ifBlank { obj.optString("error_description") }
                    .ifBlank { obj.optString("msg") }
                    .ifBlank { obj.optString("error") }
                val hint = obj.optString("hint")
                val details = obj.optString("details")
                buildString {
                    if (code.isNotBlank()) append("[$code] ")
                    if (message.isNotBlank()) append(message)
                    if (details.isNotBlank() && details != "null" && details != message) append(" — $details")
                    if (hint.isNotBlank() && hint != "null") append(" (hint: $hint)")
                }.trim()
            }.getOrDefault("")
            val finalDetail = parsed.ifBlank { rawBody.trim().take(240) }.ifBlank { "No error details returned." }
            val fullMessage = "$stage failed (HTTP $httpCode): $finalDetail"
            runCatching { android.util.Log.e("FlexSupabase", fullMessage) }
            return fullMessage
        }

        private val uuidRegex =
            Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")

        fun isUuidFormat(value: String): Boolean = uuidRegex.matches(value)

        fun sanitizeRemoteMediaUrl(raw: String?): String? {
            val clean = raw?.trim().orEmpty()
            if (clean.isBlank()) return null
            if (clean.any { it.isWhitespace() }) return null
            if (clean.startsWith("data:", ignoreCase = true)) return null
            if (clean.startsWith("content:", ignoreCase = true)) return null
            if (clean.startsWith("file:", ignoreCase = true)) return null
            if (!clean.startsWith("https://", ignoreCase = true)) return null
            return clean
        }

        fun requirePublicMediaUrlIfPresent(raw: String?): String? {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return null
            return sanitizeRemoteMediaUrl(trimmed)
                ?: throw IllegalArgumentException("Media must be uploaded to the media storage bucket. Only public HTTPS URLs can be saved.")
        }

        fun isVideoUrl(raw: String?): Boolean {
            val clean = raw?.substringBefore("?")?.lowercase().orEmpty()
            if (clean.isBlank()) return false
            return "/videos/" in clean ||
                clean.endsWith(".mp4") ||
                clean.endsWith(".mov") ||
                clean.endsWith(".webm") ||
                clean.endsWith(".3gp") ||
                clean.endsWith(".m4v") ||
                clean.endsWith(".mkv")
        }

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
