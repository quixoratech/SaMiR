package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Report
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlassCard
import com.example.ui.components.QrShareDialog
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.CoralRed
import com.example.viewmodel.ConversationViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChannelInfoScreen(
    viewModel: ConversationViewModel,
    currentUserId: String,
    onBack: () -> Unit,
    onReportRoom: (String) -> Unit
) {
    val context = LocalContext.current
    val conv by viewModel.conversation.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    var showQr by remember { mutableStateOf(false) }

    val room = conv
    val isAdmin = room != null && currentUserId in room.adminUids
    val groupPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.updateGroupPhoto(uri)
        }
    }

    var title by remember(room?.id) { mutableStateOf(room?.title.orEmpty()) }
    var description by remember(room?.id) { mutableStateOf(room?.description.orEmpty()) }
    var rulesText by remember(room?.id) { mutableStateOf(room?.rulesText.orEmpty()) }
    var announcementOnly by remember(room?.id) { mutableStateOf(room?.announcementOnly ?: false) }
    var allowMedia by remember(room?.id) { mutableStateOf(room?.allowMemberMedia ?: true) }
    var allowPolls by remember(room?.id) { mutableStateOf(room?.allowMemberPolls ?: true) }
    var slowModeSec by remember(room?.id) { mutableLongStateOf(room?.slowModeSeconds ?: 0L) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("group_info_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                title = { Text(if (room?.type == "channel") "Channel Settings" else "Group Settings") }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (room != null) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SaMiRAvatar(
                                name = room.title,
                                colorIndex = room.avatarColor,
                                size = 76.dp,
                                photoBase64 = room.photoBase64
                            )
                            if (isAdmin) {
                                TextButton(
                                    onClick = {
                                        groupPhotoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.testTag("change_group_photo_button")
                                ) {
                                    Text("Change Group Photo")
                                }
                            }
                            Text(room.title, style = MaterialTheme.typography.headlineSmall)
                            Text(
                                "${room.type.uppercase()} • ${room.visibility.uppercase()} • ${room.memberUids.size} members",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (room.inviteCode.isNotBlank()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("SaMiR Invite", room.inviteCode))
                                    }) {
                                        Icon(Icons.Default.ContentCopy, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(room.inviteCode)
                                    }
                                    OutlinedButton(onClick = { showQr = true }) {
                                        Icon(Icons.Default.QrCode, null)
                                        Spacer(Modifier.width(6.dp))
                                        Text("QR Invite")
                                    }
                                }
                            }
                        }
                    }
                }

                if (isAdmin) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Admin Permissions & Rules", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = rulesText, onValueChange = { rulesText = it }, label = { Text("Rules") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                                ToggleRow("Admin-Only Posting (Announcements)", announcementOnly) { announcementOnly = it }
                                ToggleRow("Allow Member Media", allowMedia) { allowMedia = it }
                                ToggleRow("Allow Member Polls", allowPolls) { allowPolls = it }
                                Button(
                                    onClick = {
                                        viewModel.updateGroupSettings(title, description, rulesText, announcementOnly, allowMedia, allowPolls, slowModeSec)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("save_group_settings")
                                ) {
                                    Text("Save Group / Channel Settings")
                                }
                            }
                        }
                    }
                } else if (room.rulesText.isNotBlank()) {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text("Community Rules", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(6.dp))
                                Text(room.rulesText, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                val pending = members.filter { it.status == "pending" }
                if (isAdmin && pending.isNotEmpty()) {
                    item {
                        Text("Pending Join Requests (${pending.size})", style = MaterialTheme.typography.titleMedium)
                    }
                    items(pending, key = { it.memberUid }) { req ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(req.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${req.username}", style = MaterialTheme.typography.bodySmall)
                                }
                                Row {
                                    IconButton(onClick = { viewModel.approveJoinRequest(req) }) {
                                        Icon(Icons.Default.Check, "Approve", tint = MaterialTheme.colorScheme.primary)
                                    }
                                    TextButton(onClick = { viewModel.moderateMember(req.memberUid, remove = true) }) {
                                        Text("Reject", color = CoralRed)
                                    }
                                }
                            }
                        }
                    }
                }

                val activeMembers = members.filter { it.status != "pending" }
                item {
                    Text("Members (${activeMembers.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(activeMembers, key = { it.memberUid }) { member ->
                    var showModMenu by remember { mutableStateOf(false) }
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SaMiRAvatar(name = member.displayName, size = 40.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "@${member.username} • ${member.role} (${member.status})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin && member.memberUid != currentUserId && member.role != "owner") {
                                IconButton(onClick = { showModMenu = true }) {
                                    Icon(Icons.Default.AdminPanelSettings, "Moderate member")
                                }
                                DropdownMenu(expanded = showModMenu, onDismissRequest = { showModMenu = false }) {
                                    DropdownMenuItem(
                                        text = { Text(if (member.role == "admin") "Demote to Member" else "Promote to Admin") },
                                        onClick = {
                                            viewModel.moderateMember(member.memberUid, role = if (member.role == "admin") "member" else "admin")
                                            showModMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (member.status == "muted") "Unmute Member" else "Mute / Restrict") },
                                        onClick = {
                                            viewModel.moderateMember(member.memberUid, status = if (member.status == "muted") "active" else "muted")
                                            showModMenu = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Remove Member", color = CoralRed) },
                                        onClick = {
                                            viewModel.moderateMember(member.memberUid, remove = true)
                                            showModMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { onReportRoom(room.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Report, null, tint = CoralRed)
                        Spacer(Modifier.width(6.dp))
                        Text("Report Group / Channel", color = CoralRed)
                    }
                }
            }
        }
    }

    if (showQr && room != null) {
        QrShareDialog(
            title = room.title,
            subtitle = "Invite code to join on SaMiR",
            qrPayload = room.inviteCode,
            onDismiss = { showQr = false }
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
