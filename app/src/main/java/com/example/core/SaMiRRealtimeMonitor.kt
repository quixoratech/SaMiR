package com.example.core

import android.content.Context
import android.content.Intent
import com.example.MainActivity
import com.example.data.local.AppPreferences
import com.example.data.local.SettingsDataStore
import com.example.data.model.UserPrivate
import com.example.data.repository.AuthRepository
import com.example.data.repository.CallRepository
import com.example.data.repository.ChatRepository
import com.example.data.repository.authStateFlow
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

object AppVisibilityTracker {
    private val _isForeground = MutableStateFlow(false)
    val isForeground = _isForeground.asStateFlow()

    @Volatile
    var activeConversationId: String? = null

    fun setForeground(foreground: Boolean) {
        _isForeground.value = foreground
    }
}

class SaMiRRealtimeMonitor(private val appContext: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    private var latestPrefs = AppPreferences()
    private var latestVault: UserPrivate? = null
    private val notifiedCallIds = mutableSetOf<String>()
    private val lastConvTimestamps = mutableMapOf<String, Long>()
    private var initialConvLoaded = false

    fun start() {
        val settingsStore = SettingsDataStore(appContext)
        scope.launch {
            settingsStore.preferencesFlow.collect { latestPrefs = it }
        }

        scope.launch {
            Firebase.auth.authStateFlow().collect { user ->
                monitorJob?.cancel()
                notifiedCallIds.clear()
                lastConvTimestamps.clear()
                initialConvLoaded = false
                latestVault = null

                if (user != null) {
                    val uid = user.uid
                    val authRepo = AuthRepository(appContext)
                    val callRepo = CallRepository(appContext)
                    val chatRepo = ChatRepository(appContext)

                    monitorJob = scope.launch {
                        launch {
                            authRepo.observePrivateVault(uid)
                                .catch { }
                                .collect { latestVault = it }
                        }

                        launch {
                            callRepo.observeCalls(uid)
                                .catch { }
                                .collect { calls ->
                                    val ringing = calls.firstOrNull { it.status == "ringing" && it.callerUid != uid }
                                    calls.filter { it.status != "ringing" && it.id in notifiedCallIds }
                                        .forEach { finished ->
                                            notifiedCallIds.remove(finished.id)
                                            NotificationHelper.cancelCallNotification(appContext, finished.id)
                                        }

                                    if (ringing != null && ringing.id !in notifiedCallIds) {
                                        notifiedCallIds.add(ringing.id)
                                        NotificationHelper.showIncomingCallNotification(
                                            context = appContext,
                                            callId = ringing.id,
                                            callerName = ringing.callerName,
                                            callType = ringing.callType,
                                            isDndEnabled = latestPrefs.dndEnabled
                                        )

                                        // If user is outside the app, launch MainActivity incoming call UI via full-screen intent / task launch
                                        if (!AppVisibilityTracker.isForeground.value) {
                                            runCatching {
                                                val incomingIntent = Intent(appContext, MainActivity::class.java).apply {
                                                    action = NotificationHelper.ACTION_OPEN_INCOMING_CALL
                                                    putExtra(NotificationHelper.EXTRA_CALL_ID, ringing.id)
                                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                                }
                                                appContext.startActivity(incomingIntent)
                                            }
                                        }
                                    }
                                }
                        }

                        launch {
                            chatRepo.observeConversations(uid)
                                .catch { }
                                .collect { convs ->
                                    if (!initialConvLoaded) {
                                        convs.forEach { c ->
                                            lastConvTimestamps[c.id] = c.updatedAt?.toDate()?.time ?: 0L
                                            if (c.lastMessageSenderUid.isNotBlank() && c.lastMessageSenderUid != uid) {
                                                launch { chatRepo.markIncomingMessagesDelivered(c.id) }
                                            }
                                        }
                                        initialConvLoaded = true
                                        return@collect
                                    }

                                    val mutedIds = latestVault?.mutedChatIds.orEmpty()
                                    convs.forEach { conv ->
                                        val ts = conv.updatedAt?.toDate()?.time ?: 0L
                                        val prevTs = lastConvTimestamps[conv.id] ?: 0L
                                        lastConvTimestamps[conv.id] = ts

                                        val isIncomingMsg = ts > prevTs &&
                                            conv.lastMessageSenderUid.isNotBlank() &&
                                            conv.lastMessageSenderUid != uid
                                        val isNotCurrentlyViewing = !AppVisibilityTracker.isForeground.value ||
                                            AppVisibilityTracker.activeConversationId != conv.id

                                        if (isIncomingMsg) {
                                            launch { chatRepo.markIncomingMessagesDelivered(conv.id) }
                                        }

                                        if (isIncomingMsg && isNotCurrentlyViewing) {
                                            NotificationHelper.showMessageNotification(
                                                context = appContext,
                                                convId = conv.id,
                                                title = conv.title,
                                                body = conv.lastMessagePreview.ifBlank { "New message" },
                                                showPreview = latestPrefs.notificationPreviews,
                                                isDndEnabled = latestPrefs.dndEnabled,
                                                isMuted = conv.id in mutedIds,
                                                isChannel = conv.type == "channel"
                                            )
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
