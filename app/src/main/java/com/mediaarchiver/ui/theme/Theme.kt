package com.mediaarchiver.ui.theme

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mediaarchiver.R
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import java.util.Locale

// ---------- Calm Neon Deep Dark Palette ----------
val CalmNeonMint = Color(0xFF4EE6C1)
val CalmNeonViolet = Color(0xFF9D8CFF)
val CalmNeonAmber = Color(0xFFF5C469)
val CalmNeonCoral = Color(0xFFFF7A88)
val CalmDeepNavy = Color(0xFF080B12)

private val CalmDarkColors = darkColorScheme(
    primary = CalmNeonMint,
    onPrimary = Color(0xFF00241C),
    primaryContainer = Color(0xFF0E3B33),
    onPrimaryContainer = Color(0xFFA7F7E3),
    secondary = CalmNeonViolet,
    onSecondary = Color(0xFF190E47),
    secondaryContainer = Color(0xFF28214F),
    onSecondaryContainer = Color(0xFFE3DDFF),
    tertiary = CalmNeonAmber,
    onTertiary = Color(0xFF332300),
    tertiaryContainer = Color(0xFF42300B),
    onTertiaryContainer = Color(0xFFFFE4AE),
    background = CalmDeepNavy,
    onBackground = Color(0xFFE8ECF5),
    surface = Color(0xFF0E131E),
    onSurface = Color(0xFFE8ECF5),
    surfaceVariant = Color(0xFF1D2538),
    onSurfaceVariant = Color(0xFF9BA6C1),
    outline = Color(0xFF6B748C),
    outlineVariant = Color(0xFF263046),
    error = CalmNeonCoral,
    onError = Color(0xFF3C000A),
    errorContainer = Color(0xFF4E141D),
    onErrorContainer = Color(0xFFFFD9DD),
    surfaceContainerLowest = Color(0xFF06080E),
    surfaceContainerLow = Color(0xFF0F1420),
    surfaceContainer = Color(0xFF141B2B),
    surfaceContainerHigh = Color(0xFF1B2438),
    surfaceContainerHighest = Color(0xFF222D45)
)

// ---------- Clean Light Palette ----------
private val CleanLightColors = lightColorScheme(
    primary = Color(0xFF0A8F74),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFCFF7EC),
    onPrimaryContainer = Color(0xFF002119),
    secondary = Color(0xFF5D46DF),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E0FF),
    onSecondaryContainer = Color(0xFF180E4D),
    tertiary = Color(0xFFA86C00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFE5B8),
    onTertiaryContainer = Color(0xFF2E1C00),
    background = Color(0xFFF6F8FC),
    onBackground = Color(0xFF121622),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF121622),
    surfaceVariant = Color(0xFFE4E8F2),
    onSurfaceVariant = Color(0xFF4B5368),
    outline = Color(0xFF798299),
    outlineVariant = Color(0xFFCFD6E6),
    error = Color(0xFFC93B4B),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD9),
    onErrorContainer = Color(0xFF410008),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF0F3FA),
    surfaceContainer = Color(0xFFE9EDF7),
    surfaceContainerHigh = Color(0xFFE2E7F3),
    surfaceContainerHighest = Color(0xFFDAE0EF)
)

private val VeloShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

val CairoFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.Medium),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold)
)

val JakartaFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

val VeloNumericStyle = TextStyle(
    fontFamily = JakartaFontFamily,
    fontFeatureSettings = "tnum",
    letterSpacing = 0.sp
)

private fun TextStyle.cairo(weight: FontWeight? = null): TextStyle =
    copy(fontFamily = CairoFontFamily, letterSpacing = 0.sp, fontWeight = weight ?: fontWeight)

private fun buildVeloTypography(): Typography {
    val d = Typography()
    return Typography(
        displayLarge = d.displayLarge.cairo(FontWeight.Bold),
        displayMedium = d.displayMedium.cairo(FontWeight.Bold),
        displaySmall = d.displaySmall.cairo(FontWeight.Bold),
        headlineLarge = d.headlineLarge.cairo(FontWeight.Bold),
        headlineMedium = d.headlineMedium.cairo(FontWeight.Bold),
        headlineSmall = d.headlineSmall.cairo(FontWeight.Bold),
        titleLarge = d.titleLarge.cairo(FontWeight.Bold),
        titleMedium = d.titleMedium.cairo(FontWeight.SemiBold),
        titleSmall = d.titleSmall.cairo(FontWeight.Medium),
        bodyLarge = d.bodyLarge.cairo(),
        bodyMedium = d.bodyMedium.cairo(),
        bodySmall = d.bodySmall.cairo(),
        labelLarge = d.labelLarge.cairo(FontWeight.SemiBold),
        labelMedium = d.labelMedium.cairo(FontWeight.Medium),
        labelSmall = d.labelSmall.cairo(FontWeight.Medium)
    )
}

val LocalLocalizedContext = staticCompositionLocalOf<Context> {
    error("LocalLocalizedContext not provided")
}

@Composable
@ReadOnlyComposable
fun str(@StringRes id: Int): String {
    return LocalLocalizedContext.current.getString(id)
}

@Composable
@ReadOnlyComposable
fun str(@StringRes id: Int, vararg args: Any): String {
    return LocalLocalizedContext.current.getString(id, *args)
}

fun resolveLocale(language: AppLanguage): Locale {
    return when (language) {
        AppLanguage.ARABIC -> Locale("ar")
        AppLanguage.ENGLISH -> Locale("en")
        AppLanguage.SYSTEM -> Locale.getDefault()
    }
}

@Composable
fun VeloTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    themeMode: ThemeMode = ThemeMode.CALM_DARK,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        ThemeMode.CALM_DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemDark
    }

    val baseContext = LocalContext.current
    val targetLocale = remember(language) { resolveLocale(language) }
    val localizedContext = remember(baseContext, targetLocale) {
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(targetLocale)
        baseContext.createConfigurationContext(config)
    }

    val layoutDirection = if (targetLocale.language == "ar") {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    val typography = remember { buildVeloTypography() }

    CompositionLocalProvider(
        LocalLocalizedContext provides localizedContext,
        LocalLayoutDirection provides layoutDirection
    ) {
        MaterialTheme(
            colorScheme = if (useDark) CalmDarkColors else CleanLightColors,
            typography = typography,
            shapes = VeloShapes,
            content = content
        )
    }
}
