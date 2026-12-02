package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.core.CryptoEngine
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.local.DraftEntity
import com.example.data.local.PendingOutboxEntity
import com.example.data.local.SaMiRDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.InviteLink
import com.example.data.model.SavedNote
import com.example.data.model.UserLookup
import com.example.data.model.mapOfNonNull
import com.example.data.model.serverTs
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.storage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.File
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

class ChatRepository(
    private val db: FirebaseFirestore,
    private val localDb: SaMiRDatabase,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth,
    private val storage: FirebaseStorage = Firebase.storage
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id)),
        SaMiRDatabase.getInstance(context.applicationContext),
        context.applicationContext
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must sign in with Gmail first.")

    fun observeConversations(uid: String): Flow<List<Conversation>> =
        db.collection("conversations")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                unwrapFirestoreError(error, uid, OperationType.LIST, "conversations")
            }

    fun observeConversation(convId: String, uid: String): Flow<Conversation?> =
        db.collection("conversations").document(convId)
            .snapshots()
            .map { it.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                unwrapFirestoreError(error, uid, OperationType.GET, "conversations/$convId")
            }

    fun observeMessages(convId: String, uid: String): Flow<List<ChatMessage>> =
        db.collection("conversations").document(convId)
            .collection("messages")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { msg ->
                        val notExpired = msg.expiresAtMillis <= 0L || msg.expiresAtMillis > now
                        val visibleSchedule = msg.scheduledForMillis <= 0L || msg.scheduledForMillis <= now || msg.senderUid == uid
                        notExpired && visibleSchedule
                    }
                    .sortedBy { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                unwrapFirestoreError(error, uid, OperationType.LIST, "conversations/$convId/messages")
            }

    fun observeMembers(convId: String, uid: String): Flow<List<ConversationMember>> =
        db.collection("conversations").document(convId)
            .collection("members")
            .whereArrayContains("memberUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(ConversationMember::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                unwrapFirestoreError(error, uid, OperationType.LIST, "conversations/$convId/members")
            }

    fun observeContacts(uid: String): Flow<List<ContactEntry>> =
        db.collection("usersPrivate").document(uid).collection("contacts")
            .snapshots()
            .map { snap ->
                snap.toObjects(ContactEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.displayName.lowercase() }
            }
            .catch { error ->
                unwrapFirestoreError(error, uid, OperationType.LIST, "usersPrivate/$uid/contacts")
            }

    fun observeSavedNotes(uid: String): Flow<List<SavedNote>> =
        db.collection("usersPrivate").document(uid).collection("savedNotes")
            .snapshots()
            .map { snap ->
                snap.toObjects(SavedNote::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                unwrapFirestoreError(error, uid, OperationType.LIST, "usersPrivate/$uid/savedNotes")
            }

    suspend fun addContact(peer: UserLookup): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val path = "usersPrivate/$uid/contacts/${peer.userId}"
        return try {
            val payload = mapOfNonNull(
                "userId" to uid,
                "contactUid" to peer.userId,
                "username" to peer.username,
                "displayName" to peer.displayName,
                "avatarColor" to peer.avatarColor,
                "createdAt" to serverTs(),
                "updatedAt" to serverTs()
            )
            db.collection("usersPrivate").document(uid)
                .collection("contacts").document(peer.userId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun openOrCreateDirectChat(myName: String, peer: UserLookup): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val sortedIds = listOf(uid, peer.userId).sorted()
        val convId = "dm_${sortedIds[0].take(20)}_${sortedIds[1].take(20)}"
        return try {
            val docRef = db.collection("conversations").document(convId)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOfNonNull(
                    "type" to "direct",
                    "visibility" to "private",
                    "title" to peer.displayName,
                    "description" to "@${peer.username}",
                    "avatarColor" to peer.avatarColor,
                    "ownerUid" to uid,
                    "adminUids" to listOf(uid, peer.userId),
                    "memberUids" to listOf(uid, peer.userId),
                    "typingUids" to emptyList<String>(),
                    "disappearingSeconds" to 0L,
                    "announcementOnly" to false,
                    "slowModeSeconds" to 0L,
                    "allowMemberMedia" to true,
                    "allowMemberPolls" to true,
                    "lastMessagePreview" to "End-to-end encrypted chat started",
                    "lastMessageSenderUid" to uid,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                docRef.set(payload).await()
                addMemberDoc(convId, uid, myName, myName.lowercase().replace(" ", "_"), "owner", listOf(uid, peer.userId), listOf(uid, peer.userId))
                addMemberDoc(convId, peer.userId, peer.displayName, peer.username, "admin", listOf(uid, peer.userId), listOf(uid, peer.userId))
            }
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun createGroupOrChannel(
        myName: String,
        myUsername: String,
        type: String,
        visibility: String,
        title: String,
        description: String,
        memberIds: List<String>,
        photoBase64: String? = null
    ): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val convId = "${type}_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val inviteCode = "samir_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val allMembers = (listOf(uid) + memberIds).distinct().take(50)
        return try {
            val payload = mapOfNonNull(
                "type" to type,
                "visibility" to visibility,
                "title" to title.trim().take(100),
                "description" to description.trim().take(400),
                "rulesText" to "Be respectful and stay on topic.",
                "inviteCode" to inviteCode,
                "avatarColor" to ((title.hashCode() and 0x7FFFFFFF) % 8).toLong(),
                "photoBase64" to photoBase64?.takeIf { it.isNotBlank() }?.take(200_000),
                "ownerUid" to uid,
                "adminUids" to listOf(uid),
                "memberUids" to allMembers,
                "typingUids" to emptyList<String>(),
                "disappearingSeconds" to 0L,
                "announcementOnly" to (type == "channel"),
                "slowModeSeconds" to 0L,
                "allowMemberMedia" to true,
                "allowMemberPolls" to true,
                "lastMessagePreview" to if (type == "channel") "Channel created" else "Group created",
                "lastMessageSenderUid" to uid,
                "createdAt" to serverTs(),
                "updatedAt" to serverTs()
            )
            db.collection("conversations").document(convId).set(payload).await()
            addMemberDoc(convId, uid, myName, myUsername, "owner", allMembers, listOf(uid))
            memberIds.filter { it != uid }.forEach { peerId ->
                addMemberDoc(convId, peerId, "Member", "member", if (type == "channel") "subscriber" else "member", allMembers, listOf(uid))
            }

            db.collection("inviteLinks").document(inviteCode).set(
                mapOfNonNull(
                    "inviteCode" to inviteCode,
                    "convId" to convId,
                    "title" to title.trim().take(100),
                    "description" to description.trim().take(400),
                    "type" to type,
                    "visibility" to visibility,
                    "ownerUid" to uid,
                    "memberCount" to allMembers.size.toLong(),
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun joinByInviteCode(code: String, myName: String, myUsername: String): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val cleanCode = code.trim().substringAfterLast("/").replace(Regex("[^a-zA-Z0-9_\\-]"), "")
        if (cleanCode.length < 3) return Result.failure(IllegalArgumentException("Invalid invite code"))
        return try {
            val linkSnap = db.collection("inviteLinks").document(cleanCode).get().await()
            val link = linkSnap.toObject(InviteLink::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalArgumentException("Invite link not found"))

            val convRef = db.collection("conversations").document(link.convId)
            val convSnap = convRef.get().await()
            val conv = convSnap.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return Result.failure(IllegalStateException("Conversation unavailable"))

            if (conv.visibility == "public") {
                if (uid !in conv.memberUids) {
                    val updatedMembers = (conv.memberUids + uid).distinct()
                    convRef.update(mapOf("memberUids" to updatedMembers, "updatedAt" to serverTs())).await()
                    addMemberDoc(
                        link.convId,
                        uid,
                        myName,
                        myUsername,
                        if (conv.type == "channel") "subscriber" else "member",
                        updatedMembers,
                        conv.adminUids,
                        status = "active"
                    )
                }
            } else {
                // Private group/channel -> create a pending join request for admins to approve
                addMemberDoc(
                    link.convId,
                    uid,
                    myName,
                    myUsername,
                    if (conv.type == "channel") "subscriber" else "member",
                    conv.memberUids,
                    conv.adminUids,
                    status = "pending"
                )
            }
            Result.success(link.convId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "inviteLinks/$cleanCode")
            Result.failure(e)
        }
    }

    private suspend fun addMemberDoc(
        convId: String,
        memberUid: String,
        displayName: String,
        username: String,
        role: String,
        memberUids: List<String>,
        adminUids: List<String>,
        status: String = "active"
    ) {
        db.collection("conversations").document(convId)
            .collection("members").document(memberUid)
            .set(
                mapOfNonNull(
                    "convId" to convId,
                    "memberUid" to memberUid,
                    "displayName" to displayName.take(60),
                    "username" to username.take(32),
                    "role" to role,
                    "status" to status,
                    "memberUids" to memberUids,
                    "adminUids" to adminUids,
                    "canSendMessages" to true,
                    "canSendMedia" to true,
                    "canCreatePolls" to true,
                    "canPinMessages" to (role == "owner" || role == "admin"),
                    "canManageMembers" to (role == "owner" || role == "admin"),
                    "mutedUntilMillis" to 0L,
                    "unreadCount" to 0L,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
            ).await()
    }

    suspend fun uploadVoiceNoteToStorage(
        convId: String,
        msgId: String,
        audioFile: File
    ): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        return try {
            val storageRef = storage.reference
                .child("voice_notes")
                .child(convId)
                .child("${uid}_$msgId.m4a")
            val metadata = com.google.firebase.storage.storageMetadata {
                contentType = "audio/mp4"
            }
            storageRef.putFile(Uri.fromFile(audioFile), metadata).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            Result.success(downloadUrl)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendMessage(
        conv: Conversation,
        senderName: String,
        type: String,
        plaintext: String,
        peerPublicKey: String? = null,
        replyToId: String? = null,
        replyToPreview: String? = null,
        forwardedFrom: String? = null,
        forwardedOriginalTimestampMillis: Long = 0L,
        mediaName: String? = null,
        mediaMimeType: String? = null,
        mediaSizeBytes: Long = 0L,
        mediaDurationSec: Long = 0L,
        mediaInlineBase64: String? = null,
        mediaUrl: String? = null,
        mediaChunks: List<String> = emptyList(),
        viewOnce: Boolean = false,
        silent: Boolean = false,
        scheduledForMillis: Long = 0L,
        pollQuestion: String? = null,
        pollOptions: List<String> = emptyList(),
        pollQuiz: Boolean = false,
        pollCorrectIndex: Long = -1L,
        msgIdOverride: String? = null
    ): Result<String> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val msgId = msgIdOverride ?: "m_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        val path = "conversations/${conv.id}/messages/$msgId"

        val encryptedPair = if (conv.type == "direct" && !peerPublicKey.isNullOrBlank() && type == "text" && plaintext.isNotBlank()) {
            CryptoEngine.encryptForPeer(appContext, uid, peerPublicKey, plaintext)
        } else null

        val now = System.currentTimeMillis()
        val expiresAtMillis = if (conv.disappearingSeconds > 0L) {
            now + (conv.disappearingSeconds * 1000L)
        } else 0L

        return try {
            val payload = mapOfNonNull(
                "convId" to conv.id,
                "senderUid" to uid,
                "senderName" to senderName.take(60),
                "memberUids" to conv.memberUids,
                "type" to type,
                "text" to if (encryptedPair != null) "[Encrypted message]" else plaintext.take(8000),
                "ciphertext" to encryptedPair?.first,
                "iv" to encryptedPair?.second,
                "encrypted" to (encryptedPair != null),
                "replyToId" to replyToId,
                "replyToPreview" to replyToPreview?.take(200),
                "forwardedFrom" to forwardedFrom?.take(80),
                "forwardedOriginalTimestampMillis" to forwardedOriginalTimestampMillis,
                "reactions" to emptyMap<String, String>(),
                "starredByUids" to emptyList<String>(),
                "readByUids" to listOf(uid),
                "deliveredToUids" to listOf(uid),
                "readAtMillis" to mapOf(uid to now),
                "deliveredAtMillis" to mapOf(uid to now),
                "pollQuestion" to pollQuestion?.take(300),
                "pollOptions" to if (pollOptions.isNotEmpty()) pollOptions.take(10) else null,
                "pollVotes" to if (pollOptions.isNotEmpty()) emptyMap<String, Long>() else null,
                "pollQuiz" to pollQuiz,
                "pollCorrectIndex" to pollCorrectIndex,
                "mediaName" to mediaName?.take(160),
                "mediaMimeType" to mediaMimeType?.take(80),
                "mediaSizeBytes" to mediaSizeBytes,
                "mediaDurationSec" to mediaDurationSec,
                "mediaInlineBase64" to mediaInlineBase64?.take(600_000),
                "mediaUrl" to mediaUrl?.take(2048),
                "hasChunkedMedia" to mediaChunks.isNotEmpty(),
                "viewOnce" to viewOnce,
                "viewedByUids" to emptyList<String>(),
                "silent" to silent,
                "scheduledForMillis" to scheduledForMillis,
                "expiresAtMillis" to expiresAtMillis,
                "edited" to false,
                "deleted" to false,
                "viewCount" to 1L,
                "createdAt" to serverTs(),
                "updatedAt" to serverTs()
            )
            val msgRef = db.collection("conversations").document(conv.id)
                .collection("messages").document(msgId)
            msgRef.set(payload).await()

            mediaChunks.forEachIndexed { idx, chunkB64 ->
                msgRef.collection("mediaChunks").document("chunk_$idx").set(
                    mapOfNonNull(
                        "convId" to conv.id,
                        "msgId" to msgId,
                        "senderUid" to uid,
                        "memberUids" to conv.memberUids,
                        "chunkIndex" to idx.toLong(),
                        "totalChunks" to mediaChunks.size.toLong(),
                        "dataBase64" to chunkB64,
                        "createdAt" to serverTs()
                    )
                ).await()
            }

            val preview = when {
                encryptedPair != null -> "Encrypted message"
                type == "voice" -> "Voice message (${mediaDurationSec}s)"
                type == "image" -> if (viewOnce) "View once photo" else "Photo"
                type == "file" -> mediaName ?: "Document"
                type == "poll" || type == "quiz" -> "Poll: ${pollQuestion.orEmpty()}"
                else -> plaintext.take(80)
            }
            db.collection("conversations").document(conv.id).update(
                mapOf(
                    "lastMessagePreview" to preview.take(240),
                    "lastMessageSenderUid" to uid,
                    "updatedAt" to serverTs()
                )
            ).await()

            localDb.draftDao().clearDraft(conv.id)
            Result.success(msgId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Queue text message offline in Room so network reconnection automatically retries
            if (type == "text" && plaintext.isNotBlank()) {
                localDb.outboxDao().enqueue(
                    PendingOutboxEntity(
                        localId = msgId,
                        convId = conv.id,
                        messageType = type,
                        text = plaintext,
                        silent = silent,
                        scheduledForMillis = scheduledForMillis,
                        viewOnce = viewOnce,
                        expiresAtMillis = expiresAtMillis,
                        replyToId = replyToId,
                        replyToPreview = replyToPreview,
                        createdAtMillis = System.currentTimeMillis()
                    )
                )
            }
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun flushOfflineQueue(senderName: String) {
        val pending = localDb.outboxDao().getAllPending()
        if (pending.isEmpty()) return
        for (item in pending) {
            val convSnap = runCatching { db.collection("conversations").document(item.convId).get().await() }.getOrNull()
            val conv = convSnap?.toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: continue
            val res = sendMessage(
                conv = conv,
                senderName = senderName,
                type = item.messageType,
                plaintext = item.text,
                replyToId = item.replyToId,
                replyToPreview = item.replyToPreview,
                viewOnce = item.viewOnce,
                silent = item.silent,
                scheduledForMillis = item.scheduledForMillis
            )
            if (res.isSuccess) {
                localDb.outboxDao().remove(item.localId)
            }
        }
    }

    suspend fun loadChunkedMedia(convId: String, msgId: String): String? {
        val uid = runCatching { requireUserId() }.getOrElse { return null }
        return try {
            val snap = db.collection("conversations").document(convId)
                .collection("messages").document(msgId)
                .collection("mediaChunks")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            snap.documents
                .sortedBy { (it.getLong("chunkIndex") ?: 0L) }
                .joinToString("") { it.getString("dataBase64").orEmpty() }
                .ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun toggleReaction(convId: String, msg: ChatMessage, emoji: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val updated = msg.reactions.toMutableMap()
        if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
        return updateMessageFields(convId, msg.id, mapOf("reactions" to updated))
    }

    suspend fun toggleStarMessage(convId: String, msg: ChatMessage): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val updated = if (uid in msg.starredByUids) msg.starredByUids - uid else msg.starredByUids + uid
        return updateMessageFields(convId, msg.id, mapOf("starredByUids" to updated))
    }

    suspend fun votePoll(convId: String, msg: ChatMessage, optionIndex: Int): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val updated = msg.pollVotes.toMutableMap()
        updated[uid] = optionIndex.toLong()
        return updateMessageFields(convId, msg.id, mapOf("pollVotes" to updated))
    }

    suspend fun editMessage(convId: String, msgId: String, newText: String): Result<Unit> =
        updateMessageFields(convId, msgId, mapOf("text" to newText.take(8000), "edited" to true))

    suspend fun deleteMessage(convId: String, msgId: String): Result<Unit> =
        updateMessageFields(convId, msgId, mapOf("deleted" to true, "text" to "This message was deleted"))

    suspend fun markDelivered(convId: String, msg: ChatMessage): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (uid == msg.senderUid) return Result.success(Unit)
        if (uid in msg.deliveredToUids && msg.deliveredAtMillis.containsKey(uid)) return Result.success(Unit)
        val ts = msg.deliveredAtMillis[uid] ?: System.currentTimeMillis()
        return updateMessageFields(
            convId,
            msg.id,
            mapOf(
                "deliveredToUids" to FieldValue.arrayUnion(uid),
                "deliveredAtMillis.$uid" to ts
            )
        )
    }

    suspend fun markIncomingMessagesDelivered(convId: String) {
        val uid = auth.currentUser?.uid ?: return
        runCatching {
            val snap = db.collection("conversations").document(convId)
                .collection("messages")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val pending = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter { it.senderUid != uid && (uid !in it.deliveredToUids || !it.deliveredAtMillis.containsKey(uid)) }
            pending.forEach { msg ->
                markDelivered(convId, msg)
            }
        }
    }

    suspend fun markRead(convId: String, msg: ChatMessage, sendReadReceipt: Boolean = true): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (uid == msg.senderUid) return Result.success(Unit)
        val now = System.currentTimeMillis()
        val needsDelivered = uid !in msg.deliveredToUids || !msg.deliveredAtMillis.containsKey(uid)
        val needsRead = sendReadReceipt && (uid !in msg.readByUids || !msg.readAtMillis.containsKey(uid))
        if (!needsDelivered && !needsRead) return Result.success(Unit)

        val updates = mutableMapOf<String, Any>()
        if (needsDelivered) {
            updates["deliveredToUids"] = FieldValue.arrayUnion(uid)
            updates["deliveredAtMillis.$uid"] = msg.deliveredAtMillis[uid] ?: now
        }
        if (needsRead) {
            updates["readByUids"] = FieldValue.arrayUnion(uid)
            updates["readAtMillis.$uid"] = msg.readAtMillis[uid] ?: now
        }
        return updateMessageFields(convId, msg.id, updates)
    }

    suspend fun updateGroupPhoto(convId: String, photoBase64: String): Result<Unit> =
        updateConversationFields(convId, mapOf("photoBase64" to photoBase64.take(200_000)))

    suspend fun markViewOnceOpened(convId: String, msg: ChatMessage): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        if (uid in msg.viewedByUids) return Result.success(Unit)
        return updateMessageFields(convId, msg.id, mapOf("viewedByUids" to (msg.viewedByUids + uid).distinct()))
    }

    suspend fun pinMessage(convId: String, msgId: String?, preview: String?): Result<Unit> {
        return try {
            db.collection("conversations").document(convId).update(
                mapOfNonNull(
                    "pinnedMessageId" to (msgId ?: ""),
                    "pinnedMessagePreview" to (preview?.take(200) ?: ""),
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/$convId")
            Result.failure(e)
        }
    }

    suspend fun setTyping(convId: String, isTyping: Boolean): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        return try {
            val op = if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("conversations").document(convId)
                .update(mapOf("typingUids" to op, "updatedAt" to serverTs()))
                .await()
            Result.success(Unit)
        } catch (_: Exception) {
            Result.success(Unit)
        }
    }

    suspend fun updateDisappearingTimer(convId: String, seconds: Long): Result<Unit> =
        updateConversationFields(convId, mapOf("disappearingSeconds" to seconds))

    suspend fun updateGroupSettings(
        convId: String,
        title: String,
        description: String,
        rulesText: String,
        announcementOnly: Boolean,
        allowMemberMedia: Boolean,
        allowMemberPolls: Boolean,
        slowModeSeconds: Long
    ): Result<Unit> = updateConversationFields(
        convId,
        mapOf(
            "title" to title.trim().take(100),
            "description" to description.trim().take(400),
            "rulesText" to rulesText.trim().take(1000),
            "announcementOnly" to announcementOnly,
            "allowMemberMedia" to allowMemberMedia,
            "allowMemberPolls" to allowMemberPolls,
            "slowModeSeconds" to slowModeSeconds
        )
    )

    suspend fun approveJoinRequest(conv: Conversation, member: ConversationMember): Result<Unit> {
        return try {
            val newMembers = (conv.memberUids + member.memberUid).distinct()
            db.collection("conversations").document(conv.id)
                .update(mapOf("memberUids" to newMembers, "updatedAt" to serverTs())).await()
            db.collection("conversations").document(conv.id)
                .collection("members").document(member.memberUid)
                .update(mapOf("status" to "active", "memberUids" to newMembers, "updatedAt" to serverTs())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}/members/${member.memberUid}")
            Result.failure(e)
        }
    }

    suspend fun moderateMember(
        conv: Conversation,
        memberUid: String,
        newRole: String? = null,
        newStatus: String? = null,
        remove: Boolean = false
    ): Result<Unit> {
        return try {
            if (remove) {
                val updatedMembers = conv.memberUids.filter { it != memberUid }
                val updatedAdmins = conv.adminUids.filter { it != memberUid }
                db.collection("conversations").document(conv.id)
                    .update(mapOf("memberUids" to updatedMembers, "adminUids" to updatedAdmins, "updatedAt" to serverTs())).await()
                db.collection("conversations").document(conv.id)
                    .collection("members").document(memberUid).delete().await()
            } else {
                val updates = mutableMapOf<String, Any>("updatedAt" to serverTs())
                if (newRole != null) {
                    updates["role"] = newRole
                    val updatedAdmins = if (newRole == "admin") (conv.adminUids + memberUid).distinct() else conv.adminUids.filter { it != memberUid }
                    updates["adminUids"] = updatedAdmins
                    db.collection("conversations").document(conv.id)
                        .update(mapOf("adminUids" to updatedAdmins, "updatedAt" to serverTs())).await()
                }
                if (newStatus != null) {
                    updates["status"] = newStatus
                    updates["canSendMessages"] = (newStatus == "active")
                }
                db.collection("conversations").document(conv.id)
                    .collection("members").document(memberUid).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "conversations/${conv.id}/members/$memberUid")
            Result.failure(e)
        }
    }

    suspend fun togglePrivateListField(field: String, chatId: String, add: Boolean): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        return try {
            val op = if (add) FieldValue.arrayUnion(chatId) else FieldValue.arrayRemove(chatId)
            db.collection("usersPrivate").document(uid)
                .update(mapOf(field to op, "updatedAt" to serverTs())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "usersPrivate/$uid")
            Result.failure(e)
        }
    }

    suspend fun saveNoteOrBookmark(title: String, content: String, tag: String, convId: String? = null, msgId: String? = null): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val noteId = "n_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        return try {
            db.collection("usersPrivate").document(uid)
                .collection("savedNotes").document(noteId)
                .set(
                    mapOfNonNull(
                        "userId" to uid,
                        "title" to title.trim().take(120).ifBlank { "Saved Note" },
                        "content" to content.trim().take(8000),
                        "tag" to tag.trim().take(40),
                        "sourceConvId" to convId,
                        "sourceMessageId" to msgId,
                        "createdAt" to serverTs(),
                        "updatedAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "usersPrivate/$uid/savedNotes/$noteId")
            Result.failure(e)
        }
    }

    suspend fun deleteSavedNote(noteId: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        return try {
            db.collection("usersPrivate").document(uid)
                .collection("savedNotes").document(noteId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "usersPrivate/$uid/savedNotes/$noteId")
            Result.failure(e)
        }
    }

    suspend fun saveDraft(convId: String, text: String) {
        if (text.isBlank()) localDb.draftDao().clearDraft(convId)
        else localDb.draftDao().upsertDraft(DraftEntity(convId, text, System.currentTimeMillis()))
    }

    suspend fun getDraft(convId: String): String = localDb.draftDao().getDraft(convId)?.text.orEmpty()

    suspend fun submitReport(targetUid: String?, targetConvId: String?, reason: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        val repId = "r_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        return try {
            db.collection("reports").document(repId).set(
                mapOfNonNull(
                    "reporterUid" to uid,
                    "targetUid" to targetUid,
                    "targetConvId" to targetConvId,
                    "reason" to reason.trim().take(500).ifBlank { "Abuse report" },
                    "createdAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports/$repId")
            Result.failure(e)
        }
    }

    suspend fun saveEncryptedBackup(passphrase: String, payloadJson: String): Result<Unit> {
        val uid = runCatching { requireUserId() }.getOrElse { return Result.failure(it) }
        return try {
            val encrypted = CryptoEngine.encryptBackupWithPassphrase(passphrase, payloadJson).take(200_000)
            db.collection("usersPrivate").document(uid)
                .update(mapOf("encryptedBackupJson" to encrypted, "updatedAt" to serverTs())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "usersPrivate/$uid")
            Result.failure(e)
        }
    }

    private suspend fun updateMessageFields(convId: String, msgId: String, fields: Map<String, Any>): Result<Unit> {
        val path = "conversations/$convId/messages/$msgId"
        return try {
            db.collection("conversations").document(convId)
                .collection("messages").document(msgId)
                .update(fields + ("updatedAt" to serverTs()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private suspend fun updateConversationFields(convId: String, fields: Map<String, Any>): Result<Unit> {
        val path = "conversations/$convId"
        return try {
            db.collection("conversations").document(convId)
                .update(fields + ("updatedAt" to serverTs()))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(
        error: Throwable,
        uid: String,
        op: OperationType,
        path: String
    ): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
        throw error
    }
}
