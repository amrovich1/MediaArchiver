package com.mediaarchiver.ui.screens

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.fragment.app.FragmentActivity
import com.mediaarchiver.security.BiometricAuthHelper
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloDialog
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
import com.mediaarchiver.ui.designsystem.veloGoldSweep
import com.mediaarchiver.ui.theme.LocalLocalizedContext

private tailrec fun Context.findPremiumFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findPremiumFragmentActivity()
    else -> null
}

/** Two-column comparison (Free vs shiny animated gold Premium) kept consistent before & after activation. */
@Composable
internal fun PlanComparison(ar: Boolean) {
    val rows = listOf(
        (if (ar) "تحميل بلا إعلانات أو حد يومي" else "No ads or daily limit") to true,
        (if (ar) "مكتبة منظمة" else "Organized library") to true,
        (if (ar) "خزنة سرية مشفّرة" else "Encrypted Secret Vault") to true,
        (if (ar) "أقصى اتصالات للتحميل" else "Maximum download connections") to false,
        (if (ar) "استوديو Velo للتحويل والقص" else "Velo Studio tools") to false,
        (if (ar) "استقبال وإرسال مع الكمبيوتر" else "Share with your computer") to false,
        (if (ar) "قواعد الأتمتة" else "Automation rules") to false,
        (if (ar) "المزامنة السحابية" else "Cloud sync") to false,
        (if (ar) "رمز مموّه للخزنة السرية" else "Secret Vault decoy PIN") to false,
        (if (ar) "الشعار الذهبي اللامع" else "Shiny Gold logo") to false
    )
    val colors = VeloDS.colors
    val primary = colors.textPrimary
    val goldBorder = Brush.linearGradient(listOf(Color(0xFF8A5A00), Color(0xFFFFF0A8), Color(0xFFD99A16)))
    val premiumInk = Color(0xFF3A1E00)
    val tableShape = RoundedCornerShape(18.dp)
    val premiumColWidth = 94.dp
    val freeColWidth = 62.dp
    val cardLipColor = if (colors.isDark) Color(0xFF0A1220) else Color(0xFFCBD5E1)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(tableShape)
            .background(cardLipColor)
            .padding(bottom = 3.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(tableShape)
                .background(colors.surface)
                .border(1.5.dp, colors.hairline, tableShape)
        ) {
            // Single unified shiny gold block spanning Header + ALL rows as ONE continuous sweep
            Row(
                modifier = Modifier.matchParentSize(),
                horizontalArrangement = Arrangement.End
            ) {
                Box(
                    modifier = Modifier
                        .width(premiumColWidth)
                        .fillMaxHeight()
                        .veloGoldSweep(cornerRadius = 0.dp)
                        .border(
                            width = 1.dp,
                            brush = goldBorder,
                            shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp)
                        )
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                // Header row (Feature & Free have surfaceLow; Premium cell is transparent over unified sweep)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(colors.surfaceLow)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = if (ar) "الميزة" else "Feature",
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.4.em),
                            color = colors.textSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(freeColWidth)
                            .fillMaxHeight()
                            .background(colors.surfaceLow)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (ar) "مجاني" else "Free",
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold, lineHeight = 1.4.em),
                            color = primary,
                            textAlign = TextAlign.Center
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(premiumColWidth)
                            .fillMaxHeight()
                            .padding(horizontal = 6.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            VeloProCrownBadge(size = 15.dp)
                            Text(
                                text = "Premium",
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold, lineHeight = 1.35.em),
                                color = premiumInk,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Feature rows — Premium cells stay transparent so the ONE gold sweep passes uniformly across the whole block
                rows.forEachIndexed { idx, (label, freeSupported) ->
                    val dividerColor = colors.hairline.copy(alpha = 0.6f)
                    val goldDividerColor = Color(0xFF8A5A00).copy(alpha = if (idx == 0) 0.34f else 0.18f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .background(dividerColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(freeColWidth)
                                .fillMaxHeight()
                                .background(dividerColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(premiumColWidth)
                                .fillMaxHeight()
                                .background(goldDividerColor)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .heightIn(min = 38.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Medium, lineHeight = 1.4.em),
                            color = primary,
                            maxLines = 2,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                        Box(
                            modifier = Modifier
                                .width(freeColWidth)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (freeSupported) "✓" else "✗",
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.ExtraBold),
                                color = if (freeSupported) VeloDS.states.success else VeloDS.states.error,
                                textAlign = TextAlign.Center
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(premiumColWidth)
                                .fillMaxHeight(),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "✓",
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.ExtraBold),
                                color = premiumInk,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Permanent warning first, then passkey / biometrics / device lock verification before permanently revoking. */
@Composable
internal fun CancelPremiumDialog(onVerified: () -> Unit, onMessage: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val ar = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == Activity.RESULT_OK) onVerified() else onClose()
    }

    @Suppress("DEPRECATION")
    fun verify() {
        val fragmentActivity = context.findPremiumFragmentActivity()
        if (fragmentActivity != null && BiometricAuthHelper.isAvailable(fragmentActivity)) {
            BiometricAuthHelper.authenticate(
                activity = fragmentActivity,
                title = if (ar) "تأكيد الإلغاء الدائم" else "Confirm permanent cancellation",
                subtitle = if (ar) "تحقق بالبصمة أو رمز المرور أو قفل الجهاز" else "Verify with passkey, biometrics, or screen lock",
                negativeText = if (ar) "إلغاء" else "Cancel",
                onSuccess = { onVerified() },
                onError = { err ->
                    onMessage(err)
                    onClose()
                }
            )
            return
        }
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val intent = keyguard.createConfirmDeviceCredentialIntent(
            if (ar) "تأكيد الإلغاء الدائم" else "Confirm permanent cancellation",
            if (ar) "أثبت أنك صاحب الجهاز" else "Verify it is you"
        )
        if (intent == null) {
            onMessage(if (ar) "فعّل قفل الشاشة أولاً" else "Set a screen lock first")
            onClose()
        } else {
            launcher.launch(intent)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        VeloDialog(
            visible = true,
            onDismiss = onClose,
            title = if (ar) "إلغاء Premium نهائياً؟" else "Cancel Premium permanently?",
            confirmLabel = if (ar) "تحقق وإلغاء نهائي" else "Verify & Cancel Forever",
            dismissLabel = if (ar) "الاحتفاظ به" else "Keep Premium",
            destructive = true,
            onConfirm = { verify() }
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (ar) {
                        "لا يمكن التراجع عن هذا الإجراء. سيتم إبطال التفعيل نهائياً على هذا الجهاز، ولن يعمل كود التفعيل نفسه مرة أخرى."
                    } else {
                        "This is permanent and cannot be undone. Premium access will be revoked on this device and this activation code can never be reused."
                    },
                    style = VeloDS.type.body.copy(lineHeight = 1.45.em),
                    color = VeloDS.colors.textPrimary
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(VeloDS.colors.dangerSoft)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = VeloIcons.Privacy,
                        contentDescription = null,
                        tint = VeloDS.colors.danger,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (ar) {
                            "يتطلب التحقق بالبصمة أو رمز الجهاز لإتمام الإلغاء الدائم."
                        } else {
                            "Requires passkey, biometrics, or device lock confirmation."
                        },
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold, lineHeight = 1.4.em),
                        color = VeloDS.colors.danger
                    )
                }
            }
        }
    }
}
