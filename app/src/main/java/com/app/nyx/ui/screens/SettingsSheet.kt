package com.app.nyx.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.data.BackupSummary
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.NyxBackupManager
import com.app.nyx.data.NyxThemeMode
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.launch

/**
 * Full-screen Apple iOS 26 Inset Grouped Settings tab.
 * Includes NYX Shield ON/OFF switch, WhatsApp 8-digit pairing, Biometric/PIN Lock,
 * persistent external Backup/Restore (survives uninstall & reset), and Theme picker.
 */
@Composable
fun SettingsScreen(
    status: EngineStatus,
    shieldEnabled: Boolean,
    themeMode: NyxThemeMode,
    lockEnabled: Boolean,
    hasPin: Boolean,
    onToggleShield: (Boolean) -> Unit,
    onSelectTheme: (NyxThemeMode) -> Unit,
    onToggleLock: (Boolean, String?) -> Unit,
    onOpenPairing: () -> Unit,
    onLogoutWa: () -> Unit,
    onClearHistory: () -> Unit,
    onBackupRestored: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var settingPin by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var busyBackup by remember { mutableStateOf(false) }
    var summary by remember { mutableStateOf(BackupSummary(false, 0, 0L)) }

    LaunchedEffect(status.messageCount, status.viewOnceCount) {
        summary = NyxBackupManager.getSummary(context)
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            busyBackup = true
            scope.launch {
                val res = NyxBackupManager.exportBackupZip(context, uri)
                busyBackup = false
                res.onSuccess { count ->
                    Toast.makeText(
                        context,
                        "Cadangan berhasil ($count file disimpan aman)",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Gagal mencadangkan: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            busyBackup = true
            scope.launch {
                val res = NyxBackupManager.restoreBackupZip(context, uri)
                busyBackup = false
                res.onSuccess { count ->
                    summary = NyxBackupManager.getSummary(context)
                    onBackupRestored()
                    Toast.makeText(
                        context,
                        "Pulih $count file! Silakan segarkan/restart NYX.",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        "Gagal memulihkan: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(top = 10.dp, bottom = 106.dp)
    ) {
        Text(
            text = "Pengaturan",
            fontSize = 34.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.8).sp,
            color = palette.textPrimary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
        )

        Spacer(Modifier.height(14.dp))

        IosSectionHeader("KONEKSI WHATSAPP")
        IosGroupedSection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(NyxIcons.Phantom, Color(0xFF0B0D17))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NYX Shield (ON / OFF)",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = if (shieldEnabled) "Aktif di latar belakang" else "Nonaktif • Sesi WA tetap tersimpan (tidak perlu pairing ulang)",
                        fontSize = 12.5.sp,
                        color = palette.textMuted
                    )
                }
                Switch(
                    checked = shieldEnabled,
                    onCheckedChange = onToggleShield,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.success
                    )
                )
            }
            IosRowDivider()
            IosSettingsRow(
                icon = NyxIcons.LinkPair,
                iconBg = Color(0xFF30D158),
                title = "WhatsApp Pairing",
                subtitle = if (status.loggedIn) {
                    "Terhubung: ${status.pushName.ifBlank { status.jid.substringBefore("@") }}"
                } else {
                    "Belum tertaut — ketuk untuk pairing 8 digit"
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
                    iconBg = Color(0xFF0A84FF),
                    title = "Baterai Latar Belakang",
                    subtitle = "Jaga tangkapan pesan tetap aktif saat layar mati",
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

        IosSectionHeader("PENYIMPANAN & CADANGAN")
        IosGroupedSection {
            IosSettingsRow(
                icon = NyxIcons.Download,
                iconBg = Color(0xFF0A84FF),
                title = if (busyBackup) "Memproses Cadangan..." else "Cadangkan Chat & Foto (ZIP)",
                subtitle = "Tahan hapus aplikasi/reset • ${summary.mediaCount} media • ${summary.sizeLabel}",
                onClick = {
                    if (!busyBackup) {
                        exportLauncher.launch(NyxBackupManager.suggestedFileName())
                    }
                }
            )
            IosRowDivider()
            IosSettingsRow(
                icon = NyxIcons.Refresh,
                iconBg = Color(0xFF5E5CE6),
                title = "Pulihkan Cadangan",
                subtitle = "Ambil kembali chat, foto & Sekali Lihat dari file ZIP",
                onClick = {
                    if (!busyBackup) {
                        restoreLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                    }
                }
            )
        }

        Spacer(Modifier.height(20.dp))

        IosSectionHeader("PRIVASI & KUNCI")
        IosGroupedSection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IosIconBadge(NyxIcons.Lock, Color(0xFF5E5CE6))
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kunci Biometrik / PIN",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Kunci otomatis saat NYX dibuka",
                        fontSize = 12.5.sp,
                        color = palette.textMuted
                    )
                }
                Switch(
                    checked = lockEnabled,
                    onCheckedChange = { enable ->
                        if (enable && !hasPin) {
                            settingPin = true
                        } else {
                            onToggleLock(enable, null)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = palette.success
                    )
                )
            }

            if (settingPin) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newPin,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) newPin = it },
                        label = { Text("Buat PIN 4 Digit") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.accent)
                            .bouncyClickable {
                                if (newPin.length == 4) {
                                    onToggleLock(true, newPin)
                                    settingPin = false
                                    newPin = ""
                                    Toast.makeText(context, "Kunci PIN aktif", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "PIN harus 4 angka", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text("Simpan", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        IosSectionHeader("TAMPILAN")
        IosGroupedSection {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(palette.surfaceElevated)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                NyxThemeMode.entries.forEach { mode ->
                    val selected = mode == themeMode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) palette.surface else Color.Transparent)
                            .clickable { onSelectTheme(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) palette.textPrimary else palette.textMuted,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        IosGroupedSection {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable {
                        onClearHistory()
                        summary = NyxBackupManager.getSummary(context)
                        Toast.makeText(context, "Arsip & cache dibersihkan", Toast.LENGTH_SHORT).show()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Bersihkan Semua Arsip & Cache",
                    color = palette.danger,
                    fontWeight = FontWeight.Medium,
                    fontSize = 16.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "NYX v1.0.5 • Standalone Local Shield",
            fontSize = 12.sp,
            color = palette.textMuted,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
    }
}

@Composable
private fun IosSectionHeader(title: String) {
    val palette = LocalNyxPalette.current
    Text(
        text = title,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.4.sp,
        color = palette.textMuted,
        modifier = Modifier.padding(start = 14.dp, bottom = 6.dp)
    )
}

@Composable
private fun IosGroupedSection(content: @Composable () -> Unit) {
    val palette = LocalNyxPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(palette.surface)
    ) {
        content()
    }
}

@Composable
private fun IosRowDivider() {
    val palette = LocalNyxPalette.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp),
        thickness = 0.5.dp,
        color = palette.divider
    )
}

@Composable
private fun IosIconBadge(icon: ImageVector, bg: Color) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun IosSettingsRow(
    icon: ImageVector,
    iconBg: Color,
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
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IosIconBadge(icon, iconBg)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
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
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = trailingColor
            )
        } else {
            Icon(
                imageVector = NyxIcons.ChevronRight,
                contentDescription = null,
                tint = palette.textMuted.copy(alpha = 0.65f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
