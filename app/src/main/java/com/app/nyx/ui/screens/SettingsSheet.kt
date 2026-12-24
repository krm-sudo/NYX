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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.app.nyx.ui.components.NyxGhostPeekIcon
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
        // 1. Twitch-style Full-Bleed Profile Banner (Ghost Peek + Live Connection Status)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.linearGradient(
                        colors = if (palette.isDark) {
                            listOf(Color(0xFF281945), Color(0xFF18181B))
                        } else {
                            listOf(Color(0xFFEDE7FF), Color(0xFFFFFFFF))
                        }
                    )
                )
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NyxGhostPeekIcon(size = 58.dp)
                Spacer(Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Nyx",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.5).sp,
                            color = palette.textPrimary
                        )
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (shieldEnabled) palette.successSoft else palette.surfaceElevated)
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = if (shieldEnabled) "LIVE" else "OFF",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.6.sp,
                                color = if (shieldEnabled) palette.success else palette.textMuted
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (status.loggedIn) connectedPhoneLabel else "Belum tertaut",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // 2. 2x2 Tactile Bento Quick-Control Grid (Big 122dp tiles + 28dp SF Symbols, zero tiny buttons!)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tile 1: Nyx Shield (ON/OFF)
            NyxBentoTile(
                icon = NyxIcons.EclipseEye,
                title = "Nyx Shield",
                statusText = if (shieldEnabled) "Aktif" else "Mati",
                highlighted = shieldEnabled,
                accentColor = palette.accent,
                onClick = { onToggleShield(!shieldEnabled) },
                modifier = Modifier.weight(1f)
            )
            // Tile 2: WhatsApp Pairing / 1-Tap Putuskan
            NyxBentoTile(
                icon = NyxIcons.LinkPair,
                title = "WhatsApp",
                statusText = if (status.loggedIn) "Putuskan" else "Tautkan",
                highlighted = false,
                accentColor = if (status.loggedIn) palette.danger else palette.accent,
                onClick = { if (status.loggedIn) onLogoutWa() else onOpenPairing() },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Tile 3: Simpan Otomatis (/Documents/NYX)
            NyxBentoTile(
                icon = NyxIcons.Download,
                title = "Auto-Vault",
                statusText = if (hasAutoVault) "Aktif" else "Izinkan",
                highlighted = false,
                accentColor = if (hasAutoVault) palette.success else palette.accent,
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
                },
                modifier = Modifier.weight(1f)
            )
            // Tile 4: Kunci Aplikasi
            NyxBentoTile(
                icon = NyxIcons.Lock,
                title = "Kunci App",
                statusText = lockMode.label,
                highlighted = lockMode != NyxLockMode.OFF,
                accentColor = palette.accent,
                onClick = { showLockPicker = true },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(18.dp))

        // 3. Borderless Utility Rows (Large 56dp+ touch targets)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.surface)
                    .bouncyClickable(scaleDown = 0.97f) {
                        runCatching {
                            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                data = Uri.parse("package:${context.packageName}")
                            }
                            context.startActivity(intent)
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = NyxIcons.ShieldCheck,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(23.dp)
                    )
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    text = "Baterai Latar Belakang",
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = NyxIcons.ChevronRight,
                    contentDescription = null,
                    tint = palette.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.height(12.dp))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.dangerSoft)
                .bouncyClickable(scaleDown = 0.96f) {
                    onClearHistory()
                    Toast.makeText(context, "Arsip & cache dibersihkan", Toast.LENGTH_SHORT).show()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Bersihkan Arsip",
                color = palette.danger,
                fontWeight = FontWeight.Bold,
                fontSize = 15.5.sp
            )
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = "Nyx v1.0.0 • Mfkm_",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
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
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(start = 6.dp, bottom = 8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(palette.accent)
        )
        Text(
            text = title,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = palette.textMuted
        )
    }
}

@Composable
private fun IosGroupedSection(content: @Composable () -> Unit) {
    val palette = LocalNyxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(palette.surface)
            .border(1.dp, palette.divider.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
    ) {
        content()
    }
}

@Composable
private fun IosRowDivider() {
    val palette = LocalNyxPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp),
        thickness = 0.6.dp,
        color = palette.divider.copy(alpha = 0.7f)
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
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(palette.accentSoft),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = palette.accent,
                modifier = Modifier.size(19.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(1.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (trailingText.isNotBlank()) {
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(trailingColor.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = trailingText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = trailingColor,
                    maxLines = 1
                )
            }
        } else {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = NyxIcons.ChevronRight,
                contentDescription = null,
                tint = palette.textMuted.copy(alpha = 0.65f),
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun NyxBentoTile(
    icon: ImageVector,
    title: String,
    statusText: String,
    highlighted: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val bg = if (highlighted) accentColor else palette.surface
    val titleColor = if (highlighted) Color.White else palette.textPrimary
    val iconTint = if (highlighted) Color.White else accentColor
    val badgeBg = if (highlighted) Color.White.copy(alpha = 0.22f) else accentColor.copy(alpha = 0.16f)
    val badgeText = if (highlighted) Color.White else accentColor

    Column(
        modifier = modifier
            .height(122.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .bouncyClickable(scaleDown = 0.95f, onClick = onClick)
            .padding(16.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(28.dp)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = statusText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = badgeText,
                    maxLines = 1
                )
            }
        }
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
