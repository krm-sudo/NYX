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
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.unit.Velocity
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
import androidx.activity.compose.BackHandler
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.nyxHoldable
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
    isLoading: Boolean = false,
    chats: List<WaChatSummary>,
    statuses: List<WaStatusGroup>,
    typingStates: Map<String, TypingState>,
    pinnedJids: Set<String>,
    archivedJids: Set<String>,
    onToggleShield: (Boolean) -> Unit,
    onOpenChat: (WaChatSummary) -> Unit,
    onOpenStatus: (WaStatusGroup) -> Unit,
    onOpenHdStatus: () -> Unit = {},
    onOpenPairing: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onToggleTheme: () -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onDeleteChat: (WaChatSummary) -> Unit,
    onArchiveChats: (List<String>) -> Unit = { jids -> jids.forEach(onToggleArchive) },
    onDeleteChats: (List<WaChatSummary>) -> Unit = { list -> list.forEach(onDeleteChat) },
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current
    val haptic = LocalHapticFeedback.current

    var selectedFilter by remember { mutableStateOf(ChatFilter.ALL) }
    var showArchivedView by remember { mutableStateOf(false) }
    var archiveRowRevealed by remember { mutableStateOf(false) }
    var contextMenuChat by remember { mutableStateOf<WaChatSummary?>(null) }
    var selectionActive by remember { mutableStateOf(false) }
    var selectedJids by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }

    val archivedChats = remember(chats, archivedJids) {
        chats.filter { it.chatJid in archivedJids }
    }
    val hasArchived by rememberUpdatedState(archivedChats.isNotEmpty())
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val pullOffsetPx = remember { Animatable(0f) }
    var armedHapticFired by remember { mutableStateOf(false) }
    val pullSlopPx = with(density) { 18.dp.toPx() }
    val pullThresholdPx = with(density) { 92.dp.toPx() }
    val maxPullPx = with(density) { 118.dp.toPx() }

    LaunchedEffect(archivedChats.isEmpty(), showArchivedView) {
        if (archivedChats.isEmpty() || showArchivedView) {
            archiveRowRevealed = false
            armedHapticFired = false
            if (pullOffsetPx.value > 0f) pullOffsetPx.snapTo(0f)
        }
    }

    val archiveNestedScroll = remember(pullThresholdPx, maxPullPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (showArchivedView || !hasArchived) return Offset.Zero
                // If user pushes finger back up while pulling elastic bar, collapse bar first
                if (pullOffsetPx.value > 0f && available.y < 0f) {
                    val next = (pullOffsetPx.value + available.y * 0.65f).coerceAtLeast(0f)
                    scope.launch { pullOffsetPx.snapTo(next) }
                    if (next < pullThresholdPx * 0.85f) armedHapticFired = false
                    return Offset(0f, available.y)
                }
                // Auto-hide revealed "Arsip Obrolan" row smoothly when user scrolls down/up
                if (archiveRowRevealed && available.y < -12f) {
                    archiveRowRevealed = false
                }
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (showArchivedView || !hasArchived || archiveRowRevealed) return Offset.Zero
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                if (listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 && available.y > 0f) {
                    val next = (pullOffsetPx.value + available.y * 0.42f).coerceIn(0f, maxPullPx)
                    scope.launch { pullOffsetPx.snapTo(next) }
                    if (next >= pullThresholdPx && !armedHapticFired) {
                        armedHapticFired = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    } else if (next < pullThresholdPx * 0.85f && armedHapticFired) {
                        armedHapticFired = false
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pullOffsetPx.value > 0f) {
                    val shouldReveal = pullOffsetPx.value >= pullThresholdPx
                    armedHapticFired = false
                    if (shouldReveal && hasArchived && !showArchivedView) {
                        archiveRowRevealed = true
                    }
                    pullOffsetPx.animateTo(0f, animationSpec = AppleMotion.Snappy)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (pullOffsetPx.value > 0f) {
                    val shouldReveal = pullOffsetPx.value >= pullThresholdPx
                    armedHapticFired = false
                    if (shouldReveal && hasArchived && !showArchivedView) {
                        archiveRowRevealed = true
                    }
                    pullOffsetPx.animateTo(0f, animationSpec = AppleMotion.Snappy)
                }
                return Velocity.Zero
            }
        }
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
    val validSelectedJids = remember(selectedJids, displayedChats) {
        val visibleSet = displayedChats.map { it.chatJid }.toSet()
        selectedJids.intersect(visibleSet)
    }
    fun exitSelection() {
        selectionActive = false
        selectedJids = emptySet()
    }
    val isPaired = status.loggedIn || status.jid.isNotBlank()
    val isLive = shieldEnabled && status.engineReachable && status.connected && status.loggedIn
    val isConnecting = shieldEnabled && isPaired && !isLive

    LaunchedEffect(isPaired) {
        if (!isPaired) {
            showArchivedView = false
            exitSelection()
        }
    }

    BackHandler(enabled = selectionActive) {
        exitSelection()
    }
    val topChatKey = displayedChats.firstOrNull()?.chatJid
    LaunchedEffect(topChatKey, showArchivedView, selectedFilter) {
        if (topChatKey != null && listState.firstVisibleItemIndex <= 1) {
            listState.scrollToItem(0)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .nestedScroll(archiveNestedScroll)
    ) {
        // 1. QUIET 56DP BEEPER HEADER (Normal vs Multi-Select Bar)
        if (selectionActive) {
            val allSelected = displayedChats.isNotEmpty() && validSelectedJids.size == displayedChats.size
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
                        text = "${validSelectedJids.size} dipilih",
                        color = c.textPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (allSelected) "Batal" else "Semua",
                        color = c.textSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .bouncyClickable {
                                selectedJids = if (allSelected) emptySet() else displayedChats.map { it.chatJid }.toSet()
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                    val hasSelection = validSelectedJids.isNotEmpty()
                    Text(
                        text = if (showArchivedView) "Keluarkan" else "Arsip",
                        color = if (hasSelection) c.accent else c.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .bouncyClickable(enabled = hasSelection) {
                                onArchiveChats(validSelectedJids.toList())
                                exitSelection()
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                    Text(
                        text = "Hapus",
                        color = if (hasSelection) c.danger else c.textMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .bouncyClickable(enabled = hasSelection) {
                                showBatchDeleteConfirm = true
                            }
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                    )
                }
            }
        } else Row(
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
                                if (!isPaired) onOpenPairing() else onOpenSettings()
                            }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isLive -> c.success
                                        isLoading || isConnecting -> c.textMuted
                                        else -> c.danger
                                    }
                                )
                        )
                        Text(
                            text = when {
                                isLive -> "Aktif"
                                isConnecting -> "Menyambung"
                                isLoading -> "Memuat"
                                !isPaired -> "Tautkan"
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

        // 2. WHATSAPP STATUS STRIP (Nyx Mode + Status HD entry circle at far-left)
        if (!showArchivedView && isPaired) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 10.dp),
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item(key = "nyx_hd_status_entry") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(64.dp)
                            .bouncyClickable(scaleDown = 0.94f) { onOpenHdStatus() }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .border(1.6.dp, c.accentBorder, CircleShape)
                                .padding(3.dp)
                                .clip(CircleShape)
                                .background(c.surfaceElevated),
                            contentAlignment = Alignment.Center
                        ) {
                            val plusColor = c.accent
                            Canvas(modifier = Modifier.size(18.dp)) {
                                val stroke = 1.9.dp.toPx()
                                val cx = size.width / 2f
                                val cy = size.height / 2f
                                val arm = size.minDimension * 0.42f
                                drawLine(
                                    color = plusColor,
                                    start = Offset(cx - arm, cy),
                                    end = Offset(cx + arm, cy),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round
                                )
                                drawLine(
                                    color = plusColor,
                                    start = Offset(cx, cy - arm),
                                    end = Offset(cx, cy + arm),
                                    strokeWidth = stroke,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            text = "Status HD",
                            color = c.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = (-0.2).sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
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
        if (!showArchivedView && isPaired) {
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

        // 4a. TELEGRAM-STYLE LIVE ELASTIC PULL BAR (hidden by default; expands smoothly on pull-down)
        val currentPullPx = pullOffsetPx.value
        val visiblePullPx = (currentPullPx - pullSlopPx).coerceAtLeast(0f)
        if (!showArchivedView && isPaired && archivedChats.isNotEmpty() && !archiveRowRevealed && visiblePullPx > 1f) {
            val pullProgress = (visiblePullPx / (pullThresholdPx - pullSlopPx)).coerceIn(0f, 1f)
            val pullArmed = currentPullPx >= pullThresholdPx
            val pullBg by animateColorAsState(
                targetValue = if (pullArmed) c.accent else c.surfaceElevated,
                animationSpec = tween(220),
                label = "archive_pull_bg"
            )
            val pullFg by animateColorAsState(
                targetValue = if (pullArmed) Color.White else c.textSecondary,
                animationSpec = tween(220),
                label = "archive_pull_fg"
            )
            val pullHeightDp = with(density) { visiblePullPx.toDp() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(pullHeightDp)
                    .clipToBounds()
                    .background(pullBg),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier.graphicsLayer {
                        val s = 0.88f + 0.12f * pullProgress
                        scaleX = s
                        scaleY = s
                        alpha = (pullProgress * 1.45f).coerceIn(0f, 1f)
                    },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = NyxIcons.Archive,
                        contentDescription = null,
                        tint = pullFg,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = if (pullArmed) "Lepas untuk menampilkan arsip" else "Tarik untuk melihat arsip",
                        color = pullFg,
                        fontSize = 13.5.sp,
                        fontWeight = if (pullArmed) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 4b. TELEGRAM-STYLE REVEALED "ARSIP OBROLAN" ROW (hidden by default; auto-hides on scroll!)
        val showArchiveBanner = !showArchivedView && isPaired && archivedChats.isNotEmpty() && archiveRowRevealed
        AnimatedVisibility(
            visible = showArchiveBanner,
            enter = expandVertically(animationSpec = AppleMotion.sheetOpen()) + fadeIn(tween(260)),
            exit = shrinkVertically(animationSpec = AppleMotion.sheetOpen()) + fadeOut(tween(200))
        ) {
            val archivePreview = remember(archivedChats) {
                archivedChats.take(4).joinToString(", ") {
                    it.chatName.ifBlank { it.chatJid.substringBefore("@") }
                }
            }
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp)
                        .clickable {
                            archiveRowRevealed = false
                            showArchivedView = true
                        }
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(c.accentSoft)
                            .border(1.dp, c.accentBorder, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = NyxIcons.Archive,
                            contentDescription = "Arsip Obrolan",
                            tint = c.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Arsip Obrolan",
                            color = c.textPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = archivePreview.ifBlank { "${archivedChats.size} percakapan diarsipkan" },
                            color = c.textSecondary,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = formatChatCounter(archivedChats.size),
                        color = c.textMuted,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = 76.dp, end = 20.dp),
                    thickness = 1.dp,
                    color = c.divider
                )
            }
        }

        // 5. FLAT BEEPER CHAT LIST (72dp rows, 76dp inset divider, ZERO circles/buletan!)
        if (isLoading && !isPaired && displayedChats.isEmpty()) {
            // Suppress cold-start "Tautkan WhatsApp" flash while initial SQLite/engine load finishes
            Box(modifier = Modifier.fillMaxSize())
        } else if (!isPaired) {
            // Unpaired / Logged out -> always show clean initial "Tautkan WhatsApp" screen;
            // local chat history remains safely preserved and reappears once re-linked.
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
                        text = "WhatsApp belum tertaut",
                        color = c.textSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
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
        } else if (displayedChats.isEmpty()) {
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
                        text = if (showArchivedView) "Belum ada chat diarsipkan" else "Belum ada percakapan",
                        color = c.textSecondary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                    if (!showArchivedView && archivedChats.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.surface)
                                .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                                .bouncyClickable { showArchivedView = true }
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Buka Arsip (${archivedChats.size})",
                                color = c.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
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
                    val isSelected = chat.chatJid in validSelectedJids
                    SwipeableBeeperChatRow(
                        isPinned = isPinned,
                        isArchived = isArchived,
                        swipeEnabled = !selectionActive,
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
                            isSelected = isSelected,
                            selectionMode = selectionActive,
                            showDivider = idx < displayedChats.lastIndex,
                            onClick = {
                                if (selectionActive) {
                                    selectedJids = if (isSelected) selectedJids - chat.chatJid else selectedJids + chat.chatJid
                                } else {
                                    onOpenChat(chat)
                                }
                            },
                            onLongClick = {
                                selectionActive = true
                                selectedJids = if (isSelected) selectedJids else selectedJids + chat.chatJid
                            }
                        )
                    }
                }
            }
        }
    }

    if (showBatchDeleteConfirm && validSelectedJids.isNotEmpty()) {
        val chosenChats = displayedChats.filter { it.chatJid in validSelectedJids }
        Dialog(
            onDismissRequest = { showBatchDeleteConfirm = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            UnsavedMediaConfirmDialog(
                title = "Hapus ${chosenChats.size} Obrolan?",
                message = "Riwayat pesan dari ${chosenChats.size} obrolan yang dipilih akan dihapus dari Nyx.",
                confirmLabel = "Hapus",
                onDismiss = { showBatchDeleteConfirm = false },
                onConfirm = {
                    showBatchDeleteConfirm = false
                    onDeleteChats(chosenChats)
                    exitSelection()
                }
            )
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
    swipeEnabled: Boolean = true,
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
                .pointerInput(isPinned, isArchived, swipeEnabled) {
                    if (!swipeEnabled) return@pointerInput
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

private fun formatChatCounter(count: Int, suffix: String = ""): String {
    return if (count > 999) "999+" else "$count$suffix"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BeeperChatRow(
    chat: WaChatSummary,
    typing: TypingState?,
    isPinned: Boolean,
    isSelected: Boolean = false,
    selectionMode: Boolean = false,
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
            .background(if (isSelected) c.accent.copy(alpha = 0.11f) else Color.Transparent)
            .nyxHoldable(
                holdDurationMs = 380L,
                scaleDown = 0.99f,
                onClick = onClick,
                onLongPress = onLongClick
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(modifier = Modifier.size(44.dp)) {
                ChatAvatarCircle(chat = chat, sizeDp = 44)
                if (selectionMode) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(19.dp)
                            .clip(CircleShape)
                            .background(if (isSelected) c.accent else c.surfaceElevated)
                            .border(
                                1.5.dp,
                                if (isSelected) c.background else c.textMuted,
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected) {
                            Icon(
                                imageVector = NyxIcons.Check,
                                contentDescription = "Dipilih",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }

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
                            fontWeight = if (chat.unreadCount > 0) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = formatChatTime(chat.lastTimestamp),
                        color = if (chat.unreadCount > 0) c.success else c.textMuted,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 12.sp,
                        fontWeight = if (chat.unreadCount > 0) FontWeight.Medium else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false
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
                            chat.totalCount == 0 -> "Belum ada pesan"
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

                    // PART 9: Quiet Mono Counters berderet rapih (Sekali Lihat · Dihapus · Belum Dibaca, ZERO buletan, max 999+)
                    if (chat.viewOnceCount > 0 || chat.deletedCount > 0 || chat.unreadCount > 0) {
                        Spacer(Modifier.width(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (chat.viewOnceCount > 0) {
                                Text(
                                    text = formatChatCounter(chat.viewOnceCount, "×"),
                                    color = c.accent,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.3).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (chat.deletedCount > 0) {
                                Text(
                                    text = formatChatCounter(chat.deletedCount),
                                    color = c.danger,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.3).sp,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            if (chat.unreadCount > 0) {
                                Text(
                                    text = formatChatCounter(chat.unreadCount),
                                    color = c.success,
                                    fontFamily = NyxMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = (-0.3).sp,
                                    maxLines = 1,
                                    softWrap = false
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
