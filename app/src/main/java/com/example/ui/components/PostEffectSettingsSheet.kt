package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.EffectType
import com.example.data.model.PostEffectSettings
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostEffectSettingsSheet(
    overrides: PostEffectSettings,
    onDismiss: () -> Unit,
    onToggleBlocked: (EffectType, Boolean) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Effects on this post",
                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = SpaceGroteskFamily)
            )
            Text(
                text = "Block any effect you don't want on this post.",
                style = MaterialTheme.typography.bodySmall,
                color = FlexThemeTokens.colors.mutedText
            )

            EffectType.entries.forEach { effect ->
                val allowed = overrides.isEffectAllowed(effect)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleBlocked(effect, allowed) }
                        .padding(vertical = 8.dp)
                        .testTag("post_effect_allow_${effect.dbKey}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(effect.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (allowed) "Allowed on this post" else "Blocked on this post",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                    }
                    Switch(
                        checked = allowed,
                        onCheckedChange = { allow -> onToggleBlocked(effect, !allow) }
                    )
                }
            }
        }
    }
}
