package com.example.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.OtpType
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.auth.user.UserSession
import io.github.jan.supabase.createSupabaseClient
import io.ktor.client.engine.android.Android
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

sealed interface EmailSignUpOutcome {
    data class NeedsVerification(
        val email: String,
        val userId: String? = null
    ) : EmailSignUpOutcome

    data class SignedIn(val session: SupabaseSession) : EmailSignUpOutcome

    data class AlreadyRegistered(val email: String) : EmailSignUpOutcome
}

/**
 * Manages authentication via official supabase-kt 3.x (auth-kt) with the Ktor Android engine.
 * Email verification codes are sent directly by Supabase SMTP — no SMTP password or email SDK
 * is ever bundled in the Android app.
 *
 * The client is created lazily only when valid Project URL and Publishable/Anon keys are set
 * via BuildConfig (.env / Secrets panel), preventing startup crashes in unconfigured previews.
 */
object SupabaseAuthManager {
    const val REDIRECT_SCHEME = "com.aistudio.flexsocial.qxvktr"
    const val REDIRECT_HOST = "login-callback"
    const val REDIRECT_URL = "$REDIRECT_SCHEME://$REDIRECT_HOST"
    const val RESET_PASSWORD_SCHEME = REDIRECT_SCHEME
    const val RESET_PASSWORD_HOST = "reset-password"
    const val RESET_PASSWORD_REDIRECT_URL = "$RESET_PASSWORD_SCHEME://$RESET_PASSWORD_HOST"

    @Volatile
    private var cachedClient: SupabaseClient? = null

    val isConfigured: Boolean
        get() = ServiceConfig.isSupabaseConfigured

    fun clientOrNull(): SupabaseClient? {
        if (!ServiceConfig.isSupabaseConfigured) return null
        return cachedClient ?: synchronized(this) {
            cachedClient ?: runCatching {
                createSupabaseClient(
                    supabaseUrl = ServiceConfig.supabaseUrl,
                    supabaseKey = ServiceConfig.supabaseAnonKey
                ) {
                    httpEngine = Android.create()
                    install(Auth) {
                        autoSaveToStorage = true
                        autoLoadFromStorage = true
                        alwaysAutoRefresh = true
                        scheme = REDIRECT_SCHEME
                        host = REDIRECT_HOST
                    }
                }
            }.getOrNull()?.also { cachedClient = it }
        }
    }

    val sessionStatusFlow: Flow<SessionStatus>
        get() = clientOrNull()?.auth?.sessionStatus ?: emptyFlow()

    fun currentSessionOrNull(): SupabaseSession? =
        clientOrNull()?.auth?.currentSessionOrNull()?.toFlexSession()

    suspend fun signUpWithEmail(
        email: String,
        password: String,
        displayName: String,
        handle: String
    ): Result<EmailSignUpOutcome> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Account creation is temporarily unavailable.")
        val cleanEmail = email.trim()
        val createdUser = client.auth.signUpWith(Email, redirectUrl = REDIRECT_URL) {
            this.email = cleanEmail
            this.password = password
            this.data = buildJsonObject {
                put("display_name", displayName.trim())
                put("handle", handle.trim())
            }
        }
        val activeSession = client.auth.currentSessionOrNull()
        val identities = createdUser?.identities
        when {
            activeSession != null -> EmailSignUpOutcome.SignedIn(activeSession.toFlexSession())
            identities != null && identities.isEmpty() -> EmailSignUpOutcome.AlreadyRegistered(cleanEmail)
            else -> EmailSignUpOutcome.NeedsVerification(
                email = createdUser?.email?.takeIf { it.isNotBlank() } ?: cleanEmail,
                userId = createdUser?.id
            )
        }
    }

    suspend fun signInWithEmail(
        email: String,
        password: String
    ): Result<SupabaseSession> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Sign-in is temporarily unavailable.")
        client.auth.signInWith(Email) {
            this.email = email.trim()
            this.password = password
        }
        val activeSession = client.auth.currentSessionOrNull()
            ?: throw IllegalStateException("Unable to sign in. Please check your email and password.")
        activeSession.toFlexSession()
    }

    suspend fun verifyEmailSignupOtp(
        email: String,
        token: String
    ): Result<SupabaseSession> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Email verification is temporarily unavailable.")
        client.auth.verifyEmailOtp(
            type = OtpType.Email.SIGNUP,
            email = email.trim(),
            token = token.trim()
        )
        val activeSession = client.auth.currentSessionOrNull()
            ?: throw IllegalStateException("Your email was verified, but sign-in could not finish. Please log in.")
        activeSession.toFlexSession()
    }

    suspend fun resendEmailSignupOtp(email: String): Result<Unit> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Email verification is temporarily unavailable.")
        client.auth.resendEmail(
            type = OtpType.Email.SIGNUP,
            email = email.trim()
        )
    }

    suspend fun sendPasswordResetEmail(email: String): Result<Unit> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Password reset is temporarily unavailable.")
        client.auth.resetPasswordForEmail(
            email = email.trim(),
            redirectUrl = RESET_PASSWORD_REDIRECT_URL
        )
    }

    suspend fun importRecoveryAccessToken(accessToken: String, refreshToken: String = ""): Result<SupabaseSession?> =
        runCatching {
            val client = clientOrNull()
                ?: throw IllegalStateException("Password reset is temporarily unavailable.")
            client.auth.importAuthToken(
                accessToken = accessToken,
                refreshToken = refreshToken,
                retrieveUser = true
            )
            client.auth.currentSessionOrNull()?.toFlexSession()
        }

    suspend fun verifyRecoveryOtp(
        email: String,
        token: String
    ): Result<SupabaseSession> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Password reset is temporarily unavailable.")
        client.auth.verifyEmailOtp(
            type = OtpType.Email.RECOVERY,
            email = email.trim(),
            token = token.trim()
        )
        val activeSession = client.auth.currentSessionOrNull()
            ?: throw IllegalStateException("Code verified, but your session could not start. Please request a new reset email.")
        activeSession.toFlexSession()
    }

    suspend fun updatePassword(newPassword: String): Result<SupabaseSession?> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Password update is temporarily unavailable.")
        client.auth.updateUser {
            password = newPassword
        }
        client.auth.currentSessionOrNull()?.toFlexSession()
    }

    suspend fun exchangeCodeForSession(code: String): Result<SupabaseSession> = runCatching {
        val client = clientOrNull()
            ?: throw IllegalStateException("Email confirmation is temporarily unavailable.")
        client.auth.exchangeCodeForSession(code = code.trim(), saveSession = true)
        val activeSession = client.auth.currentSessionOrNull()
            ?: throw IllegalStateException("Link verified, but sign-in could not finish. Please log in.")
        activeSession.toFlexSession()
    }

    suspend fun signOut(): Result<Unit> = runCatching {
        clientOrNull()?.auth?.signOut()
    }

    fun UserSession.toFlexSession(): SupabaseSession {
        val info = this.user
        val meta = info?.userMetadata
        val appMeta = info?.appMetadata
        val displayName = meta?.get("display_name")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() }
            ?: meta?.get("full_name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: meta?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val rawPhone = info?.phone?.takeIf { it.isNotBlank() }
        val normalizedPhone = rawPhone?.let { if (it.startsWith("+")) it else "+$it" }
        val provider = appMeta?.get("provider")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        return SupabaseSession(
            accessToken = accessToken,
            userId = info?.id.orEmpty(),
            email = info?.email?.takeIf { it.isNotBlank() },
            displayName = displayName,
            phone = normalizedPhone,
            phoneVerified = info?.phoneConfirmedAt != null,
            provider = provider
        )
    }
}
