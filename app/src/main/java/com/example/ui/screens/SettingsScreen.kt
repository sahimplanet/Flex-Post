package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppearanceMode
import com.example.data.model.AuthSheetTab
import com.example.data.model.EffectsMoneyMath
import com.example.data.model.FlexUiState
import com.example.data.model.PrivacySettings
import com.example.data.model.ReplyScope
import com.example.data.model.VisibilityScope
import com.example.ui.components.AppVersion
import com.example.ui.components.HairlineDivider
import com.example.ui.components.VersionFooter
import com.example.ui.theme.FlexThemeTokens

@Composable
fun SettingsScreen(
    state: FlexUiState,
    onSetAppearanceMode: (AppearanceMode) -> Unit,
    onSetCompactDensity: (Boolean) -> Unit,
    onSetAutoPlayMedia: (Boolean) -> Unit,
    onSetMailchimpOptIn: (Boolean) -> Unit,
    onSetFollowingVisibility: (VisibilityScope) -> Unit,
    onSetFollowersVisibility: (VisibilityScope) -> Unit,
    onSetLikesVisibility: (VisibilityScope) -> Unit,
    onSetReplyVisibility: (ReplyScope) -> Unit,
    onSetPrivateProfile: (Boolean) -> Unit,
    onOpenBlockList: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenEarn: () -> Unit = {},
    onOpenWallet: () -> Unit = {},
    walletBalanceCents: Long = 0L,
    onOpenAuth: (AuthSheetTab) -> Unit,
    onOpenPhoneLink: () -> Unit,
    onOpenEditProfile: () -> Unit,
    onRemoveVerification: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val privacy = state.currentUser?.privacy ?: PrivacySettings()
    var activePicker by remember { mutableStateOf<VisibilityPickerType?>(null) }
    var showReplyPicker by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        item(key = "settings_title") {
            Column(modifier = Modifier.padding(bottom = 12.dp)) {
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Privacy, safety, preferences, and appearance",
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText
                )
            }
        }

        // PREFERENCES & APPEARANCE (Dark / Light / System)
        item(key = "section_preferences") {
            SettingsSectionLabel(stringResource(R.string.settings_preferences_section))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = stringResource(R.string.settings_appearance),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Switch between light mode, dark mode, or system default.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FlexThemeTokens.colors.mutedText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AppearanceMode.entries.forEach { mode ->
                                val selected = state.preferences.appearanceMode == mode
                                val icon = when (mode) {
                                    AppearanceMode.SYSTEM -> Icons.Outlined.SettingsBrightness
                                    AppearanceMode.LIGHT -> Icons.Outlined.LightMode
                                    AppearanceMode.DARK -> Icons.Outlined.DarkMode
                                }
                                val shortLabel = when (mode) {
                                    AppearanceMode.SYSTEM -> "System"
                                    AppearanceMode.LIGHT -> "Light"
                                    AppearanceMode.DARK -> "Dark"
                                }
                                Surface(
                                    onClick = { onSetAppearanceMode(mode) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("appearance_${mode.name.lowercase()}"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary
                                        else FlexThemeTokens.colors.hairline
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = mode.label,
                                            tint = if (selected) MaterialTheme.colorScheme.primary
                                            else FlexThemeTokens.colors.mutedText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = shortLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsToggleRow(
                        title = "Compact feed density",
                        subtitle = "Show more threads on screen at once",
                        checked = state.preferences.compactDensity,
                        onCheckedChange = onSetCompactDensity,
                        testTag = "toggle_compact_density"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsToggleRow(
                        title = "Preview videos on tabs",
                        subtitle = "Auto-play posted videos in the For You tab",
                        checked = state.preferences.autoPlayMedia,
                        onCheckedChange = onSetAutoPlayMedia,
                        testTag = "toggle_autoplay_media"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsToggleRow(
                        icon = Icons.Outlined.Campaign,
                        title = stringResource(R.string.settings_mailchimp_title),
                        subtitle = stringResource(R.string.settings_mailchimp_subtitle),
                        checked = state.preferences.mailchimpOptedIn,
                        onCheckedChange = onSetMailchimpOptIn,
                        testTag = "toggle_mailchimp"
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // PRIVACY & VISIBILITY
        item(key = "section_privacy") {
            SettingsSectionLabel(stringResource(R.string.settings_privacy_section))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Outlined.Group,
                        title = stringResource(R.string.settings_following_visibility),
                        valueLabel = privacy.followingVisibility.label,
                        onClick = { activePicker = VisibilityPickerType.FOLLOWING },
                        testTag = "setting_following_visibility"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsNavRow(
                        icon = Icons.Outlined.PersonOutline,
                        title = stringResource(R.string.settings_followers_visibility),
                        valueLabel = privacy.followersVisibility.label,
                        onClick = { activePicker = VisibilityPickerType.FOLLOWERS },
                        testTag = "setting_followers_visibility"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsNavRow(
                        icon = Icons.Outlined.FavoriteBorder,
                        title = stringResource(R.string.settings_likes_visibility),
                        valueLabel = privacy.likesVisibility.label,
                        onClick = { activePicker = VisibilityPickerType.LIKES },
                        testTag = "setting_likes_visibility"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsNavRow(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        title = stringResource(R.string.settings_reply_visibility),
                        valueLabel = privacy.replyVisibility.label,
                        onClick = { showReplyPicker = true },
                        testTag = "setting_reply_visibility"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsToggleRow(
                        icon = Icons.Outlined.Lock,
                        title = "Private profile",
                        subtitle = "Approve new followers before they view your threads",
                        checked = privacy.isPrivateProfile,
                        onCheckedChange = onSetPrivateProfile,
                        testTag = "toggle_private_profile"
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // SAFETY & MODERATION (Block List & Reports)
        item(key = "section_safety") {
            SettingsSectionLabel(stringResource(R.string.settings_safety_section))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Outlined.Block,
                        title = stringResource(R.string.settings_block_list),
                        valueLabel = "${state.blockedUsers.size} blocked",
                        onClick = onOpenBlockList,
                        testTag = "setting_block_list"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsNavRow(
                        icon = Icons.Outlined.Flag,
                        title = stringResource(R.string.settings_reports),
                        valueLabel = "${state.reports.size} submitted",
                        onClick = onOpenReports,
                        testTag = "setting_reports"
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // EARN & EFFECTS (Monetization & Wallet)
        item(key = "section_earn") {
            SettingsSectionLabel("Earn")
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    SettingsNavRow(
                        icon = Icons.Outlined.CardGiftcard,
                        title = "Earn & Effects",
                        valueLabel = "Monetization toggles, eligibility & limits",
                        onClick = onOpenEarn,
                        testTag = "setting_earn_effects"
                    )
                    HairlineDivider(modifier = Modifier.padding(horizontal = 14.dp))
                    SettingsNavRow(
                        icon = Icons.Outlined.AccountBalanceWallet,
                        title = "Wallet",
                        valueLabel = "${EffectsMoneyMath.formatUsdCents(walletBalanceCents)} available · Top up or withdraw",
                        onClick = onOpenWallet,
                        testTag = "setting_wallet"
                    )
                }
            }
            Spacer(modifier = Modifier.height(18.dp))
        }

        // ACCOUNT (Username, Bio, Email, Link Phone Number, Verification Status)
        item(key = "section_account") {
            SettingsSectionLabel(stringResource(R.string.settings_account_section))
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (state.currentUser != null) {
                        val user = state.currentUser
                        SettingsNavRow(
                            icon = Icons.Outlined.PersonOutline,
                            title = "Profile, name & bio",
                            valueLabel = "@${user.handle} · ${user.bio.ifBlank { "Tap to edit" }}",
                            onClick = onOpenEditProfile,
                            testTag = "setting_edit_username_bio"
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.Campaign,
                            title = "Email address",
                            valueLabel = user.email ?: "No email linked",
                            onClick = onOpenEditProfile,
                            testTag = "setting_edit_email_phone"
                        )
                        SettingsNavRow(
                            icon = Icons.Outlined.Sms,
                            title = stringResource(R.string.settings_twilio_title),
                            valueLabel = when {
                                user.phoneVerified && !user.phoneE164.isNullOrBlank() -> "${user.phoneE164} · Verified"
                                !user.phoneE164.isNullOrBlank() -> "${user.phoneE164} · Unverified (tap to verify)"
                                else -> "Not linked · Tap to add"
                            },
                            onClick = onOpenPhoneLink,
                            testTag = "setting_twilio_verify"
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Verification status", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = when {
                                        user.phoneVerified -> "Phone & account verified"
                                        user.isVerified -> "Verified badge active"
                                        else -> "Not verified"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FlexThemeTokens.colors.mutedText
                                )
                            }
                            if (user.isVerified || user.phoneVerified) {
                                TextButton(
                                    onClick = onRemoveVerification,
                                    modifier = Modifier.testTag("settings_remove_verification_button")
                                ) {
                                    Text("Remove", color = FlexThemeTokens.colors.dangerCrimson)
                                }
                            } else {
                                TextButton(onClick = onOpenPhoneLink) {
                                    Text("Verify")
                                }
                            }
                        }
                    }

                    if (state.currentUser != null) {
                        HairlineDivider()
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("App version", style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
                        Text(AppVersion.CURRENT, style = MaterialTheme.typography.labelLarge)
                    }

                    if (state.isSignedIn) {
                        OutlinedButton(
                            onClick = onSignOut,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_out_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.action_sign_out))
                        }
                    } else {
                        Button(
                            onClick = { onOpenAuth(AuthSheetTab.SIGN_IN) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_sign_in_button")
                        ) {
                            Text("Sign in or sign up")
                        }
                    }
                }
            }
        }

        item(key = "settings_bottom_space") {
            Spacer(modifier = Modifier.height(64.dp))
            VersionFooter()
            Spacer(modifier = Modifier.height(40.dp))
        }
    }

    activePicker?.let { picker ->
        val (title, current) = when (picker) {
            VisibilityPickerType.FOLLOWING -> stringResource(R.string.settings_following_visibility) to privacy.followingVisibility
            VisibilityPickerType.FOLLOWERS -> stringResource(R.string.settings_followers_visibility) to privacy.followersVisibility
            VisibilityPickerType.LIKES -> stringResource(R.string.settings_likes_visibility) to privacy.likesVisibility
        }
        AlertDialog(
            onDismissRequest = { activePicker = null },
            title = { Text(title) },
            text = {
                Column {
                    VisibilityScope.entries.forEach { scope ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (picker) {
                                        VisibilityPickerType.FOLLOWING -> onSetFollowingVisibility(scope)
                                        VisibilityPickerType.FOLLOWERS -> onSetFollowersVisibility(scope)
                                        VisibilityPickerType.LIKES -> onSetLikesVisibility(scope)
                                    }
                                    activePicker = null
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = scope == current, onClick = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(scope.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activePicker = null }) { Text("Close") }
            }
        )
    }

    if (showReplyPicker) {
        AlertDialog(
            onDismissRequest = { showReplyPicker = false },
            title = { Text(stringResource(R.string.settings_reply_visibility)) },
            text = {
                Column {
                    ReplyScope.entries.forEach { scope ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSetReplyVisibility(scope)
                                    showReplyPicker = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = scope == privacy.replyVisibility, onClick = null)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(scope.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReplyPicker = false }) { Text("Close") }
            }
        )
    }
}

private enum class VisibilityPickerType { FOLLOWING, FOLLOWERS, LIKES }

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    valueLabel: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(valueLabel, style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = FlexThemeTokens.colors.mutedText,
            modifier = Modifier.size(14.dp)
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = FlexThemeTokens.colors.mutedText)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
