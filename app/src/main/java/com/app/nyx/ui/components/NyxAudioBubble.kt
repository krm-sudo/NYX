package com.app.nyx.ui.components

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.screens.formatAudioDuration
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.abs

@Stable
class NyxAudioPlayerState {
    private var mediaPlayer: MediaPlayer? = null

    var activeMessageId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var currentPosMs by mutableIntStateOf(0)
        private set
    var durationMs by mutableIntStateOf(0)
        private set

    fun toggle(msgId: String, filePath: String, onError: (String) -> Unit) {
        if (activeMessageId == msgId && mediaPlayer != null) {
            val mp = mediaPlayer!!
            runCatching {
                if (mp.isPlaying) {
                    mp.pause()
                    isPlaying = false
                } else {
                    mp.start()
                    isPlaying = true
                }
            }.onFailure {
                stop()
                onError("Gagal memutar audio")
            }
            return
        }

        val file = File(filePath)
        if (!file.exists() || file.length() <= 0L) {
            onError("File audio belum tersedia")
            return
        }

        stop()
        try {
            val mp = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnPreparedListener { ready ->
                    durationMs = ready.duration.coerceAtLeast(1)
                    currentPosMs = 0
                    ready.start()
                    isPlaying = true
                }
                setOnCompletionListener {
                    isPlaying = false
                    currentPosMs = 0
                    runCatching { seekTo(0) }
                }
                setOnErrorListener { _, _, _ ->
                    stop()
                    onError("Format audio tidak didukung")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
            activeMessageId = msgId
        } catch (_: Exception) {
            stop()
            onError("Gagal membuka file audio")
        }
    }

    fun seekToFraction(msgId: String, fraction: Float) {
        if (activeMessageId != msgId) return
        val mp = mediaPlayer ?: return
        val dur = durationMs
        if (dur <= 0) return
        val targetMs = (fraction.coerceIn(0f, 1f) * dur).toInt()
        runCatching {
            mp.seekTo(targetMs)
            currentPosMs = targetMs
        }
    }

    fun pollProgress() {
        val mp = mediaPlayer ?: return
        if (!isPlaying) return
        runCatching {
            if (mp.isPlaying) {
                currentPosMs = mp.currentPosition.coerceAtLeast(0)
                val d = mp.duration
                if (d > 0) durationMs = d
            }
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.stop()
        }
        runCatching {
            mediaPlayer?.release()
        }
        mediaPlayer = null
        activeMessageId = null
        isPlaying = false
        currentPosMs = 0
        durationMs = 0
    }
}

@Composable
fun rememberNyxAudioPlayerState(): NyxAudioPlayerState {
    val state = remember { NyxAudioPlayerState() }
    LaunchedEffect(state.activeMessageId, state.isPlaying) {
        while (state.isPlaying) {
            state.pollProgress()
            delay(65L)
        }
    }
    DisposableEffect(state) {
        onDispose { state.stop() }
    }
    return state
}

private fun parseOrSynthesizeWaveform(raw: String, seedKey: String, barCount: Int = 28): List<Float> {
    val parsed = raw.split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it >= 0 }
    if (parsed.size >= 8) {
        val out = ArrayList<Float>(barCount)
        for (i in 0 until barCount) {
            val idx = ((i.toFloat() / barCount.toFloat()) * parsed.size).toInt().coerceIn(0, parsed.lastIndex)
            out.add((parsed[idx].coerceIn(8, 100) / 100f))
        }
        return out
    }
    // Deterministic natural voice-note waveform envelope when WhatsApp didn't attach raw waveform bytes
    var h = seedKey.hashCode()
    return List(barCount) { idx ->
        h = (h * 1103515245 + 12345)
        val rnd = (abs(h) % 68) / 100f
        val envelope = 0.25f + 0.75f * kotlin.math.sin((idx + 1).toFloat() / (barCount + 1).toFloat() * Math.PI).toFloat()
        (0.18f + rnd * envelope).coerceIn(0.18f, 0.96f)
    }
}

/**
 * WhatsApp-style Audio / Voice Note (VN) message bubble with Play/Pause, seekable waveform bars,
 * live duration counter, and clean single-active-player control.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AudioMessageBubble(
    msg: WaMessage,
    audioState: NyxAudioPlayerState,
    showGroupSender: Boolean,
    senderTint: Color,
    hasActiveSelection: Boolean,
    onDismissSelection: () -> Unit,
    onLongPress: () -> Unit,
    quotedContent: (@Composable () -> Unit)? = null
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val isActive = audioState.activeMessageId == msg.id
    val isPlayingThis = isActive && audioState.isPlaying

    val totalSec = remember(msg.audioDuration, isActive, audioState.durationMs) {
        when {
            isActive && audioState.durationMs > 0 -> (audioState.durationMs / 1000).coerceAtLeast(1)
            msg.audioDuration > 0 -> msg.audioDuration
            else -> 0
        }
    }
    val progressFraction = if (isActive && audioState.durationMs > 0) {
        (audioState.currentPosMs.toFloat() / audioState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val timeLabel = when {
        isActive && audioState.currentPosMs > 0 -> formatAudioDuration(audioState.currentPosMs / 1000)
        totalSec > 0 -> formatAudioDuration(totalSec)
        else -> if (msg.isPtt) "VN" else "Audio"
    }

    val bars = remember(msg.id, msg.audioWaveform) {
        parseOrSynthesizeWaveform(msg.audioWaveform, msg.id, 28)
    }

    val shape = if (msg.isFromMe) {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
    } else {
        RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
    }
    val bg = if (msg.isFromMe) c.bubbleOutgoing else c.bubbleIncoming
    val stroke = if (msg.isFromMe || msg.isViewOnce) c.accentBorder else c.divider
    val activeBarColor = c.accent
    val inactiveBarColor = c.textMuted.copy(alpha = 0.34f)
    val hasFile = msg.mediaPath.isNotBlank() && File(msg.mediaPath).exists()

    Column(
        modifier = Modifier
            .width(248.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, stroke, shape)
            .combinedClickable(
                onClick = {
                    if (hasActiveSelection) {
                        onDismissSelection()
                    } else if (hasFile) {
                        audioState.toggle(msg.id, msg.mediaPath) { err ->
                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "File audio belum selesai diunduh", Toast.LENGTH_SHORT).show()
                    }
                },
                onLongClick = onLongPress
            )
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (showGroupSender) {
            Text(
                text = msg.senderName,
                color = senderTint,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 5.dp)
            )
        }
        if (quotedContent != null) {
            quotedContent()
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Circular Play / Pause CTA
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (hasFile) c.accent else c.surfaceElevated)
                    .bouncyClickable(scaleDown = 0.90f) {
                        if (hasFile) {
                            audioState.toggle(msg.id, msg.mediaPath) { err ->
                                Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            Toast.makeText(context, "File audio belum tersedia", Toast.LENGTH_SHORT).show()
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlayingThis) NyxIcons.Pause else NyxIcons.Play,
                    contentDescription = if (isPlayingThis) "Jeda" else "Putar",
                    tint = if (hasFile) Color.White else c.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            // Interactive Seekable Waveform + Duration Row
            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                        .pointerInput(msg.id, isActive) {
                            detectTapGestures { offset ->
                                if (size.width > 0) {
                                    val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                    if (isActive) {
                                        audioState.seekToFraction(msg.id, frac)
                                    } else if (hasFile) {
                                        audioState.toggle(msg.id, msg.mediaPath) { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    val count = bars.size
                    val gap = 2.6.dp.toPx()
                    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
                    val maxH = size.height
                    val playedCount = (progressFraction * count).toInt()
                    for (i in 0 until count) {
                        val amp = bars[i]
                        val bh = (maxH * amp).coerceAtLeast(4.dp.toPx())
                        val x = i * (barW + gap)
                        val y = (maxH - bh) / 2f
                        val col = if (i < playedCount || (isActive && i == playedCount && progressFraction > 0f)) {
                            activeBarColor
                        } else {
                            inactiveBarColor
                        }
                        drawRoundRect(
                            color = col,
                            topLeft = Offset(x, y),
                            size = Size(barW, bh),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = NyxIcons.Mic,
                            contentDescription = null,
                            tint = if (isPlayingThis) c.accent else c.textMuted,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = timeLabel,
                            color = if (isPlayingThis) c.accent else c.textMuted,
                            fontFamily = NyxMonoFontFamily,
                            fontSize = 11.sp
                        )
                        if (msg.isViewOnce) {
                            Text(
                                text = "· 1×",
                                color = c.accent,
                                fontFamily = NyxMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = formatChatTime(msg.timestamp),
                        color = c.textMuted,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 10.5.sp
                    )
                }
            }
        }
    }
}
