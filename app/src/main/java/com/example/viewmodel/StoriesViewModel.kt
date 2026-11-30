package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.MediaCompression
import com.example.data.model.StatusStory
import com.example.data.repository.StatusRepository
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

class StoriesViewModel(
    private val statusRepo: StatusRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    val statusesState: StateFlow<UiState<List<StatusStory>>> = statusRepo.observeStatuses(currentUserId)
        .map<List<StatusStory>, UiState<List<StatusStory>>> { UiState.Success(it) }
        .catch { e ->
            val fs = generateSequence(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fs == null && e is CancellationException) throw e
            emit(UiState.Error((fs ?: e).message ?: "Unable to load stories"))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun clearMessage() {
        _message.value = null
    }

    fun publishTextStatus(
        authorName: String,
        avatarColor: Long,
        text: String,
        caption: String,
        bgHex: String,
        privacyMode: String,
        audienceUids: List<String>
    ) {
        if (text.isBlank()) return
        viewModelScope.launch {
            statusRepo.publishStatus(
                authorName = authorName,
                avatarColor = avatarColor,
                type = "text",
                textContent = text,
                caption = caption.ifBlank { null },
                bgColorHex = bgHex,
                mediaBase64 = null,
                mimeType = null,
                privacyMode = privacyMode,
                audienceUids = audienceUids
            ).onSuccess { _message.value = "Story published for 24h" }
                .onFailure { _message.value = it.localizedMessage ?: "Failed to post story" }
        }
    }

    fun publishImageStatus(
        authorName: String,
        avatarColor: Long,
        uri: Uri,
        caption: String,
        privacyMode: String,
        audienceUids: List<String>
    ) {
        viewModelScope.launch {
            val payload = withContext(Dispatchers.IO) { MediaCompression.compressImageUri(appContext, uri) }
            if (payload == null || payload.base64.isBlank()) {
                _message.value = "Could not compress story photo"
                return@launch
            }
            statusRepo.publishStatus(
                authorName = authorName,
                avatarColor = avatarColor,
                type = "image",
                textContent = null,
                caption = caption.ifBlank { null },
                bgColorHex = "#090C10",
                mediaBase64 = payload.base64,
                mimeType = payload.mimeType,
                privacyMode = privacyMode,
                audienceUids = audienceUids
            ).onSuccess { _message.value = "Photo story published!" }
                .onFailure { _message.value = it.localizedMessage ?: "Failed to post photo story" }
        }
    }

    fun markViewed(status: StatusStory) {
        viewModelScope.launch { statusRepo.markViewed(status) }
    }

    fun react(status: StatusStory, emoji: String) {
        viewModelScope.launch { statusRepo.reactToStatus(status, emoji) }
    }

    fun archiveStatus(statusId: String, archive: Boolean) {
        viewModelScope.launch { statusRepo.archiveStatus(statusId, archive) }
    }
}
