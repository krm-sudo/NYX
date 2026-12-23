package com.app.nyx.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.NyxAutoVault
import com.app.nyx.data.NyxLockMode
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.NyxIosSwitch
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.launch

/**
 * Clean Apple iOS 26 / Telegram iOS Settings tab:
 * - Eclipse Eye brand icon on Nyx Shield (zero legacy ghost icons)
 * - Displays connected phone number (+62...) on WhatsApp Pairing
 * - Distinct Lock Mode chooser (Off / Biometric Only / PIN Only / Both) with centered PIN keypad modal
 * - Safe Auto-Vault storage resume: restores first before syncing so reinstalled data is never clobbered
 */
@Composable
fun SettingsScreen(
    status: EngineStatus,
    shieldEnabled: Boolean,
    lockMode: NyxLockMode,
    hasPin: Boolean,
    onToggleShield: (Boolean) -> Unit,
    onChangeLockMode: (NyxLockMode, String?) -> Unit,
    onOpenPairing: () -> Unit,
    onLogoutWa: () -> Unit,
    onClearHistory: () -> Unit,
    onStorageGranted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showLockPicker by remember { mutableStateOf(false) }
    var pendingPinMode by remember { mutableStateOf<NyxLockMode?>(null) }
    var hasAutoVault by remember { mutableStateOf(NyxAutoVault.hasStorageAccess(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = NyxAutoVault.hasStorageAccess(context)
                if (granted && !hasAutoVault) {
                    hasAutoVault = true
                    scope.launch {
                        val restored = NyxAutoVault.autoRestoreIfNeeded(context)
                        if (restored) {
                            Toast.makeText(context, "Arsip chat & media berhasil dipulihkan", Toast.LENGTH_SHORT).show()
                        } else {
                            NyxAutoVault.autoSyncToExternal(context)
                        }
                        onStorageGranted()
                    }
                } else {
                    hasAutoVault = granted
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(status.messageCount) {
        hasAutoVault = NyxAutoVault.hasStorageAccess(context)
    }

    val connectedPhoneLabel = remember(status.jid, status.pushName) {
        val rawNum = status.jid.substringBefore("@").substringBefore(":").filter { it.isDigit() }
        if (rawNum.isNotBlank()) "+$rawNum" else status.pushName.ifBlank { "Terhubung" }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(top = 10.dp, bottom = 124.dp)
    ) {
        Text(
            text = "Setelan",
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.8).sp,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        )

        Spacer(Modifier.height(14.dp))

        IosSectionHeader("WHATSAPP")
        IosGroupedSection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = NyxIcons.EclipseEye,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nyx Shield",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = if (shieldEnabled) "Aktif menangkap pesan & Sekali Lihat" else "Nonaktif • Sesi & chat tetap tersimpan",
                        fontSize = 12.5.sp,
                        color = palette.textMuted
                    )
                }
                Spacer(Modifier.width(10.dp))
                NyxIosSwitch(
                    checked = shieldEnabled,
                    onCheckedChange = onToggleShield
                )
            }
            IosRowDivider()
            IosSettingsRow(
                icon = NyxIcons.LinkPair,
                title = "WhatsApp Pairing",
                subtitle = if (status.loggedIn) {
                    "Terhubung • $connectedPhoneLabel"
                } else {
                    "Ketuk untuk tautkan pakai kode 8 digit"
                },
                trailingText = if (status.loggedIn) "Putuskan" else "Tautkan",
                trailingColor = if (status.loggedIn) palette.danger else palette.accent,
                onClick = {
                    if (status.loggedIn) onLogoutWa() else onOpenPairing()
                }
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                IosRowDivider()
                IosSettingsRow(
                    icon = NyxIcons.ShieldCheck,
                    title = "Baterai Latar Belakang",
                    subtitle = "Cegah Android mematikan Nyx saat layar terkunci",
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        IosSectionHeader("PENYIMPANAN & PRIVASI")
        IosGroupedSection {
            IosSettingsRow(
                icon = NyxIcons.Download,
                title = "Simpan Otomatis (/Documents/NYX)",
                subtitle = if (hasAutoVault) {
                    "Aktif • Pesan & media otomatis tersimpan di latar belakang"
                } else {
                    "Aktifkan 1x agar chat & media aman saat uninstall/reset"
                },
                trailingText = if (hasAutoVault) "Aktif" else "Izinkan",
                trailingColor = if (hasAutoVault) palette.success else palette.accent,
                onClick = {
                    if (hasAutoVault) {
                        scope.launch {
                            val restored = NyxAutoVault.autoRestoreIfNeeded(context)
                            if (restored) {
                                onStorageGranted()
                                Toast.makeText(context, "Arsip dipulihkan dari /Documents/NYX", Toast.LENGTH_SHORT).show()
                            } else {
                                NyxAutoVault.autoSyncToExternal(context)
                                Toast.makeText(context, "Tersinkron ke /Documents/NYX", Toast.LENGTH_SHORT).show()
                            }
                        }
                    } else {
                        NyxAutoVault.openStorageAccessSettings(context)
                    }
                }
            )
            IosRowDivider()
            IosSettingsRow(
                icon = NyxIcons.Lock,
                title = "Kunci Aplikasi",
                subtitle = lockMode.subtitle,
                trailingText = lockMode.label,
                trailingColor = if (lockMode == NyxLockMode.OFF) palette.textMuted else palette.accent,
                onClick = { showLockPicker = true }
            )
        }

        Spacer(Modifier.height(20.dp))

        IosGroupedSection {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .bouncyClickable(scaleDown = 0.96f) {
                        onClearHistory()
                        Toast.makeText(context, "Arsip & cache dibersihkan", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Bersihkan Arsip Chat",
                    color = palette.danger,
                    fontWeight = FontWeight.Medium,
                    fontSize = 15.5.sp
                )
            }
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = "Nyx v1.0.0 • mfkm_",
            fontSize = 12.sp,
            color = palette.textMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }

    // iOS Lock Mode Chooser Modal
    if (showLockPicker) {
        Dialog(
            onDismissRequest = { showLockPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable { showLockPicker = false },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(palette.surfaceElevated)
                        .border(0.6.dp, palette.divider.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                        .clickable(enabled = false) {}
                        .padding(vertical = 18.dp)
                ) {
                    Text(
                        text = "Metode Kunci Aplikasi",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Pilih satu metode agar tidak dobel saat membuka Nyx.",
                        fontSize = 13.sp,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                    Spacer(Modifier.height(14.dp))

                    NyxLockMode.entries.forEachIndexed { idx, option ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 20.dp),
                                thickness = 0.5.dp,
                                color = palette.divider
                            )
                        }
                        val selected = option == lockMode
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLockPicker = false
                                    val needsPin = option == NyxLockMode.PIN_ONLY || option == NyxLockMode.BOTH
                                    if (needsPin && !hasPin) {
                                        pendingPinMode = option
                                    } else {
                                        onChangeLockMode(option, null)
                                        Toast.makeText(context, "Kunci: ${option.label}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    fontSize = 15.5.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (selected) palette.accent else palette.textPrimary
                                )
                                Text(
                                    text = option.subtitle,
                                    fontSize = 12.5.sp,
                                    color = palette.textMuted
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = NyxIcons.Check,
                                    contentDescription = null,
                                    tint = palette.accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    if (hasPin && (lockMode == NyxLockMode.PIN_ONLY || lockMode == NyxLockMode.BOTH)) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            thickness = 0.5.dp,
                            color = palette.divider
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLockPicker = false
                                    pendingPinMode = lockMode
                                }
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Text(
                                text = "Ubah PIN 4 Digit",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.accent
                            )
                        }
                    }
                }
            }
        }
    }

    // Centered Modal PIN Keypad Dialog (Zero keyboard overlap!)
    val targetMode = pendingPinMode
    if (targetMode != null) {
        PinSetupModalDialog(
            onDismiss = { pendingPinMode = null },
            onPinSaved = { pin ->
                onChangeLockMode(targetMode, pin)
                pendingPinMode = null
                Toast.makeText(context, "PIN tersimpan • ${targetMode.label}", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun PinSetupModalDialog(
    onDismiss: () -> Unit,
    onPinSaved: (String) -> Unit
) {
    val palette = LocalNyxPalette.current
    var pin by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.65f))
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(palette.surfaceElevated)
                    .border(0.6.dp, palette.divider.copy(alpha = 0.5f), RoundedCornerShape(26.dp))
                    .clickable(enabled = false) {}
                    .padding(horizontal = 20.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Buat PIN 4 Digit",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Ketuk 4 angka untuk mengunci Nyx",
                    fontSize = 13.sp,
                    color = palette.textSecondary
                )

                Spacer(Modifier.height(20.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    repeat(4) { i ->
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(
                                    if (i < pin.length) palette.accent else palette.surface
                                )
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("CANCEL", "0", "DEL")
                )

                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                            row.forEach { key ->
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(if (key == "CANCEL") Color.Transparent else palette.surface)
                                        .bouncyClickable(scaleDown = 0.90f) {
                                            when (key) {
                                                "CANCEL" -> onDismiss()
                                                "DEL" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                                else -> {
                                                    if (pin.length < 4) {
                                                        val next = pin + key
                                                        pin = next
                                                        if (next.length == 4) {
                                                            onPinSaved(next)
                                                        }
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    when (key) {
                                        "CANCEL" -> Text(
                                            text = "Batal",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = palette.textSecondary
                                        )
                                        "DEL" -> Icon(
                                            imageVector = NyxIcons.Backspace,
                                            contentDescription = "Hapus",
                                            tint = palette.textSecondary,
                                            modifier = Modifier.size(21.dp)
                                        )
                                        else -> Text(
                                            text = key,
                                            fontSize = 22.sp,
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
    }
}

@Composable
private fun IosSectionHeader(title: String) {
    val palette = LocalNyxPalette.current
    Text(
        text = title,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.5.sp,
        color = palette.textMuted,
        modifier = Modifier.padding(start = 16.dp, bottom = 7.dp)
    )
}

@Composable
private fun IosGroupedSection(content: @Composable () -> Unit) {
    val palette = LocalNyxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
    ) {
        content()
    }
}

@Composable
private fun IosRowDivider() {
    val palette = LocalNyxPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 52.dp),
        thickness = 0.5.dp,
        color = palette.divider
    )
}

@Composable
private fun IosSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailingText: String = "",
    trailingColor: Color = Color.Unspecified,
    onClick: () -> Unit
) {
    val palette = LocalNyxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.accent,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                color = palette.textPrimary
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    color = palette.textMuted
                )
            }
        }
        if (trailingText.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingText,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = trailingColor
            )
        } else {
            Icon(
                imageVector = NyxIcons.ChevronRight,
                contentDescription = null,
                tint = palette.textMuted.copy(alpha = 0.55f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}
