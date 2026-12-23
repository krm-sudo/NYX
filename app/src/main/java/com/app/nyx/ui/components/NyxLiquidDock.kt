package com.app.nyx.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.NyxTab
import com.app.nyx.ui.theme.LocalNyxPalette
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs

internal fun ios26GlassHighlight(isDark: Boolean): Highlight = Highlight(
    width = 0.65.dp,
    style = HighlightStyle.Default(angle = 45f, falloff = 1.6f),
    alpha = if (isDark) 0.40f else 0.78f
)

fun Modifier.bouncyClickable(
    scaleDown: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.58f, stiffness = 500f),
        label = "bouncy_scale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            onClick = onClick
        )
}

@Composable
fun NyxLiquidDock(
    selectedTab: NyxTab,
    onSelectTab: (NyxTab) -> Unit,
    onOpenSearch: () -> Unit,
    backdrop: LayerBackdrop,
    deletedBadge: Int,
    viewOnceBadge: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val tabs = NyxTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    val latestSelectedTab by rememberUpdatedState(selectedTab)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)

    val motion = remember(scope) { GlassPillMotion(scope = scope, initialIndex = selectedIndex) }
    val barGlassBackdrop = rememberLayerBackdrop()
    val tabRowBackdrop = rememberLayerBackdrop()
    val pillShape = RoundedCornerShape(34.dp)

    var dockWidthPx by remember { mutableFloatStateOf(0f) }
    val hPadPx = with(density) { 4.dp.toPx() }
    val pillHeightPx = with(density) { 58.dp.toPx() }
    val slotWidthPx = ((dockWidthPx - hPadPx * 2f) / tabs.size.coerceAtLeast(1)).coerceAtLeast(1f)

    LaunchedEffect(selectedIndex) {
        if (motion.index != selectedIndex) {
            motion.animateTo(selectedIndex)
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Main 4-tab iOS 26 Liquid Glass Dock (ultra-responsive tap + smooth drag scrub)
        Box(
            modifier = Modifier
                .weight(1f)
                .height(66.dp)
                .graphicsLayer {
                    val b = 1f + 0.02f * motion.dockBreath
                    scaleX = b
                    scaleY = b
                    translationX = with(density) { motion.overdragDp.dp.toPx() }
                }
                .onSizeChanged { size ->
                    dockWidthPx = size.width.toFloat()
                    motion.stepDp = with(density) { slotWidthPx.toDp().value }
                }
                .pointerInput(tabs.size) {
                    val dragSlop = viewConfiguration.touchSlop.coerceAtLeast(24f)
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture

                        val innerW = (width - hPadPx * 2f).coerceAtLeast(1f)
                        val slotW = innerW / tabs.size
                        val downIdx = ((down.position.x - hPadPx) / slotW).toInt().coerceIn(0, tabs.lastIndex)

                        motion.startPress()
                        var isDragging = false
                        var lastX = down.position.x

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: break
                            lastX = change.position.x

                            if (!change.pressed) {
                                val targetIdx = ((lastX - hPadPx) / slotW).toInt().coerceIn(0, tabs.lastIndex)
                                if (isDragging) {
                                    motion.release(targetIdx)
                                } else {
                                    motion.endPress()
                                    if (targetIdx != motion.index) {
                                        motion.animateTo(targetIdx)
                                    }
                                }
                                val chosen = tabs[if (isDragging) targetIdx else downIdx]
                                if (chosen != latestSelectedTab) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    latestOnSelectTab(chosen)
                                }
                                break
                            }

                            val dx = abs(change.position.x - down.position.x)
                            if (!isDragging && dx > dragSlop) {
                                isDragging = true
                                motion.startDrag()
                            }
                            if (isDragging) {
                                change.consume()
                                val rawFloat = ((change.position.x - hPadPx) / slotW) - 0.5f
                                val clamped = rawFloat.coerceIn(0f, tabs.lastIndex.toFloat())
                                val excess = rawFloat - clamped
                                motion.dragTo(clamped)
                                motion.setOverdrag(excess)
                            }
                        }
                    }
                }
        ) {
            // Layer 1: Dock Glass Base
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(barGlassBackdrop)
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { pillShape },
                        effects = {
                            vibrancy()
                            if (Build.VERSION.SDK_INT >= 33) {
                                blur(16.dp.toPx())
                                lens(12.dp.toPx(), 26.dp.toPx(), chromaticAberration = false)
                            }
                        },
                        highlight = { ios26GlassHighlight(palette.isDark) },
                        shadow = {
                            Shadow(
                                radius = 18.dp,
                                color = Color.Black.copy(alpha = if (palette.isDark) 0.52f else 0.14f)
                            )
                        },
                        onDrawSurface = {
                            drawRect(
                                if (palette.isDark) Color(0xD41C1C1E) else Color(0xDCFFFFFF)
                            )
                        }
                    )
            )

            // Layer 2: Resting Flat Pill (Pure GPU)
            if (dockWidthPx > 0f && !motion.isGlassActive) {
                FlatSelectionPill(
                    color = if (palette.isDark) Color(0x28FFFFFF) else Color(0x16000000),
                    restSize = Size(slotWidthPx, pillHeightPx),
                    motion = motion,
                    translationXProvider = { hPadPx + motion.position * slotWidthPx },
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }

            // Layer 3: Tab Icons Row (Captured for refraction)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .layerBackdrop(tabRowBackdrop)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == selectedIndex
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.07f else 1.0f,
                        animationSpec = GlassSpring,
                        label = "tab_icon_scale_$idx"
                    )
                    val tint = if (isSelected) palette.accent else palette.textMuted
                    val icon: ImageVector = when (tab) {
                        NyxTab.CHATS -> NyxIcons.Chats
                        NyxTab.DELETED -> NyxIcons.DeletedRadar
                        NyxTab.VIEW_ONCE -> NyxIcons.ViewOnceEye
                        NyxTab.VAULT -> NyxIcons.VaultBell
                    }
                    val badgeCount = when (tab) {
                        NyxTab.DELETED -> deletedBadge
                        NyxTab.VIEW_ONCE -> viewOnceBadge
                        else -> 0
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier.graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                        ) {
                            Box {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = tab.label,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                                if (badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (tab == NyxTab.DELETED) palette.danger else palette.accent
                                            )
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Layer 4: Active 120fps Liquid Glass Lens Capsule (only while dragging/sliding)
            if (dockWidthPx > 0f && motion.isGlassActive) {
                GlassSelectionPill(
                    motion = motion,
                    restSize = Size(slotWidthPx, pillHeightPx),
                    translationXProvider = { hPadPx + motion.position * slotWidthPx },
                    translationYOffsetPx = 0f,
                    fillColor = if (palette.isDark) Color(0x28FFFFFF) else Color(0x16000000),
                    pageBackdrop = backdrop,
                    barGlassBackdrop = barGlassBackdrop,
                    tabRowBackdrop = tabRowBackdrop,
                    isDark = palette.isDark,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }
        }

        // Floating Circular Search Orb (iOS 26 style)
        Box(
            modifier = Modifier
                .size(60.dp)
                .bouncyClickable(scaleDown = 0.90f) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenSearch()
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { CircleShape },
                    effects = {
                        vibrancy()
                        if (Build.VERSION.SDK_INT >= 33) {
                            blur(16.dp.toPx())
                            lens(10.dp.toPx(), 22.dp.toPx(), chromaticAberration = false)
                        }
                    },
                    highlight = { ios26GlassHighlight(palette.isDark) },
                    shadow = {
                        Shadow(
                            radius = 16.dp,
                            color = Color.Black.copy(alpha = if (palette.isDark) 0.52f else 0.14f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (palette.isDark) Color(0xD41C1C1E) else Color(0xDCFFFFFF)
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = NyxIcons.Search,
                contentDescription = "Cari",
                tint = palette.textPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
