package com.app.nyx.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.app.nyx.data.WaStatusGroup
import com.app.nyx.data.saveStatusToGallery
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private const val PHOTO_STATUS_DURATION_MS = 5000L
private const val HOLD_PAUSE_DELAY_MS = 190L

/**
 * Status Viewer (Nyx Mode, vc77):
 * - Tap right (65%) -> next slide of current person (advances to next person if on last slide)
 * - Tap left (35%) -> previous slide of current person (restarts slide 0 from beginning, never jumps person!)
 * - Swipe left -> next person's status
 * - Swipe right -> previous person's status
 * - Press & hold (> 190ms) -> pause timer & video without stalling quick taps
 * - Keyed VideoView per slide id so consecutive video slides never freeze or drop playback
 */
@Composable
fun StatusViewerOverlay(
    group: WaStatusGroup,
    startAtEnd: Boolean = false,
    onNextGroup: (() -> Unit)? = null,
    onPrevGroup: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = group.items
    if (items.isEmpty()) {
        onDismiss()
        return
    }

    var currentIndex by remember(group.senderJid, startAtEnd) {
        mutableIntStateOf(if (startAtEnd) items.lastIndex else 0)
    }
    val safeIndex = currentIndex.coerceIn(0, items.lastIndex)
    val item = items[safeIndex]
    var savedIds by remember(group.senderJid) { mutableStateOf(setOf<String>()) }
    val isSaved = item.id in savedIds

    var currentProgress by remember(group.senderJid, safeIndex, item.id) { mutableFloatStateOf(0f) }
    var isPaused by remember(group.senderJid, safeIndex, item.id) { mutableStateOf(false) }
    var isVideoPrepared by remember(group.senderJid, safeIndex, item.id) { mutableStateOf(false) }
    var restartNonce by remember(group.senderJid, safeIndex, item.id) { mutableIntStateOf(0) }
    var videoViewRef by remember(group.senderJid, safeIndex, item.id) { mutableStateOf<VideoView?>(null) }

    val hasFile = item.mediaPath.isNotBlank() && File(item.mediaPath).exists()
    val isThumbOnly = item.mediaPath.endsWith("_thumb.jpg")
    val isVideo = item.mediaType == "video" && hasFile && !isThumbOnly

    fun goNextSlide() {
        if (safeIndex < items.lastIndex) {
            currentIndex = safeIndex + 1
        } else if (onNextGroup != null) {
            onNextGroup()
        } else {
            onDismiss()
        }
    }

    fun goPrevSlide() {
        if (safeIndex > 0) {
            currentIndex = safeIndex - 1
        } else {
            // Stay on first slide of this person and restart from 0 (use swipe right to switch person)
            currentProgress = 0f
            restartNonce++
            runCatching {
                videoViewRef?.let { vv ->
                    if (isVideoPrepared) {
                        vv.seekTo(0)
                        if (!vv.isPlaying && !isPaused) vv.start()
                    }
                }
            }
        }
    }

    fun goNextPerson() {
        if (onNextGroup != null) onNextGroup() else onDismiss()
    }

    fun goPrevPerson() {
        if (onPrevGroup != null) {
            onPrevGroup()
        } else {
            // Already on first person: restart current slide
            currentProgress = 0f
            restartNonce++
            runCatching {
                videoViewRef?.let { vv ->
                    if (isVideoPrepared) {
                        vv.seekTo(0)
                        if (!vv.isPlaying && !isPaused) vv.start()
                    }
                }
            }
        }
    }

    val latestGoNextSlide by rememberUpdatedState(::goNextSlide)
    val latestGoPrevSlide by rememberUpdatedState(::goPrevSlide)
    val latestGoNextPerson by rememberUpdatedState(::goNextPerson)
    val latestGoPrevPerson by rememberUpdatedState(::goPrevPerson)
    val latestIsPaused by rememberUpdatedState(isPaused)

    // Pause / resume active VideoView only after prepared so quick taps never corrupt playback
    LaunchedEffect(isPaused, isVideoPrepared, videoViewRef) {
        val vv = videoViewRef ?: return@LaunchedEffect
        if (!isVideoPrepared) return@LaunchedEffect
        runCatching {
            if (isPaused) {
                if (vv.isPlaying) vv.pause()
            } else {
                if (!vv.isPlaying) vv.start()
            }
        }
    }

    // Live progress driver: 5s smooth timer for Foto & Teks, real playback ratio for Video
    LaunchedEffect(group.senderJid, safeIndex, item.id, isVideo, restartNonce) {
        currentProgress = 0f
        if (!isVideo) {
            var elapsed = 0L
            val tickMs = 32L
            while (elapsed < PHOTO_STATUS_DURATION_MS) {
                delay(tickMs)
                if (!latestIsPaused) {
                    elapsed += tickMs
                    currentProgress = (elapsed.toFloat() / PHOTO_STATUS_DURATION_MS.toFloat()).coerceIn(0f, 1f)
                }
            }
            latestGoNextSlide()
        } else {
            while (true) {
                delay(50L)
                val vv = videoViewRef
                if (vv != null && isVideoPrepared && !latestIsPaused) {
                    val dur = runCatching { vv.duration }.getOrDefault(0)
                    val pos = runCatching { vv.currentPosition }.getOrDefault(0)
                    if (dur > 0) {
                        currentProgress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    }
                }
            }
        }
    }

    val mediaTypeLabel = when (item.mediaType) {
        "image" -> "Foto"
        "video" -> "Video"
        else -> "Teks"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0B))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. DEDICATED TOP BAR
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items.forEachIndexed { idx, _ ->
                    val fillFraction = when {
                        idx < safeIndex -> 1f
                        idx == safeIndex -> currentProgress.coerceIn(0f, 1f)
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(Color(0x33EDEDED))
                    ) {
                        if (fillFraction > 0f) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fillFraction)
                                    .background(Color(0xFFEDEDED))
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF232326))
                        .border(1.dp, Color(0x24EDEDED), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (group.avatarPath.isNotBlank() && File(group.avatarPath).exists()) {
                        AsyncImage(
                            model = File(group.avatarPath),
                            contentDescription = group.senderName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = group.senderName.take(2).uppercase(),
                            color = Color(0xFFEDEDED),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group.senderName,
                        color = Color(0xFFEDEDED),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF9D7BFF))
                        )
                        Text(
                            text = if (isPaused) {
                                "$mediaTypeLabel · Dijeda · Nyx Mode"
                            } else {
                                "$mediaTypeLabel · ${formatChatTime(item.timestamp)} · Nyx Mode"
                            },
                            color = Color(0xFFA1A1A6),
                            fontFamily = NyxMonoFontFamily,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF19191B))
                        .border(1.dp, Color(0x24EDEDED), RoundedCornerShape(10.dp))
                        .bouncyClickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Close,
                        contentDescription = "Tutup",
                        tint = Color(0xFFEDEDED),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        // 2. DEDICATED CENTER STAGE
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF111113))
                .border(1.dp, Color(0x14EDEDED), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center
        ) {
            when {
                (item.mediaType == "image" || (item.mediaType == "video" && isThumbOnly)) && hasFile -> {
                    AsyncImage(
                        model = File(item.mediaPath),
                        contentDescription = if (item.mediaType == "video") "Preview Video" else "Status Foto",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                isVideo -> {
                    // Instant first-frame thumbnail under VideoView so zero black flash on slide transition
                    AsyncImage(
                        model = File(item.mediaPath),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    key(group.senderJid, item.id) {
                        DisposableEffect(item.id) {
                            onDispose {
                                runCatching { videoViewRef?.stopPlayback() }
                                videoViewRef = null
                                isVideoPrepared = false
                            }
                        }
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    isClickable = false
                                    isFocusable = false
                                    setOnTouchListener { _, _ -> false }
                                    videoViewRef = this
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = false
                                        isVideoPrepared = true
                                        if (!latestIsPaused) {
                                            runCatching { start() }
                                        }
                                    }
                                    setOnCompletionListener {
                                        currentProgress = 1f
                                        latestGoNextSlide()
                                    }
                                    setOnErrorListener { _, _, _ ->
                                        isVideoPrepared = false
                                        true
                                    }
                                    setVideoURI(Uri.fromFile(File(item.mediaPath)))
                                }
                            },
                            update = { vv ->
                                videoViewRef = vv
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                item.mediaType == "image" || item.mediaType == "video" -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF111113))
                    )
                }
                else -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xFF1B1629))
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = item.text.ifBlank { "Status tanpa teks" },
                            color = Color(0xFFEDEDED),
                            fontSize = 20.sp,
                            lineHeight = 29.sp,
                            textAlign = TextAlign.Center,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom gradient scrim caption overlay for photo & video statuses
            if (item.mediaType != "text" && item.text.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xB8000000),
                                    Color(0xE6000000)
                                )
                            )
                        )
                        .padding(start = 18.dp, end = 18.dp, top = 34.dp, bottom = 16.dp)
                ) {
                    Text(
                        text = item.text,
                        color = Color(0xFFFAFAFC),
                        fontSize = 14.5.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Topmost transparent gesture layer:
            // - Swipe Left -> next person
            // - Swipe Right -> previous person
            // - Tap Left (35%) -> prev slide (never jumps person)
            // - Tap Right (65%) -> next slide
            // - Hold (> 190ms) -> pause timer & video
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        val tapSlopPx = viewConfiguration.touchSlop * 2.2f
                        val swipeThresholdPx = 56.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val downPos = down.position
                            val downTime = down.uptimeMillis
                            var upPos = downPos
                            var upTime = downTime
                            var released = false
                            var didHoldPause = false
                            var movedBeyondTap = false

                            val pauseJob: Job = scope.launch {
                                delay(HOLD_PAUSE_DELAY_MS)
                                if (!movedBeyondTap) {
                                    didHoldPause = true
                                    isPaused = true
                                }
                            }

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break
                                    val curDx = change.position.x - downPos.x
                                    val curDy = change.position.y - downPos.y
                                    if (!movedBeyondTap && (curDx * curDx + curDy * curDy) > tapSlopPx * tapSlopPx) {
                                        movedBeyondTap = true
                                        pauseJob.cancel()
                                    }
                                    if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                        upPos = change.position
                                        upTime = change.uptimeMillis
                                        released = true
                                        change.consume()
                                        break
                                    }
                                }
                            } finally {
                                pauseJob.cancel()
                                if (isPaused) isPaused = false
                            }

                            if (released) {
                                val dx = upPos.x - downPos.x
                                val dy = upPos.y - downPos.y
                                val absDx = abs(dx)
                                val absDy = abs(dy)
                                val pressDuration = upTime - downTime

                                when {
                                    // Horizontal swipe between people
                                    absDx >= swipeThresholdPx && absDx > absDy * 1.15f -> {
                                        if (dx < 0f) {
                                            latestGoNextPerson()
                                        } else {
                                            latestGoPrevPerson()
                                        }
                                    }
                                    // Quick tap (not a hold-pause and not a drag)
                                    !didHoldPause && pressDuration < 320L && (dx * dx + dy * dy) <= tapSlopPx * tapSlopPx -> {
                                        if (upPos.x < size.width * 0.35f) {
                                            latestGoPrevSlide()
                                        } else {
                                            latestGoNextSlide()
                                        }
                                    }
                                }
                            }
                        }
                    }
            )
        }

        // 3. DEDICATED BOTTOM ACTION BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${safeIndex + 1} / ${items.size}",
                color = Color(0xFF85858B),
                fontFamily = NyxMonoFontFamily,
                fontSize = 12.sp
            )

            val isMedia = item.mediaType == "image" || item.mediaType == "video"
            Box(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isSaved) Color(0xFF1F2D25) else Color(0xFFEDEDED))
                    .border(
                        1.dp,
                        if (isSaved) Color(0xFF4CC38A) else Color.Transparent,
                        RoundedCornerShape(11.dp)
                    )
                    .bouncyClickable(scaleDown = 0.96f) {
                        if (isMedia) {
                            if (item.mediaPath.isBlank()) {
                                Toast.makeText(context, "File media belum tersedia", Toast.LENGTH_SHORT).show()
                                return@bouncyClickable
                            }
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    saveStatusToGallery(context, item.mediaPath, item.mediaType)
                                }
                                res.onSuccess {
                                    savedIds = savedIds + item.id
                                    Toast.makeText(context, "Tersimpan di Galeri (NYX)", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                                }
                            }
                        } else {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Status Teks", item.text))
                            savedIds = savedIds + item.id
                            Toast.makeText(context, "Teks status disalin", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isSaved) NyxIcons.Check else if (isMedia) NyxIcons.Download else NyxIcons.Copy,
                        contentDescription = null,
                        tint = if (isSaved) Color(0xFF4CC38A) else Color(0xFF0F0F10),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when {
                            isSaved && isMedia -> "Tersimpan"
                            isSaved -> "Disalin"
                            isMedia -> "Simpan $mediaTypeLabel"
                            else -> "Salin Teks"
                        },
                        color = if (isSaved) Color(0xFF4CC38A) else Color(0xFF0F0F10),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
