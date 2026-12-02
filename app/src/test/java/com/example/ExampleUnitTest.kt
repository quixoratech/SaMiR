package com.example

import com.example.ui.screens.formatAudioClock
import com.example.ui.screens.formatCallDuration
import com.example.ui.screens.formatForwardOriginTimestamp
import com.example.ui.screens.formatLastSeen
import com.example.ui.screens.formatMessageInfoTimestamp
import com.example.ui.screens.formatTypingSummary
import com.example.viewmodel.ActiveCallUiState
import com.example.viewmodel.SmartRepliesUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun formatCallDuration_formatsMinutesAndHours() {
    assertEquals("00:00", formatCallDuration(0L))
    assertEquals("00:45", formatCallDuration(45L))
    assertEquals("02:05", formatCallDuration(125L))
    assertEquals("01:01:01", formatCallDuration(3661L))
  }

  @Test
  fun activeCallUiState_defaultsAndToggles() {
    val state = ActiveCallUiState(
      callId = "call_1",
      peerName = "Alice",
      callType = "video",
      status = "active",
      durationSec = 12L
    )
    assertFalse(state.micMuted)
    assertTrue(state.cameraOn)
    val toggled = state.copy(micMuted = true, cameraOn = false)
    assertTrue(toggled.micMuted)
    assertFalse(toggled.cameraOn)
  }

  @Test
  fun formatAudioClock_formatsVoiceDurations() {
    assertEquals("0:00", formatAudioClock(-1))
    assertEquals("0:05", formatAudioClock(5))
    assertEquals("1:05", formatAudioClock(65))
    assertEquals("10:00", formatAudioClock(600))
  }

  @Test
  fun smartRepliesUiState_holdsUpToThreeReplies() {
    val success = SmartRepliesUiState.Success(listOf("Sounds good!", "On my way", "Let's check"))
    assertEquals(3, success.replies.size)
    val err = SmartRepliesUiState.Error("Timed out")
    assertEquals("Timed out", err.message)
  }

  @Test
  fun formatTypingSummary_formatsSingleTwoAndGroupParticipants() {
    assertEquals("", formatTypingSummary(emptyList()))
    assertEquals("Alice is typing...", formatTypingSummary(listOf("Alice")))
    assertEquals("Alice and Bob are typing...", formatTypingSummary(listOf("Alice", "Bob")))
    assertEquals("Alice, Bob + 2 more typing...", formatTypingSummary(listOf("Alice", "Bob", "Charlie", "Dana")))
  }

  @Test
  fun formatLastSeen_respectsPrivacyAndOnlineStatus() {
    val now = 1_700_000_000_000L
    assertEquals("Online • E2EE", formatLastSeen(online = true, lastSeenAtMillis = now, nowMillis = now))
    assertEquals("Gmail E2EE", formatLastSeen(online = true, lastSeenAtMillis = now, onlinePrivacy = "nobody", lastSeenPrivacy = "nobody", nowMillis = now))
    assertEquals("Gmail E2EE", formatLastSeen(online = false, lastSeenAtMillis = 0L, nowMillis = now))
    assertTrue(formatLastSeen(online = false, lastSeenAtMillis = now - 60_000L, nowMillis = now).startsWith("Last seen today at "))
    assertTrue(formatLastSeen(online = false, lastSeenAtMillis = now - 86_400_000L, nowMillis = now).startsWith("Last seen yesterday at "))
  }

  @Test
  fun formatForwardAndMessageInfoTimestamps_handleMissingAndValidMillis() {
    val now = 1_700_000_000_000L
    assertEquals("", formatForwardOriginTimestamp(0L))
    assertTrue(formatForwardOriginTimestamp(now).isNotBlank())
    assertEquals("Pending", formatMessageInfoTimestamp(0L, nowMillis = now))
    assertTrue(formatMessageInfoTimestamp(now - 30_000L, nowMillis = now).startsWith("Today at "))
  }

  @Test
  fun voiceMessage_storesFirebaseStorageMediaUrl() {
    val msg = com.example.data.model.ChatMessage(
      id = "m_voice_1",
      convId = "conv_1",
      senderUid = "uid_1",
      senderName = "Alice",
      type = "voice",
      text = "Voice note (5s)",
      mediaName = "voice_note.m4a",
      mediaMimeType = "audio/mp4",
      mediaSizeBytes = 32_000L,
      mediaDurationSec = 5L,
      mediaUrl = "https://firebasestorage.googleapis.com/v0/b/demo/o/voice_notes%2Fconv_1%2Fuid_1_m_voice_1.m4a?alt=media"
    )
    assertEquals("voice", msg.type)
    assertEquals(5L, msg.mediaDurationSec)
    assertTrue(!msg.mediaUrl.isNullOrBlank())
    assertEquals(null, msg.mediaInlineBase64)
  }
}
