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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
internal fun EmailVerificationPane(
    authPrompt: AuthPromptState,
    code: String,
    onCodeChange: (String) -> Unit,
    onVerifyClick: () -> Unit,
    onResendClick: () -> Unit,
    onChangeEmailClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val targetEmail = authPrompt.pendingVerificationEmail.orEmpty()
    val cooldown = authPrompt.emailResendCooldownSeconds
    val canResend = !authPrompt.isLoading && cooldown <= 0

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(FlexLoginLime),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MarkEmailRead,
                        contentDescription = stringResource(R.string.cd_email_verification_icon),
                        tint = FlexLoginInk,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Check your inbox",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = FlexLoginInk
                        )
                    )
                    Text(
                        text = if (targetEmail.isNotBlank()) {
                            "Tap the confirmation link sent to $targetEmail, or enter the code below."
                        } else {
                            "Tap the confirmation link in your email, or enter the code below."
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

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FlexFieldLabel("Verification code")
            FlexLoginField(
                value = code,
                onValueChange = { input ->
                    onCodeChange(input.filter { it.isDigit() }.take(8))
                },
                placeholder = "Enter 6-digit code",
                keyboardType = KeyboardType.NumberPassword,
                enabled = !authPrompt.isLoading,
                testTag = "auth_email_otp_input"
            )
        }

        ShimmerGradientButton(
            label = "Verify & continue",
            isLoading = authPrompt.isLoading,
            onClick = onVerifyClick,
            testTag = "auth_email_otp_verify_button"
        )

        AuthFeedbackText(
            errorMessage = authPrompt.errorMessage,
            statusMessage = authPrompt.statusMessage,
            errorTag = "auth_email_otp_error_text",
            statusTag = "auth_email_otp_status_text"
        )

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
                    onClick = onResendClick
                )
                .testTag("auth_email_otp_resend_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = if (cooldown > 0) "Resend code in ${cooldown}s" else "Resend code",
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
                onClick = onChangeEmailClick,
                enabled = !authPrompt.isLoading,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("auth_email_otp_change_email_button")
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
}
