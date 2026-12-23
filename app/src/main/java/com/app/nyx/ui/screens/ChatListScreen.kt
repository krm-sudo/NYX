package com.app.nyx.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.io.File
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.WaChatSummary
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette

/**
 * Authentic Apple Messages (iOS 26) chat list with Large Title, clean status pill, and inset hairline dividers.
 */
@Composable
fun ChatListScreen(
    status: EngineStatus,
    shieldEnabled: Boolean,
    chats: List<WaChatSummary>,
    onToggleShield: (Boolean) -> Unit,
    onOpenChat: (WaChatSummary) -> Unit,
    onOpenPairing: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
        contentPadding = PaddingValues(top = 4.dp, bottom = 124.dp)
    ) {
        // iOS Navigation Bar + Large Title
        item(key = "ios_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Compact iOS Status & Quick Power Pill
                    val dotColor = when {
                        !shieldEnabled -> palette.textMuted
                        status.loggedIn && status.connected -> palette.success
                        status.loggedIn -> palette.warning
                        else -> palette.accent
                    }
                    val statusLabel = when {
                        !shieldEnabled -> "Nonaktif (Hemat Baterai)"
                        status.loggedIn && status.connected -> "Aktif"
                        status.loggedIn -> "Menghubungkan..."
                        else -> "Tautkan WA"
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(palette.surface)
                            .bouncyClickable {
                                if (!shieldEnabled) {
                                    onToggleShield(true)
                                } else if (!status.loggedIn) {
                                    onOpenPairing()
                                } else {
                                    onToggleShield(false)
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            text = statusLabel,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textPrimary
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .bouncyClickable(onClick = onRefresh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Refresh,
                                contentDescription = "Segarkan",
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .bouncyClickable(onClick = onOpenSettings),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Settings,
                                contentDescription = "Pengaturan",
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = "Pesan",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.8).sp,
                    color = palette.textPrimary
                )

                Spacer(Modifier.height(10.dp))

                // Authentic iOS Messages Search Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(palette.surface)
                        .clickable(onClick = onOpenSearch)
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = NyxIcons.Search,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Cari",
                        color = palette.textMuted,
                        fontSize = 15.sp
                    )
                }
            }
        }

        // Clean Apple-style Onboarding Hero Card ONLY when not yet paired
        if (!status.loggedIn) {
            item(key = "connect_hero") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surface)
                        .padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF0B0D17)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Phantom,
                            contentDescription = "NYX",
                            tint = Color(0xFFF5F7FF),
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Mulai dengan NYX",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Tautkan WhatsApp pakai kode 8 digit untuk melihat foto Sekali Lihat, pesan terhapus, dan baca tanpa centang biru.",
                        fontSize = 14.sp,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                    Spacer(Modifier.height(18.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.accent)
                            .bouncyClickable(onClick = onOpenPairing),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Tautkan WhatsApp",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    }
                }
            }
        } else if (chats.isEmpty()) {
            item(key = "waiting_chats") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp, vertical = 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = NyxIcons.Chats,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Siap Menangkap Pesan",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Semua chat baru, View-Once, dan pesan yang ditarik akan langsung tampil di sini.",
                        fontSize = 14.sp,
                        color = palette.textSecondary,
                        textAlign = TextAlign.Center,
                        lineHeight = 20.sp
                    )
                }
            }
        }

        if (chats.isNotEmpty()) {
            itemsIndexed(chats, key = { _, item -> item.chatJid }) { idx, chat ->
                IosMessageRow(
                    chat = chat,
                    showDivider = idx < chats.lastIndex,
                    onClick = { onOpenChat(chat) }
                )
            }
        }
    }
}

@Composable
private fun IosMessageRow(
    chat: WaChatSummary,
    showDivider: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val avatarColor = NyxFormatters.avatarColorFor(chat.chatJid)
    val preview = when {
        chat.lastText.isNotBlank() -> chat.lastText
        chat.lastMediaType.isNotBlank() -> NyxFormatters.mediaBadgeLabel(chat.lastMediaType, false)
        else -> "Pesan tersimpan"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val ctx = LocalContext.current
            val hasAvatar = chat.avatarPath.isNotBlank() && File(chat.avatarPath).exists()
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(avatarColor.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                if (hasAvatar) {
                    AsyncImage(
                        model = ImageRequest.Builder(ctx)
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
                        fontSize = 17.sp
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") },
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.5.sp,
                        color = palette.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = NyxFormatters.formatTimestamp(chat.lastTimestamp),
                            fontSize = 13.5.sp,
                            color = palette.textMuted
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            imageVector = NyxIcons.ChevronRight,
                            contentDescription = null,
                            tint = palette.textMuted.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }

                Spacer(Modifier.height(3.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = preview,
                        fontSize = 14.5.sp,
                        color = palette.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 19.sp,
                        modifier = Modifier.weight(1f)
                    )
                    if (chat.viewOnceCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.accentSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "1× ${chat.viewOnceCount}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent
                            )
                        }
                    }
                    if (chat.deletedCount > 0) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.dangerSoft)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = "${chat.deletedCount}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.danger
                            )
                        }
                    }
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 82.dp, end = 16.dp),
                thickness = 0.5.dp,
                color = palette.divider
            )
        }
    }
}
