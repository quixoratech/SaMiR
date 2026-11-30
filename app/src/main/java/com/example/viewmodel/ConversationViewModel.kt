package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.CryptoEngine
import com.example.core.MediaCompression
import com.example.core.VoiceAudioManager
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.ConversationMember
import com.example.data.model.UserPublic
import com.example.data.repository.AiRepository
import com.example.data.repository.AuthRepository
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

class ConversationViewModel(
    private val convId: String,
    private val currentUserId: String,
    private val chatRepo: ChatRepository,
    private val authRepo: AuthRepository,
    private val aiRepo: AiRepository,
    private val appContext: Context
) : ViewModel() {

    val voiceManager = VoiceAudioManager(appContext)

    val conversation: StateFlow<Conversation?> = chatRepo.observeConversation(convId, currentUserId)
        .catch { e -> rethrowIfPureCancellation(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val messagesState: StateFlow<UiState<List<ChatMessage>>> = chatRepo.observeMessages(convId, currentUserId)
        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
        .catch { e ->
            val fs = extractFirestoreError(e)
            emit(UiState.Error(fs.message ?: "Unable to load messages"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val members: StateFlow<List<ConversationMember>> = chatRepo.observeMembers(convId, currentUserId)
        .catch { e -> rethrowIfPureCancellation(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _peerProfile = MutableStateFlow<UserPublic?>(null)
    val peerProfile: StateFlow<UserPublic?> = _peerProfile.asStateFlow()

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _smartReplies = MutableStateFlow<List<String>>(emptyList())
    val smartReplies: StateFlow<List<String>> = _smartReplies.asStateFlow()

    private val _aiOutputBanner = MutableStateFlow<String?>(null)
    val aiOutputBanner: StateFlow<String?> = _aiOutputBanner.asStateFlow()

    private val _translations = MutableStateFlow<Map<String, String>>(emptyMap())
    val translations: StateFlow<Map<String, String>> = _translations.asStateFlow()

    private val _chunkMediaCache = MutableStateFlow<Map<String, String>>(emptyMap())
    val chunkMediaCache: StateFlow<Map<String, String>> = _chunkMediaCache.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Float?>(null)
    val uploadProgress: StateFlow<Float?> = _uploadProgress.asStateFlow()

    private val _isRecordingVoice = MutableStateFlow(false)
    val isRecordingVoice: StateFlow<Boolean> = _isRecordingVoice.asStateFlow()

    private val _playingMsgId = MutableStateFlow<String?>(null)
    val playingMsgId: StateFlow<String?> = _playingMsgId.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    init {
        viewModelScope.launch {
            _draftText.value = chatRepo.getDraft(convId)
        }
        viewModelScope.launch {
            conversation.collect { conv ->
                if (conv != null && conv.type == "direct" && _peerProfile.value == null) {
                    val peerUid = conv.memberUids.firstOrNull { it != currentUserId }
                    if (!peerUid.isNullOrBlank()) {
                        authRepo.getPeerPublicProfile(peerUid).onSuccess { _peerProfile.value = it }
                    }
                }
            }
        }
    }

    fun decryptMessageText(msg: ChatMessage): String {
        if (msg.deleted) return "This message was deleted"
        if (!msg.encrypted || msg.ciphertext.isNullOrBlank() || msg.iv.isNullOrBlank()) return msg.text
        val peerKey = _peerProfile.value?.publicKey ?: return msg.text
        return CryptoEngine.decryptFromPeer(appContext, currentUserId, peerKey, msg.ciphertext, msg.iv)
            ?: msg.text
    }

    fun onDraftChanged(value: String) {
        _draftText.value = value
        viewModelScope.launch {
            chatRepo.saveDraft(convId, value)
            chatRepo.setTyping(convId, value.isNotBlank())
        }
    }

    fun setReplyingTo(msg: ChatMessage?) {
        _replyingTo.value = msg
        _editingMessage.value = null
    }

    fun setEditingMessage(msg: ChatMessage?) {
        _editingMessage.value = msg
        _replyingTo.value = null
        if (msg != null) _draftText.value = decryptMessageText(msg)
    }

    fun clearAiOutput() {
        _aiOutputBanner.value = null
    }

    fun sendTextMessage(
        senderName: String,
        silent: Boolean = false,
        scheduledForMillis: Long = 0L
    ) {
        val text = _draftText.value.trim()
        val conv = conversation.value ?: return
        if (text.isBlank()) return

        val editing = _editingMessage.value
        if (editing != null) {
            viewModelScope.launch {
                chatRepo.editMessage(convId, editing.id, text)
                _editingMessage.value = null
                _draftText.value = ""
                chatRepo.setTyping(convId, false)
            }
            return
        }

        val reply = _replyingTo.value
        _draftText.value = ""
        _replyingTo.value = null
        viewModelScope.launch {
            chatRepo.setTyping(convId, false)
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = "text",
                plaintext = text,
                peerPublicKey = _peerProfile.value?.publicKey,
                replyToId = reply?.id,
                replyToPreview = reply?.let { "${it.senderName}: ${decryptMessageText(it).take(60)}" },
                silent = silent,
                scheduledForMillis = scheduledForMillis
            )
        }
    }

    fun sendSpecialType(
        senderName: String,
        type: String,
        text: String
    ) {
        val conv = conversation.value ?: return
        viewModelScope.launch {
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = type,
                plaintext = text
            )
        }
    }

    fun sendPoll(
        senderName: String,
        question: String,
        options: List<String>,
        isQuiz: Boolean,
        correctIndex: Int
    ) {
        val conv = conversation.value ?: return
        if (question.isBlank() || options.size < 2) return
        viewModelScope.launch {
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = if (isQuiz) "quiz" else "poll",
                plaintext = question,
                pollQuestion = question,
                pollOptions = options,
                pollQuiz = isQuiz,
                pollCorrectIndex = correctIndex.toLong()
            )
        }
    }

    fun sendImageUri(
        senderName: String,
        uri: Uri,
        originalQuality: Boolean,
        viewOnce: Boolean
    ) {
        val conv = conversation.value ?: return
        viewModelScope.launch {
            _uploadProgress.value = 0.25f
            val payload = withContext(Dispatchers.IO) {
                MediaCompression.compressImageUri(appContext, uri, originalQuality)
            }
            if (payload == null) {
                _uploadProgress.value = null
                _aiOutputBanner.value = "Could not process selected image."
                return@launch
            }
            _uploadProgress.value = 0.7f
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = "image",
                plaintext = if (viewOnce) "View once photo" else payload.fileName,
                mediaName = payload.fileName,
                mediaMimeType = payload.mimeType,
                mediaSizeBytes = payload.sizeBytes,
                mediaInlineBase64 = payload.base64.ifBlank { null },
                mediaChunks = payload.chunks,
                viewOnce = viewOnce
            )
            _uploadProgress.value = null
        }
    }

    fun sendDocumentUri(senderName: String, uri: Uri) {
        val conv = conversation.value ?: return
        viewModelScope.launch {
            _uploadProgress.value = 0.3f
            val payload = withContext(Dispatchers.IO) {
                MediaCompression.encodeDocumentUri(appContext, uri)
            }
            if (payload == null) {
                _uploadProgress.value = null
                _aiOutputBanner.value = "File must be under 1.5 MB for free P2P/Firestore sharing."
                return@launch
            }
            _uploadProgress.value = 0.8f
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = "file",
                plaintext = payload.fileName,
                mediaName = payload.fileName,
                mediaMimeType = payload.mimeType,
                mediaSizeBytes = payload.sizeBytes,
                mediaInlineBase64 = payload.base64.ifBlank { null },
                mediaChunks = payload.chunks
            )
            _uploadProgress.value = null
        }
    }

    fun toggleVoiceRecording(senderName: String) {
        if (!_isRecordingVoice.value) {
            val started = voiceManager.startRecording()
            _isRecordingVoice.value = started
            if (!started) _aiOutputBanner.value = "Microphone permission needed to record voice notes."
        } else {
            _isRecordingVoice.value = false
            val recorded = voiceManager.stopRecordingAndEncode()
            val conv = conversation.value ?: return
            if (recorded != null) {
                val (b64, durationSec) = recorded
                viewModelScope.launch {
                    chatRepo.sendMessage(
                        conv = conv,
                        senderName = senderName,
                        type = "voice",
                        plaintext = "Voice note (${durationSec}s)",
                        mediaName = "voice_note.m4a",
                        mediaMimeType = "audio/mp4",
                        mediaDurationSec = durationSec.toLong(),
                        mediaInlineBase64 = b64
                    )
                }
            } else {
                _aiOutputBanner.value = "Voice note was empty or too long."
            }
        }
    }

    fun toggleVoicePlayback(msg: ChatMessage) {
        val b64 = msg.mediaInlineBase64 ?: return
        if (_playingMsgId.value == msg.id) {
            voiceManager.stopPlayback()
            _playingMsgId.value = null
        } else {
            _playingMsgId.value = msg.id
            voiceManager.playBase64Audio(msg.id, b64, _playbackSpeed.value) {
                _playingMsgId.value = null
            }
        }
    }

    fun cyclePlaybackSpeed() {
        val next = when (_playbackSpeed.value) {
            1.0f -> 1.5f
            1.5f -> 2.0f
            else -> 1.0f
        }
        _playbackSpeed.value = next
        voiceManager.updateSpeed(next)
    }

    fun ensureChunkedMediaLoaded(msg: ChatMessage) {
        if (!msg.hasChunkedMedia || _chunkMediaCache.value.containsKey(msg.id)) return
        viewModelScope.launch {
            val combined = chatRepo.loadChunkedMedia(convId, msg.id)
            if (combined != null) {
                _chunkMediaCache.value = _chunkMediaCache.value + (msg.id to combined)
            }
        }
    }

    fun react(msg: ChatMessage, emoji: String) {
        viewModelScope.launch { chatRepo.toggleReaction(convId, msg, emoji) }
    }

    fun star(msg: ChatMessage) {
        viewModelScope.launch { chatRepo.toggleStarMessage(convId, msg) }
    }

    fun bookmarkMessage(msg: ChatMessage) {
        viewModelScope.launch {
            chatRepo.saveNoteOrBookmark(
                title = "From ${msg.senderName}",
                content = decryptMessageText(msg),
                tag = "bookmark",
                convId = convId,
                msgId = msg.id
            ).onSuccess { _aiOutputBanner.value = "Bookmarked to Saved Messages" }
        }
    }

    fun pin(msg: ChatMessage) {
        viewModelScope.launch { chatRepo.pinMessage(convId, msg.id, decryptMessageText(msg)) }
    }

    fun unpin() {
        viewModelScope.launch { chatRepo.pinMessage(convId, null, null) }
    }

    fun delete(msg: ChatMessage) {
        viewModelScope.launch { chatRepo.deleteMessage(convId, msg.id) }
    }

    fun votePoll(msg: ChatMessage, index: Int) {
        viewModelScope.launch { chatRepo.votePoll(convId, msg, index) }
    }

    fun markMessagesRead(messages: List<ChatMessage>) {
        viewModelScope.launch {
            messages.filter { it.senderUid != currentUserId && currentUserId !in it.readByUids }
                .takeLast(10)
                .forEach { chatRepo.markRead(convId, it) }
        }
    }

    fun markViewOnceOpened(msg: ChatMessage) {
        viewModelScope.launch { chatRepo.markViewOnceOpened(convId, msg) }
    }

    fun setDisappearingSeconds(seconds: Long) {
        viewModelScope.launch { chatRepo.updateDisappearingTimer(convId, seconds) }
    }

    fun forwardToConversation(targetConv: Conversation, msg: ChatMessage, senderName: String) {
        viewModelScope.launch {
            chatRepo.sendMessage(
                conv = targetConv,
                senderName = senderName,
                type = "text",
                plaintext = decryptMessageText(msg),
                forwardedFrom = msg.senderName
            ).onSuccess { _aiOutputBanner.value = "Forwarded to ${targetConv.title}" }
        }
    }

    // --- AI Features (Firebase AI Logic: gemini-3.8-flash) ---

    fun translateMessage(msg: ChatMessage, targetLanguage: String = "English") {
        val text = decryptMessageText(msg)
        viewModelScope.launch {
            _aiOutputBanner.value = "Translating with SaMiR AI..."
            aiRepo.translateText(text, targetLanguage)
                .onSuccess { translated ->
                    _translations.value = _translations.value + (msg.id to translated)
                    _aiOutputBanner.value = null
                }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Translation failed" }
        }
    }

    fun transcribeVoiceMessage(msg: ChatMessage) {
        val b64 = msg.mediaInlineBase64 ?: return
        viewModelScope.launch {
            _aiOutputBanner.value = "Transcribing voice note with Gemini..."
            aiRepo.transcribeVoiceNote(b64)
                .onSuccess { text ->
                    _translations.value = _translations.value + (msg.id to "Transcript: $text")
                    _aiOutputBanner.value = null
                }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Transcription failed" }
        }
    }

    fun summarizeRecentMessages(messages: List<ChatMessage>) {
        val snippet = messages.takeLast(20).joinToString("\n") { "${it.senderName}: ${decryptMessageText(it)}" }
        if (snippet.isBlank()) return
        viewModelScope.launch {
            _aiOutputBanner.value = "Summarizing chat..."
            aiRepo.summarizeMessages(snippet)
                .onSuccess { summary -> _aiOutputBanner.value = summary }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Summary failed" }
        }
    }

    fun polishCurrentDraft() {
        val current = _draftText.value.trim()
        if (current.isBlank()) return
        viewModelScope.launch {
            _aiOutputBanner.value = "Polishing draft..."
            aiRepo.polishDraft(current)
                .onSuccess { polished ->
                    _draftText.value = polished
                    _aiOutputBanner.value = null
                }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Polish failed" }
        }
    }

    fun refreshSmartReplies(messages: List<ChatMessage>) {
        val contextText = messages.takeLast(6).joinToString("\n") { "${it.senderName}: ${decryptMessageText(it)}" }
        if (contextText.isBlank()) return
        viewModelScope.launch {
            aiRepo.generateSmartReplies(contextText)
                .onSuccess { _smartReplies.value = it }
        }
    }

    // Group/Channel Admin Actions
    fun updateGroupSettings(
        title: String,
        description: String,
        rulesText: String,
        announcementOnly: Boolean,
        allowMemberMedia: Boolean,
        allowMemberPolls: Boolean,
        slowModeSeconds: Long
    ) {
        viewModelScope.launch {
            chatRepo.updateGroupSettings(
                convId, title, description, rulesText, announcementOnly, allowMemberMedia, allowMemberPolls, slowModeSeconds
            ).onSuccess { _aiOutputBanner.value = "Settings updated" }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Failed to update settings" }
        }
    }

    fun approveJoinRequest(member: ConversationMember) {
        val conv = conversation.value ?: return
        viewModelScope.launch { chatRepo.approveJoinRequest(conv, member) }
    }

    fun moderateMember(memberUid: String, role: String? = null, status: String? = null, remove: Boolean = false) {
        val conv = conversation.value ?: return
        viewModelScope.launch { chatRepo.moderateMember(conv, memberUid, role, status, remove) }
    }

    private fun extractFirestoreError(error: Throwable): Throwable {
        val fs = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fs == null && error is CancellationException) throw error
        return fs ?: error
    }

    private fun rethrowIfPureCancellation(error: Throwable) {
        val fs = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fs == null && error is CancellationException) throw error
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.stopPlayback()
        voiceManager.stopRecordingAndDiscard()
    }
}
