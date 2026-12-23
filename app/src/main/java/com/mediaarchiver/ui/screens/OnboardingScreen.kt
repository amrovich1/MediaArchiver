package com.mediaarchiver.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.runtime.getValue
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.R
import com.mediaarchiver.data.prefs.AppLanguage
import com.mediaarchiver.data.prefs.ThemeMode
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.components.VeloLogo
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloCheckbox
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.theme.str
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    prefs: UserPreferences,
    onSelectLanguage: (AppLanguage) -> Unit,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectDefaultQuality: (Int) -> Unit,
    onSetRememberChoices: (Boolean) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { 3 })

    var notifGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notifGranted = granted
    }
    var privacyAccepted by remember {
        mutableStateOf(
            VeloSecurePrefs.isPrivacyConsentAccepted(context) || !BuildConfig.IS_PLAY_EDITION
        )
    }
    var showPrivacySheet by remember { mutableStateOf(false) }
    val isArabic = prefs.language == AppLanguage.ARABIC ||
        context.resources.configuration.locales[0]?.language == "ar"

    val currentThemeLabel = when (prefs.themeMode) {
        ThemeMode.SOFT_DARK -> str(R.string.theme_soft_dark)
        ThemeMode.AMOLED -> str(R.string.theme_amoled)
        ThemeMode.LIGHT -> str(R.string.theme_light)
        ThemeMode.AUTO_TIME -> str(R.string.theme_auto_time)
        ThemeMode.SYSTEM -> str(R.string.theme_system)
    }
    val currentLangLabel = when (prefs.language) {
        AppLanguage.ARABIC -> str(R.string.lang_arabic)
        AppLanguage.ENGLISH -> str(R.string.lang_english)
        AppLanguage.SYSTEM -> str(R.string.lang_system)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar with Logo + Skip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    VeloLogo(size = 34.dp)
                    Text(
                        text = str(R.string.app_name),
                        style = VeloDS.type.headline,
                        color = colors.textPrimary
                    )
                }

                VeloButton(
                    text = str(R.string.onboarding_skip),
                    onClick = {
                        if (!BuildConfig.IS_PLAY_EDITION || privacyAccepted) {
                            VeloSecurePrefs.setPrivacyConsentAccepted(context, privacyAccepted)
                            onFinish()
                        } else {
                            scope.launch { pagerState.animateScrollToPage(2) }
                            showPrivacySheet = true
                        }
                    },
                    variant = VeloButtonVariant.Ghost,
                    modifier = Modifier.testTag("onboarding_skip_button")
                )
            }

            // 3-step Pager
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = VeloSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
                ) {
                    when (page) {
                        0 -> {
                            StepHeader(
                                stepNumber = 1,
                                title = str(R.string.onboarding_step1_title),
                                subtitle = str(R.string.onboarding_step1_sub)
                            )

                            SettingsLiveThemePreview(
                                themeLabel = currentThemeLabel,
                                languageLabel = currentLangLabel
                            )

                            VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = str(R.string.settings_language),
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                                VeloSegmentedControl(
                                    items = listOf(
                                        VeloSegmentItem(AppLanguage.ARABIC, str(R.string.lang_arabic)),
                                        VeloSegmentItem(AppLanguage.ENGLISH, str(R.string.lang_english)),
                                        VeloSegmentItem(AppLanguage.SYSTEM, str(R.string.lang_system))
                                    ),
                                    selected = prefs.language,
                                    onSelect = onSelectLanguage
                                )

                                Spacer(modifier = Modifier.height(VeloSpacing.sm))
                                Text(
                                    text = str(R.string.settings_theme),
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                                ) {
                                    listOf(
                                        ThemeMode.SOFT_DARK to str(R.string.theme_soft_dark),
                                        ThemeMode.AMOLED to str(R.string.theme_amoled),
                                        ThemeMode.LIGHT to str(R.string.theme_light),
                                        ThemeMode.AUTO_TIME to str(R.string.theme_auto_time)
                                    ).forEach { (mode, label) ->
                                        VeloChip(
                                            label = label,
                                            selected = prefs.themeMode == mode,
                                            onClick = { onSelectTheme(mode) }
                                        )
                                    }
                                }
                            }
                        }

                        1 -> {
                            StepHeader(
                                stepNumber = 2,
                                title = str(R.string.onboarding_step2_title),
                                subtitle = str(R.string.onboarding_step2_sub)
                            )

                            VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(VeloRadii.md))
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = VeloIcons.Folder,
                                            contentDescription = null,
                                            tint = colors.accent
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = str(R.string.settings_storage_section),
                                            style = VeloDS.type.title,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "Movies/Velo • Music/Velo",
                                            style = VeloDS.type.monoTabular,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                            }

                            VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(VeloRadii.md))
                                            .background(colors.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = VeloIcons.Notifications,
                                            contentDescription = null,
                                            tint = colors.accent
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = str(R.string.onboarding_notif_title),
                                            style = VeloDS.type.title,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = str(R.string.onboarding_notif_sub),
                                            style = VeloDS.type.caption,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(VeloSpacing.sm))
                                VeloButton(
                                    text = if (notifGranted) str(R.string.onboarding_notif_granted)
                                    else str(R.string.onboarding_notif_allow),
                                    leadingIcon = if (notifGranted) VeloIcons.Check else VeloIcons.Notifications,
                                    variant = if (notifGranted) VeloButtonVariant.Secondary else VeloButtonVariant.Primary,
                                    enabled = !notifGranted && Build.VERSION.SDK_INT >= 33,
                                    fillWidth = true,
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= 33) {
                                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        }
                                    },
                                    modifier = Modifier.testTag("onboarding_notif_button")
                                )
                            }
                        }

                        else -> {
                            StepHeader(
                                stepNumber = 3,
                                title = str(R.string.onboarding_step3_title),
                                subtitle = str(R.string.onboarding_step3_sub)
                            )

                            VeloBentoCard(tone = VeloCardTone.Default, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = str(R.string.settings_default_quality),
                                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = colors.textSecondary
                                )
                                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs),
                                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                                ) {
                                    listOf(480, 720, 1080, 1440).forEach { h ->
                                        VeloChip(
                                            label = "${h}p",
                                            selected = prefs.defaultMaxHeight == h,
                                            onClick = { onSelectDefaultQuality(h) },
                                            numeric = true
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(VeloSpacing.sm))
                                SettingsSwitchRow(
                                    title = str(R.string.settings_remember_choices),
                                    subtitle = str(R.string.settings_remember_choices_sub),
                                    checked = prefs.rememberCaptureChoices,
                                    onCheckedChange = onSetRememberChoices,
                                    testTag = "onboarding_remember_switch"
                                )
                            }

                            VeloBentoCard(tone = VeloCardTone.Elevated, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VeloCheckbox(
                                        checked = privacyAccepted,
                                        onCheckedChange = { privacyAccepted = it },
                                        modifier = Modifier.testTag("onboarding_privacy_checkbox")
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isArabic) "أوافق على سياسة الخصوصية ومعالجة البيانات محلياً" else "I accept the Privacy Policy & local data processing",
                                            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (isArabic) "لا إعلانات، لا تتبع، والمزامنة السحابية اختيارية بالكامل." else "Zero ads, zero tracking; Google Drive sync is optional.",
                                            style = VeloDS.type.caption,
                                            color = colors.textSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                VeloButton(
                                    text = if (isArabic) "قراءة سياسة الخصوصية" else "Read Privacy Policy",
                                    leadingIcon = VeloIcons.Privacy,
                                    variant = VeloButtonVariant.Ghost,
                                    fillWidth = true,
                                    onClick = { showPrivacySheet = true },
                                    modifier = Modifier.testTag("onboarding_read_privacy_button")
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Navigation Row (Dots + Back/Next) — Tactile 3D Card
            VeloBentoCard(
                tone = VeloCardTone.Default,
                cornerRadius = 22.dp,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(VeloSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(3) { index ->
                            val active = pagerState.currentPage == index
                            val dotWidth by animateDpAsState(
                                targetValue = if (active) 28.dp else 10.dp,
                                animationSpec = com.mediaarchiver.ui.designsystem.VeloMotion.bouncySpring(VeloDS.reduceMotion),
                                label = "onboarding_dot"
                            )
                            val dotColor by animateColorAsState(
                                targetValue = if (active) colors.accent else colors.surfaceHighest,
                                label = "onboarding_dot_color"
                            )
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 4.dp)
                                    .size(width = dotWidth, height = 10.dp)
                                    .clip(CircleShape)
                                    .background(dotColor)
                            )
                        }
                    }

                    if (pagerState.currentPage == 2 && BuildConfig.IS_PLAY_EDITION && !privacyAccepted) {
                        Text(
                            text = if (isArabic) "يرجى الموافقة على سياسة الخصوصية أعلاه للمتابعة." else "Tick the privacy consent above to start.",
                            style = VeloDS.type.caption,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                    if (pagerState.currentPage > 0) {
                        VeloButton(
                            text = str(R.string.onboarding_back),
                            variant = VeloButtonVariant.Secondary,
                            onClick = {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    val isLast = pagerState.currentPage == 2
                    val canFinish = !isLast || !BuildConfig.IS_PLAY_EDITION || privacyAccepted
                    VeloButton(
                        text = if (isLast) str(R.string.onboarding_start) else str(R.string.onboarding_next),
                        variant = VeloButtonVariant.Primary,
                        enabled = canFinish,
                        onClick = {
                            if (isLast) {
                                VeloSecurePrefs.setPrivacyConsentAccepted(context, privacyAccepted)
                                onFinish()
                            } else {
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage + 1)
                                }
                            }
                        },
                            modifier = Modifier
                                .weight(if (pagerState.currentPage > 0) 1.5f else 1f)
                                .testTag(if (isLast) "onboarding_finish_button" else "onboarding_next_button")
                        )
                    }
                }
            }
        }

        PrivacyPolicySheet(
            visible = showPrivacySheet,
            onAccept = {
                privacyAccepted = true
                showPrivacySheet = false
            },
            onDismiss = { showPrivacySheet = false }
        )
    }
}

@Composable
private fun StepHeader(
    stepNumber: Int,
    title: String,
    subtitle: String
) {
    val colors = VeloDS.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(VeloRadii.pill))
                .background(colors.accentSoft)
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = str(R.string.onboarding_step_badge, stepNumber, 3),
                style = VeloDS.type.monoTabular.copy(fontWeight = FontWeight.Bold),
                color = colors.accent
            )
        }
        Text(
            text = title,
            style = VeloDS.type.display,
            color = colors.textPrimary,
            textAlign = TextAlign.Start
        )
        Text(
            text = subtitle,
            style = VeloDS.type.body,
            color = colors.textSecondary
        )
    }
}
