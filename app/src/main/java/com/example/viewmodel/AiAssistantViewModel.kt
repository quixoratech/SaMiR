package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AiRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

data class AiChatBubble(
    val id: String,
    val fromUser: Boolean,
    val text: String,
    val streaming: Boolean = false
)

class AiAssistantViewModel(
    private val aiRepo: AiRepository = AiRepository()
) : ViewModel() {

    private val _messages = MutableStateFlow(
        listOf(
            AiChatBubble(
                id = "welcome",
                fromUser = false,
                text = "Hi! I'm SaMiR AI (powered by Gemini). Ask me to draft messages, translate, brainstorm, or summarize anything."
            )
        )
    )
    val messages: StateFlow<List<AiChatBubble>> = _messages.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    fun sendPrompt(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank() || _isGenerating.value) return

        val userMsg = AiChatBubble(id = "u_${System.currentTimeMillis()}", fromUser = true, text = clean)
        val aiMsgId = "a_${System.currentTimeMillis() + 1}"
        val historyContext = _messages.value.takeLast(6).joinToString("\n") {
            if (it.fromUser) "User: ${it.text}" else "Assistant: ${it.text}"
        }

        _messages.value = _messages.value + userMsg + AiChatBubble(
            id = aiMsgId,
            fromUser = false,
            text = "Thinking...",
            streaming = true
        )
        _isGenerating.value = true
        _errorBanner.value = null

        viewModelScope.launch {
            try {
                aiRepo.streamAssistantReply(clean, historyContext).collect { partial ->
                    _messages.value = _messages.value.map {
                        if (it.id == aiMsgId) it.copy(text = partial, streaming = true) else it
                    }
                }
                _messages.value = _messages.value.map {
                    if (it.id == aiMsgId) it.copy(streaming = false) else it
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "AI request failed"
                _errorBanner.value = err
                _messages.value = _messages.value.map {
                    if (it.id == aiMsgId) it.copy(text = "Error: $err", streaming = false) else it
                }
            } finally {
                _isGenerating.value = false
            }
        }
    }
}
