package com.app.nyx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.nyxHoldable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import java.io.File

private enum class ChatMediaFilter(val label: String) {
    ALL("Semua"),
    PHOTO("Foto"),
    VIDEO("Video"),
    AUDIO("Audio"),
    STICKER("Stiker"),
    VIEW_ONCE("Sekali Lihat")
}

internal fun filterChatMediaItems(messages: List<WaMessage>): List<WaMessage> {
    return messages.filter { m ->
        (m.mediaType == "image" || m.mediaType == "video" || m.mediaType == "sticker" || m.mediaType == "audio") &&
            m.mediaPath.isNotBlank() &&
            File(m.mediaPath).exists() &&
            File(m.mediaPath).length() > 0L
    }.reversed()
}

internal fun formatAudioDuration(sec: Int): String {
    val safe = sec.coerceAtLeast(0)
    val mins = safe / 60
    val rem = safe % 60
    return "$mins:${rem.toString().padStart(2, '0')}"
}

/**
 * Full-screen per-chat/group media gallery opened from "Semua Media" in Info Kontak:
 * - Synced 1:1 with Info Kontak media count & preview strip (Foto, Video, Audio/VN, Stiker, Sekali Lihat)
 * - Balanced 380ms long-press multi-select + "Pilih" button for deleting unwanted media
 */
@Composable
fun ChatAllMediaOverlay(
    chatTitle: String,
    messages: List<WaMessage>,
    downloadedIds: Set<String> = emptySet(),
    onBack: () -> Unit,
    onPreviewMedia: (WaMessage) -> Unit,
    onDeleteMessages: (List<WaMessage>) -> Unit
) {
    val c = LocalNyxPalette.current
    var activeFilter by remember { mutableStateOf(ChatMediaFilter.ALL) }
    var selectionActive by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingDelete by remember { mutableStateOf<List<WaMessage>?>(null) }

    val allMedia = remember(messages) { filterChatMediaItems(messages) }

    val filtered = remember(allMedia, activeFilter) {
        when (activeFilter) {
            ChatMediaFilter.ALL -> allMedia
            ChatMediaFilter.PHOTO -> allMedia.filter { it.mediaType == "image" }
            ChatMediaFilter.VIDEO -> allMedia.filter { it.mediaType == "video" }
            ChatMediaFilter.AUDIO -> allMedia.filter { it.mediaType == "audio" }
            ChatMediaFilter.STICKER -> allMedia.filter { it.mediaType == "sticker" }
            ChatMediaFilter.VIEW_ONCE -> allMedia.filter { it.isViewOnce }
        }
    }

    val validSelectedIds = remember(selectedIds, filtered) {
        val visibleIds = filtered.map { it.id }.toSet()
        selectedIds.intersect(visibleIds)
    }

    fun exitSelection() {
        selectionActive = false
        selectedIds = emptySet()
    }

    BackHandler {
        if (selectionActive) exitSelection() else onBack()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top bar
            if (selectionActive) {
                val allSelected = filtered.isNotEmpty() && validSelectedIds.size == filtered.size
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
                                    selectedIds = if (allSelected) emptySet() else filtered.map { it.id }.toSet()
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
                                    val chosen = filtered.filter { it.id in validSelectedIds }
                                    val unsavedProtected = chosen.count {
                                        (it.isViewOnce || it.isDeleted) && it.id !in downloadedIds
                                    }
                                    if (unsavedProtected > 0) {
                                        pendingDelete = chosen
                                    } else {
                                        onDeleteMessages(chosen)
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
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surface)
                                .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                                .bouncyClickable { onBack() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Back,
                                contentDescription = "Kembali",
                                tint = c.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "Semua Media",
                                color = c.textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "$chatTitle · ${allMedia.size} item",
                                color = c.textMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                    if (filtered.isNotEmpty()) {
                        Text(
                            text = "Pilih",
                            color = c.accent,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .bouncyClickable { selectionActive = true }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Horizontally scrollable filter tabs: Semua / Foto / Video / Audio / Stiker / Sekali Lihat
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChatMediaFilter.entries.forEach { tab ->
                    val selected = activeFilter == tab
                    val bg by animateColorAsState(
                        targetValue = if (selected) c.surfaceElevated else Color.Transparent,
                        animationSpec = tween(240),
                        label = "all_media_tab_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) c.textPrimary else c.textMuted,
                        animationSpec = tween(240),
                        label = "all_media_tab_fg"
                    )
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .clickable { activeFilter = tab }
                            .padding(horizontal = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = fg,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
            HorizontalDivider(color = c.divider, thickness = 1.dp)

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = NyxIcons.Wallpaper,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Belum ada media di kategori ini",
                            color = c.textSecondary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.id }) { m ->
                        val isSelected = m.id in validSelectedIds
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surfaceElevated)
                                .border(
                                    width = if (isSelected) 2.dp else 0.75.dp,
                                    color = if (isSelected) c.accent else c.divider,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .nyxHoldable(
                                    holdDurationMs = 380L,
                                    scaleDown = 0.96f,
                                    onClick = {
                                        if (selectionActive) {
                                            selectedIds = if (isSelected) selectedIds - m.id else selectedIds + m.id
                                        } else {
                                            onPreviewMedia(m)
                                        }
                                    },
                                    onLongPress = {
                                        selectionActive = true
                                        selectedIds = if (isSelected) selectedIds else selectedIds + m.id
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (m.mediaType == "audio") {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(c.accentSoft)
                                            .border(1.dp, c.accentBorder, CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = NyxIcons.Mic,
                                            contentDescription = "Audio",
                                            tint = c.accent,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = if (m.isPtt) "VN" else "Audio",
                                        color = c.textPrimary,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (m.audioDuration > 0) {
                                        Text(
                                            text = formatAudioDuration(m.audioDuration),
                                            color = c.textMuted,
                                            fontFamily = NyxMonoFontFamily,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            } else {
                                AsyncImage(
                                    model = File(m.mediaPath),
                                    contentDescription = null,
                                    contentScale = if (m.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(if (m.mediaType == "sticker") Modifier.padding(8.dp) else Modifier)
                                )
                                if (m.mediaType == "video") {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xAA0A0A0D))
                                            .border(0.75.dp, Color(0x40FFFFFF), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = NyxIcons.Play,
                                            contentDescription = "Video",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                            if (m.isViewOnce) {
                                Text(
                                    text = "1×",
                                    color = Color.White,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(5.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(c.accent)
                                        .padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                            if (selectionActive) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(5.dp)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) c.accent else Color.Black.copy(alpha = 0.52f))
                                        .border(
                                            1.5.dp,
                                            if (isSelected) c.accent else Color.White.copy(alpha = 0.78f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = NyxIcons.Check,
                                            contentDescription = "Dipilih",
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingDelete?.let { chosen ->
            val unsavedProtected = chosen.count { (it.isViewOnce || it.isDeleted) && it.id !in downloadedIds }
            UnsavedMediaConfirmDialog(
                title = "Media Belum Diunduh",
                message = "Di antara ${chosen.size} media yang dipilih, ada $unsavedProtected media Sekali Lihat/Dihapus yang belum kamu unduh. Yakin mau tetap dihapus?",
                confirmLabel = "Tetap Hapus",
                onDismiss = { pendingDelete = null },
                onConfirm = {
                    pendingDelete = null
                    onDeleteMessages(chosen)
                    exitSelection()
                }
            )
        }
    }
}
