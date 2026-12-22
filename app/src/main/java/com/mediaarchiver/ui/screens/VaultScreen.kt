package com.mediaarchiver.ui.screens

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import com.mediaarchiver.ui.designsystem.VeloDialog
import androidx.compose.runtime.LaunchedEffect
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.engine.formatBytes
import com.mediaarchiver.security.BiometricAuthHelper
import com.mediaarchiver.security.VaultPinUnlockOutcome
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloEmptyState
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.rememberVeloHaptics
import com.mediaarchiver.ui.designsystem.veloLipColor
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import com.mediaarchiver.ui.viewmodel.LibraryViewModel

@Composable
fun VaultScreen(
    libraryViewModel: LibraryViewModel,
    onPlayTask: (DownloadTaskEntity, Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        libraryViewModel.setPrivateVaultUnlocked(false)
        onBack()
    }

    val colors = VeloDS.colors
    val vaultPalette = VeloDS.sections.accounts
    val context = LocalContext.current
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"

    val isUnlocked by libraryViewModel.privateVaultUnlocked.collectAsStateWithLifecycle()
    val vaultTasks by libraryViewModel.vaultTasks.collectAsStateWithLifecycle()

    var hasPinConfigured by remember { mutableStateOf(VeloSecurePrefs.hasVaultPinConfigured(context)) }
    var setupStepConfirm by remember { mutableStateOf(false) }
    var pendingFirstPin by remember { mutableStateOf("") }
    var pinBuffer by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val biometricAvailable = remember(context) {
        context.findVaultFragmentActivity()?.let { BiometricAuthHelper.isAvailable(it) } == true
    }
    // With a decoy PIN set, biometrics would reveal the real vault under pressure.
    val biometricAllowed = biometricAvailable && !VeloSecurePrefs.hasVaultDecoy(context)

    var dialog by remember { mutableStateOf<VaultDialog?>(null) }
    var viewing by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    var deleting by remember { mutableStateOf<DownloadTaskEntity?>(null) }
    val isDecoy by libraryViewModel.decoyVaultMode.collectAsStateWithLifecycle()

    LaunchedEffect(isUnlocked, isDecoy, hasPinConfigured) {
        if (!isUnlocked) {
            viewing = null
            deleting = null
            if (dialog != VaultDialog.RECOVER) dialog = null
        } else if (!isDecoy && !VeloSecurePrefs.hasVaultRecovery(context)) {
            dialog = VaultDialog.SHOW_CODE
        }
    }

    var success by remember { mutableStateOf<Boolean?>(null) } // value = decoy
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val reduce = VeloDS.reduceMotion
    val dotColor by animateColorAsState(
        if (success != null) Color(0xFF58CC02) else vaultPalette.primary, label = "vault_dot"
    )
    val dotScale by animateFloatAsState(
        if (success != null && !reduce) 1.25f else 1f,
        animationSpec = VeloMotion.bouncySpring(reduce), label = "vault_pop"
    )
    LaunchedEffect(success) {
        val decoy = success ?: return@LaunchedEffect
        if (!reduce) kotlinx.coroutines.delay(550)
        if (lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) {
            libraryViewModel.setDecoyVaultMode(decoy)
            libraryViewModel.setPrivateVaultUnlocked(true)
        }
        pinBuffer = ""
        success = null
    }

    fun tryBiometricUnlock() {
        if (VeloSecurePrefs.hasVaultDecoy(context)) return
        val act = context.findVaultFragmentActivity() ?: return
        BiometricAuthHelper.authenticate(
            activity = act,
            title = if (isArabic) "فتح الخزنة السرية" else "Unlock Secret Vault",
            subtitle = if (isArabic) "استخدم البصمة أو قفل الجهاز" else "Use biometric or device lock",
            negativeText = if (isArabic) "استخدام الرمز" else "Use PIN",
            onSuccess = {
                libraryViewModel.setDecoyVaultMode(false)
                libraryViewModel.setPrivateVaultUnlocked(true)
            },
            onError = { err -> onShowMessage(err) }
        )
    }

    fun onDigit(digit: String) {
        if (success != null || pinBuffer.length >= 6) return
        errorMsg = null
        pinBuffer += digit
    }

    fun onBackspace() {
        if (pinBuffer.isNotEmpty()) {
            pinBuffer = pinBuffer.dropLast(1)
            errorMsg = null
        }
    }

    fun submitPin(final: Boolean = true) {
        if (pinBuffer.length < 4) {
            errorMsg = if (isArabic) "أدخل 4 أرقام على الأقل" else "Enter at least 4 digits"
            return
        }
        if (!hasPinConfigured) {
            if (!setupStepConfirm) {
                pendingFirstPin = pinBuffer
                pinBuffer = ""
                setupStepConfirm = true
                errorMsg = null
            } else {
                if (pinBuffer == pendingFirstPin) {
                    VeloSecurePrefs.setVaultPins(context, pinBuffer, "")
                    VeloSecurePrefs.saveVaultPinLength(context, pinBuffer.length)
                    hasPinConfigured = true
                    setupStepConfirm = false
                    pendingFirstPin = ""
                    pinBuffer = ""
                    errorMsg = null
                    libraryViewModel.setDecoyVaultMode(false)
                    libraryViewModel.setPrivateVaultUnlocked(true)
                    onShowMessage(if (isArabic) "تم حفظ رمز الخزنة وفتحها" else "Vault PIN saved & unlocked")
                } else {
                    errorMsg = if (isArabic) "الرمزان غير متطابقين، حاول مجدداً" else "PINs do not match, try again"
                    pinBuffer = ""
                    setupStepConfirm = false
                    pendingFirstPin = ""
                }
            }
        } else {
            val waitMs = VeloSecurePrefs.vaultLockRemainingMs(context)
            if (waitMs > 0L) {
                val secs = (waitMs + 999L) / 1000L
                errorMsg = if (isArabic) "محاولات كثيرة. انتظر $secs ثانية" else "Too many tries. Wait $secs s"
                pinBuffer = ""
                return
            }
            val legacyLength = VeloSecurePrefs.vaultPinLength(context) == 0
            val outcome = VeloSecurePrefs.verifyVaultPin(context, pinBuffer)
            if (outcome == VaultPinUnlockOutcome.INVALID_PIN && (final || (legacyLength && pinBuffer.length == 4))) {
                VeloSecurePrefs.noteVaultFail(context)
            } else if (outcome == VaultPinUnlockOutcome.REAL_VAULT || outcome == VaultPinUnlockOutcome.DECOY_EMPTY_VAULT) {
                VeloSecurePrefs.clearVaultFails(context)
            }
            when (outcome) {
                VaultPinUnlockOutcome.REAL_VAULT -> {
                    VeloSecurePrefs.learnVaultPinLength(context, pinBuffer.length)
                    errorMsg = null
                    success = false
                }
                VaultPinUnlockOutcome.DECOY_EMPTY_VAULT -> {
                    errorMsg = null
                    success = true
                }
                VaultPinUnlockOutcome.INVALID_PIN -> if (final) {
                    errorMsg = if (isArabic) "رمز PIN غير صحيح" else "Incorrect PIN"
                    pinBuffer = ""
                }
                VaultPinUnlockOutcome.NOT_CONFIGURED -> {
                    hasPinConfigured = false
                    pinBuffer = ""
                }
            }
        }
    }

    fun autoSubmit() {
        if (!hasPinConfigured || success != null) return
        val length = VeloSecurePrefs.vaultPinLength(context)
        if (pinBuffer.length >= 4 && (length == 0 || pinBuffer.length == length)) {
            submitPin(final = length > 0 || pinBuffer.length == 6)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
        ) {
            // Standalone Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = {
                            libraryViewModel.setPrivateVaultUnlocked(false)
                            onBack()
                        },
                        modifier = Modifier.testTag("vault_back_button")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Back,
                            contentDescription = str(R.string.onboarding_back),
                            tint = colors.textPrimary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(vaultPalette.gradient()),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = VeloIcons.Vault,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isArabic) "الخزنة السرية" else "Secret Vault",
                            style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = if (isUnlocked) {
                                if (isArabic) "${vaultTasks.size} ملف محمي" else "${vaultTasks.size} protected files"
                            } else {
                                if (isArabic) "مقفلة برمز PIN والبصمة" else "Locked with PIN & Passkey"
                            },
                            style = VeloDS.type.caption,
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
                if (isUnlocked) {
                    IconButton(
                        onClick = { libraryViewModel.setPrivateVaultUnlocked(false) },
                        modifier = Modifier.testTag("vault_lock_now_button")
                    ) {
                        Icon(
                            imageVector = VeloIcons.Vault,
                            contentDescription = if (isArabic) "قفل الآن" else "Lock now",
                            tint = vaultPalette.primary
                        )
                    }
                }
            }

            if (!isUnlocked) {
                // PIN Setup / Unlock Screen
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(VeloSpacing.md, Alignment.CenterVertically)
                ) {
                    Text(
                        text = when {
                            !hasPinConfigured && !setupStepConfirm -> if (isArabic) "أنشئ رمز PIN للخزنة" else "Create a Vault PIN"
                            !hasPinConfigured && setupStepConfirm -> if (isArabic) "أكد رمز PIN مجدداً" else "Confirm your Vault PIN"
                            else -> if (isArabic) "أدخل رمز فتح الخزنة" else "Enter Vault PIN"
                        },
                        style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    // PIN Dots Indicator
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(6) { idx ->
                            val filled = idx < pinBuffer.length
                            val dotSize by androidx.compose.animation.core.animateDpAsState(
                                if (filled) 16.dp else 13.dp,
                                animationSpec = VeloMotion.bouncySpring(reduce), label = "vault_digit"
                            )
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .graphicsLayer { scaleX = dotScale; scaleY = dotScale }
                                    .clip(CircleShape)
                                    .background(if (filled) dotColor else colors.surfaceHigh)
                                    .border(1.5.dp, if (filled) dotColor else colors.hairline, CircleShape)
                            )
                        }
                    }

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg!!,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                            color = colors.danger,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Tactile 3D Numeric Keypad
                    val keypadRows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("BIO", "0", "DEL")
                    )
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.widthIn(max = 300.dp)
                    ) {
                        keypadRows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                row.forEach { key ->
                                    when (key) {
                                        "BIO" -> if (biometricAllowed && hasPinConfigured) {
                                            VaultKeyButton(
                                                label = null,
                                                icon = VeloIcons.Privacy,
                                                accentColor = vaultPalette.primary,
                                                modifier = Modifier.weight(1f).testTag("vault_bio_key"),
                                                onClick = ::tryBiometricUnlock
                                            )
                                        } else {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                        "DEL" -> VaultKeyButton(
                                            label = null,
                                            icon = Icons.AutoMirrored.Rounded.Backspace,
                                            accentColor = colors.textSecondary,
                                            modifier = Modifier.weight(1f).testTag("vault_del_key"),
                                            onClick = ::onBackspace
                                        )
                                        else -> VaultKeyButton(
                                            label = key,
                                            icon = null,
                                            accentColor = colors.textPrimary,
                                            modifier = Modifier.weight(1f).testTag("vault_key_$key"),
                                            onClick = { onDigit(key); autoSubmit() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                    }

                    if (hasPinConfigured) {
                        VeloButton(
                            text = if (isArabic) "نسيت الرمز؟" else "Forgot PIN?",
                            variant = VeloButtonVariant.Ghost,
                            onClick = { dialog = VaultDialog.RECOVER }
                        )
                    }

                    if (!hasPinConfigured) {
                    VeloButton(
                        text = if (!hasPinConfigured) {
                            if (setupStepConfirm) (if (isArabic) "تأكيد وحفظ الرمز" else "Confirm & Save PIN")
                            else (if (isArabic) "متابعة" else "Continue")
                        } else {
                            if (isArabic) "فتح الخزنة" else "Unlock Vault"
                        },
                        leadingIcon = VeloIcons.Check,
                        variant = VeloButtonVariant.Primary,
                        accentColor = vaultPalette.primary,
                        fillWidth = true,
                        onClick = { submitPin() },
                        modifier = Modifier.widthIn(max = 300.dp).testTag("vault_submit_pin")
                    )
                    }

                    if (biometricAllowed && hasPinConfigured) {
                        VeloButton(
                            text = if (isArabic) "فتح بالبصمة / قفل الجهاز" else "Unlock with Passkey / Biometric",
                            leadingIcon = VeloIcons.Privacy,
                            variant = VeloButtonVariant.Secondary,
                            accentColor = vaultPalette.primary,
                            fillWidth = true,
                            onClick = ::tryBiometricUnlock,
                            modifier = Modifier.widthIn(max = 300.dp).testTag("vault_biometric_button")
                        )
                    }
                }
            } else {
                // Unlocked Vault Content
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VeloButton(
                        text = if (isArabic) "تغيير رمز PIN" else "Change PIN",
                        leadingIcon = VeloIcons.Vault,
                        variant = VeloButtonVariant.Secondary,
                        accentColor = vaultPalette.primary,
                        onClick = {
                            dialog = VaultDialog.CHANGE_PIN
                        },
                        modifier = Modifier.weight(1f).testTag("vault_change_pin_button")
                    )
                    VeloButton(
                        text = if (isArabic) "قفل الخزنة" else "Lock Vault",
                        leadingIcon = VeloIcons.Privacy,
                        variant = VeloButtonVariant.Primary,
                        accentColor = vaultPalette.primary,
                        onClick = { libraryViewModel.setPrivateVaultUnlocked(false) },
                        modifier = Modifier.weight(1f).testTag("vault_lock_button")
                    )
                }

                VeloButton(
                    text = if (isArabic) "الرمز المموّه" else "Decoy PIN",
                    variant = VeloButtonVariant.Ghost,
                    onClick = {
                        if (VeloSecurePrefs.loadProEntitlement(context).isProActive) dialog = VaultDialog.DECOY
                        else onShowMessage(if (isArabic) "الرمز المموّه ميزة Premium" else "Decoy PIN is a Premium feature")
                    }
                )

                if (vaultTasks.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        VeloEmptyState(
                            icon = VeloIcons.Vault,
                            title = if (isArabic) "الخزنة فارغة حالياً" else "Your Vault is empty",
                            subtitle = if (isArabic) "انقل أي ملف من صفحة تفاصيله في المكتبة لحمايته هنا." else "Move any file from its detail page in Library to protect it here."
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm),
                        contentPadding = PaddingValues(bottom = 32.dp)
                    ) {
                        items(vaultTasks, key = { it.id }) { task ->
                            VeloBentoCard(
                                tone = VeloCardTone.Default,
                                contentPadding = PaddingValues(12.dp),
                                onClick = {
                                    if (isViewableInVault(task)) viewing = task
                                    else onPlayTask(task, task.isAudioOnly)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(vaultPalette.soft(colors.isDark)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (task.isAudioOnly) VeloIcons.Audio else VeloIcons.Video,
                                            contentDescription = null,
                                            tint = vaultPalette.primary
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = VeloDS.type.body.copy(fontWeight = FontWeight.SemiBold),
                                            color = colors.textPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                if (task.targetFormat.isNotBlank()) append(task.targetFormat.uppercase())
                                                if (task.fileSizeBytes > 0L) {
                                                    if (isNotEmpty()) append(" • ")
                                                    append(formatBytes(task.fileSizeBytes))
                                                }
                                            },
                                            style = VeloDS.type.monoTabular,
                                            color = colors.textSecondary
                                        )
                                        if (!com.mediaarchiver.security.VaultStore.isEncrypted(task)) {
                                            Text(
                                                text = if (isArabic) "غير مشفّر بعد" else "Not encrypted yet",
                                                style = VeloDS.type.caption,
                                                color = colors.danger
                                            )
                                        }
                                    }
                                    IconButton(onClick = { deleting = task }) {
                                        Icon(
                                            imageVector = VeloIcons.Delete,
                                            contentDescription = if (isArabic) "حذف نهائي" else "Delete forever",
                                            tint = colors.danger
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            libraryViewModel.togglePrivateVault(task, onFail = {
                                                onShowMessage(if (isArabic) "تعذّر إخراج الملف. تأكد من المساحة المتاحة" else "Couldn’t restore the file. Check free space")
                                            }) {
                                                onShowMessage(if (isArabic) "تم إخراج الملف من الخزنة" else "Removed from Vault")
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = VeloIcons.Restore,
                                            contentDescription = if (isArabic) "إخراج من الخزنة" else "Remove from Vault",
                                            tint = colors.textSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        dialog?.let { VaultPinDialog(it, isArabic, onShowMessage) { dialog = null } }
        VeloDialog(
            visible = deleting != null,
            onDismiss = { deleting = null },
            title = if (isArabic) "حذف نهائي؟" else "Delete forever?",
            confirmLabel = if (isArabic) "حذف" else "Delete",
            dismissLabel = str(R.string.action_cancel),
            destructive = true,
            onConfirm = {
                deleting?.let { libraryViewModel.deleteItem(it, true) }
                deleting = null
            }
        ) {
            Text(
                text = if (isArabic) "لا يمكن استرجاع هذا الملف بعد الحذف." else "This file can’t be recovered.",
                style = VeloDS.type.body,
                color = colors.textSecondary
            )
        }
        viewing?.let { VaultViewer(it, isArabic) { viewing = null } }
    }
}

@Composable
private fun VaultKeyButton(
    label: String?,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = VeloDS.colors
    val reduceMotion = VeloDS.reduceMotion
    val haptics = rememberVeloHaptics()
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val keyColor by animateColorAsState(
        targetValue = if (pressed) lerp(colors.surface, VeloDS.sections.accounts.primary, 0.28f) else colors.surface,
        animationSpec = tween(if (pressed) 40 else 320),
        label = "vault_key_color"
    )
    val pressOffset by animateDpAsState(
        targetValue = if (pressed && !reduceMotion) 3.dp else 0.dp,
        animationSpec = VeloMotion.bouncySpring(reduceMotion),
        label = "vault_key_y"
    )
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .height(60.dp)
            .clip(shape)
            .background(colors.hairline.copy(alpha = if (colors.isDark) 0.9f else 0.95f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.tap()
                onClick()
            }
            .padding(bottom = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .offset(y = pressOffset)
                .clip(shape)
                .background(keyColor)
                .border(1.5.dp, colors.hairline, shape),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            } else if (label != null) {
                Text(
                    text = label,
                    style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                    color = accentColor
                )
            }
        }
    }
}

private tailrec fun Context.findVaultFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findVaultFragmentActivity()
    else -> null
}
