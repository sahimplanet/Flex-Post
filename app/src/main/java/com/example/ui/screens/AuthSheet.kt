package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.AuthPromptState
import com.example.data.model.AuthSheetTab
import com.example.data.remote.ServiceConfig
import com.example.ui.theme.AnybodyFontFamily
import com.example.ui.theme.FlexLoginCardWhite
import com.example.ui.theme.FlexLoginCobalt
import com.example.ui.theme.FlexLoginCobaltGlow
import com.example.ui.theme.FlexLoginHeroWhite
import com.example.ui.theme.FlexLoginInk
import com.example.ui.theme.FlexLoginInputBorder
import com.example.ui.theme.FlexLoginLime
import com.example.ui.theme.FlexLoginMuted
import com.example.ui.theme.FlexLoginPink
import com.example.ui.theme.FlexThemeTokens
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlin.math.PI
import kotlin.math.cos
import kotlinx.coroutines.launch

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
fun AuthSheet(
    authPrompt: AuthPromptState,
    onDismiss: () -> Unit,
    onClearFeedback: () -> Unit,
    onSignInEmail: (String, String) -> Unit,
    onSignUpEmail: (String, String, String, String) -> Unit,
    onVerifyEmailOtp: (String) -> Unit,
    onResendEmailOtp: () -> Unit,
    onResetEmailVerification: () -> Unit,
    onOpenForgotPassword: () -> Unit,
    onSendPasswordReset: (String) -> Unit,
    onVerifyRecoveryCode: (String, String) -> Unit,
    onUpdatePassword: (String, String) -> Unit,
    onResetPasswordFlow: () -> Unit,
    onSendPhoneOtp: (String, Boolean) -> Unit,
    onVerifyPhoneOtp: (String) -> Unit,
    onResetPhoneOtp: () -> Unit,
    onGoogleSignIn: (idToken: String?, fallbackName: String, fallbackEmail: String) -> Unit,
    onGoogleOAuthFallback: () -> Unit,
    onAuthError: (String) -> Unit,
    onCheckSignupUsername: (String) -> Unit = {},
    onClearUsernameSuggestions: () -> Unit = {}
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Ensure crisp white status bar icons over the electric cobalt hero & dark nav icons over white card
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            val prevLightStatus = controller?.isAppearanceLightStatusBars
            val prevLightNav = controller?.isAppearanceLightNavigationBars
            controller?.isAppearanceLightStatusBars = false
            controller?.isAppearanceLightNavigationBars = true
            onDispose {
                if (prevLightStatus != null) controller.isAppearanceLightStatusBars = prevLightStatus
                if (prevLightNav != null) controller.isAppearanceLightNavigationBars = prevLightNav
            }
        }

        FlexLoginContent(
            authPrompt = authPrompt,
            onDismiss = onDismiss,
            onClearFeedback = onClearFeedback,
            onSignInEmail = onSignInEmail,
            onSignUpEmail = onSignUpEmail,
            onVerifyEmailOtp = onVerifyEmailOtp,
            onResendEmailOtp = onResendEmailOtp,
            onResetEmailVerification = onResetEmailVerification,
            onOpenForgotPassword = onOpenForgotPassword,
            onSendPasswordReset = onSendPasswordReset,
            onVerifyRecoveryCode = onVerifyRecoveryCode,
            onUpdatePassword = onUpdatePassword,
            onResetPasswordFlow = onResetPasswordFlow,
            onSendPhoneOtp = onSendPhoneOtp,
            onVerifyPhoneOtp = onVerifyPhoneOtp,
            onResetPhoneOtp = onResetPhoneOtp,
            onGoogleSignIn = onGoogleSignIn,
            onGoogleOAuthFallback = onGoogleOAuthFallback,
            onAuthError = onAuthError,
            onCheckSignupUsername = onCheckSignupUsername,
            onClearUsernameSuggestions = onClearUsernameSuggestions
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FlexLoginContent(
    authPrompt: AuthPromptState,
    onDismiss: () -> Unit,
    onClearFeedback: () -> Unit,
    onSignInEmail: (String, String) -> Unit,
    onSignUpEmail: (String, String, String, String) -> Unit,
    onVerifyEmailOtp: (String) -> Unit,
    onResendEmailOtp: () -> Unit,
    onResetEmailVerification: () -> Unit,
    onOpenForgotPassword: () -> Unit,
    onSendPasswordReset: (String) -> Unit,
    onVerifyRecoveryCode: (String, String) -> Unit,
    onUpdatePassword: (String, String) -> Unit,
    onResetPasswordFlow: () -> Unit,
    onSendPhoneOtp: (String, Boolean) -> Unit,
    onVerifyPhoneOtp: (String) -> Unit,
    onResetPhoneOtp: () -> Unit,
    onGoogleSignIn: (idToken: String?, fallbackName: String, fallbackEmail: String) -> Unit,
    onGoogleOAuthFallback: () -> Unit,
    onAuthError: (String) -> Unit,
    onCheckSignupUsername: (String) -> Unit = {},
    onClearUsernameSuggestions: () -> Unit = {},
    showBackButton: Boolean = true
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSignUpMode by remember(authPrompt.initialTab) {
        mutableStateOf(authPrompt.initialTab == AuthSheetTab.SIGN_UP)
    }
    var isPhoneMode by remember(authPrompt.initialTab) {
        mutableStateOf(authPrompt.initialTab == AuthSheetTab.PHONE)
    }

    var displayName by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var email by remember(authPrompt.lastAccount?.email) {
        mutableStateOf(
            if (isSignUpMode) "" else authPrompt.lastAccount?.email.orEmpty()
        )
    }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    var phone by remember { mutableStateOf(authPrompt.pendingOtpPhone.orEmpty()) }
    var otpCode by remember { mutableStateOf("") }
    var emailOtpCode by remember(authPrompt.pendingVerificationEmail) { mutableStateOf("") }
    var resetEmail by remember(authPrompt.pendingResetEmail) {
        mutableStateOf(authPrompt.pendingResetEmail ?: email)
    }
    var recoveryCode by remember(authPrompt.pendingResetEmail) { mutableStateOf("") }
    var newPassword by remember(authPrompt.isResetPasswordMode) { mutableStateOf("") }
    var confirmPassword by remember(authPrompt.isResetPasswordMode) { mutableStateOf("") }
    var isPhoneSignUpAttempt by remember { mutableStateOf(false) }

    LaunchedEffect(handle, isSignUpMode, isPhoneMode) {
        if (isSignUpMode && !isPhoneMode && handle.trim().removePrefix("@").length >= 3) {
            kotlinx.coroutines.delay(400L)
            onCheckSignupUsername(handle)
        } else {
            onClearUsernameSuggestions()
        }
    }

    val inSubStep = authPrompt.isResetPasswordMode ||
        authPrompt.isForgotPasswordMode ||
        authPrompt.emailOtpSent ||
        (isPhoneMode && authPrompt.otpSent)

    val handleBackStep: () -> Unit = {
        when {
            authPrompt.isResetPasswordMode -> {
                onResetPasswordFlow()
                newPassword = ""
                confirmPassword = ""
            }
            authPrompt.isForgotPasswordMode -> {
                onResetPasswordFlow()
                recoveryCode = ""
            }
            authPrompt.emailOtpSent -> {
                onResetEmailVerification()
                emailOtpCode = ""
            }
            isPhoneMode && authPrompt.otpSent -> {
                onResetPhoneOtp()
                otpCode = ""
            }
            showBackButton -> onDismiss()
        }
    }

    if (showBackButton || inSubStep) {
        BackHandler(onBack = handleBackStep)
    }

    // Card entrance spring animation matching HTML pop (.7s bouncy rise)
    val cardPop = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        cardPop.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.68f,
                stiffness = Spring.StiffnessLow
            )
        )
    }

    val scrollState = rememberScrollState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(FlexLoginCobalt)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Cobalt Hero Zone
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = true)
                    .heightIn(min = 210.dp)
                    .statusBarsPadding()
            ) {
                // Top-left back button (shown when dismissible or navigating back from a sub-flow)
                if (showBackButton || inSubStep) {
                    IconButton(
                        onClick = handleBackStep,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 12.dp, top = 8.dp)
                            .size(48.dp)
                            .background(Color.White.copy(alpha = 0.14f), CircleShape)
                            .testTag("auth_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = FlexLoginHeroWhite
                        )
                    }
                }

                // Centered Hero Typography + Bobbing Pink Speech Bubble
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AnimatedFlexWordmark()

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Say it loud. Show it off.",
                        style = TextStyle(
                            fontFamily = AnybodyFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 19.sp,
                            lineHeight = 24.sp,
                            color = FlexLoginHeroWhite
                        ),
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    val bubbleCopy = when {
                        authPrompt.isResetPasswordMode -> "Pick a fresh, strong password."
                        authPrompt.isForgotPasswordMode && authPrompt.forgotPasswordEmailSent -> "Reset sent! Check your inbox."
                        authPrompt.isForgotPasswordMode -> "Happens to everyone. Got you."
                        authPrompt.emailOtpSent -> "One quick tap in your inbox!"
                        else -> "New beat drops tonight. Who\u2019s up?"
                    }
                    FloatingPromoBubble(text = bubbleCopy)
                }
            }

            // Bottom White Sheet Card with signature 8.dp Acid Lime hard top lip
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .graphicsLayer {
                        translationY = (1f - cardPop.value) * 90f
                        val scale = 0.94f + (0.06f * cardPop.value)
                        scaleX = scale
                        scaleY = scale
                        alpha = cardPop.value.coerceIn(0f, 1f)
                    }
            ) {
                // Acid lime top lip backing (mimics box-shadow: 0 -8px 0 #d4ff3a)
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = (-8).dp)
                        .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
                        .background(FlexLoginLime)
                )

                // White login card
                Surface(
                    shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                    color = FlexLoginCardWhite,
                    contentColor = FlexLoginInk,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(scrollState)
                            .navigationBarsPadding()
                            .padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = when {
                                authPrompt.isResetPasswordMode -> "Set a new password"
                                authPrompt.isForgotPasswordMode && authPrompt.forgotPasswordEmailSent -> "Check your email"
                                authPrompt.isForgotPasswordMode -> "Reset password"
                                authPrompt.emailOtpSent -> "Verify your email"
                                isSignUpMode && !isPhoneMode -> "Create your Flex account"
                                else -> "Log in to Flex"
                            },
                            style = TextStyle(
                                fontFamily = AnybodyFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                lineHeight = 30.sp,
                                color = FlexLoginInk
                            ),
                            modifier = Modifier.testTag("auth_heading")
                        )

                        if (authPrompt.isResetPasswordMode) {
                            ResetPasswordPane(
                                authPrompt = authPrompt,
                                newPassword = newPassword,
                                confirmPassword = confirmPassword,
                                onNewPasswordChange = { newPassword = it },
                                onConfirmPasswordChange = { confirmPassword = it },
                                onUpdatePassword = { onUpdatePassword(newPassword, confirmPassword) },
                                onBackToLogin = {
                                    onResetPasswordFlow()
                                    newPassword = ""
                                    confirmPassword = ""
                                }
                            )
                        } else if (authPrompt.isForgotPasswordMode) {
                            ForgotPasswordPane(
                                authPrompt = authPrompt,
                                email = resetEmail,
                                recoveryCode = recoveryCode,
                                onEmailChange = { resetEmail = it },
                                onRecoveryCodeChange = { recoveryCode = it },
                                onSendResetLink = { onSendPasswordReset(resetEmail) },
                                onVerifyRecoveryCode = { onVerifyRecoveryCode(resetEmail, recoveryCode) },
                                onBackToLogin = {
                                    onResetPasswordFlow()
                                    recoveryCode = ""
                                },
                                onChangeEmail = {
                                    onOpenForgotPassword()
                                    recoveryCode = ""
                                }
                            )
                        } else if (authPrompt.emailOtpSent) {
                            EmailVerificationPane(
                                authPrompt = authPrompt,
                                code = emailOtpCode,
                                onCodeChange = { emailOtpCode = it },
                                onVerifyClick = { onVerifyEmailOtp(emailOtpCode) },
                                onResendClick = onResendEmailOtp,
                                onChangeEmailClick = {
                                    onResetEmailVerification()
                                    emailOtpCode = ""
                                }
                            )
                        } else {

                        // Email / Phone sliding panes
                        AnimatedContent(
                            targetState = isPhoneMode,
                            transitionSpec = {
                                (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) {
                                    if (targetState) it / 3 else -it / 3
                                } + fadeIn(tween(260))) togetherWith
                                    (slideOutHorizontally(tween(240, easing = FastOutSlowInEasing)) {
                                        if (targetState) -it / 3 else it / 3
                                    } + fadeOut(tween(180)))
                            },
                            label = "auth_mode_pane"
                        ) { phonePane ->
                            if (!phonePane) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    AnimatedVisibility(visible = isSignUpMode) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 4.dp)
                                        ) {
                                            FlexFieldLabel("Display name")
                                            FlexLoginField(
                                                value = displayName,
                                                onValueChange = { displayName = it },
                                                placeholder = "Alex Rivera",
                                                testTag = "auth_signup_name_input"
                                            )
                                            FlexFieldLabel("Username handle")
                                            FlexLoginField(
                                                value = handle,
                                                onValueChange = { next ->
                                                    handle = next.removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
                                                    if (authPrompt.usernameSuggestions.isNotEmpty()) {
                                                        onClearUsernameSuggestions()
                                                    }
                                                },
                                                placeholder = "alexflex",
                                                prefixText = "@",
                                                testTag = "auth_signup_handle_input"
                                            )
                                            if (authPrompt.usernameSuggestions.isNotEmpty()) {
                                                Text(
                                                    text = "That username is taken. Try one of these:",
                                                    style = TextStyle(
                                                        fontFamily = AnybodyFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 12.sp,
                                                        color = FlexThemeTokens.colors.dangerCrimson
                                                    ),
                                                    modifier = Modifier.padding(top = 2.dp)
                                                )
                                                FlowRow(
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.padding(top = 2.dp)
                                                ) {
                                                    authPrompt.usernameSuggestions.forEach { suggestion ->
                                                        Surface(
                                                            onClick = {
                                                                handle = suggestion
                                                                onClearUsernameSuggestions()
                                                                onClearFeedback()
                                                            },
                                                            shape = RoundedCornerShape(50),
                                                            color = FlexLoginCobalt.copy(alpha = 0.1f),
                                                            border = BorderStroke(1.dp, FlexLoginCobalt.copy(alpha = 0.4f)),
                                                            modifier = Modifier
                                                                .heightIn(min = 48.dp)
                                                                .testTag("signup_handle_suggestion_$suggestion")
                                                        ) {
                                                            Box(
                                                                contentAlignment = Alignment.Center,
                                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                                            ) {
                                                                Text(
                                                                    text = "@$suggestion",
                                                                    style = TextStyle(
                                                                        fontFamily = AnybodyFontFamily,
                                                                        fontWeight = FontWeight.Bold,
                                                                        fontSize = 12.sp,
                                                                        color = FlexLoginCobalt
                                                                    )
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    val lastAccount = authPrompt.lastAccount
                                    AnimatedVisibility(visible = !isSignUpMode && lastAccount != null) {
                                        if (lastAccount != null) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = FlexLoginCobalt.copy(alpha = 0.08f),
                                                border = BorderStroke(1.dp, FlexLoginCobalt.copy(alpha = 0.2f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(bottom = 4.dp)
                                                    .clickable { email = lastAccount.email }
                                                    .testTag("auth_last_account_card")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Welcome back, ${lastAccount.displayName}",
                                                            style = TextStyle(
                                                                fontFamily = AnybodyFontFamily,
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 14.sp,
                                                                color = FlexLoginInk
                                                            ),
                                                            maxLines = 1
                                                        )
                                                        Text(
                                                            text = lastAccount.email,
                                                            style = TextStyle(
                                                                fontFamily = AnybodyFontFamily,
                                                                fontWeight = FontWeight.Normal,
                                                                fontSize = 12.sp,
                                                                color = FlexLoginMuted
                                                            ),
                                                            maxLines = 1
                                                        )
                                                    }
                                                    if (email != lastAccount.email) {
                                                        Text(
                                                            text = "Use",
                                                            style = TextStyle(
                                                                fontFamily = AnybodyFontFamily,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                fontSize = 13.sp,
                                                                color = FlexLoginCobalt
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    FlexFieldLabel("Email")
                                    FlexLoginField(
                                        value = email,
                                        onValueChange = { email = it },
                                        placeholder = "you@example.com",
                                        keyboardType = KeyboardType.Email,
                                        testTag = "auth_email_input"
                                    )

                                    Spacer(modifier = Modifier.height(2.dp))
                                    FlexFieldLabel("Password")
                                    FlexLoginField(
                                        value = password,
                                        onValueChange = { password = it },
                                        placeholder = if (isSignUpMode) "At least 8 characters" else "Enter your password",
                                        isPassword = !showPassword,
                                        keyboardType = KeyboardType.Password,
                                        testTag = "auth_password_input"
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (!isSignUpMode) {
                                            TextButton(
                                                onClick = {
                                                    resetEmail = email
                                                    onOpenForgotPassword()
                                                },
                                                modifier = Modifier
                                                    .heightIn(min = 48.dp)
                                                    .testTag("auth_forgot_password_button")
                                            ) {
                                                Text(
                                                    text = "Forgot password?",
                                                    style = TextStyle(
                                                        fontFamily = AnybodyFontFamily,
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 14.sp,
                                                        color = FlexLoginMuted
                                                    )
                                                )
                                            }
                                        } else {
                                            Spacer(modifier = Modifier.width(1.dp))
                                        }
                                        TextButton(
                                            onClick = { showPassword = !showPassword },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("auth_toggle_password")
                                        ) {
                                            Text(
                                                text = if (showPassword) "Hide password" else "Show password",
                                                style = TextStyle(
                                                    fontFamily = AnybodyFontFamily,
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 14.sp,
                                                    color = FlexLoginCobalt
                                                )
                                            )
                                        }
                                    }
                                }
                            } else {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    FlexFieldLabel("Phone number")
                                    FlexLoginField(
                                        value = phone,
                                        onValueChange = { phone = it },
                                        placeholder = "+254 7XX XXX XXX",
                                        keyboardType = KeyboardType.Phone,
                                        enabled = !authPrompt.otpSent,
                                        testTag = "auth_phone_input"
                                    )

                                    AnimatedVisibility(visible = authPrompt.otpSent) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp)
                                        ) {
                                            FlexFieldLabel("Verification code")
                                            FlexLoginField(
                                                value = otpCode,
                                                onValueChange = { input ->
                                                    otpCode = input.filter { it.isDigit() }.take(8)
                                                },
                                                placeholder = "Enter SMS code",
                                                keyboardType = KeyboardType.NumberPassword,
                                                testTag = "auth_phone_otp_input"
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                TextButton(
                                                    onClick = {
                                                        onResetPhoneOtp()
                                                        otpCode = ""
                                                    },
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("auth_phone_change_button")
                                                ) {
                                                    Text(
                                                        text = "Change number",
                                                        style = TextStyle(
                                                            fontFamily = AnybodyFontFamily,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 13.sp,
                                                            color = FlexLoginMuted
                                                        )
                                                    )
                                                }
                                                TextButton(
                                                    onClick = {
                                                        onSendPhoneOtp(authPrompt.pendingOtpPhone ?: phone, isPhoneSignUpAttempt)
                                                    },
                                                    enabled = !authPrompt.isLoading,
                                                    modifier = Modifier
                                                        .heightIn(min = 48.dp)
                                                        .testTag("auth_phone_resend_button")
                                                ) {
                                                    Text(
                                                        text = "Resend code",
                                                        style = TextStyle(
                                                            fontFamily = AnybodyFontFamily,
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 13.sp,
                                                            color = FlexLoginCobalt
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Primary Shimmer CTA button
                        val ctaLabel = when {
                            isPhoneMode && authPrompt.otpSent -> "Verify & log in"
                            isPhoneMode -> "Send code"
                            isSignUpMode -> "Create account"
                            else -> "Log in"
                        }
                        ShimmerGradientButton(
                            label = ctaLabel,
                            isLoading = authPrompt.isLoading,
                            onClick = {
                                when {
                                    isPhoneMode && authPrompt.otpSent -> onVerifyPhoneOtp(otpCode)
                                    isPhoneMode -> onSendPhoneOtp(phone, isPhoneSignUpAttempt)
                                    isSignUpMode -> onSignUpEmail(displayName, handle, email, password)
                                    else -> onSignInEmail(email, password)
                                }
                            },
                            testTag = if (isPhoneMode) "auth_phone_submit" else "auth_email_submit"
                        )

                        // Existing account prompt card -> direct jump to Log in with pre-filled email/phone
                        if (authPrompt.promptLoginForExistingAccount) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = FlexLoginCobalt.copy(alpha = 0.08f),
                                border = BorderStroke(1.5.dp, FlexLoginCobalt.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("auth_existing_account_prompt")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = authPrompt.errorMessage
                                            ?: "This account is already registered. Please log in instead.",
                                        style = TextStyle(
                                            fontFamily = AnybodyFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.sp,
                                            color = FlexLoginInk
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    TextButton(
                                        onClick = {
                                            val identifier = authPrompt.existingAccountIdentifier.orEmpty()
                                            if (authPrompt.isExistingAccountPhone) {
                                                isPhoneMode = true
                                                isSignUpMode = false
                                                isPhoneSignUpAttempt = false
                                                if (identifier.isNotBlank()) phone = identifier
                                            } else {
                                                isPhoneMode = false
                                                isSignUpMode = false
                                                isPhoneSignUpAttempt = false
                                                if (identifier.isNotBlank()) email = identifier
                                            }
                                            onClearFeedback()
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("auth_prompt_login_button")
                                    ) {
                                        Text(
                                            text = "Log in",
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
                        } else {
                            // Reserved status/error message area
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                when {
                                    !authPrompt.errorMessage.isNullOrBlank() -> {
                                        Text(
                                            text = authPrompt.errorMessage,
                                            style = TextStyle(
                                                fontFamily = AnybodyFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp,
                                                color = FlexThemeTokens.colors.dangerCrimson
                                            ),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.testTag("auth_error_text")
                                        )
                                    }
                                    !authPrompt.statusMessage.isNullOrBlank() -> {
                                        Text(
                                            text = authPrompt.statusMessage,
                                            style = TextStyle(
                                                fontFamily = AnybodyFontFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp,
                                                color = FlexLoginCobalt
                                            ),
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.testTag("auth_status_text")
                                        )
                                    }
                                }
                            }
                        }

                        // Continue with Google button (white, 2.dp ink border)
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = FlexLoginCardWhite,
                            border = BorderStroke(2.dp, FlexLoginInk),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(
                                    enabled = !authPrompt.isLoading,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = FlexLoginCobalt.copy(alpha = 0.2f))
                                ) {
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
                                }
                                .testTag("auth_google_button")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "G",
                                    style = TextStyle(
                                        fontFamily = AnybodyFontFamily,
                                        fontWeight = FontWeight.Black,
                                        fontSize = 18.sp,
                                        color = FlexLoginInk
                                    )
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Continue with Google",
                                    style = TextStyle(
                                        fontFamily = AnybodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = FlexLoginInk
                                    )
                                )
                            }
                        }

                        // Acid Lime Swap Button: Phone <-> Email
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = FlexLoginLime,
                            border = BorderStroke(2.dp, FlexLoginInk),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .clickable(
                                    enabled = !authPrompt.isLoading,
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(color = FlexLoginInk.copy(alpha = 0.2f))
                                ) {
                                    val enteringPhone = !isPhoneMode
                                    isPhoneSignUpAttempt = enteringPhone && isSignUpMode
                                    isPhoneMode = enteringPhone
                                    if (!isPhoneMode) {
                                        onResetPhoneOtp()
                                        otpCode = ""
                                    }
                                    onClearFeedback()
                                }
                                .testTag("auth_swap_provider_button")
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isPhoneMode) {
                                        "Continue with email"
                                    } else {
                                        "Continue with phone number"
                                    },
                                    style = TextStyle(
                                        fontFamily = AnybodyFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = FlexLoginInk
                                    )
                                )
                            }
                        }

                        // Footer switch link: Create account / Log in
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSignUpMode && !isPhoneMode) {
                                    "Already have an account?"
                                } else {
                                    "New to Flex?"
                                },
                                style = TextStyle(
                                    fontFamily = AnybodyFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 14.sp,
                                    color = FlexLoginInk
                                )
                            )
                            TextButton(
                                onClick = {
                                    if (isPhoneMode) {
                                        isPhoneMode = false
                                        isSignUpMode = true
                                        onResetPhoneOtp()
                                        otpCode = ""
                                    } else {
                                        isSignUpMode = !isSignUpMode
                                    }
                                    onClearFeedback()
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("auth_switch_mode_button")
                            ) {
                                Text(
                                    text = if (isSignUpMode && !isPhoneMode) "Log in" else "Create account",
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
                }
            }
        }
    }
}

@Composable
private fun AnimatedFlexWordmark() {
    val infinite = rememberInfiniteTransition(label = "flex_wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "flex_wave_phase"
    )
    val letters = listOf("F", "L", "E", "X")
    val delays = listOf(0f, 0.065f, 0.13f, 0.195f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Flex" },
        contentAlignment = Alignment.Center
    ) {
        val fontSize = (maxWidth.value * 0.22f).coerceIn(58f, 84f).sp
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            letters.forEachIndexed { idx, letter ->
                val p = ((phase - delays[idx] + 1f) % 1f)
                // Smooth sine bounce wave from 0 -> 1 -> 0
                val wave = (0.5f - 0.5f * kotlin.math.cos(p * 2f * PI.toFloat()))
                Text(
                    text = letter,
                    style = TextStyle(
                        fontFamily = AnybodyFontFamily,
                        fontWeight = FontWeight.Black,
                        fontSize = fontSize,
                        lineHeight = fontSize,
                        color = FlexLoginLime
                    ),
                    modifier = Modifier.graphicsLayer {
                        translationY = -wave * 24f
                        scaleX = 0.92f + wave * 0.18f
                        scaleY = 0.96f + wave * 0.08f
                    }
                )
            }
        }
    }
}

@Composable
private fun FloatingPromoBubble(text: String) {
    val infinite = rememberInfiniteTransition(label = "bubble_bob")
    val progress by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bubble_bob_progress"
    )

    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomEnd = 4.dp,
        bottomStart = 20.dp
    )

    Surface(
        shape = bubbleShape,
        color = FlexLoginPink,
        modifier = Modifier.graphicsLayer {
            translationY = -progress * 20f
            rotationZ = progress * 1.4f
        }
    ) {
        Text(
            text = text,
            style = TextStyle(
                fontFamily = AnybodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                color = FlexLoginInk
            ),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
        )
    }
}

@Composable
internal fun FlexFieldLabel(text: String) {
    Text(
        text = text,
        style = TextStyle(
            fontFamily = AnybodyFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp,
            color = FlexLoginInk
        )
    )
}

@Composable
internal fun FlexLoginField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    prefixText: String? = null,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true,
    testTag: String
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    val outerHaloShape = RoundedCornerShape(18.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (focused) {
                    Modifier
                        .background(FlexLoginLime, outerHaloShape)
                        .padding(4.dp)
                } else {
                    Modifier
                }
            )
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = if (isPassword) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            cursorBrush = SolidColor(FlexLoginCobalt),
            textStyle = TextStyle(
                fontFamily = AnybodyFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = 16.sp,
                color = if (enabled) FlexLoginInk else FlexLoginMuted
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .clip(shape)
                .background(if (enabled) FlexLoginCardWhite else FlexLoginCardWhite.copy(alpha = 0.7f))
                .border(
                    width = 2.dp,
                    color = if (focused) FlexLoginCobalt else FlexLoginInputBorder,
                    shape = shape
                )
                .onFocusChanged { focused = it.isFocused }
                .padding(horizontal = 16.dp)
                .testTag(testTag),
            decorationBox = { innerTextField ->
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!prefixText.isNullOrEmpty()) {
                        Text(
                            text = prefixText,
                            style = TextStyle(
                                fontFamily = AnybodyFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 16.sp,
                                color = FlexLoginMuted
                            ),
                            modifier = Modifier.padding(end = 2.dp)
                        )
                    }
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (value.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = TextStyle(
                                    fontFamily = AnybodyFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 16.sp,
                                    color = FlexLoginMuted
                                )
                            )
                        }
                        innerTextField()
                    }
                }
            }
        )
    }
}

@Composable
internal fun ShimmerGradientButton(
    label: String,
    isLoading: Boolean,
    onClick: () -> Unit,
    testTag: String,
    enabled: Boolean = true
) {
    val infinite = rememberInfiniteTransition(label = "cta_shine")
    val shift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cta_shine_shift"
    )

    val shape = RoundedCornerShape(27.dp)
    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            FlexLoginCobalt,
            FlexLoginCobalt,
            FlexLoginCobaltGlow,
            FlexLoginCobalt,
            FlexLoginCobalt
        ),
        start = Offset(x = -350f + shift * 1100f, y = 0f),
        end = Offset(x = 150f + shift * 1100f, y = 180f)
    )
    val inactiveColor = FlexLoginMuted.copy(alpha = 0.42f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(shape)
            .then(
                if (enabled) Modifier.background(brush = gradientBrush)
                else Modifier.background(color = inactiveColor)
            )
            .clickable(
                enabled = enabled && !isLoading,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(color = FlexLoginLime.copy(alpha = 0.35f)),
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = FlexLoginHeroWhite,
                strokeWidth = 2.5.dp,
                modifier = Modifier.size(22.dp)
            )
        } else {
            Text(
                text = label,
                style = TextStyle(
                    fontFamily = AnybodyFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = if (enabled) FlexLoginHeroWhite else FlexLoginHeroWhite.copy(alpha = 0.8f)
                )
            )
        }
    }
}
