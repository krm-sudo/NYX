package com.app.nyx.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import java.io.File
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.components.formatDayHeader
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily

/**
 * Unslopped Beeper Nocturnal Instrument Deleted Radar Screen:
 * - Quiet 56dp header ("Dihapus" + red text action "Bersihkan")
 * - Forensic log cards with 3dp crimson left accent bar, mono timestamp, zero clunky badges
 */
@Composable
fun DeletedRadarScreen(
    deletedMessages: List<WaMessage>,
    onPreviewMedia: (WaMessage) -> Unit,
    onDeleteItem: (WaMessage) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current

    Column(
        modifier = modifier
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
                text = "Dihapus",
                color = c.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.5).sp
            )
            if (deletedMessages.isNotEmpty()) {
                Text(
                    text = "Bersihkan",
                    color = c.danger,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .bouncyClickable { onClearAll() }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                )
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
                    val shape = RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 4.dp)
                    val accentBarColor = c.danger
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(c.surface)
                            .border(1.dp, c.divider, shape)
                            .drawBehind {
                                drawRect(
                                    color = accentBarColor,
                                    topLeft = Offset.Zero,
                                    size = Size(3.dp.toPx(), size.height)
                                )
                            }
                            .clickable {
                                if (msg.mediaPath.isNotBlank()) onPreviewMedia(msg)
                            }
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
                                    Text(
                                        text = when (msg.mediaType) {
                                            "video" -> if (msg.isViewOnce) "Video 1× dihapus" else "Video dihapus"
                                            "sticker" -> "Stiker dihapus"
                                            else -> if (msg.isViewOnce) "Foto 1× dihapus" else "Foto dihapus"
                                        },
                                        color = c.accent,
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
                                            msg.mediaType == "image" -> "Foto dihapus"
                                            msg.mediaType == "video" -> "Video dihapus"
                                            msg.mediaType == "audio" -> "Pesan suara dihapus"
                                            else -> "Media dihapus"
                                        },
                                        color = c.textSecondary,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp
                                    )
                                }
                            }

                            Spacer(Modifier.width(10.dp))
                            Icon(
                                imageVector = NyxIcons.Close,
                                contentDescription = "Hapus log",
                                tint = c.textMuted,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onDeleteItem(msg) }
                            )
                        }
                    }
                }
            }
        }
    }
}
