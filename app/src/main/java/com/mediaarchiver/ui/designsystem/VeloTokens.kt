package com.mediaarchiver.ui.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.R
import android.content.Context
import android.util.Base64
import java.io.File
import java.security.MessageDigest

/**
 * Exact section token from velo-design-tokens.json v4.
 *
 * PERMANENT VELO IDENTITY RULE (see VELO_DESIGN_SYSTEM.md):
 * Every interactive element (buttons, icons, tabs, menus, checkboxes, chips, cards, sheets)
 * must use shared 3D Mimo/Duolingo DS primitives with vivid colored faces, thick bottom lips
 * (`veloLipColor`), bouncy press-into-lip animations, gentle live idle motion (respecting
 * `VeloDS.reduceMotion`), and Readex Pro / IBM Plex Sans Arabic / JetBrains Mono typography.
 * Never ship flat or default Material controls.
 */
@Immutable
data class VeloSectionPalette(
    val primary: Color,
    val gradientStart: Color,
    val gradientEnd: Color,
    val onPrimary: Color,
    val softDark: Color,
    val softLight: Color,
    val textOnLight: Color,
    val textOnDark: Color
) {
    fun soft(isDark: Boolean): Color = if (isDark) softDark else softLight
    fun labelColor(isDark: Boolean): Color = if (isDark) textOnDark else textOnLight
    fun lipColor(): Color = lerp(primary, Color.Black, 0.28f)
    fun gradient(): Brush = Brush.linearGradient(listOf(gradientStart, gradientEnd))
}

fun veloLipColor(base: Color, isDark: Boolean = false): Color =
    lerp(base, Color.Black, if (isDark) 0.42f else 0.26f)

@Immutable
data class VeloSectionTokens(
    val homeCapture: VeloSectionPalette,
    val downloads: VeloSectionPalette,
    val library: VeloSectionPalette,
    val tools: VeloSectionPalette,
    val accounts: VeloSectionPalette,
    val browser: VeloSectionPalette,
    val settings: VeloSectionPalette,
    val premium: VeloSectionPalette,
    val premiumGradientMid: Color,
    val premiumShineHighlight: Color
) {
    fun premiumBrush(): Brush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF8A5A00), Color(0xFFB97E10), Color(0xFFE3A81C),
            Color(0xFFF6C453), Color(0xFFD99A16)
        )
    )
}

@Immutable
data class VeloGoogleColors(
    val blue: Color = Color(0xFF4285F4),
    val red: Color = Color(0xFFEA4335),
    val yellow: Color = Color(0xFFFBBC05),
    val green: Color = Color(0xFF34A853)
)

@Immutable
data class VeloStateColors(
    val success: Color = Color(0xFF16A34A),
    val error: Color = Color(0xFFDC2626),
    val warning: Color = Color(0xFFD97706),
    val info: Color = Color(0xFF0284C7)
)

val VeloSections = VeloSectionTokens(
    homeCapture = VeloSectionPalette(
        primary = Color(0xFF00B8A9),
        gradientStart = Color(0xFF009E8F),
        gradientEnd = Color(0xFF00C9B7),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF0E3835),
        softLight = Color(0xFFD9F5F2),
        textOnLight = Color(0xFF007A6F),
        textOnDark = Color(0xFF3BE0D1)
    ),
    downloads = VeloSectionPalette(
        primary = Color(0xFF2F7CF6),
        gradientStart = Color(0xFF2563EB),
        gradientEnd = Color(0xFF38BDF8),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF142A4C),
        softLight = Color(0xFFE3EEFF),
        textOnLight = Color(0xFF1B56BC),
        textOnDark = Color(0xFF7CB2FF)
    ),
    library = VeloSectionPalette(
        primary = Color(0xFF7C5CFF),
        gradientStart = Color(0xFF7C3AED),
        gradientEnd = Color(0xFFC026D3),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF261D4C),
        softLight = Color(0xFFEEE9FF),
        textOnLight = Color(0xFF5738DF),
        textOnDark = Color(0xFFB39DFF)
    ),
    tools = VeloSectionPalette(
        primary = Color(0xFFF97316),
        gradientStart = Color(0xFFEA580C),
        gradientEnd = Color(0xFFF59E0B),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF3E2210),
        softLight = Color(0xFFFFEFE3),
        textOnLight = Color(0xFFC2410C),
        textOnDark = Color(0xFFFDAD6D)
    ),
    accounts = VeloSectionPalette(
        primary = Color(0xFF16A34A),
        gradientStart = Color(0xFF15803D),
        gradientEnd = Color(0xFF22C55E),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF103520),
        softLight = Color(0xFFE1F7E9),
        textOnLight = Color(0xFF157337),
        textOnDark = Color(0xFF4ADE80)
    ),
    browser = VeloSectionPalette(
        primary = Color(0xFF0EA5C6),
        gradientStart = Color(0xFF0284C7),
        gradientEnd = Color(0xFF22D3EE),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF10303E),
        softLight = Color(0xFFDEF3FA),
        textOnLight = Color(0xFF0369A1),
        textOnDark = Color(0xFF5CCBF0)
    ),
    settings = VeloSectionPalette(
        primary = Color(0xFF64748B),
        gradientStart = Color(0xFF334155),
        gradientEnd = Color(0xFF64748B),
        onPrimary = Color(0xFFFFFFFF),
        softDark = Color(0xFF232C3B),
        softLight = Color(0xFFEAEEF3),
        textOnLight = Color(0xFF475569),
        textOnDark = Color(0xFFB4C0D0)
    ),
    premium = VeloSectionPalette(
        primary = Color(0xFFD99A16),
        gradientStart = Color(0xFF8A5A00),
        gradientEnd = Color(0xFFD99A16),
        onPrimary = Color(0xFF451A03),
        softDark = Color(0xFF3A2D0B),
        softLight = Color(0xFFFDF3D1),
        textOnLight = Color(0xFF9A6F05),
        textOnDark = Color(0xFFF6D365)
    ),
    premiumGradientMid = Color(0xFFE3A81C),
    premiumShineHighlight = Color(0xFFFFF0A8)
)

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
    val info: Color,
    val premium: Color,
    val premiumSoft: Color,
    val onPremium: Color,
    val scrim: Color,
    val shadowColor: Color
)

/**
 * Soft Dark: warm slate dark surfaces with comfortable WCAG AA contrast.
 */
val VeloSoftDarkTokens = VeloColorTokens(
    isDark = true,
    isAmoled = false,
    background = Color(0xFF0B1120),
    surfaceLow = Color(0xFF101A2E),
    surface = Color(0xFF16213A),
    surfaceHigh = Color(0xFF1C2A47),
    surfaceHighest = Color(0xFF26334D),
    hairline = Color(0xFF26334D),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFFA8B6C8),
    textMuted = Color(0xFF7C8DA6),
    accent = Color(0xFF00B8A9),
    accentSoft = Color(0xFF0E3835),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFF3E1C22),
    onDanger = Color(0xFFFFFFFF),
    info = Color(0xFF0284C7),
    premium = Color(0xFFD99A16),
    premiumSoft = Color(0xFF3A2D0B),
    onPremium = Color(0xFF451A03),
    scrim = Color(0xB307090E),
    shadowColor = Color(0x33000000)
)

/**
 * True AMOLED Dark: pure #000000 canvas with restrained charcoal surfaces.
 */
val VeloAmoledTokens = VeloColorTokens(
    isDark = true,
    isAmoled = true,
    background = Color(0xFF000000),
    surfaceLow = Color(0xFF0A0C10),
    surface = Color(0xFF12161E),
    surfaceHigh = Color(0xFF1A202C),
    surfaceHighest = Color(0xFF222938),
    hairline = Color(0xFF273042),
    textPrimary = Color(0xFFF0F4FA),
    textSecondary = Color(0xFFA4AEC2),
    textMuted = Color(0xFF727D93),
    accent = Color(0xFF00B8A9),
    accentSoft = Color(0xFF0B312E),
    onAccent = Color(0xFFFFFFFF),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFF38161C),
    onDanger = Color(0xFFFFFFFF),
    info = Color(0xFF0284C7),
    premium = Color(0xFFD99A16),
    premiumSoft = Color(0xFF332609),
    onPremium = Color(0xFF451A03),
    scrim = Color(0xCC000000),
    shadowColor = Color(0x00000000)
)

/**
 * Clean Light: crisp airy off-white canvas matching the identity pack reference screens.
 */
val VeloWarmLightTokens = VeloColorTokens(
    isDark = false,
    isAmoled = false,
    background = Color(0xFFFAF6EE), // warm paper off-white
    surfaceLow = Color(0xFFF6F1E7),
    surface = Color(0xFFFFFCF5), // soft warm white, easy on eyes
    surfaceHigh = Color(0xFFF3EDE0),
    surfaceHighest = Color(0xFFEBE2D2),
    hairline = Color(0xFFE9E0CE),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF64748B),
    textMuted = Color(0xFF94A3B8),
    accent = Color(0xFF00B8A9),
    accentSoft = Color(0xFFD9F5F2),
    onAccent = Color(0xFFFFFCF5),
    success = Color(0xFF16A34A),
    warning = Color(0xFFD97706),
    danger = Color(0xFFDC2626),
    dangerSoft = Color(0xFFFEE8E8),
    onDanger = Color(0xFFFFFFFF),
    info = Color(0xFF0284C7),
    premium = Color(0xFFD99A16),
    premiumSoft = Color(0xFFFDF3D1),
    onPremium = Color(0xFF451A03),
    scrim = Color(0x6612151B),
    shadowColor = Color(0x1414181F)
)

val VeloArabicFamily = FontFamily(
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic, FontWeight.Bold)
)

// Identity pack fonts: Readex Pro (variable font wght 400-700, from google/fonts
// ofl/readexpro, OFL license in assets/licenses/readex_pro_ofl.txt) for headings
// and English; IBM Plex Sans Arabic (bundled) for Arabic body. The font file is
// committed in the repo as res/raw/readex_pro_b64.txt and decoded once at app
// start (VeloApplication) - no network/download involved.
object ReadexFontLoader {
    private const val EXPECTED_SHA256 =
        "268bba7e1e8f3b14d798b3fb0e40ebaa3fc39308c9ac0020e2faf6df181cc30e"
    @Volatile private var fontFile: File? = null
    @Volatile private var cachedFamily: FontFamily? = null
    var isLoaded by mutableStateOf(false)
        private set

    fun init(context: Context) {
        runCatching {
            val dest = File(context.filesDir, "readex_pro.ttf")
            if (!dest.exists() || sha256(dest.readBytes()) != EXPECTED_SHA256) {
                val encoded = context.resources.openRawResource(R.raw.readex_pro_b64)
                    .bufferedReader().use { it.readText() }
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                check(sha256(bytes) == EXPECTED_SHA256) { "Readex Pro font hash mismatch" }
                dest.writeBytes(bytes)
            }
            fontFile = dest
            cachedFamily = null
            isLoaded = true
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    @OptIn(ExperimentalTextApi::class)
    fun family(): FontFamily {
        cachedFamily?.let { return it }
        val file = fontFile ?: return VeloArabicFamily
        val family = FontFamily(
            Font(file = file, weight = FontWeight.Normal, variationSettings = FontVariation.Settings(FontVariation.weight(400))),
            Font(file = file, weight = FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
            Font(file = file, weight = FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
            Font(file = file, weight = FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700)))
        )
        cachedFamily = family
        return family
    }
}

val VeloReadexFamily: FontFamily get() = ReadexFontLoader.family()
val VeloEnglishFamily: FontFamily get() = VeloReadexFamily

val VeloMonoFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

val VeloCairoFamily = VeloArabicFamily
val VeloJakartaFamily: FontFamily get() = VeloEnglishFamily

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
    val headingFamily = VeloReadexFamily
    val letterSp = if (isArabic) 0.sp else (-0.15).sp
    return VeloTypeScale(
        display = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 23.sp,
            lineHeight = if (isArabic) 38.sp else 32.sp,
            letterSpacing = letterSp
        ),
        headline = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            lineHeight = if (isArabic) 34.sp else 28.sp,
            letterSpacing = letterSp
        ),
        title = TextStyle(
            fontFamily = headingFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.5.sp,
            lineHeight = if (isArabic) 27.sp else 22.sp,
            letterSpacing = 0.sp
        ),
        body = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.5.sp,
            lineHeight = if (isArabic) 26.sp else 21.sp,
            letterSpacing = 0.sp
        ),
        caption = TextStyle(
            fontFamily = primaryFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            lineHeight = if (isArabic) 22.sp else 17.sp,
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

/**
 * Identity pack v4 radii: card = 20dp, button = 16dp, min touch target = 48dp, icon = 24dp.
 */
object VeloRadii {
    val sm = 12.dp
    val md = 16.dp
    val lg = 20.dp
    val xl = 26.dp
    val pill = 999.dp
}

object VeloSizes {
    val touchTargetMin = 48.dp
    val iconStandard = 24.dp
    val screenPadding = 16.dp
}

val LocalVeloColors = staticCompositionLocalOf { VeloSoftDarkTokens }
val LocalVeloType = staticCompositionLocalOf { buildVeloTypeScale(isArabic = true) }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalVeloMotionLevel = staticCompositionLocalOf { "full" }
val LocalVeloHapticsEnabled = staticCompositionLocalOf { true }
val LocalVeloLogoIsGold = staticCompositionLocalOf { false }

object VeloDS {
    val colors: VeloColorTokens
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloColors.current

    val sections: VeloSectionTokens = VeloSections
    val google: VeloGoogleColors = VeloGoogleColors()
    val states: VeloStateColors = VeloStateColors()

    val type: VeloTypeScale
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloType.current

    val reduceMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReduceMotion.current

    val motionLevel: String
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloMotionLevel.current

    val hapticsEnabled: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloHapticsEnabled.current

    val logoIsGold: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalVeloLogoIsGold.current

    val spacing = VeloSpacing
    val radii = VeloRadii
    val sizes = VeloSizes
}
