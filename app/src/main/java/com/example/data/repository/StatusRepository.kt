package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.StatusStory
import com.example.data.model.mapOfNonNull
import com.example.data.model.serverTs
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

class StatusRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    )

    fun observeStatuses(uid: String): Flow<List<StatusStory>> =
        db.collection("statuses")
            .whereArrayContains("visibleToUids", uid)
            .snapshots()
            .map { snap ->
                val now = System.currentTimeMillis()
                snap.toObjects(StatusStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { it.expiresAtMillis > now || (it.authorUid == uid && it.archived) }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "statuses")
                }
                throw error
            }

    suspend fun publishStatus(
        authorName: String,
        avatarColor: Long,
        type: String,
        textContent: String?,
        caption: String?,
        bgColorHex: String?,
        mediaBase64: String?,
        mimeType: String?,
        privacyMode: String,
        audienceUids: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val statusId = "st_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val visible = (listOf(uid) + audienceUids).distinct().take(50)
        val expiresAt = System.currentTimeMillis() + 86_400_000L
        return try {
            db.collection("statuses").document(statusId).set(
                mapOfNonNull(
                    "authorUid" to uid,
                    "authorName" to authorName.take(60),
                    "authorAvatarColor" to avatarColor,
                    "type" to type,
                    "textContent" to textContent?.take(1000),
                    "caption" to caption?.take(300),
                    "bgColorHex" to bgColorHex?.take(16),
                    "mediaBase64" to mediaBase64?.take(600_000),
                    "mimeType" to mimeType?.take(80),
                    "privacyMode" to privacyMode,
                    "visibleToUids" to visible,
                    "viewerUids" to emptyList<String>(),
                    "reactions" to emptyMap<String, String>(),
                    "expiresAtMillis" to expiresAt,
                    "archived" to false,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    suspend fun markViewed(status: StatusStory): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (uid in status.viewerUids || uid == status.authorUid) return Result.success(Unit)
        return try {
            db.collection("statuses").document(status.id).update(
                mapOf("viewerUids" to (status.viewerUids + uid).distinct(), "updatedAt" to serverTs())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun reactToStatus(status: StatusStory, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val updated = status.reactions.toMutableMap().apply { put(uid, emoji) }
        return try {
            db.collection("statuses").document(status.id).update(
                mapOf("reactions" to updated, "updatedAt" to serverTs())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "statuses/${status.id}")
            Result.failure(e)
        }
    }

    suspend fun archiveStatus(statusId: String, archived: Boolean): Result<Unit> {
        return try {
            db.collection("statuses").document(statusId).update(
                mapOf("archived" to archived, "updatedAt" to serverTs())
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> {
        return try {
            db.collection("statuses").document(statusId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "statuses/$statusId")
            Result.failure(e)
        }
    }

    suspend fun sendReplyToStatus(
        status: StatusStory,
        replyText: String,
        myName: String,
        chatRepo: ChatRepository
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (replyText.isBlank() || status.authorUid == uid) {
            return Result.failure(IllegalArgumentException("Cannot reply to this status"))
        }
        return try {
            val publicSnap = runCatching {
                db.collection("usersPublic").document(status.authorUid).get().await()
            }.getOrNull()
            val peerLookup = com.example.data.model.UserLookup(
                id = status.authorUid,
                userId = status.authorUid,
                username = publicSnap?.getString("username").orEmpty().ifBlank {
                    status.authorName.lowercase().replace(" ", "_")
                },
                displayName = publicSnap?.getString("displayName").orEmpty().ifBlank { status.authorName },
                publicKey = publicSnap?.getString("publicKey").orEmpty(),
                avatarColor = publicSnap?.getLong("avatarColor") ?: status.authorAvatarColor
            )
            val convRes = chatRepo.openOrCreateDirectChat(myName, peerLookup)
            val convId = convRes.getOrElse { return Result.failure(it) }
            val convSnap = db.collection("conversations").document(convId).get().await()
            val conv = convSnap.toObject(
                com.example.data.model.Conversation::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Conversation not found"))

            val snippet = status.caption?.takeIf { it.isNotBlank() }
                ?: status.textContent?.takeIf { it.isNotBlank() }
                ?: if (status.type == "voice") "Voice Status" else "Photo Status"
            chatRepo.sendMessage(
                conv = conv,
                senderName = myName,
                type = "text",
                plaintext = replyText.trim(),
                peerPublicKey = peerLookup.publicKey.ifBlank { null },
                replyToId = status.id,
                replyToPreview = "Status: $snippet"
            ).map { convId }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
