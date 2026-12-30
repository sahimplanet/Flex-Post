package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.EffectsUiState
import com.example.data.model.PaymentProvider
import com.example.data.model.WalletFilter
import com.example.data.model.WalletTransaction
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    effectsState: EffectsUiState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSetFilter: (WalletFilter) -> Unit,
    onTopUp: (PaymentProvider, String, String?) -> Unit,
    onWithdraw: (PaymentProvider, String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTopUpSheet by remember { mutableStateOf(false) }
    var showWithdrawSheet by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Flex Wallet",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = SpaceGroteskFamily)
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("wallet_back_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back)
                    )
                }
            },
            actions = {
                IconButton(onClick = onRefresh, modifier = Modifier.testTag("wallet_refresh_button")) {
                    Icon(imageVector = Icons.Outlined.Refresh, contentDescription = "Refresh wallet")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            effectsState.errorMessage?.let { msg ->
                item(key = "wallet_err") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth().testTag("wallet_error_banner")
                    ) {
                        Text(msg, color = FlexThemeTokens.colors.dangerCrimson, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
            }
            effectsState.statusMessage?.let { msg ->
                item(key = "wallet_status") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().testTag("wallet_status_banner")
                    ) {
                        Text(msg, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            // Hero Balance Card
            item(key = "wallet_hero") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.78f)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column {
                                Text(
                                    text = "AVAILABLE BALANCE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                                )
                                Text(
                                    text = EffectsMoneyMath.formatUsdCents(effectsState.wallet.availableCents),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = SpaceGroteskFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.testTag("wallet_available_balance")
                                )
                                Text(
                                    text = "Pending: ${EffectsMoneyMath.formatUsdCents(effectsState.wallet.pendingCents)} · Fee: ${effectsState.config.feePercentLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = { showTopUpSheet = true },
                                    modifier = Modifier.weight(1f).testTag("wallet_topup_button"),
                                    shape = RoundedCornerShape(50),
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.surface,
                                        contentColor = MaterialTheme.colorScheme.primary
                                    )
                                ) {
                                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Top up")
                                }
                                OutlinedButton(
                                    onClick = { showWithdrawSheet = true },
                                    modifier = Modifier.weight(1f).testTag("wallet_withdraw_button"),
                                    shape = RoundedCornerShape(50),
                                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)),
                                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Withdraw")
                                }
                            }
                        }
                    }
                }
            }

            // Lifetime Stats Row
            item(key = "wallet_stats") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    WalletStatCard(
                        label = "Lifetime earned",
                        value = EffectsMoneyMath.formatUsdCents(effectsState.wallet.lifetimeEarnedCents),
                        modifier = Modifier.weight(1f)
                    )
                    WalletStatCard(
                        label = "Lifetime spent",
                        value = EffectsMoneyMath.formatUsdCents(effectsState.wallet.lifetimeSpentCents),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Filter chips
            item(key = "wallet_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    WalletFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = effectsState.walletFilter == filter,
                            onClick = { onSetFilter(filter) },
                            label = { Text(filter.label) },
                            modifier = Modifier.testTag("wallet_filter_${filter.name.lowercase()}")
                        )
                    }
                }
            }

            // Transaction History
            val list = effectsState.filteredTransactions
            if (list.isEmpty()) {
                item(key = "wallet_empty") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(28.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalanceWallet,
                                contentDescription = null,
                                tint = FlexThemeTokens.colors.mutedText,
                                modifier = Modifier.size(34.dp)
                            )
                            Text("No transactions yet", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Top up via Card or Mobile Money to send Effects, or earn when viewers interact with your posts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                }
            } else {
                items(list, key = { it.id }) { tx ->
                    WalletTransactionRow(tx = tx)
                }
            }
        }
    }

    if (showTopUpSheet) {
        WalletAmountSheet(
            title = "Top up wallet",
            ctaLabel = "Continue to payment",
            feeLabel = "Platform fee on Effects: ${effectsState.config.feePercentLabel} (shown before every Effect)",
            minCents = effectsState.config.minTopupCents,
            isSubmitting = effectsState.isSubmittingPayment,
            isWithdraw = false,
            onDismiss = { showTopUpSheet = false },
            onSubmit = { provider, amount, dest ->
                onTopUp(provider, amount, dest)
                showTopUpSheet = false
            }
        )
    }

    if (showWithdrawSheet) {
        WalletAmountSheet(
            title = "Withdraw funds",
            ctaLabel = "Request withdrawal",
            feeLabel = "Available: ${EffectsMoneyMath.formatUsdCents(effectsState.wallet.availableCents)}",
            minCents = effectsState.config.minWithdrawalCents,
            isSubmitting = effectsState.isSubmittingPayment,
            isWithdraw = true,
            onDismiss = { showWithdrawSheet = false },
            onSubmit = { provider, amount, dest ->
                onWithdraw(provider, amount, dest.orEmpty())
                showWithdrawSheet = false
            }
        )
    }
}

@Composable
private fun WalletStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = FlexThemeTokens.colors.mutedText)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = SpaceGroteskFamily,
                    fontWeight = FontWeight.Bold
                )
            )
        }
    }
}

@Composable
private fun WalletTransactionRow(tx: WalletTransaction) {
    val isCredit = tx.type.isCredit
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(
                        (if (isCredit) FlexThemeTokens.colors.repostEmerald else FlexThemeTokens.colors.mutedText)
                            .copy(alpha = 0.14f)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isCredit) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                    contentDescription = null,
                    tint = if (isCredit) FlexThemeTokens.colors.repostEmerald else FlexThemeTokens.colors.mutedText,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(tx.effectType?.title ?: tx.type.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "${tx.provider.label} · ${tx.status.label} · ${tx.createdAtLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${if (isCredit) "+" else "-"}${EffectsMoneyMath.formatUsdCents(if (isCredit) tx.netCents else tx.grossCents)}",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = SpaceGroteskFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isCredit) FlexThemeTokens.colors.repostEmerald else MaterialTheme.colorScheme.onSurface
                )
                if (tx.feeCents > 0) {
                    Text(
                        text = "fee ${EffectsMoneyMath.formatUsdCents(tx.feeCents)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FlexThemeTokens.colors.mutedText
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WalletAmountSheet(
    title: String,
    ctaLabel: String,
    feeLabel: String,
    minCents: Long,
    isSubmitting: Boolean,
    isWithdraw: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (PaymentProvider, String, String?) -> Unit
) {
    var provider by remember { mutableStateOf(PaymentProvider.STRIPE) }
    var amountText by remember { mutableStateOf(if (isWithdraw) "10.00" else "5.00") }
    var destination by remember { mutableStateOf("") }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SpaceGroteskFamily)
            )
            Text(feeLabel, style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)

            PaymentProvider.externalProviders.forEach { option ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { provider = option }
                        .padding(vertical = 8.dp, horizontal = 4.dp)
                        .testTag("wallet_provider_${option.dbKey}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = provider == option, onClick = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(option.label, style = MaterialTheme.typography.titleSmall)
                        Text(option.methodHint, style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount (USD, min ${EffectsMoneyMath.formatUsdCents(minCents)})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("wallet_amount_input")
            )

            if (isWithdraw || provider == PaymentProvider.MPESA) {
                OutlinedTextField(
                    value = destination,
                    onValueChange = { destination = it },
                    label = {
                        Text(if (provider == PaymentProvider.MPESA) "M-Pesa phone (+254...)" else "Payout destination")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("wallet_destination_input")
                )
            }

            Button(
                onClick = { onSubmit(provider, amountText, destination.ifBlank { null }) },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(50),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("wallet_sheet_submit")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(ctaLabel)
                }
            }
        }
    }
}
