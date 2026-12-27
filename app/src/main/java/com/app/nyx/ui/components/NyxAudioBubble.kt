package com.app.nyx.ui.components

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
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
import androidx.compose.ui.draw.drawBehind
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

private data class AudioAnalysisCacheEntry(
    val durationMs: Int,
    val bars: List<Float>
)

private val audioAnalysisCache = ConcurrentHashMap<String, AudioAnalysisCacheEntry>()

/**
 * Decodes real audio duration (via MediaMetadataRetriever) and true 28-bar RMS amplitude waveform
 * directly from the actual audio file (OGG/Opus/M4A/MP3) on Dispatchers.IO, cached by path.
 */
private suspend fun analyzeAudioFile(
    filePath: String,
    waWaveformRaw: String,
    fallbackSec: Int,
    barCount: Int = 28
): AudioAnalysisCacheEntry = withContext(Dispatchers.IO) {
    audioAnalysisCache[filePath]?.let { return@withContext it }

    // 1. Exact real duration in milliseconds from file metadata
    var exactDurationMs = fallbackSec.coerceAtLeast(0) * 1000
    runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(filePath)
            val durStr = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            val parsedDur = durStr?.toIntOrNull() ?: 0
            if (parsedDur > 0) exactDurationMs = parsedDur
        } finally {
            runCatching { mmr.release() }
        }
    }

    // 2. Decode real PCM amplitude envelope into 28 buckets via MediaExtractor + MediaCodec
    val decodedBars = decodeRealPcmWaveform(filePath, barCount)
    val finalBars = when {
        decodedBars != null -> decodedBars
        else -> parseWaWaveformOrFallback(waWaveformRaw, filePath, barCount)
    }

    val entry = AudioAnalysisCacheEntry(durationMs = exactDurationMs, bars = finalBars)
    audioAnalysisCache[filePath] = entry
    entry
}

private fun decodeRealPcmWaveform(filePath: String, barCount: Int): List<Float>? {
    val file = File(filePath)
    if (!file.exists() || file.length() <= 0L) return null
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    return try {
        extractor.setDataSource(file.absolutePath)
        var audioTrack = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
            if (mime.startsWith("audio/")) {
                audioTrack = i
                format = fmt
                break
            }
        }
        if (audioTrack < 0 || format == null) return null
        val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
        extractor.selectTrack(audioTrack)

        val amplitudes = ArrayList<Float>(256)
        codec = MediaCodec.createDecoderByType(mime)
        codec.configure(format, null, null, 0)
        codec.start()

        val info = MediaCodec.BufferInfo()
        var sawInputEOS = false
        var sawOutputEOS = false
        var chunksDecoded = 0
        val maxChunks = 600 // Cap work for very long audio files

        while (!sawOutputEOS && chunksDecoded < maxChunks) {
            if (!sawInputEOS) {
                val inIdx = codec.dequeueInputBuffer(8_000L)
                if (inIdx >= 0) {
                    val inBuf = codec.getInputBuffer(inIdx)
                    val sampleSize = if (inBuf != null) extractor.readSampleData(inBuf, 0) else -1
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        sawInputEOS = true
                    } else {
                        val pts = extractor.sampleTime
                        codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                        extractor.advance()
                    }
                }
            }

            val outIdx = codec.dequeueOutputBuffer(info, 8_000L)
            if (outIdx >= 0) {
                val outBuf = codec.getOutputBuffer(outIdx)
                if (outBuf != null && info.size > 1) {
                    outBuf.position(info.offset)
                    outBuf.limit(info.offset + info.size)
                    val shortBuf = outBuf.slice().order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                    val count = shortBuf.remaining()
                    if (count > 0) {
                        var sumSq = 0.0
                        val step = (count / 64).coerceAtLeast(1)
                        var sampled = 0
                        var j = 0
                        while (j < count) {
                            val s = shortBuf.get(j).toDouble() / 32768.0
                            sumSq += s * s
                            sampled++
                            j += step
                        }
                        val rms = if (sampled > 0) sqrt(sumSq / sampled).toFloat() else 0f
                        amplitudes.add(rms)
                    }
                }
                codec.releaseOutputBuffer(outIdx, false)
                chunksDecoded++
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    sawOutputEOS = true
                }
            } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && sawInputEOS) {
                break
            }
        }

        if (amplitudes.size < 4) return null
        val peak = amplitudes.maxOrNull()?.coerceAtLeast(0.02f) ?: 0.02f
        val bars = ArrayList<Float>(barCount)
        for (b in 0 until barCount) {
            val start = (b * amplitudes.size) / barCount
            val end = (((b + 1) * amplitudes.size) / barCount).coerceAtLeast(start + 1).coerceAtMost(amplitudes.size)
            var bucketMax = 0f
            for (k in start until end) {
                if (amplitudes[k] > bucketMax) bucketMax = amplitudes[k]
            }
            // Apply mild sqrt curve so quiet speech is still legible while loud peaks clearly stand out
            val norm = sqrt((bucketMax / peak).coerceIn(0f, 1f).toDouble()).toFloat()
            bars.add((0.14f + norm * 0.86f).coerceIn(0.14f, 1f))
        }
        bars
    } catch (_: Exception) {
        null
    } finally {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor.release() }
    }
}

private fun parseWaWaveformOrFallback(raw: String, seedKey: String, barCount: Int = 28): List<Float> {
    val parsed = raw.split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it >= 0 }
    if (parsed.size >= 8) {
        val maxVal = parsed.maxOrNull()?.coerceAtLeast(10) ?: 100
        val out = ArrayList<Float>(barCount)
        for (i in 0 until barCount) {
            val idx = ((i.toFloat() / barCount.toFloat()) * parsed.size).toInt().coerceIn(0, parsed.lastIndex)
            val norm = (parsed[idx].toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
            out.add((0.14f + norm * 0.86f).coerceIn(0.14f, 1f))
        }
        return out
    }
    var h = seedKey.hashCode()
    return List(barCount) { idx ->
        h = (h * 1103515245 + 12345)
        val rnd = (abs(h) % 60) / 100f
        val envelope = 0.25f + 0.75f * kotlin.math.sin((idx + 1).toFloat() / (barCount + 1).toFloat() * Math.PI).toFloat()
        (0.16f + rnd * envelope).coerceIn(0.16f, 0.92f)
    }
}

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
                    this@NyxAudioPlayerState.isPlaying = false
                } else {
                    mp.start()
                    this@NyxAudioPlayerState.isPlaying = true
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
            val mp = MediaPlayer()
            mp.setDataSource(file.absolutePath)
            mp.setOnPreparedListener { ready ->
                durationMs = ready.duration.coerceAtLeast(1)
                currentPosMs = 0
                ready.start()
                this@NyxAudioPlayerState.isPlaying = true
            }
            mp.setOnCompletionListener {
                this@NyxAudioPlayerState.isPlaying = false
                currentPosMs = 0
                runCatching { mp.seekTo(0) }
            }
            mp.setOnErrorListener { _, _, _ ->
                stop()
                onError("Format audio tidak didukung")
                true
            }
            mp.prepareAsync()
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
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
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
            delay(25L) // 40fps smooth lockstep waveform sweep
        }
    }
    DisposableEffect(state) {
        onDispose { state.stop() }
    }
    return state
}

/**
 * WhatsApp-style Audio / Voice Note (VN) message bubble with:
 * - Real decoded PCM amplitude waveform matching actual voice loudness
 * - Exact file duration synced between idle display and active playback
 * - Smooth 40fps lockstep progress sweep + tap-to-seek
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
    val hasFile = msg.mediaPath.isNotBlank() && File(msg.mediaPath).exists()

    var analyzed by remember(msg.mediaPath) {
        mutableStateOf(
            if (hasFile) audioAnalysisCache[msg.mediaPath] else null
        )
    }

    LaunchedEffect(msg.mediaPath, hasFile) {
        if (hasFile && analyzed == null) {
            analyzed = analyzeAudioFile(
                filePath = msg.mediaPath,
                waWaveformRaw = msg.audioWaveform,
                fallbackSec = msg.audioDuration,
                barCount = 28
            )
        }
    }

    val bars = remember(analyzed, msg.id, msg.audioWaveform) {
        analyzed?.bars ?: parseWaWaveformOrFallback(msg.audioWaveform, msg.id, 28)
    }

    val effectiveDurationMs = when {
        isActive && audioState.durationMs > 0 -> audioState.durationMs
        analyzed != null && analyzed!!.durationMs > 0 -> analyzed!!.durationMs
        msg.audioDuration > 0 -> msg.audioDuration * 1000
        else -> 0
    }

    val progressFraction = if (isActive && effectiveDurationMs > 0) {
        (audioState.currentPosMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val timeLabel = when {
        isActive && (isPlayingThis || audioState.currentPosMs > 0) -> {
            val curSec = (audioState.currentPosMs / 1000.0).roundToInt().coerceAtMost(
                (effectiveDurationMs / 1000.0).roundToInt().coerceAtLeast(1)
            )
            formatAudioDuration(curSec)
        }
        effectiveDurationMs > 0 -> {
            val totalSec = (effectiveDurationMs / 1000.0).roundToInt().coerceAtLeast(1)
            formatAudioDuration(totalSec)
        }
        else -> if (msg.isPtt) "VN" else "Audio"
    }

    val shape = when {
        msg.isDeleted -> RoundedCornerShape(topStart = 4.dp, topEnd = 14.dp, bottomEnd = 14.dp, bottomStart = 4.dp)
        msg.isFromMe -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 4.dp, bottomStart = 16.dp)
        else -> RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomEnd = 16.dp, bottomStart = 4.dp)
    }
    val bg = when {
        msg.isDeleted -> c.surface
        msg.isFromMe -> c.bubbleOutgoing
        else -> c.bubbleIncoming
    }
    val stroke = when {
        msg.isDeleted -> c.divider
        msg.isFromMe || msg.isViewOnce -> c.accentBorder
        else -> c.divider
    }
    val crimson = c.danger
    val activeBarColor = c.accent
    val inactiveBarColor = c.textMuted.copy(alpha = 0.34f)

    Column(
        modifier = Modifier
            .width(248.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, stroke, shape)
            .then(
                if (msg.isDeleted) {
                    Modifier.drawBehind {
                        drawRect(
                            color = crimson,
                            topLeft = Offset.Zero,
                            size = Size(3.dp.toPx(), size.height)
                        )
                    }
                } else Modifier
            )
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
                    val exactPos = progressFraction * count
                    for (i in 0 until count) {
                        val amp = bars[i]
                        val bh = (maxH * amp).coerceAtLeast(4.dp.toPx())
                        val x = i * (barW + gap)
                        val y = (maxH - bh) / 2f
                        val col = if (isActive && i.toFloat() < exactPos) {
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (msg.isDeleted) {
                            Text(
                                text = "Dihapus ·",
                                color = c.danger,
                                fontFamily = NyxMonoFontFamily,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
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
}
