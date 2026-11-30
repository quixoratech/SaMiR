package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.MediaCompression
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.ui.components.AudioWaveformBar
import com.example.ui.components.GlassCard
import com.example.ui.components.parseFormattedMessage
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.LocalSaMiRThemeExtras
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun ChatMessageBubble(
    msg: ChatMessage,
    displayText: String,
    isMine: Boolean,
    currentUserId: String,
    bubbleRadiusDp: Int,
    translatedText: String?,
    chunkedBase64: String?,
    isPlayingVoice: Boolean,
    playbackSpeed: Float,
    onLongPress: () -> Unit,
    onRequestChunkLoad: () -> Unit,
    onToggleVoicePlay: () -> Unit,
    onCycleSpeed: () -> Unit,
    onVotePoll: (Int) -> Unit,
    onOpenFullImage: (String) -> Unit,
    onOpenViewOnce: () -> Unit
) {
    val extras = LocalSaMiRThemeExtras.current
    LaunchedEffect(msg.id, msg.hasChunkedMedia) {
        if (msg.hasChunkedMedia && chunkedBase64 == null) {
            onRequestChunkLoad()
        }
    }

    val bubbleBg = if (isMine) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
    } else {
        extras.glassSurface
    }
    val bubbleBorder = if (isMine) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    } else {
        extras.glassBorder
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = bubbleRadiusDp.dp,
                topEnd = bubbleRadiusDp.dp,
                bottomStart = if (isMine) bubbleRadiusDp.dp else 6.dp,
                bottomEnd = if (isMine) 6.dp else bubbleRadiusDp.dp
            ),
            color = bubbleBg,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .border(
                    width = 1.dp,
                    color = bubbleBorder,
                    shape = RoundedCornerShape(
                        topStart = bubbleRadiusDp.dp,
                        topEnd = bubbleRadiusDp.dp,
                        bottomStart = if (isMine) bubbleRadiusDp.dp else 6.dp,
                        bottomEnd = if (isMine) 6.dp else bubbleRadiusDp.dp
                    )
                )
                .combinedClickable(
                    onClick = {
                        val b64 = msg.mediaInlineBase64 ?: chunkedBase64
                        if (msg.type == "image" && !b64.isNullOrBlank() && !msg.deleted) {
                            if (msg.viewOnce) {
                                if (currentUserId !in msg.viewedByUids) {
                                    onOpenViewOnce()
                                    onOpenFullImage(b64)
                                }
                            } else {
                                onOpenFullImage(b64)
                            }
                        }
                    },
                    onLongClick = onLongPress
                )
                .testTag("message_bubble_${msg.id}")
        ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                if (!isMine) {
                    Text(
                        text = msg.senderName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(2.dp))
                }
                if (!msg.forwardedFrom.isNullOrBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.Forward, null, modifier = Modifier.size(12.dp), tint = CyanPulse)
                        Spacer(Modifier.width(4.dp))
                        Text("Forwarded from ${msg.forwardedFrom}", style = MaterialTheme.typography.labelSmall, color = CyanPulse)
                    }
                    Spacer(Modifier.height(3.dp))
                }
                if (!msg.replyToPreview.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.4f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = msg.replyToPreview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }

                when {
                    msg.deleted -> {
                        Text(
                            text = "This message was deleted",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    msg.type == "image" -> {
                        val b64 = msg.mediaInlineBase64 ?: chunkedBase64
                        if (msg.viewOnce && currentUserId in msg.viewedByUids && !isMine) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                                Icon(Icons.Default.VisibilityOff, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Opened (View Once)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else if (msg.viewOnce && !isMine) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                                Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Tap to view View-Once Photo", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            }
                        } else if (!b64.isNullOrBlank()) {
                            val bmp = remember(b64) { MediaCompression.decodeBitmapFromBase64(b64) }
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = msg.mediaName ?: "Shared photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            } else {
                                Text("Photo: ${msg.mediaName ?: "image"}", style = MaterialTheme.typography.bodyMedium)
                            }
                        } else {
                            Text("Loading photo...", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    msg.type == "voice" -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            IconButton(
                                onClick = onToggleVoicePlay,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                    .testTag("voice_play_${msg.id}")
                            ) {
                                Icon(
                                    imageVector = if (isPlayingVoice) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlayingVoice) "Pause voice note" else "Play voice note",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            AudioWaveformBar(
                                isPlaying = isPlayingVoice,
                                accentColor = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable(onClick = onCycleSpeed)
                            ) {
                                Text(
                                    text = "${playbackSpeed}x",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text("${msg.mediaDurationSec}s Voice Note", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    msg.type == "file" -> {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            Icon(Icons.Default.Description, null, tint = CyanPulse, modifier = Modifier.size(26.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(msg.mediaName ?: "Document", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("${(msg.mediaSizeBytes / 1024L).coerceAtLeast(1L)} KB • ${msg.mediaMimeType ?: "file"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    msg.type == "location" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(6.dp))
                            Text(displayText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    msg.type == "contact" -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Person, null, tint = CyanPulse)
                            Spacer(Modifier.width(6.dp))
                            Text(displayText, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    msg.type == "poll" || msg.type == "quiz" -> {
                        Text(
                            text = if (msg.pollQuiz) "Quiz: ${msg.pollQuestion ?: displayText}" else "Poll: ${msg.pollQuestion ?: displayText}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        val totalVotes = msg.pollVotes.size.coerceAtLeast(1)
                        val myVote = msg.pollVotes[currentUserId]?.toInt()
                        msg.pollOptions.forEachIndexed { idx, opt ->
                            val count = msg.pollVotes.values.count { it.toInt() == idx }
                            val ratio = count.toFloat() / totalVotes.toFloat()
                            val isSelected = myVote == idx
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                        else MaterialTheme.colorScheme.background.copy(alpha = 0.35f)
                                    )
                                    .clickable { onVotePoll(idx) }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (msg.pollQuiz && myVote != null && idx.toLong() == msg.pollCorrectIndex) "✓ $opt" else opt,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text("$count", style = MaterialTheme.typography.labelSmall)
                                }
                                Spacer(Modifier.height(3.dp))
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                                )
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = parseFormattedMessage(displayText),
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                if (!translatedText.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Surface(
                        color = CyanPulse.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = translatedText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (msg.reactions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        msg.reactions.values.groupingBy { it }.eachCount().forEach { (emoji, count) ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f)
                            ) {
                                Text(
                                    text = "$emoji $count",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.align(Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (msg.encrypted) {
                        Icon(Icons.Default.Lock, "Encrypted", modifier = Modifier.size(11.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                    if (currentUserId in msg.starredByUids) {
                        Icon(Icons.Default.Star, "Starred", modifier = Modifier.size(12.dp), tint = AmberGold)
                    }
                    if (msg.silent) {
                        Text("Silent", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (msg.edited) {
                        Text("edited", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val tsText = msg.createdAt?.toDate()?.let {
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(it)
                    } ?: "now"
                    Text(tsText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (isMine) {
                        val readByOthers = msg.readByUids.any { it != currentUserId }
                        val deliveredOthers = msg.deliveredToUids.any { it != currentUserId }
                        Icon(
                            imageVector = if (readByOthers || deliveredOthers) Icons.Default.DoneAll else Icons.Default.Check,
                            contentDescription = if (readByOthers) "Read" else "Delivered",
                            tint = if (readByOthers) CyanPulse else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessageActionsSheet(
    msg: ChatMessage,
    isMine: Boolean,
    onDismiss: () -> Unit,
    onReact: (String) -> Unit,
    onReply: () -> Unit,
    onForward: () -> Unit,
    onCopy: () -> Unit,
    onPin: () -> Unit,
    onStar: () -> Unit,
    onBookmark: () -> Unit,
    onTranslate: () -> Unit,
    onTranscribe: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("❤️", "👍", "🔥", "😂", "👏", "😮").forEach { emoji ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable { onReact(emoji); onDismiss() }
                    ) {
                        Text(emoji, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            SheetAction(Icons.AutoMirrored.Filled.Reply, "Reply") { onReply(); onDismiss() }
            SheetAction(Icons.AutoMirrored.Filled.Forward, "Forward") { onForward(); onDismiss() }
            SheetAction(Icons.Default.ContentCopy, "Copy Text") { onCopy(); onDismiss() }
            SheetAction(Icons.Default.PushPin, "Pin Message") { onPin(); onDismiss() }
            SheetAction(Icons.Default.Star, "Star / Unstar") { onStar(); onDismiss() }
            SheetAction(Icons.Default.BookmarkAdd, "Save to Bookmarks Vault") { onBookmark(); onDismiss() }
            SheetAction(Icons.Default.Translate, "Translate with SaMiR AI") { onTranslate(); onDismiss() }
            if (msg.type == "voice") {
                SheetAction(Icons.Default.GraphicEq, "Transcribe Voice Note (AI)") { onTranscribe(); onDismiss() }
            }
            if (isMine && msg.type == "text" && !msg.deleted) {
                SheetAction(Icons.Default.Edit, "Edit Message") { onEdit(); onDismiss() }
            }
            if (isMine && !msg.deleted) {
                SheetAction(Icons.Default.Delete, "Delete Message") { onDelete(); onDismiss() }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(12.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
fun CreatePollDialog(
    onDismiss: () -> Unit,
    onCreate: (question: String, options: List<String>, isQuiz: Boolean, correctIndex: Int) -> Unit
) {
    var question by remember { mutableStateOf("") }
    var opt1 by remember { mutableStateOf("") }
    var opt2 by remember { mutableStateOf("") }
    var opt3 by remember { mutableStateOf("") }
    var isQuiz by remember { mutableStateOf(false) }
    var correctIdx by remember { mutableIntStateOf(0) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Poll or Quiz") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text("Question") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = opt1, onValueChange = { opt1 = it }, label = { Text("Option 1") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = opt2, onValueChange = { opt2 = it }, label = { Text("Option 2") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = opt3, onValueChange = { opt3 = it }, label = { Text("Option 3 (optional)") }, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Quiz Mode (mark right answer)")
                    Switch(checked = isQuiz, onCheckedChange = { isQuiz = it })
                }
                if (isQuiz) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0, 1, 2).forEach { idx ->
                            OutlinedButton(onClick = { correctIdx = idx }) {
                                Text(if (correctIdx == idx) "✓ #${idx + 1}" else "#${idx + 1}")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val opts = listOf(opt1, opt2, opt3).map { it.trim() }.filter { it.isNotBlank() }
                if (question.isNotBlank() && opts.size >= 2) {
                    onCreate(question.trim(), opts, isQuiz, correctIdx)
                    onDismiss()
                }
            }) { Text("Post") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun DisappearingTimerDialog(
    currentSeconds: Long,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
) {
    val options = listOf(
        0L to "Off",
        300L to "5 Minutes",
        3600L to "1 Hour",
        86400L to "24 Hours",
        604800L to "7 Days"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Disappearing Messages") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (sec, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(sec); onDismiss() }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label)
                        if (sec == currentSeconds) {
                            Icon(Icons.Default.Check, null, tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

@Composable
fun ForwardTargetDialog(
    conversations: List<Conversation>,
    onDismiss: () -> Unit,
    onPick: (Conversation) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Forward Message To") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                conversations.take(10).forEach { conv ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(conv); onDismiss() }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(conv.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun FullScreenMediaDialog(base64: String, onDismiss: () -> Unit) {
    val bmp = remember(base64) { MediaCompression.decodeBitmapFromBase64(base64) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Full screen image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
            ) {
                Icon(Icons.Default.Close, "Close media", tint = Color.White)
            }
        }
    }
}

@Composable
fun ScheduleMessageDialog(
    onDismiss: () -> Unit,
    onScheduleSecondsFromNow: (Long) -> Unit
) {
    val choices = listOf(
        60L to "In 1 minute",
        900L to "In 15 minutes",
        3600L to "In 1 hour",
        86400L to "Tomorrow (24h)"
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Message") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { (sec, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onScheduleSecondsFromNow(System.currentTimeMillis() + sec * 1000L)
                                onDismiss()
                            }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(10.dp))
                        Text(label)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
