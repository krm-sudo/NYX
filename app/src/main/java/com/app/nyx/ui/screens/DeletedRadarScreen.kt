package com.app.nyx.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.components.formatDayHeader
import com.app.nyx.ui.components.nyxHoldable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import java.io.File

private fun hasDownloadableMedia(msg: WaMessage): Boolean {
    if (msg.mediaType != "image" && msg.mediaType != "video") return false
    if (msg.mediaPath.isBlank()) return false
    val f = File(msg.mediaPath)
    return f.exists() && f.length() > 0L
}

/**
 * Unslopped Beeper Nocturnal Instrument Deleted Radar Screen:
 * - Quiet 56dp header ("Dihapus" + "Pilih" + red "Bersihkan") or multi-select action bar
 * - Multi-select via balanced 380ms long-press or "Pilih" button
 * - Counting download-safety guard protects undownloaded deleted photos/videos
 */
@Composable
fun DeletedRadarScreen(
    deletedMessages: List<WaMessage>,
    downloadedIds: Set<String> = emptySet(),
    onPreviewMedia: (WaMessage) -> Unit,
    onDeleteItem: (WaMessage) -> Unit,
    onDeleteItems: (List<WaMessage>) -> Unit = { list -> list.forEach(onDeleteItem) },
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current
    var selectionActive by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showUnsavedClearConfirm by remember { mutableStateOf(false) }
    var pendingDeleteSelected by remember { mutableStateOf<List<WaMessage>?>(null) }

    val validSelectedIds = remember(selectedIds, deletedMessages) {
        val allIds = deletedMessages.map { it.id }.toSet()
        selectedIds.intersect(allIds)
    }
    val unsavedMediaCount = remember(deletedMessages, downloadedIds) {
        deletedMessages.count { hasDownloadableMedia(it) && it.id !in downloadedIds }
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
                val allSelected = deletedMessages.isNotEmpty() && validSelectedIds.size == deletedMessages.size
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
                                    selectedIds = if (allSelected) emptySet() else deletedMessages.map { it.id }.toSet()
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
                                    val chosen = deletedMessages.filter { it.id in validSelectedIds }
                                    val unsavedChosen = chosen.count { hasDownloadableMedia(it) && it.id !in downloadedIds }
                                    if (unsavedChosen > 0) {
                                        pendingDeleteSelected = chosen
                                    } else {
                                        onDeleteItems(chosen)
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
                        text = "Dihapus",
                        color = c.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.5).sp
                    )
                    if (deletedMessages.isNotEmpty()) {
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
                                        if (unsavedMediaCount > 0) {
                                            showUnsavedClearConfirm = true
                                        } else {
                                            onClearAll()
                                        }
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            if (deletedMessages.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(bottom = 110.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = NyxIcons.DeletedRadar,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Belum ada pesan dihapus",
                            color = c.textSecondary,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Pesan yang ditarik pengirim akan tersimpan di sini",
                            color = c.textMuted,
                            fontSize = 12.5.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 120.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(deletedMessages, key = { it.id }) { msg ->
                        val isSelected = msg.id in validSelectedIds
                        val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 4.dp)
                        val accentBarColor = if (isSelected) c.accent else c.danger
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(if (isSelected) c.accent.copy(alpha = 0.11f) else c.surface)
                                .border(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) c.accent else c.divider,
                                    shape = shape
                                )
                                .drawBehind {
                                    drawRect(
                                        color = accentBarColor,
                                        topLeft = Offset.Zero,
                                        size = Size(3.dp.toPx(), size.height)
                                    )
                                }
                                .nyxHoldable(
                                    holdDurationMs = 380L,
                                    scaleDown = 0.985f,
                                    onClick = {
                                        if (selectionActive) {
                                            selectedIds = if (isSelected) selectedIds - msg.id else selectedIds + msg.id
                                        } else if (msg.mediaPath.isNotBlank()) {
                                            onPreviewMedia(msg)
                                        }
                                    },
                                    onLongPress = {
                                        selectionActive = true
                                        selectedIds = if (isSelected) selectedIds else selectedIds + msg.id
                                    }
                                )
                                .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = msg.senderName.ifBlank { msg.chatName },
                                    color = c.textPrimary,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${formatDayHeader(msg.timestamp)} · ${formatChatTime(msg.timestamp)}",
                                    color = c.textMuted,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            val mediaFile = remember(msg.mediaPath) {
                                if (msg.mediaPath.isNotBlank()) File(msg.mediaPath) else null
                            }
                            val hasMediaThumb = mediaFile != null && mediaFile.exists() && mediaFile.length() > 0L &&
                                (msg.mediaType == "image" || msg.mediaType == "video" || msg.mediaType == "sticker")

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = if (hasMediaThumb) Alignment.CenterVertically else Alignment.Bottom,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (hasMediaThumb) {
                                    Box(
                                        modifier = Modifier
                                            .size(58.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(c.surfaceElevated)
                                            .border(1.dp, c.divider, RoundedCornerShape(10.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AsyncImage(
                                            model = mediaFile,
                                            contentDescription = "Media dihapus",
                                            contentScale = if (msg.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (msg.mediaType == "video") {
                                            Box(
                                                modifier = Modifier
                                                    .size(24.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.62f))
                                                    .border(0.75.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = NyxIcons.Play,
                                                    contentDescription = "Putar Video",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    if (hasMediaThumb) {
                                        val isDl = msg.id in downloadedIds
                                        Text(
                                            text = buildString {
                                                append(
                                                    when (msg.mediaType) {
                                                        "video" -> if (msg.isViewOnce) "Video 1× dihapus" else "Video dihapus"
                                                        "sticker" -> "Stiker dihapus"
                                                        else -> if (msg.isViewOnce) "Foto 1× dihapus" else "Foto dihapus"
                                                    }
                                                )
                                                if (isDl && msg.mediaType != "sticker") append(" · Diunduh")
                                            },
                                            color = if (isDl) c.success else c.accent,
                                            fontFamily = NyxMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (msg.text.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                text = msg.text,
                                                color = c.textPrimary,
                                                fontSize = 13.5.sp,
                                                lineHeight = 19.sp,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    } else {
                                        Text(
                                            text = when {
                                                msg.text.isNotBlank() -> msg.text
                                                msg.mediaType == "image" -> "Foto"
                                                msg.mediaType == "video" -> "Video"
                                                msg.mediaType == "sticker" -> "Stiker"
                                                msg.mediaType == "audio" -> if (msg.isPtt) "Pesan Suara" else "Audio"
                                                msg.mediaType == "document" -> "Dokumen"
                                                else -> "Pesan"
                                            },
                                            color = c.textSecondary,
                                            fontSize = 14.sp,
                                            lineHeight = 20.sp
                                        )
                                    }
                                }

                                Spacer(Modifier.width(10.dp))
                                if (selectionActive) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) c.accent else Color.Transparent)
                                            .border(
                                                1.5.dp,
                                                if (isSelected) c.accent else c.textMuted,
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
                                } else {
                                    Icon(
                                        imageVector = NyxIcons.Close,
                                        contentDescription = "Hapus log",
                                        tint = c.textMuted,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clickable {
                                                if (hasDownloadableMedia(msg) && msg.id !in downloadedIds) {
                                                    pendingDeleteSelected = listOf(msg)
                                                } else {
                                                    onDeleteItem(msg)
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showUnsavedClearConfirm) {
            UnsavedMediaConfirmDialog(
                title = "Media Dihapus Belum Diunduh",
                message = "Masih ada $unsavedMediaCount foto/video dihapus yang belum kamu unduh. Yakin mau bersihkan semuanya?",
                confirmLabel = "Tetap Bersihkan",
                onDismiss = { showUnsavedClearConfirm = false },
                onConfirm = {
                    showUnsavedClearConfirm = false
                    onClearAll()
                }
            )
        }

        pendingDeleteSelected?.let { chosen ->
            val unsavedChosen = chosen.count { hasDownloadableMedia(it) && it.id !in downloadedIds }
            UnsavedMediaConfirmDialog(
                title = "Media Dihapus Belum Diunduh",
                message = if (chosen.size == 1) {
                    "Media dihapus ini belum pernah kamu unduh. Yakin mau tetap dihapus?"
                } else {
                    "Dari ${chosen.size} item yang dipilih, ada $unsavedChosen media yang belum pernah kamu unduh. Yakin mau tetap dihapus?"
                },
                confirmLabel = "Tetap Hapus",
                onDismiss = { pendingDeleteSelected = null },
                onConfirm = {
                    pendingDeleteSelected = null
                    onDeleteItems(chosen)
                    exitSelection()
                }
            )
        }
    }
}
