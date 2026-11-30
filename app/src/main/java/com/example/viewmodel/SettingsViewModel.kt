package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CryptoEngine
import com.example.data.local.AppPreferences
import com.example.data.local.SettingsDataStore
import com.example.data.repository.AuthRepository
import com.example.data.repository.ChatRepository
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val settingsStore: SettingsDataStore,
    private val authRepo: AuthRepository,
    private val chatRepo: ChatRepository,
    private val currentUserId: String
) : ViewModel() {

    val preferences: StateFlow<AppPreferences> = settingsStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AppPreferences())

    private val _feedback = MutableStateFlow<String?>(null)
    val feedback: StateFlow<String?> = _feedback.asStateFlow()

    fun clearFeedback() {
        _feedback.value = null
    }

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { settingsStore.setAccentPreset(preset) }
    fun setFontScale(scale: Float) = viewModelScope.launch { settingsStore.setFontScale(scale) }
    fun setBubbleCorner(dp: Int) = viewModelScope.launch { settingsStore.setBubbleCorner(dp) }
    fun setWallpaper(mode: String) = viewModelScope.launch { settingsStore.setWallpaper(mode) }
    fun setAnimations(enabled: Boolean) = viewModelScope.launch { settingsStore.setAnimationsEnabled(enabled) }
    fun setDataSaver(enabled: Boolean) = viewModelScope.launch { settingsStore.setDataSaver(enabled) }
    fun setBatterySaver(enabled: Boolean) = viewModelScope.launch { settingsStore.setBatterySaver(enabled) }
    fun setOriginalQuality(enabled: Boolean) = viewModelScope.launch { settingsStore.setOriginalQuality(enabled) }
    fun setAutoDownloadWifi(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoDownloadWifi(enabled) }
    fun setAutoDownloadMobile(enabled: Boolean) = viewModelScope.launch { settingsStore.setAutoDownloadMobile(enabled) }
    fun setDnd(enabled: Boolean) = viewModelScope.launch { settingsStore.setDndEnabled(enabled) }
    fun setNotificationPreviews(enabled: Boolean) = viewModelScope.launch { settingsStore.setNotificationPreviews(enabled) }
    fun setCustomSound(name: String) = viewModelScope.launch { settingsStore.setCustomSound(name) }
    fun setLanguage(code: String) = viewModelScope.launch { settingsStore.setLanguage(code) }
    fun setHighContrast(enabled: Boolean) = viewModelScope.launch { settingsStore.setHighContrast(enabled) }

    fun setPinLock(enabled: Boolean, pin: String?) = viewModelScope.launch {
        settingsStore.setPinLock(enabled, pin)
        _feedback.value = if (enabled) "App Lock enabled" else "App Lock disabled"
    }

    fun setBiometric(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setBiometricEnabled(enabled)
    }

    fun verifyPin(rawPin: String, pinHash: String): Boolean {
        return CryptoEngine.sha256Hex("samir_pin:$rawPin") == pinHash
    }

    fun updateProfileAndPrivacy(
        displayName: String,
        bio: String,
        lastSeenPrivacy: String,
        onlinePrivacy: String,
        photoPrivacy: String,
        aboutPrivacy: String,
        readReceiptsEnabled: Boolean
    ) {
        viewModelScope.launch {
            authRepo.updateProfileSettings(
                currentUserId,
                displayName,
                bio,
                lastSeenPrivacy,
                onlinePrivacy,
                photoPrivacy,
                aboutPrivacy,
                readReceiptsEnabled
            ).onSuccess { _feedback.value = "Privacy & profile saved" }
                .onFailure { _feedback.value = it.localizedMessage ?: "Update failed" }
        }
    }

    fun exportEncryptedBackup(passphrase: String, summaryJson: String) {
        if (passphrase.length < 4) {
            _feedback.value = "Passphrase must be at least 4 characters"
            return
        }
        viewModelScope.launch {
            chatRepo.saveEncryptedBackup(passphrase, summaryJson)
                .onSuccess { _feedback.value = "Encrypted backup synced to cloud vault" }
                .onFailure { _feedback.value = it.localizedMessage ?: "Backup failed" }
        }
    }

    fun decryptCloudBackup(passphrase: String, encryptedBlob: String?) {
        if (encryptedBlob.isNullOrBlank()) {
            _feedback.value = "No cloud backup found yet"
            return
        }
        val restored = CryptoEngine.decryptBackupWithPassphrase(passphrase, encryptedBlob)
        _feedback.value = if (restored != null) {
            "Backup verified (${restored.length} bytes decrypted)"
        } else {
            "Wrong passphrase"
        }
    }
}
