package com.example.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.MediaCompression
import com.example.data.model.CallSession
import com.example.data.model.ContactEntry
import com.example.data.model.Conversation
import com.example.data.model.SavedNote
import com.example.data.model.UserLookup
import com.example.data.model.UserPrivate
import com.example.data.model.UserPublic
import com.example.data.repository.AuthRepository
import com.example.data.repository.CallRepository
import com.example.data.repository.ChatRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ChatFolder(val label: String) {
    ALL("All"),
    UNREAD("Unread"),
    PERSONAL("Personal"),
    GROUPS("Groups"),
    CHANNELS("Channels"),
    FAVORITES("Favorites"),
    ARCHIVED("Archived"),
    HIDDEN("Hidden")
}

class MainViewModel(
    private val authRepo: AuthRepository,
    private val chatRepo: ChatRepository,
    private val callRepo: CallRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    val publicProfile: StateFlow<UserPublic?> = authRepo.observePublicProfile(currentUserId)
        .catch { e -> unwrapStream(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val privateVault: StateFlow<UserPrivate?> = authRepo.observePrivateVault(currentUserId)
        .catch { e -> unwrapStream(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val conversationsState: StateFlow<UiState<List<Conversation>>> = chatRepo.observeConversations(currentUserId)
        .map<List<Conversation>, UiState<List<Conversation>>> { UiState.Success(it) }
        .catch { e ->
            val fs = unwrapFirestore(e)
            emit(UiState.Error(fs.message ?: "Unable to sync conversations"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val contacts: StateFlow<List<ContactEntry>> = chatRepo.observeContacts(currentUserId)
        .catch { e -> unwrapStream(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val savedNotes: StateFlow<List<SavedNote>> = chatRepo.observeSavedNotes(currentUserId)
        .catch { e -> unwrapStream(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val callsHistory: StateFlow<List<CallSession>> = callRepo.observeCalls(currentUserId)
        .catch { e -> unwrapStream(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _selectedFolder = MutableStateFlow(ChatFolder.ALL)
    val selectedFolder: StateFlow<ChatFolder> = _selectedFolder.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _lookupResult = MutableStateFlow<UserLookup?>(null)
    val lookupResult: StateFlow<UserLookup?> = _lookupResult.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _isOnlineNetwork = MutableStateFlow(true)
    val isOnlineNetwork: StateFlow<Boolean> = _isOnlineNetwork.asStateFlow()

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnlineNetwork.value = true
            viewModelScope.launch {
                val name = publicProfile.value?.displayName ?: "SaMiR User"
                chatRepo.flushOfflineQueue(name)
            }
        }

        override fun onLost(network: Network) {
            _isOnlineNetwork.value = false
        }
    }

    init {
        viewModelScope.launch {
            authRepo.ensureUserProvisioned(appContext)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Profile setup failed" }
        }
        runCatching { connectivityManager.registerDefaultNetworkCallback(networkCallback) }
    }

    fun selectFolder(folder: ChatFolder) {
        _selectedFolder.value = folder
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun searchFriendByGmailOrHandle(query: String) {
        viewModelScope.launch {
            _lookupResult.value = null
            authRepo.findUserByGmailOrHandle(query)
                .onSuccess { user ->
                    _lookupResult.value = user
                    if (user == null) _statusBanner.value = "No SaMiR account found for '$query'"
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Lookup failed" }
        }
    }

    fun addContactAndOpenChat(peer: UserLookup, onOpened: (String) -> Unit) {
        viewModelScope.launch {
            chatRepo.addContact(peer)
            val myName = publicProfile.value?.displayName ?: "SaMiR User"
            chatRepo.openOrCreateDirectChat(myName, peer)
                .onSuccess(onOpened)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Could not open chat" }
        }
    }

    fun openDirectChatWithContact(contact: ContactEntry, onOpened: (String) -> Unit) {
        val lookup = UserLookup(
            userId = contact.contactUid,
            username = contact.username,
            displayName = contact.displayName,
            avatarColor = contact.avatarColor
        )
        viewModelScope.launch {
            val myName = publicProfile.value?.displayName ?: "SaMiR User"
            chatRepo.openOrCreateDirectChat(myName, lookup)
                .onSuccess(onOpened)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Could not open chat" }
        }
    }

    fun createGroupOrChannel(
        type: String,
        visibility: String,
        title: String,
        description: String,
        memberIds: List<String>,
        photoUri: Uri? = null,
        onCreated: (String) -> Unit
    ) {
        if (title.isBlank()) {
            _statusBanner.value = "Group or channel name cannot be empty"
            return
        }
        viewModelScope.launch {
            val photoB64 = photoUri?.let { uri ->
                withContext(Dispatchers.IO) { MediaCompression.compressAvatarUri(appContext, uri) }
            }
            val profile = publicProfile.value
            chatRepo.createGroupOrChannel(
                myName = profile?.displayName ?: "SaMiR User",
                myUsername = profile?.username ?: "samir_user",
                type = type,
                visibility = visibility,
                title = title,
                description = description,
                memberIds = memberIds,
                photoBase64 = photoB64
            ).onSuccess(onCreated)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Creation failed" }
        }
    }

    fun joinByInviteCode(code: String, onJoined: (String) -> Unit) {
        viewModelScope.launch {
            val profile = publicProfile.value
            chatRepo.joinByInviteCode(
                code = code,
                myName = profile?.displayName ?: "SaMiR User",
                myUsername = profile?.username ?: "samir_user"
            ).onSuccess { convId ->
                _statusBanner.value = "Joined / Request sent!"
                onJoined(convId)
            }.onFailure {
                _statusBanner.value = it.localizedMessage ?: "Invite code invalid"
            }
        }
    }

    fun toggleChatFlag(field: String, chatId: String, currentlyActive: Boolean) {
        viewModelScope.launch {
            chatRepo.togglePrivateListField(field, chatId, !currentlyActive)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Action failed" }
        }
    }

    fun saveNote(title: String, content: String, tag: String = "note") {
        if (content.isBlank()) return
        viewModelScope.launch {
            chatRepo.saveNoteOrBookmark(title, content, tag)
                .onSuccess { _statusBanner.value = "Saved to personal vault" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save note" }
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            chatRepo.deleteSavedNote(noteId)
        }
    }

    fun blockUser(peerUid: String, currentlyBlocked: Boolean) {
        viewModelScope.launch {
            chatRepo.togglePrivateListField("blockedUids", peerUid, !currentlyBlocked)
                .onSuccess {
                    _statusBanner.value = if (!currentlyBlocked) "User blocked" else "User unblocked"
                }
        }
    }

    fun reportAbuse(targetUid: String?, targetConvId: String?, reason: String) {
        viewModelScope.launch {
            chatRepo.submitReport(targetUid, targetConvId, reason)
                .onSuccess { _statusBanner.value = "Report submitted" }
        }
    }

    fun updateOnlinePresence(online: Boolean) {
        viewModelScope.launch { authRepo.updateOnlinePresence(currentUserId, online) }
    }

    private fun unwrapFirestore(error: Throwable): Throwable {
        val fs = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fs == null && error is CancellationException) throw error
        return fs ?: error
    }

    private fun unwrapStream(error: Throwable) {
        val fs = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fs == null && error is CancellationException) throw error
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { connectivityManager.unregisterNetworkCallback(networkCallback) }
    }
}
