package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.ContactEntry
import com.example.data.model.SavedNote
import com.example.data.model.UserLookup
import com.example.data.model.UserPrivate
import com.example.data.model.UserPublic
import com.example.ui.components.GlassCard
import com.example.ui.components.QrShareDialog
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.CyanPulse

@Composable
fun ExploreContactsScreen(
    profile: UserPublic?,
    privateVault: UserPrivate?,
    contacts: List<ContactEntry>,
    savedNotes: List<SavedNote>,
    lookupResult: UserLookup?,
    onSearchFriend: (String) -> Unit,
    onAddAndChat: (UserLookup) -> Unit,
    onOpenContactChat: (ContactEntry) -> Unit,
    onJoinInvite: (String) -> Unit,
    onSaveNote: (title: String, content: String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onOpenAiAssistant: () -> Unit,
    onUnblockUser: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var showProfileQr by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Contacts & Vault", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Connect directly via Gmail address or @username — zero phone numbers required",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Profile QR & Join Invite Row
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showProfileQr = true },
                        modifier = Modifier.weight(1f).testTag("my_qr_button")
                    ) {
                        Icon(Icons.Default.QrCode, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("My Profile QR")
                    }
                    OutlinedButton(
                        onClick = { showJoinDialog = true },
                        modifier = Modifier.weight(1f).testTag("explore_join_invite")
                    ) {
                        Icon(Icons.Default.QrCodeScanner, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Join Invite")
                    }
                }
            }

            // SaMiR AI Assistant Shortcut
            item {
                GlassCard(onClick = onOpenAiAssistant, modifier = Modifier.fillMaxWidth().testTag("explore_ai_card")) {
                    Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AutoAwesome, null, tint = CyanPulse, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SaMiR AI Companion (Free Gemini)", style = MaterialTheme.typography.titleMedium)
                            Text("Draft replies, translate, summarize & brainstorm", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Find Friends via Gmail or Username
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Find Friends by Gmail or @username", style = MaterialTheme.typography.titleMedium)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                placeholder = { Text("friend@gmail.com or username") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("gmail_lookup_input")
                            )
                            Button(
                                onClick = { onSearchFriend(query) },
                                modifier = Modifier.testTag("gmail_lookup_button")
                            ) {
                                Icon(Icons.Default.Search, "Find")
                            }
                        }
                        if (lookupResult != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SaMiRAvatar(name = lookupResult.displayName, colorIndex = lookupResult.avatarColor, size = 44.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lookupResult.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${lookupResult.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Button(
                                    onClick = { onAddAndChat(lookupResult) },
                                    modifier = Modifier.testTag("add_and_chat_button")
                                ) {
                                    Text("Chat")
                                }
                            }
                        }
                    }
                }
            }

            // Contacts List
            item {
                Text("Contacts (${contacts.size})", style = MaterialTheme.typography.titleMedium)
            }
            if (contacts.isEmpty()) {
                item {
                    Text(
                        "Search any friend's Gmail above to add them and start an E2EE chat.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(contacts, key = { it.id }) { contact ->
                    GlassCard(onClick = { onOpenContactChat(contact) }, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            SaMiRAvatar(name = contact.displayName, colorIndex = contact.avatarColor, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                Text("@${contact.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Message", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            // Saved Messages & Personal Notes Vault
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved Notes & Bookmarks", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(onClick = { showNoteDialog = true }, modifier = Modifier.testTag("add_saved_note_button")) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Note")
                    }
                }
            }
            if (savedNotes.isEmpty()) {
                item {
                    Text(
                        "Bookmark any message or save personal cloud notes here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(savedNotes, key = { it.id }) { note ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Bookmark, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(note.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(note.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { onDeleteNote(note.id) }) {
                                Icon(Icons.Default.Delete, "Delete note")
                            }
                        }
                    }
                }
            }

            // Blocked Users
            val blocked = privateVault?.blockedUids.orEmpty()
            if (blocked.isNotEmpty()) {
                item {
                    Text("Blocked Users (${blocked.size})", style = MaterialTheme.typography.titleMedium)
                }
                items(blocked) { bUid ->
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("User ID: ${bUid.take(12)}...", style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { onUnblockUser(bUid) }) { Text("Unblock") }
                        }
                    }
                }
            }
        }
    }

    if (showProfileQr && profile != null) {
        QrShareDialog(
            title = profile.displayName,
            subtitle = "Scan to connect on SaMiR without phone numbers",
            qrPayload = "@${profile.username}",
            onDismiss = { showProfileQr = false }
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join via Invite Code") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Invite code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onJoinInvite(code)
                    showJoinDialog = false
                }) { Text("Join") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNoteDialog) {
        var title by remember { mutableStateOf("") }
        var content by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNoteDialog = false },
            title = { Text("Save Personal Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Note content") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveNote(title, content)
                    showNoteDialog = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showNoteDialog = false }) { Text("Cancel") } }
        )
    }
}
