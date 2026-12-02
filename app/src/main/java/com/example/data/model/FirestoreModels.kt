package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserPublic(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val bio: String = "",
    val avatarColor: Long = 0L,
    val photoBase64: String? = null,
    val publicKey: String = "",
    val online: Boolean = false,
    val lastSeenAtMillis: Long = 0L,
    val lastSeenPrivacy: String = "everyone",
    val onlinePrivacy: String = "everyone",
    val photoPrivacy: String = "everyone",
    val aboutPrivacy: String = "everyone",
    val readReceiptsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserLookup(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val publicKey: String = "",
    val avatarColor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserPrivate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val blockedUids: List<String> = emptyList(),
    val archivedChatIds: List<String> = emptyList(),
    val pinnedChatIds: List<String> = emptyList(),
    val mutedChatIds: List<String> = emptyList(),
    val unreadChatIds: List<String> = emptyList(),
    val favoriteChatIds: List<String> = emptyList(),
    val hiddenChatIds: List<String> = emptyList(),
    val lockedChatIds: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val activeSessionInfo: String = "",
    val encryptedBackupJson: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContactEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val contactUid: String = "",
    val username: String = "",
    val displayName: String = "",
    val avatarColor: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SavedNote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val content: String = "",
    val tag: String = "note",
    val sourceConvId: String? = null,
    val sourceMessageId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val type: String = "direct",
    val visibility: String = "private",
    val title: String = "",
    val description: String = "",
    val rulesText: String = "",
    val inviteCode: String = "",
    val avatarColor: Long = 0L,
    val photoBase64: String? = null,
    val ownerUid: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val typingUids: List<String> = emptyList(),
    val pinnedMessageId: String? = null,
    val pinnedMessagePreview: String? = null,
    val disappearingSeconds: Long = 0L,
    val announcementOnly: Boolean = false,
    val slowModeSeconds: Long = 0L,
    val allowMemberMedia: Boolean = true,
    val allowMemberPolls: Boolean = true,
    val discussionConvId: String? = null,
    val lastMessagePreview: String = "",
    val lastMessageSenderUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationMember(
    @DocumentId val id: String = "",
    val convId: String = "",
    val memberUid: String = "",
    val displayName: String = "",
    val username: String = "",
    val role: String = "member",
    val status: String = "active",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val canSendMessages: Boolean = true,
    val canSendMedia: Boolean = true,
    val canCreatePolls: Boolean = true,
    val canPinMessages: Boolean = false,
    val canManageMembers: Boolean = false,
    val mutedUntilMillis: Long = 0L,
    val unreadCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val convId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val type: String = "text",
    val text: String = "",
    val ciphertext: String? = null,
    val iv: String? = null,
    val encrypted: Boolean = false,
    val replyToId: String? = null,
    val replyToPreview: String? = null,
    val forwardedFrom: String? = null,
    val forwardedOriginalTimestampMillis: Long = 0L,
    val reactions: Map<String, String> = emptyMap(),
    val starredByUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val deliveredToUids: List<String> = emptyList(),
    val readAtMillis: Map<String, Long> = emptyMap(),
    val deliveredAtMillis: Map<String, Long> = emptyMap(),
    val pollQuestion: String? = null,
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, Long> = emptyMap(),
    val pollQuiz: Boolean = false,
    val pollCorrectIndex: Long = -1L,
    val mediaName: String? = null,
    val mediaMimeType: String? = null,
    val mediaSizeBytes: Long = 0L,
    val mediaDurationSec: Long = 0L,
    val mediaInlineBase64: String? = null,
    val mediaUrl: String? = null,
    val hasChunkedMedia: Boolean = false,
    val viewOnce: Boolean = false,
    val viewedByUids: List<String> = emptyList(),
    val silent: Boolean = false,
    val scheduledForMillis: Long = 0L,
    val expiresAtMillis: Long = 0L,
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val viewCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class InviteLink(
    @DocumentId val id: String = "",
    val inviteCode: String = "",
    val convId: String = "",
    val title: String = "",
    val description: String = "",
    val type: String = "group",
    val visibility: String = "private",
    val ownerUid: String = "",
    val memberCount: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusStory(
    @DocumentId val id: String = "",
    val authorUid: String = "",
    val authorName: String = "",
    val authorAvatarColor: Long = 0L,
    val type: String = "text",
    val textContent: String? = null,
    val caption: String? = null,
    val bgColorHex: String? = null,
    val mediaBase64: String? = null,
    val mimeType: String? = null,
    val privacyMode: String = "all",
    val visibleToUids: List<String> = emptyList(),
    val viewerUids: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val expiresAtMillis: Long = 0L,
    val archived: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = "audio",
    val status: String = "ringing",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateDoc(
    @DocumentId val id: String = "",
    val callId: String = "",
    val senderUid: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

fun mapOfNonNull(vararg pairs: Pair<String, Any?>): Map<String, Any> {
    return pairs.mapNotNull { (k, v) -> if (v != null) k to v else null }.toMap()
}

fun serverTs(): Any = FieldValue.serverTimestamp()
