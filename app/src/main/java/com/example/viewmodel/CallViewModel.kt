package com.example.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.NotificationActionBus
import com.example.core.NotificationActionEvent
import com.example.core.NotificationHelper
import com.example.data.model.CallSession
import com.example.data.repository.CallRepository
import com.example.webrtc.WebRtcCallManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.webrtc.PeerConnection
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack
import kotlin.coroutines.cancellation.CancellationException

data class ActiveCallUiState(
    val callId: String = "",
    val peerName: String = "",
    val callType: String = "audio",
    val isIncoming: Boolean = false,
    val status: String = "idle",
    val durationSec: Long = 0L,
    val micMuted: Boolean = false,
    val speakerOn: Boolean = false,
    val cameraOn: Boolean = true,
    val connectionQuality: String = "HD Encrypted",
    val signalStrengthLevel: Int = 3
)

class CallViewModel(
    private val callRepo: CallRepository,
    private val currentUserId: String,
    private val appContext: Context
) : ViewModel() {

    val allCalls: StateFlow<List<CallSession>> = callRepo.observeCalls(currentUserId)
        .catch { e ->
            val fs = generateSequence(e) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fs == null && e is CancellationException) throw e
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    private val _activeCall = MutableStateFlow<ActiveCallUiState?>(null)
    val activeCall: StateFlow<ActiveCallUiState?> = _activeCall.asStateFlow()

    private val _remoteVideoTrack = MutableStateFlow<VideoTrack?>(null)
    val remoteVideoTrack: StateFlow<VideoTrack?> = _remoteVideoTrack.asStateFlow()

    private var webRtcManager: WebRtcCallManager? = null
    private var timerJob: Job? = null
    private var sessionJob: Job? = null
    private var candidatesJob: Job? = null
    private val processedCandidateIds = mutableSetOf<String>()
    private var currentParticipants: List<String> = emptyList()
    private var answerApplied = false

    init {
        viewModelScope.launch {
            NotificationActionBus.events.collect { event ->
                when (event) {
                    is NotificationActionEvent.DeclineCall -> {
                        if (_activeCall.value?.callId == event.callId) {
                            cleanupCall()
                        }
                    }
                }
            }
        }
    }

    fun getOrCreateWebRtcManager(): WebRtcCallManager {
        return webRtcManager ?: WebRtcCallManager(
            context = appContext,
            onLocalIceCandidate = { cand ->
                val callId = _activeCall.value?.callId ?: return@WebRtcCallManager
                if (callId.isNotBlank()) {
                    viewModelScope.launch {
                        callRepo.sendIceCandidate(
                            callId = callId,
                            participantUids = currentParticipants,
                            sdpMid = cand.sdpMid ?: "0",
                            sdpMLineIndex = cand.sdpMLineIndex,
                            candidate = cand.sdp
                        )
                    }
                }
            },
            onConnectionStateChanged = { state ->
                val netBars = measureDeviceNetworkBars()
                val (label, bars) = when (state) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        val finalBars = netBars.coerceAtLeast(3)
                        (if (finalBars >= 4) "HD P2P • Strong" else "HD P2P • Good") to finalBars
                    }
                    PeerConnection.PeerConnectionState.CONNECTING -> "Connecting..." to netBars.coerceAtMost(2).coerceAtLeast(1)
                    PeerConnection.PeerConnectionState.DISCONNECTED -> "Weak / Reconnecting" to 1
                    PeerConnection.PeerConnectionState.FAILED -> "No Signal" to 0
                    else -> "Securing Link..." to netBars.coerceAtLeast(2)
                }
                _activeCall.value = _activeCall.value?.copy(
                    connectionQuality = label,
                    signalStrengthLevel = bars
                )
            },
            onRemoteVideoTrack = { track ->
                _remoteVideoTrack.value = track
            }
        ).also { webRtcManager = it }
    }

    private fun measureDeviceNetworkBars(): Int {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return 0
            val caps = cm.getNetworkCapabilities(network) ?: return 1
            if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return 0
            val downKbps = caps.linkDownstreamBandwidthKbps
            when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) && downKbps >= 10_000 -> 4
                downKbps >= 5_000 -> 3
                downKbps >= 1_000 -> 2
                else -> 1
            }
        } catch (_: Exception) {
            3
        }
    }

    fun startOutgoingCall(
        callerName: String,
        peerUids: List<String>,
        peerDisplayName: String,
        callType: String,
        localRenderer: SurfaceViewRenderer? = null
    ) {
        val isVideo = callType.contains("video", ignoreCase = true)
        currentParticipants = (listOf(currentUserId) + peerUids).distinct()
        answerApplied = false
        processedCandidateIds.clear()

        val rtc = getOrCreateWebRtcManager()
        rtc.startSession(isVideo = isVideo, localRenderer = localRenderer)
        val initialBars = measureDeviceNetworkBars()

        viewModelScope.launch {
            callRepo.createCall(
                callerName = callerName,
                participantUids = peerUids,
                callType = callType,
                offerSdp = null
            ).onSuccess { callId ->
                _activeCall.value = ActiveCallUiState(
                    callId = callId,
                    peerName = peerDisplayName,
                    callType = callType,
                    isIncoming = false,
                    status = "ringing",
                    speakerOn = isVideo,
                    cameraOn = isVideo,
                    connectionQuality = if (initialBars >= 3) "Ringing • Strong" else "Ringing...",
                    signalStrengthLevel = initialBars
                )
                rtc.createOffer { offerSdp ->
                    viewModelScope.launch { callRepo.updateOfferSdp(callId, offerSdp) }
                }
                observeSignaling(callId, isCaller = true)
            }
        }
    }

    fun showIncomingCall(session: CallSession) {
        if (_activeCall.value?.callId == session.id) return
        if (_activeCall.value != null) return
        currentParticipants = session.participantUids
        answerApplied = false
        processedCandidateIds.clear()
        val initialBars = measureDeviceNetworkBars()
        _activeCall.value = ActiveCallUiState(
            callId = session.id,
            peerName = session.callerName,
            callType = session.callType,
            isIncoming = true,
            status = "ringing",
            speakerOn = session.callType.contains("video", ignoreCase = true),
            cameraOn = session.callType.contains("video", ignoreCase = true),
            connectionQuality = "Encrypted Ring",
            signalStrengthLevel = initialBars
        )
    }

    fun acceptIncomingCall(session: CallSession, localRenderer: SurfaceViewRenderer? = null) {
        NotificationHelper.cancelCallNotification(appContext, session.id)
        val isVideo = session.callType.contains("video", ignoreCase = true)
        currentParticipants = session.participantUids
        val rtc = getOrCreateWebRtcManager()
        rtc.startSession(isVideo = isVideo, localRenderer = localRenderer)
        val bars = measureDeviceNetworkBars()
        _activeCall.value = (_activeCall.value ?: ActiveCallUiState(
            callId = session.id,
            peerName = session.callerName,
            callType = session.callType,
            speakerOn = isVideo,
            cameraOn = isVideo
        )).copy(
            isIncoming = false,
            status = "active",
            connectionQuality = if (bars >= 3) "HD P2P • Good" else "Connecting...",
            signalStrengthLevel = bars
        )
        startTimer()

        val offer = session.offerSdp
        if (!offer.isNullOrBlank()) {
            rtc.setRemoteOfferAndCreateAnswer(offer) { answerSdp ->
                viewModelScope.launch { callRepo.answerCall(session.id, answerSdp) }
            }
        } else {
            viewModelScope.launch { callRepo.updateCallStatus(session.id, "active") }
        }
        observeSignaling(session.id, isCaller = false)
    }

    fun declineIncomingCall(callId: String) {
        NotificationHelper.cancelCallNotification(appContext, callId)
        viewModelScope.launch {
            callRepo.updateCallStatus(callId, "declined", 0L)
            cleanupCall()
        }
    }

    fun endCall() {
        val current = _activeCall.value ?: return
        NotificationHelper.cancelCallNotification(appContext, current.callId)
        val status = if (current.durationSec > 0L) "ended" else "missed"
        viewModelScope.launch {
            callRepo.updateCallStatus(current.callId, status, current.durationSec)
            cleanupCall()
        }
    }

    fun toggleMic() {
        val cur = _activeCall.value ?: return
        val muted = !cur.micMuted
        webRtcManager?.setMicMuted(muted)
        _activeCall.value = cur.copy(micMuted = muted)
    }

    fun toggleSpeaker() {
        val cur = _activeCall.value ?: return
        val speaker = !cur.speakerOn
        webRtcManager?.setSpeakerphone(speaker)
        _activeCall.value = cur.copy(speakerOn = speaker)
    }

    fun toggleCamera() {
        val cur = _activeCall.value ?: return
        val on = !cur.cameraOn
        webRtcManager?.setCameraEnabled(on)
        _activeCall.value = cur.copy(cameraOn = on)
    }

    fun switchCamera() {
        webRtcManager?.switchCamera()
    }

    private fun observeSignaling(callId: String, isCaller: Boolean) {
        sessionJob?.cancel()
        candidatesJob?.cancel()

        sessionJob = viewModelScope.launch {
            callRepo.observeCallSession(callId, currentUserId).collect { session ->
                if (session == null) return@collect
                if (session.status == "active") {
                    if (isCaller && !answerApplied && !session.answerSdp.isNullOrBlank()) {
                        answerApplied = true
                        webRtcManager?.setRemoteAnswer(session.answerSdp)
                        _activeCall.value = _activeCall.value?.copy(status = "active")
                        startTimer()
                    }
                } else if (session.status in listOf("ended", "declined", "missed")) {
                    NotificationHelper.cancelCallNotification(appContext, callId)
                    cleanupCall()
                }
            }
        }

        candidatesJob = viewModelScope.launch {
            callRepo.observeCandidates(callId, currentUserId).collect { list ->
                list.filter { it.senderUid != currentUserId && it.id !in processedCandidateIds }
                    .forEach { cand ->
                        processedCandidateIds.add(cand.id)
                        webRtcManager?.addRemoteIceCandidate(
                            cand.sdpMid,
                            cand.sdpMLineIndex.toInt(),
                            cand.candidate
                        )
                    }
            }
        }
    }

    private fun startTimer() {
        if (timerJob != null) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                val cur = _activeCall.value ?: break
                val netBars = measureDeviceNetworkBars()
                _activeCall.value = cur.copy(
                    durationSec = cur.durationSec + 1L,
                    signalStrengthLevel = if (cur.status == "active") netBars.coerceAtLeast(1) else cur.signalStrengthLevel
                )
            }
        }
    }

    private fun cleanupCall() {
        val cid = _activeCall.value?.callId
        if (!cid.isNullOrBlank()) NotificationHelper.cancelCallNotification(appContext, cid)
        timerJob?.cancel()
        timerJob = null
        sessionJob?.cancel()
        sessionJob = null
        candidatesJob?.cancel()
        candidatesJob = null
        webRtcManager?.release()
        webRtcManager = null
        _remoteVideoTrack.value = null
        _activeCall.value = null
    }

    override fun onCleared() {
        super.onCleared()
        cleanupCall()
    }
}
