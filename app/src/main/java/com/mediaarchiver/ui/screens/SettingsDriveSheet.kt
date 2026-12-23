package com.mediaarchiver.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.mediaarchiver.R
import com.mediaarchiver.data.prefs.GoogleDriveBackupSchedule
import com.mediaarchiver.data.prefs.GoogleDriveRestoreMode
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.domain.DoctorFixType
import com.mediaarchiver.domain.DoctorSeverity
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.ui.designsystem.RingedGoogleMark
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloChip
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDropdownField
import com.mediaarchiver.ui.designsystem.VeloDropdownOption
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloLinearProgress
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSegmentItem
import com.mediaarchiver.ui.designsystem.VeloSegmentedControl
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.PendingDriveOperation
import com.mediaarchiver.ui.viewmodel.SettingsSection
import com.mediaarchiver.ui.viewmodel.SettingsUiState
import com.mediaarchiver.ui.viewmodel.SettingsViewModel
import java.text.DateFormat
import java.util.Date

internal tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

@Composable
internal fun GoogleAccountCompactChip(
    prefs: UserPreferences,
    uiState: SettingsUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = VeloDS.colors
    val isSignedIn = prefs.driveAccountEmail.isNotBlank()
    val initial = (prefs.driveAccountName.firstOrNull() ?: prefs.driveAccountEmail.firstOrNull() ?: 'G')
        .uppercaseChar()

    VeloBentoCard(
        tone = VeloCardTone.Elevated,
        contentPadding = PaddingValues(horizontal = VeloSpacing.md, vertical = VeloSpacing.xs),
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag("google_account_chip")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (isSignedIn) {
                        prefs.driveAccountName.ifBlank { prefs.driveAccountEmail }
                    } else {
                        str(R.string.drive_chip_title_signed_out)
                    },
                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isSignedIn) {
                        val lastText = if (prefs.driveLastBackupMs > 0L) {
                            "${prefs.driveAccountEmail} • ${formatBytes(prefs.driveLastBackupBytes)}"
                        } else {
                            prefs.driveAccountEmail
                        }
                        lastText
                    } else if (!uiState.driveConfigured) {
                        str(R.string.drive_chip_sub_setup_needed)
                    } else {
                        str(R.string.drive_chip_sub_signed_out)
                    },
                    style = VeloDS.type.caption,
                    color = colors.textSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Trailing side (opposite text): complete ringed Google mark / avatar
            RingedGoogleMark(
                avatarUrl = if (isSignedIn) prefs.driveAccountAvatarUrl else "",
                size = 34.dp
            )
        }
    }
}

@Composable
internal fun GoogleDriveBackupSheet(
    visible: Boolean,
    prefs: UserPreferences,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val context = LocalContext.current
    val activity = context.findActivityOrNull()
    val isSignedIn = prefs.driveAccountEmail.isNotBlank()
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    var cookiePassphrase by remember(visible) { mutableStateOf("") }
    var restoreMode by remember(visible, prefs.driveRestoreMode) { mutableStateOf(prefs.driveRestoreMode) }
    var includeCookies by remember(visible, prefs.driveIncludeEncryptedCookies) {
        mutableStateOf(prefs.driveIncludeEncryptedCookies)
    }

    LaunchedEffect(visible, isSignedIn) {
        if (visible && isSignedIn && activity != null && uiState.remoteBackupMeta == null) {
            viewModel.startDriveOperation(activity, PendingDriveOperation.FETCH_INFO)
        }
    }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RingedGoogleMark(
                    avatarUrl = if (isSignedIn) prefs.driveAccountAvatarUrl else "",
                    size = 42.dp
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (!isSignedIn) (if (isArabic) "سجّل دخولك بجوجل" else "Sign in with Google") else str(R.string.drive_sheet_title),
                        style = VeloDS.type.headline,
                        color = colors.textPrimary
                    )
                    Text(
                        text = str(R.string.drive_sheet_subtitle),
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                }
            }

            if (!uiState.drivePlayServicesOk) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.md,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = str(R.string.drive_err_gms),
                        style = VeloDS.type.body,
                        color = colors.warning
                    )
                }
            } else if (!uiState.driveConfigured) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.md,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = str(R.string.drive_err_client_id),
                        style = VeloDS.type.body,
                        color = colors.warning
                    )
                }
            }

            if (!isSignedIn) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.lg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isArabic) "اختياري تماماً — يعمل التطبيق بدونه، ويفيدك في:" else "Completely optional — the app works without it. It helps with:",
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textSecondary
                        )
                        listOf(
                            if (isArabic) "حفظ اشتراكك — يظل اشتراك Premium محفوظاً عند تغيير الجهاز أو إعادة التثبيت." else "Your subscription stays with you if you change phones or reinstall.",
                            if (isArabic) "مزامنة تحميلاتك — تستعيد سجلك ومكتبتك كما هما على أي جهاز." else "Your downloads and library come back on any device.",
                            if (isArabic) "دون كلمة مرور جديدة — خطوة واحدة باستخدام حساب Google الحالي." else "No new password — one tap with your existing Google account."
                        ).forEach { line ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(VeloDS.sections.accounts.soft(colors.isDark))
                                        .border(1.dp, VeloDS.sections.accounts.primary.copy(alpha = 0.45f), RoundedCornerShape(8.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = VeloIcons.Check,
                                        contentDescription = null,
                                        tint = VeloDS.sections.accounts.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                Text(
                                    text = line,
                                    style = VeloDS.type.body,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            if (!isSignedIn) {
                VeloButton(
                    text = if (isArabic) "المتابعة بحساب جوجل" else "Continue with Google",
                    leadingIcon = VeloIcons.Public,
                    loading = uiState.isDriveBusy,
                    fillWidth = true,
                    onClick = { activity?.let { viewModel.signInGoogle(it) } },
                    modifier = Modifier.testTag("drive_sign_in_button")
                )
                Text(text = if (isArabic) "لا نطّلع على كلمة مرورك، ويمكنك تسجيل الخروج في أي وقت من الإعدادات." else "We never see your password, and you can sign out anytime in Settings.", style = VeloDS.type.caption, color = colors.textSecondary)
            } else {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.md,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = prefs.driveAccountName.ifBlank { prefs.driveAccountEmail },
                        style = VeloDS.type.title,
                        color = colors.textPrimary
                    )
                    Text(
                        text = prefs.driveAccountEmail,
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                    val lastMs = prefs.driveLastBackupMs
                    val remoteSize = uiState.remoteBackupMeta?.sizeBytes ?: prefs.driveLastBackupBytes
                    if (lastMs > 0L || remoteSize > 0L) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val timeText = if (lastMs > 0L) {
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastMs))
                        } else {
                            uiState.remoteBackupMeta?.modifiedTimeIso.orEmpty()
                        }
                        Text(
                            text = str(R.string.drive_last_backup_fmt, timeText, formatBytes(remoteSize)),
                            style = VeloDS.type.monoTabular,
                            color = colors.accent
                        )
                    }
                }

                // Auto schedule + Wi-Fi only
                SettingsSwitchRow(
                    title = str(R.string.drive_auto_backup_title),
                    subtitle = str(R.string.drive_auto_backup_sub),
                    checked = prefs.driveAutoBackupEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateDriveConfig(
                            autoEnabled = enabled,
                            schedule = prefs.driveBackupSchedule,
                            wifiOnly = prefs.driveWifiOnly,
                            restoreMode = restoreMode,
                            includeEncryptedCookies = includeCookies
                        )
                    },
                    testTag = "drive_auto_backup_switch"
                )

                if (prefs.driveAutoBackupEnabled) {
                    VeloDropdownField(
                        label = if (isArabic) "جدول النسخ الاحتياطي التلقائي" else "Auto Backup Schedule",
                        options = listOf(
                            VeloDropdownOption(GoogleDriveBackupSchedule.DAILY, str(R.string.drive_schedule_daily)),
                            VeloDropdownOption(GoogleDriveBackupSchedule.WEEKLY, str(R.string.drive_schedule_weekly)),
                            VeloDropdownOption(GoogleDriveBackupSchedule.ON_CHANGE, str(R.string.drive_schedule_onchange))
                        ),
                        selected = prefs.driveBackupSchedule,
                        onSelect = { sched ->
                            viewModel.updateDriveConfig(
                                autoEnabled = prefs.driveAutoBackupEnabled,
                                schedule = sched,
                                wifiOnly = prefs.driveWifiOnly,
                                restoreMode = restoreMode,
                                includeEncryptedCookies = includeCookies
                            )
                        },
                        leadingIcon = VeloIcons.BackupExport
                    )
                    SettingsSwitchRow(
                        title = str(R.string.settings_wifi_only),
                        subtitle = "",
                        checked = prefs.driveWifiOnly,
                        testTag = "drive_wifi_only_switch",
                        onCheckedChange = { wifi ->
                            viewModel.updateDriveConfig(
                                autoEnabled = prefs.driveAutoBackupEnabled,
                                schedule = prefs.driveBackupSchedule,
                                wifiOnly = wifi,
                                restoreMode = restoreMode,
                                includeEncryptedCookies = includeCookies
                            )
                        }
                    )
                }

                // Restore Mode
                Text(
                    text = str(R.string.drive_restore_mode_label),
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textSecondary
                )
                VeloSegmentedControl(
                    items = listOf(
                        VeloSegmentItem(GoogleDriveRestoreMode.MERGE, str(R.string.drive_mode_merge), "drive_mode_merge"),
                        VeloSegmentItem(GoogleDriveRestoreMode.REPLACE, str(R.string.drive_mode_replace), "drive_mode_replace")
                    ),
                    selected = restoreMode,
                    onSelect = { mode ->
                        restoreMode = mode
                        viewModel.updateDriveConfig(
                            autoEnabled = prefs.driveAutoBackupEnabled,
                            schedule = prefs.driveBackupSchedule,
                            wifiOnly = prefs.driveWifiOnly,
                            restoreMode = mode,
                            includeEncryptedCookies = includeCookies
                        )
                    }
                )

                // Optional AES-256-GCM Encrypted Cookies
                SettingsSwitchRow(
                    title = str(R.string.drive_include_cookies_title),
                    subtitle = str(R.string.drive_include_cookies_sub),
                    checked = includeCookies,
                    onCheckedChange = { checked ->
                        includeCookies = checked
                        viewModel.updateDriveConfig(
                            autoEnabled = prefs.driveAutoBackupEnabled,
                            schedule = prefs.driveBackupSchedule,
                            wifiOnly = prefs.driveWifiOnly,
                            restoreMode = restoreMode,
                            includeEncryptedCookies = checked
                        )
                    },
                    testTag = "drive_include_cookies_switch"
                )

                if (includeCookies || cookiePassphrase.isNotEmpty()) {
                    VeloTextField(
                        value = cookiePassphrase,
                        onValueChange = { cookiePassphrase = it },
                        label = str(R.string.drive_passphrase_label),
                        placeholder = str(R.string.drive_passphrase_hint),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drive_cookie_passphrase_input")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    VeloButton(
                        text = str(R.string.drive_upload_now),
                        leadingIcon = VeloIcons.BackupExport,
                        loading = uiState.isDriveBusy,
                        onClick = {
                            activity?.let {
                                viewModel.startDriveOperation(
                                    activity = it,
                                    op = PendingDriveOperation.UPLOAD,
                                    includeCookies = includeCookies,
                                    cookiePassphrase = cookiePassphrase
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("drive_upload_now_button")
                    )
                    VeloButton(
                        text = str(R.string.drive_restore_now),
                        leadingIcon = VeloIcons.BackupImport,
                        variant = VeloButtonVariant.Secondary,
                        loading = uiState.isDriveBusy,
                        onClick = {
                            activity?.let {
                                viewModel.startDriveOperation(
                                    activity = it,
                                    op = PendingDriveOperation.RESTORE,
                                    cookiePassphrase = cookiePassphrase,
                                    restoreMode = restoreMode
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("drive_restore_now_button")
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    VeloButton(
                        text = str(R.string.drive_delete_remote),
                        leadingIcon = VeloIcons.Delete,
                        variant = VeloButtonVariant.Destructive,
                        onClick = {
                            activity?.let {
                                viewModel.startDriveOperation(it, PendingDriveOperation.DELETE)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .testTag("drive_delete_remote_button")
                    )
                    VeloButton(
                        text = str(R.string.drive_sign_out_button),
                        variant = VeloButtonVariant.Ghost,
                        onClick = { activity?.let { viewModel.signOutGoogle(it) } },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
internal fun DownloadDoctorSheet(
    visible: Boolean,
    uiState: SettingsUiState,
    viewModel: SettingsViewModel,
    onNavigateToAccounts: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val context = LocalContext.current
    val clearedFmt = str(R.string.settings_cache_cleared)
    val queueWokenMsg = str(R.string.doctor_queue_woken_toast)

    LaunchedEffect(visible) {
        if (visible) {
            viewModel.runDownloadDoctor()
        }
    }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = str(R.string.doctor_title),
                    style = VeloDS.type.headline,
                    color = colors.textPrimary
                )
                VeloChip(
                    label = str(R.string.browser_retry),
                    selected = false,
                    onClick = viewModel::runDownloadDoctor
                )
            }

            val report = uiState.doctorReport
            if (report != null) {
                Text(
                    text = str(
                        R.string.doctor_hardware_summary,
                        formatBytes(report.freeStorageBytes),
                        report.availableRamMb,
                        report.totalRamMb
                    ),
                    style = VeloDS.type.monoTabular,
                    color = colors.accent
                )

                report.checks.forEach { item ->
                    val badgeColor = when (item.severity) {
                        DoctorSeverity.OK -> colors.success
                        DoctorSeverity.WARNING -> colors.warning
                        DoctorSeverity.CRITICAL -> colors.danger
                    }
                    VeloBentoCard(
                        tone = VeloCardTone.Elevated,
                        cornerRadius = VeloRadii.md,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                    color = badgeColor
                                )
                                Text(
                                    text = item.detail,
                                    style = VeloDS.type.caption,
                                    color = colors.textSecondary
                                )
                            }
                            if (item.fixType != DoctorFixType.NONE) {
                                VeloButton(
                                    text = str(R.string.doctor_fix_action),
                                    variant = VeloButtonVariant.Primary,
                                    accentColor = colors.accent,
                                    compact = true,
                                    onClick = {
                                        when (item.fixType) {
                                            DoctorFixType.CLEAR_CACHE -> viewModel.clearTempCache { clearedFmt.format(it) }
                                            DoctorFixType.UPDATE_ENGINE -> viewModel.updateEngine()
                                            DoctorFixType.WAKE_STUCK_QUEUE -> viewModel.wakeStuckQueue(queueWokenMsg)
                                            DoctorFixType.OPEN_ACCOUNTS -> {
                                                onDismiss()
                                                onNavigateToAccounts()
                                            }
                                            DoctorFixType.OPEN_NOTIFICATIONS -> {
                                                runCatching {
                                                    context.startActivity(
                                                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                                    )
                                                }
                                            }
                                            DoctorFixType.OPEN_BATTERY_SETTINGS -> openBatterySettings(context)
                                            DoctorFixType.NONE -> Unit
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            } else {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.md,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = str(R.string.doctor_scanning),
                            style = VeloDS.type.body,
                            color = colors.textSecondary
                        )
                        VeloLinearProgress(
                            progress = null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/** Tries the direct prompt, then the system list, then the app page, and always says what happened. */
private fun openBatterySettings(context: android.content.Context) {
    val ar = context.resources.configuration.locales[0]?.language == "ar"
    fun say(arabic: String, english: String) =
        android.widget.Toast.makeText(context, if (ar) arabic else english, android.widget.Toast.LENGTH_LONG).show()
    fun open(intent: Intent) = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    val power = context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager
    if (power.isIgnoringBatteryOptimizations(context.packageName)) {
        say("البطارية مضبوطة بالفعل: Velo غير مقيّد", "Already set: Velo is not battery-restricted")
        return
    }
    val app = Uri.parse("package:${context.packageName}")
    // Without the manifest permission Android closes the direct prompt silently.
    val canPrompt = context.checkSelfPermission("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS") ==
        android.content.pm.PackageManager.PERMISSION_GRANTED
    if (canPrompt && open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).setData(app))) return
    if (open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))) {
        say("اختر «كل التطبيقات» ثم Velo ثم «عدم التحسين»", "Choose All apps, then Velo, then Don’t optimise")
    } else if (open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).setData(app))) {
        say("افتح «البطارية» ثم اختر «غير مقيّد»", "Open Battery, then choose Unrestricted")
    } else {
        say("تعذّر فتح إعدادات النظام. افتحها يدوياً", "Couldn’t open system settings. Open them manually")
    }
}
