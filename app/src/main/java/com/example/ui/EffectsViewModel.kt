package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.EffectType
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.EffectsUiState
import com.example.data.model.PaymentProvider
import com.example.data.model.PendingEffectConfirmation
import com.example.data.model.PostEffectSettings
import com.example.data.model.UserMonetizationSettings
import com.example.data.model.WalletFilter
import com.example.data.preferences.EffectsLocalStore
import com.example.data.remote.EffectsRemoteClient
import com.example.data.remote.ServiceConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class EffectsViewModel(application: Application) : AndroidViewModel(application) {
    private val localStore = EffectsLocalStore(application)
    private val remote = EffectsRemoteClient()

    private val _uiState = MutableStateFlow(EffectsUiState())
    val uiState: StateFlow<EffectsUiState> = _uiState.asStateFlow()

    private var boundUserId: String? = null

    fun bindUser(userId: String?) {
        if (userId == boundUserId) return
        boundUserId = userId
        if (userId.isNullOrBlank()) {
            _uiState.value = EffectsUiState()
            return
        }
        viewModelScope.launch {
            val savedSettings = localStore.loadSettings(userId)
            val savedOverrides = localStore.loadPostOverrides(userId)
            _uiState.update {
                it.copy(
                    settings = savedSettings,
                    postOverrides = savedOverrides,
                    errorMessage = null,
                    statusMessage = null
                )
            }
            refresh()
        }
    }

    fun refresh() {
        val uid = boundUserId ?: return
        if (!ServiceConfig.isSupabaseConfigured) return
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            remote.fetchSnapshot(uid).fold(
                onSuccess = { snap ->
                    val mergedSettings = snap.settings.copy(
                        confirmedEffects = snap.settings.confirmedEffects + _uiState.value.settings.confirmedEffects
                    )
                    _uiState.update {
                        it.copy(
                            config = snap.config,
                            settings = mergedSettings,
                            wallet = snap.wallet,
                            transactions = snap.transactions,
                            fraudAlerts = snap.fraudAlerts,
                            effectReports = snap.reports,
                            pendingWithdrawals = snap.pendingWithdrawals,
                            isLoading = false
                        )
                    }
                    localStore.saveSettings(uid, mergedSettings)
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Could not load wallet details."
                        )
                    }
                }
            )
        }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun setWalletFilter(filter: WalletFilter) {
        _uiState.update { it.copy(walletFilter = filter) }
    }

    fun updateEligibilityDraft(birthDateIso: String, termsAccepted: Boolean) {
        val uid = boundUserId ?: return
        val updated = _uiState.value.settings.copy(
            birthDateIso = birthDateIso.trim().ifBlank { null },
            termsAccepted = termsAccepted
        )
        _uiState.update { it.copy(settings = updated, errorMessage = null) }
        viewModelScope.launch { localStore.saveSettings(uid, updated) }
    }

    fun setMasterMonetizationEnabled(
        enabled: Boolean,
        isUserVerified: Boolean,
        birthDateIso: String?,
        termsAccepted: Boolean
    ) {
        val uid = boundUserId ?: run {
            _uiState.update { it.copy(errorMessage = "Please sign in to manage Earn settings.") }
            return
        }
        if (enabled) {
            if (!isUserVerified) {
                _uiState.update { it.copy(errorMessage = "Verify your account before turning on monetization effects.") }
                return
            }
            if (!EffectsMoneyMath.isEligibleAdultToday(birthDateIso)) {
                _uiState.update { it.copy(errorMessage = "Enter a valid birth date confirming you are 18 or older (YYYY-MM-DD).") }
                return
            }
            if (!termsAccepted) {
                _uiState.update { it.copy(errorMessage = "Accept the Effects Monetization Terms to enable earning.") }
                return
            }
        }
        val next = _uiState.value.settings.copy(
            isEnabled = enabled,
            birthDateIso = birthDateIso?.trim()?.ifBlank { null } ?: _uiState.value.settings.birthDateIso,
            termsAccepted = termsAccepted || _uiState.value.settings.termsAccepted
        )
        _uiState.update { it.copy(settings = next, errorMessage = null) }
        viewModelScope.launch {
            localStore.saveSettings(uid, next)
            if (ServiceConfig.isSupabaseConfigured) {
                val remoteResult = if (enabled && !next.birthDateIso.isNullOrBlank()) {
                    remote.enableMonetization(next.birthDateIso, EffectsMoneyMath.CURRENT_TERMS_VERSION)
                } else {
                    remote.updateSettings(next)
                }
                remoteResult.fold(
                    onSuccess = {
                        _uiState.update {
                            it.copy(statusMessage = if (enabled) "Monetization effects enabled." else "Monetization effects turned off.")
                        }
                    },
                    onFailure = { err ->
                        _uiState.update { it.copy(errorMessage = err.message ?: "Could not save Earn settings.") }
                    }
                )
            } else {
                _uiState.update {
                    it.copy(statusMessage = if (enabled) "Saved locally. Connect live backend to process payments." else "Monetization effects turned off.")
                }
            }
        }
    }

    fun toggleEffect(type: EffectType, enabled: Boolean) {
        val uid = boundUserId ?: return
        val current = _uiState.value.settings
        if (enabled && !current.isEnabled) {
            _uiState.update { it.copy(errorMessage = "Turn on \"Enable monetization effects\" first.") }
            return
        }
        val nextEffects = if (enabled) current.enabledEffects + type else current.enabledEffects - type
        val next = current.copy(enabledEffects = nextEffects)
        _uiState.update { it.copy(settings = next, errorMessage = null) }
        viewModelScope.launch {
            localStore.saveSettings(uid, next)
            if (ServiceConfig.isSupabaseConfigured) remote.updateSettings(next)
        }
    }

    fun setDailySpendLimitCents(limitCents: Long) {
        val uid = boundUserId ?: return
        val safe = limitCents.coerceIn(100L, 100_000L)
        val next = _uiState.value.settings.copy(dailySpendLimitCents = safe)
        _uiState.update {
            it.copy(
                settings = next,
                statusMessage = "Daily Curly spending limit set to ${EffectsMoneyMath.formatUsdCents(safe)}."
            )
        }
        viewModelScope.launch {
            localStore.saveSettings(uid, next)
            if (ServiceConfig.isSupabaseConfigured) remote.updateSettings(next)
        }
    }

    fun togglePostEffectBlocked(postId: String, type: EffectType, blocked: Boolean) {
        val uid = boundUserId ?: return
        val current = _uiState.value.overridesFor(postId)
        val nextBlocked = if (blocked) current.blockedEffects + type else current.blockedEffects - type
        val updated = current.copy(blockedEffects = nextBlocked)
        val map = _uiState.value.postOverrides + (postId to updated)
        _uiState.update { it.copy(postOverrides = map) }
        viewModelScope.launch {
            localStore.savePostOverrides(uid, map)
            if (ServiceConfig.isSupabaseConfigured) remote.updatePostEffects(updated)
        }
    }

    fun requestFirstTimeConfirmation(effectType: EffectType, grossCents: Long, recipientHandle: String, postId: String) {
        _uiState.update {
            it.copy(
                pendingConfirmation = PendingEffectConfirmation(
                    effectType = effectType,
                    grossCents = grossCents,
                    recipientHandle = recipientHandle,
                    postId = postId
                )
            )
        }
    }

    fun dismissConfirmation() {
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    fun confirmFirstTimeEffectPayment(effectType: EffectType, dontAskAgain: Boolean) {
        val uid = boundUserId ?: return
        val current = _uiState.value.settings
        val updated = if (dontAskAgain) {
            current.copy(confirmedEffects = current.confirmedEffects + effectType)
        } else current
        _uiState.update {
            it.copy(
                settings = updated,
                pendingConfirmation = null,
                statusMessage = "${effectType.title} confirmed."
            )
        }
        viewModelScope.launch {
            localStore.saveSettings(uid, updated)
            if (ServiceConfig.isSupabaseConfigured && dontAskAgain) {
                remote.updateSettings(updated)
            }
        }
    }

    fun initiateTopUp(provider: PaymentProvider, amountInput: String, phone: String?) {
        val cents = EffectsMoneyMath.parseUsdToCents(amountInput)
        val cfg = _uiState.value.config
        if (cents == null || cents < cfg.minTopupCents || cents > cfg.maxTopupCents) {
            _uiState.update {
                it.copy(
                    errorMessage = "Enter a top-up amount between ${EffectsMoneyMath.formatUsdCents(cfg.minTopupCents)} and ${EffectsMoneyMath.formatUsdCents(cfg.maxTopupCents)}."
                )
            }
            return
        }
        if (provider == PaymentProvider.MPESA && phone.orEmpty().filter { it.isDigit() }.length < 9) {
            _uiState.update { it.copy(errorMessage = "Enter a valid M-Pesa phone number with country code.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingPayment = true, errorMessage = null, statusMessage = null) }
            remote.initiateTopUp(provider, cents, phone).fold(
                onSuccess = { msg ->
                    _uiState.update { it.copy(isSubmittingPayment = false, statusMessage = msg) }
                    refresh()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmittingPayment = false,
                            errorMessage = err.message ?: "Could not start wallet top-up."
                        )
                    }
                }
            )
        }
    }

    fun requestWithdrawal(provider: PaymentProvider, amountInput: String, destination: String) {
        val cents = EffectsMoneyMath.parseUsdToCents(amountInput)
        val cfg = _uiState.value.config
        val avail = _uiState.value.wallet.availableCents
        if (cents == null || cents < cfg.minWithdrawalCents) {
            _uiState.update {
                it.copy(errorMessage = "Minimum withdrawal is ${EffectsMoneyMath.formatUsdCents(cfg.minWithdrawalCents)}.")
            }
            return
        }
        if (!EffectsMoneyMath.canAfford(avail, cents)) {
            _uiState.update { it.copy(errorMessage = "Insufficient available balance (${EffectsMoneyMath.formatUsdCents(avail)}).") }
            return
        }
        if (destination.trim().length < 4) {
            _uiState.update { it.copy(errorMessage = "Enter a valid payout destination (phone, account, or email).") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingPayment = true, errorMessage = null, statusMessage = null) }
            remote.requestWithdrawal(provider, cents, destination).fold(
                onSuccess = { msg ->
                    _uiState.update { it.copy(isSubmittingPayment = false, statusMessage = msg) }
                    refresh()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isSubmittingPayment = false,
                            errorMessage = err.message ?: "Could not submit withdrawal request."
                        )
                    }
                }
            )
        }
    }

    fun adminSaveConfig(feePercentInput: String, dailyLimitInput: String) {
        val feePct = feePercentInput.trim().toDoubleOrNull()
        val feeBps = feePct?.let { Math.round(it * 100.0).toInt() }
        val limitCents = EffectsMoneyMath.parseUsdToCents(dailyLimitInput)
        if (feeBps == null || feeBps !in 0..5000) {
            _uiState.update { it.copy(errorMessage = "Platform fee must be between 0% and 50%.") }
            return
        }
        if (limitCents == null || limitCents !in 100L..100_000L) {
            _uiState.update { it.copy(errorMessage = "Daily limit must be between $1.00 and $1,000.00.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            remote.adminUpdateConfig(feeBps, limitCents).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            config = it.config.copy(platformFeeBps = feeBps, defaultDailyLimitCents = limitCents),
                            statusMessage = "Platform fee and limit updated."
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Could not update platform configuration."
                        )
                    }
                }
            )
        }
    }

    fun adminIssueRefund(txId: String, reason: String = "Manual admin refund") {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, statusMessage = null) }
            remote.adminRefund(txId, reason).fold(
                onSuccess = {
                    _uiState.update { it.copy(isLoading = false, statusMessage = "Refund issued atomically.") }
                    refresh()
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = err.message ?: "Could not issue refund."
                        )
                    }
                }
            )
        }
    }
}
