package com.app.nyx.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.EngineStatus
import com.app.nyx.ui.components.NyxGhostPeekIcon
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.launch

/**
 * Unslopped Beeper Nocturnal Instrument Pairing Sheet:
 * - Clean graphite bottom sheet + grab handle
 * - Ghost Peek 38dp + Tautkan WhatsApp
 * - Mono pair-code display + off-white primary CTA + plain mono 01/02/03 steps
 */
@Composable
fun PairingSheet(
    status: EngineStatus,
    initialPhone: String,
    onRequestPair: suspend (String) -> Result<String>,
    onSavePhone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var phone by remember { mutableStateOf(initialPhone) }
    var loading by remember { mutableStateOf(false) }
    var code by remember(status.pairingCode) { mutableStateOf(status.pairingCode) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(c.surface)
                .border(1.dp, c.hairlineStrong, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            // Grab handle
            Box(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.hairlineStrong)
            )
            Spacer(Modifier.height(18.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                NyxGhostPeekIcon(size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Tautkan WhatsApp",
                        color = c.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Masukkan kode 8 digit di Perangkat Tertaut",
                        color = c.textSecondary,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            // Phone input field
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.background)
                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (phone.isEmpty()) {
                    Text(
                        text = "Nomor WhatsApp (cth: 6281234567890)",
                        color = c.textMuted,
                        fontSize = 14.sp
                    )
                }
                BasicTextField(
                    value = phone,
                    onValueChange = { next ->
                        phone = next.filter { it.isDigit() || it == '+' }
                        errorMsg = null
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    textStyle = TextStyle(
                        color = c.textPrimary,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    cursorBrush = SolidColor(c.accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (code.isNotBlank()) {
                val formatted = remember(code) {
                    val clean = code.replace("-", "").replace(" ", "")
                    if (clean.length == 8) "${clean.take(4)} · ${clean.drop(4)}" else code
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.background)
                        .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = formatted,
                        color = c.textPrimary,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        letterSpacing = 3.5.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }

            if (!errorMsg.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = errorMsg!!,
                    color = c.danger,
                    fontSize = 12.5.sp
                )
            }

            Spacer(Modifier.height(14.dp))

            // Primary Off-White / Ink CTA
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.ctaBg)
                    .bouncyClickable(scaleDown = 0.98f) {
                        if (loading) return@bouncyClickable
                        if (code.isNotBlank()) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Nyx Pairing Code", code.replace("-", "").replace(" ", "")))
                            Toast.makeText(context, "Kode disalin — buka WhatsApp", Toast.LENGTH_SHORT).show()
                            val launch = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                                ?: context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
                            if (launch != null) {
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(launch)
                            }
                            onDismiss()
                        } else {
                            val digits = phone.filter { it.isDigit() }
                            if (digits.length < 8) {
                                errorMsg = "Masukkan nomor WhatsApp dengan kode negara (contoh: 628...)"
                                return@bouncyClickable
                            }
                            onSavePhone(digits)
                            loading = true
                            errorMsg = null
                            scope.launch {
                                val res = onRequestPair(digits)
                                loading = false
                                res.onSuccess { got ->
                                    code = got
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("Nyx Pairing Code", got.replace("-", "")))
                                    Toast.makeText(context, "Kode pairing siap & disalin", Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    errorMsg = err.message ?: "Gagal meminta kode pairing"
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        color = c.ctaText,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    Text(
                        text = if (code.isNotBlank()) "Salin Kode & Buka WhatsApp" else "Dapatkan Kode 8 Digit",
                        color = c.ctaText,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            Column(
                modifier = Modifier.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StepRow("01", "Buka WhatsApp, pilih Perangkat Tertaut")
                StepRow("02", "Pilih Tautkan dengan nomor telepon")
                StepRow("03", "Tempel kode di atas, Nyx otomatis aktif")
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun StepRow(num: String, text: String) {
    val c = LocalNyxPalette.current
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = num,
            color = c.accent,
            fontFamily = NyxMonoFontFamily,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = text,
            color = c.textSecondary,
            fontSize = 13.5.sp,
            lineHeight = 19.sp
        )
    }
}
