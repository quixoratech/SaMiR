package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.core.MediaCompression
import com.example.core.VoiceAudioManager
import com.example.data.model.ContactEntry
import com.example.data.model.StatusStory
import com.example.data.model.UserPublic
import com.example.ui.components.AudioWaveformBar
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar
import com.example.ui.components.StatusRingState
import com.example.ui.theme.CoralRed
import com.example.viewmodel.UiState
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class AuthorStatusGroup(
    val authorUid: String,
    val authorName: String,
    val authorAvatarColor: Long,
    val stories: List<StatusStory>,
    val hasUnseen: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoriesScreen(
    statusesState: UiState<List<StatusStory>>,
    currentUser: UserPublic?,
    contacts: List<ContactEntry>,
    currentUserId: String,
    onPublishText: (text: String, caption: String, bgHex: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onPublishImage: (uri: Uri, caption: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onPublishVoice: (base64Audio: String, durationSec: Int, caption: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onMarkViewed: (StatusStory) -> Unit,
    onReact: (StatusStory, String) -> Unit,
    onArchive: (String, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    onReplyToStatus: (StatusStory, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val voiceManager = remember { VoiceAudioManager(context.applicationContext) }
    DisposableEffect(Unit) {
        onDispose { voiceManager.stopPlayback(); voiceManager.stopRecordingAndDiscard() }
    }

    var composerInitialMode by remember { mutableStateOf<String?>(null) }
    var activeGroupQueue by remember { mutableStateOf<List<AuthorStatusGroup>>(emptyList()) }
    var activeGroupIndex by remember { mutableIntStateOf(0) }
    var activeStoryIndex by remember { mutableIntStateOf(0) }
    var showArchivedOnly by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = { composerInitialMode = "voice" },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = CoralRed,
                    modifier = Modifier.testTag("add_voice_story_fab")
                ) {
                    Icon(Icons.Default.Mic, contentDescription = "Post Voice Status")
                }
                FloatingActionButton(
                    onClick = { composerInitialMode = "text" },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("add_story_fab")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Post 24h Status")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Status", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Red ring indicates uploaded 24h status",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                FilterChip(
                    selected = showArchivedOnly,
                    onClick = { showArchivedOnly = !showArchivedOnly },
                    leadingIcon = { Icon(Icons.Default.Archive, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Archive") }
                )
            }

            when (statusesState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(statusesState.message, color = MaterialTheme.colorScheme.error)
                }
                is UiState.Success -> {
                    val filtered = statusesState.data.filter { if (showArchivedOnly) it.archived else !it.archived }
                    val myStatuses = filtered.filter { it.authorUid == currentUserId }
                        .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                    val peerGroups = remember(filtered, currentUserId) {
                        filtered.filter { it.authorUid != currentUserId }
                            .groupBy { it.authorUid }
                            .map { (uid, list) ->
                                val sorted = list.sortedBy { it.createdAt?.toDate()?.time ?: 0L }
                                val first = sorted.first()
                                val hasUnseen = sorted.any { currentUserId !in it.viewerUids }
                                AuthorStatusGroup(
                                    authorUid = uid,
                                    authorName = first.authorName,
                                    authorAvatarColor = first.authorAvatarColor,
                                    stories = sorted,
                                    hasUnseen = hasUnseen
                                )
                            }
                            .sortedByDescending { it.hasUnseen }
                    }
                    val recentPeers = peerGroups.filter { it.hasUnseen }
                    val viewedPeers = peerGroups.filter { !it.hasUnseen }

                    fun openAuthorGroup(queue: List<AuthorStatusGroup>, groupIdx: Int) {
                        val grp = queue.getOrNull(groupIdx) ?: return
                        val firstUnseenIdx = grp.stories.indexOfFirst {
                            it.authorUid != currentUserId && currentUserId !in it.viewerUids
                        }.coerceAtLeast(0)
                        activeGroupQueue = queue
                        activeGroupIndex = groupIdx
                        activeStoryIndex = firstUnseenIdx
                    }

                    // Horizontal Status Ring Strip (always shows My Status + uploaded friend rings)
                    if (!showArchivedOnly) {
                        LazyRow(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            item {
                                val myRingState = if (myStatuses.isNotEmpty()) StatusRingState.MINE else StatusRingState.NONE
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable {
                                            if (myStatuses.isNotEmpty()) {
                                                val myGroup = AuthorStatusGroup(
                                                    authorUid = currentUserId,
                                                    authorName = currentUser?.displayName ?: "My Status",
                                                    authorAvatarColor = currentUser?.avatarColor ?: 0L,
                                                    stories = myStatuses,
                                                    hasUnseen = false
                                                )
                                                openAuthorGroup(listOf(myGroup), 0)
                                            } else {
                                                composerInitialMode = "text"
                                            }
                                        }
                                        .testTag("my_status_ring")
                                ) {
                                    Box(contentAlignment = Alignment.BottomEnd) {
                                        SaMiRAvatar(
                                            name = currentUser?.displayName ?: "You",
                                            colorIndex = currentUser?.avatarColor ?: 0L,
                                            size = 64.dp,
                                            statusRingState = myRingState,
                                            statusRingSegments = myStatuses.size.coerceAtLeast(1)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(22.dp)
                                                .clip(CircleShape)
                                                .background(if (myStatuses.isNotEmpty()) CoralRed else MaterialTheme.colorScheme.primary)
                                                .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                                                .clickable { composerInitialMode = "text" },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                Icons.Default.Add,
                                                contentDescription = "Add Status",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "My Status",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (myStatuses.isNotEmpty()) CoralRed else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            items(peerGroups, key = { it.authorUid }) { grp ->
                                val idx = peerGroups.indexOf(grp)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable { openAuthorGroup(peerGroups, idx) }
                                        .testTag("story_ring_${grp.authorUid}")
                                ) {
                                    SaMiRAvatar(
                                        name = grp.authorName,
                                        colorIndex = grp.authorAvatarColor,
                                        size = 64.dp,
                                        statusRingState = if (grp.hasUnseen) StatusRingState.UNSEEN else StatusRingState.SEEN,
                                        statusRingSegments = grp.stories.size
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = grp.authorName.substringBefore(" "),
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))

                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 96.dp)
                    ) {
                        // My Status WhatsApp Card
                        item {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("my_status_card"),
                                onClick = {
                                    if (myStatuses.isNotEmpty()) {
                                        val myGroup = AuthorStatusGroup(
                                            authorUid = currentUserId,
                                            authorName = currentUser?.displayName ?: "My Status",
                                            authorAvatarColor = currentUser?.avatarColor ?: 0L,
                                            stories = myStatuses,
                                            hasUnseen = false
                                        )
                                        openAuthorGroup(listOf(myGroup), 0)
                                    } else {
                                        composerInitialMode = "text"
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    SaMiRAvatar(
                                        name = currentUser?.displayName ?: "My Status",
                                        colorIndex = currentUser?.avatarColor ?: 0L,
                                        size = 52.dp,
                                        statusRingState = if (myStatuses.isNotEmpty()) StatusRingState.MINE else StatusRingState.NONE,
                                        statusRingSegments = myStatuses.size.coerceAtLeast(1)
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (showArchivedOnly) "My Archived Statuses" else "My Status",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        val latest = myStatuses.lastOrNull()
                                        Text(
                                            text = if (latest == null) {
                                                "Tap to share a text, photo, or voice update"
                                            } else {
                                                "${myStatuses.size} update(s) • ${formatStatusTime(latest.createdAt?.toDate()?.time)}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (myStatuses.isNotEmpty()) CoralRed else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { composerInitialMode = "photo" },
                                        modifier = Modifier.testTag("quick_photo_status_button")
                                    ) {
                                        Icon(Icons.Default.AddPhotoAlternate, "Photo Status", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }

                        if (recentPeers.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Recent updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = CoralRed,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            items(recentPeers, key = { "recent_${it.authorUid}" }) { grp ->
                                val idx = peerGroups.indexOf(grp)
                                StatusAuthorRow(
                                    group = grp,
                                    ringState = StatusRingState.UNSEEN,
                                    onClick = { openAuthorGroup(peerGroups, idx) }
                                )
                            }
                        }

                        if (viewedPeers.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Viewed updates",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
                                )
                            }
                            items(viewedPeers, key = { "viewed_${it.authorUid}" }) { grp ->
                                val idx = peerGroups.indexOf(grp)
                                StatusAuthorRow(
                                    group = grp,
                                    ringState = StatusRingState.SEEN,
                                    onClick = { openAuthorGroup(peerGroups, idx) }
                                )
                            }
                        }

                        if (peerGroups.isEmpty() && myStatuses.isEmpty()) {
                            item {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            if (showArchivedOnly) "No archived statuses" else "No active 24h statuses yet",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "Post a text, photo, or voice status — friends see a red circle ring until viewed.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center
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

    // Composer Dialog (Text / Photo / Voice)
    if (composerInitialMode != null) {
        StatusComposerDialog(
            initialMode = composerInitialMode!!,
            contacts = contacts,
            voiceManager = voiceManager,
            onDismiss = {
                voiceManager.stopRecordingAndDiscard()
                composerInitialMode = null
            },
            onPublishText = { text, caption, bgHex, priv, aud ->
                onPublishText(text, caption, bgHex, priv, aud)
                composerInitialMode = null
            },
            onPublishImage = { uri, caption, priv, aud ->
                onPublishImage(uri, caption, priv, aud)
                composerInitialMode = null
            },
            onPublishVoice = { b64, dur, caption, priv, aud ->
                onPublishVoice(b64, dur, caption, priv, aud)
                composerInitialMode = null
            }
        )
    }

    // Full-screen WhatsApp-style Multi-Story Viewer
    val currentGroup = activeGroupQueue.getOrNull(activeGroupIndex)
    val currentStory = currentGroup?.stories?.getOrNull(activeStoryIndex)
    if (currentGroup != null && currentStory != null) {
        MultiStoryViewerDialog(
            group = currentGroup,
            storyIndex = activeStoryIndex,
            currentUserId = currentUserId,
            contacts = contacts,
            voiceManager = voiceManager,
            onMarkViewed = onMarkViewed,
            onNext = {
                if (activeStoryIndex < currentGroup.stories.lastIndex) {
                    activeStoryIndex += 1
                } else if (activeGroupIndex < activeGroupQueue.lastIndex) {
                    activeGroupIndex += 1
                    activeStoryIndex = 0
                } else {
                    activeGroupQueue = emptyList()
                }
            },
            onPrev = {
                if (activeStoryIndex > 0) {
                    activeStoryIndex -= 1
                } else if (activeGroupIndex > 0) {
                    activeGroupIndex -= 1
                    activeStoryIndex = (activeGroupQueue[activeGroupIndex].stories.lastIndex).coerceAtLeast(0)
                }
            },
            onClose = {
                voiceManager.stopPlayback()
                activeGroupQueue = emptyList()
            },
            onReact = onReact,
            onReply = { text -> onReplyToStatus(currentStory, text) },
            onArchive = { archive ->
                onArchive(currentStory.id, archive)
                activeGroupQueue = emptyList()
            },
            onDelete = {
                onDelete(currentStory.id)
                activeGroupQueue = emptyList()
            }
        )
    }
}

@Composable
private fun StatusAuthorRow(
    group: AuthorStatusGroup,
    ringState: StatusRingState,
    onClick: () -> Unit
) {
    val latest = group.stories.last()
    val preview = when (latest.type) {
        "voice" -> "Voice status"
        "image" -> latest.caption?.takeIf { it.isNotBlank() } ?: "Photo status"
        else -> latest.caption?.takeIf { it.isNotBlank() } ?: latest.textContent.orEmpty()
    }
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("status_author_${group.authorUid}"),
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SaMiRAvatar(
                name = group.authorName,
                colorIndex = group.authorAvatarColor,
                size = 50.dp,
                statusRingState = ringState,
                statusRingSegments = group.stories.size
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(group.authorName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "${group.stories.size} status • $preview",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = formatStatusTime(latest.createdAt?.toDate()?.time),
                style = MaterialTheme.typography.labelSmall,
                color = if (ringState == StatusRingState.UNSEEN) CoralRed else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusComposerDialog(
    initialMode: String,
    contacts: List<ContactEntry>,
    voiceManager: VoiceAudioManager,
    onDismiss: () -> Unit,
    onPublishText: (text: String, caption: String, bgHex: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onPublishImage: (uri: Uri, caption: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onPublishVoice: (base64Audio: String, durationSec: Int, caption: String, privacyMode: String, audienceUids: List<String>) -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(initialMode) }
    var textBody by remember { mutableStateOf("") }
    var caption by remember { mutableStateOf("") }
    var bgHex by remember { mutableStateOf("#10B981") }
    var privacyMode by remember { mutableStateOf("all") }
    var pickedUids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableIntStateOf(0) }
    var encodedVoice by remember { mutableStateOf<Pair<String, Int>?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedImageUri = uri
            mode = "photo"
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && voiceManager.startRecording()) {
            isRecording = true
            recordSec = 0
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(1000L)
            recordSec += 1
            if (recordSec >= 30) {
                isRecording = false
                encodedVoice = voiceManager.stopRecordingAndEncode()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create 24h Status") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = mode == "text", onClick = { mode = "text" }, label = { Text("Text") })
                    FilterChip(selected = mode == "photo", onClick = { mode = "photo" }, label = { Text("Photo") })
                    FilterChip(selected = mode == "voice", onClick = { mode = "voice" }, label = { Text("Voice") })
                }

                when (mode) {
                    "photo" -> {
                        OutlinedButton(
                            onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AddPhotoAlternate, null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (selectedImageUri != null) "Photo ready (tap to change)" else "Choose Photo")
                        }
                    }
                    "voice" -> {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = if (isRecording) CoralRed else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = when {
                                            isRecording -> "Recording ${recordSec}s / 30s"
                                            encodedVoice != null -> "Voice recorded (${encodedVoice!!.second}s)"
                                            else -> "Tap mic to record (max 30s)"
                                        },
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (isRecording) {
                                            isRecording = false
                                            encodedVoice = voiceManager.stopRecordingAndEncode()
                                        } else {
                                            val hasMic = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (hasMic) {
                                                if (voiceManager.startRecording()) {
                                                    isRecording = true
                                                    recordSec = 0
                                                }
                                            } else {
                                                micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("voice_status_record_button")
                                ) {
                                    Icon(
                                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                                        contentDescription = if (isRecording) "Stop Recording" else "Record Voice Status",
                                        tint = if (isRecording) CoralRed else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    else -> {
                        OutlinedTextField(
                            value = textBody,
                            onValueChange = { textBody = it },
                            label = { Text("Share an update...") },
                            minLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_text_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                "#10B981" to "Emerald",
                                "#EF4444" to "Crimson",
                                "#06B6D4" to "Cyan",
                                "#6366F1" to "Indigo"
                            ).forEach { (hex, label) ->
                                FilterChip(
                                    selected = bgHex == hex,
                                    onClick = { bgHex = hex },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    label = { Text("Caption (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Who can view:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("all" to "My Contacts", "only" to "Only Share", "except" to "Hide From").forEach { (m, label) ->
                        FilterChip(selected = privacyMode == m, onClick = { privacyMode = m }, label = { Text(label) })
                    }
                }
                if (privacyMode != "all" && contacts.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(contacts) { c ->
                            FilterChip(
                                selected = c.contactUid in pickedUids,
                                onClick = {
                                    pickedUids = if (c.contactUid in pickedUids) pickedUids - c.contactUid else pickedUids + c.contactUid
                                },
                                label = { Text(c.displayName) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val allContactIds = contacts.map { it.contactUid }
                    val audience = when (privacyMode) {
                        "only" -> pickedUids.toList()
                        "except" -> allContactIds.filter { it !in pickedUids }
                        else -> allContactIds
                    }
                    when (mode) {
                        "photo" -> selectedImageUri?.let { onPublishImage(it, caption, privacyMode, audience) }
                        "voice" -> encodedVoice?.let { (b64, dur) ->
                            onPublishVoice(b64, dur, caption, privacyMode, audience)
                        }
                        else -> if (textBody.isNotBlank()) onPublishText(textBody, caption, bgHex, privacyMode, audience)
                    }
                },
                enabled = when (mode) {
                    "photo" -> selectedImageUri != null
                    "voice" -> encodedVoice != null && !isRecording
                    else -> textBody.isNotBlank()
                },
                modifier = Modifier.testTag("publish_story_button")
            ) { Text("Publish") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MultiStoryViewerDialog(
    group: AuthorStatusGroup,
    storyIndex: Int,
    currentUserId: String,
    contacts: List<ContactEntry>,
    voiceManager: VoiceAudioManager,
    onMarkViewed: (StatusStory) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onClose: () -> Unit,
    onReact: (StatusStory, String) -> Unit,
    onReply: (String) -> Unit,
    onArchive: (Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val story = group.stories.getOrNull(storyIndex) ?: return
    val context = LocalContext.current
    val bgColor = runCatching { Color(android.graphics.Color.parseColor(story.bgColorHex ?: "#090C10")) }
        .getOrDefault(MaterialTheme.colorScheme.background)
    val bitmap = remember(story.id, story.mediaBase64) {
        if (story.type == "image") {
            story.mediaBase64?.let { MediaCompression.decodeBitmapFromBase64(it)?.asImageBitmap() }
        } else null
    }

    var replyText by remember(story.id) { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }
    var isHoldingPause by remember { mutableStateOf(false) }
    var voicePlaying by remember(story.id) { mutableStateOf(false) }

    val progress = remember(story.id) { Animatable(0f) }

    LaunchedEffect(story.id) {
        onMarkViewed(story)
        if (story.type == "voice" && !story.mediaBase64.isNullOrBlank()) {
            voicePlaying = true
            voiceManager.playBase64Audio(story.id, story.mediaBase64) { voicePlaying = false }
        } else {
            voiceManager.stopPlayback()
        }
    }

    LaunchedEffect(story.id, isHoldingPause, replyText.isNotEmpty(), showViewersSheet) {
        if (!isHoldingPause && replyText.isEmpty() && !showViewersSheet) {
            val remainingMs = ((1f - progress.value) * 6000f).toInt().coerceAtLeast(300)
            val res = progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = remainingMs, easing = LinearEasing)
            )
            if (res.endReason == androidx.compose.animation.core.AnimationEndReason.Finished) {
                onNext()
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .imePadding()
                .pointerInput(story.id) {
                    detectTapGestures(
                        onPress = {
                            isHoldingPause = true
                            tryAwaitRelease()
                            isHoldingPause = false
                        },
                        onTap = { offset ->
                            if (offset.x < size.width * 0.30f) onPrev() else onNext()
                        }
                    )
                }
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "Status image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Segmented WhatsApp Progress Bar + Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    group.stories.forEachIndexed { idx, _ ->
                        val frac = when {
                            idx < storyIndex -> 1f
                            idx == storyIndex -> progress.value
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.28f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(frac)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SaMiRAvatar(story.authorName, story.authorAvatarColor, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (story.authorUid == currentUserId) "My Status" else story.authorName,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formatStatusTime(story.createdAt?.toDate()?.time),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                    Row {
                        IconButton(
                            onClick = {
                                val shareBody = story.caption?.takeIf { it.isNotBlank() }
                                    ?: story.textContent?.takeIf { it.isNotBlank() }
                                    ?: "Shared from SaMiR Status"
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "${story.authorName}'s Status: $shareBody")
                                }
                                context.startActivity(Intent.createChooser(intent, "Share status"))
                            }
                        ) {
                            Icon(Icons.Default.Share, "Share Status", tint = Color.White)
                        }
                        if (story.authorUid == currentUserId) {
                            IconButton(onClick = { onArchive(!story.archived) }) {
                                Icon(Icons.Default.Archive, "Archive Status", tint = Color.White)
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.testTag("delete_status_button")
                            ) {
                                Icon(Icons.Default.Delete, "Delete Status", tint = CoralRed)
                            }
                        }
                        IconButton(onClick = onClose) {
                            Icon(Icons.Default.Close, "Close Status", tint = Color.White)
                        }
                    }
                }
            }

            // Center Content (Text or Voice Player)
            if (story.type == "voice") {
                GlassCard(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (voicePlaying) {
                                    voiceManager.stopPlayback()
                                    voicePlaying = false
                                } else if (!story.mediaBase64.isNullOrBlank()) {
                                    voicePlaying = true
                                    voiceManager.playBase64Audio(story.id, story.mediaBase64) { voicePlaying = false }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (voicePlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play voice status",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        AudioWaveformBar(
                            isPlaying = voicePlaying,
                            accentColor = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else if (!story.textContent.isNullOrBlank()) {
                Text(
                    text = story.textContent,
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp)
                )
            }

            // Bottom Caption + Reactions + Reply / Viewers Bar
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!story.caption.isNullOrBlank()) {
                    Text(
                        text = story.caption,
                        color = Color.White,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(10.dp))
                }

                if (story.authorUid == currentUserId) {
                    Button(
                        onClick = { showViewersSheet = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("status_viewers_button")
                    ) {
                        Icon(Icons.Default.Visibility, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Viewed by ${story.viewerUids.size} • ${story.reactions.size} reactions")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("❤️", "🔥", "😂", "👏", "😮").forEach { emoji ->
                            val selected = story.reactions[currentUserId] == emoji
                            Surface(
                                shape = CircleShape,
                                color = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.4f) else Color.White.copy(alpha = 0.12f),
                                modifier = Modifier.clickable { onReact(story, emoji) }
                            ) {
                                Text(
                                    text = emoji,
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { replyText = it },
                            placeholder = { Text("Reply to status...", color = Color.White.copy(alpha = 0.65f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.45f)
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("status_reply_input")
                        )
                        IconButton(
                            onClick = {
                                if (replyText.isNotBlank()) {
                                    onReply(replyText)
                                    replyText = ""
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("status_reply_send")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, "Send Status Reply", tint = Color.Black)
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet) {
        val contactByUid = remember(contacts) { contacts.associateBy { it.contactUid } }
        ModalBottomSheet(onDismissRequest = { showViewersSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Viewed by (${story.viewerUids.size})", style = MaterialTheme.typography.titleLarge)
                if (story.viewerUids.isEmpty()) {
                    Text("No views yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    story.viewerUids.forEach { viewerUid ->
                        val contact = contactByUid[viewerUid]
                        val name = contact?.displayName ?: "Friend (${viewerUid.take(6)})"
                        val emoji = story.reactions[viewerUid]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SaMiRAvatar(name = name, colorIndex = contact?.avatarColor ?: 0L, size = 38.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, style = MaterialTheme.typography.titleSmall)
                                if (contact != null) {
                                    Text("@${contact.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (!emoji.isNullOrBlank()) {
                                Text(emoji, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

private fun formatStatusTime(millis: Long?): String {
    if (millis == null || millis <= 0L) return "Just now"
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(millis))
}
