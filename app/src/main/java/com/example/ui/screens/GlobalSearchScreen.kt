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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.local.CachedMessageEntity
import com.example.data.local.SaMiRDatabase
import com.example.data.model.Conversation
import com.example.data.model.UserLookup
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar

private enum class SearchTab(val label: String) {
    ALL("All"),
    CHATS("Chats & Groups"),
    MESSAGES("Messages"),
    MEDIA("Photos & Files"),
    USERS("Gmail Users")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    conversations: List<Conversation>,
    lookupResult: UserLookup?,
    recentSearches: List<String>,
    onSearchUser: (String) -> Unit,
    onOpenConversation: (String) -> Unit,
    onAddAndChat: (UserLookup) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(SearchTab.ALL) }
    var localMessages by remember { mutableStateOf<List<CachedMessageEntity>>(emptyList()) }

    LaunchedEffect(query) {
        val clean = query.trim()
        if (clean.length >= 2) {
            localMessages = SaMiRDatabase.getInstance(context).cachedMessageDao().searchLocal(clean)
        } else {
            localMessages = emptyList()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                title = { Text("Global Search") }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search messages, files, groups, or Gmail...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("global_search_input")
                )
                Button(onClick = { onSearchUser(query) }, modifier = Modifier.testTag("global_user_lookup_btn")) {
                    Icon(Icons.Default.Search, "Search")
                }
            }

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchTab.entries) { entry ->
                    FilterChip(
                        selected = tab == entry,
                        onClick = { tab = entry },
                        label = { Text(entry.label) }
                    )
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                if (query.isBlank() && recentSearches.isNotEmpty()) {
                    item {
                        Text("Recent Searches", style = MaterialTheme.typography.titleSmall)
                        Spacer(Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(recentSearches) { item ->
                                FilterChip(selected = false, onClick = { query = item }, label = { Text(item) })
                            }
                        }
                    }
                }

                if ((tab == SearchTab.ALL || tab == SearchTab.USERS) && lookupResult != null) {
                    item {
                        Text("Gmail Directory Match", style = MaterialTheme.typography.titleSmall)
                    }
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                SaMiRAvatar(name = lookupResult.displayName, colorIndex = lookupResult.avatarColor, size = 44.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(lookupResult.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text("@${lookupResult.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Button(onClick = { onAddAndChat(lookupResult) }) { Text("Chat") }
                            }
                        }
                    }
                }

                if (tab == SearchTab.ALL || tab == SearchTab.CHATS) {
                    val matchedConvs = conversations.filter {
                        query.isBlank() || it.title.contains(query, ignoreCase = true) ||
                            it.description.contains(query, ignoreCase = true) ||
                            it.lastMessagePreview.contains(query, ignoreCase = true)
                    }
                    if (matchedConvs.isNotEmpty()) {
                        item { Text("Chats, Groups & Channels", style = MaterialTheme.typography.titleSmall) }
                        items(matchedConvs, key = { it.id }) { conv ->
                            GlassCard(onClick = { onOpenConversation(conv.id) }, modifier = Modifier.fillMaxWidth()) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    SaMiRAvatar(name = conv.title, colorIndex = conv.avatarColor, size = 42.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(conv.title, style = MaterialTheme.typography.titleSmall)
                                        Text(conv.lastMessagePreview, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                }

                if (tab == SearchTab.ALL || tab == SearchTab.MESSAGES || tab == SearchTab.MEDIA) {
                    val filteredMsgs = if (tab == SearchTab.MEDIA) {
                        localMessages.filter { it.type in listOf("image", "file", "voice") }
                    } else {
                        localMessages
                    }
                    if (filteredMsgs.isNotEmpty()) {
                        item { Text("Cached Messages & Media", style = MaterialTheme.typography.titleSmall) }
                        items(filteredMsgs, key = { it.msgId }) { m ->
                            GlassCard(onClick = { onOpenConversation(m.convId) }, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${m.senderName} • ${m.type.uppercase()}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.height(2.dp))
                                    Text(m.displayText, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
