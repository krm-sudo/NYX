package com.app.nyx.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.app.nyx.data.NyxEngineClient
import com.app.nyx.data.WaChatSummary
import com.app.nyx.data.WaMessage
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ChatDetailScreen(
    chat: WaChatSummary,
    messages: List<WaMessage>,
    onBack: () -> Unit,
    onPreviewMedia: (WaMessage) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .bouncyClickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = NyxIcons.Back,
                    contentDescription = "Kembali",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(Modifier.width(6.dp))

            val avatarColor = NyxFormatters.avatarColorFor(chat.chatJid)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(avatarColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = NyxFormatters.initialsFor(chat.chatName),
                    color = avatarColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Mode Hantu • Tanpa centang biru",
                    fontSize = 11.5.sp,
                    color = palette.accent
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                MessageBubble(
                    msg = msg,
                    onPreviewMedia = { onPreviewMedia(msg) },
                    onDownloadMedia = {
                        scope.launch {
                            val res = NyxEngineClient.saveMediaToGallery(context, msg)
                            res.onSuccess { path ->
                                Toast.makeText(context, "Tersimpan di $path", Toast.LENGTH_LONG).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                )
            }
        }

        // Bottom Ghost Indicator Bar (Read-Only)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.surface)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = NyxIcons.Phantom,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "Tampilan baca-saja • Pengirim tidak tahu pesan ini dibuka",
                    fontSize = 12.sp,
                    color = palette.textMuted
                )
            }
        }
    }
}

@Composable
private fun MessageBubble(
    msg: WaMessage,
    onPreviewMedia: () -> Unit,
    onDownloadMedia: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val alignEnd = msg.isFromMe

    val bubbleBg = when {
        msg.isDeleted -> palette.bubbleDeletedBg
        alignEnd -> palette.bubbleOutgoing
        else -> palette.bubbleIncoming
    }
    val textColor = if (alignEnd && !msg.isDeleted) Color.White else palette.textPrimary
    val metaColor = if (alignEnd && !msg.isDeleted) Color.White.copy(alpha = 0.72f) else palette.textMuted

    val shape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (alignEnd) 20.dp else 6.dp,
        bottomEnd = if (alignEnd) 6.dp else 20.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .clip(shape)
                .background(bubbleBg)
                .then(
                    if (msg.isDeleted) Modifier.border(1.dp, palette.bubbleDeletedBorder, shape)
                    else Modifier
                )
                .clickable {
                    if (msg.text.isNotBlank()) {
                        NyxFormatters.copyToClipboard(context, "Pesan NYX", msg.text, "Pesan disalin")
                    }
                }
                .padding(horizontal = 13.dp, vertical = 9.dp)
        ) {
            // Sender label for groups
            if (!alignEnd && msg.senderName.isNotBlank() && msg.chatJid.endsWith("@g.us")) {
                Text(
                    text = msg.senderName,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = NyxFormatters.avatarColorFor(msg.senderJid),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
            }

            // Badges row (View-Once / Deleted)
            if (msg.isViewOnce || msg.isDeleted) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 6.dp)
                ) {
                    if (msg.isViewOnce) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = if (alignEnd) 0.35f else 0.2f))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "1× Sekali Lihat • Terdekripsi",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (alignEnd) Color.White else palette.accent
                            )
                        }
                    }
                    if (msg.isDeleted) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.dangerSoft)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Dihapus pengirim",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.danger
                            )
                        }
                    }
                }
            }

            // Decrypted Media Preview + Instant Download Button
            if (msg.mediaPath.isNotBlank() && File(msg.mediaPath).exists()) {
                val isVisual = msg.mediaType == "image" || msg.mediaType == "video" || msg.mediaType == "sticker"
                if (isVisual) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.25f))
                            .clickable(onClick = onPreviewMedia)
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(File(msg.mediaPath))
                                .crossfade(true)
                                .build(),
                            contentDescription = "Media tersimpan",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        if (msg.mediaType == "video") {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = NyxIcons.Play,
                                    contentDescription = "Putar",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.65f))
                                .bouncyClickable(onClick = onDownloadMedia)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = NyxIcons.Download,
                                    contentDescription = "Unduh",
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Simpan",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black.copy(alpha = 0.16f))
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = NyxIcons.AudioWave,
                            contentDescription = null,
                            tint = textColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = NyxFormatters.mediaBadgeLabel(msg.mediaType, msg.isViewOnce),
                            color = textColor,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.accent)
                                .bouncyClickable(onClick = onDownloadMedia)
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "Unduh",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }

            if (msg.text.isNotBlank()) {
                Text(
                    text = msg.text,
                    fontSize = 15.sp,
                    color = textColor,
                    lineHeight = 20.sp
                )
            }

            Spacer(Modifier.height(3.dp))

            Text(
                text = NyxFormatters.formatTimestamp(msg.timestamp),
                fontSize = 10.5.sp,
                color = metaColor,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}
