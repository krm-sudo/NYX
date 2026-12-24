package com.app.nyx.ui.components

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.TypingState
import com.app.nyx.ui.theme.LocalNyxPalette
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Apple HIG / WWDC18 / WWDC23 / WWDC25 Fluid Motion & Liquid Glass Physics:
 * - Spring Presets matching SwiftUI `.smooth`, `.snappy`, `.bouncy`, and `.interactiveSpring`
 * - WWDC18 Rubber-Banding formula for soft edge resistance (pull-down archive)
 * - Real Liquid Glass `telegramLiquidGlass` backdrop refraction modifier for floating chrome
 * - Telegram / iOS 26 staggered liquid wave typing indicator (dots + incoming bubble)
 */
object AppleMotion {
    /** Effects spring (alpha/color/scrim) — critically damped, never bounces opacity. */
    val Smooth: SpringSpec<Float> = spring(dampingRatio = 0.96f, stiffness = 135f)

    /** Page push / pop — slow, smooth, with subtle organic follow-through (bounce 0.15). */
    val PagePush: SpringSpec<Float> = spring(dampingRatio = 0.88f, stiffness = 130f)

    /** Family Wallet Dynamic Inset Tray — alive elastic settle without wild wobble. */
    val SheetOpen: SpringSpec<Float> = spring(dampingRatio = 0.84f, stiffness = 125f)

    /** Inline Glass Action Pill / origin-aware pop-up — crisp single rebound. */
    val PopupOpen: SpringSpec<Float> = spring(dampingRatio = 0.82f, stiffness = 175f)

    /** Tactile button release — responsive rebound after compression. */
    val ButtonRelease: SpringSpec<Float> = spring(dampingRatio = 0.76f, stiffness = 190f)

    /** Swipe & pull-to-reveal settle — WWDC18 momentum follow-through. */
    val SwipeSettle: SpringSpec<Float> = spring(dampingRatio = 0.85f, stiffness = 165f)

    /** SwiftUI `.snappy` — subtle physical snap for tabs, menus, and pills. */
    val Snappy: SpringSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 180f)

    /** SwiftUI `.bouncy` — lively tactile bounce for floating orbs, typing bubble, and send pop. */
    val Bouncy: SpringSpec<Float> = spring(dampingRatio = 0.74f, stiffness = 170f)

    /** SwiftUI `.interactiveSpring` — immediate interruptible gesture tracking. */
    val Interactive: SpringSpec<Float> = spring(dampingRatio = 0.84f, stiffness = 200f)

    fun <T> smooth(): SpringSpec<T> = spring(dampingRatio = 0.96f, stiffness = 135f)
    fun <T> pagePush(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 130f)
    fun <T> sheetOpen(): SpringSpec<T> = spring(dampingRatio = 0.84f, stiffness = 125f)
    fun <T> popupOpen(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 175f)
    fun <T> swipeSettle(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 165f)
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 180f)
    fun <T> bouncy(): SpringSpec<T> = spring(dampingRatio = 0.74f, stiffness = 170f)

    /**
     * WWDC18 "Designing Fluid Interfaces" Rubber-Banding equation:
     * Progressively dampens overshoot past a scroll/pull boundary so the edge feels alive,
     * never frozen.
     */
    fun rubberBand(overshoot: Float, dimension: Float, constant: Float = 0.55f): Float {
        if (dimension <= 0f || overshoot <= 0f) return 0f
        return (1f - (1f / ((overshoot * constant / dimension) + 1f))) * dimension
    }
}

/**
 * True iOS 26 / Telegram iOS Liquid Glass surface for floating navigation bars,
 * circular back/action orbs, header capsules, and the floating composer pill.
 * Refracts live scrolling wallpaper/content underneath via Kyant0 AndroidLiquidGlass.
 */
fun Modifier.telegramLiquidGlass(
    backdrop: LayerBackdrop,
    shape: Shape,
    isDark: Boolean,
    tintAlpha: Float = if (isDark) 0.34f else 0.72f,
    blurRadius: Dp = 18.dp,
    lensRadius: Dp = 10.dp,
    lensDepth: Dp = 20.dp,
    shadowRadius: Dp = 12.dp
): Modifier {
    val surfaceTint = if (isDark) {
        Color(0xFF1C1C1E).copy(alpha = tintAlpha)
    } else {
        Color(0xFFFFFFFF).copy(alpha = tintAlpha)
    }
    return this.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            if (Build.VERSION.SDK_INT >= 33) {
                blur(blurRadius.toPx())
                lens(lensRadius.toPx(), lensDepth.toPx(), chromaticAberration = true)
            } else if (Build.VERSION.SDK_INT >= 31) {
                blur(blurRadius.toPx())
            }
        },
        highlight = { ios26GlassHighlight(isDark) },
        shadow = {
            Shadow(
                radius = shadowRadius,
                color = Color.Black.copy(alpha = if (isDark) 0.26f else 0.08f)
            )
        },
        onDrawSurface = { drawRect(surfaceTint) }
    )
}

/**
 * Formats typing status text in natural Indonesian for both 1:1 and Group chats.
 */
fun formatTypingLabel(typing: TypingState, isGroup: Boolean, short: Boolean = false): String {
    val isAudio = typing.media == "audio"
    val verb = if (isAudio) {
        if (short) "merekam suara" else "sedang merekam suara"
    } else {
        if (short) "mengetik" else "sedang mengetik"
    }
    return if (isGroup && typing.senderName.isNotBlank()) {
        val first = typing.senderName.substringBefore(" ").take(14)
        "$first $verb"
    } else {
        verb
    }
}

/**
 * Telegram / iOS Liquid 3-dot wave indicator.
 * Uses continuous sinusoidal phase offset (0, 120deg, 240deg) for smooth 120fps bounce,
 * scale bloom, and opacity pulse with zero GC allocations.
 */
@Composable
fun IosTypingDots(
    color: Color,
    dotSize: Dp = 6.dp,
    spacing: Dp = 3.5.dp,
    bounceHeightPx: Float = 5.5f,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "ios_typing_wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "typing_phase"
    )

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            val wave = sin(phase - i * 1.15f)
            val lift = ((wave + 1f) * 0.5f) // 0f..1f
            val scale = 0.78f + 0.30f * lift
            val alpha = 0.42f + 0.58f * lift
            val ty = -bounceHeightPx * lift

            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationY = ty
                        this.alpha = alpha
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Floating Telegram iOS incoming typing bubble shown at the bottom of ChatDetailScreen
 * whenever a contact or group member is actively typing or recording audio.
 */
@Composable
fun TelegramTypingBubble(
    typing: TypingState,
    isGroup: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomEnd = 18.dp,
        bottomStart = 5.dp
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .clip(bubbleShape)
                .background(palette.bubbleIncoming)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            if (isGroup && typing.senderName.isNotBlank()) {
                Text(
                    text = typing.senderName,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IosTypingDots(
                    color = palette.accent,
                    dotSize = 7.dp,
                    spacing = 4.5.dp,
                    bounceHeightPx = 7f
                )
                if (typing.media == "audio") {
                    Text(
                        text = "merekam suara",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary
                    )
                }
            }
        }
    }
}
