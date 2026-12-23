package com.app.nyx.ui.components

import android.os.Build
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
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

/**
 * Rock-solid iOS 26 Liquid Glass Dock:
 * - Authentic Kyant0 Liquid Glass backdrop bar
 * - Single spring-animated sliding capsule (zero flicker, zero stuck state)
 * - Direct per-tab native clickable slots so every tap registers 100% instantly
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
    val tabs = NyxTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    val pillShape = RoundedCornerShape(32.dp)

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
                            color = Color.Black.copy(alpha = if (palette.isDark) 0.50f else 0.14f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (palette.isDark) Color(0xD81C1C1E) else Color(0xE0FFFFFF)
                        )
                    }
                )
                .padding(4.dp)
        ) {
            val slotWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = slotWidth * selectedIndex,
                animationSpec = spring(dampingRatio = 0.74f, stiffness = 420f),
                label = "dock_pill_x"
            )

            // Smooth spring-animated active capsule
            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset)
                    .width(slotWidth)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        if (palette.isDark) Color(0x28FFFFFF) else Color(0x16000000)
                    )
            )

            // Direct per-tab clickable slots
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { idx, tab ->
                    val isSelected = idx == selectedIndex
                    val iconScale by animateFloatAsState(
                        targetValue = if (isSelected) 1.06f else 1.0f,
                        animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f),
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
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(28.dp))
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
                                    modifier = Modifier.size(21.dp)
                                )
                                if (badgeCount > 0) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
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
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Floating Circular Search Orb (iOS 26 style)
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
                            lens(10.dp.toPx(), 22.dp.toPx(), chromaticAberration = false)
                        }
                    },
                    highlight = { ios26GlassHighlight(palette.isDark) },
                    shadow = {
                        Shadow(
                            radius = 16.dp,
                            color = Color.Black.copy(alpha = if (palette.isDark) 0.50f else 0.14f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (palette.isDark) Color(0xD81C1C1E) else Color(0xE0FFFFFF)
                        )
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = NyxIcons.Search,
                contentDescription = "Cari",
                tint = palette.textPrimary,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}
