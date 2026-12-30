package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.PendingEffectConfirmation
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EffectPaymentConfirmSheet(
    confirmation: PendingEffectConfirmation,
    platformFeeBps: Int,
    onDismiss: () -> Unit,
    onConfirm: (dontAskAgain: Boolean) -> Unit
) {
    val feeCents = EffectsMoneyMath.calculateFeeCents(confirmation.grossCents, platformFeeBps)
    val netCents = confirmation.grossCents - feeCents
    val feePercent = "${platformFeeBps / 100}%"
    var dontAskAgain by remember { mutableStateOf(false) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Confirm ${confirmation.effectType.title}",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SpaceGroteskFamily)
            )
            Text(
                text = "Review the exact price and fee before paying for this effect.",
                style = MaterialTheme.typography.bodySmall,
                color = FlexThemeTokens.colors.mutedText
            )

            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SummaryRow("Total charged", EffectsMoneyMath.formatUsdCents(confirmation.grossCents), bold = true)
                    SummaryRow("Platform fee ($feePercent)", EffectsMoneyMath.formatUsdCents(feeCents))
                    SummaryRow("Recipient (@${confirmation.recipientHandle})", EffectsMoneyMath.formatUsdCents(netCents))
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { dontAskAgain = !dontAskAgain }
                    .testTag("confirm_effect_dont_ask_row"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = dontAskAgain, onCheckedChange = { dontAskAgain = it })
                Text(
                    text = "Don't ask again for ${confirmation.effectType.title}",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("confirm_effect_cancel")
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onConfirm(dontAskAgain) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("confirm_effect_pay")
                ) {
                    Text("Confirm ${EffectsMoneyMath.formatUsdCents(confirmation.grossCents)}")
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall)
        Text(
            text = value,
            style = (if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall).copy(
                fontFamily = SpaceGroteskFamily,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium
            )
        )
    }
}
