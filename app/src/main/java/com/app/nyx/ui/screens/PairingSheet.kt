package com.app.nyx.ui.screens

import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.runtime.DisposableEffect
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.EngineStatus
import com.app.nyx.ui.components.NyxGhostPeekIcon
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Unslopped Beeper Nocturnal Instrument Pairing Sheet:
 * - Animated self-drawing Canvas checkmark + emerald pulse + auto-dismiss (~1.65s) once WhatsApp connects
 * - Safe-area + imePadding + verticalScroll so sheet never clips on small screens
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
    val haptic = LocalHapticFeedback.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()

    fun hideIme() {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    LaunchedEffect(status.loggedIn) {
        if (status.loggedIn) hideIme()
    }
    DisposableEffect(Unit) {
        onDispose { hideIme() }
    }

    var phone by remember { mutableStateOf(initialPhone) }
    var loading by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf(status.pairingCode) }
    var dismissedServerCode by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val phoneFocusRequester = remember { FocusRequester() }

    LaunchedEffect(status.pairingCode) {
        if (status.pairingCode.isNotBlank() && status.pairingCode != dismissedServerCode) {
            code = status.pairingCode
        }
    }

    fun resetToEditNumber() {
        dismissedServerCode = status.pairingCode.ifBlank { code }.ifBlank { null }
        code = ""
        errorMsg = null
        scope.launch {
            delay(60L)
            runCatching { phoneFocusRequester.requestFocus() }
            keyboardController?.show()
        }
    }

    val connectedPhone = remember(status.jid, status.pushName) {
        val raw = status.jid.substringBefore("@").substringBefore(":").filter { it.isDigit() }
        if (raw.isNotBlank()) "+$raw" else status.pushName.ifBlank { "WhatsApp Aktif" }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.62f))
            .statusBarsPadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { hideIme(); onDismiss() }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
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
                .verticalScroll(rememberScrollState())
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

            AnimatedContent(
                targetState = status.loggedIn,
                transitionSpec = {
                    (fadeIn(tween(420)) + scaleIn(initialScale = 0.94f, animationSpec = tween(420)))
                        .togetherWith(fadeOut(tween(260)) + scaleOut(targetScale = 0.96f, animationSpec = tween(260)))
                },
                label = "pairing_connected_morph"
            ) { connected ->
                if (connected) {
                    ConnectedSuccessContent(
                        phoneLabel = connectedPhone,
                        onFinished = {
                            hideIme()
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDismiss()
                        }
                    )
                } else {
                    Column(modifier = Modifier.fillMaxWidth()) {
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

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.background)
                                .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                                .padding(start = 14.dp, end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.weight(1f),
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
                                        val filtered = next.filter { it.isDigit() || it == '+' }
                                        if (filtered != phone) {
                                            phone = filtered
                                            errorMsg = null
                                            if (code.isNotBlank()) {
                                                dismissedServerCode = status.pairingCode.ifBlank { code }.ifBlank { null }
                                                code = ""
                                            }
                                        }
                                    },
                                    enabled = !loading,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    textStyle = TextStyle(
                                        color = c.textPrimary,
                                        fontFamily = NyxMonoFontFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    cursorBrush = SolidColor(c.accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(phoneFocusRequester)
                                )
                            }
                            if (phone.isNotEmpty() && !loading) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .bouncyClickable {
                                            phone = ""
                                            resetToEditNumber()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = NyxIcons.Close,
                                        contentDescription = "Hapus nomor",
                                        tint = c.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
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
                                    } else {
                                        val digits = phone.filter { it.isDigit() }
                                        if (digits.length < 8) {
                                            errorMsg = "Masukkan nomor WhatsApp dengan kode negara (contoh: 628...)"
                                            return@bouncyClickable
                                        }
                                        hideIme()
                                        onSavePhone(digits)
                                        loading = true
                                        errorMsg = null
                                        scope.launch {
                                            val res = onRequestPair(digits)
                                            loading = false
                                            res.onSuccess { got ->
                                                dismissedServerCode = null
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

                        if (code.isNotBlank() && !loading) {
                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(c.background)
                                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(12.dp))
                                    .bouncyClickable(scaleDown = 0.98f) {
                                        resetToEditNumber()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Ganti Nomor",
                                    color = c.textSecondary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Medium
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
        }
    }
}

@Composable
private fun ConnectedSuccessContent(
    phoneLabel: String,
    onFinished: () -> Unit
) {
    val c = LocalNyxPalette.current
    val ringProgress = remember { Animatable(0f) }
    val checkProgress = remember { Animatable(0f) }
    val pulseRadius = remember { Animatable(0.85f) }
    val pulseAlpha = remember { Animatable(0.45f) }

    LaunchedEffect(Unit) {
        launch {
            ringProgress.animateTo(1f, animationSpec = tween(520, easing = FastOutSlowInEasing))
        }
        launch {
            delay(220)
            checkProgress.animateTo(1f, animationSpec = tween(460, easing = FastOutSlowInEasing))
        }
        launch {
            delay(420)
            launch { pulseRadius.animateTo(1.38f, animationSpec = tween(720, easing = FastOutSlowInEasing)) }
            launch { pulseAlpha.animateTo(0f, animationSpec = tween(720, easing = FastOutSlowInEasing)) }
        }
        delay(1650)
        onFinished()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(86.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val baseR = size.minDimension * 0.36f

                // Outer soft pulse ring
                drawCircle(
                    color = c.success.copy(alpha = pulseAlpha.value),
                    radius = baseR * pulseRadius.value,
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.dp.toPx())
                )

                // Soft emerald fill disc
                drawCircle(
                    color = c.successSoft,
                    radius = baseR,
                    center = Offset(cx, cy)
                )

                // Animated drawing circle border
                drawArc(
                    color = c.success,
                    startAngle = -90f,
                    sweepAngle = 360f * ringProgress.value,
                    useCenter = false,
                    topLeft = Offset(cx - baseR, cy - baseR),
                    size = androidx.compose.ui.geometry.Size(baseR * 2f, baseR * 2f),
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )

                // Self-drawing checkmark path
                if (checkProgress.value > 0f) {
                    val full = Path().apply {
                        moveTo(cx - baseR * 0.34f, cy + baseR * 0.02f)
                        lineTo(cx - baseR * 0.08f, cy + baseR * 0.28f)
                        lineTo(cx + baseR * 0.38f, cy - baseR * 0.24f)
                    }
                    val partial = Path()
                    val pm = PathMeasure()
                    pm.setPath(full, false)
                    pm.getSegment(0f, pm.length * checkProgress.value, partial, true)
                    drawPath(
                        path = partial,
                        color = c.success,
                        style = Stroke(
                            width = 3.2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "WhatsApp Terhubung",
            color = c.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = phoneLabel,
            color = c.textSecondary,
            fontFamily = NyxMonoFontFamily,
            fontSize = 13.sp
        )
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
