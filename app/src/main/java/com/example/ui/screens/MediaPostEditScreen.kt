package com.example.ui.screens

import android.net.Uri
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.repository.FlexStarterData
import com.example.ui.components.HairlineDivider
import com.example.ui.theme.FlexThemeTokens
import kotlinx.coroutines.launch

private const val MAX_CAPTION_CHARS = 500
private const val MAX_SONG_CHARS = 80
private const val MAX_VIDEO_SECONDS = 30

private val quickSongSuggestions = listOf(
    "Sunset Drive",
    "Chill Lo-Fi",
    "Midnight Synth",
    "Acoustic Morning",
    "City Lights"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MediaPostEditScreen(
    initialMediaUri: Uri,
    initialIsVideo: Boolean,
    isUploading: Boolean,
    uploadError: String?,
    onClearError: () -> Unit,
    onGetVideoDuration: (Uri) -> Int,
    onBack: () -> Unit,
    onPublish: suspend (
        mediaUri: Uri,
        isVideo: Boolean,
        caption: String,
        song: String,
        topic: String?,
        videoDurationSeconds: Int
    ) -> Result<Unit>
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isInspection = LocalInspectionMode.current

    var mediaUri by remember(initialMediaUri) { mutableStateOf(initialMediaUri) }
    var isVideo by remember(initialIsVideo) { mutableStateOf(initialIsVideo) }
    var videoDurationSeconds by remember(initialMediaUri, initialIsVideo) {
        mutableIntStateOf(if (initialIsVideo) onGetVideoDuration(initialMediaUri) else 0)
    }
    var caption by remember { mutableStateOf("") }
    var song by remember { mutableStateOf("") }
    var selectedTopic by remember { mutableStateOf<String?>(null) }

    val durationTooLong = isVideo && videoDurationSeconds > MAX_VIDEO_SECONDS

    BackHandler(enabled = !isUploading, onBack = onBack)

    val replaceMediaPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { picked ->
        if (picked != null) {
            onClearError()
            val mime = runCatching { context.contentResolver.getType(picked) }.getOrNull().orEmpty()
            val pickedIsVideo = mime.startsWith("video/", ignoreCase = true)
            mediaUri = picked
            isVideo = pickedIsVideo
            videoDurationSeconds = if (pickedIsVideo) onGetVideoDuration(picked) else 0
        }
    }

    fun submitPost() {
        if (isUploading || durationTooLong) return
        onClearError()
        scope.launch {
            val result = onPublish(
                mediaUri,
                isVideo,
                caption,
                song,
                selectedTopic,
                videoDurationSeconds
            )
            if (result.isSuccess) {
                onBack()
            }
        }
    }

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
            IconButton(
                onClick = { if (!isUploading) onBack() },
                enabled = !isUploading,
                modifier = Modifier.testTag("media_edit_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back"
                )
            }
            Text(
                text = "New post",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = ::submitPost,
                enabled = !isUploading && !durationTooLong,
                modifier = Modifier
                    .padding(end = 6.dp)
                    .testTag("media_edit_post_button")
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Posting")
                } else {
                    Text("Post")
                }
            }
        }

        if (isUploading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("media_edit_upload_progress")
            )
        } else {
            HairlineDivider()
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (isUploading) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isVideo) "Uploading video to Flex..." else "Uploading photo to Flex...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (!uploadError.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_edit_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = "Upload error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = uploadError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (durationTooLong) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "This video is ${videoDurationSeconds}s long. Videos must be $MAX_VIDEO_SECONDS seconds or shorter.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            // Media Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(if (isVideo) 4f / 3f else 4f / 4f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0F172A))
            ) {
                if (isVideo && !isInspection) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    mp.setVolume(0f, 0f)
                                    start()
                                }
                                setVideoURI(mediaUri)
                            }
                        },
                        update = { view ->
                            if (view.tag != mediaUri.toString()) {
                                view.tag = mediaUri.toString()
                                view.setVideoURI(mediaUri)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AsyncImage(
                        model = mediaUri,
                        contentDescription = if (isVideo) "Selected video preview" else "Selected photo preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                if (isVideo) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Videocam,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = if (videoDurationSeconds > 0) "${videoDurationSeconds}s Video" else "Video",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Surface(
                    onClick = {
                        if (!isUploading) {
                            replaceMediaPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .testTag("media_edit_change_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = "Change media",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Change",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            // Caption Input
            OutlinedTextField(
                value = caption,
                onValueChange = { if (it.length <= MAX_CAPTION_CHARS) caption = it },
                enabled = !isUploading,
                label = { Text("Caption") },
                placeholder = { Text("Write a caption for your post...") },
                supportingText = { Text("${caption.length}/$MAX_CAPTION_CHARS") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("media_edit_caption_input")
            )

            // Song / Music Input
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = song,
                    onValueChange = { if (it.length <= MAX_SONG_CHARS) song = it },
                    enabled = !isUploading,
                    label = { Text("Song or music (optional)") },
                    placeholder = { Text("Add song title & artist...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    trailingIcon = {
                        if (song.isNotEmpty() && !isUploading) {
                            IconButton(onClick = { song = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear song")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("media_edit_song_input")
                )

                Text(
                    text = "Quick music picks",
                    style = MaterialTheme.typography.labelSmall,
                    color = FlexThemeTokens.colors.mutedText
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    quickSongSuggestions.forEach { preset ->
                        val selected = song.equals(preset, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            enabled = !isUploading,
                            onClick = { song = if (selected) "" else preset },
                            label = { Text(preset) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }
            }

            // Optional Topic
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Topic (optional)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = FlexThemeTokens.colors.mutedText
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlexStarterData.topics.filter { it != "All" }.forEach { topic ->
                        FilterChip(
                            selected = selectedTopic == topic,
                            enabled = !isUploading,
                            onClick = { selectedTopic = if (selectedTopic == topic) null else topic },
                            label = { Text(topic) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Button(
                onClick = ::submitPost,
                enabled = !isUploading && !durationTooLong,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("media_edit_submit_bottom")
            ) {
                if (isUploading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(if (isVideo) "Uploading video..." else "Uploading photo...")
                } else {
                    Text(
                        text = if (isVideo) "Post video" else "Post photo",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
