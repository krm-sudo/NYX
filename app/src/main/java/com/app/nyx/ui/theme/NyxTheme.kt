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
 * Primary UI sans-serif family for Nyx Beeper Nocturnal Instrument.
 */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
    Font(R.font.inter_extrabold, FontWeight.ExtraBold)
)

/**
 * Bundled Monospace telemetry font family for timestamps, 1x/deleted counters,
 * phone numbers, pairing codes, and step numbers.
 */
val NyxMonoFontFamily = FontFamily(
    Font(R.font.nyx_mono_regular, FontWeight.Normal),
    Font(R.font.nyx_mono_regular, FontWeight.Medium),
    Font(R.font.nyx_mono_bold, FontWeight.SemiBold),
    Font(R.font.nyx_mono_bold, FontWeight.Bold)
)

@Immutable
data class NyxPalette(
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val surfaceElevated: Color,
    val divider: Color,
    val hairlineStrong: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val accentBorder: Color,
    val ctaBg: Color,
    val ctaText: Color,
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

/** Unslopped Beeper Nocturnal Instrument Dark */
val IosDarkPalette = NyxPalette(
    isDark = true,
    background = Color(0xFF141415),
    surface = Color(0xFF19191B),
    surfaceElevated = Color(0xFF232326),
    divider = Color(0x14EDEDED),
    hairlineStrong = Color(0x24EDEDED),
    textPrimary = Color(0xFFEDEDED),
    textSecondary = Color(0xFFA1A1A6),
    textMuted = Color(0xFF85858B),
    accent = Color(0xFF9D7BFF),
    accentSoft = Color(0xFF251F36),
    accentBorder = Color(0x479D7BFF),
    ctaBg = Color(0xFFEDEDED),
    ctaText = Color(0xFF0F0F10),
    danger = Color(0xFFE5484D),
    dangerSoft = Color(0x22E5484D),
    success = Color(0xFF4CC38A),
    successSoft = Color(0x224CC38A),
    warning = Color(0xFFE5A93C),
    bubbleIncoming = Color(0xFF19191B),
    bubbleOutgoing = Color(0xFF251F36),
    bubbleDeletedBg = Color(0xFF19191B),
    bubbleDeletedBorder = Color(0xFFE5484D)
)

/** Unslopped Beeper Nocturnal Instrument Light */
val IosLightPalette = NyxPalette(
    isDark = false,
    background = Color(0xFFFAFAFA),
    surface = Color(0xFFFFFFFF),
    surfaceElevated = Color(0xFFF2F2F5),
    divider = Color(0x14171717),
    hairlineStrong = Color(0x24171717),
    textPrimary = Color(0xFF171717),
    textSecondary = Color(0xFF525258),
    textMuted = Color(0xFF737378),
    accent = Color(0xFF6D28D9),
    accentSoft = Color(0xFFF3EEFF),
    accentBorder = Color(0x386D28D9),
    ctaBg = Color(0xFF171717),
    ctaText = Color(0xFFFAFAFA),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0x1ADC2626),
    success = Color(0xFF16A34A),
    successSoft = Color(0x1A16A34A),
    warning = Color(0xFFD97706),
    bubbleIncoming = Color(0xFFFFFFFF),
    bubbleOutgoing = Color(0xFFF3EEFF),
    bubbleDeletedBg = Color(0xFFFFFFFF),
    bubbleDeletedBorder = Color(0xFFDC2626)
)

val LocalNyxPalette = staticCompositionLocalOf { IosDarkPalette }

private val NyxTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = (-0.05).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = NyxMonoFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.5.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = NyxMonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = NyxMonoFontFamily,
        fontWeight = FontWeight.Normal,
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
