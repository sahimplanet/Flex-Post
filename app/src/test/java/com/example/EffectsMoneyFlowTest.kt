package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.EffectType
import com.example.data.model.EffectsConfig
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.EffectsUiState
import com.example.data.model.PaymentProvider
import com.example.data.model.PostEffectSettings
import com.example.data.model.TransactionStatus
import com.example.data.model.TransactionType
import com.example.data.model.UserMonetizationSettings
import com.example.data.model.WalletFilter
import com.example.data.model.WalletTransaction
import com.example.ui.components.AppVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EffectsMoneyFlowTest {

    @Test
    fun feeMath_tenPercent_matchesExactRoundingForAllEffectPrices() {
        val bps = 1000 // 10%
        // Post Wrapped: $2.24 -> fee 22c, net 202c
        assertEquals(22L, EffectsMoneyMath.calculateFeeCents(224L, bps))
        assertEquals(202L, EffectsMoneyMath.calculateNetCents(224L, bps))

        // Curly Flower: $0.01 -> fee 0c, net 1c
        assertEquals(0L, EffectsMoneyMath.calculateFeeCents(1L, bps))
        assertEquals(1L, EffectsMoneyMath.calculateNetCents(1L, bps))

        // Balloon: $0.05 -> (5*1000 + 5000)/10000 = 1c (half-up rounding), net 4c
        assertEquals(1L, EffectsMoneyMath.calculateFeeCents(5L, bps))
        assertEquals(4L, EffectsMoneyMath.calculateNetCents(5L, bps))

        // Curly Toy Gun & Candle: $0.10 -> fee 1c, net 9c
        assertEquals(1L, EffectsMoneyMath.calculateFeeCents(10L, bps))
        assertEquals(9L, EffectsMoneyMath.calculateNetCents(10L, bps))

        // Curly Lion: $1.02 -> fee 10c, net 92c
        assertEquals(10L, EffectsMoneyMath.calculateFeeCents(102L, bps))
        assertEquals(92L, EffectsMoneyMath.calculateNetCents(102L, bps))

        // Spotlight: $1.99 -> fee 20c, net 179c
        assertEquals(20L, EffectsMoneyMath.calculateFeeCents(199L, bps))
        assertEquals(179L, EffectsMoneyMath.calculateNetCents(199L, bps))
    }

    @Test
    fun feeMath_conservationInvariantHoldsAcrossRangeAndRates() {
        val rates = listOf(0, 250, 500, 1000, 1250, 2500, 5000)
        for (bps in rates) {
            for (gross in 1L..10_000L) {
                val fee = EffectsMoneyMath.calculateFeeCents(gross, bps)
                val net = EffectsMoneyMath.calculateNetCents(gross, bps)
                assertTrue("fee >= 0 for $gross @ $bps bps", fee >= 0L)
                assertTrue("net >= 0 for $gross @ $bps bps", net >= 0L)
                assertEquals("fee + net == gross for $gross @ $bps bps", gross, fee + net)
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun feeMath_rejectsZeroAmount() {
        EffectsMoneyMath.calculateFeeCents(0L, 1000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun feeMath_rejectsNegativeAmount() {
        EffectsMoneyMath.calculateFeeCents(-50L, 1000)
    }

    @Test(expected = IllegalArgumentException::class)
    fun feeMath_rejectsExcessiveFeeBps() {
        EffectsMoneyMath.calculateFeeCents(100L, 5001)
    }

    @Test
    fun formatAndParseUsdCents_handleEdgeCases() {
        assertEquals("$2.24", EffectsMoneyMath.formatUsdCents(224L))
        assertEquals("$0.01", EffectsMoneyMath.formatUsdCents(1L))
        assertEquals("$25.00", EffectsMoneyMath.formatUsdCents(2500L))

        assertEquals(224L, EffectsMoneyMath.parseUsdToCents("2.24"))
        assertEquals(224L, EffectsMoneyMath.parseUsdToCents("$2.24"))
        assertEquals(250L, EffectsMoneyMath.parseUsdToCents("2.5"))
        assertEquals(1000L, EffectsMoneyMath.parseUsdToCents("10"))
        assertEquals(123456L, EffectsMoneyMath.parseUsdToCents("$1,234.56"))

        assertNull(EffectsMoneyMath.parseUsdToCents(""))
        assertNull(EffectsMoneyMath.parseUsdToCents("   "))
        assertNull(EffectsMoneyMath.parseUsdToCents("-5.00"))
        assertNull(EffectsMoneyMath.parseUsdToCents("1.234"))
        assertNull(EffectsMoneyMath.parseUsdToCents("abc"))
    }

    @Test
    fun canAfford_blocksOverdraftAndNonPositiveAmounts() {
        assertTrue(EffectsMoneyMath.canAfford(availableCents = 224L, amountCents = 224L))
        assertTrue(EffectsMoneyMath.canAfford(availableCents = 500L, amountCents = 224L))
        assertFalse(EffectsMoneyMath.canAfford(availableCents = 223L, amountCents = 224L))
        assertFalse(EffectsMoneyMath.canAfford(availableCents = 0L, amountCents = 1L))
        assertFalse(EffectsMoneyMath.canAfford(availableCents = 1000L, amountCents = 0L))
        assertFalse(EffectsMoneyMath.canAfford(availableCents = 1000L, amountCents = -10L))
    }

    @Test
    fun isSelfPayment_detectsSameNonBlankUser() {
        assertTrue(EffectsMoneyMath.isSelfPayment("user-123", "user-123"))
        assertFalse(EffectsMoneyMath.isSelfPayment("user-123", "user-456"))
        assertFalse(EffectsMoneyMath.isSelfPayment("", ""))
        assertFalse(EffectsMoneyMath.isSelfPayment("   ", "   "))
    }

    @Test
    fun withinDailyLimit_enforcesDefaultTwentyFiveDollarCap() {
        val defaultCap = EffectsConfig().defaultDailyLimitCents
        assertEquals(2500L, defaultCap)
        assertTrue(EffectsMoneyMath.withinDailyLimit(spentTodayCents = 0L, amountCents = 2500L, dailyLimitCents = defaultCap))
        assertTrue(EffectsMoneyMath.withinDailyLimit(spentTodayCents = 2398L, amountCents = 102L, dailyLimitCents = defaultCap))
        assertFalse(EffectsMoneyMath.withinDailyLimit(spentTodayCents = 2399L, amountCents = 102L, dailyLimitCents = defaultCap))
        assertFalse(EffectsMoneyMath.withinDailyLimit(spentTodayCents = 2500L, amountCents = 1L, dailyLimitCents = defaultCap))
        assertFalse(EffectsMoneyMath.withinDailyLimit(spentTodayCents = -1L, amountCents = 10L, dailyLimitCents = defaultCap))
        assertFalse(EffectsMoneyMath.withinDailyLimit(spentTodayCents = 0L, amountCents = 0L, dailyLimitCents = defaultCap))
    }

    @Test
    fun isEligibleAdult_checksExactEighteenthBirthdayBoundary() {
        // Exact 18th birthday -> eligible
        assertTrue(EffectsMoneyMath.isEligibleAdult("2008-12-28", 2026, 12, 28))
        // 1 day before 18th birthday -> NOT eligible
        assertFalse(EffectsMoneyMath.isEligibleAdult("2008-12-29", 2026, 12, 28))
        // 1 month before 18th birthday -> NOT eligible
        assertFalse(EffectsMoneyMath.isEligibleAdult("2009-01-01", 2026, 12, 28))
        // Already 18 earlier in year -> eligible
        assertTrue(EffectsMoneyMath.isEligibleAdult("2008-01-01", 2026, 12, 28))
        // Invalid / missing / future dates -> NOT eligible
        assertFalse(EffectsMoneyMath.isEligibleAdult(null, 2026, 12, 28))
        assertFalse(EffectsMoneyMath.isEligibleAdult("", 2026, 12, 28))
        assertFalse(EffectsMoneyMath.isEligibleAdult("2008/12/28", 2026, 12, 28))
        assertFalse(EffectsMoneyMath.isEligibleAdult("2008-13-01", 2026, 12, 28))
        assertFalse(EffectsMoneyMath.isEligibleAdult("2030-01-01", 2026, 12, 28))
    }

    @Test
    fun newIdempotencyKey_isUniqueAndPrefixed() {
        val k1 = EffectsMoneyMath.newIdempotencyKey("wrap")
        val k2 = EffectsMoneyMath.newIdempotencyKey("wrap")
        assertTrue(k1.startsWith("wrap_"))
        assertTrue(k2.startsWith("wrap_"))
        assertNotEquals(k1, k2)
        assertTrue(k1.length > 20)

        val sanitized = EffectsMoneyMath.newIdempotencyKey("bad prefix!@#")
        assertTrue(sanitized.startsWith("badprefix_"))
    }

    @Test
    fun settings_masterSwitchAndFirstTimeConfirmationGating() {
        val defaultSettings = UserMonetizationSettings()
        assertFalse("Monetization must default to OFF", defaultSettings.isEnabled)
        assertFalse(defaultSettings.isEffectEnabled(EffectType.WRAPPED))
        assertTrue(defaultSettings.needsFirstTimeConfirmation(EffectType.WRAPPED))

        val enabledOnlyMaster = defaultSettings.copy(isEnabled = true)
        assertFalse(enabledOnlyMaster.isEffectEnabled(EffectType.WRAPPED))

        val enabledAndConfirmed = enabledOnlyMaster.copy(
            enabledEffects = setOf(EffectType.WRAPPED),
            confirmedEffects = setOf(EffectType.WRAPPED)
        )
        assertTrue(enabledAndConfirmed.isEffectEnabled(EffectType.WRAPPED))
        assertFalse(enabledAndConfirmed.needsFirstTimeConfirmation(EffectType.WRAPPED))
        assertTrue(enabledAndConfirmed.needsFirstTimeConfirmation(EffectType.CURLY))
    }

    @Test
    fun postEffectSettings_allowsOwnerToBlockIndividualEffects() {
        val openPost = PostEffectSettings(postId = "post-1")
        assertTrue(openPost.isEffectAllowed(EffectType.WRAPPED))
        assertTrue(openPost.isEffectAllowed(EffectType.BALLOONS))

        val blocked = openPost.copy(blockedEffects = setOf(EffectType.WRAPPED))
        assertFalse(blocked.isEffectAllowed(EffectType.WRAPPED))
        assertTrue(blocked.isEffectAllowed(EffectType.BALLOONS))
    }

    @Test
    fun walletFilter_returnsMatchingLedgerEntries() {
        val txTopup = tx("1", TransactionType.TOPUP, 1000L)
        val txEarned = tx("2", TransactionType.EFFECT_CREDIT, 202L)
        val txSpent = tx("3", TransactionType.EFFECT_DEBIT, 224L)
        val txWithdraw = tx("4", TransactionType.WITHDRAWAL, 500L)

        val state = EffectsUiState(transactions = listOf(txTopup, txEarned, txSpent, txWithdraw))

        assertEquals(4, state.copy(walletFilter = WalletFilter.ALL).filteredTransactions.size)
        assertEquals(listOf(txEarned), state.copy(walletFilter = WalletFilter.EARNED).filteredTransactions)
        assertEquals(listOf(txSpent), state.copy(walletFilter = WalletFilter.SPENT).filteredTransactions)
        assertEquals(listOf(txTopup), state.copy(walletFilter = WalletFilter.TOP_UPS).filteredTransactions)
        assertEquals(listOf(txWithdraw), state.copy(walletFilter = WalletFilter.WITHDRAWALS).filteredTransactions)
    }

    @Test
    fun feePercentLabel_formatsWholeAndFractionalBasisPoints() {
        assertEquals("10%", EffectsConfig(platformFeeBps = 1000).feePercentLabel)
        assertEquals("2.50%", EffectsConfig(platformFeeBps = 250).feePercentLabel)
        assertEquals("0%", EffectsConfig(platformFeeBps = 0).feePercentLabel)
    }

    @Test
    fun appVersionAndStringResource_areSynced() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val resVersion = context.getString(R.string.app_version_label)
        assertEquals("v. 24.00", AppVersion.CURRENT)
        assertEquals(AppVersion.CURRENT, resVersion)
    }

    @Test
    fun formatSupabaseDiagnostic_preservesExactStatusCodeAndMessage() {
        val msg = com.example.data.remote.FlexRemoteClient.formatSupabaseDiagnostic(
            stage = "Save post to 'posts'",
            httpCode = 400,
            rawBody = """{"code":"PGRST204","message":"Could not find the 'song' column of 'posts' in the schema cache"}"""
        )
        assertTrue(msg.contains("HTTP 400"))
        assertTrue(msg.contains("PGRST204"))
        assertTrue(msg.contains("song"))
    }

    @Test
    fun base44Config_rejectsPlaceholderAndBlankAppIds() {
        assertFalse(com.example.data.remote.ServiceConfig.isValidBase44AppId(""))
        assertFalse(com.example.data.remote.ServiceConfig.isValidBase44AppId("   "))
        assertFalse(com.example.data.remote.ServiceConfig.isValidBase44AppId("PASTE_YOUR_APP_ID_HERE"))
        assertFalse(com.example.data.remote.ServiceConfig.isValidBase44AppId("YOUR_BASE44_APP_ID"))
        assertTrue(com.example.data.remote.ServiceConfig.isValidBase44AppId("67f123abc456def789012345"))
    }

    @Test
    fun supportChatUiState_startsWithWelcomeMessageOnly() {
        val initial = com.example.ui.SupportChatUiState()
        assertEquals(1, initial.messages.size)
        assertTrue(initial.messages.first().isFromAgent)
        assertEquals(
            "Hi, I am the support assistant. I can help with lost usernames, account problems and app errors.",
            initial.messages.first().content
        )
        assertFalse(initial.isReplying)
        assertNull(initial.errorMessage)
    }

    @Test
    fun sanitizeRemoteMediaUrl_rejectsTextDataAndLocalUris() {
        val publicUrl = "https://example.supabase.co/storage/v1/object/public/media/u1/posts/photo.jpg"
        assertEquals(publicUrl, com.example.data.remote.FlexRemoteClient.sanitizeRemoteMediaUrl(publicUrl))
        assertEquals(publicUrl, com.example.data.remote.FlexRemoteClient.requirePublicMediaUrlIfPresent(publicUrl))
        assertNull(com.example.data.remote.FlexRemoteClient.requirePublicMediaUrlIfPresent(null))
        assertNull(com.example.data.remote.FlexRemoteClient.requirePublicMediaUrlIfPresent("   "))

        assertNull(com.example.data.remote.FlexRemoteClient.sanitizeRemoteMediaUrl("data:image/jpeg;base64,/9j/4AAQ"))
        assertNull(com.example.data.remote.FlexRemoteClient.sanitizeRemoteMediaUrl("content://media/picker/123"))
        assertNull(com.example.data.remote.FlexRemoteClient.sanitizeRemoteMediaUrl("file:///storage/emulated/0/photo.jpg"))
        assertNull(com.example.data.remote.FlexRemoteClient.sanitizeRemoteMediaUrl("raw base64 text or caption"))
        assertNull(com.example.data.remote.FlexRemoteClient.sanitizeRemoteMediaUrl("https://example.com/has space.jpg"))

        val rejected = runCatching {
            com.example.data.remote.FlexRemoteClient.requirePublicMediaUrlIfPresent("data:image/png;base64,iVBORw0KGgo=")
        }
        assertTrue(rejected.isFailure)
    }

    @Test
    fun flexUiState_newAccountDefaultsToZeroFollowsAndEmptyCollections() {
        val freshState = com.example.data.model.FlexUiState()
        assertEquals(0, freshState.followingUserIds.size)
        assertEquals(0, freshState.followerUserIds.size)
        assertTrue(freshState.posts.isEmpty())
        assertTrue(freshState.stories.isEmpty())
        assertTrue(freshState.likedPostIds.isEmpty())
    }

    @Test
    fun isVideoUrl_detectsStorageVideosPathAndExtensions() {
        assertTrue(com.example.data.remote.FlexRemoteClient.isVideoUrl("https://example.supabase.co/storage/v1/object/public/media/user1/videos/clip_123"))
        assertTrue(com.example.data.remote.FlexRemoteClient.isVideoUrl("https://example.supabase.co/storage/v1/object/public/media/u/clip.mp4?token=abc"))
        assertTrue(com.example.data.remote.FlexRemoteClient.isVideoUrl("https://example.com/reel.MOV"))
        assertFalse(com.example.data.remote.FlexRemoteClient.isVideoUrl("https://example.supabase.co/storage/v1/object/public/media/user1/images/photo.jpg"))
        assertFalse(com.example.data.remote.FlexRemoteClient.isVideoUrl(null))
        assertFalse(com.example.data.remote.FlexRemoteClient.isVideoUrl("   "))
    }

    @Test
    fun likesCountFor_addsExactlyOneWhenLikedAndPreservesBaseCount() {
        val post = com.example.data.model.FlexPost(
            id = "p-1",
            authorId = "u-1",
            authorName = "Tester",
            authorHandle = "tester",
            content = "Hello",
            timestampLabel = "Now",
            createdAtMillis = 1000L,
            baseLikesCount = 4,
            song = "Midnight Echo"
        )
        val unlikedState = com.example.data.model.FlexUiState(posts = listOf(post))
        assertEquals(4, unlikedState.likesCountFor(post))

        val likedState = unlikedState.copy(likedPostIds = setOf("p-1"))
        assertEquals(5, likedState.likesCountFor(post))
    }

    @Test
    fun generateUsernameSuggestions_skipsTakenHandlesAndCapsCount() {
        val taken = setOf("alex", "alex_flex", "the_alex")
        val suggestions = com.example.data.model.generateUsernameSuggestions("@Alex", taken, maxSuggestions = 4)
        assertEquals(4, suggestions.size)
        assertFalse("alex" in suggestions)
        assertFalse("alex_flex" in suggestions)
        assertFalse("the_alex" in suggestions)
        assertTrue(suggestions.all { it.matches(Regex("^[a-z0-9_]+$")) })
    }

    @Test
    fun appPreferences_defaultsToLightMode() {
        assertEquals(
            com.example.data.model.AppearanceMode.LIGHT,
            com.example.data.model.AppPreferences().appearanceMode
        )
    }

    private fun tx(id: String, type: TransactionType, grossCents: Long) = WalletTransaction(
        id = id,
        idempotencyKey = "key_$id",
        type = type,
        status = TransactionStatus.COMPLETED,
        provider = PaymentProvider.WALLET,
        effectType = if (type == TransactionType.EFFECT_CREDIT || type == TransactionType.EFFECT_DEBIT) EffectType.WRAPPED else null,
        grossCents = grossCents,
        feeCents = 0L,
        netCents = grossCents,
        balanceAfterCents = grossCents,
        createdAtLabel = "Just now"
    )
}
