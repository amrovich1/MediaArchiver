package com.mediaarchiver.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.R

@Immutable
data class VeloColorTokens(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val background: Color,
    val surfaceLow: Color,
    val surface: Color,
    val surfaceHigh: Color,
    val surfaceHighest: Color,
    val hairline: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val success: Color,
    val warning: Color,
    val danger: Color,
    val dangerSoft: Color,
    val onDanger: Color,
    val scrim: Color,
    val shadowColor: Color
)

/**
 * Soft Dark: warm bluish-slate dark surfaces, comfortable WCAG AA contrast, zero harsh pure black.
 */
val VeloSoftDarkTokens = VeloColorTokens(
    isDark = true,
    isAmoled = false,
    background = Color(0xFF10131A),
    surfaceLow = Color(0xFF151922),
    surface = Color(0xFF1B212C),
    surfaceHigh = Color(0xFF222937),
    surfaceHighest = Color(0xFF2B3344),
    hairline = Color(0xFF2D3648),
    textPrimary = Color(0xFFEDF1F7),
    textSecondary = Color(0xFFA7B1C4),
    textMuted = Color(0xFF727D93),
    accent = Color(0xFF2DD4BF),       // Soft Teal (Single Accent)
    accentSoft = Color(0xFF143838),
    onAccent = Color(0xFF03231F),
    success = Color(0xFF34D399),
    warning = Color(0xFFEAB354),
    danger = Color(0xFFF06A78),
    dangerSoft = Color(0xFF3E1C22),
    onDanger = Color(0xFF2D0409),
    scrim = Color(0xB307090E),
    shadowColor = Color(0x33000000)
)

/**
 * True AMOLED Dark: #000000 canvas with restrained charcoal Bento cards.
 */
val VeloAmoledTokens = VeloColorTokens(
    isDark = true,
    isAmoled = true,
    background = Color(0xFF000000),
    surfaceLow = Color(0xFF0A0C10),
    surface = Color(0xFF11151D),
    surfaceHigh = Color(0xFF181E29),
    surfaceHighest = Color(0xFF202736),
    hairline = Color(0xFF252D3D),
    textPrimary = Color(0xFFF0F4FA),
    textSecondary = Color(0xFFA4AEC2),
    textMuted = Color(0xFF6F7A90),
    accent = Color(0xFF2DD4BF),
    accentSoft = Color(0xFF113332),
    onAccent = Color(0xFF03231F),
    success = Color(0xFF34D399),
    warning = Color(0xFFEAB354),
    danger = Color(0xFFF06A78),
    dangerSoft = Color(0xFF38161C),
    onDanger = Color(0xFF2D0409),
    scrim = Color(0xCC000000),
    shadowColor = Color(0x00000000)
)

/**
 * Warm Paper Light: off-white editorial paper background (#F8F7F4) with ultra-soft elevation.
 */
val VeloWarmLightTokens = VeloColorTokens(
    isDark = false,
    isAmoled = false,
    background = Color(0xFFF8F7F4),
    surfaceLow = Color(0xFFF2F0EB),
    surface = Color(0xFFFFFFFF),
    surfaceHigh = Color(0xFFECEAE3),
    surfaceHighest = Color(0xFFE3E0D7),
    hairline = Color(0xFFDAD6CC),
    textPrimary = Color(0xFF181B20),
    textSecondary = Color(0xFF565D6A),
    textMuted = Color(0xFF828894),
    accent = Color(0xFF0D9488),       // Soft Deep Teal (WCAG AA on light)
    accentSoft = Color(0xFFD9F3EE),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF0E9F6E),
    warning = Color(0xFFB4780A),
    danger = Color(0xFFC83E4D),
    dangerSoft = Color(0xFFFCE7E9),
    onDanger = Color(0xFFFFFFFF),
    scrim = Color(0x6612151B),
    shadowColor = Color(0x12181B20)
)

val VeloArabicFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Bold)
)

val VeloEnglishFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold)
)

val VeloMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val VeloCairoFamily = VeloArabicFamily
val VeloJakartaFamily = VeloEnglishFamily

/**
 * Strict 6-level Velo Typography Scale.
 */
@Immutable
data class VeloTypeScale(
    val display: TextStyle,
    val headline: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val caption: TextStyle,
    val monoTabular: TextStyle
)

fun buildVeloTypeScale(isArabic: Boolean): VeloTypeScale {
    val primaryFamily = if (isArabic) VeloArabicFamily else VeloEnglishFamily
    val letterSp = if (isArabic) 0.sp else (-0.15).sp
    return VeloTypeScale(
        display = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 35.sp,
            letterSpacing = letterSp
        ),
        headline = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = 28.sp,
            letterSpacing = letterSp
        ),
        title = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp,
            lineHeight = 23.sp,
            letterSpacing = 0.sp
        ),
        body = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.5.sp,
            lineHeight = 22.sp,
            letterSpacing = 0.sp
        ),
        caption = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 18.sp,
            letterSpacing = 0.sp
        ),
        monoTabular = TextStyle(
            fontFamily = VeloMonoFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFeatureSettings = "tnum",
            letterSpacing = 0.sp
        )
    )
}

object VeloSpacing {
    val xxs = 4.dp
    val xs = 8.dp
    val sm = 12.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
}

object VeloRadii {
    val sm = 10.dp
    val md = 14.dp
    val lg = 20.dp
    val xl = 26.dp
    val pill = 999.dp
}

val LocalVeloColors = staticCompositionLocalOf { VeloSoftDarkTokens }
val LocalVeloType = staticCompositionLocalOf { buildVeloTypeScale(isArabic = true) }
val LocalReduceMotion = staticCompositionLocalOf { false }

object VeloDS {
    val colors: VeloColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloColors.current

    val type: VeloTypeScale
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloType.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current

    val spacing = VeloSpacing
    val radii = VeloRadii
}
