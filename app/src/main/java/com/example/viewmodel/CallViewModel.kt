package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val connectionQuality: String = "HD Encrypted"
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
                val label = when (state) {
                    PeerConnection.PeerConnectionState.CONNECTED -> "HD P2P Encrypted"
                    PeerConnection.PeerConnectionState.CONNECTING -> "Negotiating ICE..."
                    PeerConnection.PeerConnectionState.DISCONNECTED -> "Reconnecting..."
                    PeerConnection.PeerConnectionState.FAILED -> "NAT Relay Needed"
                    else -> "Securing Link..."
                }
                _activeCall.value = _activeCall.value?.copy(connectionQuality = label)
            },
            onRemoteVideoTrack = { track ->
                _remoteVideoTrack.value = track
            }
        ).also { webRtcManager = it }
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
                    cameraOn = isVideo
                )
                rtc.createOffer { offerSdp ->
                    viewModelScope.launch { callRepo.updateOfferSdp(callId, offerSdp) }
                }
                observeSignaling(callId, isCaller = true)
            }
        }
    }

    fun showIncomingCall(session: CallSession) {
        if (_activeCall.value != null) return
        currentParticipants = session.participantUids
        answerApplied = false
        processedCandidateIds.clear()
        _activeCall.value = ActiveCallUiState(
            callId = session.id,
            peerName = session.callerName,
            callType = session.callType,
            isIncoming = true,
            status = "ringing",
            speakerOn = session.callType.contains("video", ignoreCase = true),
            cameraOn = session.callType.contains("video", ignoreCase = true)
        )
    }

    fun acceptIncomingCall(session: CallSession, localRenderer: SurfaceViewRenderer? = null) {
        val isVideo = session.callType.contains("video", ignoreCase = true)
        currentParticipants = session.participantUids
        val rtc = getOrCreateWebRtcManager()
        rtc.startSession(isVideo = isVideo, localRenderer = localRenderer)
        _activeCall.value = _activeCall.value?.copy(isIncoming = false, status = "active")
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
        viewModelScope.launch {
            callRepo.updateCallStatus(callId, "declined", 0L)
            cleanupCall()
        }
    }

    fun endCall() {
        val current = _activeCall.value ?: return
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
                _activeCall.value = cur.copy(durationSec = cur.durationSec + 1L)
            }
        }
    }

    private fun cleanupCall() {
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
