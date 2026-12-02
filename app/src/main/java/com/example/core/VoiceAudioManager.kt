package com.example.core

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.media.audiofx.Visualizer
import android.os.Build
import android.util.Base64
import androidx.core.net.toUri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RecordedVoiceFile(
    val file: File,
    val durationSec: Int,
    val waveform: List<Float>
)

class VoiceAudioManager(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private var recorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var startTimeMs: Long = 0L
    private var recordingPollJob: Job? = null
    private val rawRecordedSamples = mutableListOf<Float>()
    private var lastCapturedWaveform: List<Float> = emptyList()

    private var player: MediaPlayer? = null
    private var activePlayingId: String? = null
    private var pendingPlaybackId: String? = null
    private var activeTempPlayFile: File? = null
    private var playbackPollJob: Job? = null
    private var visualizer: Visualizer? = null
    private var lastVisualizerLevel: Float = 0f

    private val _recordingAmplitudes = MutableStateFlow<List<Float>>(emptyList())
    val recordingAmplitudes: StateFlow<List<Float>> = _recordingAmplitudes.asStateFlow()

    private val _recordingElapsedSec = MutableStateFlow(0)
    val recordingElapsedSec: StateFlow<Int> = _recordingElapsedSec.asStateFlow()

    private val _playingMessageId = MutableStateFlow<String?>(null)
    val playingMessageId: StateFlow<String?> = _playingMessageId.asStateFlow()

    private val _playbackProgress = MutableStateFlow(0f)
    val playbackProgress: StateFlow<Float> = _playbackProgress.asStateFlow()

    private val _playbackPositionSec = MutableStateFlow(0)
    val playbackPositionSec: StateFlow<Int> = _playbackPositionSec.asStateFlow()

    private val _playbackDurationSec = MutableStateFlow(0)
    val playbackDurationSec: StateFlow<Int> = _playbackDurationSec.asStateFlow()

    private val _livePlaybackAmplitude = MutableStateFlow(0f)
    val livePlaybackAmplitude: StateFlow<Float> = _livePlaybackAmplitude.asStateFlow()

    private val _waveformCache = MutableStateFlow<Map<String, List<Float>>>(emptyMap())
    val waveformCache: StateFlow<Map<String, List<Float>>> = _waveformCache.asStateFlow()

    fun startRecording(): Boolean {
        return try {
            stopPlayback()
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
            rawRecordedSamples.clear()
            lastCapturedWaveform = emptyList()
            _recordingAmplitudes.value = emptyList()
            _recordingElapsedSec.value = 0

            recordingPollJob = scope.launch {
                while (isActive) {
                    val activeRecorder = recorder ?: break
                    val rawAmp = runCatching { activeRecorder.maxAmplitude }.getOrDefault(0)
                    // Perceptual sqrt curve so normal voice levels span clearly across [0.10..1.0]
                    val normalized = (sqrt((rawAmp.coerceIn(0, 32767) / 32767f)) * 1.15f)
                        .coerceIn(0.10f, 1.0f)
                    synchronized(rawRecordedSamples) {
                        rawRecordedSamples.add(normalized)
                        _recordingAmplitudes.value = rawRecordedSamples.takeLast(RECORDING_WINDOW_BARS)
                    }
                    _recordingElapsedSec.value =
                        ((System.currentTimeMillis() - startTimeMs) / 1000L).toInt().coerceAtLeast(0)
                    delay(60L)
                }
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun stopRecordingToFile(): RecordedVoiceFile? {
        return try {
            recordingPollJob?.cancel()
            recordingPollJob = null
            recorder?.apply {
                stop()
                release()
            }
            recorder = null
            val captured = synchronized(rawRecordedSamples) { rawRecordedSamples.toList() }
            lastCapturedWaveform = downsampleBars(captured, WAVEFORM_BAR_COUNT)
            rawRecordedSamples.clear()
            _recordingAmplitudes.value = emptyList()
            _recordingElapsedSec.value = 0

            val file = currentFile ?: return null
            currentFile = null
            val durationSec = (((System.currentTimeMillis() - startTimeMs) / 1000L).toInt()).coerceAtLeast(1)
            val size = file.length()
            if (!file.exists() || size <= 0L || size > MAX_STORAGE_VOICE_BYTES) {
                file.delete()
                return null
            }
            RecordedVoiceFile(
                file = file,
                durationSec = durationSec,
                waveform = lastCapturedWaveform
            )
        } catch (_: Exception) {
            stopRecordingAndDiscard()
            null
        }
    }

    fun stopRecordingAndEncode(): Pair<String, Int>? {
        val rec = stopRecordingToFile() ?: return null
        return try {
            val bytes = rec.file.readBytes()
            if (bytes.isEmpty() || bytes.size > 400_000) null
            else Base64.encodeToString(bytes, Base64.NO_WRAP) to rec.durationSec
        } catch (_: Exception) {
            null
        } finally {
            rec.file.delete()
        }
    }

    fun lastRecordedWaveform(): List<Float> = lastCapturedWaveform

    fun cacheWaveform(messageId: String, waveform: List<Float>) {
        if (waveform.isEmpty()) return
        _waveformCache.value = _waveformCache.value + (messageId to downsampleBars(waveform, WAVEFORM_BAR_COUNT))
    }

    fun stopRecordingAndDiscard() {
        recordingPollJob?.cancel()
        recordingPollJob = null
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
        synchronized(rawRecordedSamples) {
            rawRecordedSamples.clear()
        }
        _recordingAmplitudes.value = emptyList()
        _recordingElapsedSec.value = 0
        currentFile?.delete()
        currentFile = null
    }

    private fun cacheFileFor(messageId: String): File {
        val safeId = messageId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
        return File(context.cacheDir, "voice_cache_${safeId}.m4a")
    }

    private fun downloadUrlToFile(urlString: String, targetFile: File): Boolean {
        return runCatching {
            val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = true
            }
            try {
                if (conn.responseCode in 200..299) {
                    val tmp = File(targetFile.parentFile, "${targetFile.name}.part")
                    conn.inputStream.use { input ->
                        tmp.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (tmp.length() > 0L) {
                        tmp.renameTo(targetFile)
                        true
                    } else {
                        tmp.delete()
                        false
                    }
                } else {
                    false
                }
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    suspend fun resolveAudioBytes(messageId: String, mediaUrl: String?, base64Audio: String?): ByteArray? =
        withContext(Dispatchers.IO) {
            if (!base64Audio.isNullOrBlank()) {
                return@withContext runCatching { Base64.decode(base64Audio, Base64.NO_WRAP) }.getOrNull()
            }
            val cacheFile = cacheFileFor(messageId)
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return@withContext runCatching { cacheFile.readBytes() }.getOrNull()
            }
            if (!mediaUrl.isNullOrBlank() && downloadUrlToFile(mediaUrl, cacheFile)) {
                return@withContext runCatching { cacheFile.readBytes() }.getOrNull()
            }
            null
        }

    suspend fun ensureWaveformLoaded(messageId: String, base64Audio: String) {
        ensureWaveformLoaded(messageId = messageId, mediaUrl = null, base64Audio = base64Audio)
    }

    suspend fun ensureWaveformLoaded(messageId: String, mediaUrl: String?, base64Audio: String?) {
        if (_waveformCache.value.containsKey(messageId)) return
        if (mediaUrl.isNullOrBlank() && base64Audio.isNullOrBlank()) return
        val bars = withContext(Dispatchers.IO) {
            val cacheFile = cacheFileFor(messageId)
            if (!cacheFile.exists() || cacheFile.length() == 0L) {
                if (!base64Audio.isNullOrBlank()) {
                    val decoded = runCatching { Base64.decode(base64Audio, Base64.NO_WRAP) }.getOrNull()
                    if (decoded != null && decoded.isNotEmpty()) {
                        runCatching { cacheFile.writeBytes(decoded) }
                    }
                } else if (!mediaUrl.isNullOrBlank()) {
                    downloadUrlToFile(mediaUrl, cacheFile)
                }
            }
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                extractWaveformBarsFromFile(cacheFile)
            } else {
                defaultPlaceholderBars()
            }
        }
        _waveformCache.value = _waveformCache.value + (messageId to bars)
    }

    fun playBase64Audio(
        messageId: String,
        base64Audio: String,
        speed: Float = 1.0f,
        onComplete: () -> Unit
    ) {
        playAudio(
            messageId = messageId,
            mediaUrl = null,
            base64Audio = base64Audio,
            speed = speed,
            onComplete = onComplete
        )
    }

    fun playAudio(
        messageId: String,
        mediaUrl: String?,
        base64Audio: String?,
        speed: Float = 1.0f,
        onComplete: () -> Unit
    ) {
        stopPlayback()
        pendingPlaybackId = messageId
        _playingMessageId.value = messageId

        scope.launch(Dispatchers.IO) {
            try {
                val cacheFile = cacheFileFor(messageId)
                if (!cacheFile.exists() || cacheFile.length() == 0L) {
                    if (!base64Audio.isNullOrBlank()) {
                        val bytes = Base64.decode(base64Audio, Base64.NO_WRAP)
                        cacheFile.writeBytes(bytes)
                    } else if (!mediaUrl.isNullOrBlank()) {
                        downloadUrlToFile(mediaUrl, cacheFile)
                    }
                }

                if (pendingPlaybackId != messageId) return@launch

                if (!_waveformCache.value.containsKey(messageId)) {
                    ensureWaveformLoaded(messageId, mediaUrl, base64Audio)
                }

                withContext(Dispatchers.Main) {
                    if (pendingPlaybackId != messageId) return@withContext
                    try {
                        val mp = MediaPlayer().apply {
                            if (cacheFile.exists() && cacheFile.length() > 0L) {
                                setDataSource(cacheFile.absolutePath)
                            } else if (!mediaUrl.isNullOrBlank()) {
                                setDataSource(context, mediaUrl.toUri())
                            } else {
                                throw IllegalStateException("No voice audio source")
                            }
                            prepare()
                            playbackParams = PlaybackParams().setSpeed(speed)
                            setOnCompletionListener {
                                val finishedId = activePlayingId
                                cleanupPlaybackResources()
                                if (finishedId != null) {
                                    _playbackProgress.value = 0f
                                    _playbackPositionSec.value = 0
                                    _livePlaybackAmplitude.value = 0f
                                }
                                onComplete()
                            }
                            start()
                        }
                        player = mp
                        activePlayingId = messageId
                        _playingMessageId.value = messageId
                        _playbackProgress.value = 0f
                        _playbackPositionSec.value = 0
                        _playbackDurationSec.value = (mp.duration / 1000).coerceAtLeast(1)
                        attachVisualizerSafely(mp)
                        startPlaybackMonitor(messageId, mp)
                    } catch (_: Exception) {
                        cleanupPlaybackResources()
                        onComplete()
                    }
                }
            } catch (_: Exception) {
                withContext(Dispatchers.Main) {
                    cleanupPlaybackResources()
                    onComplete()
                }
            }
        }
    }

    fun seekTo(messageId: String, fraction: Float) {
        val mp = player ?: return
        if (activePlayingId != messageId) return
        runCatching {
            val dur = mp.duration.coerceAtLeast(1)
            val targetMs = (dur * fraction.coerceIn(0f, 1f)).roundToInt().coerceIn(0, dur)
            mp.seekTo(targetMs)
            _playbackProgress.value = (targetMs.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            _playbackPositionSec.value = (targetMs / 1000).coerceAtLeast(0)
        }
    }

    fun updateSpeed(speed: Float) {
        try {
            player?.let { mp ->
                if (mp.isPlaying) {
                    mp.playbackParams = PlaybackParams().setSpeed(speed)
                }
            }
        } catch (_: Exception) {
        }
    }

    fun stopPlayback() {
        cleanupPlaybackResources()
        _playbackProgress.value = 0f
        _playbackPositionSec.value = 0
        _playbackDurationSec.value = 0
        _livePlaybackAmplitude.value = 0f
    }

    fun currentPlayingId(): String? = activePlayingId

    private fun attachVisualizerSafely(mp: MediaPlayer) {
        lastVisualizerLevel = 0f
        runCatching {
            val sessionId = mp.audioSessionId
            if (sessionId != 0) {
                val range = Visualizer.getCaptureSizeRange()
                val captureSize = range[0].coerceAtLeast(128).coerceAtMost(range[1])
                val vis = Visualizer(sessionId).apply {
                    setCaptureSize(captureSize)
                    setDataCaptureListener(
                        object : Visualizer.OnDataCaptureListener {
                            override fun onWaveFormDataCapture(
                                visualizer: Visualizer?,
                                waveform: ByteArray?,
                                samplingRate: Int
                            ) {
                                if (waveform == null || waveform.isEmpty()) return
                                var sumSq = 0.0
                                for (b in waveform) {
                                    // Unsigned 8-bit PCM centered at 128
                                    val centered = ((b.toInt() and 0xFF) - 128) / 128.0
                                    sumSq += centered * centered
                                }
                                val rms = sqrt(sumSq / waveform.size).toFloat()
                                lastVisualizerLevel = (rms * 2.4f).coerceIn(0f, 1f)
                            }

                            override fun onFftDataCapture(
                                visualizer: Visualizer?,
                                fft: ByteArray?,
                                samplingRate: Int
                            ) = Unit
                        },
                        Visualizer.getMaxCaptureRate() / 2,
                        true,
                        false
                    )
                    enabled = true
                }
                visualizer = vis
            }
        }
    }

    private fun startPlaybackMonitor(messageId: String, mp: MediaPlayer) {
        playbackPollJob?.cancel()
        playbackPollJob = scope.launch {
            while (isActive && activePlayingId == messageId) {
                val pos = runCatching { mp.currentPosition }.getOrDefault(0)
                val dur = runCatching { mp.duration }.getOrDefault(1).coerceAtLeast(1)
                val isPlayingNow = runCatching { mp.isPlaying }.getOrDefault(false)
                val progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                _playbackProgress.value = progress
                _playbackPositionSec.value = (pos / 1000).coerceAtLeast(0)
                _playbackDurationSec.value = (dur / 1000).coerceAtLeast(1)

                val bars = _waveformCache.value[messageId]
                val envelopeAtPlayhead = if (!bars.isNullOrEmpty()) {
                    val idx = ((progress * (bars.size - 1)).roundToInt()).coerceIn(0, bars.lastIndex)
                    bars[idx]
                } else 0.4f

                val live = if (isPlayingNow) {
                    val vis = lastVisualizerLevel
                    if (vis > 0.02f) ((vis * 0.65f) + (envelopeAtPlayhead * 0.35f)).coerceIn(0.1f, 1f)
                    else envelopeAtPlayhead
                } else 0f
                _livePlaybackAmplitude.value = live
                delay(45L)
            }
        }
    }

    private fun cleanupPlaybackResources() {
        pendingPlaybackId = null
        playbackPollJob?.cancel()
        playbackPollJob = null
        runCatching {
            visualizer?.enabled = false
            visualizer?.release()
        }
        visualizer = null
        lastVisualizerLevel = 0f
        runCatching {
            if (player?.isPlaying == true) {
                player?.stop()
            }
            player?.release()
        }
        player = null
        activePlayingId = null
        _playingMessageId.value = null
        activeTempPlayFile?.delete()
        activeTempPlayFile = null
    }

    private fun extractWaveformBarsFromFile(audioFile: File): List<Float> {
        val bytes = runCatching { audioFile.readBytes() }.getOrNull()
            ?: return defaultPlaceholderBars()
        if (bytes.isEmpty()) return defaultPlaceholderBars()

        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        return try {
            extractor.setDataSource(audioFile.absolutePath)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) {
                return fallbackEnergyBars(bytes)
            }
            extractor.selectTrack(audioTrackIndex)
            val mime = trackFormat.getString(MediaFormat.KEY_MIME)!!
            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEOS = false
            var sawOutputEOS = false
            val frameEnergies = mutableListOf<Float>()

            while (!sawOutputEOS) {
                if (!sawInputEOS) {
                    val inIdx = codec.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        if (sampleSize < 0) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            sawInputEOS = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 5_000L)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val count = shortBuf.remaining()
                        if (count > 0) {
                            var sumSq = 0.0
                            var peak = 0
                            // Step by 4 for fast O(N/4) RMS extraction
                            var i = 0
                            var sampled = 0
                            while (i < count) {
                                val s = abs(shortBuf.get(i).toInt())
                                if (s > peak) peak = s
                                val norm = s / 32768.0
                                sumSq += norm * norm
                                sampled++
                                i += 4
                            }
                            if (sampled > 0) {
                                val rms = sqrt(sumSq / sampled).toFloat()
                                val combined = (rms * 0.7f + (peak / 32768f) * 0.3f)
                                frameEnergies.add(sqrt(combined.coerceIn(0f, 1f)))
                            }
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        sawOutputEOS = true
                    }
                } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && sawInputEOS) {
                    // Guard against codecs that stall on EOS
                    if (frameEnergies.isNotEmpty()) break
                }
            }

            if (frameEnergies.isEmpty()) fallbackEnergyBars(bytes)
            else normalizeAndDownsample(frameEnergies, WAVEFORM_BAR_COUNT)
        } catch (_: Exception) {
            fallbackEnergyBars(bytes)
        } finally {
            runCatching { codec?.stop(); codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun normalizeAndDownsample(samples: List<Float>, targetCount: Int): List<Float> {
        val downsampled = downsampleBars(samples, targetCount)
        val maxVal = downsampled.maxOrNull()?.coerceAtLeast(0.08f) ?: 1f
        return downsampled.map { v ->
            ((v / maxVal) * 0.85f + 0.15f).coerceIn(0.15f, 1.0f)
        }
    }

    private fun downsampleBars(samples: List<Float>, targetCount: Int): List<Float> {
        if (samples.isEmpty()) return defaultPlaceholderBars()
        if (samples.size <= targetCount) {
            val padded = samples.toMutableList()
            while (padded.size < targetCount) {
                padded.add(samples[padded.size % samples.size])
            }
            return padded.map { it.coerceIn(0.12f, 1.0f) }
        }
        val bucketSize = samples.size.toFloat() / targetCount
        return (0 until targetCount).map { idx ->
            val start = (idx * bucketSize).toInt().coerceIn(0, samples.lastIndex)
            val end = (((idx + 1) * bucketSize).toInt()).coerceIn(start + 1, samples.size)
            var peak = 0f
            var sum = 0f
            for (j in start until end) {
                val v = samples[j]
                if (v > peak) peak = v
                sum += v
            }
            val avg = sum / (end - start).coerceAtLeast(1)
            (peak * 0.6f + avg * 0.4f).coerceIn(0.12f, 1.0f)
        }
    }

    private fun fallbackEnergyBars(bytes: ByteArray): List<Float> {
        val chunk = (bytes.size / WAVEFORM_BAR_COUNT).coerceAtLeast(1)
        val raw = (0 until WAVEFORM_BAR_COUNT).map { idx ->
            val start = (idx * chunk).coerceAtMost(bytes.lastIndex)
            val end = ((idx + 1) * chunk).coerceAtMost(bytes.size)
            var acc = 0
            for (i in start until end) {
                acc += abs(bytes[i].toInt())
            }
            (acc.toFloat() / (end - start).coerceAtLeast(1)) / 128f
        }
        return normalizeAndDownsample(raw, WAVEFORM_BAR_COUNT)
    }

    private fun defaultPlaceholderBars(): List<Float> = listOf(
        0.32f, 0.54f, 0.44f, 0.78f, 0.62f, 0.90f, 0.48f, 0.72f,
        0.85f, 0.56f, 0.68f, 0.36f, 0.80f, 0.52f, 0.66f, 0.88f,
        0.46f, 0.74f, 0.60f, 0.92f, 0.50f, 0.70f, 0.40f, 0.64f,
        0.82f, 0.58f, 0.76f, 0.42f, 0.68f, 0.50f, 0.62f, 0.36f
    )

    companion object {
        private const val RECORDING_WINDOW_BARS = 36
        private const val WAVEFORM_BAR_COUNT = 32
        private const val MAX_STORAGE_VOICE_BYTES = 5_000_000L
    }
}
