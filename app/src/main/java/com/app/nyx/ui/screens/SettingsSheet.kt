package com.app.nyx.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.app.nyx.data.EngineStatus
import com.app.nyx.data.NyxAutoVault
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.NyxIosSwitch
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import kotlinx.coroutines.launch

/**
 * Clean Apple iOS 26 Settings tab:
 * - Authentic iOS Toggle Switch (zero Material Switch borders)
 * - Clean monochrome/iOS-blue SF Symbols (no gaudy rainbow icon boxes)
 * - Zero "Tampilan" bloat (strictly follows system Dark/Light with iOS Blue)
 * - Automatic persistent storage in /Documents/NYX/ (auto-save & auto-load on reinstall)
 */
@Composable
fun SettingsScreen(
    status: EngineStatus,
    shieldEnabled: Boolean,
    lockEnabled: Boolean,
    hasPin: Boolean,
    onToggleShield: (Boolean) -> Unit,
    onToggleLock: (Boolean, String?) -> Unit,
    onOpenPairing: () -> Unit,
    onLogoutWa: () -> Unit,
    onClearHistory: () -> Unit,
    onStorageGranted: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalNyxPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var settingPin by remember { mutableStateOf(false) }
    var newPin by remember { mutableStateOf("") }
    var hasAutoVault by remember { mutableStateOf(NyxAutoVault.hasStorageAccess(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = NyxAutoVault.hasStorageAccess(context)
                if (granted && !hasAutoVault) {
                    hasAutoVault = true
                    onStorageGranted()
                    scope.launch { NyxAutoVault.autoSyncToExternal(context) }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .navigationBarsPadding()
            .padding(top = 10.dp, bottom = 108.dp)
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
                    imageVector = NyxIcons.Phantom,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "NYX Shield",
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
                    "Terhubung • ${status.pushName.ifBlank { status.jid.substringBefore("@") }}"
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
                    subtitle = "Cegah Android mematikan NYX saat layar terkunci",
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
                    "Aktif • Chat & foto otomatis pulih saat install ulang"
                } else {
                    "Aktifkan 1x agar chat & foto tidak hilang saat uninstall"
                },
                trailingText = if (hasAutoVault) "Aktif" else "Izinkan",
                trailingColor = if (hasAutoVault) palette.success else palette.accent,
                onClick = {
                    if (hasAutoVault) {
                        scope.launch {
                            NyxAutoVault.autoSyncToExternal(context)
                            Toast.makeText(context, "Tersinkron ke /Documents/NYX", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        NyxAutoVault.openStorageAccessSettings(context)
                        onStorageGranted()
                    }
                }
            )
            IosRowDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = NyxIcons.Lock,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Kunci Biometrik / PIN",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Kunci otomatis saat NYX dibuka",
                        fontSize = 12.5.sp,
                        color = palette.textMuted
                    )
                }
                Spacer(Modifier.width(10.dp))
                NyxIosSwitch(
                    checked = lockEnabled,
                    onCheckedChange = { enable ->
                        if (enable && !hasPin) {
                            settingPin = true
                        } else {
                            onToggleLock(enable, null)
                        }
                    }
                )
            }

            if (settingPin) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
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

        IosGroupedSection {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clickable {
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

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Nyx v1.0.6",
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
                fontSize = 14.5.sp,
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
