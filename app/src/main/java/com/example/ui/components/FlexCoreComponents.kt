package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.FlexThemeTokens
import com.example.ui.theme.SpaceGroteskFamily

/**
 * Single source of truth for the Flex version footer.
 * Per project versioning rule, increment by 00.96 on every pushed change (e.g., v. 00.00 -> v. 00.96).
 */
object AppVersion {
    const val CURRENT = "v. 06.72"
}

@Composable
fun VersionFooter(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 18.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Flex · ${AppVersion.CURRENT}",
            style = MaterialTheme.typography.labelSmall,
            color = FlexThemeTokens.colors.mutedText.copy(alpha = 0.72f),
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
fun FlexWordmark(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.72f)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = stringResource(R.string.cd_app_logo),
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(18.dp)
            )
        }
        Text(
            text = stringResource(R.string.app_name),
            fontFamily = SpaceGroteskFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            letterSpacing = (-0.7).sp,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun FlexAvatar(
    avatarRes: Int?,
    initials: String,
    colorIndex: Int,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier,
    avatarUriString: String? = null,
    hasActiveStory: Boolean = false,
    storyViewed: Boolean = false
) {
    val avatarContent: @Composable (Dp) -> Unit = { innerSize ->
        if (!avatarUriString.isNullOrBlank()) {
            AsyncImage(
                model = avatarUriString,
                contentDescription = stringResource(R.string.cd_author_avatar),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(innerSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        } else if (avatarRes != null) {
            val previewPainter = if (LocalInspectionMode.current) painterResource(avatarRes) else null
            AsyncImage(
                model = avatarRes,
                contentDescription = stringResource(R.string.cd_author_avatar),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(innerSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
        } else {
            val bg = AvatarPalette[colorIndex.coerceAtLeast(0) % AvatarPalette.size]
            Box(
                modifier = Modifier
                    .size(innerSize)
                    .clip(CircleShape)
                    .background(bg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initials.take(2).uppercase(),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = (innerSize.value * 0.36f).sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = Color.White
                )
            }
        }
    }

    if (hasActiveStory) {
        val ringBrush = if (storyViewed) {
            Brush.linearGradient(
                listOf(
                    FlexThemeTokens.colors.mutedText.copy(alpha = 0.45f),
                    FlexThemeTokens.colors.mutedText.copy(alpha = 0.25f)
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    Color(0xFF00B8D4),
                    Color(0xFF7C4DFF),
                    Color(0xFFFF4081)
                )
            )
        }
        Box(
            modifier = modifier
                .size(size + 6.dp)
                .clip(CircleShape)
                .background(ringBrush)
                .padding(2.5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.background)
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            avatarContent(size - 3.dp)
        }
    } else {
        Box(modifier = modifier, contentAlignment = Alignment.Center) {
            avatarContent(size)
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, size: Dp = 15.dp) {
    Icon(
        imageVector = Icons.Rounded.Verified,
        contentDescription = stringResource(R.string.cd_verified_badge),
        tint = FlexThemeTokens.colors.verifiedCobalt,
        modifier = modifier.size(size)
    )
}

@Composable
fun HairlineDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = FlexThemeTokens.colors.hairline
    )
}


