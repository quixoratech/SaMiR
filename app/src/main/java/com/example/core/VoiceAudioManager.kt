package com.example.core

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.os.Build
import android.util.Base64
import java.io.File

class VoiceAudioManager(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L

    private var player: MediaPlayer? = null
    private var activePlayingId: String? = null

    fun startRecording(): Boolean {
        return try {
            stopRecordingAndDiscard()
            val outFile = File(context.cacheDir, "voice_${System.currentTimeMillis()}.m4a")
            val r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(48_000)
            r.setAudioSamplingRate(24_000)
            r.setOutputFile(outFile.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            currentFile = outFile
            startTimeMs = System.currentTimeMillis()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stopRecordingAndEncode(): Pair<String, Int>? {
        return try {
            recorder?.apply {
                stop()
                release()
            }
            recorder = null
            val file = currentFile ?: return null
            val durationSec = (((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()).coerceAtLeast(1)
            val bytes = file.readBytes()
            file.delete()
            currentFile = null
            if (bytes.isEmpty() || bytes.size > 400_000) return null
            Base64.encodeToString(bytes, Base64.NO_WRAP) to durationSec
        } catch (_: Exception) {
            stopRecordingAndDiscard()
            null
        }
    }

    fun stopRecordingAndDiscard() {
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        currentFile?.delete()
        currentFile = null
    }

    fun playBase64Audio(
        messageId: String,
        base64Audio: String,
        speed: Float = 1.0f,
        onComplete: () -> Unit
    ) {
        try {
            stopPlayback()
            val bytes = Base64.decode(base64Audio, Base64.NO_WRAP)
            val tempFile = File(context.cacheDir, "play_${messageId}.m4a")
            tempFile.writeBytes(bytes)
            val mp = MediaPlayer().apply {
                setDataSource(tempFile.absolutePath)
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    playbackParams = PlaybackParams().setSpeed(speed)
                }
                setOnCompletionListener {
                    tempFile.delete()
                    activePlayingId = null
                    onComplete()
                }
                start()
            }
            player = mp
            activePlayingId = messageId
        } catch (_: Exception) {
            onComplete()
        }
    }

    fun updateSpeed(speed: Float) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                player?.let { mp ->
                    if (mp.isPlaying) {
                        mp.playbackParams = PlaybackParams().setSpeed(speed)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    fun stopPlayback() {
        try {
            player?.stop()
            player?.release()
        } catch (_: Exception) {
        }
        player = null
        activePlayingId = null
    }

    fun currentPlayingId(): String? = activePlayingId
}
