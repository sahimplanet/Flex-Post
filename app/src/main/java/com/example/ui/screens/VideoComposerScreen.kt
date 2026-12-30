package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GifBox
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.EditedPhotoItem
import com.example.data.model.VideoPostSettings
import com.example.data.model.VisibilityScope
import com.example.data.repository.FlexStarterData
import com.example.ui.components.HairlineDivider
import com.example.ui.theme.FlexThemeTokens
import java.util.UUID

private const val MAX_PHOTOS = 10
private const val MAX_VIDEO_SECONDS = 30

private val editorTextColors = listOf(
    Color.White,
    Color(0xFF12103A),
    Color(0xFF2A1FD6),
    Color(0xFFD4FF3A),
    Color(0xFFFF5DA2),
    Color(0xFF6A5CFF)
)

private val editorFilters = listOf("Original", "Vivid", "Mono", "Warm", "Cool")
private val editorStickers = listOf("🔥", "✨", "💙", "🎬", "📸", "🎉", "💯", "🙌")
private val editorGifBadges = listOf("TRENDING", "LIVE", "VIBES", "BTS", "NEW")

fun filterColorFilter(filterName: String): ColorFilter? = when (filterName) {
    "Mono" -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    "Vivid" -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.45f) })
    "Warm" -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                1.08f, 0f, 0f, 0f, 12f,
                0f, 1.0f, 0f, 0f, 4f,
                0f, 0f, 0.88f, 0f, -6f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    "Cool" -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.90f, 0f, 0f, 0f, -4f,
                0f, 1.0f, 0f, 0f, 4f,
                0f, 0f, 1.12f, 0f, 12f,
                0f, 0f, 0f, 1f, 0f
            )
        )
    )
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VideoComposerScreen(
    onBack: () -> Unit,
    onGetVideoDuration: (Uri) -> Int,
    onPublish: (
        description: String,
        topic: String?,
        editedPhotos: List<EditedPhotoItem>,
        videoUri: Uri?,
        videoDurationSeconds: Int,
        settings: VideoPostSettings
    ) -> Boolean
) {
    BackHandler(onBack = onBack)

    var description by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf("Creators") }
    var selectedPrivacy by remember { mutableStateOf(VisibilityScope.EVERYONE) }
    var allowCollaboration by remember { mutableStateOf(true) }
    var collaboratorHandle by remember { mutableStateOf("") }
    var allowAds by remember { mutableStateOf(false) }
    var paidPartnership by remember { mutableStateOf(false) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoDuration by remember { mutableIntStateOf(0) }
    var videoError by remember { mutableStateOf<String?>(null) }
    val photos = remember { mutableStateListOf<EditedPhotoItem>() }
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    val multiPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_PHOTOS)
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val remaining = (MAX_PHOTOS - photos.size).coerceAtLeast(0)
        uris.take(remaining).forEach { uri ->
            photos.add(
                EditedPhotoItem(
                    id = "ep_${UUID.randomUUID().toString().take(8)}",
                    uriString = uri.toString()
                )
            )
        }
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val duration = onGetVideoDuration(uri)
        if (duration > MAX_VIDEO_SECONDS) {
            selectedVideoUri = null
            selectedVideoDuration = 0
            videoError = "That video is ${duration}s long. Flex videos must be 30 seconds or shorter."
        } else {
            selectedVideoUri = uri
            selectedVideoDuration = if (duration > 0) duration else 15
            videoError = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("video_composer_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = "New Video / Media Post",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = {
                    val ok = onPublish(
                        description,
                        selectedTopic,
                        photos.toList(),
                        selectedVideoUri,
                        selectedVideoDuration,
                        VideoPostSettings(
                            privacy = selectedPrivacy,
                            allowCollaboration = allowCollaboration,
                            collaboratorHandle = collaboratorHandle,
                            allowAds = allowAds,
                            paidPartnershipDisclosure = paidPartnership
                        )
                    )
                    if (ok) onBack()
                },
                enabled = description.isNotBlank() || photos.isNotEmpty() || selectedVideoUri != null,
                modifier = Modifier
                    .padding(end = 4.dp)
                    .testTag("video_composer_publish")
            ) {
                Text("Post")
            }
        }
        HairlineDivider()

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Media Picker actions
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Media",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            multiPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = photos.size < MAX_PHOTOS,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_composer_add_photos")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Photos (${photos.size}/$MAX_PHOTOS)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = {
                            videoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("video_composer_add_video")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (selectedVideoUri != null) "Change (30s)" else "Video (≤30s)",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                videoError?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                selectedVideoUri?.let { vUri ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Video selected",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Video attached (${selectedVideoDuration}s / ${MAX_VIDEO_SECONDS}s max)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = vUri.lastPathSegment ?: "Selected clip",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FlexThemeTokens.colors.mutedText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    selectedVideoUri = null
                                    selectedVideoDuration = 0
                                }
                            ) {
                                Icon(Icons.Outlined.Close, contentDescription = "Remove video")
                            }
                        }
                    }
                }

                if (photos.isNotEmpty()) {
                    Text(
                        text = "Tap any photo to edit text, stickers, GIF badge, filters, or rotate.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FlexThemeTokens.colors.mutedText
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        itemsIndexed(photos, key = { _, item -> item.id }) { idx, item ->
                            Box(
                                modifier = Modifier
                                    .size(116.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.dp, FlexThemeTokens.colors.hairline, RoundedCornerShape(14.dp))
                                    .clickable { editingIndex = idx }
                            ) {
                                AsyncImage(
                                    model = item.uriString,
                                    contentDescription = "Selected photo ${idx + 1}",
                                    contentScale = ContentScale.Crop,
                                    colorFilter = filterColorFilter(item.filterName),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = item.rotationDegrees.toFloat() }
                                )
                                if (item.overlayText.isNotBlank()) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.5f))
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.overlayText,
                                            color = editorTextColors.getOrElse(item.textColorIndex) { Color.White },
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (item.gifBadge != null) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primary,
                                        shape = RoundedCornerShape(6.dp),
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = item.gifBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (item.stickers.isNotEmpty()) {
                                    Text(
                                        text = item.stickers.joinToString(""),
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                    )
                                }
                                IconButton(
                                    onClick = { photos.removeAt(idx) },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Remove photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color.Black.copy(alpha = 0.6f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = "Edit photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Description
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                placeholder = { Text("Write a caption, add #hashtags, or mention creators...") },
                minLines = 3,
                maxLines = 6,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_composer_description")
            )

            // Topic chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Topic",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlexStarterData.topics.filter { it != "All" }.forEach { topic ->
                        FilterChip(
                            selected = selectedTopic == topic,
                            onClick = { selectedTopic = topic },
                            label = { Text(topic) }
                        )
                    }
                }
            }

            HairlineDivider()

            // Privacy Settings
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Privacy", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VisibilityScope.entries.forEach { scope ->
                        FilterChip(
                            selected = selectedPrivacy == scope,
                            onClick = { selectedPrivacy = scope },
                            label = { Text(scope.label) }
                        )
                    }
                }
            }

            // Collaboration Settings
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Group, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Collaboration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Allow duets, remixes, and co-creator tags",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                        Switch(
                            checked = allowCollaboration,
                            onCheckedChange = { allowCollaboration = it },
                            modifier = Modifier.testTag("video_composer_collab_switch")
                        )
                    }
                    if (allowCollaboration) {
                        OutlinedTextField(
                            value = collaboratorHandle,
                            onValueChange = { collaboratorHandle = it },
                            label = { Text("Tag collaborator (optional)") },
                            placeholder = { Text("@username") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Ads Settings (strictly post metadata / disclosure — no ad SDKs)
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ads & promotion settings", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "Controls post promotion and sponsorship disclosures",
                                style = MaterialTheme.typography.bodySmall,
                                color = FlexThemeTokens.colors.mutedText
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Allow brand promotion",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = allowAds,
                            onCheckedChange = { allowAds = it },
                            modifier = Modifier.testTag("video_composer_ads_switch")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Paid partnership disclosure label",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = paidPartnership,
                            onCheckedChange = { paidPartnership = it },
                            modifier = Modifier.testTag("video_composer_paid_switch")
                        )
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    editingIndex?.let { idx ->
        if (idx in photos.indices) {
            PhotoEditorDialog(
                item = photos[idx],
                onDismiss = { editingIndex = null },
                onSave = { updated ->
                    photos[idx] = updated
                    editingIndex = null
                }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PhotoEditorDialog(
    item: EditedPhotoItem,
    onDismiss: () -> Unit,
    onSave: (EditedPhotoItem) -> Unit
) {
    var filterName by remember { mutableStateOf(item.filterName) }
    var overlayText by remember { mutableStateOf(item.overlayText) }
    var textColorIndex by remember { mutableIntStateOf(item.textColorIndex) }
    val stickers = remember { mutableStateListOf<String>().apply { addAll(item.stickers) } }
    var gifBadge by remember { mutableStateOf(item.gifBadge) }
    var rotation by remember { mutableIntStateOf(item.rotationDegrees) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onDismiss) { Text("Cancel") }
                Text(
                    text = "Edit photo",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { rotation = (rotation + 90) % 360 }) {
                    Icon(Icons.Outlined.RotateRight, contentDescription = "Rotate 90 degrees")
                }
                Button(
                    onClick = {
                        onSave(
                            item.copy(
                                filterName = filterName,
                                overlayText = overlayText.trim(),
                                textColorIndex = textColorIndex,
                                stickers = stickers.toList(),
                                gifBadge = gifBadge,
                                rotationDegrees = rotation
                            )
                        )
                    }
                ) {
                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Apply")
                }
            }

            // Live preview canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = item.uriString,
                    contentDescription = "Editing photo preview",
                    contentScale = ContentScale.Crop,
                    colorFilter = filterColorFilter(filterName),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { rotationZ = rotation.toFloat() }
                )
                if (gifBadge != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                    ) {
                        Text(
                            text = "GIF · $gifBadge",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (stickers.isNotEmpty()) {
                    Text(
                        text = stickers.joinToString(" "),
                        style = MaterialTheme.typography.headlineLarge,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(12.dp)
                    )
                }
                if (overlayText.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(16.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.55f))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = overlayText,
                            color = editorTextColors.getOrElse(textColorIndex) { Color.White },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Text tool
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.TextFields, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Text overlay", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    OutlinedTextField(
                        value = overlayText,
                        onValueChange = { overlayText = it.take(60) },
                        placeholder = { Text("Add a caption on top of your photo...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        editorTextColors.forEachIndexed { idx, color ->
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (textColorIndex == idx) 3.dp else 1.dp,
                                        color = if (textColorIndex == idx) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { textColorIndex = idx }
                            )
                        }
                    }
                }

                // Filters
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Filter", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        editorFilters.forEach { f ->
                            FilterChip(
                                selected = filterName == f,
                                onClick = { filterName = f },
                                label = { Text(f) }
                            )
                        }
                    }
                }

                // Stickers
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.SentimentSatisfied, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Stickers", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        editorStickers.forEach { emoji ->
                            val selected = emoji in stickers
                            FilterChip(
                                selected = selected,
                                onClick = { if (selected) stickers.remove(emoji) else if (stickers.size < 4) stickers.add(emoji) },
                                label = { Text(emoji) }
                            )
                        }
                    }
                }

                // GIF badge picker
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Rounded.GifBox, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("GIF badge", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        editorGifBadges.forEach { badge ->
                            FilterChip(
                                selected = gifBadge == badge,
                                onClick = { gifBadge = if (gifBadge == badge) null else badge },
                                label = { Text(badge) }
                            )
                        }
                    }
                }
            }
        }
    }
}
