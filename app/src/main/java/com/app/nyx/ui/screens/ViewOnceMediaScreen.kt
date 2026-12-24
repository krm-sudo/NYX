package com.app.nyx.ui.screens

import android.net.Uri
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import coil.compose.AsyncImage
import com.app.nyx.data.WaMessage
import com.app.nyx.data.saveStatusToGallery
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Unslopped Beeper Nocturnal Instrument Media Vault Screen:
 * - Quiet 56dp header ("Media" + red "Bersihkan")
 * - Segmented filter bar ("Semua", "Sekali Lihat") + hairline
 * - 2-column nested-radius vault cards (14dp outer -> 4dp pad -> 10dp inner 4:3 thumb)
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
    val unsavedCount = remember(visible, downloadedIds) {
        visible.count { it.id !in downloadedIds }
    }

    Box(modifier = modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
    ) {
        // Quiet 56dp Header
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

        // Segmented Filter Bar + Hairline
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MediaFilterTab("Semua", true) { }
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
                        text = if (viewOnceOnly) "Belum ada media Sekali Lihat" else "Belum ada media tersimpan",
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(14.dp))
                            .bouncyClickable(scaleDown = 0.97f) { onPreviewMedia(msg) }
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
                                    text = "1×",
                                    color = c.accent,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnsavedClearConfirm) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.62f))
                .bouncyClickable(scaleDown = 1f) { showUnsavedClearConfirm = false }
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
                    text = "Media Belum Diunduh",
                    color = c.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Masih ada $unsavedCount media sekali lihat yang belum kamu unduh. Yakin mau bersihkan semuanya?",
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
                            .bouncyClickable { showUnsavedClearConfirm = false },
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
                            .bouncyClickable {
                                showUnsavedClearConfirm = false
                                onClearAll(true)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Tetap Bersihkan", color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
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
            val file = remember(msg.mediaPath) {
                if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
            }
            when {
                file != null && file.exists() && (msg.mediaType == "image" || msg.mediaType == "sticker") -> {
                    AsyncImage(
                        model = file,
                        contentDescription = "Media",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                file != null && file.exists() && msg.mediaType == "video" -> {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(Uri.fromFile(file))
                                val mc = MediaController(ctx)
                                mc.setAnchorView(this)
                                setMediaController(mc)
                                setOnPreparedListener { it.isLooping = true; start() }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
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
                    .background(if (saved) Color(0xFF1F2D25) else Color(0xFFEDEDED))
                    .border(1.dp, if (saved) Color(0xFF4CC38A) else Color.Transparent, RoundedCornerShape(11.dp))
                    .bouncyClickable {
                        if (msg.mediaPath.isBlank()) return@bouncyClickable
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
                        tint = if (saved) Color(0xFF4CC38A) else Color(0xFF0F0F10),
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (saved) "Tersimpan di Galeri" else "Simpan ke Galeri",
                        color = if (saved) Color(0xFF4CC38A) else Color(0xFF0F0F10),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
