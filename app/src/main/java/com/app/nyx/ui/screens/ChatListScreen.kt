package com.app.nyx.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.TypingState
import com.app.nyx.data.WaChatSummary
import com.app.nyx.ui.components.AppleMotion
import com.app.nyx.ui.components.IosTypingDots
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatTypingLabel
import com.app.nyx.ui.components.telegramLiquidGlass
import com.app.nyx.ui.theme.LocalNyxPalette
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.io.File

private enum class ChatFolder(val label: String) {
    ALL("Semua"),
    GROUPS("Grup"),
    VIEW_ONCE("Sekali Lihat"),
    DELETED("Dihapus")
}

/**
 * 1:1 Telegram iOS Liquid Glass Chat List (Nyx Edition):
 * - Floating Liquid Glass Header: [Status Pill]   Pesan [Eclipse]   [Archive Orb][Settings Orb]
 * - Horizontal circular Avatar Quick-Strip with blue (1× Sekali Lihat) / red (Dihapus) status rings
 * - Folder Tabs (Semua | Grup | Sekali Lihat | Dihapus) with slow smooth blue underline
 * - WWDC18 Rubber-Band pull-down at top reveals Archived chats smoothly
 * - Real-time animated typing indicator ("mengetik..." + liquid wave dots) in chat rows
 * - 250dp Apple HIG Context Menu on long-press (Pin, Archive, Delete)
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(
    status: EngineStatus,
    shieldEnabled: Boolean,
    chats: List<WaChatSummary>,
    typingStates: Map<String, TypingState>,
    pinnedJids: Set<String>,
    archivedJids: Set<String>,
    onToggleShield: (Boolean) -> Unit,
    onOpenChat: (WaChatSummary) -> Unit,
    onOpenPairing: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleTheme: () -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onDeleteChat: (WaChatSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    var activeFolder by remember { mutableStateOf(ChatFolder.ALL) }
    var viewingArchived by remember { mutableStateOf(false) }
    var archiveRevealedByPull by remember { mutableStateOf(false) }
    var rawPullOvershoot by remember { mutableFloatStateOf(0f) }
    var pullTriggeredHaptic by remember { mutableStateOf(false) }
    val pullThresholdPx = 110f

    val archivePullConnection = remember(listState, viewingArchived) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (viewingArchived) return Offset.Zero
                // If user pulls back up while banner is expanded, consume first
                if (available.y < 0f && rawPullOvershoot > 0f) {
                    val consumed = maxOf(available.y, -rawPullOvershoot)
                    rawPullOvershoot = (rawPullOvershoot + consumed).coerceAtLeast(0f)
                    if (rawPullOvershoot < pullThresholdPx) pullTriggeredHaptic = false
                    return Offset(0f, consumed)
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (viewingArchived || source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y > 0f && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    rawPullOvershoot = (rawPullOvershoot + available.y * 0.85f).coerceAtMost(260f)
                    if (rawPullOvershoot >= pullThresholdPx && !pullTriggeredHaptic) {
                        pullTriggeredHaptic = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (rawPullOvershoot >= pullThresholdPx && !viewingArchived) {
                    archiveRevealedByPull = true
                    viewingArchived = true
                }
                rawPullOvershoot = 0f
                pullTriggeredHaptic = false
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (rawPullOvershoot >= pullThresholdPx && !viewingArchived) {
                    archiveRevealedByPull = true
                    viewingArchived = true
                }
                rawPullOvershoot = 0f
                pullTriggeredHaptic = false
                return Velocity.Zero
            }
        }
    }
    var contextChat by remember { mutableStateOf<WaChatSummary?>(null) }
    var confirmDeleteChat by remember { mutableStateOf<WaChatSummary?>(null) }

    val rubberOffset by animateFloatAsState(
        targetValue = AppleMotion.rubberBand(rawPullOvershoot, 240f, 0.55f),
        animationSpec = AppleMotion.Smooth,
        label = "pull_rubber_band"
    )

    val archivedChats = remember(chats, archivedJids) {
        chats.filter { it.chatJid in archivedJids }
    }
    val mainChats = remember(chats, archivedJids, pinnedJids, activeFolder) {
        val visible = chats.filterNot { it.chatJid in archivedJids }
        val filtered = when (activeFolder) {
            ChatFolder.ALL -> visible
            ChatFolder.GROUPS -> visible.filter { it.chatJid.endsWith("@g.us") }
            ChatFolder.VIEW_ONCE -> visible.filter { it.viewOnceCount > 0 }
            ChatFolder.DELETED -> visible.filter { it.deletedCount > 0 }
        }
        filtered.sortedWith(
            compareByDescending<WaChatSummary> { it.chatJid in pinnedJids }
                .thenByDescending { it.lastTimestamp }
        )
    }

    // Horizontal quick-avatar strip: prioritize chats with View-Once, Deleted, Pinned, or recent activity
    val quickStripChats = remember(chats, archivedJids, pinnedJids) {
        chats
            .filterNot { it.chatJid in archivedJids }
            .sortedWith(
                compareByDescending<WaChatSummary> { it.viewOnceCount > 0 || it.deletedCount > 0 }
                    .thenByDescending { it.chatJid in pinnedJids }
                    .thenByDescending { it.lastTimestamp }
            )
            .take(12)
    }

    val statusDotColor = when {
        !shieldEnabled -> palette.textMuted
        status.loggedIn && status.connected -> palette.success
        status.loggedIn -> palette.warning
        else -> palette.accent
    }
    val statusText = when {
        !shieldEnabled -> "Off"
        status.loggedIn && status.connected -> "Aktif"
        status.loggedIn -> "Sync"
        else -> "Tautkan"
    }

    val listBackdrop = rememberLayerBackdrop {
        drawRect(palette.background)
        drawContent()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .nestedScroll(archivePullConnection)
    ) {
        // 1. Scrollable Content captured into Liquid Glass backdrop
        val displayedChats = if (viewingArchived) archivedChats else mainChats

        // Telegram-style expanding Pull-to-Archive indicator banner (matches 309106.mp4)
        val pullReady = rawPullOvershoot >= pullThresholdPx
        val pullHeightDp = (rubberOffset * 0.48f).coerceIn(0f, 64f).dp
        if (!viewingArchived && pullHeightDp > 2.dp) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 62.dp)
                    .height(pullHeightDp)
                    .background(if (pullReady) palette.success else palette.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = NyxIcons.Archive,
                        contentDescription = null,
                        tint = if (pullReady) Color.White else palette.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (pullReady) "Lepas untuk membuka arsip" else "Tarik untuk arsip",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (pullReady) Color.White else palette.textSecondary
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(listBackdrop)
                .graphicsLayer { translationY = rubberOffset },
            contentPadding = PaddingValues(top = 104.dp, bottom = 108.dp)
        ) {
            if (!viewingArchived) {
                // Telegram iOS Horizontal Avatar Quick-Strip
                if (quickStripChats.isNotEmpty()) {
                    item(key = "avatar_quick_strip") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(quickStripChats, key = { "strip_${it.chatJid}" }) { item ->
                                TelegramStoryAvatarItem(
                                    chat = item,
                                    isTyping = typingStates[item.chatJid] != null,
                                    onClick = { onOpenChat(item) }
                                )
                            }
                        }
                    }
                }

                // Telegram iOS Folder Tabs with slow smooth active blue underline
                item(key = "folder_tabs") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp)
                        ) {
                            ChatFolder.entries.forEach { folder ->
                                val selected = folder == activeFolder
                                val underlineWidth by animateDpAsState(
                                    targetValue = if (selected) 36.dp else 0.dp,
                                    animationSpec = AppleMotion.snappy(),
                                    label = "folder_underline_${folder.name}"
                                )
                                Column(
                                    modifier = Modifier
                                        .clickable {
                                            if (activeFolder != folder) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                activeFolder = folder
                                            }
                                        }
                                        .padding(top = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = folder.label,
                                        fontSize = 14.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        color = if (selected) palette.accent else palette.textMuted
                                    )
                                    Spacer(Modifier.height(7.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(underlineWidth)
                                            .height(2.5.dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(palette.accent)
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = palette.divider.copy(alpha = 0.7f)
                        )
                    }
                }

                // Telegram iOS "Diarsipkan" row (visible when archived chats exist or pulled down)
                if (archivedChats.isNotEmpty() || archiveRevealedByPull) {
                    item(key = "archived_banner") {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewingArchived = true }
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(palette.surfaceElevated),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = NyxIcons.Archive,
                                        contentDescription = "Diarsipkan",
                                        tint = palette.accent,
                                        modifier = Modifier.size(23.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Diarsipkan",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = if (archivedChats.isEmpty()) {
                                            "Tahan chat untuk memindahkan ke Arsip"
                                        } else {
                                            archivedChats.joinToString(", ") { it.chatName }
                                        },
                                        fontSize = 13.5.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (archivedChats.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(palette.textMuted.copy(alpha = 0.22f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "${archivedChats.size}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = palette.textPrimary
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 82.dp),
                                thickness = 0.5.dp,
                                color = palette.divider.copy(alpha = 0.6f)
                            )
                        }
                    }
                }
            }

            if (displayedChats.isEmpty()) {
                item(key = "empty_state") {
                    EmptyChatsCard(
                        viewingArchived = viewingArchived,
                        loggedIn = status.loggedIn,
                        shieldEnabled = shieldEnabled,
                        activeFolder = activeFolder,
                        onOpenPairing = onOpenPairing,
                        onEnableShield = { onToggleShield(true) }
                    )
                }
            } else {
                items(displayedChats, key = { it.chatJid }) { chat ->
                    TelegramChatRow(
                        chat = chat,
                        typing = typingStates[chat.chatJid],
                        isPinned = !viewingArchived && chat.chatJid in pinnedJids,
                        onClick = { onOpenChat(chat) },
                        onLongPress = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            contextChat = chat
                        }
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(start = 82.dp),
                        thickness = 0.5.dp,
                        color = palette.divider.copy(alpha = 0.55f)
                    )
                }
            }
        }

        // 2. Floating 1:1 Telegram iOS Liquid Glass Top Bar
        // Geometry: [Status Pill]   Pesan [Eclipse]   [Archive Orb] [Settings Orb]
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            if (viewingArchived) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .bouncyClickable(scaleDown = 0.90f) { viewingArchived = false }
                            .telegramLiquidGlass(
                                backdrop = listBackdrop,
                                shape = CircleShape,
                                isDark = palette.isDark
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Back,
                            contentDescription = "Kembali",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    Text(
                        text = "Diarsipkan",
                        fontSize = 17.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )

                    Spacer(Modifier.size(40.dp))
                }
            } else {
                // Left: Frosted Liquid Glass Status Pill (42dp comfortable HIG height)
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .height(42.dp)
                        .bouncyClickable(scaleDown = 0.92f) {
                            if (!status.loggedIn) onOpenPairing() else onOpenSettings()
                        }
                        .telegramLiquidGlass(
                            backdrop = listBackdrop,
                            shape = RoundedCornerShape(21.dp),
                            isDark = palette.isDark
                        )
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    Text(
                        text = statusText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textPrimary
                    )
                }

                // Center: Compact "Pesan" + subtle Nyx Eclipse Eye badge
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Pesan",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.2).sp,
                        color = palette.textPrimary
                    )
                    Icon(
                        imageVector = NyxIcons.EclipseEye,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }

                // Right: Single 44dp Apple HIG Liquid Glass Dark/Light Mode Toggle Orb
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(44.dp)
                        .bouncyClickable(scaleDown = 0.90f) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleTheme()
                        }
                        .telegramLiquidGlass(
                            backdrop = listBackdrop,
                            shape = CircleShape,
                            isDark = palette.isDark
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (palette.isDark) NyxIcons.Sun else NyxIcons.Moon,
                        contentDescription = if (palette.isDark) "Mode Terang" else "Mode Gelap",
                        tint = palette.textPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
        }

        // 3. 250dp Apple/Telegram iOS Long-Press Context Menu Overlay (slow & smooth)
        AnimatedVisibility(
            visible = contextChat != null,
            enter = fadeIn(animationSpec = tween(320)),
            exit = fadeOut(animationSpec = tween(260)),
            modifier = Modifier.fillMaxSize()
        ) {
            val target = contextChat
            if (target != null) {
                val isPinned = target.chatJid in pinnedJids
                val isArchived = target.chatJid in archivedJids
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = if (palette.isDark) 0.64f else 0.36f))
                        .clickable { contextChat = null },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedVisibility(
                        visible = true,
                        enter = scaleIn(
                            initialScale = 0.90f,
                            animationSpec = AppleMotion.Snappy
                        ) + fadeIn(tween(300)),
                        exit = scaleOut(targetScale = 0.94f) + fadeOut(tween(220))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            // Focused Chat Preview Card
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.surfaceElevated)
                                    .border(
                                        0.6.dp,
                                        palette.divider.copy(alpha = 0.6f),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ChatAvatarCircle(chat = target, sizeDp = 46)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = target.chatName,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = palette.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = target.lastText.ifBlank {
                                            NyxFormatters.mediaBadgeLabel(target.lastMediaType, target.viewOnceCount > 0)
                                        },
                                        fontSize = 13.5.sp,
                                        color = palette.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Spacer(Modifier.height(10.dp))

                            // 250dp iOS HIG Grouped Action Menu
                            Column(
                                modifier = Modifier
                                    .width(250.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.surfaceElevated)
                                    .border(
                                        0.6.dp,
                                        palette.divider.copy(alpha = 0.6f),
                                        RoundedCornerShape(18.dp)
                                    )
                            ) {
                                if (!isArchived) {
                                    ChatContextMenuRow(
                                        label = if (isPinned) "Lepas Sematan" else "Sematkan Chat",
                                        icon = NyxIcons.Pin,
                                        onClick = {
                                            onTogglePin(target.chatJid)
                                            contextChat = null
                                        }
                                    )
                                    HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                }
                                ChatContextMenuRow(
                                    label = if (isArchived) "Keluarkan dari Arsip" else "Arsipkan Chat",
                                    icon = NyxIcons.Archive,
                                    onClick = {
                                        onToggleArchive(target.chatJid)
                                        contextChat = null
                                    }
                                )
                                HorizontalDivider(thickness = 0.5.dp, color = palette.divider)
                                ChatContextMenuRow(
                                    label = "Hapus Chat dari Nyx",
                                    icon = NyxIcons.DeletedRadar,
                                    tint = palette.danger,
                                    onClick = {
                                        contextChat = null
                                        confirmDeleteChat = target
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Delete Chat Confirmation Dialog
        val delChat = confirmDeleteChat
        if (delChat != null) {
            AlertDialog(
                onDismissRequest = { confirmDeleteChat = null },
                containerColor = palette.surfaceElevated,
                title = {
                    Text(
                        text = "Hapus Chat dari Nyx?",
                        color = palette.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                text = {
                    Text(
                        text = "Semua riwayat pesan & media dari \"${delChat.chatName}\" di Nyx akan dihapus permanen. Chat asli di WhatsApp tidak terpengaruh.",
                        color = palette.textSecondary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteChat = null
                        onDeleteChat(delChat)
                    }) {
                        Text("Hapus", color = palette.danger, fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmDeleteChat = null }) {
                        Text("Batal", color = palette.textMuted)
                    }
                }
            )
        }
    }
}

@Composable
private fun TelegramStoryAvatarItem(
    chat: WaChatSummary,
    isTyping: Boolean,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val ringBrush = when {
        isTyping -> Brush.linearGradient(listOf(palette.accent, Color(0xFF5AC8FA)))
        chat.deletedCount > 0 -> Brush.linearGradient(listOf(palette.danger, Color(0xFFFF9F0A)))
        chat.viewOnceCount > 0 -> Brush.linearGradient(listOf(palette.accent, Color(0xFF32ADE6)))
        else -> Brush.linearGradient(
            listOf(palette.divider.copy(alpha = 0.85f), palette.divider.copy(alpha = 0.45f))
        )
    }
    val shortName = remember(chat.chatName) {
        chat.chatName.trim()
    }

    Column(
        modifier = Modifier
            .width(74.dp)
            .bouncyClickable(scaleDown = 0.90f, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(62.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .border(2.dp, ringBrush, CircleShape)
                    .padding(3.dp),
                contentAlignment = Alignment.Center
            ) {
                ChatAvatarCircle(chat = chat, sizeDp = 50)
            }
            if (chat.viewOnceCount > 0 || chat.deletedCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(palette.background)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(if (chat.deletedCount > 0) palette.danger else palette.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (chat.deletedCount > 0) "!" else "1×",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = shortName,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = if (isTyping) palette.accent else palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun ChatContextMenuRow(
    label: String,
    icon: ImageVector,
    tint: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val resolvedTint = if (tint != Color.Unspecified) tint else palette.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 15.5.sp,
            fontWeight = FontWeight.Medium,
            color = resolvedTint
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = resolvedTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TelegramChatRow(
    chat: WaChatSummary,
    typing: TypingState?,
    isPinned: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val isGroup = chat.chatJid.endsWith("@g.us")
    val preview = when {
        chat.lastText.isNotBlank() -> chat.lastText
        chat.lastMediaType.isNotBlank() -> NyxFormatters.mediaBadgeLabel(
            chat.lastMediaType,
            chat.viewOnceCount > 0
        )
        else -> "Pesan WhatsApp"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongPress
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ChatAvatarCircle(chat = chat, sizeDp = 54)

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = chat.chatName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = NyxFormatters.formatTimestamp(chat.lastTimestamp),
                    fontSize = 12.5.sp,
                    color = palette.textMuted
                )
            }

            Spacer(Modifier.height(3.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = typing,
                        transitionSpec = {
                            fadeIn(tween(340)) togetherWith fadeOut(tween(260))
                        },
                        label = "chat_row_typing"
                    ) { activeTyping ->
                        if (activeTyping != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                IosTypingDots(
                                    color = palette.accent,
                                    dotSize = 4.5.dp,
                                    spacing = 2.5.dp,
                                    bounceHeightPx = 3.5f
                                )
                                Text(
                                    text = formatTypingLabel(activeTyping, isGroup, short = true),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = preview,
                                fontSize = 14.sp,
                                color = palette.textSecondary,
                                maxLines = 2,
                                lineHeight = 18.sp,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 8.dp)
                ) {
                    if (chat.viewOnceCount > 0) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .clip(CircleShape)
                                .background(palette.accent)
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "1×",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                    if (chat.deletedCount > 0) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 22.dp, minHeight = 22.dp)
                                .clip(CircleShape)
                                .background(palette.danger)
                                .padding(horizontal = 5.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${chat.deletedCount}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1
                            )
                        }
                    }
                    if (isPinned) {
                        Icon(
                            imageVector = NyxIcons.Pin,
                            contentDescription = "Disematkan",
                            tint = palette.textMuted,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatAvatarCircle(
    chat: WaChatSummary,
    sizeDp: Int
) {
    val palette = LocalNyxPalette.current
    val hasAvatar = chat.avatarPath.isNotBlank() && File(chat.avatarPath).exists()
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(palette.accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        if (hasAvatar) {
            AsyncImage(
                model = File(chat.avatarPath),
                contentDescription = chat.chatName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = NyxFormatters.initialsFor(chat.chatName),
                color = palette.accent,
                fontWeight = FontWeight.Bold,
                fontSize = (sizeDp * 0.34f).sp
            )
        }
    }
}

@Composable
private fun EmptyChatsCard(
    viewingArchived: Boolean,
    loggedIn: Boolean,
    shieldEnabled: Boolean,
    activeFolder: ChatFolder,
    onOpenPairing: () -> Unit,
    onEnableShield: () -> Unit
) {
    val palette = LocalNyxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(palette.surfaceElevated),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (viewingArchived) NyxIcons.Archive else NyxIcons.EclipseEye,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = when {
                viewingArchived -> "Belum ada chat diarsipkan"
                !shieldEnabled -> "Shield Nyx Nonaktif"
                !loggedIn -> "Tautkan WhatsApp"
                activeFolder != ChatFolder.ALL -> "Kosong di ${activeFolder.label}"
                else -> "Menunggu pesan masuk"
            },
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = palette.textPrimary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = when {
                viewingArchived -> "Tahan lama chat mana saja untuk menyimpannya di sini."
                !shieldEnabled -> "Aktifkan Shield Nyx untuk menangkap pesan masuk, Sekali Lihat, dan anti-hapus."
                !loggedIn -> "Tautkan akun WhatsApp dengan kode 8 digit langsung di perangkat ini."
                activeFolder != ChatFolder.ALL -> "Belum ada pesan pada kategori ini."
                else -> "Semua pesan WhatsApp yang masuk akan tersimpan otomatis secara lokal."
            },
            fontSize = 14.sp,
            color = palette.textSecondary,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
        if (!viewingArchived && (!shieldEnabled || !loggedIn)) {
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.accent)
                    .bouncyClickable {
                        if (!shieldEnabled) onEnableShield() else onOpenPairing()
                    }
                    .padding(horizontal = 22.dp, vertical = 12.dp)
            ) {
                Text(
                    text = if (!shieldEnabled) "Aktifkan Shield" else "Tautkan Sekarang",
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
