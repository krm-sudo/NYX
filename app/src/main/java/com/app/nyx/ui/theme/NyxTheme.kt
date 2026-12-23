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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.app.nyx.data.NyxThemeMode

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
    divider = Color(0xFF38383A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFAEAEB2),
    textMuted = Color(0xFF8E8E93),
    accent = Color(0xFF0A84FF),
    accentSoft = Color(0x260A84FF),
    danger = Color(0xFFFF453A),
    dangerSoft = Color(0x24FF453A),
    success = Color(0xFF30D158),
    successSoft = Color(0x2430D158),
    warning = Color(0xFFFFD60A),
    bubbleIncoming = Color(0xFF262629),
    bubbleOutgoing = Color(0xFF0A84FF),
    bubbleDeletedBg = Color(0x24FF453A),
    bubbleDeletedBorder = Color(0x66FF453A)
)

/** Obsidian Night (Optional Deep Indigo Dark) */
val ObsidianPalette = IosDarkPalette.copy(
    background = Color(0xFF0B0D17),
    surface = Color(0xFF151929),
    surfaceElevated = Color(0xFF1F2438),
    divider = Color(0xFF2A314A),
    accent = Color(0xFF5E5CE6),
    accentSoft = Color(0x285E5CE6),
    bubbleIncoming = Color(0xFF1E2338),
    bubbleOutgoing = Color(0xFF5E5CE6)
)

/** Authentic iOS Light (#F2F2F7 grouped background + #FFFFFF cards + #007AFF iOS Blue) */
val IosLightPalette = NyxPalette(
    isDark = false,
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE5E5EA),
    divider = Color(0xFFC6C6C8),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF3C3C43).copy(alpha = 0.72f),
    textMuted = Color(0xFF8E8E93),
    accent = Color(0xFF007AFF),
    accentSoft = Color(0x1E007AFF),
    danger = Color(0xFFFF3B30),
    dangerSoft = Color(0x1AFF3B30),
    success = Color(0xFF34C759),
    successSoft = Color(0x1A34C759),
    warning = Color(0xFFFF9500),
    bubbleIncoming = Color(0xFFE9E9EB),
    bubbleOutgoing = Color(0xFF007AFF),
    bubbleDeletedBg = Color(0x18FF3B30),
    bubbleDeletedBorder = Color(0x55FF3B30)
)

val LocalNyxPalette = staticCompositionLocalOf { IosDarkPalette }

private val NyxTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.1).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp)
)

@Composable
fun NyxTheme(
    themeMode: NyxThemeMode,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val palette = when (themeMode) {
        NyxThemeMode.SYSTEM -> if (systemDark) IosDarkPalette else IosLightPalette
        NyxThemeMode.DARK -> IosDarkPalette
        NyxThemeMode.OLED -> ObsidianPalette
        NyxThemeMode.LIGHT -> IosLightPalette
    }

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
