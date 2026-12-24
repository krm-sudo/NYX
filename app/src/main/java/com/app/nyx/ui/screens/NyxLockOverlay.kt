package com.app.nyx.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.NyxLockMode
import com.app.nyx.ui.components.NyxGhostPeekIcon
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily

/**
 * Unslopped Beeper Nocturnal Instrument Lock Screen:
 * - Synced 6-digit PIN with SettingsSheet.kt (also supports Biometric Only & Both)
 * - Rounded 14dp keypad tiles, NyxMonoFontFamily digits, Hugeicons, shake feedback on error
 */
@Composable
fun NyxLockOverlay(
    lockMode: NyxLockMode,
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onUnlocked: () -> Unit
) {
    val c = LocalNyxPalette.current
    val haptic = LocalHapticFeedback.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    val shakeX = remember { Animatable(0f) }

    LaunchedEffect(wrong) {
        if (wrong) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            listOf(-14f, 14f, -10f, 10f, -5f, 0f).forEach { target ->
                shakeX.animateTo(target, animationSpec = tween(48))
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NyxGhostPeekIcon(size = 64.dp)

            Spacer(Modifier.height(16.dp))

            Text(
                text = "Nyx Terkunci",
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium,
                color = c.textPrimary
            )

            Spacer(Modifier.height(6.dp))

            if (lockMode == NyxLockMode.BIOMETRIC_ONLY) {
                Text(
                    text = "Gunakan biometrik atau kunci layar HP",
                    fontSize = 13.5.sp,
                    color = c.textSecondary
                )

                Spacer(Modifier.height(28.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.ctaBg)
                        .bouncyClickable(scaleDown = 0.97f) { onRequestBiometric() },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = NyxIcons.Lock,
                            contentDescription = null,
                            tint = c.ctaText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Buka Kunci",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.ctaText
                        )
                    }
                }
                return@Column
            }

            Text(
                text = if (wrong) "PIN salah, coba lagi" else "Masukkan 6 digit PIN",
                fontSize = 13.5.sp,
                color = if (wrong) c.danger else c.textSecondary
            )

            Spacer(Modifier.height(22.dp))

            Row(
                modifier = Modifier.graphicsLayer { translationX = shakeX.value },
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                repeat(6) { i ->
                    val filled = i < pin.length
                    val dotColor by animateColorAsState(
                        targetValue = when {
                            wrong -> c.danger
                            filled -> c.accent
                            else -> c.surfaceElevated
                        },
                        animationSpec = tween(220),
                        label = "pin_dot"
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                            .border(1.dp, if (filled) dotColor else c.hairlineStrong, CircleShape)
                    )
                }
            }

            Spacer(Modifier.height(30.dp))

            val showBioKey = lockMode == NyxLockMode.BOTH
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf(if (showBioKey) "BIO" else "", "0", "DEL")
            )

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        row.forEach { key ->
                            if (key.isEmpty()) {
                                Spacer(modifier = Modifier.weight(1f).height(58.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(58.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(c.surface)
                                        .border(1.dp, c.divider, RoundedCornerShape(14.dp))
                                        .bouncyClickable(scaleDown = 0.93f) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            when (key) {
                                                "BIO" -> onRequestBiometric()
                                                "DEL" -> {
                                                    if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                                    wrong = false
                                                }
                                                else -> {
                                                    if (pin.length < 6) {
                                                        val next = pin + key
                                                        pin = next
                                                        wrong = false
                                                        if (next.length == 6) {
                                                            if (onVerifyPin(next)) {
                                                                onUnlocked()
                                                            } else {
                                                                wrong = true
                                                                pin = ""
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (key) {
                                        "BIO" -> Icon(
                                            imageVector = NyxIcons.Lock,
                                            contentDescription = "Biometrik",
                                            tint = c.accent,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        "DEL" -> Icon(
                                            imageVector = NyxIcons.Backspace,
                                            contentDescription = "Hapus",
                                            tint = c.textSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        else -> Text(
                                            text = key,
                                            fontFamily = NyxMonoFontFamily,
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = c.textPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
