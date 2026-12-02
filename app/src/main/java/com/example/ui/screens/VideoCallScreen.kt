package com.example.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.os.Build
import android.util.Rational
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CallSession
import com.example.ui.components.SaMiRAvatar
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.LocalSaMiRThemeExtras
import com.example.viewmodel.ActiveCallUiState
import com.example.viewmodel.CallViewModel
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

/**
 * Convenience WebRTC-connected [VideoCallScreen] bound to [CallViewModel] and its [WebRtcCallManager].
 */
@Composable
fun VideoCallScreen(
    callViewModel: CallViewModel,
    incomingSession: CallSession? = null,
    isInPipMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val activeCall by callViewModel.activeCall.collectAsStateWithLifecycle()
    val remoteVideoTrack by callViewModel.remoteVideoTrack.collectAsStateWithLifecycle()
    val callState = activeCall ?: return
    val webRtc = remember(callState.callId) { callViewModel.getOrCreateWebRtcManager() }

    VideoCallScreen(
        callState = callState,
        eglBaseContext = webRtc.eglBase.eglBaseContext,
        remoteVideoTrack = remoteVideoTrack,
        onAttachLocalRenderer = { renderer ->
            if (callState.callType.contains("video", ignoreCase = true)) {
                webRtc.attachLocalVideoRenderer(renderer)
            }
        },
        onDetachLocalRenderer = { renderer ->
            webRtc.detachLocalVideoRenderer(renderer)
        },
        onToggleMute = { callViewModel.toggleMic() },
        onToggleCamera = { callViewModel.toggleCamera() },
        onToggleSpeaker = { callViewModel.toggleSpeaker() },
        onSwitchCamera = { callViewModel.switchCamera() },
        onEndCall = { callViewModel.endCall() },
        isIncoming = callState.isIncoming && incomingSession != null,
        onAcceptCall = { localRenderer ->
            if (incomingSession != null) {
                callViewModel.acceptIncomingCall(incomingSession, localRenderer)
            }
        },
        onDeclineCall = {
            if (incomingSession != null) {
                callViewModel.declineIncomingCall(incomingSession.id)
            } else {
                callViewModel.endCall()
            }
        },
        isInPipMode = isInPipMode,
        modifier = modifier
    )
}

/**
 * Reusable WebRTC Video & Audio Call screen supporting active call states, remote/local
 * [SurfaceViewRenderer] feeds, live signal strength icon, top-corner duration timer,
 * speakerphone toggle, mute, camera toggle, and end call.
 */
@Composable
fun VideoCallScreen(
    callState: ActiveCallUiState,
    eglBaseContext: EglBase.Context,
    remoteVideoTrack: VideoTrack?,
    onAttachLocalRenderer: (SurfaceViewRenderer) -> Unit,
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onEndCall: () -> Unit,
    modifier: Modifier = Modifier,
    onDetachLocalRenderer: (SurfaceViewRenderer) -> Unit = {},
    onToggleSpeaker: () -> Unit = {},
    onSwitchCamera: () -> Unit = {},
    isIncoming: Boolean = callState.isIncoming,
    onAcceptCall: (SurfaceViewRenderer?) -> Unit = {},
    onDeclineCall: () -> Unit = {},
    isInPipMode: Boolean = false
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val extras = LocalSaMiRThemeExtras.current
    val isVideo = callState.callType.contains("video", ignoreCase = true)

    var localRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }
    var remoteRenderer by remember { mutableStateOf<SurfaceViewRenderer?>(null) }

    LaunchedEffect(remoteVideoTrack, remoteRenderer) {
        val renderer = remoteRenderer
        val track = remoteVideoTrack
        if (renderer != null && track != null) {
            track.addSink(renderer)
        }
    }

    LaunchedEffect(localRenderer, callState.status, callState.cameraOn) {
        val lr = localRenderer
        if (lr != null && isVideo && callState.cameraOn) {
            onAttachLocalRenderer(lr)
        }
    }

    DisposableEffect(localRenderer, callState.cameraOn) {
        val lr = localRenderer
        onDispose {
            if (lr != null) {
                runCatching { onDetachLocalRenderer(lr) }
                runCatching { lr.release() }
            }
        }
    }

    DisposableEffect(callState.callId) {
        onDispose {
            runCatching {
                remoteRenderer?.let { r -> remoteVideoTrack?.removeSink(r) }
            }
            runCatching { remoteRenderer?.release() }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "callTimerDot")
    val dotAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF070B10), Color(0xFF0D141D), Color(0xFF06090D))
                )
            )
            .safeDrawingPadding()
    ) {
        // Remote WebRTC Video Stream
        if (isVideo && !isIncoming) {
            AndroidView(
                factory = { ctx ->
                    SurfaceViewRenderer(ctx).apply {
                        init(eglBaseContext, null)
                        setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                        setEnableHardwareScaler(true)
                        remoteRenderer = this
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("remote_video_surface")
            )

            // Floating Local Self-View
            if (!isInPipMode && callState.cameraOn) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, extras.glassBorder),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 74.dp, end = 16.dp)
                        .size(width = 110.dp, height = 156.dp)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            SurfaceViewRenderer(ctx).apply {
                                init(eglBaseContext, null)
                                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                                setMirror(true)
                                setZOrderMediaOverlay(true)
                                localRenderer = this
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("local_video_surface")
                    )
                }
            }
        }

        // Compact Picture-in-Picture Mode
        if (isInPipMode) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!isVideo) SaMiRAvatar(name = callState.peerName, size = 48.dp)
                Text(callState.peerName, style = MaterialTheme.typography.labelLarge, color = Color.White)
                Text(
                    text = formatCallDuration(callState.durationSec),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            return@Box
        }

        // Top Bar: Signal Strength + E2EE Quality Badge (Top-Left) + Active Call Duration Timer & PiP (Top-Right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.56f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                modifier = Modifier.testTag("call_signal_strength")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SignalStrengthIcon(
                        level = callState.signalStrengthLevel,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Encrypted link",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = callState.connectionQuality,
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Black.copy(alpha = 0.60f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("call_duration_timer")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isActiveTimer = !isIncoming && callState.status == "active"
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .alpha(if (isActiveTimer) dotAlpha else 1f)
                                .clip(CircleShape)
                                .background(
                                    if (isActiveTimer) MaterialTheme.colorScheme.primary else CyanPulse
                                )
                        )
                        Spacer(Modifier.width(7.dp))
                        val cornerTimerLabel = when {
                            isIncoming -> "Incoming"
                            callState.status == "ringing" && callState.durationSec == 0L -> "00:00"
                            else -> formatCallDuration(callState.durationSec)
                        }
                        Text(
                            text = cornerTimerLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && !isIncoming) {
                    IconButton(
                        onClick = {
                            val params = PictureInPictureParams.Builder()
                                .setAspectRatio(Rational(9, 16))
                                .build()
                            runCatching { activity.enterPictureInPictureMode(params) }
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.56f))
                            .testTag("pip_call_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureInPictureAlt,
                            contentDescription = "Picture in Picture",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Center Peer Identity (visible during audio calls, ringing, or before remote video attaches)
        if (!isVideo || isIncoming || remoteVideoTrack == null) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                SaMiRAvatar(name = callState.peerName, size = 104.dp, ringGradient = true)
                Spacer(Modifier.height(18.dp))
                Text(callState.peerName, style = MaterialTheme.typography.headlineSmall, color = Color.White)
                Spacer(Modifier.height(6.dp))
                val statusLabel = when {
                    isIncoming -> if (isVideo) "Incoming P2P Video Call..." else "Incoming P2P Voice Call..."
                    callState.status == "ringing" -> "Ringing..."
                    !callState.cameraOn && isVideo -> "Camera Off • ${formatCallDuration(callState.durationSec)}"
                    else -> formatCallDuration(callState.durationSec)
                }
                Text(statusLabel, style = MaterialTheme.typography.titleMedium, color = CyanPulse)
            }
        }

        // Bottom Controls Bar
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Black.copy(alpha = 0.68f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            if (isIncoming) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onDeclineCall,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(CoralRed)
                                .testTag("decline_call_button")
                        ) {
                            Icon(Icons.Default.CallEnd, "Decline call", tint = Color.White, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Decline", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = { onAcceptCall(localRenderer) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("accept_call_button")
                        ) {
                            Icon(Icons.Default.Call, "Accept call", tint = Color.Black, modifier = Modifier.size(30.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("Accept", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp, horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VideoCallControlButton(
                        icon = if (callState.micMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        label = if (callState.micMuted) "Unmute" else "Mute",
                        active = callState.micMuted,
                        onClick = onToggleMute,
                        tag = "call_mute_button"
                    )
                    VideoCallControlButton(
                        icon = if (callState.cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                        label = if (callState.cameraOn) "Cam On" else "Cam Off",
                        active = !callState.cameraOn,
                        onClick = onToggleCamera,
                        tag = "call_camera_button"
                    )
                    VideoCallControlButton(
                        icon = if (callState.speakerOn) Icons.Default.VolumeUp else Icons.Default.PhoneInTalk,
                        label = if (callState.speakerOn) "Speaker On" else "Speaker",
                        active = callState.speakerOn,
                        onClick = onToggleSpeaker,
                        tag = "call_speaker_button"
                    )
                    if (isVideo) {
                        VideoCallControlButton(
                            icon = Icons.Default.Cameraswitch,
                            label = "Flip",
                            active = false,
                            onClick = onSwitchCamera,
                            tag = "call_flip_button"
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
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
fun SignalStrengthIcon(
    level: Int,
    modifier: Modifier = Modifier
) {
    val clamped = level.coerceIn(0, 4)
    val activeColor = when {
        clamped >= 3 -> MaterialTheme.colorScheme.primary
        clamped == 2 -> AmberGold
        else -> CoralRed
    }
    val inactiveColor = Color.White.copy(alpha = 0.24f)
    val desc = "Signal strength $clamped out of 4 bars"

    Canvas(
        modifier = modifier.semantics { contentDescription = desc }
    ) {
        val barCount = 4
        val spacing = size.width * 0.12f
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val heightRatio = 0.30f + (i * 0.22f)
            val barHeight = size.height * heightRatio
            val left = i * (barWidth + spacing)
            val top = size.height - barHeight
            drawRoundRect(
                color = if (i < clamped) activeColor else inactiveColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
private fun VideoCallControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f),
        label = "controlBg"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .size(50.dp)
                .clip(CircleShape)
                .background(bgColor)
                .testTag(tag)
        ) {
            Icon(icon, contentDescription = label, tint = if (active) Color.Black else Color.White)
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

fun formatCallDuration(durationSeconds: Long): String {
    val safeSec = durationSeconds.coerceAtLeast(0L)
    val hours = safeSec / 3600L
    val minutes = (safeSec % 3600L) / 60L
    val seconds = safeSec % 60L
    return if (hours > 0L) {
        "%02d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}
