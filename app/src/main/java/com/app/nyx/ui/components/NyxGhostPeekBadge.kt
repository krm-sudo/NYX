package com.app.nyx.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.random.Random

/**
 * In-app Nyx brand mark: ONLY the Ghost Peek character with NO background box/squircle.
 * - Dark mode -> crisp white Ghost Peek with dark eyes.
 * - Light mode -> classic black Ghost Peek with white eyes.
 * - Subtle natural blink every 4.2s - 8.2s while inside the app.
 */
@Composable
fun NyxGhostPeekIcon(
    size: Dp = 44.dp,
    enableBlink: Boolean = true,
    modifier: Modifier = Modifier
) {
    val isDark = LocalNyxPalette.current.isDark
    val blinkScaleY = remember { Animatable(1f) }

    LaunchedEffect(enableBlink) {
        if (!enableBlink) {
            blinkScaleY.snapTo(1f)
            return@LaunchedEffect
        }
        // Small initial offset so multiple icons on screen don't blink in robotic unison
        delay(Random.nextLong(2200L, 5200L))
        while (isActive) {
            blinkScaleY.animateTo(0.08f, animationSpec = tween(65, easing = FastOutSlowInEasing))
            blinkScaleY.animateTo(1f, animationSpec = tween(75, easing = FastOutSlowInEasing))
            delay(Random.nextLong(4200L, 8200L))
        }
    }

    NyxGhostPeekCharacter(
        size = size,
        isLightGhost = isDark,
        showRimLight = isDark,
        eyeOffsetX = 0f,
        eyeScaleY = blinkScaleY.value,
        modifier = modifier
    )
}

/**
 * Standalone Ghost Peek character ONLY (no squircle frame), used across app UI and Splash Screen.
 * Supports theme-aware white/black body, horizontal eye glance (`eyeOffsetX` in 256-space),
 * and vertical eye blink (`eyeScaleY` 0.08f..1f).
 */
@Composable
fun NyxGhostPeekCharacter(
    size: Dp = 152.dp,
    isLightGhost: Boolean = false,
    showRimLight: Boolean = true,
    eyeOffsetX: Float = 0f,
    eyeScaleY: Float = 1f,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(size)) {
        val sx = this.size.width / 256f
        val sy = this.size.height / 256f

        val body = Path().apply {
            moveTo(128f * sx, 44f * sy)
            cubicTo(180f * sx, 44f * sy, 206f * sx, 82f * sy, 206f * sx, 146f * sy)
            cubicTo(206f * sx, 188f * sy, 193f * sx, 216f * sy, 170f * sx, 216f * sy)
            cubicTo(155f * sx, 216f * sy, 147f * sx, 203f * sy, 128f * sx, 203f * sy)
            cubicTo(109f * sx, 203f * sy, 101f * sx, 216f * sy, 86f * sx, 216f * sy)
            cubicTo(63f * sx, 216f * sy, 50f * sx, 188f * sy, 50f * sx, 146f * sy)
            cubicTo(50f * sx, 82f * sy, 76f * sx, 44f * sy, 128f * sx, 44f * sy)
            close()
        }

        val bodyBrush = if (isLightGhost) {
            Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFE6E6EE))
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(Color(0xFF171522), Color(0xFF07060B))
            )
        }
        drawPath(path = body, brush = bodyBrush)

        if (showRimLight && !isLightGhost) {
            drawPath(
                path = body,
                color = Color(0xFFC4B5FD).copy(alpha = 0.36f),
                style = Stroke(width = 3.0f * sx)
            )
        } else if (isLightGhost) {
            drawPath(
                path = body,
                color = Color(0xFFFFFFFF).copy(alpha = 0.45f),
                style = Stroke(width = 2.0f * sx)
            )
        }

        val eyeColor = if (isLightGhost) Color(0xFF0C0B12) else Color.White
        val clampedScaleY = eyeScaleY.coerceIn(0.06f, 1.05f)
        val eyePivotY = 141.5f * sy

        translate(left = eyeOffsetX * sx, top = 0f) {
            scale(
                scaleX = 1f,
                scaleY = clampedScaleY,
                pivot = Offset(128f * sx, eyePivotY)
            ) {
                val leftEye = Path().apply {
                    moveTo(101f * sx, 112f * sy)
                    cubicTo(113f * sx, 111f * sy, 119f * sx, 124f * sy, 117f * sx, 142f * sy)
                    cubicTo(115f * sx, 160f * sy, 105f * sx, 172f * sy, 94f * sx, 171f * sy)
                    cubicTo(82f * sx, 170f * sy, 77f * sx, 156f * sy, 79f * sx, 138f * sy)
                    cubicTo(81f * sx, 122f * sy, 90f * sx, 113f * sy, 101f * sx, 112f * sy)
                    close()
                }
                drawPath(path = leftEye, color = eyeColor)

                val rightEye = Path().apply {
                    moveTo(155f * sx, 112f * sy)
                    cubicTo(166f * sx, 113f * sy, 175f * sx, 122f * sy, 177f * sx, 138f * sy)
                    cubicTo(179f * sx, 156f * sy, 174f * sx, 170f * sy, 162f * sx, 171f * sy)
                    cubicTo(151f * sx, 172f * sy, 141f * sx, 160f * sy, 139f * sx, 142f * sy)
                    cubicTo(137f * sx, 124f * sy, 143f * sx, 111f * sy, 155f * sx, 112f * sy)
                    close()
                }
                drawPath(path = rightEye, color = eyeColor)
            }
        }
    }
}

/**
 * Full-screen Nyx Splash Overlay:
 * Lively Ghost Peek eye-glance sequence (left -> right -> center -> quick settle) ~1.05s total,
 * adapting cleanly to Dark Mode (white Ghost Peek) and Light Mode (black Ghost Peek).
 */
@Composable
fun NyxSplashOverlay(
    visible: Boolean,
    onFinished: () -> Unit = {}
) {
    val isDark = LocalNyxPalette.current.isDark
    val eyeOffsetX = remember { Animatable(0f) }
    val eyeScaleY = remember { Animatable(1f) }
    val charScale = remember { Animatable(0.92f) }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        eyeOffsetX.snapTo(0f)
        eyeScaleY.snapTo(1f)
        charScale.snapTo(0.92f)

        // 1. Subtle pop-in
        charScale.animateTo(1.0f, animationSpec = tween(160, easing = FastOutSlowInEasing))
        // 2. Glance slightly left
        eyeOffsetX.animateTo(-11.5f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        delay(65L)
        // 3. Glance slightly right
        eyeOffsetX.animateTo(11.5f, animationSpec = tween(260, easing = FastOutSlowInEasing))
        delay(65L)
        // 4. Return to center + crisp tiny blink
        eyeOffsetX.animateTo(0f, animationSpec = tween(190, easing = FastOutSlowInEasing))
        eyeScaleY.animateTo(0.10f, animationSpec = tween(55, easing = FastOutSlowInEasing))
        eyeScaleY.animateTo(1f, animationSpec = tween(65, easing = FastOutSlowInEasing))
        delay(60L)
        onFinished()
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(280)) + scaleOut(targetScale = 1.05f, animationSpec = tween(280))
    ) {
        val bgBrush = if (isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFF0C0A14),
                    Color(0xFF070709)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color(0xFFF9F9FC),
                    Color(0xFFF0F0F5)
                )
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBrush),
            contentAlignment = Alignment.Center
        ) {
            if (isDark) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF7C3AED).copy(alpha = 0.16f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.48f),
                            radius = size.minDimension * 0.52f
                        ),
                        radius = size.minDimension * 0.52f,
                        center = Offset(size.width * 0.5f, size.height * 0.48f)
                    )
                }
            }
            NyxGhostPeekCharacter(
                size = 148.dp,
                isLightGhost = isDark,
                showRimLight = isDark,
                eyeOffsetX = eyeOffsetX.value,
                eyeScaleY = eyeScaleY.value,
                modifier = Modifier.graphicsLayer {
                    scaleX = charScale.value
                    scaleY = charScale.value
                }
            )
        }
    }
}
