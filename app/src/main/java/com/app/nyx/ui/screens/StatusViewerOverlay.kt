package com.app.nyx.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.net.Uri
import android.view.Surface
import android.view.TextureView
import android.widget.Toast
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

private const val PHOTO_STATUS_DURATION_MS = 5000L
private const val HOLD_PAUSE_DELAY_MS = 190L

/**
 * WhatsApp-Style Status Viewer (Nyx Mode, vc83):
 * - True HorizontalPager across ALL status groups (leftmost -> rightmost, never gets stuck!)
 * - 120fps WhatsApp 3D-cube hinge + depth scale transition on swipe left/right
 * - Hardware-accelerated TextureView + MediaPlayer for real video playback (clips cleanly inside pager)
 * - Graceful "Mengunduh video..." pill when a video status is still downloading (auto-upgrades to video)
 * - Tap right (65%) -> next slide / next person; Tap left (35%) -> prev slide; Hold (>190ms) -> pause
 */
@Composable
fun StatusViewerOverlay(
    groups: List<WaStatusGroup>,
    initialGroupIndex: Int,
    onDismiss: () -> Unit
) {
    if (groups.isEmpty()) {
        onDismiss()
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
    ) {
        HorizontalPager(
            state = pagerState,
            key = { idx -> groups.getOrNull(idx)?.senderJid ?: "status_$idx" },
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize()
        ) { pageIndex ->
            val group = groups.getOrNull(pageIndex) ?: return@HorizontalPager
            val isActivePage = pagerState.currentPage == pageIndex && !pagerState.isScrollInProgress

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pageOffset = (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                        val clamped = pageOffset.coerceIn(-1f, 1f)
                        cameraDistance = 14f * density
                        transformOrigin = TransformOrigin(
                            pivotFractionX = if (clamped < 0f) 1f else 0f,
                            pivotFractionY = 0.5f
                        )
                        rotationY = -clamped * 24f
                        val scale = 1f - (abs(clamped) * 0.06f)
                        scaleX = scale
                        scaleY = scale
                        alpha = (1f - abs(clamped) * 0.35f).coerceIn(0.4f, 1f)
                    }
            ) {
                StatusGroupPage(
                    group = group,
                    isActivePage = isActivePage,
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
    isActivePage: Boolean,
    onGoNextGroup: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val items = group.items
    if (items.isEmpty()) return

    var currentIndex by remember(group.senderJid) { mutableIntStateOf(0) }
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

    val latestGoNextGroup by rememberUpdatedState(onGoNextGroup)
    val latestIsPaused by rememberUpdatedState(isPaused)
    val latestIsActive by rememberUpdatedState(isActivePage)

    fun goNextSlide() {
        if (safeIndex < items.lastIndex) {
            currentIndex = safeIndex + 1
        } else {
            latestGoNextGroup()
        }
    }

    fun goPrevSlide() {
        if (safeIndex > 0) {
            currentIndex = safeIndex - 1
        } else {
            currentProgress = 0f
            restartNonce++
        }
    }

    val latestGoNextSlide by rememberUpdatedState(::goNextSlide)
    val latestGoPrevSlide by rememberUpdatedState(::goPrevSlide)

    // Reset pause state whenever page loses focus
    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            isPaused = false
        }
    }

    // Progress driver for Photo / Text / Downloading-Video statuses (Video uses real MediaPlayer progress)
    LaunchedEffect(group.senderJid, safeIndex, item.id, isVideoReady, isActivePage, restartNonce) {
        if (!isActivePage) return@LaunchedEffect
        currentProgress = 0f
        if (!isVideoReady) {
            val targetDuration = if (isVideoDownloading) 8_000L else PHOTO_STATUS_DURATION_MS
            var elapsed = 0L
            val tickMs = 32L
            while (elapsed < targetDuration) {
                delay(tickMs)
                if (latestIsActive && !latestIsPaused) {
                    elapsed += tickMs
                    currentProgress = (elapsed.toFloat() / targetDuration.toFloat()).coerceIn(0f, 1f)
                }
            }
            if (latestIsActive) {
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

        // 2. DEDICATED CENTER STAGE (clips cleanly inside HorizontalPager 3D cube!)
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
                isVideoReady && mediaFile != null -> {
                    key(item.id, item.mediaPath) {
                        StatusTextureVideoPlayer(
                            videoFile = mediaFile,
                            isPlaying = isActivePage && !isPaused,
                            restartNonce = restartNonce,
                            onProgress = { ratio -> currentProgress = ratio },
                            onCompleted = {
                                currentProgress = 1f
                                latestGoNextSlide()
                            }
                        )
                    }
                }
                (item.mediaType == "image" || isVideoDownloading) && hasFile && mediaFile != null -> {
                    AsyncImage(
                        model = mediaFile,
                        contentDescription = if (item.mediaType == "video") "Preview Video" else "Status Foto",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (isVideoDownloading) {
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
                                text = "Mengunduh video...",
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

            // Cooperative tap & hold-pause layer that NEVER blocks HorizontalPager swipes!
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(group.senderJid, safeIndex) {
                        detectTapGestures(
                            onPress = {
                                val holdJob = scope.launch {
                                    delay(HOLD_PAUSE_DELAY_MS)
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
                                Toast.makeText(context, "Video sedang diunduh, tunggu sebentar...", Toast.LENGTH_SHORT).show()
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
 * Hardware-accelerated TextureView + MediaPlayer video renderer for StatusViewerOverlay:
 * - Clips seamlessly inside RoundedCornerShape and animates smoothly inside HorizontalPager
 * - Preserves exact aspect ratio via center-fit Matrix (never stretches portrait/landscape videos)
 * - Auto-pauses when swiped off-page or held, and reports live playback progress
 */
@Composable
private fun StatusTextureVideoPlayer(
    videoFile: File,
    isPlaying: Boolean,
    restartNonce: Int,
    onProgress: (Float) -> Unit,
    onCompleted: () -> Unit
) {
    val context = LocalContext.current
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val latestOnCompleted by rememberUpdatedState(onCompleted)

    var mediaPlayerRef by remember(videoFile.absolutePath) { mutableStateOf<MediaPlayer?>(null) }
    var isPrepared by remember(videoFile.absolutePath) { mutableStateOf(false) }

    fun applyCenterFitMatrix(tv: TextureView, videoW: Int, videoH: Int) {
        val viewW = tv.width.toFloat()
        val viewH = tv.height.toFloat()
        if (viewW <= 0f || viewH <= 0f || videoW <= 0 || videoH <= 0) return
        val videoAspect = videoW.toFloat() / videoH.toFloat()
        val viewAspect = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        } else {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        }
        val matrix = Matrix()
        matrix.setScale(scaleX, scaleY, viewW / 2f, viewH / 2f)
        tv.setTransform(matrix)
    }

    LaunchedEffect(isPlaying, isPrepared, mediaPlayerRef) {
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        runCatching {
            if (isPlaying) {
                if (!mp.isPlaying) mp.start()
            } else {
                if (mp.isPlaying) mp.pause()
            }
        }
    }

    LaunchedEffect(restartNonce, isPrepared, mediaPlayerRef) {
        if (restartNonce <= 0) return@LaunchedEffect
        val mp = mediaPlayerRef ?: return@LaunchedEffect
        if (!isPrepared) return@LaunchedEffect
        runCatching {
            mp.seekTo(0)
            if (latestIsPlaying && !mp.isPlaying) mp.start()
        }
    }

    LaunchedEffect(isPlaying, isPrepared, mediaPlayerRef) {
        if (!isPlaying || !isPrepared) return@LaunchedEffect
        while (true) {
            delay(40L)
            val mp = mediaPlayerRef ?: break
            val dur = runCatching { mp.duration }.getOrDefault(0)
            val pos = runCatching { mp.currentPosition }.getOrDefault(0)
            if (dur > 0) {
                latestOnProgress((pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f))
            }
        }
    }

    DisposableEffect(videoFile.absolutePath) {
        onDispose {
            runCatching { mediaPlayerRef?.stop() }
            runCatching { mediaPlayerRef?.release() }
            mediaPlayerRef = null
            isPrepared = false
        }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        // Instant first-frame preview via coil-video so zero black flash while MediaPlayer prepares
        if (!isPrepared) {
            AsyncImage(
                model = videoFile,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        private var surface: Surface? = null

                        override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                            val s = Surface(st)
                            surface = s
                            runCatching {
                                val mp = MediaPlayer()
                                mp.setDataSource(context, Uri.fromFile(videoFile))
                                mp.setSurface(s)
                                mp.isLooping = false
                                mp.setOnVideoSizeChangedListener { _, vw, vh ->
                                    applyCenterFitMatrix(this@apply, vw, vh)
                                }
                                mp.setOnPreparedListener { preparedMp ->
                                    applyCenterFitMatrix(this@apply, preparedMp.videoWidth, preparedMp.videoHeight)
                                    isPrepared = true
                                    if (latestIsPlaying) {
                                        runCatching { preparedMp.start() }
                                    }
                                }
                                mp.setOnCompletionListener {
                                    latestOnCompleted()
                                }
                                mp.setOnErrorListener { _, _, _ ->
                                    isPrepared = false
                                    true
                                }
                                mediaPlayerRef = mp
                                mp.prepareAsync()
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                            val mp = mediaPlayerRef
                            if (mp != null && isPrepared) {
                                applyCenterFitMatrix(this@apply, mp.videoWidth, mp.videoHeight)
                            }
                        }

                        override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                            runCatching { mediaPlayerRef?.stop() }
                            runCatching { mediaPlayerRef?.release() }
                            mediaPlayerRef = null
                            isPrepared = false
                            runCatching { surface?.release() }
                            surface = null
                            return true
                        }

                        override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
