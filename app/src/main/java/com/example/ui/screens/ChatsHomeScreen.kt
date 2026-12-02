package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.MediaCompression
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.StatusStory
import com.example.data.model.UserPrivate
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar
import com.example.ui.components.StatusRingState
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyanPulse
import com.example.viewmodel.ChatFolder
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsHomeScreen(
    conversationsState: UiState<List<Conversation>>,
    privateVault: UserPrivate?,
    contacts: List<ContactEntry>,
    selectedFolder: ChatFolder,
    isOnlineNetwork: Boolean,
    currentUserId: String,
    onSelectFolder: (ChatFolder) -> Unit,
    onOpenConversation: (String) -> Unit,
    onOpenGlobalSearch: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    onCreateGroupOrChannel: (type: String, visibility: String, title: String, desc: String, memberIds: List<String>, photoUri: Uri?) -> Unit,
    onJoinInviteCode: (String) -> Unit,
    onToggleChatFlag: (field: String, chatId: String, active: Boolean) -> Unit,
    onSwipeArchiveChat: (conv: Conversation, archive: Boolean) -> Unit = { conv, archive ->
        onToggleChatFlag("archivedChatIds", conv.id, !archive)
    },
    onOpenContactsTab: () -> Unit,
    statuses: List<StatusStory> = emptyList(),
    onOpenStoriesTab: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showFabMenu by remember { mutableStateOf(false) }
    var showHeaderMoreMenu by remember { mutableStateOf(false) }
    var createDialogType by remember { mutableStateOf<String?>(null) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var activeManageChat by remember { mutableStateOf<Conversation?>(null) }

    val pinnedIds = privateVault?.pinnedChatIds.orEmpty()
    val archivedIds = privateVault?.archivedChatIds.orEmpty()
    val mutedIds = privateVault?.mutedChatIds.orEmpty()
    val unreadIds = privateVault?.unreadChatIds.orEmpty()
    val favIds = privateVault?.favoriteChatIds.orEmpty()
    val hiddenIds = privateVault?.hiddenChatIds.orEmpty()
    val lockedIds = privateVault?.lockedChatIds.orEmpty()

    val isHiddenSectionOpen = selectedFolder == ChatFolder.ARCHIVED || selectedFolder == ChatFolder.HIDDEN
    if (isHiddenSectionOpen) {
        BackHandler { onSelectFolder(ChatFolder.ALL) }
    }

    val mainFolders = remember {
        ChatFolder.entries.filter { it != ChatFolder.ARCHIVED && it != ChatFolder.HIDDEN }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            if (!isHiddenSectionOpen) {
                Box {
                    FloatingActionButton(
                        onClick = { showFabMenu = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("new_chat_fab")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "New Chat, Group, or Channel")
                    }
                    DropdownMenu(
                        expanded = showFabMenu,
                        onDismissRequest = { showFabMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("New Gmail Chat") },
                            leadingIcon = { Icon(Icons.Default.Forum, null) },
                            onClick = {
                                showFabMenu = false
                                onOpenContactsTab()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Group Chat") },
                            leadingIcon = { Icon(Icons.Default.Group, null) },
                            onClick = {
                                showFabMenu = false
                                createDialogType = "group"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("New Broadcast Channel") },
                            leadingIcon = { Icon(Icons.Default.Campaign, null) },
                            onClick = {
                                showFabMenu = false
                                createDialogType = "channel"
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Join via Invite / QR Code") },
                            leadingIcon = { Icon(Icons.Default.QrCodeScanner, null) },
                            onClick = {
                                showFabMenu = false
                                showJoinDialog = true
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isHiddenSectionOpen) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onSelectFolder(ChatFolder.ALL) },
                        modifier = Modifier.testTag("exit_archived_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Chats")
                    }
                    Spacer(Modifier.width(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (selectedFolder == ChatFolder.ARCHIVED) "Archived Chats" else "Hidden Chats",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = if (selectedFolder == ChatFolder.ARCHIVED) {
                                "Swipe left on any chat to unarchive • Full history saved"
                            } else {
                                "Private hidden conversations"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Premium Obsidian Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "SaMiR",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = if (isOnlineNetwork) "Gmail E2EE Sync Active" else "Offline Queue Mode",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isOnlineNetwork) MaterialTheme.colorScheme.primary else AmberGold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onOpenAiAssistant,
                            modifier = Modifier.testTag("header_ai_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = "SaMiR AI Assistant", tint = CyanPulse)
                        }
                        IconButton(
                            onClick = onOpenGlobalSearch,
                            modifier = Modifier.testTag("header_search_button")
                        ) {
                            Icon(Icons.Default.Search, contentDescription = "Global Search")
                        }
                        Box {
                            IconButton(
                                onClick = { showHeaderMoreMenu = true },
                                modifier = Modifier.testTag("header_more_menu")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Archived & Hidden Chats")
                            }
                            DropdownMenu(
                                expanded = showHeaderMoreMenu,
                                onDismissRequest = { showHeaderMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Archived (${archivedIds.size})") },
                                    leadingIcon = { Icon(Icons.Default.Archive, null) },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        onSelectFolder(ChatFolder.ARCHIVED)
                                    },
                                    modifier = Modifier.testTag("menu_archived_chats")
                                )
                                DropdownMenuItem(
                                    text = { Text("Hidden Chats (${hiddenIds.size})") },
                                    leadingIcon = { Icon(Icons.Default.VisibilityOff, null) },
                                    onClick = {
                                        showHeaderMoreMenu = false
                                        onSelectFolder(ChatFolder.HIDDEN)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (!isOnlineNetwork) {
                Surface(
                    color = AmberGold.copy(alpha = 0.16f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.WifiOff, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Offline — queued messages will auto-send when reconnected",
                            style = MaterialTheme.typography.bodySmall,
                            color = AmberGold
                        )
                    }
                }
            }

            // Live Status Bar Strip (red circle shows users who uploaded a 24h status)
            val activeStatuses = remember(statuses) { statuses.filter { !it.archived } }
            if (!isHiddenSectionOpen) {
                val statusAuthors = remember(activeStatuses, currentUserId) {
                    activeStatuses.groupBy { it.authorUid }
                        .values
                        .sortedByDescending { list ->
                            list.any { it.authorUid == currentUserId || currentUserId !in it.viewerUids }
                        }
                }
                if (statusAuthors.isNotEmpty()) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(statusAuthors, key = { it.first().authorUid }) { list ->
                            val first = list.first()
                            val isMine = first.authorUid == currentUserId
                            val hasUnseen = list.any { currentUserId !in it.viewerUids }
                            val ringState = when {
                                isMine -> StatusRingState.MINE
                                hasUnseen -> StatusRingState.UNSEEN
                                else -> StatusRingState.SEEN
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clickable { onOpenStoriesTab() }
                                    .testTag("chats_status_pill_${first.authorUid}")
                            ) {
                                SaMiRAvatar(
                                    name = first.authorName,
                                    colorIndex = first.authorAvatarColor,
                                    size = 48.dp,
                                    statusRingState = ringState,
                                    statusRingSegments = list.size
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    text = if (isMine) "You" else first.authorName.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (ringState == StatusRingState.UNSEEN || ringState == StatusRingState.MINE) CoralRed else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Main Chat Folders Carousel (Archived & Hidden stay out of main folder view)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(mainFolders) { folder ->
                        val selected = folder == selectedFolder
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFolder(folder) },
                            label = { Text(folder.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier.testTag("folder_${folder.name.lowercase()}")
                        )
                    }
                }
            }

            when (conversationsState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Text(conversationsState.message, color = MaterialTheme.colorScheme.error)
                    }
                }
                is UiState.Success -> {
                    val filtered = remember(conversationsState.data, selectedFolder, pinnedIds, archivedIds, unreadIds, favIds, hiddenIds) {
                        val list = conversationsState.data.filter { conv ->
                            when (selectedFolder) {
                                ChatFolder.ALL -> conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.UNREAD -> conv.id in unreadIds && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.PERSONAL -> conv.type == "direct" && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.GROUPS -> conv.type == "group" && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.CHANNELS -> conv.type == "channel" && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.FAVORITES -> conv.id in favIds && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.ARCHIVED -> conv.id in archivedIds
                                ChatFolder.HIDDEN -> conv.id in hiddenIds
                            }
                        }
                        list.sortedWith(
                            compareByDescending<Conversation> { it.id in pinnedIds }
                                .thenByDescending { it.updatedAt?.toDate()?.time ?: 0L }
                        )
                    }

                    if (filtered.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(
                                            if (selectedFolder == ChatFolder.ARCHIVED) Icons.Default.Archive else Icons.Default.Forum,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Spacer(Modifier.height(12.dp))
                                        Text(
                                            if (selectedFolder == ChatFolder.ARCHIVED) "No archived chats" else "No chats in ${selectedFolder.label}",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            if (selectedFolder == ChatFolder.ARCHIVED) {
                                                "Swipe left on any chat in your main list to move it here."
                                            } else {
                                                "Find friends by Gmail or @username, create a group chat, or launch a channel."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (!isHiddenSectionOpen) {
                                            Spacer(Modifier.height(14.dp))
                                            Button(onClick = onOpenContactsTab, modifier = Modifier.testTag("empty_find_friends")) {
                                                Text("Find Friends via Gmail")
                                            }
                                        }
                                    }
                                }
                                if (!isHiddenSectionOpen && archivedIds.isNotEmpty()) {
                                    Spacer(Modifier.height(14.dp))
                                    TextButton(
                                        onClick = { onSelectFolder(ChatFolder.ARCHIVED) },
                                        modifier = Modifier.testTag("archived_section_row")
                                    ) {
                                        Icon(Icons.Default.Archive, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Open Hidden Archived Chats (${archivedIds.size})")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 92.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { conv ->
                                val isPinned = conv.id in pinnedIds
                                val isMuted = conv.id in mutedIds
                                val isUnread = conv.id in unreadIds
                                val isFav = conv.id in favIds
                                val isLocked = conv.id in lockedIds
                                val typingOthers = conv.typingUids.any { it != currentUserId }
                                val shouldArchiveOnSwipe = selectedFolder != ChatFolder.ARCHIVED

                                val dismissState = rememberSwipeToDismissBoxState()
                                LaunchedEffect(dismissState.currentValue) {
                                    if (dismissState.currentValue == SwipeToDismissBoxValue.EndToStart) {
                                        onSwipeArchiveChat(conv, shouldArchiveOnSwipe)
                                        dismissState.snapTo(SwipeToDismissBoxValue.Settled)
                                    }
                                }

                                SwipeToDismissBox(
                                    state = dismissState,
                                    enableDismissFromStartToEnd = false,
                                    enableDismissFromEndToStart = true,
                                    modifier = Modifier.testTag("swipe_archive_chat_${conv.id}"),
                                    backgroundContent = {
                                        val actionBg = if (shouldArchiveOnSwipe) {
                                            AmberGold.copy(alpha = 0.24f)
                                        } else {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                                        }
                                        val actionTint = if (shouldArchiveOnSwipe) AmberGold else MaterialTheme.colorScheme.primary
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(18.dp))
                                                .background(actionBg)
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = if (shouldArchiveOnSwipe) "Archive" else "Unarchive",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = actionTint,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Spacer(Modifier.width(8.dp))
                                                Icon(
                                                    imageVector = if (shouldArchiveOnSwipe) Icons.Default.Archive else Icons.Default.Unarchive,
                                                    contentDescription = if (shouldArchiveOnSwipe) "Archive Chat" else "Unarchive Chat",
                                                    tint = actionTint
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    GlassCard(
                                        cornerRadius = 18.dp,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .combinedClickable(
                                                onClick = { onOpenConversation(conv.id) },
                                                onLongClick = { activeManageChat = conv }
                                            )
                                            .testTag("chat_item_${conv.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val peerUid = if (conv.type == "direct") conv.memberUids.firstOrNull { it != currentUserId } else null
                                            val peerStatuses = remember(activeStatuses, peerUid) {
                                                if (peerUid == null) emptyList() else activeStatuses.filter { it.authorUid == peerUid }
                                            }
                                            val peerRingState = when {
                                                peerStatuses.isEmpty() -> StatusRingState.NONE
                                                peerStatuses.any { currentUserId !in it.viewerUids } -> StatusRingState.UNSEEN
                                                else -> StatusRingState.SEEN
                                            }
                                            SaMiRAvatar(
                                                name = conv.title,
                                                colorIndex = conv.avatarColor,
                                                size = 50.dp,
                                                online = conv.type == "direct",
                                                statusRingState = peerRingState,
                                                statusRingSegments = peerStatuses.size.coerceAtLeast(1),
                                                photoBase64 = conv.photoBase64
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = conv.title,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Spacer(Modifier.width(6.dp))
                                                    if (conv.type == "channel") {
                                                        Icon(Icons.Default.Campaign, "Channel", tint = CyanPulse, modifier = Modifier.size(15.dp))
                                                    } else if (conv.type == "group") {
                                                        Icon(Icons.Default.Group, "Group", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(15.dp))
                                                    }
                                                    if (isLocked) {
                                                        Spacer(Modifier.width(4.dp))
                                                        Icon(Icons.Default.Lock, "Locked", tint = AmberGold, modifier = Modifier.size(14.dp))
                                                    }
                                                    if (isFav) {
                                                        Spacer(Modifier.width(4.dp))
                                                        Icon(Icons.Default.Star, "Favorite", tint = AmberGold, modifier = Modifier.size(14.dp))
                                                    }
                                                }
                                                Spacer(Modifier.height(3.dp))
                                                Text(
                                                    text = if (typingOthers) "typing..." else conv.lastMessagePreview.ifBlank { "Tap to message" },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (typingOthers) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Column(horizontalAlignment = Alignment.End) {
                                                val timeText = conv.updatedAt?.toDate()?.let {
                                                    SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                                                } ?: ""
                                                Text(
                                                    text = timeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(Modifier.height(6.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                                    if (isMuted) {
                                                        Icon(Icons.Default.NotificationsOff, "Muted", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                                    }
                                                    if (isPinned) {
                                                        Icon(Icons.Default.PushPin, "Pinned", modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                                    }
                                                    if (isUnread) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(10.dp)
                                                                .clip(CircleShape)
                                                                .background(MaterialTheme.colorScheme.primary)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!isHiddenSectionOpen && archivedIds.isNotEmpty()) {
                                item(key = "hidden_archived_footer") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { onSelectFolder(ChatFolder.ARCHIVED) }
                                            .padding(horizontal = 12.dp, vertical = 12.dp)
                                            .testTag("archived_section_row"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Archive,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Archived Chats (${archivedIds.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

    // 2-Step Group / Channel Creation Flow (Multi-contact select + Name + Profile Image)
    if (createDialogType != null) {
        CreateGroupFlowDialog(
            initialType = createDialogType!!,
            contacts = contacts,
            onDismiss = { createDialogType = null },
            onOpenContactsTab = {
                createDialogType = null
                onOpenContactsTab()
            },
            onCreate = { type, vis, title, desc, memberIds, photoUri ->
                onCreateGroupOrChannel(type, vis, title, desc, memberIds, photoUri)
                createDialogType = null
            }
        )
    }

    // Join via Invite / QR Code
    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Group or Channel") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Invite code (e.g. samir_a1b2c3d4)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("join_invite_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    onJoinInviteCode(code)
                    showJoinDialog = false
                }) { Text("Join") }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Long-press Chat Management Sheet
    if (activeManageChat != null) {
        val conv = activeManageChat!!
        ModalBottomSheet(onDismissRequest = { activeManageChat = null }) {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(conv.title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(6.dp))
                ManageRow(Icons.Default.PushPin, if (conv.id in pinnedIds) "Unpin Chat" else "Pin Chat") {
                    onToggleChatFlag("pinnedChatIds", conv.id, conv.id in pinnedIds)
                    activeManageChat = null
                }
                ManageRow(Icons.Default.Archive, if (conv.id in archivedIds) "Unarchive Chat" else "Archive Chat") {
                    onToggleChatFlag("archivedChatIds", conv.id, conv.id in archivedIds)
                    activeManageChat = null
                }
                ManageRow(Icons.Default.NotificationsOff, if (conv.id in mutedIds) "Unmute Notifications" else "Mute Chat") {
                    onToggleChatFlag("mutedChatIds", conv.id, conv.id in mutedIds)
                    activeManageChat = null
                }
                ManageRow(Icons.Default.MarkChatUnread, if (conv.id in unreadIds) "Mark as Read" else "Mark as Unread") {
                    onToggleChatFlag("unreadChatIds", conv.id, conv.id in unreadIds)
                    activeManageChat = null
                }
                ManageRow(Icons.Default.Star, if (conv.id in favIds) "Remove Favorite" else "Add to Favorites") {
                    onToggleChatFlag("favoriteChatIds", conv.id, conv.id in favIds)
                    activeManageChat = null
                }
                ManageRow(Icons.Default.Lock, if (conv.id in lockedIds) "Unlock Chat" else "Lock Chat (PIN/Biometric)") {
                    onToggleChatFlag("lockedChatIds", conv.id, conv.id in lockedIds)
                    activeManageChat = null
                }
                ManageRow(Icons.Default.VisibilityOff, if (conv.id in hiddenIds) "Unhide Chat" else "Hide Chat") {
                    onToggleChatFlag("hiddenChatIds", conv.id, conv.id in hiddenIds)
                    activeManageChat = null
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }
}

@Composable
private fun CreateGroupFlowDialog(
    initialType: String,
    contacts: List<ContactEntry>,
    onDismiss: () -> Unit,
    onOpenContactsTab: () -> Unit,
    onCreate: (type: String, visibility: String, title: String, desc: String, memberIds: List<String>, photoUri: Uri?) -> Unit
) {
    val context = LocalContext.current
    var step by remember { mutableIntStateOf(0) }
    var roomType by remember { mutableStateOf(initialType) }
    var isPublic by remember { mutableStateOf(initialType == "channel") }
    var title by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var contactSearch by remember { mutableStateOf("") }
    var selectedMembers by remember { mutableStateOf<Set<String>>(emptySet()) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val previewBitmap = remember(selectedPhotoUri) {
        selectedPhotoUri?.let { uri ->
            MediaCompression.compressAvatarUri(context, uri)?.let { b64 ->
                MediaCompression.decodeBitmapFromBase64(b64)?.asImageBitmap()
            }
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) selectedPhotoUri = uri }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler {
            if (step == 1) step = 0 else onDismiss()
        }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { if (step == 1) step = 0 else onDismiss() },
                        modifier = Modifier.testTag("create_group_back_button")
                    ) {
                        Icon(
                            imageVector = if (step == 1) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.Close,
                            contentDescription = if (step == 1) "Previous step" else "Close"
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                step == 0 -> if (roomType == "channel") "Add Subscribers" else "Select Group Members"
                                roomType == "channel" -> "Channel Details"
                                else -> "New Group Info"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (step == 0) {
                                "${selectedMembers.size} of ${contacts.size} contacts selected"
                            } else {
                                "${selectedMembers.size} selected member(s) • Step 2 of 2"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (step == 0) {
                    // Step 1: Multi-select Contacts
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        OutlinedTextField(
                            value = contactSearch,
                            onValueChange = { contactSearch = it },
                            placeholder = { Text("Search contacts by name or @handle...") },
                            leadingIcon = { Icon(Icons.Default.Search, null) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().testTag("group_member_search")
                        )

                        if (selectedMembers.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            val contactMap = remember(contacts) { contacts.associateBy { it.contactUid } }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(selectedMembers.toList(), key = { it }) { uid ->
                                    val c = contactMap[uid]
                                    InputChip(
                                        selected = true,
                                        onClick = { selectedMembers = selectedMembers - uid },
                                        label = { Text(c?.displayName ?: uid.take(8)) },
                                        trailingIcon = { Icon(Icons.Default.Close, "Remove", modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        val matchingContacts = remember(contacts, contactSearch) {
                            val q = contactSearch.trim()
                            if (q.isBlank()) contacts
                            else contacts.filter {
                                it.displayName.contains(q, ignoreCase = true) ||
                                    it.username.contains(q, ignoreCase = true)
                            }
                        }

                        if (matchingContacts.isEmpty()) {
                            Box(
                                modifier = Modifier.weight(1f).fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(22.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            if (contacts.isEmpty()) "No contacts saved yet" else "No matching contacts",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            "Add friends by Gmail in Contacts, or continue to create a shareable invite link.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        if (contacts.isEmpty()) {
                                            Spacer(Modifier.height(12.dp))
                                            OutlinedButton(onClick = onOpenContactsTab) {
                                                Text("Find Friends via Gmail")
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(matchingContacts, key = { it.contactUid }) { contact ->
                                    val checked = contact.contactUid in selectedMembers
                                    GlassCard(
                                        cornerRadius = 16.dp,
                                        onClick = {
                                            selectedMembers = if (checked) {
                                                selectedMembers - contact.contactUid
                                            } else {
                                                selectedMembers + contact.contactUid
                                            }
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("select_contact_${contact.contactUid}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            SaMiRAvatar(
                                                name = contact.displayName,
                                                colorIndex = contact.avatarColor,
                                                size = 44.dp
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "@${contact.username}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { isChecked ->
                                                    selectedMembers = if (isChecked) {
                                                        selectedMembers + contact.contactUid
                                                    } else {
                                                        selectedMembers - contact.contactUid
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { step = 1 },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("create_group_next_button")
                        ) {
                            Text(
                                text = if (selectedMembers.isEmpty()) "Skip / Next: Name & Photo" else "Next: Name & Profile Photo (${selectedMembers.size})",
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.width(8.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
                        }
                    }
                } else {
                    // Step 2: Group Name, Profile Image, Type & Description
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Circular Group Profile Photo Selector
                        Box(
                            contentAlignment = Alignment.BottomEnd,
                            modifier = Modifier
                                .size(104.dp)
                                .clickable {
                                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                }
                                .testTag("group_photo_picker")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                if (previewBitmap != null) {
                                    Image(
                                        bitmap = previewBitmap,
                                        contentDescription = "Selected group profile image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.AddAPhoto,
                                            contentDescription = "Select group profile image",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Choose Photo",
                                    tint = Color.Black,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Text(
                            text = if (selectedPhotoUri != null) "Group profile photo ready (tap to change)" else "Tap to choose group profile photo",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            FilterChip(
                                selected = roomType == "group",
                                onClick = { roomType = "group" },
                                leadingIcon = { Icon(Icons.Default.Group, null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Group Chat") },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = roomType == "channel",
                                onClick = { roomType = "channel" },
                                leadingIcon = { Icon(Icons.Default.Campaign, null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Channel") },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it },
                            label = { Text(if (roomType == "channel") "Channel Name" else "Group Name") },
                            placeholder = { Text("e.g., Weekend Crew") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_room_title")
                        )

                        OutlinedTextField(
                            value = desc,
                            onValueChange = { desc = it },
                            label = { Text("Description (optional)") },
                            minLines = 2,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isPublic) "Public Invite Link" else "Private (Admin Approval)",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (isPublic) "Anyone with the link can join" else "New members wait for admin approval",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                            }
                        }

                        Button(
                            onClick = {
                                onCreate(
                                    roomType,
                                    if (isPublic) "public" else "private",
                                    title,
                                    desc,
                                    selectedMembers.toList(),
                                    selectedPhotoUri
                                )
                            },
                            enabled = title.isNotBlank(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(54.dp)
                                .testTag("confirm_create_room")
                        ) {
                            Text(
                                text = if (roomType == "channel") "Create Broadcast Channel" else "Create Group Chat (${selectedMembers.size} members)",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(14.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}
