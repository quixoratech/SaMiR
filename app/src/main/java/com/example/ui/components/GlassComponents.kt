package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.core.MediaCompression
import com.example.core.QrCodeUtils
import com.example.ui.theme.AvatarPalette
import com.example.ui.theme.CoralRed
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.LocalSaMiRThemeExtras
import kotlin.math.abs

enum class StatusRingState {
    NONE,
    UNSEEN,
    SEEN,
    MINE
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val extras = LocalSaMiRThemeExtras.current
    val mod = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Surface(
        modifier = mod,
        shape = RoundedCornerShape(cornerRadius),
        color = extras.glassSurface,
        border = BorderStroke(1.dp, extras.glassBorder),
        tonalElevation = 2.dp
    ) {
        Column(content = content)
    }
}

@Composable
fun SaMiRAvatar(
    name: String,
    colorIndex: Long = 0L,
    size: Dp = 48.dp,
    online: Boolean = false,
    ringGradient: Boolean = false,
    statusRingState: StatusRingState = StatusRingState.NONE,
    statusRingSegments: Int = 1,
    photoBase64: String? = null
) {
    val effectiveRing = if (statusRingState != StatusRingState.NONE) {
        statusRingState
    } else if (ringGradient) {
        StatusRingState.UNSEEN
    } else {
        StatusRingState.NONE
    }

    val baseColor = AvatarPalette[(colorIndex.toInt().coerceAtLeast(0)) % AvatarPalette.size]
    val initials = name.trim().split(" ").filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "S" }
    val avatarBitmap = remember(photoBase64) {
        photoBase64?.takeIf { it.isNotBlank() }?.let { MediaCompression.decodeBitmapFromBase64(it)?.asImageBitmap() }
    }

    val extras = LocalSaMiRThemeExtras.current
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (effectiveRing != StatusRingState.NONE) {
            val segments = statusRingSegments.coerceIn(1, 12)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokePx = 2.6.dp.toPx()
                val inset = strokePx / 2f
                val arcSize = Size(this.size.width - strokePx, this.size.height - strokePx)
                val topLeft = Offset(inset, inset)
                val ringBrush = when (effectiveRing) {
                    StatusRingState.UNSEEN, StatusRingState.MINE -> Brush.linearGradient(
                        listOf(CoralRed, Color(0xFFFB7185))
                    )
                    StatusRingState.SEEN -> Brush.linearGradient(
                        listOf(Color(0xFF64748B), Color(0xFF475569))
                    )
                    StatusRingState.NONE -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                }
                if (segments == 1) {
                    drawArc(
                        brush = ringBrush,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                } else {
                    val gapDeg = 10f
                    val sweepPerSeg = (360f - gapDeg * segments) / segments
                    for (i in 0 until segments) {
                        val start = -90f + i * (sweepPerSeg + gapDeg)
                        drawArc(
                            brush = ringBrush,
                            startAngle = start,
                            sweepAngle = sweepPerSeg,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                }
            }
        }

        val innerPadding = if (effectiveRing != StatusRingState.NONE) 4.5.dp else 0.dp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(baseColor, baseColor.copy(alpha = 0.68f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (avatarBitmap != null) {
                Image(
                    bitmap = avatarBitmap,
                    contentDescription = "$name profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials,
                    style = if (size >= 52.dp) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (online) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(size * 0.28f)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(extras.accentGlow)
            )
        }
    }
}

@Composable
fun AudioWaveformBar(
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
    amplitudes: List<Float> = emptyList(),
    progress: Float = 0f,
    liveAmplitude: Float = 0f,
    onSeek: ((Float) -> Unit)? = null
) {
    val defaultHeights = remember {
        listOf(
            0.32f, 0.54f, 0.44f, 0.78f, 0.62f, 0.90f, 0.48f, 0.72f,
            0.85f, 0.56f, 0.68f, 0.36f, 0.80f, 0.52f, 0.66f, 0.88f,
            0.46f, 0.74f, 0.60f, 0.92f, 0.50f, 0.70f, 0.40f, 0.64f,
            0.82f, 0.58f, 0.76f, 0.42f, 0.68f, 0.50f, 0.62f, 0.36f
        )
    }
    val bars = amplitudes.ifEmpty { defaultHeights }
    val seekModifier = if (onSeek != null) {
        modifier
            .height(30.dp)
            .pointerInput(onSeek) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    onSeek(fraction)
                }
            }
    } else {
        modifier.height(30.dp)
    }

    Canvas(modifier = seekModifier) {
        val count = bars.size.coerceAtLeast(1)
        val step = size.width / count
        val barWidth = (step * 0.56f).coerceIn(2.5f, 7f)
        val clampedProgress = progress.coerceIn(0f, 1f)

        bars.forEachIndexed { idx, baseRatio ->
            val barPos = if (count <= 1) 0f else idx.toFloat() / (count - 1).toFloat()
            val distanceToHead = abs(barPos - clampedProgress)
            val isPlayed = isPlaying && barPos <= clampedProgress
            val isNearPlayhead = isPlaying && distanceToHead < 0.08f

            // Boost amplitude dynamically around active playhead during playback
            val dynamicBoost = if (isNearPlayhead) {
                (1f - distanceToHead / 0.08f) * liveAmplitude * 0.35f
            } else 0f
            val finalRatio = (baseRatio.coerceIn(0.12f, 1f) + dynamicBoost).coerceIn(0.14f, 1f)

            val barH = size.height * finalRatio
            val x = idx * step + (step - barWidth) / 2f
            val y = (size.height - barH) / 2f

            val color = when {
                isNearPlayhead -> CyanPulse
                isPlayed -> accentColor
                isPlaying -> accentColor.copy(alpha = 0.30f)
                else -> accentColor.copy(alpha = 0.58f)
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

@Composable
fun RecordingWaveformVisualizer(
    amplitudes: List<Float>,
    modifier: Modifier = Modifier,
    slotCount: Int = 36
) {
    val activeAccent = MaterialTheme.colorScheme.primary
    Canvas(modifier = modifier.height(32.dp)) {
        val step = size.width / slotCount.coerceAtLeast(1)
        val barWidth = (step * 0.56f).coerceIn(3f, 7f)
        val paddedStart = (slotCount - amplitudes.size).coerceAtLeast(0)

        for (slot in 0 until slotCount) {
            val sampleIdx = slot - paddedStart
            val hasSample = sampleIdx in amplitudes.indices
            val ratio = if (hasSample) amplitudes[sampleIdx].coerceIn(0.12f, 1f) else 0.12f
            val barH = size.height * ratio
            val x = slot * step + (step - barWidth) / 2f
            val y = (size.height - barH) / 2f
            val isHead = hasSample && sampleIdx >= amplitudes.lastIndex - 2
            val barColor = when {
                isHead -> CoralRed
                hasSample -> activeAccent
                else -> activeAccent.copy(alpha = 0.22f)
            }
            drawRoundRect(
                color = barColor,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}

fun parseFormattedMessage(raw: String): AnnotatedString {
    return buildAnnotatedString {
        var i = 0
        while (i < raw.length) {
            when {
                raw.startsWith("**", i) -> {
                    val end = raw.indexOf("**", i + 2)
                    if (end > i + 2) {
                        pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                        append(raw.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append(raw[i]); i++
                    }
                }
                raw.startsWith("__", i) -> {
                    val end = raw.indexOf("__", i + 2)
                    if (end > i + 2) {
                        pushStyle(SpanStyle(textDecoration = TextDecoration.Underline))
                        append(raw.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append(raw[i]); i++
                    }
                }
                raw.startsWith("~~", i) -> {
                    val end = raw.indexOf("~~", i + 2)
                    if (end > i + 2) {
                        pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                        append(raw.substring(i + 2, end))
                        pop()
                        i = end + 2
                    } else {
                        append(raw[i]); i++
                    }
                }
                raw.startsWith("_", i) -> {
                    val end = raw.indexOf("_", i + 1)
                    if (end > i + 1) {
                        pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                        append(raw.substring(i + 1, end))
                        pop()
                        i = end + 1
                    } else {
                        append(raw[i]); i++
                    }
                }
                else -> {
                    append(raw[i]); i++
                }
            }
        }
    }
}

@Composable
fun QrShareDialog(
    title: String,
    subtitle: String,
    qrPayload: String,
    onDismiss: () -> Unit
) {
    val qrBitmap = remember(qrPayload) { QrCodeUtils.generateQrBitmap(qrPayload) }
    Dialog(onDismissRequest = onDismiss) {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_qr_dialog")) {
                        Icon(Icons.Default.Close, contentDescription = "Close QR")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(16.dp))
                if (qrBitmap != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier.size(210.dp)
                    ) {
                        Image(
                            bitmap = qrBitmap,
                            contentDescription = "QR Code for $title",
                            modifier = Modifier.fillMaxSize().padding(12.dp)
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        qrPayload,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}
