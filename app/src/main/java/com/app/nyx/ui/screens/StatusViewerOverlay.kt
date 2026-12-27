package com.app.nyx.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.app.nyx.R
import com.app.nyx.data.WaStatusGroup
import com.app.nyx.data.saveStatusToGallery
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val PHOTO_STATUS_DURATION_MS = 5000L
private const val VIDEO_DOWNLOAD_WAIT_MS = 8000L
private const val VIDEO_ERROR_FALLBACK_MS = 2500L
private const val HOLD_PAUSE_DELAY_MS = 190L

/**
 * Clean Flat Horizontal Status Viewer (Nyx Mode, vc86):
 * - Smooth horizontal slide swipe via HorizontalPager (NO 3D cube, zero clipping/seams)
 * - Stable slide navigation (tap right 65% -> next slide / next person; tap left 35% -> prev slide / prev person)
 * - Hold-to-pause (>190ms) cleanly suppresses accidental tap-skip on release
 * - Separating isCurrentPage from isPagerScrolling prevents micro-touch progress resets
 * - Media3 ExoPlayer with texture_view, non-intercepting touch layer, and zero-hang error/end recovery
 */
@Composable
fun StatusViewerOverlay(
    groups: List<WaStatusGroup>,
    initialGroupIndex: Int,
    onDismiss: () -> Unit
) {
    if (groups.isEmpty()) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    val safeInitial = initialGroupIndex.coerceIn(0, groups.lastIndex)
    val pagerState = rememberPagerState(
        initialPage = safeInitial,
        pageCount = { groups.size }
    )
    val pagerScope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0B))
            .clipToBounds()
    ) {
        HorizontalPager(
            state = pagerState,
            key = { idx -> groups.getOrNull(idx)?.senderJid ?: "status_$idx" },
            beyondViewportPageCount = 1,
            pageSpacing = 0.dp,
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) { pageIndex ->
            val group = groups.getOrNull(pageIndex) ?: return@HorizontalPager
            val isCurrentPage = pagerState.currentPage == pageIndex
            val isPagerScrolling = pagerState.isScrollInProgress

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds()
            ) {
                StatusGroupPage(
                    group = group,
                    isCurrentPage = isCurrentPage,
                    isPagerScrolling = isPagerScrolling,
                    hasPrevGroup = pageIndex > 0,
                    onGoPrevGroup = {
                        if (pageIndex > 0) {
                            pagerScope.launch {
                                pagerState.animateScrollToPage(pageIndex - 1)
                            }
                        }
                    },
                    onGoNextGroup = {
                        if (pageIndex < groups.lastIndex) {
                            pagerScope.launch {
                                pagerState.animateScrollToPage(pageIndex + 1)
                            }
                        } else {
                            onDismiss()
                        }
                    },
                    onDismiss = onDismiss
                )
            }
        }
    }
}

@Composable
private fun StatusGroupPage(
    group: WaStatusGroup,
    isCurrentPage: Boolean,
    isPagerScrolling: Boolean,
    hasPrevGroup: Boolean,
    onGoPrevGroup: () -> Unit,
    onGoNextGroup: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = group.items
    if (items.isEmpty()) return

    var currentIndex by remember(group.senderJid) { mutableIntStateOf(0) }
    var anchoredItemId by remember(group.senderJid) { mutableStateOf(items.first().id) }

    // Keep current slide anchored by item ID if background refresh inserts/expires items in the same group
    LaunchedEffect(items) {
        val foundIdx = items.indexOfFirst { it.id == anchoredItemId }
        if (foundIdx >= 0 && foundIdx != currentIndex) {
            currentIndex = foundIdx
        } else if (currentIndex > items.lastIndex) {
            currentIndex = items.lastIndex.coerceAtLeast(0)
            anchoredItemId = items[currentIndex].id
        }
    }

    val safeIndex = currentIndex.coerceIn(0, items.lastIndex)
    val item = items[safeIndex]
    var savedIds by remember(group.senderJid) { mutableStateOf(setOf<String>()) }
    val isSaved = item.id in savedIds

    var currentProgress by remember(group.senderJid, safeIndex, item.id) { mutableFloatStateOf(0f) }
    var isPaused by remember(group.senderJid, safeIndex, item.id) { mutableStateOf(false) }
    var restartNonce by remember(group.senderJid, safeIndex, item.id) { mutableIntStateOf(0) }

    val mediaFile = remember(item.mediaPath) {
        if (item.mediaPath.isNotBlank()) File(item.mediaPath) else null
    }
    val hasFile = mediaFile != null && mediaFile.exists() && mediaFile.length() > 0L
    val isThumbOnly = item.mediaPath.endsWith("_thumb.jpg")
    val isVideoReady = item.mediaType == "video" && hasFile && !isThumbOnly
    val isVideoDownloading = item.mediaType == "video" && (!hasFile || isThumbOnly)
    val isImageDownloading = item.mediaType == "image" && (!hasFile || isThumbOnly)

    val latestItems by rememberUpdatedState(items)
    val latestSafeIndex by rememberUpdatedState(safeIndex)
    val latestItemId by rememberUpdatedState(item.id)
    val latestHasPrevGroup by rememberUpdatedState(hasPrevGroup)
    val latestGoPrevGroup by rememberUpdatedState(onGoPrevGroup)
    val latestGoNextGroup by rememberUpdatedState(onGoNextGroup)
    val latestIsPaused by rememberUpdatedState(isPaused)
    val latestIsCurrentPage by rememberUpdatedState(isCurrentPage)
    val latestIsPagerScrolling by rememberUpdatedState(isPagerScrolling)

    fun goNextSlide() {
        val list = latestItems
        val idx = latestSafeIndex
        isPaused = false
        if (idx < list.lastIndex) {
            val nextIdx = idx + 1
            currentIndex = nextIdx
            anchoredItemId = list[nextIdx].id
        } else {
            latestGoNextGroup()
        }
    }

    fun goPrevSlide() {
        val list = latestItems
        val idx = latestSafeIndex
        isPaused = false
        when {
            idx > 0 -> {
                val prevIdx = idx - 1
                currentIndex = prevIdx
                anchoredItemId = list[prevIdx].id
            }
            latestHasPrevGroup -> {
                latestGoPrevGroup()
            }
            else -> {
                currentProgress = 0f
                restartNonce++
            }
        }
    }

    val latestGoNextSlide by rememberUpdatedState(::goNextSlide)
    val latestGoPrevSlide by rememberUpdatedState(::goPrevSlide)

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            isPaused = false
        }
    }

    // Progress driver for Photo / Text / Downloading-Video statuses (Video uses real ExoPlayer progress).
    // Keyed on isCurrentPage (NOT isPagerScrolling) so micro horizontal touch jitter pauses instead of resetting to 0%.
    LaunchedEffect(group.senderJid, safeIndex, item.id, isVideoReady, isCurrentPage, restartNonce) {
        if (!isCurrentPage) return@LaunchedEffect
        val slideIndex = safeIndex
        val slideId = item.id
        currentProgress = 0f
        if (!isVideoReady) {
            val targetDuration = if (isVideoDownloading) VIDEO_DOWNLOAD_WAIT_MS else PHOTO_STATUS_DURATION_MS
            var elapsed = 0L
            val tickMs = 32L
            while (elapsed < targetDuration) {
                delay(tickMs)
                if (latestIsCurrentPage && !latestIsPaused && !latestIsPagerScrolling) {
                    elapsed += tickMs
                    currentProgress = (elapsed.toFloat() / targetDuration.toFloat()).coerceIn(0f, 1f)
                }
            }
            if (latestIsCurrentPage && latestSafeIndex == slideIndex && latestItemId == slideId) {
                latestGoNextSlide()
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

        // 2. DEDICATED CENTER STAGE (full-width touch wrapper so edge taps never miss)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF111113))
                    .border(1.dp, Color(0x14EDEDED), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                val slideIndex = safeIndex
                val slideId = item.id

                when {
                    isVideoReady && mediaFile != null -> {
                        key(slideId, item.mediaPath, slideIndex) {
                            StatusExoVideoPlayer(
                                videoFile = mediaFile,
                                isPlaying = isCurrentPage && !isPagerScrolling && !isPaused,
                                restartNonce = restartNonce,
                                onProgress = { ratio ->
                                    if (latestSafeIndex == slideIndex && latestItemId == slideId) {
                                        currentProgress = ratio
                                    }
                                },
                                onCompleted = {
                                    if (latestIsCurrentPage && latestSafeIndex == slideIndex && latestItemId == slideId) {
                                        currentProgress = 1f
                                        latestGoNextSlide()
                                    }
                                }
                            )
                        }
                    }
                    (item.mediaType == "image" || isVideoDownloading) && hasFile && mediaFile != null -> {
                        val imgRequest = remember(item.mediaPath) {
                            ImageRequest.Builder(context)
                                .data(mediaFile)
                                .memoryCacheKey(item.mediaPath)
                                .diskCacheKey(item.mediaPath)
                                .build()
                        }
                        AsyncImage(
                            model = imgRequest,
                            contentDescription = if (item.mediaType == "video") "Preview Video" else "Status Foto",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (isVideoDownloading || isImageDownloading) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(Color(0xCC111114))
                                    .border(1.dp, Color(0x26EDEDED), RoundedCornerShape(20.dp))
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = Color(0xFFEDEDED),
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isVideoDownloading) "Mengunduh video..." else "Memuat foto HD...",
                                    color = Color(0xFFEDEDED),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                    item.mediaType == "image" || item.mediaType == "video" -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFF9D7BFF),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = if (item.mediaType == "video") "Mengunduh video..." else "Memuat foto...",
                                color = Color(0xFFA1A1A6),
                                fontSize = 13.sp
                            )
                        }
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
            }

            // Cooperative edge-to-edge tap & hold-pause layer keyed ONLY on group.senderJid
            // so rapid tap-right / tap-left never cancels mid-gesture, and hold-to-pause never triggers onTap.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(group.senderJid) {
                        var suppressNextTap = false
                        detectTapGestures(
                            onPress = {
                                suppressNextTap = false
                                val holdJob = scope.launch {
                                    delay(HOLD_PAUSE_DELAY_MS)
                                    suppressNextTap = true
                                    isPaused = true
                                }
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    holdJob.cancel()
                                    if (isPaused) isPaused = false
                                }
                            },
                            onTap = { offset ->
                                if (suppressNextTap) {
                                    suppressNextTap = false
                                    return@detectTapGestures
                                }
                                if (latestIsPagerScrolling) return@detectTapGestures
                                if (offset.x < size.width * 0.35f) {
                                    latestGoPrevSlide()
                                } else {
                                    latestGoNextSlide()
                                }
                            }
                        )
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
            val canSaveMedia = !isMedia || (hasFile && !isThumbOnly)
            Box(
                modifier = Modifier
                    .height(42.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when {
                            isSaved -> Color(0xFF1F2D25)
                            !canSaveMedia -> Color(0xFF232326)
                            else -> Color(0xFFEDEDED)
                        }
                    )
                    .border(
                        1.dp,
                        if (isSaved) Color(0xFF4CC38A) else Color.Transparent,
                        RoundedCornerShape(11.dp)
                    )
                    .bouncyClickable(scaleDown = 0.96f) {
                        if (isMedia) {
                            if (!canSaveMedia) {
                                Toast.makeText(context, "Media sedang diunduh, tunggu sebentar...", Toast.LENGTH_SHORT).show()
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
                        tint = when {
                            isSaved -> Color(0xFF4CC38A)
                            !canSaveMedia -> Color(0xFF85858B)
                            else -> Color(0xFF0F0F10)
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when {
                            isSaved && isMedia -> "Tersimpan"
                            isSaved -> "Disalin"
                            !canSaveMedia -> "Mengunduh..."
                            isMedia -> "Simpan $mediaTypeLabel"
                            else -> "Salin Teks"
                        },
                        color = when {
                            isSaved -> Color(0xFF4CC38A)
                            !canSaveMedia -> Color(0xFF85858B)
                            else -> Color(0xFF0F0F10)
                        },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Media3 ExoPlayer video renderer (texture_view) for StatusViewerOverlay:
 * - Supports all WhatsApp video codecs/profiles/rotations without MediaPlayer/VideoView errors
 * - Non-clickable / non-focusable PlayerView so Compose tap-left/tap-right & hold-pause always work
 * - Single-fire onCompleted guard, clean STATE_ENDED replay recovery, and 2.5s auto-advance on error
 */
@OptIn(UnstableApi::class)
@Composable
private fun StatusExoVideoPlayer(
    videoFile: File,
    isPlaying: Boolean,
    restartNonce: Int,
    onProgress: (Float) -> Unit,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnCompleted by rememberUpdatedState(onCompleted)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    var firstFrameReady by remember(videoFile.absolutePath) { mutableStateOf(false) }
    var playbackError by remember(videoFile.absolutePath) { mutableStateOf(false) }
    var completedFired by remember(videoFile.absolutePath) { mutableStateOf(false) }

    val exoPlayer = remember(videoFile.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = isPlaying
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameReady = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && !completedFired && latestIsPlaying) {
                    completedFired = true
                    latestOnCompleted()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(isPlaying, exoPlayer) {
        if (isPlaying) {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                completedFired = false
                exoPlayer.seekTo(0L)
            } else if (exoPlayer.playbackState == Player.STATE_IDLE && !playbackError) {
                completedFired = false
                exoPlayer.prepare()
            }
        }
        exoPlayer.playWhenReady = isPlaying
    }

    LaunchedEffect(restartNonce, exoPlayer) {
        if (restartNonce > 0) {
            completedFired = false
            playbackError = false
            exoPlayer.seekTo(0L)
            if (exoPlayer.playbackState == Player.STATE_IDLE) {
                exoPlayer.prepare()
            }
            exoPlayer.playWhenReady = isPlaying
        }
    }

    // Fallback auto-advance if video fails to decode so the viewer never gets permanently stuck
    LaunchedEffect(playbackError, isPlaying, exoPlayer) {
        if (playbackError && isPlaying && !completedFired) {
            var elapsed = 0L
            val tickMs = 50L
            while (elapsed < VIDEO_ERROR_FALLBACK_MS) {
                delay(tickMs)
                if (latestIsPlaying) {
                    elapsed += tickMs
                    latestOnProgress((elapsed.toFloat() / VIDEO_ERROR_FALLBACK_MS.toFloat()).coerceIn(0f, 1f))
                }
            }
            if (latestIsPlaying && !completedFired) {
                completedFired = true
                latestOnCompleted()
            }
        }
    }

    // Real-time progress polling from ExoPlayer
    LaunchedEffect(isPlaying, playbackError, exoPlayer) {
        if (!isPlaying || playbackError) return@LaunchedEffect
        while (true) {
            delay(40L)
            val dur = exoPlayer.duration
            val pos = exoPlayer.currentPosition
            if (dur > 0L) {
                latestOnProgress((pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f))
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                val pv = LayoutInflater.from(ctx)
                    .inflate(R.layout.nyx_exo_texture_player, null, false) as PlayerView
                pv.useController = false
                pv.isClickable = false
                pv.isFocusable = false
                pv.isFocusableInTouchMode = false
                pv.setOnTouchListener { _, _ -> false }
                pv.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                pv.player = exoPlayer
                pv
            },
            update = { pv ->
                if (pv.player !== exoPlayer) {
                    pv.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (!firstFrameReady && !playbackError) {
            AsyncImage(
                model = videoFile,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        if (playbackError) {
            Text(
                text = "Video tidak dapat diputar",
                color = Color(0xFFA1A1A6),
                fontSize = 13.sp
            )
        }
    }
}
