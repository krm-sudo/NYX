package com.app.nyx.ui.screens

import android.net.Uri
import android.view.LayoutInflater
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import com.app.nyx.data.WaMessage
import com.app.nyx.data.saveStatusToGallery
import com.app.nyx.ui.components.AudioMessageBubble
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.rememberNyxAudioPlayerState
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.components.nyxHoldable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Unslopped Beeper Nocturnal Instrument Media Vault Screen:
 * - Quiet 56dp header ("Media" + "Pilih" + red "Bersihkan") or multi-select action bar
 * - Multi-select via balanced 380ms long-press or "Pilih" button
 * - Counting download-safety guard preserved for both "Bersihkan" and multi-select delete
 */
@Composable
fun ViewOnceMediaScreen(
    mediaMessages: List<WaMessage>,
    downloadedIds: Set<String> = emptySet(),
    onPreviewMedia: (WaMessage) -> Unit,
    onDeleteSavedOnly: (List<WaMessage>) -> Unit,
    onClearAll: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current
    var showUnsavedClearConfirm by remember { mutableStateOf(false) }
    var pendingDeleteSelected by remember { mutableStateOf<List<WaMessage>?>(null) }
    var selectionActive by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    // Media tab is strictly for View-Once (1x) photos & videos; regular chat media & stickers stay in chat rooms
    val visible = remember(mediaMessages) {
        mediaMessages.filter { m ->
            m.isViewOnce &&
                (m.mediaType == "image" || m.mediaType == "video") &&
                m.mediaPath.isNotBlank() &&
                File(m.mediaPath).exists() &&
                File(m.mediaPath).length() > 0L
        }
    }
    val validSelectedIds = remember(selectedIds, visible) {
        val visibleIds = visible.map { it.id }.toSet()
        selectedIds.intersect(visibleIds)
    }
    val unsavedCount = remember(visible, downloadedIds) {
        visible.count { it.id !in downloadedIds }
    }

    fun exitSelection() {
        selectionActive = false
        selectedIds = emptySet()
    }

    BackHandler(enabled = selectionActive) {
        exitSelection()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(c.background)
                .statusBarsPadding()
        ) {
            // Quiet 56dp Header (Normal vs Multi-Select)
            if (selectionActive) {
                val allSelected = visible.isNotEmpty() && validSelectedIds.size == visible.size
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceElevated)
                                .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                                .bouncyClickable { exitSelection() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Close,
                                contentDescription = "Batal pilih",
                                tint = c.textPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "${validSelectedIds.size} dipilih",
                            color = c.textPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (allSelected) "Batal Semua" else "Pilih Semua",
                            color = c.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable {
                                    selectedIds = if (allSelected) emptySet() else visible.map { it.id }.toSet()
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                        val canDelete = validSelectedIds.isNotEmpty()
                        Text(
                            text = "Hapus",
                            color = if (canDelete) c.danger else c.textMuted,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable(enabled = canDelete) {
                                    val chosen = visible.filter { it.id in validSelectedIds }
                                    val unsavedChosen = chosen.count { it.id !in downloadedIds }
                                    if (unsavedChosen > 0) {
                                        pendingDeleteSelected = chosen
                                    } else {
                                        onDeleteSavedOnly(chosen)
                                        exitSelection()
                                    }
                                }
                                .padding(horizontal = 6.dp, vertical = 6.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Media",
                        color = c.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.5).sp
                    )
                    if (visible.isNotEmpty()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Pilih",
                                color = c.accent,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .bouncyClickable { selectionActive = true }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                            Text(
                                text = "Bersihkan",
                                color = c.danger,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .bouncyClickable {
                                        if (unsavedCount > 0) {
                                            showUnsavedClearConfirm = true
                                        } else {
                                            onClearAll(true)
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // Segmented Filter Bar + Hairline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MediaFilterTab("Sekali Lihat (${visible.size})", true) { }
            }
            HorizontalDivider(color = c.divider, thickness = 1.dp)

            if (visible.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(bottom = 110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = NyxIcons.ViewOnceEye,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Belum ada media Sekali Lihat",
                            color = c.textSecondary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(visible, key = { it.id }) { msg ->
                        val isSelected = msg.id in validSelectedIds
                        val isDownloaded = msg.id in downloadedIds
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) c.accent.copy(alpha = 0.12f) else c.surface)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) c.accent else c.divider,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .nyxHoldable(
                                    holdDurationMs = 380L,
                                    scaleDown = 0.97f,
                                    onClick = {
                                        if (selectionActive) {
                                            selectedIds = if (isSelected) selectedIds - msg.id else selectedIds + msg.id
                                        } else {
                                            onPreviewMedia(msg)
                                        }
                                    },
                                    onLongPress = {
                                        selectionActive = true
                                        selectedIds = if (isSelected) selectedIds else selectedIds + msg.id
                                    }
                                )
                                .padding(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(4f / 3f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        Brush.linearGradient(
                                            if (c.isDark) listOf(Color(0xFF241D35), Color(0xFF141416))
                                            else listOf(Color(0xFFECE8F7), Color(0xFFF4F4F6))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                val file = remember(msg.mediaPath) {
                                    if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
                                }
                                val hasPreview = file != null && file.exists() &&
                                    (msg.mediaType == "image" || msg.mediaType == "video" || msg.mediaType == "sticker")
                                if (hasPreview) {
                                    AsyncImage(
                                        model = file,
                                        contentDescription = msg.chatName,
                                        contentScale = if (msg.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(if (msg.mediaType == "sticker") 10.dp else 0.dp)
                                    )
                                    if (msg.mediaType == "video") {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.56f))
                                                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = NyxIcons.Play,
                                                contentDescription = "Video",
                                                tint = Color.White,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Icon(
                                        imageVector = when (msg.mediaType) {
                                            "video" -> NyxIcons.Play
                                            "audio" -> NyxIcons.AudioWave
                                            else -> NyxIcons.Wallpaper
                                        },
                                        contentDescription = null,
                                        tint = c.textSecondary,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                // Selection check badge in top-right when select mode is active
                                if (selectionActive) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(7.dp)
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) c.accent else Color.Black.copy(alpha = 0.52f))
                                            .border(
                                                1.5.dp,
                                                if (isSelected) c.accent else Color.White.copy(alpha = 0.72f),
                                                CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = NyxIcons.Check,
                                                contentDescription = "Dipilih",
                                                tint = Color.White,
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = msg.senderName.ifBlank { msg.chatName },
                                    color = c.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatChatTime(msg.timestamp),
                                        color = c.textMuted,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = if (isDownloaded) "1× · Diunduh" else "1×",
                                        color = if (isDownloaded) c.success else c.accent,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Counting safety confirmation for "Bersihkan"
        if (showUnsavedClearConfirm) {
            UnsavedMediaConfirmDialog(
                title = "Media Belum Diunduh",
                message = "Masih ada $unsavedCount media sekali lihat yang belum kamu unduh. Yakin mau bersihkan semuanya?",
                confirmLabel = "Tetap Bersihkan",
                onDismiss = { showUnsavedClearConfirm = false },
                onConfirm = {
                    showUnsavedClearConfirm = false
                    onClearAll(true)
                }
            )
        }

        // Counting safety confirmation for Multi-Select Delete
        pendingDeleteSelected?.let { chosen ->
            val unsavedChosen = chosen.count { it.id !in downloadedIds }
            UnsavedMediaConfirmDialog(
                title = "Media Belum Diunduh",
                message = "Dari ${chosen.size} media yang dipilih, ada $unsavedChosen yang belum pernah kamu unduh. Yakin mau tetap dihapus?",
                confirmLabel = "Tetap Hapus",
                onDismiss = { pendingDeleteSelected = null },
                onConfirm = {
                    pendingDeleteSelected = null
                    onDeleteSavedOnly(chosen)
                    exitSelection()
                }
            )
        }
    }
}

@Composable
fun UnsavedMediaConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val c = LocalNyxPalette.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .bouncyClickable(scaleDown = 1f) { onDismiss() }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(c.surface)
                .border(1.dp, c.divider, RoundedCornerShape(18.dp))
                .padding(20.dp)
        ) {
            Text(
                text = title,
                color = c.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                color = c.textSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.surfaceElevated)
                        .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                        .bouncyClickable { onDismiss() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("Batal", color = c.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(c.danger)
                        .bouncyClickable { onConfirm() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(confirmLabel, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MediaFilterTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val c = LocalNyxPalette.current
    val bg by animateColorAsState(
        targetValue = if (selected) c.surfaceElevated else Color.Transparent,
        animationSpec = tween(360),
        label = "media_tab_bg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) c.textPrimary else c.textMuted,
        animationSpec = tween(360),
        label = "media_tab_fg"
    )
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = fg,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

/**
 * Clean 3-Stage Media Lightbox (Top Bar + Rounded Media Stage + Bottom Bar)
 */
@Composable
fun MediaPreviewOverlay(
    msg: WaMessage,
    isAlreadyDownloaded: Boolean = false,
    onDownloaded: (String) -> Unit = {},
    onClose: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var saved by remember(msg.id, isAlreadyDownloaded) { mutableStateOf(isAlreadyDownloaded) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0A0B))
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = msg.senderName.ifBlank { msg.chatName },
                    color = Color(0xFFEDEDED),
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (msg.isViewOnce) append("1× Sekali Lihat · ")
                        append(formatChatTime(msg.timestamp))
                    },
                    color = Color(0xFFA1A1A6),
                    fontFamily = NyxMonoFontFamily,
                    fontSize = 11.5.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF19191B))
                    .border(1.dp, Color(0x24EDEDED), RoundedCornerShape(10.dp))
                    .bouncyClickable { onClose() },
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

        val mediaFile = remember(msg.mediaPath) {
            if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
        }
        val hasRealFile = mediaFile != null && mediaFile.exists() && mediaFile.length() > 0L
        val isThumbOnly = msg.mediaPath.endsWith("_thumb.jpg")
        val canSaveMedia = hasRealFile && !isThumbOnly

        // Media stage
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
            val file = mediaFile
            when {
                hasRealFile && file != null && (msg.mediaType == "image" || msg.mediaType == "sticker") -> {
                    key(msg.id, msg.mediaPath) {
                        val imgRequest = remember(msg.mediaPath) {
                            ImageRequest.Builder(context)
                                .data(file)
                                .memoryCacheKey(msg.mediaPath)
                                .diskCacheKey(msg.mediaPath)
                                .build()
                        }
                        AsyncImage(
                            model = imgRequest,
                            contentDescription = "Media",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isThumbOnly) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 18.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xCC111114))
                                .border(1.dp, Color(0x26EDEDED), RoundedCornerShape(20.dp))
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = Color(0xFFEDEDED),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Memuat foto HD...",
                                color = Color(0xFFEDEDED),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                msg.mediaType == "video" && hasRealFile && !isThumbOnly && file != null -> {
                    key(msg.id, msg.mediaPath) {
                        ChatExoVideoPlayer(videoFile = file)
                    }
                }
                msg.mediaType == "video" -> {
                    if (hasRealFile && file != null) {
                        AsyncImage(
                            model = file,
                            contentDescription = "Preview Video",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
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
                file != null && file.exists() && msg.mediaType == "audio" -> {
                    val previewAudioState = rememberNyxAudioPlayerState()
                    AudioMessageBubble(
                        msg = msg,
                        audioState = previewAudioState,
                        showGroupSender = false,
                        senderTint = Color(0xFF9D7BFF),
                        hasActiveSelection = false,
                        onDismissSelection = {},
                        onLongPress = {}
                    )
                }
                else -> {
                    Text(
                        text = "Media tidak tersedia di perangkat",
                        color = Color(0xFF85858B),
                        fontSize = 13.5.sp
                    )
                }
            }
        }

        // Bottom bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .height(44.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color(0xFF19191B))
                    .border(1.dp, Color(0x24EDEDED), RoundedCornerShape(11.dp))
                    .bouncyClickable { onDelete() }
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = NyxIcons.DeletedRadar,
                        contentDescription = null,
                        tint = Color(0xFFE5484D),
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Hapus", color = Color(0xFFE5484D), fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        when {
                            saved -> Color(0xFF1F2D25)
                            !canSaveMedia -> Color(0xFF232326)
                            else -> Color(0xFFEDEDED)
                        }
                    )
                    .border(1.dp, if (saved) Color(0xFF4CC38A) else Color.Transparent, RoundedCornerShape(11.dp))
                    .bouncyClickable {
                        if (!canSaveMedia) {
                            Toast.makeText(context, "Media sedang diunduh, tunggu sebentar...", Toast.LENGTH_SHORT).show()
                            return@bouncyClickable
                        }
                        scope.launch {
                            val res = withContext(Dispatchers.IO) {
                                saveStatusToGallery(context, msg.mediaPath, msg.mediaType.ifBlank { "image" })
                            }
                            res.onSuccess {
                                saved = true
                                onDownloaded(msg.id)
                                Toast.makeText(context, "Tersimpan di Galeri (NYX)", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (saved) NyxIcons.Check else NyxIcons.Download,
                        contentDescription = null,
                        tint = when {
                            saved -> Color(0xFF4CC38A)
                            !canSaveMedia -> Color(0xFF85858B)
                            else -> Color(0xFF0F0F10)
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when {
                            saved -> "Unduh Lagi (Sudah Disimpan)"
                            !canSaveMedia -> "Mengunduh..."
                            else -> "Simpan ke Galeri"
                        },
                        color = when {
                            saved -> Color(0xFF4CC38A)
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

@OptIn(UnstableApi::class)
@Composable
private fun ChatExoVideoPlayer(videoFile: File) {
    val context = LocalContext.current
    var firstFrameReady by remember(videoFile.absolutePath) { mutableStateOf(false) }
    var playbackError by remember(videoFile.absolutePath) { mutableStateOf(false) }

    val exoPlayer = remember(videoFile.absolutePath) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(videoFile)))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameReady = true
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

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { ctx ->
                val pv = LayoutInflater.from(ctx)
                    .inflate(R.layout.nyx_exo_texture_player, null, false) as PlayerView
                pv.useController = true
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
                text = "Format video tidak didukung",
                color = Color(0xFFA1A1A6),
                fontSize = 13.5.sp
            )
        }
    }
}
