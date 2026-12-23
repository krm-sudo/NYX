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

val ObsidianPalette = NyxPalette(
    isDark = true,
    background = Color(0xFF0B0D17),
    surface = Color(0xFF141827),
    surfaceElevated = Color(0xFF1D2236),
    divider = Color(0xFF252B42),
    textPrimary = Color(0xFFF5F7FF),
    textSecondary = Color(0xFFA6AEC8),
    textMuted = Color(0xFF6F7896),
    accent = Color(0xFF5E5CE6),
    accentSoft = Color(0x285E5CE6),
    danger = Color(0xFFFF453A),
    dangerSoft = Color(0x24FF453A),
    success = Color(0xFF30D158),
    successSoft = Color(0x2430D158),
    warning = Color(0xFFFFD60A),
    bubbleIncoming = Color(0xFF1C2135),
    bubbleOutgoing = Color(0xFF5E5CE6),
    bubbleDeletedBg = Color(0x24FF453A),
    bubbleDeletedBorder = Color(0x66FF453A)
)

val PureOledPalette = ObsidianPalette.copy(
    background = Color(0xFF000000),
    surface = Color(0xFF10121B),
    surfaceElevated = Color(0xFF181C2B),
    divider = Color(0xFF1F2435)
)

val LightPalette = NyxPalette(
    isDark = false,
    background = Color(0xFFF2F2F7),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFE9EAF2),
    divider = Color(0xFFDCDDE8),
    textPrimary = Color(0xFF0B0D17),
    textSecondary = Color(0xFF5A6075),
    textMuted = Color(0xFF8A90A6),
    accent = Color(0xFF5856D6),
    accentSoft = Color(0x1E5856D6),
    danger = Color(0xFFFF3B30),
    dangerSoft = Color(0x1AFF3B30),
    success = Color(0xFF28CD41),
    successSoft = Color(0x1A28CD41),
    warning = Color(0xFFFF9F0A),
    bubbleIncoming = Color(0xFFE5E6EE),
    bubbleOutgoing = Color(0xFF5856D6),
    bubbleDeletedBg = Color(0x18FF3B30),
    bubbleDeletedBorder = Color(0x55FF3B30)
)

val LocalNyxPalette = staticCompositionLocalOf { ObsidianPalette }

private val NyxTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 18.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 21.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 19.sp),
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
        NyxThemeMode.SYSTEM -> if (systemDark) ObsidianPalette else LightPalette
        NyxThemeMode.DARK -> ObsidianPalette
        NyxThemeMode.OLED -> PureOledPalette
        NyxThemeMode.LIGHT -> LightPalette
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
