package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CallSession
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyanPulse
import com.example.viewmodel.ActiveCallUiState
import com.example.viewmodel.CallViewModel
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer

@Composable
fun ActiveCallScreen(
    callState: ActiveCallUiState,
    incomingSession: CallSession?,
    callViewModel: CallViewModel,
    isInPipMode: Boolean
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val remoteVideoTrack by callViewModel.remoteVideoTrack.collectAsStateWithLifecycle()
    val isVideo = callState.callType.contains("video", ignoreCase = true)

    var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    val webRtc = remember(callState.callId) { callViewModel.getOrCreateWebRtcManager() }

    LaunchedEffect(remoteVideoTrack, remoteRenderer) {
        val renderer = remoteRenderer
        val track = remoteVideoTrack
        if (renderer != null && track != null) {
            track.addSink(renderer)
        }
    }

    LaunchedEffect(localRenderer, callState.status) {
        val lr = localRenderer
        if (lr != null && isVideo) {
            webRtc.attachLocalVideoRenderer(lr)
        }
    }

    DisposableEffect(callState.callId) {
        onDispose {
            runCatching { localRenderer?.release() }
            runCatching { remoteRenderer?.release() }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B10))
            .safeDrawingPadding()
    ) {
        if (isVideo && !callState.isIncoming) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(webRtc.eglBase.eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        remoteRenderer = this
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            if (!isInPipMode && callState.cameraOn) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(width = 112.dp, height = 160.dp)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(webRtc.eglBase.eglBaseContext, null)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                localRenderer = this
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        if (isInPipMode) {
            Column(
                modifier = Modifier.align(Alignment.Center).padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!isVideo) SaMiRAvatar(name = callState.peerName, size = 48.dp)
                Text(callState.peerName, style = MaterialTheme.typography.labelLarge, color = Color.White)
                Text(formatDuration(callState.durationSec), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            return@Box
        }

        // Top Bar (PiP + E2EE Quality Badge)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Lock, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(callState.connectionQuality, style = MaterialTheme.typography.labelMedium, color = Color.White)
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && !callState.isIncoming) {
                IconButton(
                    onClick = {
                        val params = PictureInPictureParams.Builder()
                            .setAspectRatio(Rational(9, 16))
                            .build()
                        runCatching { activity.enterPictureInPictureMode(params) }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .testTag("pip_call_button")
                ) {
                    Icon(Icons.Default.PictureInPictureAlt, contentDescription = "Picture in Picture", tint = Color.White)
                }
            }
        }

        // Caller Center Identity (Audio or Ringing)
        if (!isVideo || callState.isIncoming || remoteVideoTrack == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SaMiRAvatar(name = callState.peerName, size = 104.dp, ringGradient = true)
                Spacer(Modifier.height(18.dp))
                Text(callState.peerName, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                Spacer(Modifier.height(6.dp))
                val statusLabel = when {
                    callState.isIncoming -> if (isVideo) "Incoming P2P Video Call..." else "Incoming P2P Voice Call..."
                    callState.status == "ringing" -> "Ringing..."
                    else -> formatDuration(callState.durationSec)
                }
                Text(statusLabel, style = MaterialTheme.typography.titleMedium, color = CyanPulse)
            }
        }

        // Bottom Controls
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Black.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 22.dp)
        ) {
            if (callState.isIncoming && incomingSession != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { callViewModel.declineIncomingCall(incomingSession.id) },
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(CoralRed)
                                .testTag("decline_call_button")
                        ) {
                            Icon(Icons.Default.CallEnd, "Decline", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Decline", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { callViewModel.acceptIncomingCall(incomingSession, localRenderer) },
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("accept_call_button")
                        ) {
                            Icon(Icons.Default.Call, "Accept", tint = Color.Black, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Accept", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallControlCircle(
                        icon = if (callState.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (callState.micMuted) "Unmute" else "Mute",
                        active = callState.micMuted,
                        onClick = { callViewModel.toggleMic() },
                        tag = "call_mute_button"
                    )
                    CallControlCircle(
                        icon = if (callState.speakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                        label = "Speaker",
                        active = callState.speakerOn,
                        onClick = { callViewModel.toggleSpeaker() },
                        tag = "call_speaker_button"
                    )
                    if (isVideo) {
                        CallControlCircle(
                            icon = if (callState.cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            label = "Camera",
                            active = !callState.cameraOn,
                            onClick = { callViewModel.toggleCamera() },
                            tag = "call_camera_button"
                        )
                        CallControlCircle(
                            icon = Icons.Default.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = { callViewModel.switchCamera() },
                            tag = "call_flip_button"
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { callViewModel.endCall() },
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(CoralRed)
                                .testTag("end_call_button")
                        ) {
                            Icon(Icons.Default.CallEnd, "End Call", tint = Color.White)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("End", color = Color.White, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun CallControlCircle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f))
                .testTag(tag)
        ) {
            Icon(icon, label, tint = if (active) Color.Black else Color.White)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

private fun formatDuration(sec: Long): String {
    val m = sec / 60
    val s = sec % 60
    return "%02d:%02d".format(m, s)
}
