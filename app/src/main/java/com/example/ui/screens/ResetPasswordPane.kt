package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AuthPromptState
import com.example.ui.theme.AnybodyFontFamily
import com.example.ui.theme.FlexLoginCobalt
import com.example.ui.theme.FlexLoginInk
import com.example.ui.theme.FlexLoginLime
import com.example.ui.theme.FlexLoginMuted

@Composable
internal fun ResetPasswordPane(
    authPrompt: AuthPromptState,
    newPassword: String,
    confirmPassword: String,
    onNewPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onUpdatePassword: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showPasswords by remember { mutableStateOf(false) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = FlexLoginCobalt.copy(alpha = 0.08f),
            border = BorderStroke(1.5.dp, FlexLoginCobalt.copy(alpha = 0.22f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(FlexLoginLime),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Password,
                        contentDescription = stringResource(R.string.cd_password_reset_icon),
                        tint = FlexLoginInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Choose a new password",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = FlexLoginInk
                        )
                    )
                    Text(
                        text = "Use at least 8 characters to keep your Flex account secure.",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = FlexLoginMuted
                        )
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlexFieldLabel("New password")
            FlexLoginField(
                value = newPassword,
                onValueChange = onNewPasswordChange,
                placeholder = "At least 8 characters",
                isPassword = !showPasswords,
                keyboardType = KeyboardType.Password,
                enabled = !authPrompt.isLoading,
                testTag = "auth_reset_new_password_input"
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlexFieldLabel("Confirm new password")
            FlexLoginField(
                value = confirmPassword,
                onValueChange = onConfirmPasswordChange,
                placeholder = "Repeat your new password",
                isPassword = !showPasswords,
                keyboardType = KeyboardType.Password,
                enabled = !authPrompt.isLoading,
                testTag = "auth_reset_confirm_password_input"
            )
        }

        Box(modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = { showPasswords = !showPasswords },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .heightIn(min = 48.dp)
                    .testTag("auth_reset_toggle_password")
            ) {
                Text(
                    text = if (showPasswords) "Hide passwords" else "Show passwords",
                    style = TextStyle(
                        fontFamily = AnybodyFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = FlexLoginCobalt
                    )
                )
            }
        }

        ShimmerGradientButton(
            label = "Update password",
            isLoading = authPrompt.isLoading,
            onClick = onUpdatePassword,
            testTag = "auth_reset_submit_button"
        )

        AuthFeedbackText(
            errorMessage = authPrompt.errorMessage,
            statusMessage = authPrompt.statusMessage,
            errorTag = "auth_reset_error_text",
            statusTag = "auth_reset_status_text"
        )

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(
                onClick = onBackToLogin,
                enabled = !authPrompt.isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("auth_reset_back_to_login")
            ) {
                Text(
                    text = "Back to log in",
                    style = TextStyle(
                        fontFamily = AnybodyFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        color = FlexLoginCobalt
                    )
                )
            }
        }
    }
}
