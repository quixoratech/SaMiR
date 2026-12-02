package com.example.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserPrivate
import com.example.data.model.UserPublic
import com.example.ui.components.GlassCard
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.CoralRed
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.SettingsViewModel
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    profile: UserPublic?,
    privateVault: UserPrivate?,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()

    var displayName by remember(profile?.userId) { mutableStateOf(profile?.displayName.orEmpty()) }
    var bio by remember(profile?.userId) { mutableStateOf(profile?.bio.orEmpty()) }
    var lastSeenPrivacy by remember(profile?.userId) { mutableStateOf(profile?.lastSeenPrivacy ?: "everyone") }
    var onlinePrivacy by remember(profile?.userId) { mutableStateOf(profile?.onlinePrivacy ?: "everyone") }
    var photoPrivacy by remember(profile?.userId) { mutableStateOf(profile?.photoPrivacy ?: "everyone") }
    var aboutPrivacy by remember(profile?.userId) { mutableStateOf(profile?.aboutPrivacy ?: "everyone") }
    var readReceipts by remember(profile?.userId) { mutableStateOf(profile?.readReceiptsEnabled ?: true) }

    var showPinDialog by remember { mutableStateOf(false) }
    var backupPassphrase by remember { mutableStateOf("") }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Text("Settings & Privacy", style = MaterialTheme.typography.headlineMedium)
                if (!feedback.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    GlassCard(onClick = { viewModel.clearFeedback() }, modifier = Modifier.fillMaxWidth()) {
                        Text(feedback!!, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            // Gmail Identity & Profile
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SaMiRAvatar(
                                name = profile?.displayName ?: "SaMiR",
                                colorIndex = profile?.avatarColor ?: 0L,
                                size = 56.dp,
                                online = true
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text("@${profile?.username.orEmpty()}", style = MaterialTheme.typography.titleMedium)
                                Text(privateVault?.email.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Display Name") }, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("About / Bio") }, modifier = Modifier.fillMaxWidth())

                        Text("Privacy Visibility", style = MaterialTheme.typography.titleSmall)
                        PrivacySelector("Last Seen", lastSeenPrivacy) { lastSeenPrivacy = it }
                        PrivacySelector("Online Status", onlinePrivacy) { onlinePrivacy = it }
                        PrivacySelector("Profile Photo", photoPrivacy) { photoPrivacy = it }
                        PrivacySelector("About Info", aboutPrivacy) { aboutPrivacy = it }
                        SettingsSwitch("Read Receipts", readReceipts) { readReceipts = it }

                        Button(
                            onClick = {
                                viewModel.updateProfileAndPrivacy(
                                    displayName, bio, lastSeenPrivacy, onlinePrivacy, photoPrivacy, aboutPrivacy, readReceipts
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("save_privacy_button")
                        ) { Text("Save Profile & Privacy") }
                    }
                }
            }

            // Security, App Lock & Encrypted Cloud Vault
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Security & E2EE Vault", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Active Session: ${privateVault?.activeSessionInfo ?: "This Android device"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("App Lock (4-Digit PIN)")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { showPinDialog = true }, modifier = Modifier.testTag("set_pin_button")) {
                                    Icon(Icons.Default.Lock, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (prefs.appLockEnabled) "Change PIN" else "Set PIN")
                                }
                                if (prefs.appLockEnabled) {
                                    TextButton(onClick = { viewModel.setPinLock(false, null) }) { Text("Off") }
                                }
                            }
                        }
                        SettingsSwitch("Fingerprint / Biometric Unlock", prefs.biometricEnabled) { viewModel.setBiometric(it) }

                        OutlinedTextField(
                            value = backupPassphrase,
                            onValueChange = { backupPassphrase = it },
                            label = { Text("Backup Vault Passphrase") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    val summary = "user=${profile?.username};email=${privateVault?.email};time=${System.currentTimeMillis()}"
                                    viewModel.exportEncryptedBackup(backupPassphrase, summary)
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Encrypt Backup") }
                            OutlinedButton(
                                onClick = { viewModel.decryptCloudBackup(backupPassphrase, privateVault?.encryptedBackupJson) },
                                modifier = Modifier.weight(1f)
                            ) { Text("Verify Backup") }
                        }
                    }
                }
            }

            // Appearance & Theme Customization
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Obsidian Glass Appearance", style = MaterialTheme.typography.titleMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(ThemeMode.entries) { mode ->
                                FilterChip(
                                    selected = prefs.themeMode == mode,
                                    onClick = { viewModel.setThemeMode(mode) },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Text("Accent Glow Preset", style = MaterialTheme.typography.labelLarge)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(AccentPreset.entries) { preset ->
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(preset.primary)
                                        .clickable { viewModel.setAccentPreset(preset) }
                                        .testTag("accent_${preset.name.lowercase()}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (prefs.accentPreset == preset) {
                                        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(MaterialTheme.colorScheme.background))
                                    }
                                }
                            }
                        }
                        Text("Chat Bubble Radius (${prefs.bubbleCornerDp}dp)", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = prefs.bubbleCornerDp.toFloat(),
                            onValueChange = { viewModel.setBubbleCorner(it.toInt()) },
                            valueRange = 8f..28f
                        )
                        Text("Typography Scale (${String.format(Locale.US, "%.1fx", prefs.fontScale)})", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = prefs.fontScale,
                            onValueChange = { viewModel.setFontScale(it) },
                            valueRange = 0.85f..1.3f
                        )
                        SettingsSwitch("Smooth Animations", prefs.animationsEnabled) { viewModel.setAnimations(it) }
                        SettingsSwitch("High Contrast Text", prefs.highContrastMode) { viewModel.setHighContrast(it) }
                    }
                }
            }

            // Notifications, Media & Performance
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Notifications, Media & Data", style = MaterialTheme.typography.titleMedium)
                        SettingsSwitch("Do Not Disturb", prefs.dndEnabled) { viewModel.setDnd(it) }
                        SettingsSwitch("Show Message Previews", prefs.notificationPreviews) { viewModel.setNotificationPreviews(it) }
                        SettingsSwitch("Auto-Download on Wi-Fi", prefs.autoDownloadWifi) { viewModel.setAutoDownloadWifi(it) }
                        SettingsSwitch("Auto-Download on Mobile Data", prefs.autoDownloadMobile) { viewModel.setAutoDownloadMobile(it) }
                        SettingsSwitch("Send Original Quality Media", prefs.originalQualityMedia) { viewModel.setOriginalQuality(it) }
                        SettingsSwitch("Data Saver Mode", prefs.dataSaverMode) { viewModel.setDataSaver(it) }
                        SettingsSwitch("Battery Saver Mode", prefs.batterySaverMode) { viewModel.setBatterySaver(it) }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(listOf("en" to "English", "es" to "Español", "ar" to "العربية", "hi" to "हिन्दी")) { (code, label) ->
                                FilterChip(
                                    selected = prefs.languageCode == code,
                                    onClick = { viewModel.setLanguage(code) },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }
            }

            // Sign Out
            item {
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, null, tint = CoralRed)
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out from Gmail Account", color = CoralRed)
                }
            }
        }
    }

    if (showPinDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text("Set 4-Digit App Lock PIN") },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 4 && it.all { c -> c.isDigit() }) pinInput = it },
                    label = { Text("4-digit PIN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pin_setup_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (pinInput.length == 4) {
                        viewModel.setPinLock(true, pinInput)
                        showPinDialog = false
                    }
                }) { Text("Enable Lock") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun PrivacySelector(label: String, selected: String, onSelect: (String) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("everyone", "contacts", "nobody").forEach { opt ->
                FilterChip(
                    selected = selected == opt,
                    onClick = { onSelect(opt) },
                    label = { Text(opt.replaceFirstChar { it.uppercase() }) }
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitch(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
