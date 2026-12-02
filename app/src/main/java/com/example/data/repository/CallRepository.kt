package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.CallSession
import com.example.data.model.IceCandidateDoc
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

class CallRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(context.applicationContext.getString(R.string.firestore_database_id))
    )

    fun observeCalls(uid: String): Flow<List<CallSession>> =
        db.collection("calls")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "calls")
                }
                throw error
            }

    fun observeCallSession(callId: String, uid: String): Flow<CallSession?> =
        db.collection("calls").document(callId)
            .snapshots()
            .map { it.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "calls/$callId")
                }
                throw error
            }

    fun observeCandidates(callId: String, uid: String): Flow<List<IceCandidateDoc>> =
        db.collection("calls").document(callId)
            .collection("candidates")
            .whereArrayContains("participantUids", uid)
            .snapshots()
            .map { snap ->
                snap.toObjects(IceCandidateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.LIST, "calls/$callId/candidates")
                }
                throw error
            }

    suspend fun createCall(
        callerName: String,
        participantUids: List<String>,
        callType: String,
        offerSdp: String?
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val callId = "call_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val all = (listOf(uid) + participantUids).distinct().take(12)
        val normalizedType = when (callType) {
            "group_audio" -> "groupAudio"
            "group_video" -> "groupVideo"
            "audio", "video", "groupAudio", "groupVideo" -> callType
            else -> if (callType.contains("video", ignoreCase = true)) "video" else "audio"
        }
        return try {
            db.collection("calls").document(callId).set(
                mapOfNonNull(
                    "callerUid" to uid,
                    "callerName" to callerName.take(60),
                    "participantUids" to all,
                    "callType" to normalizedType,
                    "status" to "ringing",
                    "offerSdp" to offerSdp?.take(64_000),
                    "durationSeconds" to 0L,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(callId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun updateOfferSdp(callId: String, offerSdp: String): Result<Unit> =
        updateCall(callId, mapOf("offerSdp" to offerSdp.take(64_000)))

    suspend fun answerCall(callId: String, answerSdp: String): Result<Unit> =
        updateCall(callId, mapOf("status" to "active", "answerSdp" to answerSdp.take(64_000)))

    suspend fun updateCallStatus(callId: String, status: String, durationSeconds: Long = 0L): Result<Unit> =
        updateCall(callId, mapOf("status" to status, "durationSeconds" to durationSeconds))

    suspend fun sendIceCandidate(
        callId: String,
        participantUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val candId = "ice_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        return try {
            db.collection("calls").document(callId)
                .collection("candidates").document(candId)
                .set(
                    mapOfNonNull(
                        "callId" to callId,
                        "senderUid" to uid,
                        "participantUids" to participantUids.take(12),
                        "sdpMid" to sdpMid.take(64),
                        "sdpMLineIndex" to sdpMLineIndex.toLong(),
                        "candidate" to candidate.take(2048),
                        "createdAt" to serverTs()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/candidates/$candId")
            Result.failure(e)
        }
    }

    suspend fun getCallById(callId: String): CallSession? {
        return try {
            db.collection("calls").document(callId).get().await()
                .toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun updateCall(callId: String, fields: Map<String, Any>): Result<Unit> {
        return try {
            db.collection("calls").document(callId)
                .update(fields + ("updatedAt" to serverTs())).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }
}
