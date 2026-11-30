package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.CryptoEngine
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.saMiRDataStore: DataStore<Preferences> by preferencesDataStore(name = "samir_settings")

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.EMERALD,
    val fontScale: Float = 1.0f,
    val bubbleCornerDp: Int = 20,
    val wallpaperMode: String = "obsidian_prism",
    val animationsEnabled: Boolean = true,
    val appLockEnabled: Boolean = false,
    val pinHash: String = "",
    val biometricEnabled: Boolean = false,
    val dataSaverMode: Boolean = false,
    val batterySaverMode: Boolean = false,
    val originalQualityMedia: Boolean = false,
    val autoDownloadWifi: Boolean = true,
    val autoDownloadMobile: Boolean = false,
    val dndEnabled: Boolean = false,
    val notificationPreviews: Boolean = true,
    val customSoundName: String = "Emerald Chime",
    val languageCode: String = "en",
    val highContrastMode: Boolean = false
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT = stringPreferencesKey("accent_preset")
        val FONT_SCALE = floatPreferencesKey("font_scale")
        val BUBBLE_RADIUS = intPreferencesKey("bubble_radius")
        val WALLPAPER = stringPreferencesKey("wallpaper_mode")
        val ANIMATIONS = booleanPreferencesKey("animations_enabled")
        val APP_LOCK = booleanPreferencesKey("app_lock_enabled")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BIOMETRIC = booleanPreferencesKey("biometric_enabled")
        val DATA_SAVER = booleanPreferencesKey("data_saver_mode")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver_mode")
        val ORIGINAL_QUALITY = booleanPreferencesKey("original_quality_media")
        val AUTO_DL_WIFI = booleanPreferencesKey("auto_download_wifi")
        val AUTO_DL_MOBILE = booleanPreferencesKey("auto_download_mobile")
        val DND = booleanPreferencesKey("dnd_enabled")
        val PREVIEWS = booleanPreferencesKey("notification_previews")
        val SOUND = stringPreferencesKey("custom_sound")
        val LANGUAGE = stringPreferencesKey("language_code")
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast_mode")
    }

    val preferencesFlow: Flow<AppPreferences> = context.saMiRDataStore.data.map { prefs ->
        AppPreferences(
            themeMode = ThemeMode.entries.firstOrNull { it.name == prefs[Keys.THEME_MODE] } ?: ThemeMode.DARK,
            accentPreset = AccentPreset.entries.firstOrNull { it.name == prefs[Keys.ACCENT] } ?: AccentPreset.EMERALD,
            fontScale = prefs[Keys.FONT_SCALE] ?: 1.0f,
            bubbleCornerDp = prefs[Keys.BUBBLE_RADIUS] ?: 20,
            wallpaperMode = prefs[Keys.WALLPAPER] ?: "obsidian_prism",
            animationsEnabled = prefs[Keys.ANIMATIONS] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            pinHash = prefs[Keys.PIN_HASH] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC] ?: false,
            dataSaverMode = prefs[Keys.DATA_SAVER] ?: false,
            batterySaverMode = prefs[Keys.BATTERY_SAVER] ?: false,
            originalQualityMedia = prefs[Keys.ORIGINAL_QUALITY] ?: false,
            autoDownloadWifi = prefs[Keys.AUTO_DL_WIFI] ?: true,
            autoDownloadMobile = prefs[Keys.AUTO_DL_MOBILE] ?: false,
            dndEnabled = prefs[Keys.DND] ?: false,
            notificationPreviews = prefs[Keys.PREVIEWS] ?: true,
            customSoundName = prefs[Keys.SOUND] ?: "Emerald Chime",
            languageCode = prefs[Keys.LANGUAGE] ?: "en",
            highContrastMode = prefs[Keys.HIGH_CONTRAST] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.saMiRDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.saMiRDataStore.edit { it[Keys.ACCENT] = preset.name }
    }

    suspend fun setFontScale(scale: Float) {
        context.saMiRDataStore.edit { it[Keys.FONT_SCALE] = scale }
    }

    suspend fun setBubbleCorner(dp: Int) {
        context.saMiRDataStore.edit { it[Keys.BUBBLE_RADIUS] = dp }
    }

    suspend fun setWallpaper(mode: String) {
        context.saMiRDataStore.edit { it[Keys.WALLPAPER] = mode }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.ANIMATIONS] = enabled }
    }

    suspend fun setPinLock(enabled: Boolean, rawPin: String? = null) {
        context.saMiRDataStore.edit { prefs ->
            prefs[Keys.APP_LOCK] = enabled
            if (!rawPin.isNullOrBlank()) {
                prefs[Keys.PIN_HASH] = CryptoEngine.sha256Hex("samir_pin:$rawPin")
            }
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.BIOMETRIC] = enabled }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun setBatterySaver(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.BATTERY_SAVER] = enabled }
    }

    suspend fun setOriginalQuality(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.ORIGINAL_QUALITY] = enabled }
    }

    suspend fun setAutoDownloadWifi(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.AUTO_DL_WIFI] = enabled }
    }

    suspend fun setAutoDownloadMobile(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.AUTO_DL_MOBILE] = enabled }
    }

    suspend fun setDndEnabled(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.DND] = enabled }
    }

    suspend fun setNotificationPreviews(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.PREVIEWS] = enabled }
    }

    suspend fun setCustomSound(name: String) {
        context.saMiRDataStore.edit { it[Keys.SOUND] = name }
    }

    suspend fun setLanguage(code: String) {
        context.saMiRDataStore.edit { it[Keys.LANGUAGE] = code }
    }

    suspend fun setHighContrast(enabled: Boolean) {
        context.saMiRDataStore.edit { it[Keys.HIGH_CONTRAST] = enabled }
    }
}
