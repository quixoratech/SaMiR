package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Poll
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.UserPublic
import com.example.ui.components.GlassCard
import com.example.ui.components.RecordingWaveformVisualizer
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.LocalSaMiRThemeExtras
import com.example.viewmodel.ConversationViewModel
import com.example.viewmodel.SmartRepliesUiState
import com.example.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    viewModel: ConversationViewModel,
    currentUserId: String,
    currentProfile: UserPublic?,
    allConversations: List<Conversation>,
    originalQualityMedia: Boolean,
    bubbleCornerDp: Int,
    onBack: () -> Unit,
    onOpenGroupInfo: (String) -> Unit,
    onStartCall: (peerUids: List<String>, peerName: String, callType: String) -> Unit
) {
    val context = LocalContext.current
    val conv by viewModel.conversation.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val peerProfile by viewModel.peerProfile.collectAsStateWithLifecycle()
    val typingNames by viewModel.typingDisplayNames.collectAsStateWithLifecycle()
    val draftText by viewModel.draftText.collectAsStateWithLifecycle()
    val replyingTo by viewModel.replyingTo.collectAsStateWithLifecycle()
    val editingMsg by viewModel.editingMessage.collectAsStateWithLifecycle()
    val smartRepliesState by viewModel.smartRepliesState.collectAsStateWithLifecycle()
    val aiOutputBanner by viewModel.aiOutputBanner.collectAsStateWithLifecycle()
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val chunkCache by viewModel.chunkMediaCache.collectAsStateWithLifecycle()
    val uploadProgress by viewModel.uploadProgress.collectAsStateWithLifecycle()
    val isRecordingVoice by viewModel.isRecordingVoice.collectAsStateWithLifecycle()
    val isHoldingVoiceRecord by viewModel.isHoldingVoiceRecord.collectAsStateWithLifecycle()
    val recordingAmplitudes by viewModel.recordingAmplitudes.collectAsStateWithLifecycle()
    val recordingElapsedSec by viewModel.recordingElapsedSec.collectAsStateWithLifecycle()
    val playingMsgId by viewModel.playingMsgId.collectAsStateWithLifecycle()
    val playbackProgress by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val playbackPositionSec by viewModel.playbackPositionSec.collectAsStateWithLifecycle()
    val livePlaybackAmplitude by viewModel.livePlaybackAmplitude.collectAsStateWithLifecycle()
    val voiceWaveforms by viewModel.voiceWaveforms.collectAsStateWithLifecycle()
    val playbackSpeed by viewModel.playbackSpeed.collectAsStateWithLifecycle()
    val extras = LocalSaMiRThemeExtras.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val cancelSlideThresholdPx = with(density) { -84.dp.toPx() }

    var showInChatSearch by remember { mutableStateOf(false) }
    var inChatQuery by remember { mutableStateOf("") }
    var selectedMsgForSheet by remember { mutableStateOf<ChatMessage?>(null) }
    var infoMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardMsg by remember { mutableStateOf<ChatMessage?>(null) }
    var fullScreenImageB64 by remember { mutableStateOf<String?>(null) }
    var showAttachMenu by remember { mutableStateOf(false) }
    var showPollDialog by remember { mutableStateOf(false) }
    var showDisappearDialog by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var viewOnceMode by remember { mutableStateOf(false) }
    var silentMode by remember { mutableStateOf(false) }
    var showStickerRow by remember { mutableStateOf(false) }
    var slideCancelled by remember { mutableStateOf(false) }

    val senderName = currentProfile?.displayName ?: "SaMiR User"
    val listState = rememberLazyListState()

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.sendImageUri(senderName, uri, originalQualityMedia, viewOnceMode)
            viewOnceMode = false
        }
    }

    val documentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.sendDocumentUri(senderName, uri)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.toggleVoiceRecording(senderName)
        }
    }

    val callAudioPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val c = conv ?: return@rememberLauncherForActivityResult
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            val peers = c.memberUids.filter { it != currentUserId }
            val callType = if (grants[Manifest.permission.CAMERA] == true) "video" else "audio"
            onStartCall(peers, c.title, callType)
        }
    }

    LaunchedEffect(messagesState, currentProfile?.readReceiptsEnabled, conv?.type) {
        val list = (messagesState as? UiState.Success)?.data ?: return@LaunchedEffect
        viewModel.markMessagesRead(
            messages = list,
            myReadReceiptsEnabled = currentProfile?.readReceiptsEnabled ?: true
        )
        if (list.isNotEmpty()) {
            listState.animateScrollToItem(list.lastIndex)
        }
    }

    LaunchedEffect(messagesState, peerProfile) {
        val list = (messagesState as? UiState.Success)?.data ?: return@LaunchedEffect
        viewModel.maybeAutoRefreshSmartReplies(list)
    }

    val typingSummary = remember(typingNames) { formatTypingSummary(typingNames) }

    Scaffold(
        modifier = Modifier.fillMaxSize().imePadding(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("conv_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    val c = conv
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            if (c != null && c.type != "direct") onOpenGroupInfo(c.id)
                        }
                    ) {
                        SaMiRAvatar(
                            name = c?.title ?: "Chat",
                            colorIndex = c?.avatarColor ?: 0L,
                            size = 38.dp,
                            online = (peerProfile?.online == true) && (peerProfile?.onlinePrivacy != "nobody"),
                            photoBase64 = c?.photoBase64
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = c?.title ?: "Loading...",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val sub = when {
                                typingSummary.isNotBlank() -> typingSummary
                                c?.type == "direct" -> formatLastSeen(
                                    online = peerProfile?.online == true,
                                    lastSeenAtMillis = peerProfile?.lastSeenAtMillis ?: 0L,
                                    onlinePrivacy = peerProfile?.onlinePrivacy ?: "everyone",
                                    lastSeenPrivacy = peerProfile?.lastSeenPrivacy ?: "everyone"
                                )
                                c != null -> "${c.memberUids.size} members"
                                else -> ""
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (typingSummary.isNotBlank()) CyanPulse else MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("conv_header_subtitle")
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val c = conv ?: return@IconButton
                            val peers = c.memberUids.filter { it != currentUserId }
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                onStartCall(peers, c.title, if (c.type == "direct") "audio" else "groupAudio")
                            } else {
                                callAudioPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            }
                        },
                        modifier = Modifier.testTag("conv_audio_call")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Voice Call")
                    }
                    IconButton(
                        onClick = {
                            val c = conv ?: return@IconButton
                            val peers = c.memberUids.filter { it != currentUserId }
                            val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (hasAudio && hasCam) {
                                onStartCall(peers, c.title, if (c.type == "direct") "video" else "groupVideo")
                            } else {
                                callAudioPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA))
                            }
                        },
                        modifier = Modifier.testTag("conv_video_call")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video Call")
                    }
                    IconButton(onClick = { showInChatSearch = !showInChatSearch }, modifier = Modifier.testTag("conv_search_toggle")) {
                        Icon(Icons.Default.Search, contentDescription = "Search in chat")
                    }
                    IconButton(onClick = { showDisappearDialog = true }, modifier = Modifier.testTag("conv_disappear_button")) {
                        Icon(Icons.Default.Timer, contentDescription = "Disappearing messages")
                    }
                    if (conv != null && conv?.type != "direct") {
                        IconButton(onClick = { onOpenGroupInfo(conv!!.id) }, modifier = Modifier.testTag("conv_info_button")) {
                            Icon(Icons.Default.Info, contentDescription = "Group or Channel Info")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (showInChatSearch) {
                OutlinedTextField(
                    value = inChatQuery,
                    onValueChange = { inChatQuery = it },
                    placeholder = { Text("Search messages in this chat...") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { inChatQuery = ""; showInChatSearch = false }) {
                            Icon(Icons.Default.Close, "Clear search")
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            if (!conv?.pinnedMessagePreview.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = conv?.pinnedMessagePreview.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { viewModel.unpin() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, "Unpin", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (!aiOutputBanner.isNullOrBlank()) {
                GlassCard(
                    cornerRadius = 14.dp,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.AutoAwesome, null, tint = CyanPulse, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(aiOutputBanner!!, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { viewModel.clearAiOutput() }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, "Dismiss", modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            if (uploadProgress != null) {
                LinearProgressIndicator(progress = { uploadProgress!! }, modifier = Modifier.fillMaxWidth())
            }

            // Messages Stream
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (val state = messagesState) {
                    is UiState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.align(Alignment.Center))
                    is UiState.Success -> {
                        val filtered = remember(state.data, inChatQuery) {
                            if (inChatQuery.isBlank()) state.data
                            else state.data.filter {
                                viewModel.decryptMessageText(it).contains(inChatQuery, ignoreCase = true) ||
                                    it.senderName.contains(inChatQuery, ignoreCase = true)
                            }
                        }
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(filtered, key = { it.id }) { msg ->
                                val playingThisVoice = playingMsgId == msg.id
                                ChatMessageBubble(
                                    msg = msg,
                                    displayText = viewModel.decryptMessageText(msg),
                                    isMine = msg.senderUid == currentUserId,
                                    currentUserId = currentUserId,
                                    bubbleRadiusDp = bubbleCornerDp,
                                    translatedText = translations[msg.id],
                                    chunkedBase64 = chunkCache[msg.id],
                                    isPlayingVoice = playingThisVoice,
                                    playbackSpeed = playbackSpeed,
                                    voiceWaveform = voiceWaveforms[msg.id].orEmpty(),
                                    playbackProgress = if (playingThisVoice) playbackProgress else 0f,
                                    playbackPositionSec = if (playingThisVoice) playbackPositionSec else 0,
                                    livePlaybackAmplitude = if (playingThisVoice) livePlaybackAmplitude else 0f,
                                    onLongPress = { selectedMsgForSheet = msg },
                                    onSwipeReply = { viewModel.setReplyingTo(msg) },
                                    onRequestChunkLoad = { viewModel.ensureChunkedMediaLoaded(msg) },
                                    onEnsureWaveform = { viewModel.ensureVoiceWaveform(msg) },
                                    onToggleVoicePlay = { viewModel.toggleVoicePlayback(msg) },
                                    onSeekVoice = { fraction -> viewModel.seekVoicePlayback(msg, fraction) },
                                    onCycleSpeed = { viewModel.cyclePlaybackSpeed() },
                                    onVotePoll = { idx -> viewModel.votePoll(msg, idx) },
                                    onOpenFullImage = { b64 -> fullScreenImageB64 = b64 },
                                    onOpenViewOnce = { viewModel.markViewOnceOpened(msg) }
                                )
                            }
                        }
                    }
                }
            }

            if (typingSummary.isNotBlank()) {
                val typingTransition = rememberInfiniteTransition(label = "typing_dot_pulse")
                val dotAlpha by typingTransition.animateFloat(
                    initialValue = 0.35f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(550),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "typing_dot_alpha"
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = CyanPulse.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .testTag("typing_indicator_banner")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(dotAlpha)
                                .clip(CircleShape)
                                .background(CyanPulse)
                        )
                        Text(
                            text = typingSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = CyanPulse,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // AI Summary + Smart Reply Strip (analyzes last received message via Firebase AI Logic)
            val msgList = (messagesState as? UiState.Success)?.data.orEmpty()
            Column(modifier = Modifier.fillMaxWidth()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        AssistChip(
                            onClick = { viewModel.summarizeRecentMessages(msgList) },
                            label = { Text("AI Summary") },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(15.dp), tint = CyanPulse) }
                        )
                    }
                    item {
                        AssistChip(
                            onClick = { viewModel.refreshSmartReplies(msgList, isManual = true) },
                            label = { Text("Smart Reply") },
                            leadingIcon = { Icon(Icons.Default.Refresh, null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary) },
                            modifier = Modifier.testTag("refresh_smart_replies")
                        )
                    }
                }

                when (val sr = smartRepliesState) {
                    is SmartRepliesUiState.Idle -> Unit
                    is SmartRepliesUiState.Loading -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .testTag("smart_replies_loading")
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = CyanPulse
                            )
                            Text(
                                text = "Generating 3 smart replies...",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    is SmartRepliesUiState.Success -> {
                        if (sr.replies.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.testTag("smart_replies_row")
                            ) {
                                itemsIndexed(sr.replies) { idx, reply ->
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(18.dp))
                                            .clickable {
                                                viewModel.sendSmartReply(reply, senderName, silent = silentMode)
                                                silentMode = false
                                            }
                                            .testTag("smart_reply_chip_$idx")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                tint = CyanPulse,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = reply,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    is SmartRepliesUiState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = CoralRed.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, CoralRed.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("smart_replies_error")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = sr.message,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CoralRed,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.refreshSmartReplies(msgList, isManual = true) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, "Retry Smart Replies", tint = CoralRed, modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.dismissSmartRepliesError() },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(Icons.Default.Close, "Dismiss", tint = CoralRed, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }

            if (showStickerRow) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(listOf("🎉 Celebrate!", "🚀 Launch Time", "💎 Obsidian Vibes", "🔥 Let's Go", "🤝 Deal!", "🎧 In a Call")) { sticker ->
                        FilterChip(
                            selected = false,
                            onClick = {
                                viewModel.sendSpecialType(senderName, "sticker", sticker)
                                showStickerRow = false
                            },
                            label = { Text(sticker) }
                        )
                    }
                }
            }

            // Reply / Edit Banner
            if (replyingTo != null || editingMsg != null) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (editingMsg != null) "Editing message" else "Replying to ${replyingTo?.senderName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = (editingMsg ?: replyingTo)?.let { viewModel.decryptMessageText(it) }.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = { viewModel.setReplyingTo(null); viewModel.setEditingMessage(null) }) {
                            Icon(Icons.Default.Close, "Cancel")
                        }
                    }
                }
            }

            // Formatting & Quick Mode Strip
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { viewModel.onDraftChanged("$draftText**bold**") }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.FormatBold, "Bold", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.onDraftChanged("${draftText}_italic_") }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.FormatItalic, "Italic", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.onDraftChanged("${draftText}__underline__") }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.FormatUnderlined, "Underline", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { viewModel.onDraftChanged("${draftText}~~strike~~") }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.FormatStrikethrough, "Strikethrough", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { showStickerRow = !showStickerRow }, modifier = Modifier.size(34.dp)) {
                    Text("GIF", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = CyanPulse)
                }
                IconButton(onClick = { viewModel.polishCurrentDraft() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.AutoAwesome, "Polish draft with AI", modifier = Modifier.size(18.dp), tint = CyanPulse)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { silentMode = !silentMode }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.NotificationsOff,
                        "Send silently",
                        tint = if (silentMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = { showScheduleDialog = true }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Schedule, "Schedule message", modifier = Modifier.size(18.dp))
                }
            }

            // Composer Row
            val canPost = conv?.let { c ->
                !(c.announcementOnly && currentUserId !in c.adminUids)
            } ?: true

            if (!canPost) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Only channel admins can post broadcasts here",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                val currentSenderName by rememberUpdatedState(senderName)
                val currentIsRecording by rememberUpdatedState(isRecordingVoice)
                val currentIsHolding by rememberUpdatedState(isHoldingVoiceRecord)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (isRecordingVoice) {
                            val pulseTransition = rememberInfiniteTransition(label = "rec_dot_pulse")
                            val dotAlpha by pulseTransition.animateFloat(
                                initialValue = 0.35f,
                                targetValue = 1f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(550),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "rec_dot_alpha"
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("voice_recording_bar"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isHoldingVoiceRecord) {
                                    IconButton(
                                        onClick = { viewModel.cancelVoiceRecording() },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(CoralRed.copy(alpha = 0.16f))
                                            .testTag("cancel_voice_recording")
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Cancel voice recording",
                                            tint = CoralRed
                                        )
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = extras.glassSurface,
                                    border = BorderStroke(
                                        1.dp,
                                        CoralRed.copy(alpha = if (slideCancelled) 0.9f else 0.45f)
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .alpha(dotAlpha)
                                                .clip(CircleShape)
                                                .background(CoralRed)
                                        )
                                        Text(
                                            text = formatAudioClock(recordingElapsedSec),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = CoralRed,
                                            modifier = Modifier.testTag("voice_recording_timer")
                                        )
                                        RecordingWaveformVisualizer(
                                            amplitudes = recordingAmplitudes,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("voice_recording_waveform")
                                        )
                                        if (isHoldingVoiceRecord) {
                                            Text(
                                                text = if (slideCancelled) "Release to cancel" else "← Slide to cancel",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (slideCancelled) CoralRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.testTag("voice_slide_cancel_hint")
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box {
                                    IconButton(
                                        onClick = { showAttachMenu = true },
                                        modifier = Modifier.testTag("attach_button")
                                    ) {
                                        Icon(Icons.Default.AttachFile, contentDescription = "Attach media, files, polls, location")
                                    }
                                    DropdownMenu(expanded = showAttachMenu, onDismissRequest = { showAttachMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("Photo (Gallery)") },
                                            leadingIcon = { Icon(Icons.Default.PhotoLibrary, null) },
                                            onClick = {
                                                showAttachMenu = false
                                                viewOnceMode = false
                                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("View-Once Photo") },
                                            leadingIcon = { Icon(Icons.Default.VisibilityOff, null) },
                                            onClick = {
                                                showAttachMenu = false
                                                viewOnceMode = true
                                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Document / PDF / ZIP") },
                                            leadingIcon = { Icon(Icons.Default.AttachFile, null) },
                                            onClick = {
                                                showAttachMenu = false
                                                documentPicker.launch(arrayOf("*/*"))
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Create Poll / Quiz") },
                                            leadingIcon = { Icon(Icons.Default.Poll, null) },
                                            onClick = {
                                                showAttachMenu = false
                                                showPollDialog = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Share Current Location") },
                                            leadingIcon = { Icon(Icons.Default.LocationOn, null) },
                                            onClick = {
                                                showAttachMenu = false
                                                viewModel.sendSpecialType(senderName, "location", "Shared Location • Pin Active")
                                            }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = draftText,
                                    onValueChange = viewModel::onDraftChanged,
                                    placeholder = { Text(if (silentMode) "Silent message..." else "Encrypted message...") },
                                    maxLines = 4,
                                    shape = RoundedCornerShape(24.dp),
                                    modifier = Modifier.weight(1f).testTag("message_input")
                                )
                            }
                        }
                    }

                    if ((draftText.isBlank() && editingMsg == null) || isRecordingVoice) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .scale(if (isRecordingVoice && isHoldingVoiceRecord) 1.18f else 1f)
                                .clip(CircleShape)
                                .background(if (slideCancelled) CoralRed else MaterialTheme.colorScheme.primary)
                                .semantics(mergeDescendants = true) {
                                    contentDescription = if (isRecordingVoice && !isHoldingVoiceRecord) {
                                        "Stop and send voice note"
                                    } else {
                                        "Hold to record voice note"
                                    }
                                    onClick {
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (hasPerm) {
                                            viewModel.toggleVoiceRecording(currentSenderName)
                                        } else {
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                        }
                                        true
                                    }
                                }
                                .pointerInput(currentUserId, conv?.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        if (currentIsRecording && !currentIsHolding) {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                                    viewModel.toggleVoiceRecording(currentSenderName)
                                                    break
                                                }
                                            }
                                            return@awaitEachGesture
                                        }
                                        val hasPerm = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (!hasPerm) {
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                                            }
                                            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            return@awaitEachGesture
                                        }
                                        slideCancelled = false
                                        val started = viewModel.startHoldVoiceRecording()
                                        if (!started) return@awaitEachGesture
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        val pressStartMs = System.currentTimeMillis()
                                        var cancelledBySlide = false
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == down.id }
                                            if (change == null) {
                                                viewModel.finishHoldVoiceRecording(currentSenderName, cancelled = true)
                                                slideCancelled = false
                                                break
                                            }
                                            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                                val elapsedMs = System.currentTimeMillis() - pressStartMs
                                                if (cancelledBySlide) {
                                                    viewModel.finishHoldVoiceRecording(currentSenderName, cancelled = true)
                                                } else if (elapsedMs < 350L) {
                                                    viewModel.promoteHoldToHandsFree()
                                                } else {
                                                    viewModel.finishHoldVoiceRecording(currentSenderName, cancelled = false)
                                                }
                                                slideCancelled = false
                                                break
                                            }
                                            val dx = change.position.x - down.position.x
                                            val nowCancelled = dx <= cancelSlideThresholdPx
                                            if (nowCancelled != cancelledBySlide) {
                                                cancelledBySlide = nowCancelled
                                                slideCancelled = nowCancelled
                                                if (nowCancelled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                            }
                                        }
                                    }
                                }
                                .testTag("voice_record_button")
                        ) {
                            Icon(
                                imageVector = when {
                                    slideCancelled -> Icons.Default.Delete
                                    isRecordingVoice && !isHoldingVoiceRecord -> Icons.AutoMirrored.Filled.Send
                                    else -> Icons.Default.Mic
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                viewModel.sendTextMessage(senderName, silent = silentMode)
                                silentMode = false
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("send_message_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send message",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedMsgForSheet != null) {
        val msg = selectedMsgForSheet!!
        MessageActionsSheet(
            msg = msg,
            isMine = msg.senderUid == currentUserId,
            onDismiss = { selectedMsgForSheet = null },
            onReact = { emoji -> viewModel.react(msg, emoji) },
            onReply = { viewModel.setReplyingTo(msg) },
            onForward = { forwardMsg = msg },
            onInfo = { infoMsg = msg },
            onCopy = {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("SaMiR Message", viewModel.decryptMessageText(msg)))
            },
            onPin = { viewModel.pin(msg) },
            onStar = { viewModel.star(msg) },
            onBookmark = { viewModel.bookmarkMessage(msg) },
            onTranslate = { viewModel.translateMessage(msg) },
            onTranscribe = { viewModel.transcribeVoiceMessage(msg) },
            onEdit = { viewModel.setEditingMessage(msg) },
            onDelete = { viewModel.delete(msg) }
        )
    }

    if (infoMsg != null) {
        val targetMsg = infoMsg!!
        MessageInfoDialog(
            msg = targetMsg,
            displayText = viewModel.decryptMessageText(targetMsg),
            members = members,
            peerProfile = peerProfile,
            currentUserId = currentUserId,
            onDismiss = { infoMsg = null }
        )
    }

    if (showPollDialog) {
        CreatePollDialog(
            onDismiss = { showPollDialog = false },
            onCreate = { q, opts, isQuiz, correct -> viewModel.sendPoll(senderName, q, opts, isQuiz, correct) }
        )
    }

    if (showDisappearDialog) {
        DisappearingTimerDialog(
            currentSeconds = conv?.disappearingSeconds ?: 0L,
            onDismiss = { showDisappearDialog = false },
            onSelect = { viewModel.setDisappearingSeconds(it) }
        )
    }

    if (forwardMsg != null) {
        val targets = remember(allConversations, conv?.id) {
            allConversations.filter { it.id != conv?.id }.ifEmpty { allConversations }
        }
        ForwardTargetDialog(
            conversations = targets,
            onDismiss = { forwardMsg = null },
            onPick = { target -> viewModel.forwardToConversation(target, forwardMsg!!, senderName) }
        )
    }

    if (fullScreenImageB64 != null) {
        FullScreenMediaDialog(base64 = fullScreenImageB64!!, onDismiss = { fullScreenImageB64 = null })
    }

    if (showScheduleDialog) {
        ScheduleMessageDialog(
            onDismiss = { showScheduleDialog = false },
            onScheduleSecondsFromNow = { targetMillis ->
                viewModel.sendTextMessage(senderName, silent = silentMode, scheduledForMillis = targetMillis)
            }
        )
    }
}
