package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Base64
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException

sealed interface SmartRepliesUiState {
    data object Idle : SmartRepliesUiState
    data object Loading : SmartRepliesUiState
    data class Success(val replies: List<String>) : SmartRepliesUiState
    data class Error(val message: String) : SmartRepliesUiState
}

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

    @OptIn(ExperimentalCoroutinesApi::class)
    val peerProfile: StateFlow<UserPublic?> = conversation
        .map { conv ->
            if (conv?.type == "direct") conv.memberUids.firstOrNull { it != currentUserId } else null
        }
        .distinctUntilChanged()
        .flatMapLatest { peerUid ->
            if (peerUid.isNullOrBlank()) flowOf(null)
            else authRepo.observePeerPublicProfile(peerUid)
        }
        .catch { e -> rethrowIfPureCancellation(e) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val typingDisplayNames: StateFlow<List<String>> = combine(
        conversation,
        members,
        peerProfile,
        messagesState
    ) { conv, memberList, peer, msgState ->
        val typingIds = conv?.typingUids?.filter { it != currentUserId }.orEmpty()
        if (typingIds.isEmpty()) return@combine emptyList()
        val msgs = (msgState as? UiState.Success)?.data.orEmpty()
        typingIds.map { uid ->
            val member = memberList.firstOrNull { it.memberUid == uid }
            member?.displayName?.takeIf { it.isNotBlank() && it != "Member" }
                ?: (if (conv?.type == "direct" && peer?.userId == uid) peer.displayName.takeIf { it.isNotBlank() } else null)
                ?: msgs.lastOrNull { it.senderUid == uid }?.senderName?.takeIf { it.isNotBlank() }
                ?: member?.username?.takeIf { it.isNotBlank() && it != "member" }
                ?: "Someone"
        }.distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _draftText = MutableStateFlow("")
    val draftText: StateFlow<String> = _draftText.asStateFlow()

    private val _replyingTo = MutableStateFlow<ChatMessage?>(null)
    val replyingTo: StateFlow<ChatMessage?> = _replyingTo.asStateFlow()

    private val _editingMessage = MutableStateFlow<ChatMessage?>(null)
    val editingMessage: StateFlow<ChatMessage?> = _editingMessage.asStateFlow()

    private val _smartRepliesState = MutableStateFlow<SmartRepliesUiState>(SmartRepliesUiState.Idle)
    val smartRepliesState: StateFlow<SmartRepliesUiState> = _smartRepliesState.asStateFlow()

    private var smartReplyJob: Job? = null
    private var lastAutoAnalyzedMsgId: String? = null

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

    private val _isHoldingVoiceRecord = MutableStateFlow(false)
    val isHoldingVoiceRecord: StateFlow<Boolean> = _isHoldingVoiceRecord.asStateFlow()

    val recordingAmplitudes: StateFlow<List<Float>> = voiceManager.recordingAmplitudes
    val recordingElapsedSec: StateFlow<Int> = voiceManager.recordingElapsedSec

    private val _playingMsgId = MutableStateFlow<String?>(null)
    val playingMsgId: StateFlow<String?> = _playingMsgId.asStateFlow()

    val playbackProgress: StateFlow<Float> = voiceManager.playbackProgress
    val playbackPositionSec: StateFlow<Int> = voiceManager.playbackPositionSec
    val playbackDurationSec: StateFlow<Int> = voiceManager.playbackDurationSec
    val livePlaybackAmplitude: StateFlow<Float> = voiceManager.livePlaybackAmplitude
    val voiceWaveforms: StateFlow<Map<String, List<Float>>> = voiceManager.waveformCache

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private var typingIdleJob: Job? = null
    @Volatile
    private var currentlyTyping = false

    init {
        viewModelScope.launch {
            _draftText.value = chatRepo.getDraft(convId)
        }
    }

    fun decryptMessageText(msg: ChatMessage): String {
        if (msg.deleted) return "This message was deleted"
        if (!msg.encrypted || msg.ciphertext.isNullOrBlank() || msg.iv.isNullOrBlank()) return msg.text
        val peerKey = peerProfile.value?.publicKey ?: return msg.text
        return CryptoEngine.decryptFromPeer(appContext, currentUserId, peerKey, msg.ciphertext, msg.iv)
            ?: msg.text
    }

    fun onDraftChanged(value: String) {
        _draftText.value = value
        typingIdleJob?.cancel()
        viewModelScope.launch {
            chatRepo.saveDraft(convId, value)
            if (value.isNotBlank()) {
                currentlyTyping = true
                chatRepo.setTyping(convId, true)
            } else if (currentlyTyping) {
                currentlyTyping = false
                chatRepo.setTyping(convId, false)
            }
        }
        if (value.isNotBlank()) {
            typingIdleJob = viewModelScope.launch {
                delay(4000L)
                if (currentlyTyping) {
                    currentlyTyping = false
                    chatRepo.setTyping(convId, false)
                }
            }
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
            typingIdleJob?.cancel()
            currentlyTyping = false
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
        typingIdleJob?.cancel()
        currentlyTyping = false
        viewModelScope.launch {
            chatRepo.setTyping(convId, false)
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = "text",
                plaintext = text,
                peerPublicKey = peerProfile.value?.publicKey,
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

    fun startHoldVoiceRecording(): Boolean {
        if (_isRecordingVoice.value) return true
        val started = voiceManager.startRecording()
        _isRecordingVoice.value = started
        _isHoldingVoiceRecord.value = started
        if (!started) _aiOutputBanner.value = "Microphone permission needed to record voice notes."
        return started
    }

    fun promoteHoldToHandsFree() {
        if (_isRecordingVoice.value) {
            _isHoldingVoiceRecord.value = false
        }
    }

    fun finishHoldVoiceRecording(senderName: String, cancelled: Boolean) {
        if (!_isRecordingVoice.value) return
        _isHoldingVoiceRecord.value = false
        _isRecordingVoice.value = false
        if (cancelled) {
            voiceManager.stopRecordingAndDiscard()
        } else {
            finishAndUploadVoiceNote(senderName)
        }
    }

    fun toggleVoiceRecording(senderName: String) {
        if (!_isRecordingVoice.value) {
            _isHoldingVoiceRecord.value = false
            val started = voiceManager.startRecording()
            _isRecordingVoice.value = started
            if (!started) _aiOutputBanner.value = "Microphone permission needed to record voice notes."
        } else {
            _isHoldingVoiceRecord.value = false
            _isRecordingVoice.value = false
            finishAndUploadVoiceNote(senderName)
        }
    }

    fun cancelVoiceRecording() {
        _isHoldingVoiceRecord.value = false
        _isRecordingVoice.value = false
        voiceManager.stopRecordingAndDiscard()
    }

    private fun finishAndUploadVoiceNote(senderName: String) {
        val recorded = voiceManager.stopRecordingToFile()
        val conv = conversation.value
        if (recorded == null || conv == null) {
            recorded?.file?.delete()
            if (recorded == null) {
                _aiOutputBanner.value = "Voice note was empty or too long."
            }
            return
        }
        val msgId = "m_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        if (recorded.waveform.isNotEmpty()) {
            voiceManager.cacheWaveform(msgId, recorded.waveform)
        }
        viewModelScope.launch {
            _uploadProgress.value = 0.35f
            try {
                val uploadResult = withContext(Dispatchers.IO) {
                    chatRepo.uploadVoiceNoteToStorage(conv.id, msgId, recorded.file)
                }
                val fileSize = recorded.file.length()
                if (uploadResult.isSuccess) {
                    val downloadUrl = uploadResult.getOrNull().orEmpty()
                    _uploadProgress.value = 0.85f
                    chatRepo.sendMessage(
                        conv = conv,
                        senderName = senderName,
                        type = "voice",
                        plaintext = "Voice note (${recorded.durationSec}s)",
                        mediaName = "voice_note.m4a",
                        mediaMimeType = "audio/mp4",
                        mediaSizeBytes = fileSize,
                        mediaDurationSec = recorded.durationSec.toLong(),
                        mediaUrl = downloadUrl,
                        msgIdOverride = msgId
                    ).onFailure { err ->
                        _aiOutputBanner.value = err.localizedMessage ?: "Failed to send voice note."
                    }
                } else {
                    val storageError = uploadResult.exceptionOrNull()
                    if (fileSize <= 400_000L) {
                        val b64 = withContext(Dispatchers.IO) {
                            runCatching {
                                Base64.encodeToString(recorded.file.readBytes(), Base64.NO_WRAP)
                            }.getOrNull()
                        }
                        if (!b64.isNullOrBlank()) {
                            _uploadProgress.value = 0.85f
                            chatRepo.sendMessage(
                                conv = conv,
                                senderName = senderName,
                                type = "voice",
                                plaintext = "Voice note (${recorded.durationSec}s)",
                                mediaName = "voice_note.m4a",
                                mediaMimeType = "audio/mp4",
                                mediaSizeBytes = fileSize,
                                mediaDurationSec = recorded.durationSec.toLong(),
                                mediaInlineBase64 = b64,
                                msgIdOverride = msgId
                            )
                            _aiOutputBanner.value =
                                "Firebase Storage unavailable (enable Storage in Firebase Console) — sent local voice fallback."
                        } else {
                            _aiOutputBanner.value =
                                storageError?.localizedMessage ?: "Firebase Storage upload failed."
                        }
                    } else {
                        _aiOutputBanner.value = storageError?.localizedMessage
                            ?: "Firebase Storage upload failed (enable Storage in Firebase Console)."
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    recorded.file.delete()
                }
                _uploadProgress.value = null
            }
        }
    }

    fun ensureVoiceWaveform(msg: ChatMessage) {
        if (msg.mediaUrl.isNullOrBlank() && msg.mediaInlineBase64.isNullOrBlank()) return
        viewModelScope.launch {
            voiceManager.ensureWaveformLoaded(msg.id, msg.mediaUrl, msg.mediaInlineBase64)
        }
    }

    fun seekVoicePlayback(msg: ChatMessage, fraction: Float) {
        if (_playingMsgId.value == msg.id) {
            voiceManager.seekTo(msg.id, fraction)
        }
    }

    fun toggleVoicePlayback(msg: ChatMessage) {
        if (msg.mediaUrl.isNullOrBlank() && msg.mediaInlineBase64.isNullOrBlank()) return
        if (_playingMsgId.value == msg.id) {
            voiceManager.stopPlayback()
            _playingMsgId.value = null
        } else {
            _playingMsgId.value = msg.id
            voiceManager.playAudio(msg.id, msg.mediaUrl, msg.mediaInlineBase64, _playbackSpeed.value) {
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

    fun markMessagesRead(messages: List<ChatMessage>, myReadReceiptsEnabled: Boolean = true) {
        val convType = conversation.value?.type
        val sendReadReceipt = (convType != "direct") || myReadReceiptsEnabled
        viewModelScope.launch {
            messages.filter { msg ->
                msg.senderUid != currentUserId &&
                    !msg.deleted &&
                    (currentUserId !in msg.deliveredToUids ||
                        !msg.deliveredAtMillis.containsKey(currentUserId) ||
                        (sendReadReceipt && (currentUserId !in msg.readByUids || !msg.readAtMillis.containsKey(currentUserId))))
            }.forEach { chatRepo.markRead(convId, it, sendReadReceipt = sendReadReceipt) }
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
            val resolvedMedia = msg.mediaInlineBase64
                ?: _chunkMediaCache.value[msg.id]
                ?: if (msg.hasChunkedMedia) chatRepo.loadChunkedMedia(convId, msg.id) else null
            val inlineB64 = if (resolvedMedia != null && resolvedMedia.length <= 500_000) resolvedMedia else null
            val chunkedMedia = if (resolvedMedia != null && resolvedMedia.length > 500_000) resolvedMedia.chunked(450_000) else emptyList()
            val originalTs = when {
                msg.forwardedOriginalTimestampMillis > 0L -> msg.forwardedOriginalTimestampMillis
                msg.createdAt != null -> msg.createdAt.toDate().time
                else -> System.currentTimeMillis()
            }
            val originalSender = msg.forwardedFrom?.takeIf { it.isNotBlank() } ?: msg.senderName
            val plain = if (msg.type == "text") decryptMessageText(msg) else msg.text

            chatRepo.sendMessage(
                conv = targetConv,
                senderName = senderName,
                type = msg.type,
                plaintext = plain,
                peerPublicKey = if (targetConv.id == convId) peerProfile.value?.publicKey else null,
                forwardedFrom = originalSender,
                forwardedOriginalTimestampMillis = originalTs,
                mediaName = msg.mediaName,
                mediaMimeType = msg.mediaMimeType,
                mediaSizeBytes = msg.mediaSizeBytes,
                mediaDurationSec = msg.mediaDurationSec,
                mediaInlineBase64 = inlineB64,
                mediaUrl = msg.mediaUrl,
                mediaChunks = chunkedMedia,
                pollQuestion = msg.pollQuestion,
                pollOptions = msg.pollOptions,
                pollQuiz = msg.pollQuiz,
                pollCorrectIndex = msg.pollCorrectIndex
            ).onSuccess { _aiOutputBanner.value = "Forwarded to ${targetConv.title}" }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Forward failed" }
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
        if (msg.mediaUrl.isNullOrBlank() && msg.mediaInlineBase64.isNullOrBlank()) return
        viewModelScope.launch {
            _aiOutputBanner.value = "Transcribing voice note with Gemini..."
            val b64 = msg.mediaInlineBase64 ?: run {
                val bytes = voiceManager.resolveAudioBytes(msg.id, msg.mediaUrl, null)
                if (bytes != null) Base64.encodeToString(bytes, Base64.NO_WRAP) else null
            }
            if (b64.isNullOrBlank()) {
                _aiOutputBanner.value = "Unable to download voice audio for transcription."
                return@launch
            }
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

    fun maybeAutoRefreshSmartReplies(messages: List<ChatMessage>) {
        val latestMsg = messages.lastOrNull { !it.deleted } ?: return
        if (latestMsg.senderUid == currentUserId) {
            // User already replied to the latest message; clear stale auto-suggestions
            if (lastAutoAnalyzedMsgId != null && _smartRepliesState.value is SmartRepliesUiState.Success) {
                _smartRepliesState.value = SmartRepliesUiState.Idle
            }
            return
        }
        if (latestMsg.encrypted && peerProfile.value?.publicKey.isNullOrBlank()) {
            // Wait until peer public key loads so we analyze the decrypted text
            return
        }
        if (latestMsg.id == lastAutoAnalyzedMsgId) return
        lastAutoAnalyzedMsgId = latestMsg.id
        refreshSmartReplies(messages, isManual = false)
    }

    fun refreshSmartReplies(messages: List<ChatMessage>, isManual: Boolean = true) {
        val lastReceived = messages.lastOrNull { it.senderUid != currentUserId && !it.deleted }
        if (lastReceived == null) {
            if (isManual) {
                _smartRepliesState.value = SmartRepliesUiState.Error("No received message to suggest replies for yet.")
            }
            return
        }
        lastAutoAnalyzedMsgId = lastReceived.id

        val lastSummary = describeMessageForAi(lastReceived)
        if (lastSummary.isBlank()) return

        val recentContext = messages
            .filter { !it.deleted }
            .takeLast(6)
            .dropLastWhile { it.id == lastReceived.id }
            .joinToString("\n") { "${it.senderName}: ${describeMessageForAi(it)}" }

        smartReplyJob?.cancel()
        smartReplyJob = viewModelScope.launch {
            _smartRepliesState.value = SmartRepliesUiState.Loading
            aiRepo.generateSmartReplies(
                lastReceivedMessage = lastSummary,
                lastSenderName = lastReceived.senderName,
                recentContext = recentContext
            ).onSuccess { replies ->
                _smartRepliesState.value = SmartRepliesUiState.Success(replies.take(3))
            }.onFailure { err ->
                _smartRepliesState.value = SmartRepliesUiState.Error(
                    err.localizedMessage ?: "Unable to generate smart replies."
                )
            }
        }
    }

    fun sendSmartReply(replyText: String, senderName: String, silent: Boolean = false) {
        val conv = conversation.value ?: return
        val clean = replyText.trim()
        if (clean.isBlank()) return
        val reply = _replyingTo.value
        _replyingTo.value = null
        _smartRepliesState.value = SmartRepliesUiState.Idle
        typingIdleJob?.cancel()
        currentlyTyping = false
        viewModelScope.launch {
            chatRepo.setTyping(convId, false)
            chatRepo.sendMessage(
                conv = conv,
                senderName = senderName,
                type = "text",
                plaintext = clean,
                peerPublicKey = peerProfile.value?.publicKey,
                replyToId = reply?.id,
                replyToPreview = reply?.let { "${it.senderName}: ${decryptMessageText(it).take(60)}" },
                silent = silent
            )
        }
    }

    fun dismissSmartRepliesError() {
        if (_smartRepliesState.value is SmartRepliesUiState.Error) {
            _smartRepliesState.value = SmartRepliesUiState.Idle
        }
    }

    private fun describeMessageForAi(msg: ChatMessage): String {
        val transcript = _translations.value[msg.id]
        return when (msg.type) {
            "voice" -> transcript ?: "Sent a ${msg.mediaDurationSec}s voice message"
            "image" -> if (msg.viewOnce) "Sent a view-once photo" else "Sent a photo (${msg.mediaName ?: "image"})"
            "file" -> "Sent a file: ${msg.mediaName ?: "document"}"
            "poll", "quiz" -> "Created a ${msg.type}: ${msg.pollQuestion ?: msg.text}"
            "location" -> "Shared current location"
            "contact" -> "Shared contact: ${msg.text}"
            else -> decryptMessageText(msg)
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

    fun updateGroupPhoto(uri: Uri) {
        viewModelScope.launch {
            val b64 = withContext(Dispatchers.IO) { MediaCompression.compressAvatarUri(appContext, uri) }
            if (b64.isNullOrBlank()) {
                _aiOutputBanner.value = "Could not process selected photo"
                return@launch
            }
            chatRepo.updateGroupPhoto(convId, b64)
                .onSuccess { _aiOutputBanner.value = "Group profile photo updated" }
                .onFailure { _aiOutputBanner.value = it.localizedMessage ?: "Failed to update group photo" }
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
        typingIdleJob?.cancel()
        if (currentlyTyping) {
            currentlyTyping = false
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                chatRepo.setTyping(convId, false)
            }
        }
        voiceManager.stopPlayback()
        voiceManager.stopRecordingAndDiscard()
    }
}
