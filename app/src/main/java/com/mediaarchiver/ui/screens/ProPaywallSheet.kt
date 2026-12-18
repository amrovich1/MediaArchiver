package com.mediaarchiver.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mediaarchiver.R
import com.mediaarchiver.monetization.CodeRedeemOutcome
import com.mediaarchiver.monetization.CodeRejectReason
import com.mediaarchiver.monetization.CodeVerifyResult
import com.mediaarchiver.monetization.EntitlementCodeVerifier
import com.mediaarchiver.monetization.EntitlementSource
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.monetization.ProPlanId
import com.mediaarchiver.monetization.ProProductUi
import com.mediaarchiver.monetization.VerifiedEntitlementPayload
import com.mediaarchiver.ui.designsystem.VeloAssetSlots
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
import com.mediaarchiver.ui.designsystem.veloGoldSweep
import com.mediaarchiver.ui.designsystem.veloPressScale
import com.mediaarchiver.ui.theme.LocalLocalizedContext
import com.mediaarchiver.ui.theme.str
import java.text.DateFormat
import java.util.Date

@Composable
fun ProPaywallSheet(
    visible: Boolean,
    embedded: Boolean = false,
    entitlement: ProEntitlementState,
    products: List<ProProductUi>,
    supportsPlayBilling: Boolean,
    onPurchasePlan: (ProPlanId) -> Unit,
    onRestorePurchases: () -> Unit,
    onOpenPlayPromo: () -> Unit,
    onRedeemSignedCode: (String) -> CodeRedeemOutcome,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    initialFocusRedeem: Boolean = false
) {
    val colors = VeloDS.colors
    val premiumPalette = VeloDS.sections.premium
    val premiumTextColor = premiumPalette.labelColor(colors.isDark)
    val isArabic = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val context = LocalContext.current
    var selectedPlan by remember(visible) { mutableStateOf(ProPlanId.YEARLY) }
    var codeDraft by remember(visible) { mutableStateOf("") }
    var previewPayload by remember(visible) { mutableStateOf<VerifiedEntitlementPayload?>(null) }
    var previewError by remember(visible) { mutableStateOf<String?>(null) }
    val paywallScroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(visible, initialFocusRedeem) {
        if (visible && initialFocusRedeem) paywallScroll.animateScrollTo(paywallScroll.maxValue)
    }

    val content: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (embedded) Modifier.padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm) else Modifier.heightIn(max = 600.dp))
                .verticalScroll(paywallScroll),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            // Solid pure-gold hero header with animated directional sheen (zero grey edge)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .veloGoldSweep(cornerRadius = 24.dp)
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                ) {
                    VeloAssetSlots.PremiumCrown(size = 34.dp, tint = premiumPalette.onPrimary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Velo Premium",
                            style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                            color = premiumPalette.onPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (entitlement.source == EntitlementSource.OWNER_LIFETIME) {
                                if (isArabic) "نسخة المالك الكاملة — كل المميزات مفتوحة"
                                else "Owner Full Edition — All tools unlocked"
                            } else if (isArabic) {
                                "بدون إعلانات • المجاني دايماً كامل ومفتوح"
                            } else {
                                "Ad-free forever • Generous free tier stays unlocked"
                            },
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Medium),
                            color = premiumPalette.onPrimary.copy(alpha = 0.88f),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (entitlement.isProActive) {
                VeloBentoCard(
                    tone = VeloCardTone.Elevated,
                    cornerRadius = VeloRadii.lg,
                    neonBorder = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, premiumPalette.primary.copy(alpha = 0.65f), RoundedCornerShape(VeloRadii.lg))
                        .testTag("pro_active_banner")
                ) {
                    val expiryText = when {
                        entitlement.source == EntitlementSource.OWNER_LIFETIME ->
                            if (isArabic) "مفعّل مدى الحياة (نسخة المالك)" else "Owner Lifetime Active"
                        entitlement.isLifetime ->
                            if (isArabic) "مفعّل مدى الحياة" else "Lifetime Active"
                        else -> {
                            val date = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(entitlement.expiresAtMs))
                            if (isArabic) "صالح حتى $date" else "Active until $date"
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(VeloDS.states.success.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = VeloDS.states.success,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = if (isArabic) "Velo Premium مفعّل" else "Velo Premium Active",
                            style = VeloDS.type.title,
                            color = VeloDS.states.success,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = expiryText,
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                        color = premiumTextColor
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
                    color = premiumTextColor
                )
            }

            // Comparison card: Free tier in GREEN, Premium features in GOLD (no green for paid perks!)
            VeloBentoCard(
                tone = VeloCardTone.Low,
                cornerRadius = VeloRadii.lg,
                neonBorder = false,
                contentPadding = PaddingValues(VeloSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isArabic) "المجاني (مفتوح دائماً)" else "Free (Always included)",
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = VeloDS.states.success
                )
                val freeRows = if (isArabic) listOf(
                    "تحميل سريع بلا حدود يومية وبدون إعلانات",
                    "المكتبة والبحث والتنظيم الأساسي واللوجو التركواز"
                ) else listOf(
                    "Fast downloads with no daily limits & zero ads",
                    "Full Library, search, playlists & Turquoise Velo logo"
                )
                freeRows.forEach { line ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = VeloDS.states.success,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = line,
                            style = VeloDS.type.caption,
                            color = colors.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(0.75.dp)
                        .background(colors.hairline.copy(alpha = 0.7f))
                )
                Spacer(modifier = Modifier.height(VeloSpacing.xs))

                Text(
                    text = if (isArabic) "مميزات Velo Premium" else "Velo Premium Features",
                    style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                    color = premiumTextColor
                )
                val proPerks = if (isArabic) listOf(
                    "لوجو Velo الذهبي اللامع داخل التطبيق وأيقونة ذهبية على الموبايل",
                    "تسريع متعدد الاتصالات حتى 16 جزءاً + دمج الواي فاي والبيانات",
                    "استوديو التحويل (ضغط الفيديو واستخراج الصوت)",
                    "مانع إعلانات المتصفح + الإرسال من الكمبيوتر + البث للشاشة (DLNA)",
                    "وصفات أتمتة ذكية + مزامنة WebDAV/Nextcloud + رمز تمويه الخزنة"
                ) else listOf(
                    "Shiny Gold Velo logo in-app + static gold launcher icon",
                    "Up to 16 dynamic segments & Wi-Fi + Cellular Bonding",
                    "Built-in Media3 Conversion Studio & WebDAV/Nextcloud Sync",
                    "Browser AdBlock Filter, Send-from-PC LAN Portal & DLNA Cast",
                    "Smart Automation Recipes & Decoy PIN Vault protection"
                )
                proPerks.forEach { line ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = premiumTextColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = line,
                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                            color = premiumTextColor
                        )
                    }
                }
            }

            // Plan cards — all 4 plans visible, exact EGP prices preserved (19 / 49 / 299 / 599)
            products.forEach { item ->
                val plan = item.plan
                val selected = selectedPlan == plan
                val isYearlyHighlight = plan == ProPlanId.YEARLY
                val title = when (plan) {
                    ProPlanId.WEEKLY -> if (isArabic) "أسبوعي" else "Weekly"
                    ProPlanId.MONTHLY -> if (isArabic) "شهري" else "Monthly"
                    ProPlanId.YEARLY -> if (isArabic) "سنوي" else "Yearly"
                    ProPlanId.LIFETIME -> if (isArabic) "مدى الحياة" else "Lifetime"
                }
                val interaction = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .veloPressScale(interaction, pressedScale = 0.985f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isYearlyHighlight) androidx.compose.ui.graphics.Color(0xFFFFFBEB) else if (selected) premiumPalette.soft(colors.isDark) else colors.surface)
                        .border(
                            width = 1.5.dp,
                            color = if (isYearlyHighlight || selected) androidx.compose.ui.graphics.Color(0xFFF59E0B) else androidx.compose.ui.graphics.Color(0xFFFDE68A),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton
                        ) { selectedPlan = plan }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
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
                                    color = if (isYearlyHighlight) androidx.compose.ui.graphics.Color(0xFF451A03) else if (selected) premiumTextColor else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isYearlyHighlight) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(VeloRadii.pill))
                                            .background(premiumPalette.gradient())
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isArabic) "الأوفر" else "BEST VALUE",
                                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                            color = premiumPalette.onPrimary,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                            Text(
                                text = when (plan) {
                                    ProPlanId.WEEKLY -> if (isArabic) "تجربة أسبوع كامل" else "A full week"
                                    ProPlanId.MONTHLY -> if (isArabic) "شهر كامل" else "A full month"
                                    ProPlanId.YEARLY -> if (isArabic) "سنة كاملة بأقل سعر" else "A full year, lowest price"
                                    ProPlanId.LIFETIME -> if (isArabic) "مرة واحدة، للأبد" else "Once, forever"
                                },
                                style = VeloDS.type.caption,
                                color = if (isYearlyHighlight) androidx.compose.ui.graphics.Color(0xFF92400E) else colors.textSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (item.isAvailableFromStore) item.formattedPrice else plan.egpLabel,
                            style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                            color = androidx.compose.ui.graphics.Color(0xFFB45309),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            if (supportsPlayBilling) {
                val ctaInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .veloPressScale(ctaInteraction)
                        .clip(RoundedCornerShape(VeloRadii.md))
                        .veloGoldSweep(cornerRadius = VeloRadii.md)
                        .clickable(
                            interactionSource = ctaInteraction,
                            indication = null,
                            role = Role.Button
                        ) { if (!entitlement.isProActive) onPurchasePlan(selectedPlan) }
                        .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm)
                        .testTag("pro_subscribe_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when {
                            entitlement.isProActive ->
                                if (isArabic) "Premium شغال عندك" else "Premium is active"
                            selectedPlan == ProPlanId.LIFETIME ->
                                if (isArabic) "اشتري مدى الحياة • ${selectedPlan.egpLabel}" else "Buy Lifetime • ${selectedPlan.egpLabel}"
                            else ->
                                if (isArabic) "اشترك دلوقتي • ${selectedPlan.egpLabel}" else "Subscribe now • ${selectedPlan.egpLabel}"
                        },
                        style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
                        color = premiumPalette.onPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                ) {
                    VeloButton(
                        text = if (isArabic) "استعادة المشتريات" else "Restore Purchases",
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
                        text = if (isArabic) "كود خصم Play" else "Play Promo",
                        variant = VeloButtonVariant.Ghost,
                        onClick = onOpenPlayPromo,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pro_play_promo_button")
                    )
                }
            } else {
                // Full flavor: step-by-step signed ECDSA P-256 code redemption with Paste + Verify + Preview
                VeloBentoCard(
                    tone = VeloCardTone.Default,
                    cornerRadius = VeloRadii.lg,
                    neonBorder = false,
                    contentPadding = PaddingValues(VeloSpacing.sm),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, premiumPalette.primary.copy(alpha = 0.45f), RoundedCornerShape(VeloRadii.lg))
                ) {
                    Text(
                        text = if (isArabic) "تفعيل بكود Velo الموقّع" else "Redeem Signed Code",
                        style = VeloDS.type.title,
                        color = premiumTextColor
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    VeloTextField(
                        value = codeDraft,
                        onValueChange = {
                            codeDraft = it
                            previewPayload = null
                            previewError = null
                        },
                        placeholder = "VELO1.eyJpZCI...",
                        numeric = true,
                        trailingContent = {
                            val pasteInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .veloPressScale(pasteInteraction)
                                    .clip(RoundedCornerShape(VeloRadii.sm))
                                    .clickable(
                                        interactionSource = pasteInteraction,
                                        indication = null,
                                        role = Role.Button
                                    ) {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        val clipText = cm?.primaryClip?.takeIf { it.itemCount > 0 }
                                            ?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
                                        if (clipText.isBlank()) {
                                            onShowMessage(if (isArabic) "الحافظة فارغة" else "Clipboard is empty")
                                        } else {
                                            codeDraft = clipText
                                            previewPayload = null
                                            previewError = null
                                        }
                                    }
                                    .padding(6.dp)
                                    .testTag("pro_code_paste_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = if (isArabic) "لصق الكود" else "Paste code",
                                    tint = premiumTextColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pro_code_input")
                    )

                    if (!previewError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = previewError!!,
                            style = VeloDS.type.caption,
                            color = VeloDS.states.error
                        )
                    }

                    previewPayload?.let { payload ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(VeloRadii.md))
                                .background(VeloDS.states.success.copy(alpha = 0.12f))
                                .border(1.dp, VeloDS.states.success.copy(alpha = 0.4f), RoundedCornerShape(VeloRadii.md))
                                .padding(VeloSpacing.sm)
                        ) {
                            Text(
                                text = if (isArabic) "✓ تم التحقق من الكود — جاهز للتفعيل" else "✓ Code Verified — Ready to activate",
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                                color = VeloDS.states.success
                            )
                            val detail = if (payload.discountPct >= 100) {
                                if (payload.durationDays == 0) {
                                    if (isArabic) "النوع: فتح مدى الحياة (100%)" else "Benefit: Lifetime unlock (100%)"
                                } else {
                                    if (isArabic) "النوع: فتح كامل لمدة ${payload.durationDays} يوماً" else "Benefit: Full Pro for ${payload.durationDays} days"
                                }
                            } else {
                                if (isArabic) "النوع: خصم ${payload.discountPct}%" else "Benefit: ${payload.discountPct}% discount"
                            }
                            Text(
                                text = detail,
                                style = VeloDS.type.caption,
                                color = colors.textPrimary
                            )
                            if (payload.note.isNotBlank()) {
                                Text(
                                    text = payload.note,
                                    style = VeloDS.type.caption,
                                    color = colors.textSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(VeloSpacing.xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
                        VeloButton(
                            text = if (isArabic) "تحقق من الكود" else "Verify",
                            variant = VeloButtonVariant.Secondary,
                            onClick = {
                                when (val result = EntitlementCodeVerifier.verify(codeDraft)) {
                                    is CodeVerifyResult.Valid -> {
                                        previewPayload = result.payload
                                        previewError = null
                                    }
                                    is CodeVerifyResult.Invalid -> {
                                        previewPayload = null
                                        previewError = reasonMessage(result.reason, isArabic)
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pro_verify_code_button")
                        )
                        VeloButton(
                            text = if (isArabic) "تأكيد وتفعيل" else "Confirm",
                            leadingIcon = VeloIcons.Check,
                            variant = VeloButtonVariant.Primary,
                            onClick = {
                                val outcome = onRedeemSignedCode(codeDraft)
                                val msg = when (outcome) {
                                    is CodeRedeemOutcome.UnlockedPro -> if (isArabic) {
                                        if (outcome.days == 0) "تم تفعيل Velo Premium مدى الحياة!"
                                        else "تم تفعيل Velo Premium لمدة ${outcome.days} يوماً!"
                                    } else {
                                        if (outcome.days == 0) "Velo Premium Lifetime unlocked!"
                                        else "Velo Premium unlocked for ${outcome.days} days!"
                                    }
                                    is CodeRedeemOutcome.DiscountApplied -> if (isArabic) {
                                        "تم تفعيل كود خصم ${outcome.discountPct}%!"
                                    } else {
                                        "${outcome.discountPct}% discount coupon activated!"
                                    }
                                    is CodeRedeemOutcome.Rejected -> reasonMessage(outcome.reason, isArabic)
                                }
                                onShowMessage(msg)
                                if (outcome is CodeRedeemOutcome.UnlockedPro || outcome is CodeRedeemOutcome.DiscountApplied) {
                                    codeDraft = ""
                                    previewPayload = null
                                    previewError = null
                                } else if (outcome is CodeRedeemOutcome.Rejected) {
                                    previewError = msg
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("pro_redeem_code_button")
                        )
                    }
                }
            }

            if (entitlement.billingStatusMessage.isNotBlank()) {
                Text(
                    text = entitlement.billingStatusMessage,
                    style = VeloDS.type.caption,
                    color = colors.warning
                )
            }

            if (!embedded) {
                VeloButton(
                    text = str(R.string.action_close),
                    variant = VeloButtonVariant.Ghost,
                    fillWidth = true,
                    onClick = onDismiss
                )
            }
        }
    }
    if (embedded) {
        if (visible) content()
    } else {
        VeloBottomSheet(visible = visible, onDismiss = onDismiss) { content() }
    }
}

private fun reasonMessage(reason: CodeRejectReason, isArabic: Boolean): String = when (reason) {
    CodeRejectReason.EMPTY -> if (isArabic) "أدخل الكود أولاً" else "Enter a code first"
    CodeRejectReason.INVALID_SIGNATURE -> if (isArabic) "توقيع الكود غير صالح" else "Invalid code signature"
    CodeRejectReason.EXPIRED -> if (isArabic) "انتهت صلاحية هذا الكود" else "Code has expired"
    CodeRejectReason.ALREADY_REDEEMED -> if (isArabic) "تم استخدام هذا الكود مسبقاً" else "Code already redeemed"
    CodeRejectReason.MALFORMED -> if (isArabic) "صيغة الكود غير صحيحة" else "Malformed entitlement code"
    CodeRejectReason.UNSUPPORTED_FOR_FLAVOR -> if (isArabic) "استخدم كود خصم Play" else "Use Play Promo Code"
}
