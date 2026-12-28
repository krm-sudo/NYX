package com.app.nyx.ui.screens

import com.app.nyx.security.NyxIntegrityGuard
import android.content.Context
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextAlign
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
import com.app.nyx.ui.components.WallpaperPickerDialog
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.components.wallpaperLabelForSpec
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import kotlinx.coroutines.launch

/**
 * Unslopped Beeper Nocturnal Instrument Settings Screen:
 * - Quiet 56dp header ("Setelan")
 * - Flat graphite Identity Card (Ghost Peek + Nyx + Mono phone + live dot)
 * - Grouped 16dp rounded cards with 56dp rows, 48dp inset hairlines, Hugeicons, and silky switch
 * - 1-tap Putuskan WhatsApp, Bersihkan Arsip, and Nyx v1.0.0 · Mfkm_ mono footer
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
    tempCacheSizeLabel: String = "0 MB",
    onClearTempCache: () -> Unit = {},
    globalWallpaperSpec: String = "nyx",
    globalWallpaperDim: Float = 0.25f,
    onSaveGlobalWallpaper: (spec: String, dim: Float) -> Unit = { _, _ -> },
    onClearHistory: () -> Unit,
    onStorageGranted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showLockPicker by remember { mutableStateOf(false) }
    var showGlobalWallpaper by remember { mutableStateOf(false) }
    var pendingPinMode by remember { mutableStateOf<NyxLockMode?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmClearVault by remember { mutableStateOf(false) }
    var hasAutoVault by remember { mutableStateOf(NyxAutoVault.hasStorageAccess(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = NyxAutoVault.hasStorageAccess(context)
                if (granted && !hasAutoVault) {
                    hasAutoVault = true
                    scope.launch {
                        val restored = NyxAutoVault.autoRestoreIfNeeded(context, forceMerge = true)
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

    val isPaired = status.loggedIn || status.jid.isNotBlank()
    val isLive = shieldEnabled && status.engineReachable && status.connected && status.loggedIn
    val isConnecting = shieldEnabled && isPaired && !isLive

    val connectedPhoneLabel = remember(status.jid, status.pushName, isPaired) {
        if (!isPaired) {
            "Belum tertaut"
        } else {
            val rawNum = status.jid.substringBefore("@").substringBefore(":").filter { it.isDigit() }
            if (rawNum.isNotBlank()) "+$rawNum" else status.pushName.ifBlank { "Terhubung" }
        }
    }

    val lockSummary = when (lockMode) {
        NyxLockMode.OFF -> "Nonaktif"
        NyxLockMode.BIOMETRIC_ONLY -> "Kunci Layar HP"
        NyxLockMode.PIN_ONLY, NyxLockMode.BOTH -> "PIN 6 Digit"
    }


    Column(
        modifier = modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(bottom = 124.dp)
    ) {
        // Quiet 56dp Beeper Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "Setelan",
                color = c.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.5).sp
            )
        }

        // Flat Graphite Identity Card (NO purple gradient banner)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(c.surface)
                .border(1.dp, c.divider, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                NyxGhostPeekIcon(size = 42.dp)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Nyx",
                        color = c.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = connectedPhoneLabel,
                        color = c.textSecondary,
                        fontFamily = NyxMonoFontFamily,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(when { isLive -> c.success; isConnecting -> c.textMuted; else -> c.danger })
                )
                Text(
                    text = when {
                        isLive -> "Aktif"
                        isConnecting -> "Menyambung"
                        !isPaired -> "Terputus"
                        else -> "Mati"
                    },
                    color = when { isLive -> c.success; isConnecting -> c.textSecondary; else -> c.danger },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Section 1: WhatsApp
        BeeperSectionLabel("WhatsApp")
        BeeperGroupedCard {
            BeeperSettingRow(
                icon = NyxIcons.ViewOnceEye,
                title = "Nyx Shield",
                onClick = {
                    if (!isPaired) {
                        onToggleShield(true)
                    } else {
                        onToggleShield(!shieldEnabled)
                    }
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!isPaired) {
                            Text(
                                text = "Tautkan dulu",
                                color = c.textMuted,
                                fontSize = 12.sp
                            )
                        }
                        NyxIosSwitch(
                            checked = isPaired && shieldEnabled,
                            onCheckedChange = { want ->
                                if (!isPaired) {
                                    onToggleShield(true)
                                } else {
                                    onToggleShield(want)
                                }
                            }
                        )
                    }
                }
            )
            BeeperRowDivider()
            BeeperSettingRow(
                icon = NyxIcons.LinkPair,
                title = "WhatsApp Pairing",
                onClick = {
                    if (isPaired) onLogoutWa() else onOpenPairing()
                },
                trailing = {
                    Text(
                        text = if (isPaired) "Putuskan" else "Tautkan",
                        color = if (isPaired) c.danger else c.accent,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            )
            BeeperRowDivider()
            BeeperSettingRow(
                icon = NyxIcons.ShieldCheck,
                title = "Baterai Latar Belakang",
                onClick = {
                    runCatching {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    }.onFailure {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                        }
                    }
                },
                trailing = {
                    Icon(
                        imageVector = NyxIcons.ChevronRight,
                        contentDescription = null,
                        tint = c.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        Spacer(Modifier.height(20.dp))

        // Section 1b: Tampilan (Global Wallpaper for All Chat Rooms)
        BeeperSectionLabel("Tampilan")
        BeeperGroupedCard {
            BeeperSettingRow(
                icon = NyxIcons.Wallpaper,
                title = "Wallpaper Chat",
                onClick = { showGlobalWallpaper = true },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = wallpaperLabelForSpec(globalWallpaperSpec),
                            color = c.textSecondary,
                            fontSize = 13.5.sp
                        )
                        Icon(
                            imageVector = NyxIcons.ChevronRight,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
        }

        Spacer(Modifier.height(20.dp))

        // Section 2: Penyimpanan & Privasi
        BeeperSectionLabel("Penyimpanan & Privasi")
        BeeperGroupedCard {
            BeeperSettingRow(
                icon = NyxIcons.Download,
                title = "Auto-Vault",
                onClick = {
                    if (hasAutoVault) {
                        scope.launch {
                            NyxAutoVault.autoSyncToExternal(context)
                            Toast.makeText(context, "Auto-Vault tersinkron ke /Documents/NYX", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            } else {
                                Toast.makeText(context, "Aktifkan izin penyimpanan di Pengaturan HP", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                },
                trailing = {
                    if (hasAutoVault) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Aktif",
                                color = c.success,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.danger.copy(alpha = 0.12f))
                                    .border(1.dp, c.danger.copy(alpha = 0.28f), RoundedCornerShape(8.dp))
                                    .bouncyClickable { confirmClearVault = true }
                                    .padding(horizontal = 9.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Bersihkan",
                                    color = c.danger,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    } else {
                        Text(
                            text = "Aktifkan",
                            color = c.accent,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            )
            BeeperRowDivider()
            BeeperSettingRow(
                icon = NyxIcons.Lock,
                title = "Kunci Aplikasi",
                onClick = { showLockPicker = true },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = lockSummary,
                            color = c.textSecondary,
                            fontSize = 13.5.sp
                        )
                        Icon(
                            imageVector = NyxIcons.ChevronRight,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
        }

        Spacer(Modifier.height(20.dp))

        // Full-width Clear Archive Button (48dp, 12dp radius)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(c.surface)
                .border(1.dp, c.divider, RoundedCornerShape(12.dp))
                .bouncyClickable(scaleDown = 0.98f) { confirmClear = true },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Bersihkan Aplikasi",
                color = c.danger,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(Modifier.height(22.dp))

        // Sumber Resmi Developer (Mfkm_)
        BeeperSectionLabel("Sumber Resmi")
        BeeperGroupedCard {
            BeeperSettingRow(
                icon = NyxIcons.Chats,
                title = "Saluran WhatsApp",
                onClick = {
                    NyxIntegrityGuard.openExternalUrl(context, NyxIntegrityGuard.OFFICIAL_WA_CHANNEL)
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Update Resmi",
                            color = c.accent,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Icon(
                            imageVector = NyxIcons.ChevronRight,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
            BeeperRowDivider()
            BeeperSettingRow(
                icon = NyxIcons.Share,
                title = "Instagram",
                onClick = {
                    NyxIntegrityGuard.openExternalUrl(context, NyxIntegrityGuard.OFFICIAL_IG_URL)
                },
                trailing = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "@mmfkm_",
                            color = c.textSecondary,
                            fontFamily = NyxMonoFontFamily,
                            fontSize = 12.5.sp
                        )
                        Icon(
                            imageVector = NyxIcons.ChevronRight,
                            contentDescription = null,
                            tint = c.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            )
        }

        Spacer(Modifier.height(18.dp))

        Text(
            text = "Nyx v1.0.0 · Mfkm_\nRilis resmi hanya melalui saluran di atas",
            color = c.textMuted,
            fontFamily = NyxMonoFontFamily,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (showGlobalWallpaper) {
        WallpaperPickerDialog(
            title = "Wallpaper Semua Chat",
            subtitle = "Langsung diterapkan ke seluruh ruang chat sekaligus",
            initialSpec = globalWallpaperSpec,
            initialDim = globalWallpaperDim,
            scopeKey = "global",
            confirmLabel = "Terapkan ke Semua",
            onDismiss = { showGlobalWallpaper = false },
            onSave = { spec, dim ->
                onSaveGlobalWallpaper(spec, dim)
                Toast.makeText(context, "Wallpaper diterapkan ke semua ruang chat", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (confirmClearVault) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { confirmClearVault = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            UnsavedMediaConfirmDialog(
                title = "Bersihkan Auto-Vault?",
                message = "Cadangan di folder /Documents/NYX akan dikosongkan, tetapi Auto-Vault tetap aktif.",
                confirmLabel = "Bersihkan",
                onDismiss = { confirmClearVault = false },
                onConfirm = {
                    confirmClearVault = false
                    scope.launch {
                        val ok = NyxAutoVault.clearExternalVault(context)
                        Toast.makeText(
                            context,
                            if (ok) "Auto-Vault berhasil dikosongkan" else "Gagal membersihkan Auto-Vault",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            )
        }
    }

    if (confirmClear) {
        Dialog(
            onDismissRequest = { confirmClear = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(18.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = "Bersihkan Aplikasi?",
                    color = c.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Semua pesan, obrolan arsip, status, log hapus, foto, video, dan cache lokal akan dihapus bersih seperti baru. Tautan WhatsApp tetap aman.",
                    color = c.textSecondary,
                    fontSize = 13.5.sp,
                    lineHeight = 19.sp
                )
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.surfaceElevated)
                            .bouncyClickable { confirmClear = false },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Batal", color = c.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.danger)
                            .bouncyClickable {
                                confirmClear = false
                                onClearHistory()
                                Toast.makeText(context, "Aplikasi berhasil dibersihkan", Toast.LENGTH_SHORT).show()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Bersihkan", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (showLockPicker) {
        Dialog(
            onDismissRequest = { showLockPicker = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 380.dp)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(c.surface)
                    .border(1.dp, c.hairlineStrong, RoundedCornerShape(18.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = "Kunci Aplikasi",
                    color = c.textPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(Modifier.height(12.dp))
                val effectiveLockMode = if (lockMode == NyxLockMode.BOTH) NyxLockMode.PIN_ONLY else lockMode
                val options = listOf(
                    NyxLockMode.OFF to "Nonaktif",
                    NyxLockMode.BIOMETRIC_ONLY to "Kunci Layar HP",
                    NyxLockMode.PIN_ONLY to "PIN 6 Digit"
                )
                options.forEachIndexed { idx, (mode, label) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showLockPicker = false
                                if (mode == NyxLockMode.PIN_ONLY && !hasPin) {
                                    pendingPinMode = mode
                                } else {
                                    onChangeLockMode(mode, null)
                                }
                            }
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, color = c.textPrimary, fontSize = 14.5.sp)
                        if (mode == effectiveLockMode) {
                            Icon(
                                imageVector = NyxIcons.Check,
                                contentDescription = null,
                                tint = c.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < options.lastIndex) {
                        HorizontalDivider(color = c.divider, thickness = 0.8.dp)
                    }
                }
                if (hasPin) {
                    Spacer(Modifier.height(10.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(c.accentSoft)
                            .border(1.dp, c.accentBorder, RoundedCornerShape(11.dp))
                            .bouncyClickable {
                                showLockPicker = false
                                pendingPinMode = NyxLockMode.PIN_ONLY
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Ubah PIN 6 Digit",
                            color = c.accent,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    pendingPinMode?.let { targetMode ->
        PinSetupModalDialog(
            isChanging = hasPin,
            onDismiss = { pendingPinMode = null },
            onPinSaved = { pin ->
                pendingPinMode = null
                onChangeLockMode(targetMode, pin)
                Toast.makeText(context, "PIN 6 digit aktif", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
private fun BeeperSectionLabel(title: String) {
    val c = LocalNyxPalette.current
    Text(
        text = title,
        color = c.textMuted,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 8.dp)
    )
}

@Composable
private fun BeeperGroupedCard(content: @Composable () -> Unit) {
    val c = LocalNyxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.divider, RoundedCornerShape(16.dp))
    ) {
        content()
    }
}

@Composable
private fun BeeperSettingRow(
    icon: ImageVector,
    title: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    val c = LocalNyxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = c.textSecondary,
                modifier = Modifier.size(19.dp)
            )
            Text(
                text = title,
                color = c.textPrimary,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

@Composable
private fun BeeperRowDivider() {
    val c = LocalNyxPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 48.dp, end = 16.dp),
        thickness = 1.dp,
        color = c.divider
    )
}

@Composable
private fun PinSetupModalDialog(
    isChanging: Boolean = false,
    onDismiss: () -> Unit,
    onPinSaved: (String) -> Unit
) {
    val c = LocalNyxPalette.current
    var pin by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 380.dp)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .border(1.dp, c.hairlineStrong, RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isChanging) "Ubah PIN 6 Digit" else "Buat PIN 6 Digit",
                color = c.textPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(6) { idx ->
                    val filled = idx < pin.length
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(if (filled) c.accent else c.surfaceElevated)
                            .border(1.dp, if (filled) c.accent else c.hairlineStrong, CircleShape)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            val keys = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("Batal", "0", "⌫")
            )
            keys.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    row.forEach { k ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(c.surfaceElevated)
                                .bouncyClickable {
                                    when (k) {
                                        "Batal" -> onDismiss()
                                        "⌫" -> if (pin.isNotEmpty()) pin = pin.dropLast(1)
                                        else -> {
                                            if (pin.length < 6) {
                                                pin += k
                                                if (pin.length == 6) onPinSaved(pin)
                                            }
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = k,
                                color = if (k == "Batal") c.textSecondary else c.textPrimary,
                                fontFamily = if (k.length == 1 && k[0].isDigit()) NyxMonoFontFamily else null,
                                fontSize = if (k == "Batal") 13.sp else 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}
