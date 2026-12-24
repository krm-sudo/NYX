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

/** Unslopped Beeper Nocturnal Instrument Dark (Graphite #141415 + Surface #19191B + Restrained Violet #9D7BFF) */
val IosDarkPalette = NyxPalette(
    isDark = true,
    background = Color(0xFF141415),
    surface = Color(0xFF19191B),
    surfaceElevated = Color(0xFF232326),
    divider = Color(0x1AEDEDED),
    textPrimary = Color(0xFFEDEDED),
    textSecondary = Color(0xFFA6A6AC),
    textMuted = Color(0xFF88888F),
    accent = Color(0xFF9D7BFF),
    accentSoft = Color(0xFF251F36),
    danger = Color(0xFFF25F64),
    dangerSoft = Color(0x22F25F64),
    success = Color(0xFF4CC38A),
    successSoft = Color(0x224CC38A),
    warning = Color(0xFFE5A93C),
    bubbleIncoming = Color(0xFF19191B),
    bubbleOutgoing = Color(0xFF251F36),
    bubbleDeletedBg = Color(0xFF19191B),
    bubbleDeletedBorder = Color(0x99F25F64)
)

/** Unslopped Beeper Nocturnal Instrument Light (Crisp #FAFAFA + Pure White #FFFFFF + Deep Violet #6D28D9) */
val IosLightPalette = NyxPalette(
    isDark = false,
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF2F2F5),
    divider = Color(0x1A171717),
    textPrimary = Color(0xFF171717),
    textSecondary = Color(0xFF525258),
    textMuted = Color(0xFF636369),
    accent = Color(0xFF6D28D9),
    accentSoft = Color(0xFFF3EEFF),
    danger = Color(0xFFC8282D),
    dangerSoft = Color(0x1AC8282D),
    success = Color(0xFF15803D),
    successSoft = Color(0x1A15803D),
    warning = Color(0xFFD97706),
    bubbleIncoming = Color(0xFFFFFFFF),
    bubbleOutgoing = Color(0xFFF3EEFF),
    bubbleDeletedBg = Color(0xFFFFFFFF),
    bubbleDeletedBorder = Color(0x88C8282D)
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
