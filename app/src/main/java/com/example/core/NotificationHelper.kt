package com.example.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

object NotificationHelper {
    const val CHANNEL_MESSAGES = "samir_messages"
    const val CHANNEL_CALLS = "samir_calls"
    const val CHANNEL_CHANNELS = "samir_channels"

    const val ACTION_OPEN_INCOMING_CALL = "com.example.samir.ACTION_OPEN_INCOMING_CALL"
    const val ACTION_ANSWER_CALL = "com.example.samir.ACTION_ANSWER_CALL"
    const val ACTION_DECLINE_CALL = "com.example.samir.ACTION_DECLINE_CALL"
    const val ACTION_OPEN_CONVERSATION = "com.example.samir.ACTION_OPEN_CONVERSATION"
    const val ACTION_REPLY_MESSAGE = "com.example.samir.ACTION_REPLY_MESSAGE"

    const val EXTRA_CALL_ID = "extra_call_id"
    const val EXTRA_CONV_ID = "extra_conv_id"
    const val EXTRA_SENDER_NAME = "extra_sender_name"
    const val KEY_REPLY_TEXT = "key_reply_text"

    fun callNotificationId(callId: String): Int = 9000 + (callId.hashCode() and 0x0FFF)
    fun messageNotificationId(convId: String): Int = 3000 + (convId.hashCode() and 0x0FFF)

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val msgChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages & Mentions",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time direct, group, reply, and reaction alerts"
                enableVibration(true)
            }
            val callChannel = NotificationChannel(
                CHANNEL_CALLS,
                "Incoming Voice & Video Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Live WebRTC call alerts"
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), null)
                enableVibration(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            val channelFeed = NotificationChannel(
                CHANNEL_CHANNELS,
                "Broadcast Channels",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Updates from subscribed channels"
            }
            manager.createNotificationChannels(listOf(msgChannel, callChannel, channelFeed))
        }
    }

    fun showMessageNotification(
        context: Context,
        convId: String,
        title: String,
        body: String,
        showPreview: Boolean,
        isDndEnabled: Boolean,
        isMuted: Boolean,
        isChannel: Boolean = false
    ) {
        if (isDndEnabled || isMuted) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        ensureChannels(context)
        val notifId = messageNotificationId(convId)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_CONVERSATION
            putExtra(EXTRA_CONV_ID, convId)
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPi = PendingIntent.getActivity(
            context,
            notifId,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val displayBody = if (showPreview) body else "New encrypted message"
        val channelId = if (isChannel) CHANNEL_CHANNELS else CHANNEL_MESSAGES

        val senderPerson = Person.Builder().setName(title).build()
        val messagingStyle = NotificationCompat.MessagingStyle(Person.Builder().setName("You").build())
            .setConversationTitle(title)
            .addMessage(displayBody, System.currentTimeMillis(), senderPerson)

        val remoteInput = RemoteInput.Builder(KEY_REPLY_TEXT)
            .setLabel("Reply to $title")
            .build()

        val replyIntent = Intent(context, SaMiRNotificationReceiver::class.java).apply {
            action = ACTION_REPLY_MESSAGE
            putExtra(EXTRA_CONV_ID, convId)
            putExtra(EXTRA_SENDER_NAME, title)
        }
        val replyFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyPi = PendingIntent.getBroadcast(context, notifId + 10000, replyIntent, replyFlags)

        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send,
            "Reply",
            replyPi
        )
            .addRemoteInput(remoteInput)
            .setAllowGeneratedReplies(true)
            .build()

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(displayBody)
            .setStyle(messagingStyle)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(openPi)

        if (!isChannel) {
            builder.addAction(replyAction)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        callType: String,
        isDndEnabled: Boolean
    ) {
        if (isDndEnabled) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        ensureChannels(context)
        val notifId = callNotificationId(callId)

        val openCallIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_OPEN_INCOMING_CALL
            putExtra(EXTRA_CALL_ID, callId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openCallPi = PendingIntent.getActivity(
            context,
            notifId,
            openCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val answerIntent = Intent(context, MainActivity::class.java).apply {
            action = ACTION_ANSWER_CALL
            putExtra(EXTRA_CALL_ID, callId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val answerPi = PendingIntent.getActivity(
            context,
            notifId + 1,
            answerIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val declineIntent = Intent(context, SaMiRNotificationReceiver::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, callId)
        }
        val declinePi = PendingIntent.getBroadcast(
            context,
            notifId + 2,
            declineIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val label = if (callType.contains("video", ignoreCase = true)) {
            "Incoming Encrypted Video Call"
        } else {
            "Incoming Encrypted Voice Call"
        }

        val callerPerson = Person.Builder()
            .setName(callerName)
            .setImportant(true)
            .build()

        val builder = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(callerName)
            .setContentText(label)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(openCallPi)
            .setFullScreenIntent(openCallPi, true)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setStyle(
                NotificationCompat.CallStyle.forIncomingCall(callerPerson, declinePi, answerPi)
                    .setIsVideo(callType.contains("video", ignoreCase = true))
            )
        } else {
            builder
                .addAction(android.R.drawable.ic_menu_call, "Answer", answerPi)
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", declinePi)
        }

        try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
        } catch (_: SecurityException) {
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        NotificationManagerCompat.from(context).cancel(callNotificationId(callId))
    }

    fun cancelMessageNotification(context: Context, convId: String) {
        NotificationManagerCompat.from(context).cancel(messageNotificationId(convId))
    }
}
