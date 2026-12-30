package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.EffectsUiState
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminEffectsScreen(
    effectsState: EffectsUiState,
    onBack: () -> Unit,
    onSaveConfig: (feePercent: String, dailyLimitDollars: String) -> Unit,
    onIssueRefund: (txId: String) -> Unit,
    modifier: Modifier = Modifier
) {
    var feeInput by remember(effectsState.config.platformFeeBps) {
        mutableStateOf((effectsState.config.platformFeeBps / 100.0).toString())
    }
    var dailyLimitInput by remember(effectsState.config.defaultDailyLimitCents) {
        mutableStateOf((effectsState.config.defaultDailyLimitCents / 100.0).toString())
    }

    Column(modifier = modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    text = "Effects Admin",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = SpaceGroteskFamily)
                )
            },
            navigationIcon = {
                IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!effectsState.settings.isAdmin) {
                item(key = "admin_denied") {
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Admin access is required to manage platform fees, fraud alerts, and refunds.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = FlexThemeTokens.colors.dangerCrimson,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
                return@LazyColumn
            }

            item(key = "admin_config") {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Platform Fee & Limits", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                        OutlinedTextField(
                            value = feeInput,
                            onValueChange = { feeInput = it },
                            label = { Text("Platform fee (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_fee_input")
                        )
                        OutlinedTextField(
                            value = dailyLimitInput,
                            onValueChange = { dailyLimitInput = it },
                            label = { Text("Default daily Curly cap (USD)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("admin_limit_input")
                        )
                        Button(
                            onClick = { onSaveConfig(feeInput, dailyLimitInput) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.fillMaxWidth().testTag("admin_save_config_button")
                        ) {
                            Text("Save configuration")
                        }
                    }
                }
            }

            item(key = "admin_fraud_header") {
                Text("Fraud & Self-Payment Alerts (${effectsState.fraudAlerts.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (effectsState.fraudAlerts.isEmpty()) {
                item(key = "admin_fraud_empty") {
                    Text("No flagged events.", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                }
            } else {
                items(effectsState.fraudAlerts, key = { it.id }) { alert ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${alert.ruleCode} · ${alert.severity.uppercase()}", style = MaterialTheme.typography.labelLarge, color = FlexThemeTokens.colors.warningAmber)
                            Text("User: ${alert.userId.take(10)}… · ${alert.createdAtLabel}", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                        }
                    }
                }
            }

            item(key = "admin_reports_header") {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Effect Reports (${effectsState.effectReports.size})", style = MaterialTheme.typography.titleSmall)
            }
            if (effectsState.effectReports.isEmpty()) {
                item(key = "admin_reports_empty") {
                    Text("No open effect reports.", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                }
            } else {
                items(effectsState.effectReports, key = { it.id }) { report ->
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("${report.effectType} · ${report.status}", style = MaterialTheme.typography.labelLarge)
                            Text(report.reason, style = MaterialTheme.typography.bodySmall)
                            if (report.details.isNotBlank()) {
                                Text(report.details, style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                            }
                        }
                    }
                }
            }

            item(key = "admin_withdrawals_header") {
                Spacer(modifier = Modifier.height(6.dp))
                Text("Pending Withdrawals (${effectsState.pendingWithdrawals.size})", style = MaterialTheme.typography.titleSmall)
            }
            items(effectsState.pendingWithdrawals, key = { it.id }) { w ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(EffectsMoneyMath.formatUsdCents(w.amountCents), style = MaterialTheme.typography.titleSmall)
                            Text("${w.provider.label} · ${w.destinationMasked} · ${w.status}", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                        }
                        OutlinedButton(onClick = { onIssueRefund(w.id) }) {
                            Text("Refund")
                        }
                    }
                }
            }
        }
    }
}
