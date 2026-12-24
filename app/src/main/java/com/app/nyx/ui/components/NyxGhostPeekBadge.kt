package com.app.nyx.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.nyx.ui.theme.LocalNyxPalette

/**
 * In-app Nyx brand mark: ONLY the Ghost Peek character with NO background box/squircle.
 */
@Composable
fun NyxGhostPeekIcon(
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val isDark = LocalNyxPalette.current.isDark
    NyxGhostPeekCharacter(
        size = size,
        showRimLight = isDark,
        modifier = modifier
    )
}

/**
 * Standalone Ghost Peek character ONLY (no squircle frame), used across app UI and Splash Screen.
 */
@Composable
fun NyxGhostPeekCharacter(
    size: Dp = 152.dp,
    showRimLight: Boolean = true,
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

        drawPath(
            path = body,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFF171522), Color(0xFF07060B))
            )
        )

        if (showRimLight) {
            drawPath(
                path = body,
                color = Color(0xFFC4B5FD).copy(alpha = 0.36f),
                style = Stroke(width = 3.0f * sx)
            )
        }

        val leftEye = Path().apply {
            moveTo(101f * sx, 112f * sy)
            cubicTo(113f * sx, 111f * sy, 119f * sx, 124f * sy, 117f * sx, 142f * sy)
            cubicTo(115f * sx, 160f * sy, 105f * sx, 172f * sy, 94f * sx, 171f * sy)
            cubicTo(82f * sx, 170f * sy, 77f * sx, 156f * sy, 79f * sx, 138f * sy)
            cubicTo(81f * sx, 122f * sy, 90f * sx, 113f * sy, 101f * sx, 112f * sy)
            close()
        }
        drawPath(path = leftEye, color = Color.White)

        val rightEye = Path().apply {
            moveTo(155f * sx, 112f * sy)
            cubicTo(166f * sx, 113f * sy, 175f * sx, 122f * sy, 177f * sx, 138f * sy)
            cubicTo(179f * sx, 156f * sy, 174f * sx, 170f * sy, 162f * sx, 171f * sy)
            cubicTo(151f * sx, 172f * sy, 141f * sx, 160f * sy, 139f * sx, 142f * sy)
            cubicTo(137f * sx, 124f * sy, 143f * sx, 111f * sy, 155f * sx, 112f * sy)
            close()
        }
        drawPath(path = rightEye, color = Color.White)
    }
}

/**
 * Full-screen Nyx Splash Overlay:
 * Smooth dark-purple to black gradient + large Framr-scale Ghost Peek character only (152dp).
 */
@Composable
fun NyxSplashOverlay(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(tween(320)) + scaleOut(targetScale = 1.04f, animationSpec = tween(320))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF261147),
                            Color(0xFF130924),
                            Color(0xFF060608)
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF6D28D9).copy(alpha = 0.24f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.48f),
                        radius = size.minDimension * 0.55f
                    ),
                    radius = size.minDimension * 0.55f,
                    center = Offset(size.width * 0.5f, size.height * 0.48f)
                )
            }
            NyxGhostPeekCharacter(
                size = 152.dp,
                showRimLight = true
            )
        }
    }
}
