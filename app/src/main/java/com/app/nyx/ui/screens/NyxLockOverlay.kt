package com.app.nyx.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette

@Composable
fun NyxLockOverlay(
    onVerifyPin: (String) -> Boolean,
    onRequestBiometric: () -> Unit,
    onUnlocked: () -> Unit
) {
    val palette = LocalNyxPalette.current
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0B0D17)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = NyxIcons.Phantom,
                contentDescription = null,
                tint = Color(0xFFF5F7FF),
                modifier = Modifier.size(34.dp)
            )
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "NYX Terkunci",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            color = palette.textPrimary
        )

        Spacer(Modifier.height(6.dp))

        Text(
            text = if (wrong) "PIN salah, coba lagi" else "Masukkan 4 digit PIN",
            fontSize = 13.5.sp,
            color = if (wrong) palette.danger else palette.textSecondary
        )

        Spacer(Modifier.height(22.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            repeat(4) { i ->
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(
                            if (i < pin.length) palette.accent else palette.surfaceElevated
                        )
                )
            }
        }

        Spacer(Modifier.height(34.dp))

        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("BIO", "0", "DEL")
        )

        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    row.forEach { key ->
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .background(palette.surface)
                                .bouncyClickable(scaleDown = 0.90f) {
                                    when (key) {
                                        "BIO" -> onRequestBiometric()
                                        "DEL" -> {
                                            if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                            wrong = false
                                        }
                                        else -> {
                                            if (pin.length < 4) {
                                                val next = pin + key
                                                pin = next
                                                wrong = false
                                                if (next.length == 4) {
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
                                    tint = palette.accent,
                                    modifier = Modifier.size(22.dp)
                                )
                                "DEL" -> Icon(
                                    imageVector = NyxIcons.Backspace,
                                    contentDescription = "Hapus",
                                    tint = palette.textSecondary,
                                    modifier = Modifier.size(22.dp)
                                )
                                else -> Text(
                                    text = key,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = palette.textPrimary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
