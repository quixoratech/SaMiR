package com.example

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.NotificationHelper
import com.example.core.configureAppCheck
import com.example.data.local.AppPreferences
import com.example.data.local.SettingsDataStore
import com.example.ui.navigation.SaMiRApp
import com.example.ui.theme.SaMiRTheme

class MainActivity : FragmentActivity() {
    private var sharedTextState by mutableStateOf<String?>(null)
    private var pendingCallIdState by mutableStateOf<String?>(null)
    private var pendingAnswerCallState by mutableStateOf(false)
    private var pendingConvIdState by mutableStateOf<String?>(null)
    private var pipModeState by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Initialize Firebase App Check FIRST so debug token injection runs before Firebase.ai / Firestore access
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        extractIntentActions(intent)

        setContent {
            val settingsStore = remember { SettingsDataStore(applicationContext) }
            val prefs by settingsStore.preferencesFlow.collectAsStateWithLifecycle(initialValue = AppPreferences())

            SaMiRTheme(
                themeMode = prefs.themeMode,
                accentPreset = prefs.accentPreset,
                fontScale = prefs.fontScale
            ) {
                SaMiRApp(
                    appPreferences = prefs,
                    settingsDataStore = settingsStore,
                    sharedTextFromIntent = sharedTextState,
                    onConsumeSharedText = { sharedTextState = null },
                    pendingCallIdFromIntent = pendingCallIdState,
                    pendingAnswerCallFromIntent = pendingAnswerCallState,
                    onConsumeCallIntent = {
                        pendingCallIdState = null
                        pendingAnswerCallState = false
                    },
                    pendingConvIdFromIntent = pendingConvIdState,
                    onConsumeConvIntent = { pendingConvIdState = null },
                    isInPipMode = pipModeState
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractIntentActions(intent)
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipModeState = isInPictureInPictureMode
    }

    private fun extractIntentActions(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                if (intent.type == "text/plain") {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)
                    if (!text.isNullOrBlank()) {
                        sharedTextState = text
                    }
                }
            }
            NotificationHelper.ACTION_OPEN_INCOMING_CALL -> {
                val callId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_ID)
                if (!callId.isNullOrBlank()) {
                    pendingCallIdState = callId
                    pendingAnswerCallState = false
                }
            }
            NotificationHelper.ACTION_ANSWER_CALL -> {
                val callId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_ID)
                if (!callId.isNullOrBlank()) {
                    pendingCallIdState = callId
                    pendingAnswerCallState = true
                }
            }
            NotificationHelper.ACTION_OPEN_CONVERSATION -> {
                val convId = intent.getStringExtra(NotificationHelper.EXTRA_CONV_ID)
                if (!convId.isNullOrBlank()) {
                    pendingConvIdState = convId
                }
            }
        }
    }
}
