package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForwardIos
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.EditProfileField
import com.example.data.model.generateUsernameSuggestions
import com.example.data.model.MAX_BIO_WORDS
import com.example.data.model.SocialPlatform
import com.example.data.model.UserProfile
import com.example.data.model.countWords
import com.example.ui.components.FlexAvatar
import com.example.ui.components.HairlineDivider
import com.example.ui.components.socialPlatformIcon
import com.example.ui.theme.FlexThemeTokens

@Composable
fun EditProfileScreen(
    user: UserProfile,
    onBack: () -> Unit,
    onOpenField: (EditProfileField) -> Unit,
    onUpdateAvatar: (Uri?) -> Unit,
    onUpdateBanner: (Uri?) -> Unit,
    onUpdateSocialLink: (SocialPlatform, String) -> Unit,
    onOpenPhoneLink: () -> Unit,
    onRemoveVerification: () -> Unit,
    modifier: Modifier = Modifier
) {
    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUpdateAvatar(uri)
    }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onUpdateBanner(uri)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("edit_profile_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = "Edit profile",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp)
            )
        }
        HairlineDivider()

        // Banner & Avatar Editor Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.surfaceVariant
                        )
                    )
                )
                .clickable {
                    bannerPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }
                .testTag("edit_profile_banner_area")
        ) {
            if (!user.bannerUriString.isNullOrBlank()) {
                AsyncImage(
                    model = user.bannerUriString,
                    contentDescription = stringResource(R.string.cd_profile_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.25f))
                )
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.52f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
            ) {
                IconButton(
                    onClick = {
                        bannerPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("edit_profile_banner_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.cd_edit_banner),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .offset(y = (-38).dp)
                        .size(88.dp)
                        .clickable {
                            avatarPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                        .testTag("edit_profile_avatar_area")
                ) {
                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .align(Alignment.Center)
                            .border(4.dp, MaterialTheme.colorScheme.background, CircleShape)
                            .padding(4.dp)
                    ) {
                        FlexAvatar(
                            avatarRes = user.avatarRes,
                            initials = user.avatarInitials,
                            colorIndex = user.avatarColorIndex,
                            size = 76.dp,
                            avatarUriString = user.avatarUriString
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(2.dp, MaterialTheme.colorScheme.background),
                        modifier = Modifier
                            .size(28.dp)
                            .align(Alignment.BottomEnd)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoCamera,
                                contentDescription = stringResource(R.string.cd_edit_avatar),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!user.avatarUriString.isNullOrBlank()) {
                        TextButton(onClick = { onUpdateAvatar(null) }) {
                            Text("Reset photo")
                        }
                    }
                    if (!user.bannerUriString.isNullOrBlank()) {
                        TextButton(onClick = { onUpdateBanner(null) }) {
                            Text("Reset cover")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .offset(y = (-22).dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        avatarPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("change_photo_button")
                ) {
                    Icon(Icons.Rounded.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Change photo")
                }
                OutlinedButton(
                    onClick = {
                        bannerPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("change_cover_button")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Background")
                }
            }
        }

        // Field Rows — each taps into its own dedicated EditProfileFieldScreen page
        HairlineDivider()

        ProfileFieldRow(
            label = "Name",
            value = user.displayName.ifBlank { "Add your name" },
            isPlaceholder = user.displayName.isBlank(),
            onClick = { onOpenField(EditProfileField.NAME) },
            testTag = "edit_row_name"
        )
        HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

        ProfileFieldRow(
            label = "Username",
            value = "@${user.handle}",
            isPlaceholder = user.handle.isBlank(),
            onClick = { onOpenField(EditProfileField.USERNAME) },
            testTag = "edit_row_username"
        )
        HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

        val bioWords = countWords(user.bio)
        ProfileFieldRow(
            label = "Bio",
            value = user.bio.ifBlank { "Write a short bio (up to $MAX_BIO_WORDS words)" },
            isPlaceholder = user.bio.isBlank(),
            helper = "$bioWords / $MAX_BIO_WORDS words",
            onClick = { onOpenField(EditProfileField.BIO) },
            testTag = "edit_row_bio"
        )
        HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

        ProfileFieldRow(
            label = "Website",
            value = user.website?.ifBlank { null } ?: "Add website",
            isPlaceholder = user.website.isNullOrBlank(),
            onClick = { onOpenField(EditProfileField.WEBSITE) },
            testTag = "edit_row_website"
        )
        HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

        ProfileFieldRow(
            label = "Email",
            value = user.email?.ifBlank { null } ?: "Add email address",
            isPlaceholder = user.email.isNullOrBlank(),
            onClick = { onOpenField(EditProfileField.EMAIL) },
            testTag = "edit_row_email"
        )
        HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

        ProfileFieldRow(
            label = "Phone number",
            value = when {
                user.phoneVerified && !user.phoneE164.isNullOrBlank() -> "${user.phoneE164} · Verified"
                !user.phoneE164.isNullOrBlank() -> "${user.phoneE164} · Unverified"
                else -> "Link phone number"
            },
            isPlaceholder = user.phoneE164.isNullOrBlank(),
            onClick = onOpenPhoneLink,
            testTag = "edit_row_phone"
        )
        HairlineDivider(modifier = Modifier.padding(horizontal = 16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Verification status",
                    style = MaterialTheme.typography.labelMedium,
                    color = FlexThemeTokens.colors.mutedText
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = when {
                        user.phoneVerified -> "Phone & account verified"
                        user.isVerified -> "Verified badge active"
                        else -> "Not verified"
                    },
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            if (user.isVerified || user.phoneVerified) {
                TextButton(
                    onClick = onRemoveVerification,
                    modifier = Modifier.testTag("edit_profile_remove_verification_button")
                ) {
                    Text("Remove", color = FlexThemeTokens.colors.dangerCrimson)
                }
            } else {
                TextButton(onClick = onOpenPhoneLink) {
                    Text("Verify")
                }
            }
        }
        HairlineDivider()

        // Social media links (displayed as clickable icons under followers on Profile)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Social media links",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Added links appear as icons right under your followers count on your profile.",
                style = MaterialTheme.typography.bodySmall,
                color = FlexThemeTokens.colors.mutedText
            )
            SocialPlatform.entries.forEach { platform ->
                var draft by remember(platform, user.socialLinks[platform]) {
                    mutableStateOf(user.socialLinks[platform].orEmpty())
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = socialPlatformIcon(platform),
                        contentDescription = platform.label,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        label = { Text(platform.label) },
                        placeholder = { Text(platform.placeholder) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("social_input_${platform.name.lowercase()}")
                    )
                    TextButton(
                        onClick = { onUpdateSocialLink(platform, draft) },
                        modifier = Modifier.testTag("social_save_${platform.name.lowercase()}")
                    ) {
                        Text("Save")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ProfileFieldRow(
    label: String,
    value: String,
    isPlaceholder: Boolean,
    helper: String? = null,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = FlexThemeTokens.colors.mutedText
                )
                if (!helper.isNullOrBlank()) {
                    Text(
                        text = helper,
                        style = MaterialTheme.typography.labelSmall,
                        color = FlexThemeTokens.colors.mutedText
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isPlaceholder) FlexThemeTokens.colors.mutedText else MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowForwardIos,
            contentDescription = null,
            tint = FlexThemeTokens.colors.mutedText,
            modifier = Modifier.size(14.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditProfileFieldScreen(
    field: EditProfileField,
    user: UserProfile,
    onBack: () -> Unit,
    onSave: (String) -> String?,
    takenHandles: Set<String> = emptySet(),
    onCheckHandleSuggestions: (suspend (String) -> List<String>)? = null,
    modifier: Modifier = Modifier
) {
    val initialValue = remember(field, user) {
        when (field) {
            EditProfileField.NAME -> user.displayName
            EditProfileField.USERNAME -> user.handle
            EditProfileField.BIO -> user.bio
            EditProfileField.EMAIL -> user.email.orEmpty()
            EditProfileField.WEBSITE -> user.website.orEmpty()
        }
    }
    var value by remember(field, initialValue) { mutableStateOf(initialValue) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var usernameSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }

    val normalizedOwnHandle = user.handle.trim().removePrefix("@").lowercase()
    val normalizedCurrent = value.trim().removePrefix("@").lowercase()
    val isLocallyTaken = field == EditProfileField.USERNAME &&
        normalizedCurrent.length >= 3 &&
        normalizedCurrent != normalizedOwnHandle &&
        normalizedCurrent in takenHandles

    LaunchedEffect(field, normalizedCurrent, isLocallyTaken) {
        if (field != EditProfileField.USERNAME || normalizedCurrent.length < 3 || normalizedCurrent == normalizedOwnHandle) {
            usernameSuggestions = emptyList()
            return@LaunchedEffect
        }
        if (isLocallyTaken) {
            usernameSuggestions = generateUsernameSuggestions(normalizedCurrent, takenHandles)
        } else {
            usernameSuggestions = emptyList()
        }
        if (onCheckHandleSuggestions != null) {
            delay(350L)
            val remoteSuggestions = onCheckHandleSuggestions(normalizedCurrent)
            if (remoteSuggestions.isNotEmpty()) {
                usernameSuggestions = remoteSuggestions
                errorMessage = "@$normalizedCurrent is already taken. Try one of these:"
            }
        }
    }

    val wordCount = if (field == EditProfileField.BIO) countWords(value) else 0
    val isOverBioLimit = field == EditProfileField.BIO && wordCount > MAX_BIO_WORDS

    Column(modifier = modifier.fillMaxSize()) {
        // Top bar with Back, Field Title, and Save button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("edit_field_back_button")
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text(
                text = field.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp)
            )
            Button(
                onClick = {
                    val err = onSave(value)
                    if (err != null) {
                        errorMessage = err
                    } else {
                        onBack()
                    }
                },
                enabled = !isOverBioLimit,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .padding(end = 6.dp)
                    .height(48.dp)
                    .testTag("edit_field_save_button")
            ) {
                Text("Save")
            }
        }
        HairlineDivider()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = { next ->
                    value = if (field == EditProfileField.USERNAME) {
                        next.removePrefix("@").lowercase().replace(Regex("[^a-z0-9_]"), "")
                    } else next
                    errorMessage = null
                },
                label = { Text(field.title) },
                prefix = if (field == EditProfileField.USERNAME) {
                    { Text("@") }
                } else null,
                placeholder = {
                    Text(
                        when (field) {
                            EditProfileField.NAME -> "Your display name"
                            EditProfileField.USERNAME -> "username"
                            EditProfileField.BIO -> "Tell people about yourself..."
                            EditProfileField.EMAIL -> "name@example.com"
                            EditProfileField.WEBSITE -> "https://example.com"
                        }
                    )
                },
                singleLine = field != EditProfileField.BIO,
                minLines = if (field == EditProfileField.BIO) 5 else 1,
                maxLines = if (field == EditProfileField.BIO) 10 else 1,
                isError = errorMessage != null || isOverBioLimit,
                shape = RoundedCornerShape(14.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = when (field) {
                        EditProfileField.EMAIL -> KeyboardType.Email
                        EditProfileField.WEBSITE -> KeyboardType.Uri
                        else -> KeyboardType.Text
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_field_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when (field) {
                        EditProfileField.NAME -> "This appears on your profile and posts."
                        EditProfileField.USERNAME -> "Use letters, numbers, and underscores only."
                        EditProfileField.BIO -> "Keep your bio within $MAX_BIO_WORDS words."
                        EditProfileField.EMAIL -> "Used for account recovery and notifications."
                        EditProfileField.WEBSITE -> "Add a link to share on your profile."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.mutedText,
                    modifier = Modifier.weight(1f)
                )
                if (field == EditProfileField.BIO) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "$wordCount / $MAX_BIO_WORDS words",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isOverBioLimit) FlexThemeTokens.colors.dangerCrimson else FlexThemeTokens.colors.mutedText,
                        modifier = Modifier.testTag("bio_word_count")
                    )
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = FlexThemeTokens.colors.dangerCrimson,
                    modifier = Modifier.testTag("edit_field_error")
                )
            }

            if (field == EditProfileField.USERNAME && usernameSuggestions.isNotEmpty()) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isLocallyTaken && errorMessage.isNullOrBlank()) {
                            "@$normalizedCurrent is already taken. Try one of these:"
                        } else {
                            "Available suggestions:"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = FlexThemeTokens.colors.mutedText
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        usernameSuggestions.forEach { suggestion ->
                            Surface(
                                onClick = {
                                    value = suggestion
                                    errorMessage = null
                                    usernameSuggestions = emptyList()
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("username_suggestion_$suggestion")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Text(
                                        text = "@$suggestion",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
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
