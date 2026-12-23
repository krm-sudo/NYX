package com.app.nyx.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Authentic Apple Messages (iOS 26) conversation screen:
 * - Centered iOS contact header with avatar stacked above name & classic iOS blue back chevron
 * - Authentic iMessage bubbles (#0A84FF outgoing, #262629 incoming) with clean regular typography
 * - Decrypted View-Once preview + 1-tap Save + Anti-Delete badge
 * - Authentic iMessage pill composer with circular iOS blue up-arrow send button
 */
@Composable
fun ChatDetailScreen(
    chat: WaChatSummary,
    messages: List<WaMessage>,
    onBack: () -> Unit,
    onPreviewMedia: (WaMessage) -> Unit,
    onDeleteMessage: (WaMessage) -> Unit,
    onSendMessage: suspend (String) -> Result<Unit>,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val haptic = LocalHapticFeedback.current
    var draft by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var selectedMenuMsg by remember { mutableStateOf<WaMessage?>(null) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.scrollToItem(messages.lastIndex)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .imePadding()
    ) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Minimal Editorial Chat Header (matching clean iOS reference: Back | Name+Status | Avatar)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .statusBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Left clean circular Back button (42dp)
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(palette.surface)
                        .bouncyClickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.Back,
                        contentDescription = "Kembali",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Centered Contact Name + subtle status
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = 220.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp,
                        letterSpacing = (-0.2).sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Mode Hantu",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Normal,
                        color = palette.textMuted,
                        maxLines = 1
                    )
                }

                // Right circular Contact Avatar (40dp)
                val avatarColor = NyxFormatters.avatarColorFor(chat.chatJid)
                val hasAvatar = chat.avatarPath.isNotBlank() && File(chat.avatarPath).exists()
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(avatarColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (hasAvatar) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(File(chat.avatarPath))
                                .crossfade(true)
                                .build(),
                            contentDescription = chat.chatName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text(
                            text = NyxFormatters.initialsFor(chat.chatName),
                            color = avatarColor,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = palette.divider.copy(alpha = 0.6f))
        }

        // Message Stream (iMessage / WhatsApp iOS grouped bubbles + date separators)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
        ) {
            itemsIndexed(messages, key = { _, m -> m.id }) { index, msg ->
                val prev = messages.getOrNull(index - 1)
                val next = messages.getOrNull(index + 1)
                val showDayHeader = prev == null || !isSameCalendarDay(prev.timestamp, msg.timestamp)
                val sameAsPrev = !showDayHeader && prev != null &&
                    prev.isFromMe == msg.isFromMe &&
                    prev.senderJid == msg.senderJid
                val sameAsNext = next != null &&
                    isSameCalendarDay(msg.timestamp, next.timestamp) &&
                    next.isFromMe == msg.isFromMe &&
                    next.senderJid == msg.senderJid

                if (showDayHeader) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (index == 0) 2.dp else 12.dp, bottom = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.surface)
                                .padding(horizontal = 11.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = formatDaySeparator(msg.timestamp),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.textMuted
                            )
                        }
                    }
                } else {
                    Spacer(Modifier.height(if (sameAsPrev) 2.5.dp else 10.dp))
                }

                IosMessageBubble(
                    msg = msg,
                    sameAsPrev = sameAsPrev,
                    sameAsNext = sameAsNext,
                    onLongPress = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        selectedMenuMsg = msg
                    },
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

        // Redesigned Floating iOS 26 Composer: Frosted Pill + Detached Circular iOS Blue Send Orb
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.background)
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val pillShape = RoundedCornerShape(24.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .clip(pillShape)
                    .background(palette.surface)
                    .border(0.75.dp, palette.divider.copy(alpha = 0.7f), pillShape)
                    .padding(horizontal = 16.dp, vertical = 11.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (draft.isEmpty()) {
                    Text(
                        text = "Pesan...",
                        color = palette.textMuted,
                        fontSize = 15.5.sp
                    )
                }
                BasicTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    maxLines = 4,
                    textStyle = TextStyle(
                        color = palette.textPrimary,
                        fontSize = 15.5.sp,
                        lineHeight = 20.5.sp
                    ),
                    cursorBrush = SolidColor(palette.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            val canSend = draft.trim().isNotEmpty() && !sending
            val sendScale by animateFloatAsState(
                targetValue = if (canSend) 1f else 0.92f,
                animationSpec = spring(dampingRatio = 0.68f, stiffness = 460f),
                label = "send_orb_scale"
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = sendScale
                        scaleY = sendScale
                    }
                    .clip(CircleShape)
                    .background(if (canSend) palette.accent else palette.surface)
                    .then(
                        if (!canSend) Modifier.border(0.75.dp, palette.divider.copy(alpha = 0.7f), CircleShape)
                        else Modifier
                    )
                    .bouncyClickable(scaleDown = 0.88f) {
                        if (!canSend) return@bouncyClickable
                        val textToSend = draft.trim()
                        draft = ""
                        sending = true
                        scope.launch {
                            val res = onSendMessage(textToSend)
                            sending = false
                            res.onFailure { err ->
                                draft = textToSend
                                Toast.makeText(
                                    context,
                                    err.message ?: "Gagal mengirim pesan",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (sending) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = Color.White
                    )
                } else {
                    Icon(
                        imageVector = NyxIcons.ArrowUp,
                        contentDescription = "Kirim",
                        tint = if (canSend) Color.White else palette.textMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }

    // Apple iOS Spring Long-Press Action Menu Overlay
    AnimatedVisibility(
        visible = selectedMenuMsg != null,
        enter = fadeIn(animationSpec = spring(stiffness = 500f)),
        exit = fadeOut(animationSpec = spring(stiffness = 500f)),
        modifier = Modifier.fillMaxSize()
    ) {
        val menuMsg = selectedMenuMsg
        if (menuMsg != null) {
            val hasMedia = menuMsg.mediaPath.isNotBlank() && File(menuMsg.mediaPath).exists()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (palette.isDark) 0.62f else 0.35f))
                    .clickable { selectedMenuMsg = null },
                contentAlignment = Alignment.Center
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = scaleIn(
                        initialScale = 0.88f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
                    ) + fadeIn(),
                    exit = scaleOut(targetScale = 0.90f) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp),
                        horizontalAlignment = if (menuMsg.isFromMe) Alignment.End else Alignment.Start
                    ) {
                        // Focused Bubble Preview
                        Box(
                            modifier = Modifier
                                .widthIn(max = 260.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    when {
                                        menuMsg.isDeleted -> palette.bubbleDeletedBg
                                        menuMsg.isFromMe -> palette.bubbleOutgoing
                                        else -> palette.bubbleIncoming
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = menuMsg.text.ifBlank {
                                    NyxFormatters.mediaBadgeLabel(menuMsg.mediaType, menuMsg.isViewOnce)
                                },
                                color = if (menuMsg.isFromMe && !menuMsg.isDeleted) Color.White else palette.textPrimary,
                                fontSize = 15.sp,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Apple iOS Grouped Action Menu Card
                        Column(
                            modifier = Modifier
                                .width(236.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(palette.surfaceElevated)
                                .border(0.6.dp, palette.divider.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        ) {
                            if (menuMsg.text.isNotBlank()) {
                                IosContextActionRow(
                                    label = "Salin Teks",
                                    icon = NyxIcons.Chats,
                                    onClick = {
                                        NyxFormatters.copyToClipboard(context, "Pesan Nyx", menuMsg.text, "Pesan disalin")
                                        selectedMenuMsg = null
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = palette.divider.copy(alpha = 0.6f))
                            }
                            if (hasMedia) {
                                IosContextActionRow(
                                    label = if (menuMsg.mediaType == "video") "Putar Video" else "Lihat Media",
                                    icon = if (menuMsg.mediaType == "video") NyxIcons.Play else NyxIcons.ViewOnceEye,
                                    onClick = {
                                        selectedMenuMsg = null
                                        onPreviewMedia(menuMsg)
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = palette.divider.copy(alpha = 0.6f))
                                IosContextActionRow(
                                    label = "Simpan ke Galeri",
                                    icon = NyxIcons.Download,
                                    onClick = {
                                        selectedMenuMsg = null
                                        scope.launch {
                                            val res = NyxEngineClient.saveMediaToGallery(context, menuMsg)
                                            res.onSuccess { path ->
                                                Toast.makeText(context, "Tersimpan di $path", Toast.LENGTH_LONG).show()
                                            }.onFailure { err ->
                                                Toast.makeText(context, err.message ?: "Gagal menyimpan", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = palette.divider.copy(alpha = 0.6f))
                            }
                            IosContextActionRow(
                                label = "Info Pesan",
                                icon = NyxIcons.ShieldCheck,
                                onClick = {
                                    val tags = buildList {
                                        if (menuMsg.isViewOnce) add("Sekali Lihat")
                                        if (menuMsg.isDeleted) add("Dihapus")
                                    }.joinToString(" • ")
                                    val info = NyxFormatters.formatFullDateTime(menuMsg.timestamp) +
                                        if (tags.isNotBlank()) " ($tags)" else ""
                                    Toast.makeText(context, info, Toast.LENGTH_LONG).show()
                                    selectedMenuMsg = null
                                }
                            )
                            HorizontalDivider(thickness = 0.5.dp, color = palette.divider.copy(alpha = 0.6f))
                            IosContextActionRow(
                                label = "Hapus dari Nyx",
                                icon = NyxIcons.DeletedRadar,
                                tintColor = palette.danger,
                                onClick = {
                                    selectedMenuMsg = null
                                    onDeleteMessage(menuMsg)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun IosContextActionRow(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tintColor: Color? = null,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val fg = tintColor ?: palette.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Normal,
            color = fg
        )
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun IosMessageBubble(
    msg: WaMessage,
    sameAsPrev: Boolean,
    sameAsNext: Boolean,
    onLongPress: () -> Unit,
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
        topStart = if (!alignEnd && sameAsPrev) 6.dp else 19.dp,
        topEnd = if (alignEnd && sameAsPrev) 6.dp else 19.dp,
        bottomStart = if (alignEnd) 19.dp else if (sameAsNext) 6.dp else 5.dp,
        bottomEnd = if (!alignEnd) 19.dp else if (sameAsNext) 6.dp else 5.dp
    )

    val hasMediaFile = msg.mediaPath.isNotBlank() && File(msg.mediaPath).exists()
    val isVisualMedia = hasMediaFile &&
        (msg.mediaType == "image" || msg.mediaType == "video" || msg.mediaType == "sticker")

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (alignEnd) Alignment.End else Alignment.Start
    ) {
        if (!alignEnd && !sameAsPrev && msg.senderName.isNotBlank() && msg.chatJid.endsWith("@g.us")) {
            Text(
                text = msg.senderName,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textMuted,
                modifier = Modifier.padding(start = 10.dp, bottom = 2.dp)
            )
        }

        Column(
            modifier = Modifier
                .widthIn(max = 276.dp)
                .clip(shape)
                .background(bubbleBg)
                .then(
                    if (msg.isDeleted) Modifier.border(0.8.dp, palette.bubbleDeletedBorder, shape)
                    else Modifier
                )
                .combinedClickable(
                    onClick = {
                        if (isVisualMedia) onPreviewMedia()
                    },
                    onLongClick = onLongPress
                )
                .padding(
                    horizontal = if (isVisualMedia && msg.text.isBlank()) 4.dp else 12.dp,
                    vertical = if (isVisualMedia && msg.text.isBlank()) 4.dp else 7.dp
                )
        ) {
            if (msg.isViewOnce || msg.isDeleted) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(
                        start = if (isVisualMedia && msg.text.isBlank()) 6.dp else 0.dp,
                        top = if (isVisualMedia && msg.text.isBlank()) 4.dp else 0.dp,
                        bottom = 4.dp
                    )
                ) {
                    if (msg.isViewOnce) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.accent.copy(alpha = if (alignEnd) 0.35f else 0.2f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "1× Sekali Lihat",
                                fontSize = 10.sp,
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
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "Dihapus",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.danger
                            )
                        }
                    }
                }
            }

            if (isVisualMedia) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(196.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Color.Black.copy(alpha = 0.2f))
                        .clickable(onClick = onPreviewMedia)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(File(msg.mediaPath))
                            .crossfade(true)
                            .build(),
                        contentDescription = "Media",
                        contentScale = if (msg.mediaType == "sticker") ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (msg.mediaType == "video") {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Play,
                                contentDescription = "Putar",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.62f))
                            .bouncyClickable(onClick = onDownloadMedia),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Download,
                            contentDescription = "Simpan",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                if (msg.text.isNotBlank()) Spacer(Modifier.height(6.dp))
            } else if (hasMediaFile) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.14f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = NyxIcons.AudioWave,
                        contentDescription = null,
                        tint = textColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = NyxFormatters.mediaBadgeLabel(msg.mediaType, msg.isViewOnce),
                        color = textColor,
                        fontSize = 13.5.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .bouncyClickable(onClick = onDownloadMedia),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Download,
                            contentDescription = "Unduh",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
                if (msg.text.isNotBlank()) Spacer(Modifier.height(4.dp))
            }

            if (msg.text.isNotBlank()) {
                Text(
                    text = msg.text,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Normal,
                    color = textColor,
                    lineHeight = 20.5.sp
                )
            } else if (!hasMediaFile && msg.mediaType.isNotBlank()) {
                Text(
                    text = NyxFormatters.mediaBadgeLabel(msg.mediaType, msg.isViewOnce),
                    fontSize = 14.sp,
                    color = metaColor
                )
            }

            Text(
                text = NyxFormatters.formatTimestamp(msg.timestamp),
                fontSize = 10.sp,
                color = metaColor,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(
                        top = 2.dp,
                        end = if (isVisualMedia && msg.text.isBlank()) 6.dp else 0.dp
                    )
            )
        }
    }
}


private fun toMillis(ts: Long): Long = if (ts in 1L..9_999_999_999L) ts * 1000L else ts

private fun isSameCalendarDay(tsA: Long, tsB: Long): Boolean {
    val calA = Calendar.getInstance().apply { timeInMillis = toMillis(tsA) }
    val calB = Calendar.getInstance().apply { timeInMillis = toMillis(tsB) }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}

private fun formatDaySeparator(ts: Long): String {
    val millis = toMillis(ts)
    val now = Calendar.getInstance()
    val target = Calendar.getInstance().apply { timeInMillis = millis }
    val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
    if (sameYear && now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)) {
        return "Hari Ini"
    }
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    if (yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
        yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    ) {
        return "Kemarin"
    }
    val pattern = if (sameYear) "d MMM" else "d MMM yyyy"
    return SimpleDateFormat(pattern, Locale("id", "ID")).format(Date(millis))
}
