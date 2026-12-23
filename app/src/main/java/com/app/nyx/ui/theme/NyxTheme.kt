package com.app.nyx.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.app.nyx.R
import com.app.nyx.data.NyxThemeMode

/**
 * Bundled Inter font family (ported 1:1 from FRAMR v1.0.3) so typography stays crisp,
 * proportional, and Apple SF Pro-like across every Android device & system font.
 */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold)
)

@Immutable
data class NyxPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val divider: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val success: Color,
    val successSoft: Color,
    val warning: Color,
    val bubbleIncoming: Color,
    val bubbleOutgoing: Color,
    val bubbleDeletedBg: Color,
    val bubbleDeletedBorder: Color
)

/** Authentic iOS Dark (Pure OLED Black + iOS System Blue #0A84FF + #1C1C1E grouped cards) */
val IosDarkPalette = NyxPalette(
    isDark = true,
    background = Color(0xFF000000),
    surface = Color(0xFF1C1C1E),
    surfaceElevated = Color(0xFF2C2C2E),
    divider = Color(0xFF2C2C2E),
    textPrimary = Color(0xFFF5F5F7),
    textSecondary = Color(0xFFAEAEB2),
    textMuted = Color(0xFF8E8E93),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0x220A84FF),
    danger = Color(0xFFFF453A),
    dangerSoft = Color(0x20FF453A),
    success = Color(0xFF30D158),
    successSoft = Color(0x2030D158),
    warning = Color(0xFFFFD60A),
    bubbleIncoming = Color(0xFF1C1C1E),
    bubbleOutgoing = Color(0xFF0A84FF),
    bubbleDeletedBg = Color(0x20FF453A),
    bubbleDeletedBorder = Color(0x52FF453A)
)

/** Authentic iOS Light (Clean #FFFFFF / #F2F2F7 + iOS System Blue #007AFF) */
val IosLightPalette = NyxPalette(
    isDark = false,
    background = Color(0xFFF6F6F8),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFECEEF2),
    divider = Color(0xFFE2E2E7),
    textPrimary = Color(0xFF111113),
    textSecondary = Color(0xFF48484A),
    textMuted = Color(0xFF8E8E93),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0x1A007AFF),
    danger = Color(0xFFFF3B30),
    dangerSoft = Color(0x16FF3B30),
    success = Color(0xFF34C759),
    successSoft = Color(0x1634C759),
    warning = Color(0xFFFF9500),
    bubbleIncoming = Color(0xFFFFFFFF),
    bubbleOutgoing = Color(0xFF007AFF),
    bubbleDeletedBg = Color(0x16FF3B30),
    bubbleDeletedBorder = Color(0x48FF3B30)
)

val LocalNyxPalette = staticCompositionLocalOf { IosDarkPalette }

private val NyxTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.9).sp
    ),
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.1).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        letterSpacing = (-0.05).sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.1).sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 12.sp
    )
)

@Composable
fun NyxTheme(
    themeMode: NyxThemeMode = NyxThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    // Strictly iOS Light & iOS Dark (no extra Android theme bloat)
    val isDark = when (themeMode) {
        NyxThemeMode.LIGHT -> false
        NyxThemeMode.DARK, NyxThemeMode.OLED -> true
        NyxThemeMode.SYSTEM -> systemDark
    }
    val palette = if (isDark) IosDarkPalette else IosLightPalette

    val colorScheme = if (palette.isDark) {
        darkColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            error = palette.danger
        )
    } else {
        lightColorScheme(
            primary = palette.accent,
            onPrimary = Color.White,
            background = palette.background,
            onBackground = palette.textPrimary,
            surface = palette.surface,
            onSurface = palette.textPrimary,
            error = palette.danger
        )
    }

    CompositionLocalProvider(LocalNyxPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = NyxTypography,
            content = content
        )
    }
}
