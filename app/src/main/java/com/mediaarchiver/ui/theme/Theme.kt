package com.mediaarchiver.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.ui.designsystem.LocalReduceMotion
import com.mediaarchiver.ui.designsystem.LocalVeloColors
import com.mediaarchiver.ui.designsystem.LocalVeloHapticsEnabled
import com.mediaarchiver.ui.designsystem.LocalVeloLogoIsGold
import com.mediaarchiver.ui.designsystem.LocalVeloMotionLevel
import com.mediaarchiver.ui.designsystem.LocalVeloType
import com.mediaarchiver.ui.designsystem.VeloAmoledTokens
import com.mediaarchiver.ui.designsystem.VeloArabicFamily
import com.mediaarchiver.ui.designsystem.VeloColorTokens
import com.mediaarchiver.ui.designsystem.VeloEnglishFamily
import com.mediaarchiver.ui.designsystem.VeloMonoFamily
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSoftDarkTokens
import com.mediaarchiver.ui.designsystem.VeloTypeScale
import com.mediaarchiver.ui.designsystem.VeloWarmLightTokens
import com.mediaarchiver.ui.designsystem.buildVeloTypeScale
import com.mediaarchiver.ui.designsystem.rememberSystemReduceMotion
import java.util.Calendar
import java.util.Locale

private val VeloShapes = Shapes(
    small = RoundedCornerShape(VeloRadii.sm),
    medium = RoundedCornerShape(VeloRadii.md),
    large = RoundedCornerShape(VeloRadii.lg),
    extraLarge = RoundedCornerShape(VeloRadii.xl)
)

val CairoFontFamily = VeloArabicFamily
val JakartaFontFamily = VeloEnglishFamily

val VeloNumericStyle = TextStyle(
    fontFamily = VeloMonoFamily,
    fontFeatureSettings = "tnum",
    letterSpacing = 0.sp
)

private fun VeloColorTokens.toMaterialColorScheme(): ColorScheme {
    return if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentSoft,
            onPrimaryContainer = textPrimary,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = surfaceHigh,
            onSecondaryContainer = textPrimary,
            tertiary = warning,
            onTertiary = onAccent,
            tertiaryContainer = surfaceHigh,
            onTertiaryContainer = textPrimary,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textSecondary,
            outline = hairline,
            outlineVariant = hairline,
            error = danger,
            onError = onDanger,
            errorContainer = dangerSoft,
            onErrorContainer = danger,
            surfaceContainerLowest = background,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = accentSoft,
            onPrimaryContainer = textPrimary,
            secondary = accent,
            onSecondary = onAccent,
            secondaryContainer = surfaceHigh,
            onSecondaryContainer = textPrimary,
            tertiary = warning,
            onTertiary = onAccent,
            tertiaryContainer = surfaceHigh,
            onTertiaryContainer = textPrimary,
            background = background,
            onBackground = textPrimary,
            surface = surface,
            onSurface = textPrimary,
            surfaceVariant = surfaceHigh,
            onSurfaceVariant = textSecondary,
            outline = hairline,
            outlineVariant = hairline,
            error = danger,
            onError = onDanger,
            errorContainer = dangerSoft,
            onErrorContainer = danger,
            surfaceContainerLowest = surface,
            surfaceContainerLow = surfaceLow,
            surfaceContainer = surface,
            surfaceContainerHigh = surfaceHigh,
            surfaceContainerHighest = surfaceHighest
        )
    }
}

private fun buildMaterialTypography(scale: VeloTypeScale): Typography {
    return Typography(
        displayLarge = scale.display,
        displayMedium = scale.display,
        displaySmall = scale.display,
        headlineLarge = scale.headline,
        headlineMedium = scale.headline,
        headlineSmall = scale.headline,
        titleLarge = scale.title.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold),
        titleMedium = scale.title,
        titleSmall = scale.title.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
        bodyLarge = scale.body,
        bodyMedium = scale.body,
        bodySmall = scale.caption,
        labelLarge = scale.title.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
        labelMedium = scale.caption,
        labelSmall = scale.caption.copy(fontSize = 11.sp)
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

fun resolveVeloTokens(
    themeMode: ThemeMode,
    systemDark: Boolean,
    hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
): VeloColorTokens {
    return when (themeMode) {
        ThemeMode.SOFT_DARK -> VeloSoftDarkTokens
        ThemeMode.AMOLED -> VeloAmoledTokens
        ThemeMode.LIGHT -> VeloWarmLightTokens
        ThemeMode.AUTO_TIME -> if (hourOfDay in 6..18) VeloWarmLightTokens else VeloSoftDarkTokens
        ThemeMode.SYSTEM -> if (systemDark) VeloSoftDarkTokens else VeloWarmLightTokens
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VeloTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    reduceMotionPref: Boolean = false,
    motionLevel: String = "full",
    hapticsEnabled: Boolean = true,
    logoIsGold: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val tokens = remember(themeMode, systemDark) {
        resolveVeloTokens(themeMode, systemDark)
    }

    val baseContext = LocalContext.current
    val targetLocale = remember(language) {
        resolveLocale(language).also { Locale.setDefault(it) }
    }
    val localizedContext = remember(baseContext, targetLocale) {
        val config = Configuration(baseContext.resources.configuration)
        config.setLocale(targetLocale)
        config.setLayoutDirection(targetLocale)
        baseContext.createConfigurationContext(config)
    }

    val isArabic = targetLocale.language == "ar"
    val layoutDirection = if (android.text.TextUtils.getLayoutDirectionFromLocale(targetLocale) == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
    val isFontReady = com.mediaarchiver.ui.designsystem.ReadexFontLoader.isLoaded
    val veloType = remember(isArabic, isFontReady) { buildVeloTypeScale(isArabic) }
    val materialTypography = remember(veloType) { buildMaterialTypography(veloType) }
    val materialColors = remember(tokens) { tokens.toMaterialColorScheme() }
    val effectiveReduceMotion = rememberSystemReduceMotion(reduceMotionPref || motionLevel != "full")

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !tokens.isDark
            insetsController.isAppearanceLightNavigationBars = !tokens.isDark
        }
    }

    CompositionLocalProvider(
        LocalVeloColors provides tokens,
        LocalVeloType provides veloType,
        LocalReduceMotion provides effectiveReduceMotion,
        LocalVeloMotionLevel provides motionLevel,
        LocalVeloHapticsEnabled provides hapticsEnabled,
        LocalVeloLogoIsGold provides logoIsGold,
        LocalLocalizedContext provides localizedContext,
        LocalLayoutDirection provides layoutDirection,
        LocalRippleConfiguration provides null
    ) {
        MaterialTheme(
            colorScheme = materialColors,
            typography = materialTypography,
            shapes = VeloShapes
        ) {
            CompositionLocalProvider(LocalContentColor provides tokens.textPrimary) {
                ProvideTextStyle(value = veloType.body, content = content)
            }
        }
    }
}
