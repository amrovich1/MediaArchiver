package com.mediaarchiver.ui.screens

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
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
import com.mediaarchiver.ui.designsystem.VeloCelebrationBurst
import com.mediaarchiver.ui.designsystem.VeloDS
import com.mediaarchiver.ui.designsystem.VeloIcons
import com.mediaarchiver.ui.designsystem.VeloMotion
import com.mediaarchiver.ui.designsystem.VeloProCrownBadge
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
    onClearEntitlement: () -> Unit = {},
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
    var showRedeemSheet by remember(visible) { mutableStateOf(false) }
    var payPlan by remember { mutableStateOf<ProPlanId?>(null) }
    payPlan?.let { plan ->
        ManualPaymentDialog(
            price = manualPrice(plan, entitlement.discountPct),
            discountPct = entitlement.discountPct,
            onHaveCode = { payPlan = null; showRedeemSheet = true },
            onClose = { payPlan = null }
        )
    }
    var codeDraft by remember(showRedeemSheet) { mutableStateOf("") }
    var previewPayload by remember(showRedeemSheet) { mutableStateOf<VerifiedEntitlementPayload?>(null) }
    var previewError by remember(showRedeemSheet) { mutableStateOf<String?>(null) }
    var celebrationTick by remember { mutableIntStateOf(0) }
    var wasProActive by remember { mutableStateOf(entitlement.isProActive) }
    val paywallScroll = rememberScrollState()

    LaunchedEffect(visible, initialFocusRedeem) {
        if (visible && initialFocusRedeem && !entitlement.isProActive) {
            showRedeemSheet = true
        }
    }

    // Celebrate with golden burst whenever Premium transitions from locked -> active
    LaunchedEffect(entitlement.isProActive) {
        if (entitlement.isProActive && !wasProActive) {
            celebrationTick++
        }
        wasProActive = entitlement.isProActive
    }

    val freeFeatures = if (isArabic) listOf(
        "تحميل سريع بدون حدود يومية وبدون إعلانات",
        "مكتبة منظمة وبحث فوري داخل كل قسم",
        "متصفح Velo الأساسي لتحميل الملفات المباشرة",
        "الأيقونة والشعار التركواز الكلاسيكي"
    ) else listOf(
        "Fast downloads, no daily limits, zero ads",
        "Organized Library with search per category",
        "Built-in Velo Browser for direct links",
        "Classic Turquoise Velo logo & theme"
    )

    val proFeatures = if (isArabic) listOf(
        "سرعة قصوى بدمج الواي فاي مع بيانات الهاتف",
        "استوديو تحويل متكامل (قص، ضغط، صوت، ترجمة، GIF)",
        "حظر إعلانات المتصفح + الإرسال من الكمبيوتر + البث",
        "شعار Velo الذهبي اللامع + خزنة برمز تمويه وأتمتة"
    ) else listOf(
        "Turbo speed with Wi-Fi + Mobile Data bonding",
        "Full Studio: convert, trim, compress, audio, subs & GIF",
        "Browser AdBlock + Send-from-PC + Cast to TV",
        "Shiny Gold Velo logo + Decoy PIN Vault & Recipes"
    )

    val content: @Composable () -> Unit = {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (embedded) {
                            Modifier.padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm)
                        } else {
                            Modifier.heightIn(max = 620.dp)
                        }
                    )
                    .verticalScroll(paywallScroll),
                verticalArrangement = Arrangement.spacedBy(VeloSpacing.md)
            ) {
                // Pure-gold hero banner with vivid 2s sweep inside 4s cycle
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .veloGoldSweep(cornerRadius = 24.dp)
                        .padding(horizontal = 20.dp, vertical = 18.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                    ) {
                        VeloAssetSlots.PremiumCrown(size = 36.dp, tint = premiumPalette.onPrimary)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Velo Premium",
                                style = VeloDS.type.headline.copy(fontWeight = FontWeight.Bold),
                                color = premiumPalette.onPrimary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (entitlement.isProActive) {
                                    if (isArabic) "جميع الميزات الاحترافية مفعّلة بالكامل"
                                    else "All pro features are currently unlocked"
                                } else if (isArabic) {
                                    "افتح كامل قوة التطبيق وتجربة أسرع بدون إعلانات"
                                } else {
                                    "Unlock every power tool with zero ads"
                                },
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = premiumPalette.onPrimary.copy(alpha = 0.90f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Active Status Banner + easy one-tap Revoke/Deactivate button
                if (entitlement.isProActive) {
                    val expiryText = when {
                        entitlement.source == EntitlementSource.OWNER_LIFETIME ->
                            if (isArabic) "مفعّل مدى الحياة (نسخة المالك)" else "Owner Lifetime Active"
                        entitlement.isLifetime ->
                            if (isArabic) "مفعّل مدى الحياة" else "Lifetime Active"
                        else -> {
                            val date = DateFormat.getDateInstance(DateFormat.MEDIUM)
                                .format(Date(entitlement.expiresAtMs))
                            if (isArabic) "صالح حتى $date" else "Active until $date"
                        }
                    }
                    VeloBentoCard(
                        tone = VeloCardTone.Elevated,
                        cornerRadius = VeloRadii.lg,
                        neonBorder = true,
                        neonColor = Color(0xFFE3A81C),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pro_active_banner")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(VeloDS.states.success.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = VeloDS.states.success,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Text(
                                    text = if (isArabic) "اشتراك Velo Premium مفعّل" else "Velo Premium Active",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = VeloDS.states.success,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = expiryText,
                                style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                color = premiumTextColor
                            )
                            if (entitlement.note.isNotBlank()) {
                                Text(
                                    text = entitlement.note,
                                    style = VeloDS.type.caption,
                                    color = colors.textSecondary
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            VeloButton(
                                text = if (isArabic) "إلغاء التفعيل والعودة للمجاني" else "Deactivate / Cancel Subscription",
                                variant = VeloButtonVariant.Destructive,
                                fillWidth = true,
                                compact = true,
                                onClick = {
                                    onClearEntitlement()
                                    onShowMessage(
                                        if (isArabic) "تم إلغاء تفعيل Velo Premium والعودة للباقة المجانية"
                                        else "Velo Premium deactivated. Returned to Free plan."
                                    )
                                },
                                modifier = Modifier.testTag("pro_deactivate_button")
                            )
                        }
                    }
                } else {
                    if (entitlement.isPendingPurchase) {
                        Text(
                            text = if (isArabic) "جاري تأكيد عملية الشراء..." else "Purchase pending confirmation...",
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

                    // Separate framed comparison cards: Free (standard border) & Velo Premium (gold border)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
                    ) {
                        // Free Tier Card — standard border
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(VeloRadii.lg))
                                .background(colors.surfaceLow)
                                .border(1.5.dp, colors.hairline, RoundedCornerShape(VeloRadii.lg))
                                .padding(VeloSpacing.md)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (isArabic) "الباقة المجانية" else "Free Plan",
                                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                                    color = VeloDS.states.success
                                )
                                freeFeatures.forEach { feature ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = VeloDS.states.success,
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Text(
                                            text = feature,
                                            style = VeloDS.type.caption,
                                            color = colors.textPrimary,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // Velo Premium Card — pure golden border frame
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(VeloRadii.lg))
                                .background(premiumPalette.soft(colors.isDark))
                                .border(
                                    width = 2.dp,
                                    brush = Brush.linearGradient(
                                        colors = listOf(
                                            Color(0xFFB97E10),
                                            Color(0xFFF6C453),
                                            Color(0xFFFFF0A8),
                                            Color(0xFFD99A16)
                                        )
                                    ),
                                    shape = RoundedCornerShape(VeloRadii.lg)
                                )
                                .padding(VeloSpacing.md)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    VeloProCrownBadge(size = 22.dp)
                                    Text(
                                        text = "Velo Premium",
                                        style = VeloDS.type.title.copy(fontWeight = FontWeight.ExtraBold),
                                        color = premiumTextColor,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                                proFeatures.forEach { feature ->
                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = Color(0xFFD99A16),
                                            modifier = Modifier
                                                .padding(top = 2.dp)
                                                .size(16.dp)
                                        )
                                        Text(
                                            text = feature,
                                            style = VeloDS.type.caption.copy(fontWeight = FontWeight.SemiBold),
                                            color = premiumTextColor,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4 Plans — preserving exact EGP prices (19 / 49 / 299 / 599)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
                    ) {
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
                                    .testTag("pro_plan_card_${plan.name.lowercase()}"),
                                propagateMinConstraints = true
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 56.dp)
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
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = title,
                                                style = VeloDS.type.title,
                                                color = if (selected) premiumTextColor else colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isYearlyHighlight) {
                                                val shineTransition = rememberInfiniteTransition(label = "best_value_shine")
                                                val shineX by shineTransition.animateFloat(
                                                    initialValue = -120f,
                                                    targetValue = 240f,
                                                    animationSpec = infiniteRepeatable(
                                                        animation = tween(
                                                            durationMillis = VeloMotion.GOLD_SWEEP_CYCLE_MS,
                                                            easing = LinearEasing
                                                        ),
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
                                                ProPlanId.WEEKLY -> if (isArabic) "أسبوع كامل" else "A full week"
                                                ProPlanId.MONTHLY -> if (isArabic) "شهر كامل" else "A full month"
                                                ProPlanId.YEARLY -> if (isArabic) "سنة كاملة بأقل سعر" else "Full year, best price"
                                                ProPlanId.LIFETIME -> if (isArabic) "دفعة واحدة للأبد" else "One time, forever"
                                            },
                                            style = VeloDS.type.caption,
                                            color = colors.textSecondary
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (item.isAvailableFromStore) item.formattedPrice
                                            else if (!supportsPlayBilling && entitlement.discountPct in 1..99) "EGP ${manualPrice(plan, entitlement.discountPct)}"
                                            else plan.egpLabel,
                                        style = VeloDS.type.title.copy(fontWeight = FontWeight.ExtraBold),
                                        color = Color(0xFFB45309),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    // Primary solid shiny golden Subscribe button (single unified surface, zero overlap)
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
                            ) {
                                if (supportsPlayBilling) {
                                    onPurchasePlan(selectedPlan)
                                } else {
                                    payPlan = selectedPlan
                                }
                            }
                            .padding(bottom = ctaLip)
                            .testTag("pro_subscribe_button"),
                        propagateMinConstraints = true,
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .offset(y = ctaOffsetY)
                                .clip(RoundedCornerShape(VeloRadii.md))
                                .veloGoldSweep(cornerRadius = VeloRadii.md)
                                .padding(horizontal = VeloSpacing.md, vertical = VeloSpacing.sm),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (selectedPlan == ProPlanId.LIFETIME) {
                                    if (isArabic) "اشترك مدى الحياة • ${selectedPlan.egpLabel}" else "Subscribe Lifetime • ${selectedPlan.egpLabel}"
                                } else {
                                    if (isArabic) "اشترك الآن • ${selectedPlan.egpLabel}" else "Subscribe • ${selectedPlan.egpLabel}"
                                },
                                style = VeloDS.type.body.copy(fontWeight = FontWeight.ExtraBold),
                                color = premiumPalette.onPrimary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Separate subtle link below Subscribe — never overlaps main CTA
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(VeloRadii.pill))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button
                                ) {
                                    if (supportsPlayBilling) {
                                        onOpenPlayPromo()
                                    } else {
                                        showRedeemSheet = true
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                .testTag("pro_have_redeem_code_link"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isArabic) "هل لديك كود تفعيل؟" else "Have a redeem code?",
                                style = VeloDS.type.caption.copy(
                                    fontWeight = FontWeight.Bold,
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = premiumTextColor,
                                textAlign = TextAlign.Center
                            )
                        }

                        if (supportsPlayBilling) {
                            VeloButton(
                                text = if (isArabic) "استعادة المشتريات" else "Restore Purchases",
                                variant = VeloButtonVariant.Ghost,
                                compact = true,
                                onClick = {
                                    onRestorePurchases()
                                    onShowMessage(
                                        if (isArabic) "جاري التحقق من مشتريات Google Play"
                                        else "Checking Google Play purchases"
                                    )
                                },
                                modifier = Modifier.testTag("pro_restore_button")
                            )
                        }
                    }
                }

                if (entitlement.billingStatusMessage.isNotBlank()) {
                    Text(
                        text = entitlement.billingStatusMessage,
                        style = VeloDS.type.caption,
                        color = colors.warning,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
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

            // Golden Celebration Burst Overlay
            VeloCelebrationBurst(
                triggerKey = celebrationTick,
                onFinished = {},
                isGoldPremium = true,
                modifier = Modifier.matchParentSize()
            )
        }
    }

    if (embedded) {
        if (visible) content()
    } else {
        VeloBottomSheet(visible = visible, onDismiss = onDismiss) { content() }
    }

    // Separate clean Redeem Code sheet (triggered by "Have a redeem code?" link)
    VeloBottomSheet(
        visible = showRedeemSheet && !supportsPlayBilling,
        onDismiss = { showRedeemSheet = false }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(VeloSpacing.sm)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VeloProCrownBadge(size = 24.dp)
                Text(
                    text = if (isArabic) "تفعيل كود Velo Premium" else "Redeem Activation Code",
                    style = VeloDS.type.title.copy(fontWeight = FontWeight.Bold),
                    color = premiumTextColor
                )
            }
            Text(
                text = if (isArabic) {
                    "أدخل الكود الموقّع لتفعيل الميزات الاحترافية فوراً. يمكنك الإلغاء في أي وقت."
                } else {
                    "Enter your signed activation code to unlock Premium immediately. You can deactivate anytime."
                },
                style = VeloDS.type.caption,
                color = colors.textSecondary
            )

            VeloTextField(
                value = codeDraft,
                onValueChange = {
                    codeDraft = it
                    previewPayload = null
                    previewError = null
                },
                placeholder = if (isArabic) "الصق كود التفعيل هنا (VELO1...)" else "Paste activation code (VELO1...)",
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
                Text(
                    text = previewError!!,
                    style = VeloDS.type.caption,
                    color = VeloDS.states.error
                )
            }

            previewPayload?.let { payload ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(VeloRadii.md))
                        .background(VeloDS.states.success.copy(alpha = 0.12f))
                        .border(1.dp, VeloDS.states.success.copy(alpha = 0.4f), RoundedCornerShape(VeloRadii.md))
                        .padding(VeloSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isArabic) "تم التحقق من الكود — جاهز للتفعيل" else "Code verified — ready to activate",
                        style = VeloDS.type.caption.copy(fontWeight = FontWeight.Bold),
                        color = VeloDS.states.success
                    )
                    val detail = if (payload.discountPct >= 100) {
                        if (payload.durationDays == 0) {
                            if (isArabic) "النوع: فتح مدى الحياة" else "Benefit: Lifetime unlock"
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
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(VeloSpacing.xs)
            ) {
                VeloButton(
                    text = if (isArabic) "تحقق" else "Verify",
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
                    text = if (isArabic) "تفعيل" else "Confirm",
                    leadingIcon = VeloIcons.Check,
                    variant = VeloButtonVariant.Primary,
                    accentColor = Color(0xFFD99A16),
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
                                "تم تفعيل خصم ${outcome.discountPct}%!"
                            } else {
                                "${outcome.discountPct}% discount applied!"
                            }
                            is CodeRedeemOutcome.Rejected -> reasonMessage(outcome.reason, isArabic)
                        }
                        onShowMessage(msg)
                        if (outcome is CodeRedeemOutcome.UnlockedPro) {
                            codeDraft = ""
                            previewPayload = null
                            previewError = null
                            showRedeemSheet = false
                            celebrationTick++
                        } else if (outcome is CodeRedeemOutcome.DiscountApplied) {
                            codeDraft = ""
                            previewPayload = null
                            previewError = null
                            showRedeemSheet = false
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
}

private fun reasonMessage(reason: CodeRejectReason, isArabic: Boolean): String = when (reason) {
    CodeRejectReason.EMPTY -> if (isArabic) "أدخل الكود أولاً" else "Enter a code first"
    CodeRejectReason.INVALID_SIGNATURE -> if (isArabic) "توقيع الكود غير صالح" else "Invalid code signature"
    CodeRejectReason.EXPIRED -> if (isArabic) "انتهت صلاحية هذا الكود" else "Code has expired"
    CodeRejectReason.ALREADY_REDEEMED -> if (isArabic) "تم استخدام هذا الكود مسبقاً" else "Code already redeemed"
    CodeRejectReason.MALFORMED -> if (isArabic) "صيغة الكود غير صحيحة" else "Malformed entitlement code"
    CodeRejectReason.UNSUPPORTED_FOR_FLAVOR -> if (isArabic) "استخدم كود خصم Play" else "Use Play Promo Code"
}

private fun manualPrice(plan: ProPlanId, discountPct: Int): Int {
    val base = when (plan) {
        ProPlanId.WEEKLY -> 19
        ProPlanId.MONTHLY -> 49
        ProPlanId.YEARLY -> 299
        ProPlanId.LIFETIME -> 599
    }
    val off = if (discountPct in 1..99) discountPct else 0
    return (base * (100 - off) + 99) / 100
}

@Composable
private fun ManualPaymentDialog(price: Int, discountPct: Int, onHaveCode: () -> Unit, onClose: () -> Unit) {
    val ar = LocalLocalizedContext.current.resources.configuration.locales[0]?.language == "ar"
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val numbers = listOf(
        "InstaPay" to com.mediaarchiver.monetization.FlavorPayment.INSTAPAY,
        "Vodafone Cash" to com.mediaarchiver.monetization.FlavorPayment.VODAFONE_CASH
    ).filter { it.second.isNotBlank() }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onClose,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
    com.mediaarchiver.ui.designsystem.VeloDialog(
        visible = true,
        onDismiss = onClose,
        title = if (ar) "الدفع: $price جنيه" else "Pay EGP $price",
        confirmLabel = if (ar) "لدي كود التفعيل" else "I have my code",
        dismissLabel = if (ar) "إغلاق" else "Close",
        onConfirm = onHaveCode
    ) {
        if (discountPct in 1..99) {
            Text(if (ar) "بعد خصم $discountPct%" else "After $discountPct% off", color = VeloDS.colors.textSecondary)
        }
        Text(
            if (numbers.isEmpty()) {
                if (ar) "تواصل مع مالك التطبيق للدفع واستلام الكود." else "Contact the app owner to pay and get your code."
            } else {
                if (ar) "حوّل المبلغ ثم أرسل الإيصال للمالك لتستلم الكود. اضغط على الرقم لنسخه." else "Transfer the amount, send the receipt to the owner, and receive your code. Tap a number to copy."
            },
            color = VeloDS.colors.textPrimary
        )
        numbers.forEach { (name, number) ->
            com.mediaarchiver.ui.designsystem.VeloButton(
                text = "$name: $number",
                variant = com.mediaarchiver.ui.designsystem.VeloButtonVariant.Secondary,
                onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(number)) }
            )
        }
    }
    }
}
