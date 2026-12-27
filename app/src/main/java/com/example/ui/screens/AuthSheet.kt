package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AuthPromptState
import com.example.data.model.AuthSheetTab
import com.example.data.remote.ServiceConfig
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.launch

private enum class AuthSubForm { NONE, EMAIL }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthSheet(
    authPrompt: AuthPromptState,
    onDismiss: () -> Unit,
    onClearFeedback: () -> Unit,
    onSignInEmail: (String, String) -> Unit,
    onSignUpEmail: (String, String, String, String) -> Unit,
    onGoogleSignIn: (idToken: String?, fallbackName: String, fallbackEmail: String) -> Unit,
    onGoogleOAuthFallback: () -> Unit,
    onAuthError: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSignUpMode by remember(authPrompt.initialTab) {
        mutableStateOf(authPrompt.initialTab == AuthSheetTab.SIGN_UP)
    }
    var activeSubForm by remember(authPrompt.initialTab) {
        mutableStateOf(AuthSubForm.NONE)
    }

    var displayName by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (activeSubForm != AuthSubForm.NONE) {
                                activeSubForm = AuthSubForm.NONE
                                onClearFeedback()
                            } else {
                                onDismiss()
                            }
                        },
                        modifier = Modifier.testTag("auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val previewPainter = if (LocalInspectionMode.current) {
                painterResource(R.drawable.flex_launcher_art_1798365021707)
            } else null
            Surface(
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                modifier = Modifier.size(88.dp)
            ) {
                AsyncImage(
                    model = R.drawable.flex_launcher_art_1798365021707,
                    contentDescription = stringResource(R.string.cd_app_logo),
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(88.dp)
                        .clip(RoundedCornerShape(24.dp))
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = if (isSignUpMode) "Sign up" else "Log in",
                style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground
            )

            Spacer(modifier = Modifier.height(22.dp))

            Surface(
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    val loginBg = if (!isSignUpMode) MaterialTheme.colorScheme.primaryContainer
                    else Color.Transparent
                    val signUpBg = if (isSignUpMode) MaterialTheme.colorScheme.primaryContainer
                    else Color.Transparent

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .background(loginBg)
                            .clickable {
                                isSignUpMode = false
                                onClearFeedback()
                            }
                            .testTag("auth_mode_login"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!isSignUpMode) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "Log in",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (!isSignUpMode) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(48.dp)
                            .background(FlexThemeTokens.colors.hairline)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .background(signUpBg)
                            .clickable {
                                isSignUpMode = true
                                onClearFeedback()
                            }
                            .testTag("auth_mode_signup"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isSignUpMode) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Text(
                                text = "Sign up",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSignUpMode) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            if (!authPrompt.errorMessage.isNullOrBlank()) {
                Surface(
                    color = FlexThemeTokens.colors.dangerCrimson.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = authPrompt.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = FlexThemeTokens.colors.dangerCrimson,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (!authPrompt.statusMessage.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp)
                ) {
                    Text(
                        text = authPrompt.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Primary sign-in options: Email & Password + Google (no phone required at sign-up, no Meta)
            AnimatedVisibility(visible = activeSubForm == AuthSubForm.NONE) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = {
                            onClearFeedback()
                            activeSubForm = AuthSubForm.EMAIL
                        },
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("auth_provider_email")
                    ) {
                        Icon(
                            Icons.Rounded.Email,
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Continue with Email & Password", color = MaterialTheme.colorScheme.onBackground)
                    }

                    Button(
                        onClick = {
                            onClearFeedback()
                            val activity = context.findActivity()
                            if (ServiceConfig.isGoogleSignInConfigured && activity != null) {
                                scope.launch {
                                    runCatching {
                                        val credentialManager = CredentialManager.create(activity)
                                        val googleOption = GetSignInWithGoogleOption.Builder(
                                            ServiceConfig.googleWebClientId
                                        ).build()
                                        val request = GetCredentialRequest.Builder()
                                            .addCredentialOption(googleOption)
                                            .build()
                                        val response = credentialManager.getCredential(activity, request)
                                        val credential = response.credential
                                        if (credential is CustomCredential &&
                                            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                                        ) {
                                            val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                                            onGoogleSignIn(
                                                googleCred.idToken,
                                                googleCred.displayName ?: "Flex Member",
                                                googleCred.id
                                            )
                                        } else {
                                            onGoogleOAuthFallback()
                                        }
                                    }.onFailure { err ->
                                        if (err is GetCredentialCancellationException) {
                                            onAuthError("Google sign-in was cancelled.")
                                        } else {
                                            onGoogleOAuthFallback()
                                        }
                                    }
                                }
                            } else {
                                onGoogleOAuthFallback()
                            }
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onBackground,
                            contentColor = MaterialTheme.colorScheme.background
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("auth_google_button")
                    ) {
                        Icon(Icons.Rounded.AccountCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Continue with Google", fontWeight = FontWeight.SemiBold)
                    }

                    Text(
                        text = "You can link a phone number later inside Settings → Account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlexThemeTokens.colors.mutedText,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
                    )
                }
            }

            // Email & Password sub-form
            AnimatedVisibility(visible = activeSubForm == AuthSubForm.EMAIL) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isSignUpMode) {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = { displayName = it },
                            label = { Text("Display name") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_signup_name_input")
                        )
                        OutlinedTextField(
                            value = handle,
                            onValueChange = { handle = it },
                            label = { Text("Username handle") },
                            prefix = { Text("@") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auth_signup_handle_input")
                        )
                    }
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email address") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(if (isSignUpMode) "Password (min 8 chars)" else "Password") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input")
                    )
                    Button(
                        onClick = {
                            if (isSignUpMode) onSignUpEmail(displayName, handle, email, password)
                            else onSignInEmail(email, password)
                        },
                        enabled = !authPrompt.isLoading,
                        shape = RoundedCornerShape(50),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auth_email_submit")
                    ) {
                        if (authPrompt.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Text(if (isSignUpMode) "Create Flex Account" else "Log in with Email")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (isSignUpMode) "Already have an account?" else "New to Flex?",
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText
                )
                TextButton(
                    onClick = {
                        isSignUpMode = !isSignUpMode
                        onClearFeedback()
                    }
                ) {
                    Text(
                        text = if (isSignUpMode) "Log in" else "Sign up",
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            VersionFooter()
        }
    }
}
