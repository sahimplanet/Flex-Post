package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.PhoneLinkState
import com.example.data.model.UserProfile
import com.example.ui.theme.FlexThemeTokens

@Composable
fun LinkPhoneDialog(
    currentUser: UserProfile?,
    phoneLink: PhoneLinkState,
    onDismiss: () -> Unit,
    onSaveOnly: (String) -> Unit,
    onSendCode: (String) -> Unit,
    onEnterCodeManually: (String) -> Unit,
    onVerifyCode: (String) -> Unit,
    onResendCode: () -> Unit,
    onResetStep: () -> Unit,
    onStartVerifiedRemove: () -> Unit,
    onRemovePhone: () -> Unit
) {
    var phoneInput by remember(phoneLink.pendingPhoneE164, currentUser?.phoneE164) {
        mutableStateOf(phoneLink.pendingPhoneE164 ?: currentUser?.phoneE164 ?: "+1")
    }
    var otpCode by remember(phoneLink.otpSent, phoneLink.unbondMode) { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when {
                    phoneLink.unbondMode -> "Verify & remove number"
                    phoneLink.otpSent -> "Enter verification code"
                    else -> "Phone number"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = when {
                        phoneLink.unbondMode && phoneLink.otpSent ->
                            "Enter the digit code sent to ${phoneLink.pendingPhoneE164 ?: phoneInput} to confirm removing this phone number."
                        phoneLink.otpSent ->
                            "Enter the SMS code sent to ${phoneLink.pendingPhoneE164 ?: phoneInput} to validate and link it."
                        else ->
                            "Bond a phone number to your Flex account. You can save it now or verify via SMS code."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText
                )

                if (!phoneLink.errorMessage.isNullOrBlank()) {
                    Surface(
                        color = FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = phoneLink.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.dangerCrimson,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!phoneLink.statusMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = phoneLink.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (!phoneLink.otpSent) {
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Phone number") },
                        placeholder = { Text("+14155550123") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_phone_input")
                    )

                    Button(
                        onClick = { onSendCode(phoneInput) },
                        enabled = !phoneLink.isLoading,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("link_phone_send_code_button")
                    ) {
                        if (phoneLink.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Send verification code")
                        }
                    }

                    TextButton(
                        onClick = { onEnterCodeManually(phoneInput) },
                        enabled = !phoneLink.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_phone_manual_pin_button")
                    ) {
                        Text("Already got a code? Enter PIN")
                    }

                    OutlinedButton(
                        onClick = { onSaveOnly(phoneInput) },
                        enabled = !phoneLink.isLoading,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("link_phone_save_only_button")
                    ) {
                        Text("Save without verifying")
                    }

                    if (!currentUser?.phoneE164.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onStartVerifiedRemove,
                            enabled = !phoneLink.isLoading,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = FlexThemeTokens.colors.dangerCrimson
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("link_phone_verify_remove_button")
                        ) {
                            Text("Verify & remove number")
                        }
                        TextButton(
                            onClick = onRemovePhone,
                            modifier = Modifier.testTag("link_phone_remove_button")
                        ) {
                            Text(
                                "Remove linked number",
                                color = FlexThemeTokens.colors.dangerCrimson
                            )
                        }
                    }
                } else {
                    OutlinedTextField(
                        value = otpCode,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) otpCode = it },
                        label = { Text("Digit verification code") },
                        placeholder = { Text("123456") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("link_phone_otp_input")
                    )

                    Button(
                        onClick = { onVerifyCode(otpCode) },
                        enabled = !phoneLink.isLoading,
                        shape = RoundedCornerShape(50),
                        colors = if (phoneLink.unbondMode) {
                            ButtonDefaults.buttonColors(containerColor = FlexThemeTokens.colors.dangerCrimson)
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("link_phone_verify_button")
                    ) {
                        if (phoneLink.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (phoneLink.unbondMode) "Validate & remove number" else "Verify & link")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(
                            onClick = onResendCode,
                            enabled = !phoneLink.isLoading,
                            modifier = Modifier.testTag("link_phone_resend_button")
                        ) {
                            Text("Resend code")
                        }
                        TextButton(
                            onClick = {
                                otpCode = ""
                                onResetStep()
                            }
                        ) {
                            Text(if (phoneLink.unbondMode) "Back" else "Change number")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
