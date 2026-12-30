package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Workspaces
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EffectType
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.EffectsUiState
import com.example.data.model.UserProfile
import com.example.ui.components.HairlineDivider
import com.example.ui.theme.EffectAmberGlow
import com.example.ui.theme.EffectCoral
import com.example.ui.theme.EffectKraftPaper
import com.example.ui.theme.EffectMint
import com.example.ui.theme.EffectPromotedSlate
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EarnSettingsScreen(
    user: UserProfile?,
    effectsState: EffectsUiState,
    onBack: () -> Unit,
    onOpenWallet: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenVerifyPhone: () -> Unit,
    onUpdateEligibilityDraft: (String, Boolean) -> Unit,
    onToggleMaster: (Boolean, Boolean, String?, Boolean) -> Unit,
    onToggleEffect: (EffectType, Boolean) -> Unit,
    onSetDailyLimitCents: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = effectsState.settings
    var birthDateDraft by remember(settings.birthDateIso) { mutableStateOf(settings.birthDateIso.orEmpty()) }
    var termsDraft by remember(settings.termsAccepted) { mutableStateOf(settings.termsAccepted) }
    val isVerified = user?.isVerified == true || user?.phoneVerified == true
    val isAdult = EffectsMoneyMath.isEligibleAdultToday(birthDateDraft)
    val isEligible = isVerified && isAdult && termsDraft

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Earn & Effects",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = SpaceGroteskFamily)
                )
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("earn_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Feedback banners
            effectsState.errorMessage?.let { msg ->
                item(key = "earn_error") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("earn_error_banner")
                    ) {
                        Text(
                            text = msg,
                            color = FlexThemeTokens.colors.dangerCrimson,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
            effectsState.statusMessage?.let { msg ->
                item(key = "earn_status") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("earn_status_banner")
                    ) {
                        Text(
                            text = msg,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }

            // Wallet Summary Card
            item(key = "earn_wallet_card") {
                Surface(
                    onClick = onOpenWallet,
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth().testTag("earn_open_wallet_card")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Flex Wallet",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = EffectsMoneyMath.formatUsdCents(effectsState.wallet.availableCents),
                                style = MaterialTheme.typography.headlineSmall.copy(
                                    fontFamily = SpaceGroteskFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Platform fee: ${effectsState.config.feePercentLabel} · Top up or withdraw",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Eligibility Gate (18+, Verified, Terms)
            item(key = "earn_eligibility") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Eligibility",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        EligibilityCheckRow(
                            label = "Verified account",
                            satisfied = isVerified,
                            actionLabel = if (!isVerified) "Verify" else null,
                            onAction = onOpenVerifyPhone
                        )
                        EligibilityCheckRow(
                            label = "Age 18 or older",
                            satisfied = isAdult
                        )
                        OutlinedTextField(
                            value = birthDateDraft,
                            onValueChange = {
                                birthDateDraft = it.take(10)
                                onUpdateEligibilityDraft(birthDateDraft, termsDraft)
                            },
                            label = { Text("Birth date (YYYY-MM-DD)") },
                            placeholder = { Text("2000-01-15") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("earn_birthdate_input")
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    termsDraft = !termsDraft
                                    onUpdateEligibilityDraft(birthDateDraft, termsDraft)
                                }
                                .padding(vertical = 4.dp)
                                .testTag("earn_terms_row"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = termsDraft,
                                onCheckedChange = {
                                    termsDraft = it
                                    onUpdateEligibilityDraft(birthDateDraft, termsDraft)
                                }
                            )
                            Text(
                                text = "I agree to the Effects Monetization Terms & ${effectsState.config.feePercentLabel} platform fee.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Master Monetization Toggle
            item(key = "earn_master_toggle") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onToggleMaster(!settings.isEnabled, isVerified, birthDateDraft, termsDraft)
                            }
                            .padding(16.dp)
                            .testTag("earn_master_switch_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Enable monetization effects",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = if (isEligible) {
                                    "Off by default. Turn on to accept paid effects on your posts."
                                } else {
                                    "Complete verification, 18+ age check, and terms above first."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = settings.isEnabled,
                            onCheckedChange = { checked ->
                                onToggleMaster(checked, isVerified, birthDateDraft, termsDraft)
                            },
                            modifier = Modifier.testTag("earn_master_switch")
                        )
                    }
                }
            }

            // Per-Effect Switches
            item(key = "earn_per_effect") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(
                            text = "Individual Effects",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                        )
                        EffectType.entries.forEachIndexed { idx, effect ->
                            if (idx > 0) HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val checked = settings.isEffectEnabled(effect)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = settings.isEnabled) {
                                        onToggleEffect(effect, !checked)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .testTag("earn_effect_toggle_${effect.dbKey}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(effectAccentColor(effect).copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = effectIcon(effect),
                                        contentDescription = null,
                                        tint = effectAccentColor(effect),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(effect.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = EffectsMoneyMath.formatUsdCents(effectsState.config.priceFor(effect)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Text(
                                        text = effect.subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FlexThemeTokens.colors.mutedText
                                    )
                                }
                                Switch(
                                    checked = checked,
                                    enabled = settings.isEnabled,
                                    onCheckedChange = { onToggleEffect(effect, it) }
                                )
                            }
                        }
                    }
                }
            }

            // Daily Spending Limit (Curly Items default $25.00/day)
            item(key = "earn_daily_limit") {
                val options = listOf(500L, 1000L, 2500L, 5000L, 10000L)
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Daily Curly spending limit",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Current cap: ${EffectsMoneyMath.formatUsdCents(settings.dailySpendLimitCents)} per day",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            options.forEach { cents ->
                                FilterChip(
                                    selected = settings.dailySpendLimitCents == cents,
                                    onClick = { onSetDailyLimitCents(cents) },
                                    label = { Text("$${cents / 100}") },
                                    modifier = Modifier.testTag("earn_limit_$cents")
                                )
                            }
                        }
                    }
                }
            }

            // Admin Dashboard Entry (role-gated)
            if (settings.isAdmin) {
                item(key = "earn_admin_entry") {
                    Surface(
                        onClick = onOpenAdmin,
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth().testTag("earn_open_admin_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Effects Admin Dashboard", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Fees, fraud alerts, reports, and refunds",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FlexThemeTokens.colors.mutedText
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
                                contentDescription = null,
                                tint = FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }

            item(key = "earn_bottom_spacer") {
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
    }
}

@Composable
private fun EligibilityCheckRow(
    label: String,
    satisfied: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (satisfied) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
            contentDescription = null,
            tint = if (satisfied) FlexThemeTokens.colors.repostEmerald else FlexThemeTokens.colors.warningAmber,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f)
        )
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

internal fun effectIcon(type: EffectType): ImageVector = when (type) {
    EffectType.WRAPPED -> Icons.Outlined.Workspaces
    EffectType.CURLY -> Icons.Outlined.CardGiftcard
    EffectType.BALLOONS -> Icons.Outlined.Celebration
    EffectType.GIFT_GOAL -> Icons.Outlined.Savings
    EffectType.CANDLES -> Icons.Outlined.Cake
    EffectType.SPOTLIGHT -> Icons.Outlined.LocalFireDepartment
}

internal fun effectAccentColor(type: EffectType): Color = when (type) {
    EffectType.WRAPPED -> EffectKraftPaper
    EffectType.CURLY -> EffectCoral
    EffectType.BALLOONS -> EffectMint
    EffectType.GIFT_GOAL -> EffectAmberGlow
    EffectType.CANDLES -> EffectAmberGlow
    EffectType.SPOTLIGHT -> EffectPromotedSlate
}
