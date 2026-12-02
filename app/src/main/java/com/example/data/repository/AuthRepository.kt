package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.core.CryptoEngine
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.UserLookup
import com.example.data.model.UserPrivate
import com.example.data.model.UserPublic
import com.example.data.model.mapOfNonNull
import com.example.data.model.serverTs
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.absoluteValue

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class AuthRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        if (auth.currentUser != null) {
            onAuthSuccess()
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } catch (_: NoCredentialException) {
                onUnauthenticated()
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Unable to launch Google Sign-In from this context")
            return
        }
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
        scope.launch {
            try {
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    onAuthSuccess()
                } else {
                    onAuthError("Unexpected credential type")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: NoCredentialException) {
                Log.w("Auth", "No Google credentials available on device", e)
                onAuthError("No Google account found on this device. Please add a Google account in device Settings.")
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Sign in failed")
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    val uid = auth.currentUser?.uid
                    if (!uid.isNullOrBlank()) {
                        runCatching {
                            db.collection("usersPublic").document(uid)
                                .update(
                                    mapOf(
                                        "online" to false,
                                        "lastSeenAtMillis" to System.currentTimeMillis(),
                                        "updatedAt" to serverTs()
                                    )
                                )
                                .await()
                        }
                    }
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    auth.signOut()
                    onSignOutComplete()
                }
            }
        }
    }

    suspend fun ensureUserProvisioned(context: Context): Result<UserPublic> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Not authenticated"))
        val uid = user.uid
        val email = user.email?.trim()?.lowercase().orEmpty().ifBlank { "$uid@gmail.com" }
        val displayName = user.displayName?.take(50)?.ifBlank { email.substringBefore("@") }
            ?: email.substringBefore("@")
        val sanitizedBase = email.substringBefore("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .take(20)
            .ifBlank { "samir_user" }
        val defaultUsername = "${sanitizedBase}_${uid.take(4).lowercase()}"
        val avatarColor = (uid.hashCode().absoluteValue % 8).toLong()
        val (pubKey, _) = CryptoEngine.getOrCreateKeyPair(context, uid)
        val gmailHash = CryptoEngine.sha256Hex(email)
        val deviceInfo = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"

        return try {
            val publicRef = db.collection("usersPublic").document(uid)
            val existingPub = publicRef.get().await()
            val finalProfile: UserPublic

            if (!existingPub.exists()) {
                val now = System.currentTimeMillis()
                val payload = mapOfNonNull(
                    "userId" to uid,
                    "username" to defaultUsername,
                    "displayName" to displayName,
                    "bio" to "Connected via Gmail on SaMiR",
                    "avatarColor" to avatarColor,
                    "publicKey" to pubKey,
                    "online" to true,
                    "lastSeenAtMillis" to now,
                    "lastSeenPrivacy" to "everyone",
                    "onlinePrivacy" to "everyone",
                    "photoPrivacy" to "everyone",
                    "aboutPrivacy" to "everyone",
                    "readReceiptsEnabled" to true,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                publicRef.set(payload).await()
                finalProfile = UserPublic(
                    id = uid,
                    userId = uid,
                    username = defaultUsername,
                    displayName = displayName,
                    bio = "Connected via Gmail on SaMiR",
                    avatarColor = avatarColor,
                    publicKey = pubKey,
                    online = true,
                    lastSeenAtMillis = now
                )
            } else {
                publicRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeenAtMillis" to System.currentTimeMillis(),
                        "publicKey" to pubKey,
                        "updatedAt" to serverTs()
                    )
                ).await()
                finalProfile = existingPub.toObject(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: UserPublic(id = uid, userId = uid, username = defaultUsername, displayName = displayName)
            }

            // Ensure username & gmailHash lookup entries exist
            val lookupPayload = mapOfNonNull(
                "userId" to uid,
                "username" to finalProfile.username,
                "displayName" to finalProfile.displayName,
                "publicKey" to pubKey,
                "avatarColor" to finalProfile.avatarColor,
                "createdAt" to serverTs(),
                "updatedAt" to serverTs()
            )
            val usernameRef = db.collection("usernames").document(finalProfile.username)
            if (!usernameRef.get().await().exists()) {
                usernameRef.set(lookupPayload).await()
            }
            val gmailRef = db.collection("gmailIndex").document(gmailHash)
            if (!gmailRef.get().await().exists()) {
                gmailRef.set(lookupPayload).await()
            }

            // Ensure owner-only private vault exists
            val privRef = db.collection("usersPrivate").document(uid)
            if (!privRef.get().await().exists()) {
                val privPayload = mapOfNonNull(
                    "userId" to uid,
                    "email" to email,
                    "blockedUids" to emptyList<String>(),
                    "archivedChatIds" to emptyList<String>(),
                    "pinnedChatIds" to emptyList<String>(),
                    "mutedChatIds" to emptyList<String>(),
                    "unreadChatIds" to emptyList<String>(),
                    "favoriteChatIds" to emptyList<String>(),
                    "hiddenChatIds" to emptyList<String>(),
                    "lockedChatIds" to emptyList<String>(),
                    "recentSearches" to emptyList<String>(),
                    "activeSessionInfo" to deviceInfo,
                    "createdAt" to serverTs(),
                    "updatedAt" to serverTs()
                )
                privRef.set(privPayload).await()
            } else {
                privRef.update(mapOf("activeSessionInfo" to deviceInfo, "updatedAt" to serverTs())).await()
            }

            Result.success(finalProfile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "usersPublic/$uid")
            Result.failure(e)
        }
    }

    fun observePublicProfile(uid: String): Flow<UserPublic?> =
        db.collection("usersPublic").document(uid)
            .snapshots()
            .map { it.toObject(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "usersPublic/$uid")
                }
                throw error
            }

    fun observePrivateVault(uid: String): Flow<UserPrivate?> =
        db.collection("usersPrivate").document(uid)
            .snapshots()
            .map { it.toObject(UserPrivate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == uid) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "usersPrivate/$uid")
                }
                throw error
            }

    suspend fun findUserByGmailOrHandle(query: String): Result<UserLookup?> {
        val clean = query.trim().lowercase().removePrefix("@")
        if (clean.length < 3) return Result.success(null)
        return try {
            val snap = if (clean.contains("@")) {
                val hash = CryptoEngine.sha256Hex(clean)
                db.collection("gmailIndex").document(hash).get().await()
            } else {
                val validId = clean.replace(Regex("[^a-z0-9_\\-]"), "_")
                db.collection("usernames").document(validId).get().await()
            }
            Result.success(snap.toObject(UserLookup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "lookup/$clean")
            Result.failure(e)
        }
    }

    suspend fun getPeerPublicProfile(peerUid: String): Result<UserPublic?> {
        return try {
            val snap = db.collection("usersPublic").document(peerUid).get().await()
            Result.success(snap.toObject(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "usersPublic/$peerUid")
            Result.failure(e)
        }
    }

    fun observePeerPublicProfile(peerUid: String): Flow<UserPublic?> =
        db.collection("usersPublic").document(peerUid)
            .snapshots()
            .map { it.toObject(UserPublic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser != null) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "usersPublic/$peerUid")
                }
                emit(null)
            }

    suspend fun updateProfileSettings(
        uid: String,
        displayName: String,
        bio: String,
        lastSeenPrivacy: String,
        onlinePrivacy: String,
        photoPrivacy: String,
        aboutPrivacy: String,
        readReceiptsEnabled: Boolean
    ): Result<Unit> {
        return try {
            val safeName = displayName.trim().take(60).ifBlank { "SaMiR User" }
            val safeBio = bio.trim().take(240)
            db.collection("usersPublic").document(uid).update(
                mapOf(
                    "displayName" to safeName,
                    "bio" to safeBio,
                    "lastSeenPrivacy" to lastSeenPrivacy,
                    "onlinePrivacy" to onlinePrivacy,
                    "photoPrivacy" to photoPrivacy,
                    "aboutPrivacy" to aboutPrivacy,
                    "readReceiptsEnabled" to readReceiptsEnabled,
                    "updatedAt" to serverTs()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "usersPublic/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateOnlinePresence(uid: String, online: Boolean): Result<Unit> {
        return try {
            if (auth.currentUser?.uid != uid) return Result.success(Unit)
            db.collection("usersPublic").document(uid)
                .update(
                    mapOf(
                        "online" to online,
                        "lastSeenAtMillis" to System.currentTimeMillis(),
                        "updatedAt" to serverTs()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
