package com.app.nyx.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.PairResult
import com.app.nyx.ui.components.NyxFormatters
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Simple 2-step Apple-style pairing sheet:
 * 1) Enter phone number -> Get 8-digit code
 * 2) Tap "Salin & Buka WhatsApp" -> Paste in Linked Devices -> Auto-dismisses when connected!
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingSheet(
    status: EngineStatus,
    initialPhone: String,
    onRequestPair: suspend (String) -> PairResult,
    onSavePhone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var phone by remember { mutableStateOf(initialPhone) }
    var loading by remember { mutableStateOf(false) }
    var pairCode by remember(status.pairingCode) { mutableStateOf(status.pairingCode) }
    var errorMsg by remember { mutableStateOf("") }

    // Auto-close sheet once WhatsApp finishes linking!
    LaunchedEffect(status.loggedIn) {
        if (status.loggedIn && pairCode.isNotBlank()) {
            delay(900L)
            onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.textPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (status.loggedIn) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .clip(CircleShape)
                        .background(palette.successSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.ShieldCheck,
                        contentDescription = null,
                        tint = palette.success,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "WhatsApp Terhubung",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = status.pushName.ifBlank { status.jid.substringBefore("@") },
                    fontSize = 15.sp,
                    color = palette.textSecondary
                )
                Spacer(Modifier.height(20.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .bouncyClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Selesai",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 16.sp
                    )
                }
                return@Column
            }

            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Color(0xFF0B0D17)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = NyxIcons.EclipseEye,
                    contentDescription = null,
                    tint = Color(0xFFF5F7FF),
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = if (pairCode.isBlank()) "Tautkan WhatsApp" else "Masukkan Kode di WA",
                fontSize = 23.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                color = palette.textPrimary
            )

            Spacer(Modifier.height(6.dp))

            Text(
                text = if (pairCode.isBlank()) {
                    "Cukup masukkan nomor WhatsApp kamu. Tidak perlu scan QR."
                } else {
                    "Salin kode di bawah, lalu tempel di WhatsApp → Perangkat Tertaut."
                },
                fontSize = 14.sp,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Spacer(Modifier.height(22.dp))

            if (pairCode.isBlank()) {
                // Clean iOS grouped input box
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.surfaceElevated)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        if (phone.isEmpty()) {
                            Text(
                                text = "0812 3456 7890",
                                color = palette.textMuted,
                                fontSize = 17.sp
                            )
                        }
                        BasicTextField(
                            value = phone,
                            onValueChange = { input ->
                                phone = input.filter { it.isDigit() || it == '+' || it == ' ' || it == '-' }
                                errorMsg = ""
                            },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            textStyle = TextStyle(
                                color = palette.textPrimary,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(palette.accent),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (phone.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(palette.textMuted.copy(alpha = 0.25f))
                                .bouncyClickable { phone = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = NyxIcons.Close,
                                contentDescription = "Hapus",
                                tint = palette.textSecondary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }

                if (errorMsg.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = errorMsg,
                        color = palette.danger,
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (loading || phone.length < 9) palette.accent.copy(alpha = 0.45f) else palette.accent)
                        .bouncyClickable {
                            if (loading || phone.length < 9) return@bouncyClickable
                            onSavePhone(phone)
                            loading = true
                            errorMsg = ""
                            scope.launch {
                                val res = onRequestPair(phone)
                                loading = false
                                if (res.alreadyLoggedIn) {
                                    onDismiss()
                                } else if (res.ok) {
                                    pairCode = res.code
                                } else {
                                    errorMsg = res.error
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.4.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = "Dapatkan Kode 8 Digit",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    }
                }
            } else {
                // Step 2: Big clean iOS code display + 1-tap Copy & Open WhatsApp!
                val cleanCode = pairCode.replace("-", "")
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(palette.surfaceElevated)
                        .padding(vertical = 20.dp, horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = pairCode,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 4.sp,
                        color = palette.textPrimary
                    )
                }

                Spacer(Modifier.height(14.dp))

                // 1-Tap Copy & Launch WhatsApp
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(palette.accent)
                        .bouncyClickable {
                            NyxFormatters.copyToClipboard(
                                context,
                                "Kode NYX",
                                cleanCode,
                                "Kode disalin — tempel di WhatsApp"
                            )
                            val waIntent = context.packageManager.getLaunchIntentForPackage("com.whatsapp")
                                ?: context.packageManager.getLaunchIntentForPackage("com.whatsapp.w4b")
                            if (waIntent != null) {
                                waIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { context.startActivity(waIntent) }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = NyxIcons.Copy,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Salin Kode & Buka WhatsApp",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 16.sp
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Ultra-concise 3-line guide
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.surfaceElevated)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StepRow("1", "Di WhatsApp, ketuk ⋮ → Perangkat Tertaut")
                    StepRow("2", "Ketuk Tautkan Perangkat → Tautkan dengan nomor telepon")
                    StepRow("3", "Tempel kode di atas — NYX akan otomatis aktif")
                }

                Spacer(Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .bouncyClickable { pairCode = "" }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Ganti Nomor",
                        color = palette.accent,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun StepRow(num: String, text: String) {
    val palette = LocalNyxPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = num,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = palette.accent
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            fontSize = 13.sp,
            color = palette.textSecondary,
            lineHeight = 18.sp
        )
    }
}
