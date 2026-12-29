package com.genesis.papibeats.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Papibeats v2-core Urban-Playful Visual System.
 * Six core hex tokens:
 * - Deep Night Blue: #0D1520
 * - Vibrant Magenta: #FF2E93
 * - Electric Violet: #8B5CF6
 * - Neon Cyan:       #00E5FF
 * - Solar Yellow:    #FFD600
 * - Crisp White:     #FFFFFF
 */
object PapibeatsColors {
    val DeepNightBlue = Color(0xFF0D1520)
    val DeepNightGlow = Color(0xFF132033)
    val TranslucentSurface = Color(0x8C142033)
    val SheetSurface = Color(0xFF101A29)

    val VibrantMagenta = Color(0xFFFF2E93)
    val ElectricViolet = Color(0xFF8B5CF6)
    val NeonCyan = Color(0xFF00E5FF)
    val SolarYellow = Color(0xFFFFD600)
    val CrispWhite = Color(0xFFFFFFFF)
    val MutedWhite = Color(0xB8FFFFFF)
    val SubtleWhite = Color(0x75FFFFFF)

    val BackgroundGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF101C2C),
            DeepNightBlue,
            Color(0xFF0A111A)
        )
    )

    val PrimaryActionGradient = Brush.linearGradient(
        colors = listOf(VibrantMagenta, ElectricViolet, NeonCyan)
    )

    val SphereRimGradient = Brush.sweepGradient(
        colors = listOf(NeonCyan, VibrantMagenta, ElectricViolet, SolarYellow, NeonCyan)
    )

    val WarmAccentGradient = Brush.linearGradient(
        colors = listOf(SolarYellow, VibrantMagenta)
    )

    val CoolAccentGradient = Brush.linearGradient(
        colors = listOf(NeonCyan, ElectricViolet)
    )
}

private val PapibeatsDarkScheme = darkColorScheme(
    primary = PapibeatsColors.VibrantMagenta,
    onPrimary = PapibeatsColors.CrispWhite,
    secondary = PapibeatsColors.ElectricViolet,
    onSecondary = PapibeatsColors.CrispWhite,
    tertiary = PapibeatsColors.NeonCyan,
    onTertiary = PapibeatsColors.DeepNightBlue,
    background = PapibeatsColors.DeepNightBlue,
    onBackground = PapibeatsColors.CrispWhite,
    surface = PapibeatsColors.SheetSurface,
    onSurface = PapibeatsColors.CrispWhite,
    surfaceVariant = PapibeatsColors.DeepNightGlow,
    onSurfaceVariant = PapibeatsColors.MutedWhite
)

private val PapibeatsTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
        color = PapibeatsColors.CrispWhite
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 19.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.1).sp,
        color = PapibeatsColors.CrispWhite
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        color = PapibeatsColors.CrispWhite
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = PapibeatsColors.CrispWhite
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp,
        color = PapibeatsColors.CrispWhite
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.4.sp,
        color = PapibeatsColors.MutedWhite
    )
)

@Composable
fun PapibeatsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PapibeatsDarkScheme,
        typography = PapibeatsTypography,
        content = content
    )
}
