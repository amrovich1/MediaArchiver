package com.mediaarchiver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.monetization.CodeRedeemOutcome
import com.mediaarchiver.monetization.CodeRejectReason
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.monetization.ProPlanId
import com.mediaarchiver.monetization.ProProductUi
import com.mediaarchiver.ui.designsystem.VeloBentoCard
import com.mediaarchiver.ui.designsystem.VeloBottomSheet
import com.mediaarchiver.ui.designsystem.VeloButton
import com.mediaarchiver.ui.designsystem.VeloButtonVariant
import com.mediaarchiver.ui.designsystem.VeloCardTone
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloRadii
import com.mediaarchiver.ui.designsystem.VeloSpacing
import com.mediaarchiver.ui.designsystem.VeloTextField
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import java.text.DateFormat
import java.util.Date

@Composable
fun ProPaywallSheet(
    visible: Boolean,
    entitlement: ProEntitlementState,
    products: List<ProProductUi>,
    supportsPlayBilling: Boolean,
    onPurchasePlan: (ProPlanId) -> Unit,
    onRestorePurchases: () -> Unit,
    onOpenPlayPromo: () -> Unit,
    onRedeemSignedCode: (String) -> CodeRedeemOutcome,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = VeloDS.colors
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val context = LocalContext.current
    var selectedPlan by remember(visible) { mutableStateOf(ProPlanId.MONTHLY) }
    var codeDraft by remember(visible) { mutableStateOf("") }

    VeloBottomSheet(
        visible = visible,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = VeloIcons.Bolt,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(24.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isArabic) "Velo Pro — راحة كاملة وقوة قصوى" else "Velo Pro — Power & Convenience",
                        style = VeloDS.type.headline,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "النسخة المجانية ستبقى دائماً بلا إعلانات وبلا حدود تحميل يومية."
                        } else {
                            "Free tier stays ad-free with unlimited basic downloads forever."
                        },
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                }
            }

            if (entitlement.isProActive) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.md,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pro_active_banner")
                ) {
                    val expiryText = if (entitlement.isLifetime) {
                        if (isArabic) "مفعّل مدى الحياة" else "Lifetime Active"
                    } else {
                        val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entitlement.expiresAtMs))
                        if (isArabic) "صالح حتى $date" else "Active until $date"
                    }
                    Text(
                        text = if (isArabic) "✓ اشتراك Velo Pro مفعّل الآن" else "✓ Velo Pro is Active",
                        style = VeloDS.type.title,
                        color = colors.success
                    )
                    Text(
                        text = "$expiryText • ${entitlement.source.name}",
                        style = VeloDS.type.monoTabular,
                        color = colors.textSecondary
                    )
                }
            } else if (entitlement.isPendingPurchase) {
                Text(
                    text = if (isArabic) "جاري تأكيد عملية الشراء مع Google Play..." else "Purchase pending confirmation...",
                    style = VeloDS.type.caption,
                    color = colors.warning
                )
            } else if (entitlement.discountPct in 1..99) {
                Text(
                    text = if (isArabic) {
                        "تم تطبيق خصم ${entitlement.discountPct}% على حسابك."
                    } else {
                        "${entitlement.discountPct}% promo discount applied to your account."
                    },
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }

            // Pro perks highlight card
            VeloBentoCard(
                tone = VeloCardTone.Low,
                contentPadding = PaddingValues(VeloSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                val perks = if (isArabic) listOf(
                    "• تسريع متعدد الاتصالات حتى 16 جزءاً + دمج الواي فاي والبيانات",
                    "• استوديو التحويل (ضغط الفيديو واستخراج الصوت)",
                    "• مانع إعلانات المتصفح + إرسال من الكمبيوتر + البث للشاشة (DLNA)",
                    "• وصفات أتمتة ذكية + مزامنة WebDAV/Nextcloud + رمز تمويه الخزنة"
                ) else listOf(
                    "• Up to 16 dynamic work-stealing segments & Wi-Fi + Cellular Bonding",
                    "• Built-in Conversion Studio & automated WebDAV/Nextcloud Sync",
                    "• Browser AdBlock Filter, Send-from-PC Wi-Fi Portal & DLNA TV Cast",
                    "• Smart Automation Recipes & Decoy PIN Vault protection"
                )
                perks.forEach { line ->
                    Text(
                        text = line,
                        style = VeloDS.type.caption,
                        color = colors.textPrimary
                    )
                }
            }

            // Plan cards (Play Billing pricing + regional equivalents)
            products.forEach { item ->
                val plan = item.plan
                val selected = selectedPlan == plan
                val title = when (plan) {
                    ProPlanId.WEEKLY -> if (isArabic) "أسبوعي" else "Weekly"
                    ProPlanId.MONTHLY -> if (isArabic) "شهري (الأكثر اختياراً)" else "Monthly (Best Value)"
                    ProPlanId.YEARLY -> if (isArabic) "سنوي" else "Yearly"
                    ProPlanId.LIFETIME -> if (isArabic) "مدى الحياة — دفعة واحدة" else "Lifetime — One-time"
                }
                val regionalSub = "${plan.egpLabel} • ${plan.sarLabel} • ${plan.usdLabel}"
                val offerBadge = if (isArabic) item.offerBadgeAr else item.offerBadgeEn

                VeloBentoCard(
                    tone = if (selected) VeloCardTone.Elevated else VeloCardTone.Default,
                    contentPadding = PaddingValues(VeloSpacing.sm),
                    onClick = { selectedPlan = plan },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (selected) Modifier.border(
                                1.5.dp,
                                colors.accent,
                                RoundedCornerShape(VeloRadii.lg)
                            ) else Modifier
                        )
                        .testTag("pro_plan_card_${plan.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = VeloDS.type.title,
                                    color = if (selected) colors.accent else colors.textPrimary
                                )
                                if (plan.isBestValue) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(VeloRadii.pill))
                                            .background(colors.accentSoft)
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isArabic) "الأفضل قيمة" else "BEST VALUE",
                                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                            color = colors.accent
                                        )
                                    }
                                }
                            }
                            Text(
                                text = offerBadge,
                                style = VeloDS.type.caption,
                                color = colors.textSecondary
                            )
                            Text(
                                text = regionalSub,
                                style = VeloDS.type.monoTabular,
                                color = colors.textMuted
                            )
                        }
                        Text(
                            text = if (item.isAvailableFromStore) item.formattedPrice else plan.egpLabel,
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                    }
                }
            }

            if (supportsPlayBilling) {
                VeloButton(
                    text = if (isArabic) "اشترك / افتح Velo Pro الآن" else "Continue with Google Play",
                    leadingIcon = VeloIcons.Bolt,
                    variant = VeloButtonVariant.Primary,
                    fillWidth = true,
                    onClick = { onPurchasePlan(selectedPlan) },
                    modifier = Modifier.testTag("pro_subscribe_button")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    VeloButton(
                        text = if (isArabic) "استعادة المشتريات" else "Restore",
                        variant = VeloButtonVariant.Secondary,
                        onClick = {
                            onRestorePurchases()
                            onShowMessage(if (isArabic) "جاري التحقق من مشتريات Google Play" else "Checking Google Play purchases")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pro_restore_button")
                    )
                    VeloButton(
                        text = if (isArabic) "كود ترويج Play" else "Play Promo Code",
                        variant = VeloButtonVariant.Ghost,
                        onClick = onOpenPlayPromo,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pro_play_promo_button")
                    )
                }
            } else {
                // Full flavor: Signed ECDSA P-256 Entitlement Code redemption
                VeloBentoCard(
                    tone = VeloCardTone.Default,
                    contentPadding = PaddingValues(VeloSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isArabic) "تفعيل بكود Velo الموقّع" else "Redeem Signed Entitlement Code",
                        style = VeloDS.type.title,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isArabic) {
                            "يدعم خصم 1%–100% أو فتح Pro لمدة مخصصة أو مدى الحياة بدون متجر Google Play."
                        } else {
                            "Supports signed offline codes (1%–100% discount, custom days or Lifetime)."
                        },
                        style = VeloDS.type.caption,
                        color = colors.textSecondary
                    )
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    VeloTextField(
                        value = codeDraft,
                        onValueChange = { codeDraft = it },
                        placeholder = "VELO1.eyJpZCI...",
                        numeric = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pro_code_input")
                    )
                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    VeloButton(
                        text = if (isArabic) "تفعيل الكود" else "Activate Code",
                        leadingIcon = VeloIcons.Check,
                        variant = VeloButtonVariant.Primary,
                        fillWidth = true,
                        onClick = {
                            val outcome = onRedeemSignedCode(codeDraft)
                            val msg = when (outcome) {
                                is CodeRedeemOutcome.UnlockedPro -> if (isArabic) {
                                    if (outcome.days == 0) "تم تفعيل Velo Pro مدى الحياة!"
                                    else "تم تفعيل Velo Pro لمدة ${outcome.days} يوماً!"
                                } else {
                                    if (outcome.days == 0) "Velo Pro Lifetime unlocked!"
                                    else "Velo Pro unlocked for ${outcome.days} days!"
                                }
                                is CodeRedeemOutcome.DiscountApplied -> if (isArabic) {
                                    "تم تفعيل كود خصم ${outcome.discountPct}%!"
                                } else {
                                    "${outcome.discountPct}% discount coupon activated!"
                                }
                                is CodeRedeemOutcome.Rejected -> when (outcome.reason) {
                                    CodeRejectReason.EMPTY -> if (isArabic) "أدخل الكود أولاً" else "Enter a code first"
                                    CodeRejectReason.INVALID_SIGNATURE -> if (isArabic) "توقيع الكود غير صالح" else "Invalid code signature"
                                    CodeRejectReason.EXPIRED -> if (isArabic) "انتهت صلاحية هذا الكود" else "Code has expired"
                                    CodeRejectReason.ALREADY_REDEEMED -> if (isArabic) "تم استخدام هذا الكود مسبقاً" else "Code already redeemed"
                                    CodeRejectReason.MALFORMED -> if (isArabic) "صيغة الكود غير صحيحة" else "Malformed entitlement code"
                                    CodeRejectReason.UNSUPPORTED_FOR_FLAVOR -> "Use Play Promo Code"
                                }
                            }
                            onShowMessage(msg)
                            if (outcome is CodeRedeemOutcome.UnlockedPro || outcome is CodeRedeemOutcome.DiscountApplied) {
                                codeDraft = ""
                            }
                        },
                        modifier = Modifier.testTag("pro_redeem_code_button")
                    )
                }
            }

            if (entitlement.billingStatusMessage.isNotBlank()) {
                Text(
                    text = entitlement.billingStatusMessage,
                    style = VeloDS.type.caption,
                    color = colors.warning
                )
            }

            VeloButton(
                text = str(R.string.action_close),
                variant = VeloButtonVariant.Ghost,
                fillWidth = true,
                onClick = onDismiss
            )
        }
    }
}
