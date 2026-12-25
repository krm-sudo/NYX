package com.app.nyx.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Balanced press-and-hold modifier tuned to 380ms:
 * - Fast enough to feel responsive (faster than Android's 500ms default)
 * - Safe against accidental triggers during scrolling (cancels if finger moves past touchSlop)
 * - Fires subtle haptic feedback right when the long-press threshold is reached
 */
fun Modifier.nyxHoldable(
    enabled: Boolean = true,
    holdDurationMs: Long = 380L,
    scaleDown: Float = 0.97f,
    onClick: () -> Unit,
    onLongPress: () -> Unit
): Modifier = composed {
    val latestOnClick by rememberUpdatedState(onClick)
    val latestOnLongPress by rememberUpdatedState(onLongPress)
    val haptic = LocalHapticFeedback.current
    var isPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) scaleDown else 1f,
        animationSpec = AppleMotion.ButtonRelease,
        label = "nyx_holdable_scale"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(enabled, holdDurationMs) {
            if (!enabled) return@pointerInput
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startPos = down.position
                isPressed = true
                var longPressed = false
                var movedTooFar = false
                var released = false

                try {
                    val result = withTimeoutOrNull(holdDurationMs) {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) {
                                released = true
                                if (!change.isConsumed && !movedTooFar) {
                                    change.consume()
                                }
                                break
                            }
                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if ((dx * dx + dy * dy) > (slop * slop)) {
                                movedTooFar = true
                                break
                            }
                        }
                        true
                    }

                    if (result == null && !released && !movedTooFar) {
                        // Hold duration reached cleanly without scrolling!
                        longPressed = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        latestOnLongPress()
                        // Drain remaining events until finger lifts so click/scroll doesn't fire
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: event.changes.firstOrNull()
                                ?: break
                            change.consume()
                            if (change.changedToUpIgnoreConsumed() || !change.pressed) break
                        }
                    } else if (released && !movedTooFar && !longPressed) {
                        latestOnClick()
                    }
                } finally {
                    isPressed = false
                }
            }
        }
}
