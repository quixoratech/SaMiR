package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.model.CallSession
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyanPulse
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun CallsScreen(
    calls: List<CallSession>,
    contacts: List<ContactEntry>,
    groups: List<Conversation>,
    currentUserId: String,
    onStartCall: (peerUids: List<String>, peerName: String, callType: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingCall by remember { mutableStateOf<Triple<List<String>, String, String>?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val pending = pendingCall ?: return@rememberLauncherForActivityResult
        pendingCall = null
        if (grants[Manifest.permission.RECORD_AUDIO] == true) {
            onStartCall(pending.first, pending.second, pending.third)
        }
    }

    fun launchWithPermissions(peerUids: List<String>, name: String, callType: String) {
        val isVideo = callType.contains("video", ignoreCase = true)
        val hasAudio = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val hasCam = !isVideo || ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (hasAudio && hasCam) {
            onStartCall(peerUids, name, callType)
        } else {
            pendingCall = Triple(peerUids, name, callType)
            val perms = if (isVideo) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
            else arrayOf(Manifest.permission.RECORD_AUDIO)
            permLauncher.launch(perms)
        }
    }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("WebRTC Calls", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Peer-to-peer encrypted audio & HD video with $0 relay cost",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (groups.isNotEmpty()) {
                item {
                    Text("Group Voice & Video Rooms", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(groups, key = { it.id }) { grp ->
                            GlassCard(modifier = Modifier.width(210.dp)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Group, null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Text(grp.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val peers = grp.memberUids.filter { it != currentUserId }
                                                launchWithPermissions(peers, grp.title, "group_audio")
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Voice") }
                                        Button(
                                            onClick = {
                                                val peers = grp.memberUids.filter { it != currentUserId }
                                                launchWithPermissions(peers, grp.title, "group_video")
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Video") }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (contacts.isNotEmpty()) {
                item {
                    Text("Quick Call Contacts", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(contacts, key = { it.id }) { contact ->
                            GlassCard(modifier = Modifier.width(175.dp)) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    SaMiRAvatar(name = contact.displayName, colorIndex = contact.avatarColor, size = 46.dp)
                                    Spacer(Modifier.height(6.dp))
                                    Text(contact.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(
                                            onClick = { launchWithPermissions(listOf(contact.contactUid), contact.displayName, "audio") },
                                            modifier = Modifier.testTag("quick_audio_${contact.contactUid}")
                                        ) {
                                            Icon(Icons.Default.Call, "Voice Call", tint = MaterialTheme.colorScheme.primary)
                                        }
                                        IconButton(
                                            onClick = { launchWithPermissions(listOf(contact.contactUid), contact.displayName, "video") },
                                            modifier = Modifier.testTag("quick_video_${contact.contactUid}")
                                        ) {
                                            Icon(Icons.Default.Videocam, "Video Call", tint = CyanPulse)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text("Call History", style = MaterialTheme.typography.titleMedium)
            }

            if (calls.isEmpty()) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(20.dp)) {
                            Text("No calls yet", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Start a direct or group P2P encrypted call from any chat or contact.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(calls, key = { it.id }) { session ->
                    val isOutgoing = session.callerUid == currentUserId
                    val isMissed = session.status == "missed" || session.status == "declined"
                    val dirIcon = when {
                        isMissed -> Icons.AutoMirrored.Filled.CallMissed
                        isOutgoing -> Icons.AutoMirrored.Filled.CallMade
                        else -> Icons.AutoMirrored.Filled.CallReceived
                    }
                    val iconTint = if (isMissed) CoralRed else MaterialTheme.colorScheme.primary
                    val timeLabel = session.createdAt?.toDate()?.let {
                        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(it)
                    } ?: "Recent"

                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SaMiRAvatar(name = session.callerName.ifBlank { "SaMiR Call" }, size = 44.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(session.callerName.ifBlank { "SaMiR Call" }, style = MaterialTheme.typography.titleSmall)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(dirIcon, null, tint = iconTint, modifier = Modifier.size(14.dp))
                                    Text(
                                        "$timeLabel • ${session.status} (${session.durationSeconds}s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isMissed) CoralRed else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(onClick = {
                                val peers = session.participantUids.filter { it != currentUserId }
                                launchWithPermissions(peers, session.callerName, session.callType)
                            }) {
                                Icon(
                                    imageVector = if (session.callType.contains("video")) Icons.Default.Videocam else Icons.Default.Call,
                                    contentDescription = "Redial",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
