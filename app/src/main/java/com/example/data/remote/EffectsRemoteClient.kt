package com.example.data.remote

import com.example.data.model.EffectReportItem
import com.example.data.model.EffectType
import com.example.data.model.EffectsConfig
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.FraudAlertItem
import com.example.data.model.PaymentProvider
import com.example.data.model.PendingWithdrawalItem
import com.example.data.model.PostEffectSettings
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.UserMonetizationSettings
import com.example.data.model.WalletSummary
import com.example.data.model.WalletTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class EffectsSnapshot(
    val config: EffectsConfig,
    val settings: UserMonetizationSettings,
    val wallet: WalletSummary,
    val transactions: List<WalletTransaction>,
    val fraudAlerts: List<FraudAlertItem> = emptyList(),
    val reports: List<EffectReportItem> = emptyList(),
    val pendingWithdrawals: List<PendingWithdrawalItem> = emptyList()
)

/**
 * Calls server-side Edge Functions and read-only PostgREST endpoints for Effects & Wallet.
 * Never sends trusted prices from the client and never fakes live payment success.
 */
class EffectsRemoteClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    private fun currentAccessToken(): String? = SupabaseAuthManager.currentSessionOrNull()?.accessToken

    private fun requireConfiguredAuth(): Pair<String, String> {
        check(ServiceConfig.isSupabaseConfigured) {
            "Live wallet services are not connected yet. Add your project keys in Secrets."
        }
        val token = currentAccessToken()
            ?: throw IllegalStateException("Please sign in to access Earn and Wallet.")
        return ServiceConfig.supabaseUrl to token
    }

    suspend fun fetchSnapshot(userId: String): Result<EffectsSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, token) = requireConfiguredAuth()
            val config = fetchConfig(baseUrl, token)
            val settings = fetchSettings(baseUrl, token, userId)
            val wallet = fetchWallet(baseUrl, token, userId)
            val transactions = fetchTransactions(baseUrl, token, userId)
            val fraud = if (settings.isAdmin) fetchFraudAlerts(baseUrl, token) else emptyList()
            val reports = if (settings.isAdmin) fetchReports(baseUrl, token) else emptyList()
            val withdrawals = if (settings.isAdmin) fetchPendingWithdrawals(baseUrl, token) else emptyList()
            EffectsSnapshot(config, settings, wallet, transactions, fraud, reports, withdrawals)
        }
    }

    suspend fun enableMonetization(birthDateIso: String, termsVersion: String): Result<Unit> =
        callEffectAction(
            JSONObject()
                .put("action", "enable_monetization")
                .put("birth_date", birthDateIso)
                .put("terms_version", termsVersion)
        )

    suspend fun updateSettings(settings: UserMonetizationSettings): Result<Unit> =
        callEffectAction(
            JSONObject()
                .put("action", "update_settings")
                .put("is_enabled", settings.isEnabled)
                .put("wrapped_enabled", EffectType.WRAPPED in settings.enabledEffects)
                .put("curly_enabled", EffectType.CURLY in settings.enabledEffects)
                .put("balloons_enabled", EffectType.BALLOONS in settings.enabledEffects)
                .put("goal_enabled", EffectType.GIFT_GOAL in settings.enabledEffects)
                .put("candles_enabled", EffectType.CANDLES in settings.enabledEffects)
                .put("spotlight_enabled", EffectType.SPOTLIGHT in settings.enabledEffects)
                .put("daily_spend_limit_cents", settings.dailySpendLimitCents)
                .put("confirmed_effects", JSONArray(settings.confirmedEffects.map { it.dbKey }))
        )

    suspend fun updatePostEffects(overrides: PostEffectSettings): Result<Unit> =
        callEffectAction(
            JSONObject()
                .put("action", "update_post_effects")
                .put("post_id", overrides.postId)
                .put("curly_accepted", overrides.curlyAccepted)
                .put("blocked_effects", JSONArray(overrides.blockedEffects.map { it.dbKey }))
        )

    suspend fun adminUpdateConfig(feeBps: Int, defaultDailyLimitCents: Long): Result<Unit> =
        callEffectAction(
            JSONObject()
                .put("action", "admin_update_config")
                .put("platform_fee_bps", feeBps)
                .put("default_daily_limit_cents", defaultDailyLimitCents)
        )

    suspend fun adminRefund(transactionId: String, reason: String): Result<Unit> =
        callEffectAction(
            body = JSONObject()
                .put("action", "admin_refund")
                .put("transaction_id", transactionId)
                .put("reason", reason),
            idempotencyKey = EffectsMoneyMath.newIdempotencyKey("refund")
        )

    suspend fun initiateTopUp(
        provider: PaymentProvider,
        amountCents: Long,
        phone: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, token) = requireConfiguredAuth()
            val key = EffectsMoneyMath.newIdempotencyKey("topup")
            val body = JSONObject()
                .put("provider", provider.dbKey)
                .put("amount_cents", amountCents)
                .apply { if (!phone.isNullOrBlank()) put("phone", phone.trim()) }
            val req = Request.Builder()
                .url("$baseUrl/functions/v1/wallet-topup")
                .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("idempotency-key", key)
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IllegalStateException(mapFunctionError(raw, res.code, "Could not start wallet top-up."))
                }
                "Top-up initiated via ${provider.label}. Balance updates after payment confirmation."
            }
        }
    }

    suspend fun requestWithdrawal(
        provider: PaymentProvider,
        amountCents: Long,
        destination: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, token) = requireConfiguredAuth()
            val key = EffectsMoneyMath.newIdempotencyKey("withdraw")
            val body = JSONObject()
                .put("provider", provider.dbKey)
                .put("amount_cents", amountCents)
                .put("destination", destination.trim())
            val req = Request.Builder()
                .url("$baseUrl/functions/v1/wallet-withdraw")
                .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                .addHeader("Authorization", "Bearer $token")
                .addHeader("idempotency-key", key)
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    throw IllegalStateException(mapFunctionError(raw, res.code, "Could not submit withdrawal request."))
                }
                "Withdrawal requested (${EffectsMoneyMath.formatUsdCents(amountCents)}). Funds are held as pending until payout completes."
            }
        }
    }

    private suspend fun callEffectAction(
        body: JSONObject,
        idempotencyKey: String? = null
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val (baseUrl, token) = requireConfiguredAuth()
            val req = Request.Builder()
                .url("$baseUrl/functions/v1/effect-action")
                .addHeader("apikey", ServiceConfig.supabaseAnonKey)
                .addHeader("Authorization", "Bearer $token")
                .apply { if (idempotencyKey != null) addHeader("idempotency-key", idempotencyKey) }
                .post(body.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val raw = res.body?.string().orEmpty()
                    throw IllegalStateException(mapFunctionError(raw, res.code, "Could not update monetization settings."))
                }
            }
        }
    }

    private fun fetchConfig(baseUrl: String, token: String): EffectsConfig {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/effects_config?id=eq.1&limit=1")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return EffectsConfig()
            val o = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" }).optJSONObject(0) ?: return EffectsConfig()
            return EffectsConfig(
                platformFeeBps = o.optInt("platform_fee_bps", 1000),
                wrapPriceCents = o.optLong("wrap_price_cents", 224L),
                curlyFlowerCents = o.optLong("curly_flower_cents", 1L),
                curlyToyGunCents = o.optLong("curly_toy_gun_cents", 10L),
                curlyLionCents = o.optLong("curly_lion_cents", 102L),
                balloonPriceCents = o.optLong("balloon_price_cents", 5L),
                candlePriceCents = o.optLong("candle_price_cents", 10L),
                spotlightPriceCents = o.optLong("spotlight_price_cents", 199L),
                defaultDailyLimitCents = o.optLong("default_daily_limit_cents", 2500L),
                minTopupCents = o.optLong("min_topup_cents", 100L),
                maxTopupCents = o.optLong("max_topup_cents", 50000L),
                minWithdrawalCents = o.optLong("min_withdrawal_cents", 500L),
                wrapTtlHours = o.optInt("wrap_ttl_hours", 24)
            )
        }
    }

    private fun fetchSettings(baseUrl: String, token: String, userId: String): UserMonetizationSettings {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/user_monetization_settings?user_id=eq.$userId&limit=1")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return UserMonetizationSettings()
            val o = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" }).optJSONObject(0) ?: return UserMonetizationSettings()
            val enabled = buildSet {
                if (o.optBoolean("wrapped_enabled")) add(EffectType.WRAPPED)
                if (o.optBoolean("curly_enabled")) add(EffectType.CURLY)
                if (o.optBoolean("balloons_enabled")) add(EffectType.BALLOONS)
                if (o.optBoolean("goal_enabled")) add(EffectType.GIFT_GOAL)
                if (o.optBoolean("candles_enabled")) add(EffectType.CANDLES)
                if (o.optBoolean("spotlight_enabled")) add(EffectType.SPOTLIGHT)
            }
            val confirmedArr = o.optJSONArray("confirmed_effects") ?: JSONArray()
            val confirmed = buildSet {
                for (i in 0 until confirmedArr.length()) {
                    EffectType.fromDbKey(confirmedArr.optString(i))?.let { add(it) }
                }
            }
            return UserMonetizationSettings(
                isEnabled = o.optBoolean("is_enabled", false),
                birthDateIso = o.optString("birth_date").takeIf { it.isNotBlank() && it != "null" },
                termsAccepted = !o.optString("terms_accepted_at").isNullOrBlank() && o.optString("terms_accepted_at") != "null",
                termsVersion = o.optString("terms_version", "v1").ifBlank { "v1" },
                enabledEffects = enabled,
                dailySpendLimitCents = o.optLong("daily_spend_limit_cents", 2500L),
                confirmedEffects = confirmed,
                isAdmin = o.optBoolean("is_admin", false),
                isFrozen = o.optBoolean("is_frozen", false)
            )
        }
    }

    private fun fetchWallet(baseUrl: String, token: String, userId: String): WalletSummary {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/wallets?user_id=eq.$userId&limit=1")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return WalletSummary()
            val o = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" }).optJSONObject(0) ?: return WalletSummary()
            return WalletSummary(
                availableCents = o.optLong("available_cents", 0L),
                pendingCents = o.optLong("pending_cents", 0L),
                lifetimeEarnedCents = o.optLong("lifetime_earned_cents", 0L),
                lifetimeSpentCents = o.optLong("lifetime_spent_cents", 0L)
            )
        }
    }

    private fun fetchTransactions(baseUrl: String, token: String, userId: String): List<WalletTransaction> {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/wallet_transactions?wallet_user_id=eq.$userId&order=created_at.desc&limit=50")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        WalletTransaction(
                            id = o.optString("id"),
                            idempotencyKey = o.optString("idempotency_key"),
                            type = TransactionType.fromDbKey(o.optString("tx_type")),
                            status = TransactionStatus.fromDbKey(o.optString("status")),
                            provider = PaymentProvider.fromDbKey(o.optString("provider")),
                            effectType = EffectType.fromDbKey(o.optString("effect_type")),
                            postId = o.optString("post_id").takeIf { it.isNotBlank() && it != "null" },
                            grossCents = o.optLong("gross_cents", 0L),
                            feeCents = o.optLong("fee_cents", 0L),
                            netCents = o.optLong("net_cents", 0L),
                            balanceAfterCents = o.optLong("balance_after_cents", 0L),
                            createdAtLabel = o.optString("created_at").take(10)
                        )
                    )
                }
            }
        }
    }

    private fun fetchFraudAlerts(baseUrl: String, token: String): List<FraudAlertItem> {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/fraud_events?order=created_at.desc&limit=25")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        FraudAlertItem(
                            id = o.optString("id"),
                            userId = o.optString("user_id"),
                            ruleCode = o.optString("rule_code"),
                            severity = o.optString("severity", "medium"),
                            createdAtLabel = o.optString("created_at").take(10),
                            resolved = o.optBoolean("resolved", false)
                        )
                    )
                }
            }
        }
    }

    private fun fetchReports(baseUrl: String, token: String): List<EffectReportItem> {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/effect_reports?order=created_at.desc&limit=25")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        EffectReportItem(
                            id = o.optString("id"),
                            effectType = o.optString("effect_type"),
                            reason = o.optString("reason"),
                            details = o.optString("details"),
                            status = o.optString("status", "open"),
                            createdAtLabel = o.optString("created_at").take(10)
                        )
                    )
                }
            }
        }
    }

    private fun fetchPendingWithdrawals(baseUrl: String, token: String): List<PendingWithdrawalItem> {
        val req = Request.Builder()
            .url("$baseUrl/rest/v1/payment_intents?direction=eq.withdrawal&order=created_at.desc&limit=25")
            .addHeader("apikey", ServiceConfig.supabaseAnonKey)
            .addHeader("Authorization", "Bearer $token")
            .get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return emptyList()
            val arr = JSONArray(res.body?.string().orEmpty().ifBlank { "[]" })
            return buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        PendingWithdrawalItem(
                            id = o.optString("id"),
                            amountCents = o.optLong("amount_cents", 0L),
                            provider = PaymentProvider.fromDbKey(o.optString("provider")),
                            destinationMasked = o.optString("destination_masked", "****"),
                            status = o.optString("status", "awaiting_webhook"),
                            createdAtLabel = o.optString("created_at").take(10)
                        )
                    )
                }
            }
        }
    }

    private fun mapFunctionError(raw: String, code: Int, fallback: String): String {
        val codeStr = runCatching { JSONObject(raw).optString("error") }.getOrDefault("")
        return when {
            codeStr == "PROVIDER_NOT_CONFIGURED" || code == 503 ->
                "Live payment processing isn't connected yet. Add your Stripe, Paystack, or M-Pesa server secrets to go live."
            codeStr == "INSUFFICIENT_BALANCE" -> "Insufficient wallet balance for this amount."
            codeStr == "BELOW_MIN_WITHDRAWAL" -> "Amount is below the minimum withdrawal limit."
            codeStr == "RATE_LIMITED" || code == 429 -> "Too many requests. Please wait a minute and try again."
            codeStr == "ACCOUNT_NOT_VERIFIED" -> "Verify your account before enabling monetization."
            codeStr == "UNDER_18_NOT_ELIGIBLE" -> "You must be 18 or older to enable monetization."
            codeStr == "ACCOUNT_FROZEN" -> "Your wallet is temporarily frozen for review."
            codeStr == "ADMIN_REQUIRED" || code == 403 -> "Admin access is required for this action."
            code == 401 -> "Please sign in again to continue."
            else -> FlexRemoteClient.sanitizeUserMessage(codeStr, fallback)
        }
    }
}
