package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.SocialPlatform

fun socialPlatformIcon(platform: SocialPlatform): ImageVector = when (platform) {
    SocialPlatform.INSTAGRAM -> Icons.Outlined.CameraAlt
    SocialPlatform.X_TWITTER -> Icons.Outlined.AlternateEmail
    SocialPlatform.YOUTUBE -> Icons.Outlined.PlayCircle
    SocialPlatform.TIKTOK -> Icons.Outlined.MusicNote
    SocialPlatform.LINKEDIN -> Icons.Outlined.WorkOutline
    SocialPlatform.GITHUB -> Icons.Outlined.Code
    SocialPlatform.FACEBOOK -> Icons.Outlined.Public
}

fun socialPlatformColor(platform: SocialPlatform): Color = when (platform) {
    SocialPlatform.INSTAGRAM -> Color(0xFFE1306C)
    SocialPlatform.X_TWITTER -> Color(0xFF1F2937)
    SocialPlatform.YOUTUBE -> Color(0xFFFF0000)
    SocialPlatform.TIKTOK -> Color(0xFF0099AA)
    SocialPlatform.LINKEDIN -> Color(0xFF0A66C2)
    SocialPlatform.GITHUB -> Color(0xFF374151)
    SocialPlatform.FACEBOOK -> Color(0xFF1877F2)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SocialLinksIconRow(
    socialLinks: Map<SocialPlatform, String>,
    modifier: Modifier = Modifier
) {
    val active = socialLinks.entries.filter { it.value.isNotBlank() }
    if (active.isEmpty()) return
    val context = LocalContext.current

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        active.forEach { (platform, rawValue) ->
            val accent = socialPlatformColor(platform)
            IconButton(
                onClick = {
                    val url = platform.resolveUrl(rawValue)
                    runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    }
                },
                modifier = Modifier.testTag("social_link_${platform.name.lowercase()}")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = socialPlatformIcon(platform),
                        contentDescription = "${platform.label}: $rawValue",
                        tint = if (platform == SocialPlatform.X_TWITTER || platform == SocialPlatform.GITHUB) {
                            MaterialTheme.colorScheme.onBackground
                        } else accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
