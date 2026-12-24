package com.app.nyx.security

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.nyx.BuildConfig
import com.app.nyx.ui.components.NyxIcons
import com.app.nyx.ui.components.bouncyClickable
import com.app.nyx.ui.theme.LocalNyxPalette
import com.app.nyx.ui.theme.NyxMonoFontFamily
import java.security.MessageDigest

/**
 * Runtime APK Integrity & Anti-Repack Guard for Nyx (Mfkm_):
 * - Enforces exact package identity (`com.app.nyx`) to block APK cloner/rename tools.
 * - Verifies signing certificate SHA-256 against the fingerprint baked at CI build time.
 * - Exposes official developer links (WhatsApp Channel & Instagram @mmfkm_).
 */
object NyxIntegrityGuard {
    const val OFFICIAL_DEV = "Mfkm_"
    const val OFFICIAL_PKG = "com.app.nyx"
    const val OFFICIAL_WA_CHANNEL = "https://whatsapp.com/channel/0029VbDMNiJ6hENxdxjzAm02"
    const val OFFICIAL_IG_URL = "https://www.instagram.com/mmfkm_?evlk=andjMzFjM2Z4N2d0"

    @Suppress("DEPRECATION")
    fun getSigningSha256(context: Context): String {
        return runCatching {
            val pm = context.packageManager
            val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                val signingInfo = info.signingInfo
                val sigs = if (signingInfo != null) {
                    if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
                    else signingInfo.signingCertificateHistory
                } else null
                sigs?.firstOrNull()?.toByteArray()
            } else {
                val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
                info.signatures?.firstOrNull()?.toByteArray()
            }
            if (certBytes == null) return@runCatching ""
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString("") { "%02X".format(it) }
        }.getOrDefault("")
    }

    fun shortFingerprint(context: Context): String {
        val hex = getSigningSha256(context)
        return if (hex.length >= 12) "${hex.take(6)}…${hex.takeLast(6)}" else "LOCAL"
    }

    fun isAuthentic(context: Context): Boolean {
        if (context.packageName != OFFICIAL_PKG) return false
        val expected = BuildConfig.EXPECTED_SIG_SHA256
            .replace(":", "")
            .replace(" ", "")
            .uppercase()
        if (expected.isBlank()) return true
        val actual = getSigningSha256(context)
        if (actual.isBlank()) return false
        return actual.equals(expected, ignoreCase = true)
    }

    fun openExternalUrl(context: Context, url: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}

@Composable
fun NyxTamperedOverlay() {
    val c = LocalNyxPalette.current
    val context = LocalContext.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(c.surface)
                .border(1.dp, c.hairlineStrong, RoundedCornerShape(20.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(c.danger.copy(alpha = 0.14f))
                    .border(1.dp, c.danger.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = NyxIcons.ShieldCheck,
                    contentDescription = null,
                    tint = c.danger,
                    modifier = Modifier.size(26.dp)
                )
            }

            Spacer(Modifier.height(16.dp))

            Text(
                text = "APK Tidak Resmi Terdeteksi",
                color = c.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text = "Tanda tangan aplikasi Nyx ini telah dimodifikasi atau di-repack. Unduh versi asli hanya dari saluran resmi Mfkm_.",
                color = c.textSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(20.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.ctaBg)
                    .bouncyClickable(scaleDown = 0.97f) {
                        NyxIntegrityGuard.openExternalUrl(context, NyxIntegrityGuard.OFFICIAL_WA_CHANNEL)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Buka Saluran WhatsApp Resmi",
                    color = c.ctaText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.surfaceElevated)
                    .border(1.dp, c.divider, RoundedCornerShape(12.dp))
                    .bouncyClickable(scaleDown = 0.97f) {
                        NyxIntegrityGuard.openExternalUrl(context, NyxIntegrityGuard.OFFICIAL_IG_URL)
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Instagram Developer (@mmfkm_)",
                    color = c.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Nyx · Official by ${NyxIntegrityGuard.OFFICIAL_DEV}",
                color = c.textMuted,
                fontFamily = NyxMonoFontFamily,
                fontSize = 11.5.sp
            )
        }
    }
}
