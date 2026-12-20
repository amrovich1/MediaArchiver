package com.mediaarchiver.ui.screens

import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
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
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.mediaarchiver.ui.designsystem.VeloMotion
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
                                "بدون إعلانات • الإصدار المجاني كامل ومفتوح دائماً"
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
                            maxLines = 3,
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

            // Identity comparison: Free vs Premium side by side.
            // Free = green checks; Premium features = GOLD text/icons only.
            VeloBentoCard(
                tone = VeloCardTone.Low,
                cornerRadius = VeloRadii.lg,
                neonBorder = false,
                contentPadding = PaddingValues(VeloSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = if (isArabic) "المجاني" else "Free",
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold),
                        color = VeloDS.states.success,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Velo Premium",
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.ExtraBold),
                        color = premiumTextColor,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(VeloSpacing.xs))
                val comparisonRows: List<Pair<String, String>> = if (isArabic) listOf(
                    "تحميل سريع بلا حدود يومية وبدون إعلانات" to "تسريع حتى 16 جزءاً + دمج الواي فاي والبيانات",
                    "المكتبة والبحث والتنظيم الأساسي" to "استوديو التحويل: ضغط الفيديو واستخراج الصوت",
                    "متصفح Velo الأساسي" to "مانع إعلانات المتصفح + الإرسال من الكمبيوتر + البث DLNA",
                    "اللوجو التركواز" to "لوجو Velo الذهبي اللامع + أيقونة ذهبية",
                    "التنظيم اليدوي للملفات" to "وصفات أتمتة + WebDAV/Nextcloud + رمز تمويه الخزنة"
                ) else listOf(
                    "Fast downloads, no daily limits, zero ads" to "Up to 16 segments & Wi-Fi + Cellular Bonding",
                    "Full Library, search & basic organizing" to "Conversion Studio: compress video, extract audio",
                    "Basic Velo Browser" to "Browser AdBlock + Send-from-PC + DLNA Cast",
                    "Turquoise Velo logo" to "Shiny Gold Velo logo + gold launcher icon",
                    "Manual file organizing" to "Automation Recipes + WebDAV/Nextcloud + Decoy PIN Vault"
                )
                comparisonRows.forEachIndexed { index, (freeLine, premiumLine) ->
                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .height(0.75.dp)
                                .background(colors.hairline.copy(alpha = 0.6f))
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.weight(1f).padding(end = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = VeloDS.states.success,
                                modifier = Modifier.size(16.dp).padding(top = 1.dp)
                            )
                            Text(
                                text = freeLine,
                                style = VeloDS.type.caption,
                                color = colors.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.weight(1f).padding(start = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = premiumTextColor,
                                modifier = Modifier.size(16.dp).padding(top = 1.dp)
                            )
                            Text(
                                text = premiumLine,
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = premiumTextColor,
                                modifier = Modifier.weight(1f)
                            )
                        }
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
                val pressed by interaction.collectIsPressedAsState()
                val reduceMotion = VeloDS.reduceMotion
                val planLip = if (selected) 3.5.dp else 2.5.dp
                val planOffsetY by animateDpAsState(
                    targetValue = if (pressed && !reduceMotion) planLip else 0.dp,
                    animationSpec = VeloMotion.bouncySpring(reduceMotion),
                    label = "plan_card_y"
                )
                val planLipColor = when {
                    selected -> Color(0xFFB45309)
                    isYearlyHighlight -> Color(0xFFD99A16).copy(alpha = 0.65f)
                    colors.isDark -> Color(0xFF0E1626)
                    else -> Color(0xFFE2E8F0)
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(planLipColor)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton
                        ) { selectedPlan = plan }
                        .padding(bottom = planLip)
                        .testTag("pro_plan_card_${plan.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset(y = planOffsetY)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) premiumPalette.soft(colors.isDark) else colors.surface)
                            .border(
                                width = if (selected || isYearlyHighlight) 2.dp else 1.5.dp,
                                color = when {
                                    selected -> Color(0xFFF59E0B)
                                    isYearlyHighlight -> Color(0xFFE3A81C).copy(alpha = 0.72f)
                                    else -> colors.hairline
                                },
                                shape = RoundedCornerShape(18.dp)
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp)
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
                                    color = if (selected) premiumTextColor else colors.textPrimary,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isYearlyHighlight) {
                                    // Identity: shiny gold TEXT only, no badge fill.
                                    val shineTransition = rememberInfiniteTransition(label = "best_value_shine")
                                    val shineX by shineTransition.animateFloat(
                                        initialValue = -120f,
                                        targetValue = 240f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(durationMillis = 4800, easing = LinearEasing),
                                            repeatMode = RepeatMode.Restart
                                        ),
                                        label = "best_value_shine_x"
                                    )
                                    Text(
                                        text = if (isArabic) "الأوفر" else "BEST VALUE",
                                        style = VeloDS.type.caption.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    Color(0xFF9A6F05), Color(0xFFD99A16),
                                                    Color(0xFFFFF0A8), Color(0xFFD99A16),
                                                    Color(0xFF9A6F05)
                                                ),
                                                start = Offset(shineX - 120f, 0f),
                                                end = Offset(shineX + 120f, 40f)
                                            )
                                        ),
                                        maxLines = 1,
                                        softWrap = false
                                    )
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
                                color = colors.textSecondary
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
            }

            if (supportsPlayBilling) {
                val ctaInteraction = remember { MutableInteractionSource() }
                val ctaPressed by ctaInteraction.collectIsPressedAsState()
                val ctaLip = 4.dp
                val ctaOffsetY by animateDpAsState(
                    targetValue = if (ctaPressed && !VeloDS.reduceMotion) ctaLip else 0.dp,
                    animationSpec = VeloMotion.bouncySpring(VeloDS.reduceMotion),
                    label = "paywall_cta_y"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(VeloRadii.md))
                        .background(Color(0xFF6B3F00))
                        .clickable(
                            interactionSource = ctaInteraction,
                            indication = null,
                            role = Role.Button
                        ) { if (!entitlement.isProActive) onPurchasePlan(selectedPlan) }
                        .padding(bottom = ctaLip)
                        .testTag("pro_subscribe_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .offset(y = ctaOffsetY)
                            .clip(RoundedCornerShape(VeloRadii.md))
                            .veloGoldSweep(cornerRadius = VeloRadii.md)
                            .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                entitlement.isProActive ->
                                    if (isArabic) "اشتراك Premium مفعّل" else "Premium is active"
                                selectedPlan == ProPlanId.LIFETIME ->
                                    if (isArabic) "اشترِ مدى الحياة • ${selectedPlan.egpLabel}" else "Buy Lifetime • ${selectedPlan.egpLabel}"
                                else ->
                                    if (isArabic) "اشترك الآن • ${selectedPlan.egpLabel}" else "Subscribe now • ${selectedPlan.egpLabel}"
                            },
                            style = VeloDS.type.body.copy(fontWeight = FontWeight.Bold),
                            color = premiumPalette.onPrimary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
                        placeholder = if (isArabic) "الصق كود التفعيل هنا" else "Paste your activation code",
                        numeric = false,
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
                                text = if (isArabic) "تم التحقق من الكود — جاهز للتفعيل" else "Code Verified — Ready to activate",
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
