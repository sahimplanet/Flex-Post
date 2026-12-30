package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LockReset
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AuthPromptState
import com.example.ui.theme.AnybodyFontFamily
import com.example.ui.theme.FlexLoginCobalt
import com.example.ui.theme.FlexLoginInk
import com.example.ui.theme.FlexLoginLime
import com.example.ui.theme.FlexLoginMuted
import com.example.ui.theme.FlexThemeTokens

@Composable
internal fun ForgotPasswordPane(
    authPrompt: AuthPromptState,
    email: String,
    recoveryCode: String,
    onEmailChange: (String) -> Unit,
    onRecoveryCodeChange: (String) -> Unit,
    onSendResetLink: () -> Unit,
    onVerifyRecoveryCode: () -> Unit,
    onBackToLogin: () -> Unit,
    onChangeEmail: () -> Unit,
    modifier: Modifier = Modifier
) {
    val sent = authPrompt.forgotPasswordEmailSent
    val targetEmail = authPrompt.pendingResetEmail.orEmpty().ifBlank { email.trim() }
    val cooldown = authPrompt.emailResendCooldownSeconds
    val canResend = !authPrompt.isLoading && cooldown <= 0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Signature Flex cobalt/lime info card matching EmailVerificationPane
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
                        .background(FlexLoginLime)
                        .padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (sent) Icons.Outlined.MarkEmailRead else Icons.Outlined.LockReset,
                        contentDescription = stringResource(R.string.cd_password_reset_icon),
                        tint = FlexLoginInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (sent) "Check your inbox" else "Forgot your password?",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = FlexLoginInk
                        )
                    )
                    Text(
                        text = if (sent) {
                            "Tap the reset link sent to $targetEmail, or enter the recovery code below."
                        } else {
                            "Enter your account email and we'll send you a reset link and code."
                        },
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

        if (!sent) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlexFieldLabel("Email")
                FlexLoginField(
                    value = email,
                    onValueChange = onEmailChange,
                    placeholder = "you@example.com",
                    keyboardType = KeyboardType.Email,
                    enabled = !authPrompt.isLoading,
                    testTag = "auth_forgot_email_input"
                )
            }

            ShimmerGradientButton(
                label = "Send reset link",
                isLoading = authPrompt.isLoading,
                onClick = onSendResetLink,
                testTag = "auth_forgot_submit_button"
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FlexFieldLabel("Recovery code (optional)")
                FlexLoginField(
                    value = recoveryCode,
                    onValueChange = { input ->
                        onRecoveryCodeChange(input.filter { it.isDigit() }.take(8))
                    },
                    placeholder = "Enter 6-digit code",
                    keyboardType = KeyboardType.NumberPassword,
                    enabled = !authPrompt.isLoading,
                    testTag = "auth_recovery_otp_input"
                )
            }

            ShimmerGradientButton(
                label = "Verify code",
                isLoading = authPrompt.isLoading,
                onClick = onVerifyRecoveryCode,
                testTag = "auth_recovery_otp_verify_button"
            )
        }

        // Reserved status/error message area matching Flex login sheet
        AuthFeedbackText(
            errorMessage = authPrompt.errorMessage,
            statusMessage = authPrompt.statusMessage,
            errorTag = "auth_forgot_error_text",
            statusTag = "auth_forgot_status_text"
        )

        if (sent) {
            // Acid lime resend pill matching Flex login swap/resend buttons
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = if (canResend) FlexLoginLime else FlexLoginLime.copy(alpha = 0.45f),
                border = BorderStroke(
                    width = 2.dp,
                    color = if (canResend) FlexLoginInk else FlexLoginInk.copy(alpha = 0.35f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .clickable(
                        enabled = canResend,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(color = FlexLoginInk.copy(alpha = 0.2f)),
                        onClick = onSendResetLink
                    )
                    .testTag("auth_forgot_resend_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (cooldown > 0) "Resend email in ${cooldown}s" else "Resend reset email",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (canResend) FlexLoginInk else FlexLoginInk.copy(alpha = 0.55f)
                        )
                    )
                }
            }

            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                TextButton(
                    onClick = onChangeEmail,
                    enabled = !authPrompt.isLoading,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("auth_forgot_change_email_button")
                ) {
                    Text(
                        text = "Use a different email",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = FlexLoginMuted
                        )
                    )
                }
            }
        }

        // Back to login action
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(
                onClick = onBackToLogin,
                enabled = !authPrompt.isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("auth_forgot_back_to_login")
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

@Composable
internal fun AuthFeedbackText(
    errorMessage: String?,
    statusMessage: String?,
    errorTag: String,
    statusTag: String
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            !errorMessage.isNullOrBlank() -> {
                Text(
                    text = errorMessage,
                    style = TextStyle(
                        fontFamily = AnybodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = FlexThemeTokens.colors.dangerCrimson
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(errorTag)
                )
            }
            !statusMessage.isNullOrBlank() -> {
                Text(
                    text = statusMessage,
                    style = TextStyle(
                        fontFamily = AnybodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = FlexLoginCobalt
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag(statusTag)
                )
            }
        }
    }
}
