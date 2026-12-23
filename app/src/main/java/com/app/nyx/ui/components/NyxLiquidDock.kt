package com.app.nyx.ui.components

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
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
import kotlin.math.roundToInt

internal fun ios26GlassHighlight(isDark: Boolean): Highlight = Highlight(
    width = 0.75.dp,
    style = HighlightStyle.Default(angle = 45f, falloff = 1.6f),
    alpha = if (isDark) 0.50f else 0.85f
)

fun Modifier.bouncyClickable(
    scaleDown: Float = 0.94f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.70f, stiffness = 380f),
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

/**
 * Authentic iOS 26 Ultra-Clear Liquid Glass Dock (ported 1:1 from FRAMR v1.0.3):
 * - Zero flicker: FlatSelectionPill (!isGlassActive) & GlassSelectionPill (isGlassActive) mutually exclusive
 * - Exact press-lift via PointerEventPass.Initial + delta-based horizontal drag (onSelectTab called once on release)
 * - 4 concise tabs (Pesan, Dihapus, Media, Setelan) + detached circular Search orb
 */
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
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val tabs = NyxTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val pillShape = RoundedCornerShape(34.dp)

    val motion = remember { GlassPillMotion(scope, selectedIndex) }
    var lastHapticIdx by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex) {
        if (motion.index != selectedIndex) {
            motion.animateTo(selectedIndex)
        }
    }

    val barGlassBackdrop = rememberLayerBackdrop {
        drawRect(Color.Transparent)
        drawContent()
    }
    val tabRowBackdrop = rememberLayerBackdrop {
        drawRect(Color.Transparent)
        drawContent()
    }

    // Ultra-clear frosted surface (zero muddy dark silhouette, matching iOS 26 Phone dock)
    val barTint = if (palette.isDark) Color(0x361C1C1E) else Color(0x6EFFFFFF)
    val pillFill = if (palette.isDark) Color(0x28FFFFFF) else Color(0x16000000)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(64.dp)
                .graphicsLayer {
                    val b = 1f + motion.dockBreath * 0.018f
                    scaleX = b
                    scaleY = b
                    translationX = with(density) { motion.overdragDp.dp.toPx() }
                }
        ) {
            val innerPad = 4.dp
            val slotWidth = (maxWidth - innerPad * 2) / tabs.size
            val slotHeight = 64.dp - innerPad * 2
            val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
            val slotHeightPx = with(density) { slotHeight.toPx() }.coerceAtLeast(1f)
            val innerPadPx = with(density) { innerPad.toPx() }
            motion.stepDp = slotWidth.value

            val currentSelectedIndexState = rememberUpdatedState(selectedIndex)
            val currentTabStepPxState = rememberUpdatedState(slotWidthPx)
            val currentOnSelectState = rememberUpdatedState(onSelectTab)
            val currentIsRtlState = rememberUpdatedState(isRtl)

            val restSize = Size(slotWidthPx, slotHeightPx)
            val translationXProvider: () -> Float = {
                innerPadPx + motion.position * slotWidthPx
            }

            // 1. Ultra-clear frosted Liquid Glass outer bar (captured for GlassSelectionPill)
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
                                lens(10.dp.toPx(), 22.dp.toPx(), chromaticAberration = true)
                            } else if (Build.VERSION.SDK_INT >= 31) {
                                blur(16.dp.toPx())
                            }
                        },
                        highlight = { ios26GlassHighlight(palette.isDark) },
                        shadow = {
                            Shadow(
                                radius = 14.dp,
                                color = Color.Black.copy(alpha = if (palette.isDark) 0.22f else 0.08f)
                            )
                        },
                        onDrawSurface = { drawRect(barTint) }
                    )
            )

            // 2. Resting flat pill (renders seamlessly whenever GlassSelectionPill is not active)
            if (!motion.isGlassActive) {
                FlatSelectionPill(
                    color = pillFill,
                    restSize = restSize,
                    motion = motion,
                    translationXProvider = translationXProvider,
                    modifier = Modifier.align(Alignment.CenterStart)
                )
            }

            // 3. Interactive tab row (captured into tabRowBackdrop so GlassSelectionPill refracts icons)
            val activeVisualIndex by remember(selectedIndex, tabs.size) {
                derivedStateOf {
                    if (motion.isFlat) {
                        selectedIndex
                    } else {
                        motion.position.roundToInt().coerceIn(0, tabs.lastIndex)
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPad)
                    .layerBackdrop(tabRowBackdrop)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val anyDown = event.changes.any { it.pressed }
                                if (anyDown && !motion.isPressing) {
                                    motion.startPress()
                                } else if (!anyDown && motion.isPressing) {
                                    motion.endPress()
                                }
                            }
                        }
                    }
                    .pointerInput(tabs.size) {
                        var totalDrag = 0f
                        var dragStartIndex = 0
                        var direction = 1f
                        var step = 0f
                        var holding = false
                        detectHorizontalDragGestures(
                            onDragStart = {
                                step = currentTabStepPxState.value
                                holding = step > 0f
                                if (!holding) return@detectHorizontalDragGestures
                                direction = if (currentIsRtlState.value) -1f else 1f
                                totalDrag = 0f
                                dragStartIndex = currentSelectedIndexState.value
                                lastHapticIdx = dragStartIndex
                                motion.startDrag()
                            },
                            onDragCancel = {
                                if (holding) motion.release(currentSelectedIndexState.value)
                                holding = false
                            },
                            onDragEnd = {
                                if (!holding) return@detectHorizontalDragGestures
                                holding = false
                                val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                                    .coerceIn(0f, tabs.lastIndex.toFloat())
                                val newIndex = absoluteIndexFloat.roundToInt()
                                motion.release(newIndex)
                                if (newIndex != currentSelectedIndexState.value) {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    currentOnSelectState.value(tabs[newIndex])
                                }
                            },
                            onHorizontalDrag = { _, delta ->
                                if (!holding) return@detectHorizontalDragGestures
                                totalDrag += delta * direction
                                val rawIndexFloat = dragStartIndex + totalDrag / step
                                val absoluteIndexFloat = rawIndexFloat
                                    .coerceIn(0f, tabs.lastIndex.toFloat())
                                motion.dragTo(absoluteIndexFloat)
                                val excess = (rawIndexFloat - absoluteIndexFloat) * direction
                                motion.setOverdrag(excess)

                                val approxTab = absoluteIndexFloat.roundToInt()
                                if (approxTab != lastHapticIdx) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHapticIdx = approxTab
                                }
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == activeVisualIndex
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.74f, stiffness = 560f),
                        label = "tab_icon_scale_$idx"
                    )
                    val tint = if (isSelected) palette.accent else palette.textPrimary.copy(alpha = 0.75f)
                    val icon: ImageVector = when (tab) {
                        NyxTab.CHATS -> NyxIcons.Chats
                        NyxTab.DELETED -> NyxIcons.DeletedRadar
                        NyxTab.VIEW_ONCE -> NyxIcons.ViewOnceEye
                        NyxTab.SETTINGS -> NyxIcons.Settings
                    }
                    val badgeCount = when (tab) {
                        NyxTab.DELETED -> deletedBadge
                        NyxTab.VIEW_ONCE -> viewOnceBadge
                        else -> 0
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(28.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (idx != selectedIndex) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTab(tab)
                                }
                            },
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
                                    modifier = Modifier.size(21.dp)
                                )
                                if (badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 3.dp, y = (-2).dp)
                                            .size(7.dp)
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
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            // 4. Live refractive iOS 26 GlassSelectionPill on press/drag/glide (aligned TopStart + innerPadPx)
            if (motion.isGlassActive) {
                GlassSelectionPill(
                    motion = motion,
                    restSize = restSize,
                    translationXProvider = translationXProvider,
                    translationYOffsetPx = innerPadPx,
                    fillColor = pillFill,
                    pageBackdrop = backdrop,
                    barGlassBackdrop = barGlassBackdrop,
                    tabRowBackdrop = tabRowBackdrop,
                    isDark = palette.isDark,
                    modifier = Modifier.align(Alignment.TopStart)
                )
            }
        }

        // Detached Floating Circular Search Orb (zero dark silhouette, matching iOS 26 Phone)
        Box(
            modifier = Modifier
                .size(58.dp)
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
                            lens(10.dp.toPx(), 20.dp.toPx(), chromaticAberration = true)
                        } else if (Build.VERSION.SDK_INT >= 31) {
                            blur(16.dp.toPx())
                        }
                    },
                    highlight = { ios26GlassHighlight(palette.isDark) },
                    shadow = {
                        Shadow(
                            radius = 14.dp,
                            color = Color.Black.copy(alpha = if (palette.isDark) 0.22f else 0.08f)
                        )
                    },
                    onDrawSurface = { drawRect(barTint) }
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
