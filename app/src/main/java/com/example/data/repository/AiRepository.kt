package com.example.data.repository

import android.util.Base64
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import kotlin.coroutines.cancellation.CancellationException

private const val TAG = "AiRepository"

class AiRepository {
    private val defaultModel by lazy {
        Firebase.ai.generativeModel("gemini-3.8-flash")
    }

    private val smartReplyModel by lazy {
        val schema = Schema.obj(
            properties = mapOf(
                "replies" to Schema.array(
                    items = Schema.string(),
                    description = "Three concise, natural smart reply suggestions"
                )
            )
        )
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = schema
            }
        )
    }

    fun streamAssistantReply(prompt: String, historyText: String = ""): Flow<String> = flow {
        val fullPrompt = if (historyText.isNotBlank()) {
            "You are SaMiR AI, a helpful assistant inside a private Gmail-connected messenger.\nConversation context:\n$historyText\n\nUser: $prompt"
        } else {
            "You are SaMiR AI, a helpful assistant inside a private Gmail-connected messenger.\n\nUser: $prompt"
        }
        val acc = StringBuilder()
        withTimeout(60_000L) {
            defaultModel.generateContentStream(fullPrompt).collect { chunk ->
                acc.append(chunk.text.orEmpty())
                emit(acc.toString())
            }
        }
    }.catch { error ->
        if (error is CancellationException) throw error
        Log.e(TAG, "AI stream failed", error)
        throw error
    }

    suspend fun translateText(text: String, targetLanguage: String = "English"): Result<String> {
        return runUnary("Translate the following message accurately into $targetLanguage. Return only the translation:\n\n$text")
    }

    suspend fun summarizeMessages(messagesText: String): Result<String> {
        return runUnary("Summarize these recent chat messages into 3 concise bullet points:\n\n$messagesText")
    }

    suspend fun polishDraft(draft: String): Result<String> {
        return runUnary("Improve clarity and tone of this message draft while keeping it concise. Return only the improved message:\n\n$draft")
    }

    suspend fun transcribeVoiceNote(base64Audio: String, mimeType: String = "audio/mp4"): Result<String> {
        return try {
            val audioBytes = Base64.decode(base64Audio, Base64.NO_WRAP)
            val response = withTimeout(60_000L) {
                defaultModel.generateContent(
                    content {
                        inlineData(audioBytes, mimeType)
                        text("Transcribe this voice message accurately. Return only the spoken text.")
                    }
                )
            }
            val text = response.text?.trim()
            if (!text.isNullOrBlank()) Result.success(text)
            else Result.failure(IllegalStateException("Empty transcription response."))
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("Voice transcription timed out."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Voice transcription failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateSmartReplies(recentContext: String): Result<List<String>> {
        return try {
            val response = withTimeout(45_000L) {
                smartReplyModel.generateContent(
                    "Generate 3 short, natural replies (max 6 words each) for the last message in this chat:\n$recentContext"
                )
            }
            val json = JSONObject(response.text ?: "{}")
            val arr = json.optJSONArray("replies")
            val list = if (arr != null) {
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
            } else emptyList()
            Result.success(list)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Smart replies failed", e)
            Result.failure(e)
        }
    }

    private suspend fun runUnary(prompt: String): Result<String> {
        return try {
            val response = withTimeout(60_000L) {
                defaultModel.generateContent(prompt)
            }
            val text = response.text?.trim()
            if (!text.isNullOrBlank()) Result.success(text)
            else Result.failure(IllegalStateException("Model returned an empty response."))
        } catch (e: TimeoutCancellationException) {
            Result.failure(Exception("AI request timed out after 60 seconds."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI unary call failed", e)
            Result.failure(e)
        }
    }
}
