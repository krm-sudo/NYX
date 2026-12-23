package com.app.nyx.ui.components

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.NyxTab
import com.app.nyx.ui.theme.LocalNyxPalette
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.Shadow
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Apple iOS 26 calibrated spring presets (response -> stiffness = (2pi / response)^2)
internal val IosBouncySpring = spring<Float>(dampingRatio = 0.75f, stiffness = 273.4f)
internal val IosSnappySpring = spring<Float>(dampingRatio = 0.85f, stiffness = 322.3f)

internal fun ios26GlassHighlight(isDark: Boolean): Highlight = Highlight(
    width = 0.7.dp,
    style = HighlightStyle.Default(angle = 45f, falloff = 1.6f),
    alpha = if (isDark) 0.52f else 0.85f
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
 * True iOS 26 Liquid Glass Sliding Dock:
 * - Translucent Kyant0 backdrop surface (blur + vibrancy + AGSL SDF lens on API 33+)
 * - Supports BOTH tap AND horizontal drag-to-slide across tabs with haptics
 * - Velocity-driven squash-and-stretch capsule following Apple spring physics
 * - 4 clean tabs (Pesan, Dihapus, Media, Pengaturan) + detached circular Search orb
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

    val tabs = NyxTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val pillShape = RoundedCornerShape(34.dp)

    val pillIndexAnim = remember { Animatable(selectedIndex.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var dragVelocity by remember { mutableFloatStateOf(0f) }
    var lastHapticIdx by remember { mutableIntStateOf(selectedIndex) }

    LaunchedEffect(selectedIndex, isDragging) {
        if (!isDragging) {
            pillIndexAnim.animateTo(
                targetValue = selectedIndex.toFloat(),
                animationSpec = IosBouncySpring
            )
            dragVelocity = 0f
        }
    }

    val stretchX by animateFloatAsState(
        targetValue = if (isDragging) (1.06f + (abs(dragVelocity) * 0.015f).coerceAtMost(0.08f)) else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "pill_stretch_x"
    )
    val stretchY by animateFloatAsState(
        targetValue = if (isDragging) 1.07f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 420f),
        label = "pill_stretch_y"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .height(66.dp)
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { pillShape },
                    effects = {
                        vibrancy()
                        if (Build.VERSION.SDK_INT >= 33) {
                            blur(14.dp.toPx())
                            lens(12.dp.toPx(), 24.dp.toPx(), chromaticAberration = true)
                        } else if (Build.VERSION.SDK_INT >= 31) {
                            blur(14.dp.toPx())
                        }
                    },
                    highlight = { ios26GlassHighlight(palette.isDark) },
                    shadow = {
                        Shadow(
                            radius = 20.dp,
                            color = Color.Black.copy(alpha = if (palette.isDark) 0.48f else 0.14f)
                        )
                    },
                    onDrawSurface = {
                        // Genuinely translucent glass tint so underlying content refracts cleanly
                        drawRect(
                            if (palette.isDark) Color(0x5A1C1C1E) else Color(0x88FFFFFF)
                        )
                    }
                )
                .border(
                    width = 0.6.dp,
                    color = if (palette.isDark) Color(0x38FFFFFF) else Color(0x45000000),
                    shape = pillShape
                )
                .padding(4.dp)
        ) {
            val slotWidth = maxWidth / tabs.size
            val slotWidthPx = with(density) { slotWidth.toPx() }.coerceAtLeast(1f)
            val maxIndex = (tabs.size - 1).toFloat()

            // Active sliding Liquid Glass lens capsule
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(x = (pillIndexAnim.value * slotWidthPx).roundToInt(), y = 0)
                    }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        scaleX = stretchX
                        scaleY = stretchY
                    }
                    .clip(RoundedCornerShape(30.dp))
                    .background(
                        if (palette.isDark) Color(0x34FFFFFF) else Color(0x1C000000)
                    )
                    .border(
                        width = 0.6.dp,
                        color = if (palette.isDark) Color(0x40FFFFFF) else Color(0x28FFFFFF),
                        shape = RoundedCornerShape(30.dp)
                    )
            )

            // Interactive layer supporting both instant tap AND smooth drag-to-slide
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(tabs.size, slotWidthPx) {
                        detectHorizontalDragGestures(
                            onDragStart = { startOffset ->
                                isDragging = true
                                val startIdx = (startOffset.x / slotWidthPx).coerceIn(0f, maxIndex)
                                lastHapticIdx = startIdx.roundToInt().coerceIn(0, tabs.lastIndex)
                                scope.launch { pillIndexAnim.snapTo(startIdx) }
                            },
                            onHorizontalDrag = { _, dragAmount ->
                                val deltaIdx = dragAmount / slotWidthPx
                                dragVelocity = deltaIdx * 10f
                                val next = (pillIndexAnim.value + deltaIdx).coerceIn(0f, maxIndex)
                                val nearest = next.roundToInt().coerceIn(0, tabs.lastIndex)
                                if (nearest != lastHapticIdx) {
                                    lastHapticIdx = nearest
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectTab(tabs[nearest])
                                }
                                scope.launch { pillIndexAnim.snapTo(next) }
                            },
                            onDragEnd = {
                                val targetIdx = pillIndexAnim.value.roundToInt().coerceIn(0, tabs.lastIndex)
                                isDragging = false
                                dragVelocity = 0f
                                onSelectTab(tabs[targetIdx])
                                scope.launch {
                                    pillIndexAnim.animateTo(targetIdx.toFloat(), IosBouncySpring)
                                }
                            },
                            onDragCancel = {
                                isDragging = false
                                dragVelocity = 0f
                                scope.launch {
                                    pillIndexAnim.animateTo(selectedIndex.toFloat(), IosBouncySpring)
                                }
                            }
                        )
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == selectedIndex
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.08f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.68f, stiffness = 420f),
                        label = "tab_icon_scale_$idx"
                    )
                    val tint = if (isSelected) palette.accent else palette.textPrimary.copy(alpha = 0.72f)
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
                            .clip(RoundedCornerShape(30.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (tab != selectedTab) {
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
                                    modifier = Modifier.size(22.dp)
                                )
                                if (badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .offset(x = 3.dp, y = (-2).dp)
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
                                fontSize = 10.5.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Detached Floating Circular Search Orb (iOS 26 style)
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
                            blur(14.dp.toPx())
                            lens(10.dp.toPx(), 20.dp.toPx(), chromaticAberration = true)
                        } else if (Build.VERSION.SDK_INT >= 31) {
                            blur(14.dp.toPx())
                        }
                    },
                    highlight = { ios26GlassHighlight(palette.isDark) },
                    shadow = {
                        Shadow(
                            radius = 18.dp,
                            color = Color.Black.copy(alpha = if (palette.isDark) 0.48f else 0.14f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (palette.isDark) Color(0x5A1C1C1E) else Color(0x88FFFFFF)
                        )
                    }
                )
                .border(
                    width = 0.6.dp,
                    color = if (palette.isDark) Color(0x38FFFFFF) else Color(0x45000000),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = NyxIcons.Search,
                contentDescription = "Cari",
                tint = palette.textPrimary,
                modifier = Modifier.size(23.dp)
            )
        }
    }
}
