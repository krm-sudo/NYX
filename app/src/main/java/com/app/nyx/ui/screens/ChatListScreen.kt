package com.app.nyx.ui.screens

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.TypingState
import com.app.nyx.data.WaChatSummary
import com.app.nyx.data.WaStatusGroup
import com.app.nyx.ui.components.AppleMotion
import com.app.nyx.ui.components.IosTypingDots
import com.app.nyx.ui.components.NyxGhostPeekIcon
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.formatChatTime
import com.app.nyx.ui.components.formatTypingLabel
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

private enum class ChatFilter(val label: String) {
    ALL("Semua"),
    GROUPS("Grup"),
    VIEW_ONCE("Sekali Lihat"),
    DELETED("Dihapus")
}

/**
 * Total Rebuild — Unslopped Beeper Nocturnal Instrument Chat List Screen:
 * - Quiet 56dp solid header (Ghost Peek 30dp + "Nyx" 24sp Medium + 10dp Aktif pill + morphing Sun/Moon toggle)
 * - Clean WhatsApp Status strip (Nyx Mode, HD avatars)
 * - Segmented underline filter bar (8dp raised active pill + 1dp bottom hairline, ZERO bloated purple capsules)
 * - Clean inset 12dp "Diarsipkan" row (48dp height, generous spacing, NEVER clipped/mepet)
 * - Flat 72dp Beeper rows with 44dp circular HD avatar, 76dp inset divider, tabular mono timestamp,
 *   and quiet mono text counters ("1×" violet / "1" crimson — ZERO circles/buletan!)
 * - PART 10 Clean Swipe: only foreground row translates smoothly; rounded 12dp action pills sit neatly behind
 * - PART 11 Clean Long-Press: renders in Dialog ABOVE NyxLiquidDock so Hapus is NEVER covered
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChatListScreen(
    status: EngineStatus,
    shieldEnabled: Boolean,
    chats: List<WaChatSummary>,
    statuses: List<WaStatusGroup>,
    typingStates: Map<String, TypingState>,
    pinnedJids: Set<String>,
    archivedJids: Set<String>,
    onToggleShield: (Boolean) -> Unit,
    onOpenChat: (WaChatSummary) -> Unit,
    onOpenStatus: (WaStatusGroup) -> Unit,
    onOpenPairing: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleTheme: () -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onDeleteChat: (WaChatSummary) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current
    val haptic = LocalHapticFeedback.current

    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var showArchivedView by remember { mutableStateOf(false) }
    var archiveRowRevealed by remember { mutableStateOf(false) }
    var contextMenuChat by remember { mutableStateOf<WaChatSummary?>(null) }

    val listState = rememberLazyListState()
    var pullAccum by remember { mutableFloatStateOf(0f) }

    val archiveNestedScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!showArchivedView && archiveRowRevealed && available.y < -18f) {
                    archiveRowRevealed = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (!showArchivedView && listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0) {
                    if (available.y > 0f) {
                        pullAccum += available.y
                        if (pullAccum > 80f && !archiveRowRevealed) {
                            archiveRowRevealed = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            pullAccum = 0f
                        }
                    } else {
                        pullAccum = 0f
                    }
                }
                return Offset.Zero
            }
        }
    }

    val archivedChats = remember(chats, archivedJids) {
        chats.filter { it.chatJid in archivedJids }
    }
    val activeChats = remember(chats, archivedJids, pinnedJids, selectedFilter) {
        val base = chats.filter { it.chatJid !in archivedJids }
        val filtered = when (selectedFilter) {
            ChatFilter.ALL -> base
            ChatFilter.GROUPS -> base.filter { it.chatJid.endsWith("@g.us") }
            ChatFilter.VIEW_ONCE -> base.filter { it.viewOnceCount > 0 }
            ChatFilter.DELETED -> base.filter { it.deletedCount > 0 }
        }
        filtered.sortedWith(
            compareByDescending<WaChatSummary> { it.chatJid in pinnedJids }
                .thenByDescending { it.lastTimestamp }
        )
    }

    val displayedChats = if (showArchivedView) archivedChats else activeChats
    val isLive = shieldEnabled && status.loggedIn

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .nestedScroll(archiveNestedScroll)
    ) {
        // 1. QUIET 56DP BEEPER HEADER
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (showArchivedView) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                            .bouncyClickable { showArchivedView = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Back,
                            contentDescription = "Kembali",
                            tint = c.textPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = "Diarsipkan",
                        color = c.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.4).sp
                    )
                } else {
                    NyxGhostPeekIcon(size = 30.dp)
                    Text(
                        text = "Nyx",
                        color = c.textPrimary,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = (-0.5).sp
                    )
                }
            }

            if (!showArchivedView) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Quiet 10dp rounded Aktif/Terputus pill (NO Liquid Glass)
                    Row(
                        modifier = Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                            .bouncyClickable(scaleDown = 0.96f) {
                                if (!status.loggedIn) onOpenPairing() else onOpenSettings()
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isLive) c.success else c.danger)
                        )
                        Text(
                            text = when {
                                isLive -> "Aktif"
                                !status.loggedIn -> "Tautkan"
                                else -> "Mati"
                            },
                            color = c.textPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Theme toggle with silky 420ms morphing Sun <-> Moon icon
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surface)
                            .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                            .bouncyClickable(scaleDown = 0.94f) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleTheme()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = c.isDark,
                            transitionSpec = {
                                (fadeIn(tween(420)) + scaleIn(initialScale = 0.65f, animationSpec = tween(420)))
                                    .togetherWith(fadeOut(tween(300)) + scaleOut(targetScale = 0.65f, animationSpec = tween(300)))
                            },
                            label = "theme_icon_morph"
                        ) { dark ->
                            Icon(
                                imageVector = if (dark) NyxIcons.Sun else NyxIcons.Moon,
                                contentDescription = "Ganti Tema",
                                tint = c.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 2. WHATSAPP STATUS STRIP (Nyx Mode, shown cleanly when statuses exist)
        if (!showArchivedView && statuses.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(statuses, key = { it.senderJid }) { grp ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(58.dp)
                            .bouncyClickable(scaleDown = 0.94f) { onOpenStatus(grp) }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .border(1.8.dp, c.accent, CircleShape)
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(c.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            val avFile = remember(grp.avatarPath) {
                                if (grp.avatarPath.isNotBlank()) File(grp.avatarPath) else null
                            }
                            if (avFile != null && avFile.exists()) {
                                AsyncImage(
                                    model = avFile,
                                    contentDescription = grp.senderName,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = grp.senderName.take(2).uppercase(),
                                    color = c.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = grp.senderName,
                            color = c.textSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. SEGMENTED FILTER BAR + HAIRLINE (NO bloated purple capsules!)
        if (!showArchivedView) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChatFilter.entries.forEach { f ->
                    val active = selectedFilter == f
                    val bg by animateColorAsState(
                        targetValue = if (active) c.surfaceElevated else Color.Transparent,
                        animationSpec = tween(360),
                        label = "filter_bg"
                    )
                    val fg by animateColorAsState(
                        targetValue = if (active) c.textPrimary else c.textMuted,
                        animationSpec = tween(360),
                        label = "filter_fg"
                    )
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(bg)
                            .clickable { selectedFilter = f }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = f.label,
                            color = fg,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            HorizontalDivider(color = c.divider, thickness = 1.dp)
        }

        // 4. INSET ARCHIVE ROW (12dp radius, 48dp height, NEVER clipped/mepet!)
        val showArchiveBanner = !showArchivedView && (archivedChats.isNotEmpty() || archiveRowRevealed)
        AnimatedVisibility(
            visible = showArchiveBanner,
            enter = expandVertically(animationSpec = AppleMotion.sheetOpen()) + fadeIn(tween(340)),
            exit = shrinkVertically(animationSpec = AppleMotion.sheetOpen()) + fadeOut(tween(260))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surface)
                    .border(1.dp, c.divider, RoundedCornerShape(12.dp))
                    .bouncyClickable(scaleDown = 0.98f) { showArchivedView = true }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = NyxIcons.Archive,
                        contentDescription = null,
                        tint = c.textSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = "Diarsipkan",
                        color = c.textSecondary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = archivedChats.size.toString(),
                    color = c.textMuted,
                    fontFamily = NyxMonoFontFamily,
                    fontSize = 12.sp
                )
            }
        }

        // 5. FLAT BEEPER CHAT LIST (72dp rows, 76dp inset divider, ZERO circles/buletan!)
        if (displayedChats.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(bottom = 110.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    NyxGhostPeekIcon(size = 48.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = when {
                            showArchivedView -> "Belum ada chat diarsipkan"
                            !status.loggedIn -> "WhatsApp belum tertaut"
                            else -> "Belum ada percakapan"
                        },
                        color = c.textSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (!status.loggedIn && !showArchivedView) {
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.ctaBg)
                                .bouncyClickable { onOpenPairing() }
                                .padding(horizontal = 18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tautkan WhatsApp",
                                color = c.ctaText,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 124.dp)
            ) {
                itemsIndexed(displayedChats, key = { _, chat -> chat.chatJid }) { idx, chat ->
                    val isPinned = chat.chatJid in pinnedJids
                    val isArchived = chat.chatJid in archivedJids
                    SwipeableBeeperChatRow(
                        isPinned = isPinned,
                        isArchived = isArchived,
                        onSwipePin = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePin(chat.chatJid)
                        },
                        onSwipeArchive = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onToggleArchive(chat.chatJid)
                        }
                    ) {
                        BeeperChatRow(
                            chat = chat,
                            typing = typingStates[chat.chatJid],
                            isPinned = isPinned,
                            showDivider = idx < displayedChats.lastIndex,
                            onClick = { onOpenChat(chat) },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                contextMenuChat = chat
                            }
                        )
                    }
                }
            }
        }
    }

    // PART 11 FIX: Long-Press Action Menu in Dialog ABOVE NyxLiquidDock (NEVER blocked by Dock!)
    contextMenuChat?.let { target ->
        val pinned = target.chatJid in pinnedJids
        val archived = target.chatJid in archivedJids
        Dialog(
            onDismissRequest = { contextMenuChat = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.56f))
                    .clickable { contextMenuChat = null },
                contentAlignment = Alignment.BottomCenter
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 20.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(c.surface)
                        .border(1.dp, c.hairlineStrong, RoundedCornerShape(20.dp))
                        .clickable(enabled = false) {}
                        .padding(16.dp)
                ) {
                    // Header preview of selected chat
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(bottom = 14.dp)
                    ) {
                        ChatAvatarCircle(chat = target, sizeDp = 40)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.chatName.ifBlank { target.chatJid.substringBefore("@") },
                                color = c.textPrimary,
                                fontSize = 15.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = target.lastText.ifBlank { target.lastMediaType.ifBlank { "Percakapan" } },
                                color = c.textSecondary,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    HorizontalDivider(color = c.divider, thickness = 1.dp)
                    Spacer(Modifier.height(6.dp))

                    BeeperMenuActionRow(
                        label = if (pinned) "Lepas Sematan" else "Sematkan Chat",
                        icon = NyxIcons.Pin,
                        tint = c.accent
                    ) {
                        contextMenuChat = null
                        onTogglePin(target.chatJid)
                    }
                    BeeperMenuActionRow(
                        label = if (archived) "Keluarkan dari Arsip" else "Arsipkan Chat",
                        icon = NyxIcons.Archive,
                        tint = c.warning
                    ) {
                        contextMenuChat = null
                        onToggleArchive(target.chatJid)
                    }
                    BeeperMenuActionRow(
                        label = "Hapus Chat Lokal",
                        icon = NyxIcons.DeletedRadar,
                        tint = c.danger
                    ) {
                        contextMenuChat = null
                        onDeleteChat(target)
                    }
                }
            }
        }
    }
}

/**
 * PART 10 FIX: Only the foreground row translates smoothly; behind it sit clean
 * rounded 12dp action pills with margin (ZERO sharp 90° blocks sticking to screen edge!)
 */
@Composable
private fun SwipeableBeeperChatRow(
    isPinned: Boolean,
    isArchived: Boolean,
    onSwipePin: () -> Unit,
    onSwipeArchive: () -> Unit,
    content: @Composable () -> Unit
) {
    val c = LocalNyxPalette.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val offsetX = remember { Animatable(0f) }
    val thresholdPx = with(density) { 82.dp.toPx() }
    val maxDragPx = with(density) { 116.dp.toPx() }

    val progress = (abs(offsetX.value) / thresholdPx).coerceIn(0f, 1f)
    val pillScale by animateFloatAsState(
        targetValue = 0.85f + 0.15f * progress,
        animationSpec = AppleMotion.Snappy,
        label = "swipe_pill_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(c.background)
    ) {
        // Revealed rounded pill behind ONLY the swiped side
        if (offsetX.value > 4f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp)
                    .height(44.dp)
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                        alpha = progress
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.accentSoft)
                    .border(1.dp, c.accentBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = NyxIcons.Pin,
                        contentDescription = null,
                        tint = c.accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isPinned) "Lepas" else "Sematkan",
                        color = c.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        } else if (offsetX.value < -4f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp)
                    .height(44.dp)
                    .graphicsLayer {
                        scaleX = pillScale
                        scaleY = pillScale
                        alpha = progress
                    }
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceElevated)
                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = NyxIcons.Archive,
                        contentDescription = null,
                        tint = c.warning,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isArchived) "Batal" else "Arsip",
                        color = c.textPrimary,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // Foreground row — ONLY this translates horizontally
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { translationX = offsetX.value }
                .background(c.background)
                .pointerInput(isPinned, isArchived) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val current = offsetX.value
                            scope.launch {
                                if (current >= thresholdPx) {
                                    onSwipePin()
                                } else if (current <= -thresholdPx) {
                                    onSwipeArchive()
                                }
                                offsetX.animateTo(0f, animationSpec = AppleMotion.SwipeSettle)
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                offsetX.animateTo(0f, animationSpec = AppleMotion.SwipeSettle)
                            }
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            scope.launch {
                                val next = (offsetX.value + dragAmount).coerceIn(-maxDragPx, maxDragPx)
                                offsetX.snapTo(next)
                            }
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BeeperChatRow(
    chat: WaChatSummary,
    typing: TypingState?,
    isPinned: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val c = LocalNyxPalette.current
    val isGroup = chat.chatJid.endsWith("@g.us")
    val displayName = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ChatAvatarCircle(chat = chat, sizeDp = 44)

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (isPinned) {
                            Icon(
                                imageVector = NyxIcons.Pin,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                        Text(
                            text = displayName,
                            color = c.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatChatTime(chat.lastTimestamp),
                        color = c.textMuted,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 12.sp
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (typing != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            IosTypingDots(color = c.accent, dotSize = 5.dp, spacing = 2.5.dp)
                            Text(
                                text = formatTypingLabel(typing, isGroup, short = true),
                                color = c.accent,
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        val preview = when {
                            chat.lastText.isNotBlank() -> chat.lastText
                            chat.lastMediaType == "image" -> "Foto"
                            chat.lastMediaType == "video" -> "Video"
                            chat.lastMediaType == "audio" -> "Pesan Suara"
                            chat.lastMediaType == "sticker" -> "Stiker"
                            chat.lastMediaType == "document" -> "Dokumen"
                            else -> "Pesan"
                        }
                        Text(
                            text = preview,
                            color = c.textSecondary,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // PART 9: Quiet Mono Counters (ZERO circles/buletan!)
                    if (chat.viewOnceCount > 0 || chat.deletedCount > 0) {
                        Spacer(Modifier.width(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (chat.viewOnceCount > 0) {
                                Text(
                                    text = if (chat.viewOnceCount > 1) "${chat.viewOnceCount}×" else "1×",
                                    color = c.accent,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (chat.deletedCount > 0) {
                                Text(
                                    text = chat.deletedCount.toString(),
                                    color = c.danger,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 76.dp, end = 20.dp),
                thickness = 1.dp,
                color = c.divider
            )
        }
    }
}

@Composable
internal fun ChatAvatarCircle(
    chat: WaChatSummary,
    sizeDp: Int
) {
    val c = LocalNyxPalette.current
    val avFile = remember(chat.avatarPath) {
        if (chat.avatarPath.isNotBlank()) File(chat.avatarPath) else null
    }
    val initials = remember(chat.chatName, chat.chatJid) {
        val raw = chat.chatName.ifBlank { chat.chatJid.substringBefore("@") }
        val parts = raw.trim().split(" ").filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            raw.length >= 2 -> raw.take(2).uppercase()
            else -> "N"
        }
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(c.surfaceElevated)
            .border(1.dp, c.divider, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (avFile != null && avFile.exists()) {
            AsyncImage(
                model = avFile,
                contentDescription = chat.chatName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initials,
                color = c.textPrimary,
                fontSize = (sizeDp * 0.31f).sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun BeeperMenuActionRow(
    label: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    val c = LocalNyxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = if (tint == c.danger) c.danger else c.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.Medium
        )
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}
