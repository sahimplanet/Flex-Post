package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.FlexPost
import com.example.data.model.UserProfile
import com.example.data.repository.FlexStarterData
import com.example.ui.components.FlexAvatar
import com.example.ui.components.HairlineDivider
import com.example.ui.theme.FlexThemeTokens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeThreadSheet(
    currentUser: UserProfile,
    quotedPost: FlexPost?,
    onDismiss: () -> Unit,
    onOpenVideoComposer: () -> Unit,
    onPublish: (
        parts: List<String>,
        topic: String?,
        mediaUri: Uri?,
        pollQuestion: String?,
        pollOptions: List<String>,
        quotedPost: FlexPost?
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val parts = remember { mutableStateListOf("") }
    var selectedTopic by remember { mutableStateOf("Design") }
    var mediaUri by remember { mutableStateOf<Uri?>(null) }
    var showPoll by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOption1 by remember { mutableStateOf("") }
    var pollOption2 by remember { mutableStateOf("") }
    var pollOption3 by remember { mutableStateOf("") }

    // Zero-permission Android Photo Picker
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) mediaUri = uri
    }

    val canPost = parts.any { it.isNotBlank() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.cd_close))
                }
                Text(
                    text = if (quotedPost != null) "Quote thread" else "New thread",
                    style = MaterialTheme.typography.titleLarge
                )
                Button(
                    onClick = {
                        onPublish(
                            parts.toList(),
                            selectedTopic,
                            mediaUri,
                            if (showPoll) pollQuestion else null,
                            if (showPoll) listOf(pollOption1, pollOption2, pollOption3) else emptyList(),
                            quotedPost
                        )
                    },
                    enabled = canPost,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.testTag("publish_thread_button")
                ) {
                    Text("Post")
                }
            }
            HairlineDivider()
            Spacer(modifier = Modifier.height(12.dp))

            // Multi-part thread composer inputs
            parts.forEachIndexed { index, text ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    FlexAvatar(
                        avatarRes = currentUser.avatarRes,
                        initials = currentUser.avatarInitials,
                        colorIndex = currentUser.avatarColorIndex,
                        size = 38.dp,
                        avatarUriString = currentUser.avatarUriString
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "@${currentUser.handle}" + if (parts.size > 1) " · Part ${index + 1}" else "",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (parts.size > 1) {
                                IconButton(onClick = { parts.removeAt(index) }) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Remove thread part",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = text,
                            onValueChange = { if (it.length <= 500) parts[index] = it },
                            placeholder = {
                                Text(if (index == 0) "Start a thread..." else "Add another note...")
                            },
                            minLines = 2,
                            maxLines = 6,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("compose_part_$index")
                        )
                        Text(
                            text = "${text.length}/500",
                            style = MaterialTheme.typography.labelSmall,
                            color = FlexThemeTokens.colors.mutedText,
                            modifier = Modifier
                                .align(Alignment.End)
                                .padding(top = 4.dp)
                        )
                    }
                }
            }

            if (mediaUri != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    AsyncImage(
                        model = mediaUri,
                        contentDescription = stringResource(R.string.cd_post_image),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }
                TextButton(onClick = { mediaUri = null }) {
                    Text("Remove photo")
                }
            }

            if (showPoll) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Attach Poll", style = MaterialTheme.typography.titleSmall)
                            IconButton(onClick = { showPoll = false }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove poll", modifier = Modifier.size(16.dp))
                            }
                        }
                        OutlinedTextField(
                            value = pollQuestion,
                            onValueChange = { pollQuestion = it },
                            label = { Text("Question") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pollOption1,
                            onValueChange = { pollOption1 = it },
                            label = { Text("Option 1") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pollOption2,
                            onValueChange = { pollOption2 = it },
                            label = { Text("Option 2") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = pollOption3,
                            onValueChange = { pollOption3 = it },
                            label = { Text("Option 3 (optional)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (quotedPost != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, FlexThemeTokens.colors.hairline),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "Quoting @${quotedPost.authorHandle}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = quotedPost.content,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 3
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Topic",
                style = MaterialTheme.typography.labelLarge,
                color = FlexThemeTokens.colors.mutedText
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 6.dp)
            ) {
                items(FlexStarterData.topics.filter { it != "All" }) { topic ->
                    FilterChip(
                        selected = selectedTopic == topic,
                        onClick = { selectedTopic = topic },
                        label = { Text(topic) },
                        shape = RoundedCornerShape(50)
                    )
                }
            }

            // Composer action toolbar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        photoPicker.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier.testTag("compose_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AddPhotoAlternate,
                        contentDescription = stringResource(R.string.cd_pick_photo),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onOpenVideoComposer,
                    modifier = Modifier.testTag("compose_video_studio_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Videocam,
                        contentDescription = "Open video & multi-photo composer",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = { showPoll = !showPoll },
                    modifier = Modifier.testTag("compose_poll_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Poll,
                        contentDescription = "Add poll",
                        tint = if (showPoll) MaterialTheme.colorScheme.primary else FlexThemeTokens.colors.mutedText
                    )
                }
                if (parts.size < 5) {
                    TextButton(
                        onClick = { parts.add("") },
                        modifier = Modifier.testTag("compose_add_part_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add to thread")
                    }
                }
            }
        }
    }
}
