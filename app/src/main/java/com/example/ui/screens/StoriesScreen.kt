package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.MediaCompression
import com.example.data.model.ContactEntry
import com.example.data.model.StatusStory
import com.example.data.model.UserPublic
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar
import com.example.viewmodel.UiState

@Composable
fun StoriesScreen(
    statusesState: UiState<List<StatusStory>>,
    currentUser: UserPublic?,
    contacts: List<ContactEntry>,
    currentUserId: String,
    onPublishText: (text: String, caption: String, bgHex: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onPublishImage: (uri: Uri, caption: String, privacyMode: String, audienceUids: List<String>) -> Unit,
    onMarkViewed: (StatusStory) -> Unit,
    onReact: (StatusStory, String) -> Unit,
    onArchive: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    var showComposer by remember { mutableStateOf(false) }
    var activeStory by remember { mutableStateOf<StatusStory?>(null) }
    var showArchivedOnly by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showComposer = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_story_fab")
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Post 24h Story")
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
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Stories", style = MaterialTheme.typography.headlineMedium)
                    Text("24-hour status updates with custom privacy", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                FilterChip(
                    selected = showArchivedOnly,
                    onClick = { showArchivedOnly = !showArchivedOnly },
                    leadingIcon = { Icon(Icons.Default.Archive, null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Archive") }
                )
            }

            when (statusesState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                is UiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(statusesState.message, color = MaterialTheme.colorScheme.error) }
                is UiState.Success -> {
                    val list = statusesState.data.filter { if (showArchivedOnly) it.archived else !it.archived }
                    if (list.isNotEmpty()) {
                        LazyRow(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(list, key = { it.id }) { st ->
                                val unseen = currentUserId !in st.viewerUids && st.authorUid != currentUserId
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clickable {
                                            activeStory = st
                                            onMarkViewed(st)
                                        }
                                        .testTag("story_ring_${st.id}")
                                ) {
                                    SaMiRAvatar(
                                        name = st.authorName,
                                        colorIndex = st.authorAvatarColor,
                                        size = 62.dp,
                                        ringGradient = unseen
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (st.authorUid == currentUserId) "You" else st.authorName.substringBefore(" "),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    if (list.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            GlassCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(if (showArchivedOnly) "No archived stories" else "No active 24h stories", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Share a text update, photo story, or caption with selected friends.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(list, key = { it.id }) { st ->
                                GlassCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        activeStory = st
                                        onMarkViewed(st)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SaMiRAvatar(
                                            name = st.authorName,
                                            colorIndex = st.authorAvatarColor,
                                            size = 46.dp,
                                            ringGradient = currentUserId !in st.viewerUids
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(st.authorName, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                st.caption ?: st.textContent ?: "Photo Story",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Visibility, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Spacer(Modifier.width(4.dp))
                                            Text("${st.viewerUids.size}", style = MaterialTheme.typography.labelMedium)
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

    if (showComposer) {
        var textBody by remember { mutableStateOf("") }
        var caption by remember { mutableStateOf("") }
        var bgHex by remember { mutableStateOf("#10B981") }
        var privacyMode by remember { mutableStateOf("all") }
        var pickedUids by remember { mutableStateOf<Set<String>>(emptySet()) }
        var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

        val photoPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri -> selectedImageUri = uri }

        AlertDialog(
            onDismissRequest = { showComposer = false },
            title = { Text("Create 24h Story") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (selectedImageUri != null) "Photo selected" else "Pick Story Photo (Optional)")
                    }
                    if (selectedImageUri == null) {
                        OutlinedTextField(
                            value = textBody,
                            onValueChange = { textBody = it },
                            label = { Text("Story text") },
                            modifier = Modifier.fillMaxWidth().testTag("story_text_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("#10B981" to "Emerald", "#06B6D4" to "Cyan", "#6366F1" to "Indigo").forEach { (hex, label) ->
                                FilterChip(selected = bgHex == hex, onClick = { bgHex = hex }, label = { Text(label) })
                            }
                        }
                    }
                    OutlinedTextField(
                        value = caption,
                        onValueChange = { caption = it },
                        label = { Text("Caption (optional)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Privacy Audience:", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("all" to "Contacts", "only" to "Selected", "except" to "Hide From").forEach { (m, label) ->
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
                        val uri = selectedImageUri
                        if (uri != null) {
                            onPublishImage(uri, caption, privacyMode, audience)
                        } else {
                            onPublishText(textBody, caption, bgHex, privacyMode, audience)
                        }
                        showComposer = false
                    },
                    modifier = Modifier.testTag("publish_story_button")
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showComposer = false }) { Text("Cancel") } }
        )
    }

    if (activeStory != null) {
        val story = activeStory!!
        val bgColor = runCatching { Color(android.graphics.Color.parseColor(story.bgColorHex ?: "#090C10")) }
            .getOrDefault(MaterialTheme.colorScheme.background)
        val bitmap = remember(story.mediaBase64) {
            story.mediaBase64?.let { MediaCompression.decodeBitmapFromBase64(it)?.asImageBitmap() }
        }

        Dialog(
            onDismissRequest = { activeStory = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(20.dp)
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = "Story image",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SaMiRAvatar(story.authorName, story.authorAvatarColor, size = 38.dp)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(story.authorName, color = Color.White, fontWeight = FontWeight.Bold)
                            Text("${story.viewerUids.size} views", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                    Row {
                        if (story.authorUid == currentUserId) {
                            IconButton(onClick = {
                                onArchive(story.id, !story.archived)
                                activeStory = null
                            }) {
                                Icon(Icons.Default.Archive, "Archive Story", tint = Color.White)
                            }
                        }
                        IconButton(onClick = { activeStory = null }) {
                            Icon(Icons.Default.Close, "Close Story", tint = Color.White)
                        }
                    }
                }

                if (!story.textContent.isNullOrBlank()) {
                    Text(
                        text = story.textContent,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center).padding(16.dp)
                    )
                }

                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!story.caption.isNullOrBlank()) {
                        Text(story.caption, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(10.dp))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf("❤️", "🔥", "😂", "👏", "😮").forEach { emoji ->
                            TextButton(onClick = { onReact(story, emoji) }) {
                                Text(emoji, style = MaterialTheme.typography.headlineSmall)
                            }
                        }
                    }
                }
            }
        }
    }
}
