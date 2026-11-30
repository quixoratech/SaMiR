package com.example.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatUnread
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.UserPrivate
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.AmberGold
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
    onCreateGroupOrChannel: (type: String, visibility: String, title: String, desc: String, memberIds: List<String>) -> Unit,
    onJoinInviteCode: (String) -> Unit,
    onToggleChatFlag: (field: String, chatId: String, active: Boolean) -> Unit,
    onOpenContactsTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showFabMenu by remember { mutableStateOf(false) }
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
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
                        text = { Text("New Group") },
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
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
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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

            // Chat Folders Carousel
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(ChatFolder.entries) { folder ->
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
                                ChatFolder.UNREAD -> conv.id in unreadIds && conv.id !in hiddenIds
                                ChatFolder.PERSONAL -> conv.type == "direct" && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.GROUPS -> conv.type == "group" && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.CHANNELS -> conv.type == "channel" && conv.id !in archivedIds && conv.id !in hiddenIds
                                ChatFolder.FAVORITES -> conv.id in favIds && conv.id !in hiddenIds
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
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(
                                        Icons.Default.Forum,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        "No chats in ${selectedFolder.label}",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Find friends by Gmail or @username, create an encrypted group, or launch a broadcast channel.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Button(onClick = onOpenContactsTab, modifier = Modifier.testTag("empty_find_friends")) {
                                        Text("Find Friends via Gmail")
                                    }
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { conv ->
                                val isPinned = conv.id in pinnedIds
                                val isMuted = conv.id in mutedIds
                                val isUnread = conv.id in unreadIds
                                val isFav = conv.id in favIds
                                val isLocked = conv.id in lockedIds
                                val typingOthers = conv.typingUids.any { it != currentUserId }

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
                                        SaMiRAvatar(
                                            name = conv.title,
                                            colorIndex = conv.avatarColor,
                                            size = 50.dp,
                                            online = conv.type == "direct"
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
                    }
                }
            }
        }
    }

    // Create Group / Channel Dialog
    if (createDialogType != null) {
        val type = createDialogType!!
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var isPublic by remember { mutableStateOf(type == "channel") }
        var selectedMembers by remember { mutableStateOf<Set<String>>(emptySet()) }

        AlertDialog(
            onDismissRequest = { createDialogType = null },
            title = { Text(if (type == "channel") "Create Broadcast Channel" else "Create Group") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("create_room_title")
                    )
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isPublic) "Public (Invite open)" else "Private (Admin approval)")
                        Switch(checked = isPublic, onCheckedChange = { isPublic = it })
                    }
                    if (contacts.isNotEmpty()) {
                        Text("Add Contacts:", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(contacts) { c ->
                                val picked = c.contactUid in selectedMembers
                                FilterChip(
                                    selected = picked,
                                    onClick = {
                                        selectedMembers = if (picked) selectedMembers - c.contactUid else selectedMembers + c.contactUid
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
                        onCreateGroupOrChannel(
                            type,
                            if (isPublic) "public" else "private",
                            title,
                            desc,
                            selectedMembers.toList()
                        )
                        createDialogType = null
                    },
                    modifier = Modifier.testTag("confirm_create_room")
                ) {
                    Text("Create")
                }
            },
            dismissButton = {
                TextButton(onClick = { createDialogType = null }) { Text("Cancel") }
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
