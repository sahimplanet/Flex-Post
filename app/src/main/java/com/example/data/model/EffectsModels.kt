package com.example.data.model

import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

enum class EffectType(
    val dbKey: String,
    val title: String,
    val subtitle: String,
    val defaultPriceCents: Long,
    val phaseLabel: String
) {
    WRAPPED(
        dbKey = "wrapped",
        title = "Post Wrapped",
        subtitle = "Kraft paper wrap viewers can pay to unwrap & hold",
        defaultPriceCents = 224L,
        phaseLabel = "Next"
    ),
    CURLY(
        dbKey = "curly",
        title = "Curly Items",
        subtitle = "Flower, Toy Gun & Lion gifts with quick-tap undo",
        defaultPriceCents = 10L,
        phaseLabel = "Upcoming"
    ),
    BALLOONS(
        dbKey = "balloons",
        title = "Balloons",
        subtitle = "Floating message balloons viewers attach to posts",
        defaultPriceCents = 5L,
        phaseLabel = "Upcoming"
    ),
    GIFT_GOAL(
        dbKey = "gift_goal",
        title = "Gift Goal",
        subtitle = "Shared treasure chest that celebrates at 100%",
        defaultPriceCents = 100L,
        phaseLabel = "Upcoming"
    ),
    CANDLES(
        dbKey = "candles",
        title = "Candles",
        subtitle = "Light a milestone or birthday candle with a name",
        defaultPriceCents = 10L,
        phaseLabel = "Upcoming"
    ),
    SPOTLIGHT(
        dbKey = "spotlight",
        title = "Spotlight",
        subtitle = "Boost your own post for 1 hour (Promoted label)",
        defaultPriceCents = 199L,
        phaseLabel = "Upcoming"
    );

    companion object {
        fun fromDbKey(raw: String?): EffectType? = entries.firstOrNull { it.dbKey == raw }
    }
}

enum class PaymentProvider(
    val dbKey: String,
    val label: String,
    val methodHint: String,
    val isMobileMoney: Boolean
) {
    STRIPE("stripe", "Card (Stripe)", "Visa, Mastercard, Debit", isMobileMoney = false),
    MPESA("mpesa", "M-Pesa", "Mobile money STK prompt", isMobileMoney = true),
    PAYSTACK("paystack", "Paystack", "Mobile money & card", isMobileMoney = true),
    WALLET("wallet", "Flex Wallet", "In-app USD balance", isMobileMoney = false);

    companion object {
        val externalProviders = listOf(STRIPE, MPESA, PAYSTACK)
        fun fromDbKey(raw: String?): PaymentProvider = entries.firstOrNull { it.dbKey == raw } ?: WALLET
    }
}

enum class TransactionType(val dbKey: String, val label: String, val isCredit: Boolean) {
    TOPUP("topup", "Wallet top-up", isCredit = true),
    WITHDRAWAL("withdrawal", "Withdrawal", isCredit = false),
    EFFECT_DEBIT("effect_debit", "Effect sent", isCredit = false),
    EFFECT_CREDIT("effect_credit", "Effect earned", isCredit = true),
    PLATFORM_FEE("platform_fee", "Platform fee", isCredit = false),
    REFUND("refund", "Refund", isCredit = true),
    REVERSAL("reversal", "Reversal", isCredit = false);

    companion object {
        fun fromDbKey(raw: String?): TransactionType = entries.firstOrNull { it.dbKey == raw } ?: EFFECT_DEBIT
    }
}

enum class TransactionStatus(val dbKey: String, val label: String) {
    PENDING("pending", "Pending"),
    COMPLETED("completed", "Completed"),
    FAILED("failed", "Failed"),
    REFUNDED("refunded", "Refunded"),
    REVERSED("reversed", "Reversed");

    companion object {
        fun fromDbKey(raw: String?): TransactionStatus = entries.firstOrNull { it.dbKey == raw } ?: PENDING
    }
}

data class EffectsConfig(
    val platformFeeBps: Int = 1000, // 10%
    val wrapPriceCents: Long = 224L,
    val curlyFlowerCents: Long = 1L,
    val curlyToyGunCents: Long = 10L,
    val curlyLionCents: Long = 102L,
    val balloonPriceCents: Long = 5L,
    val candlePriceCents: Long = 10L,
    val spotlightPriceCents: Long = 199L,
    val defaultDailyLimitCents: Long = 2500L, // $25.00
    val minTopupCents: Long = 100L,
    val maxTopupCents: Long = 50000L,
    val minWithdrawalCents: Long = 500L,
    val wrapTtlHours: Int = 24
) {
    val feePercentLabel: String
        get() {
            val whole = platformFeeBps / 100
            val frac = platformFeeBps % 100
            return if (frac == 0) "$whole%" else "${whole}.${frac.toString().padStart(2, '0')}%"
        }

    fun priceFor(type: EffectType): Long = when (type) {
        EffectType.WRAPPED -> wrapPriceCents
        EffectType.CURLY -> curlyToyGunCents
        EffectType.BALLOONS -> balloonPriceCents
        EffectType.GIFT_GOAL -> 100L
        EffectType.CANDLES -> candlePriceCents
        EffectType.SPOTLIGHT -> spotlightPriceCents
    }
}

data class UserMonetizationSettings(
    val isEnabled: Boolean = false,
    val birthDateIso: String? = null, // YYYY-MM-DD
    val termsAccepted: Boolean = false,
    val termsVersion: String = "v1",
    val enabledEffects: Set<EffectType> = emptySet(),
    val dailySpendLimitCents: Long = 2500L,
    val confirmedEffects: Set<EffectType> = emptySet(),
    val isAdmin: Boolean = false,
    val isFrozen: Boolean = false
) {
    fun isEffectEnabled(type: EffectType): Boolean = isEnabled && type in enabledEffects
    fun needsFirstTimeConfirmation(type: EffectType): Boolean = type !in confirmedEffects
}

data class PostEffectSettings(
    val postId: String,
    val curlyAccepted: Boolean = false,
    val blockedEffects: Set<EffectType> = emptySet()
) {
    fun isEffectAllowed(type: EffectType): Boolean = type !in blockedEffects
}

data class WalletSummary(
    val availableCents: Long = 0L,
    val pendingCents: Long = 0L,
    val lifetimeEarnedCents: Long = 0L,
    val lifetimeSpentCents: Long = 0L
)

data class WalletTransaction(
    val id: String,
    val idempotencyKey: String,
    val type: TransactionType,
    val status: TransactionStatus,
    val provider: PaymentProvider,
    val effectType: EffectType? = null,
    val postId: String? = null,
    val grossCents: Long,
    val feeCents: Long,
    val netCents: Long,
    val balanceAfterCents: Long,
    val createdAtLabel: String,
    val note: String = ""
)

data class FraudAlertItem(
    val id: String,
    val userId: String,
    val ruleCode: String,
    val severity: String,
    val createdAtLabel: String,
    val resolved: Boolean
)

data class EffectReportItem(
    val id: String,
    val effectType: String,
    val reason: String,
    val details: String,
    val status: String,
    val createdAtLabel: String
)

data class PendingWithdrawalItem(
    val id: String,
    val amountCents: Long,
    val provider: PaymentProvider,
    val destinationMasked: String,
    val status: String,
    val createdAtLabel: String
)

enum class WalletFilter(val label: String) {
    ALL("All"),
    EARNED("Earned"),
    SPENT("Spent"),
    TOP_UPS("Top-ups"),
    WITHDRAWALS("Withdrawals")
}

data class PendingEffectConfirmation(
    val effectType: EffectType,
    val grossCents: Long,
    val recipientHandle: String,
    val postId: String
)

data class EffectsUiState(
    val config: EffectsConfig = EffectsConfig(),
    val settings: UserMonetizationSettings = UserMonetizationSettings(),
    val wallet: WalletSummary = WalletSummary(),
    val transactions: List<WalletTransaction> = emptyList(),
    val walletFilter: WalletFilter = WalletFilter.ALL,
    val postOverrides: Map<String, PostEffectSettings> = emptyMap(),
    val fraudAlerts: List<FraudAlertItem> = emptyList(),
    val effectReports: List<EffectReportItem> = emptyList(),
    val pendingWithdrawals: List<PendingWithdrawalItem> = emptyList(),
    val pendingConfirmation: PendingEffectConfirmation? = null,
    val isLoading: Boolean = false,
    val isSubmittingPayment: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    val filteredTransactions: List<WalletTransaction>
        get() = when (walletFilter) {
            WalletFilter.ALL -> transactions
            WalletFilter.EARNED -> transactions.filter { it.type == TransactionType.EFFECT_CREDIT }
            WalletFilter.SPENT -> transactions.filter { it.type == TransactionType.EFFECT_DEBIT }
            WalletFilter.TOP_UPS -> transactions.filter { it.type == TransactionType.TOPUP }
            WalletFilter.WITHDRAWALS -> transactions.filter { it.type == TransactionType.WITHDRAWAL }
        }

    fun overridesFor(postId: String): PostEffectSettings =
        postOverrides[postId] ?: PostEffectSettings(postId = postId)
}

/**
 * Pure, deterministic integer-cent financial math and validation helpers.
 * Mirrors the exact server-side formula used in Postgres RPCs and Edge Functions.
 */
object EffectsMoneyMath {
    const val CURRENT_TERMS_VERSION = "v1"

    fun calculateFeeCents(grossCents: Long, feeBps: Int): Long {
        require(grossCents > 0L) { "Amount must be greater than zero." }
        require(feeBps in 0..5000) { "Platform fee must be between 0% and 50%." }
        // Exact match with Postgres: (gross * bps + 5000) / 10000
        return (grossCents * feeBps.toLong() + 5000L) / 10000L
    }

    fun calculateNetCents(grossCents: Long, feeBps: Int): Long =
        grossCents - calculateFeeCents(grossCents, feeBps)

    fun formatUsdCents(cents: Long): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale.US)
        return formatter.format(cents / 100.0)
    }

    fun parseUsdToCents(input: String): Long? {
        val cleaned = input.trim().removePrefix("$").replace(",", "")
        if (cleaned.isEmpty()) return null
        val match = Regex("^(\\d+)(?:\\.(\\d{1,2}))?$").matchEntire(cleaned) ?: return null
        val dollars = match.groupValues[1].toLongOrNull() ?: return null
        val fracStr = match.groupValues[2]
        val cents = when (fracStr.length) {
            0 -> 0L
            1 -> fracStr.toLong() * 10L
            else -> fracStr.toLong()
        }
        return dollars * 100L + cents
    }

    fun isSelfPayment(payerId: String, recipientId: String): Boolean =
        payerId.isNotBlank() && payerId == recipientId

    fun canAfford(availableCents: Long, amountCents: Long): Boolean =
        amountCents > 0L && availableCents >= amountCents

    fun withinDailyLimit(spentTodayCents: Long, amountCents: Long, dailyLimitCents: Long): Boolean =
        amountCents > 0L && spentTodayCents >= 0L && (spentTodayCents + amountCents) <= dailyLimitCents

    fun isEligibleAdult(birthDateIso: String?, todayYear: Int, todayMonth1Based: Int, todayDay: Int): Boolean {
        val parts = birthDateIso?.trim()?.split("-") ?: return false
        if (parts.size != 3) return false
        val y = parts[0].toIntOrNull() ?: return false
        val m = parts[1].toIntOrNull() ?: return false
        val d = parts[2].toIntOrNull() ?: return false
        if (m !in 1..12 || d !in 1..31 || y < 1900 || y > todayYear) return false
        var age = todayYear - y
        if (todayMonth1Based < m || (todayMonth1Based == m && todayDay < d)) {
            age--
        }
        return age >= 18
    }

    fun isEligibleAdultToday(birthDateIso: String?): Boolean {
        val cal = Calendar.getInstance()
        return isEligibleAdult(
            birthDateIso = birthDateIso,
            todayYear = cal.get(Calendar.YEAR),
            todayMonth1Based = cal.get(Calendar.MONTH) + 1,
            todayDay = cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun newIdempotencyKey(prefix: String): String {
        val cleanPrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "").take(16).ifBlank { "fx" }
        return "${cleanPrefix}_${UUID.randomUUID().toString().replace("-", "")}"
    }
}
