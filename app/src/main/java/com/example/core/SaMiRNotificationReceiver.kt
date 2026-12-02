package com.example.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import com.example.R
import com.example.data.model.Conversation
import com.example.data.model.mapOfNonNull
import com.example.data.model.serverTs
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.UUID

sealed interface NotificationActionEvent {
    data class DeclineCall(val callId: String) : NotificationActionEvent
}

object NotificationActionBus {
    private val _events = MutableSharedFlow<NotificationActionEvent>(extraBufferCapacity = 8)
    val events = _events.asSharedFlow()

    fun emit(event: NotificationActionEvent) {
        _events.tryEmit(event)
    }
}

class SaMiRNotificationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
                val uid = Firebase.auth.currentUser?.uid
                when (action) {
                    NotificationHelper.ACTION_DECLINE_CALL -> {
                        val callId = intent.getStringExtra(NotificationHelper.EXTRA_CALL_ID)
                        if (!callId.isNullOrBlank()) {
                            NotificationHelper.cancelCallNotification(context, callId)
                            NotificationActionBus.emit(NotificationActionEvent.DeclineCall(callId))
                            if (!uid.isNullOrBlank()) {
                                runCatching {
                                    db.collection("calls").document(callId)
                                        .update(
                                            mapOf(
                                                "status" to "declined",
                                                "durationSeconds" to 0L,
                                                "updatedAt" to serverTs()
                                            )
                                        )
                                        .await()
                                }
                            }
                        }
                    }

                    NotificationHelper.ACTION_REPLY_MESSAGE -> {
                        val convId = intent.getStringExtra(NotificationHelper.EXTRA_CONV_ID)
                        val replyText = RemoteInput.getResultsFromIntent(intent)
                            ?.getCharSequence(NotificationHelper.KEY_REPLY_TEXT)
                            ?.toString()
                            ?.trim()
                        if (!convId.isNullOrBlank() && !replyText.isNullOrBlank() && !uid.isNullOrBlank()) {
                            val convSnap = db.collection("conversations").document(convId).get().await()
                            val conv = convSnap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            if (conv != null) {
                                val senderName = Firebase.auth.currentUser?.displayName
                                    ?.takeIf { it.isNotBlank() } ?: "SaMiR User"
                                val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(18)}"
                                val payload = mapOfNonNull(
                                    "convId" to conv.id,
                                    "senderUid" to uid,
                                    "senderName" to senderName.take(60),
                                    "memberUids" to conv.memberUids,
                                    "type" to "text",
                                    "text" to replyText.take(8000),
                                    "encrypted" to false,
                                    "reactions" to emptyMap<String, String>(),
                                    "starredByUids" to emptyList<String>(),
                                    "readByUids" to listOf(uid),
                                    "deliveredToUids" to listOf(uid),
                                    "edited" to false,
                                    "deleted" to false,
                                    "viewCount" to 1L,
                                    "createdAt" to serverTs(),
                                    "updatedAt" to serverTs()
                                )
                                db.collection("conversations").document(convId)
                                    .collection("messages").document(msgId)
                                    .set(payload)
                                    .await()
                                db.collection("conversations").document(convId)
                                    .update(
                                        mapOf(
                                            "lastMessagePreview" to replyText.take(240),
                                            "lastMessageSenderUid" to uid,
                                            "updatedAt" to serverTs()
                                        )
                                    )
                                    .await()
                            }
                            NotificationManagerCompat.from(context)
                                .cancel(NotificationHelper.messageNotificationId(convId))
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
