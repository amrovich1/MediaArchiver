package com.mediaarchiver.monetization

import androidx.compose.runtime.Immutable

enum class ProPlanId(
    val productId: String,
    val isSubscription: Boolean,
    val trialDays: Int,
    val launchOfferPct: Int,
    val isBestValue: Boolean,
    val egpLabel: String,
    val sarLabel: String,
    val usdLabel: String
) {
    WEEKLY(
        productId = "velo_pro_weekly",
        isSubscription = true,
        trialDays = 0,
        launchOfferPct = 0,
        isBestValue = false,
        egpLabel = "19 EGP",
        sarLabel = "5 SAR",
        usdLabel = "$0.79"
    ),
    MONTHLY(
        productId = "velo_pro_monthly",
        isSubscription = true,
        trialDays = 3,
        launchOfferPct = 50,
        isBestValue = false,
        egpLabel = "49 EGP",
        sarLabel = "12 SAR",
        usdLabel = "$1.99"
    ),
    YEARLY(
        productId = "velo_pro_yearly",
        isSubscription = true,
        trialDays = 3,
        launchOfferPct = 0,
        isBestValue = true,
        egpLabel = "299 EGP",
        sarLabel = "75 SAR",
        usdLabel = "$11.99"
    ),
    LIFETIME(
        productId = "velo_pro_lifetime",
        isSubscription = false,
        trialDays = 0,
        launchOfferPct = 50,
        isBestValue = false,
        egpLabel = "599 EGP",
        sarLabel = "149 SAR",
        usdLabel = "$24.99"
    );

    companion object {
        fun fromProductId(id: String): ProPlanId? = entries.firstOrNull { it.productId == id }
    }
}

enum class EntitlementSource {
    FREE,
    PLAY_SUBSCRIPTION,
    PLAY_LIFETIME,
    SIGNED_CODE,
    OWNER_LIFETIME
}

@Immutable
data class ProEntitlementState(
    val isProActive: Boolean = false,
    val source: EntitlementSource = EntitlementSource.FREE,
    val activeProductId: String = "",
    val expiresAtMs: Long = 0L, // 0L = Lifetime or inactive
    val discountPct: Int = 0, // Active discount coupon percentage (1..100)
    val discountPlan: String = "",
    val note: String = "",
    val isPendingPurchase: Boolean = false,
    val billingStatusMessage: String = ""
) {
    val isLifetime: Boolean
        get() = isProActive && expiresAtMs == 0L

    fun isExpiredAt(nowMs: Long = System.currentTimeMillis()): Boolean {
        return isProActive && expiresAtMs > 0L && nowMs > expiresAtMs
    }
}

@Immutable
data class ProProductUi(
    val plan: ProPlanId,
    val formattedPrice: String,
    val localizedFallbackSummary: String,
    val offerBadgeEn: String,
    val offerBadgeAr: String,
    val isAvailableFromStore: Boolean = false
)

sealed interface CodeRedeemOutcome {
    data class UnlockedPro(
        val codeId: String,
        val days: Int, // 0 = Lifetime
        val expiresAtMs: Long,
        val note: String
    ) : CodeRedeemOutcome

    data class DiscountApplied(
        val codeId: String,
        val discountPct: Int,
        val days: Int,
        val note: String
    ) : CodeRedeemOutcome

    data class Rejected(val reason: CodeRejectReason) : CodeRedeemOutcome
}

enum class CodeRejectReason {
    EMPTY,
    MALFORMED,
    INVALID_SIGNATURE,
    EXPIRED,
    ALREADY_REDEEMED,
    UNSUPPORTED_FOR_FLAVOR,
    PLAN_MISSING,
    WRONG_PLAN
}

/** A coupon only discounts the plan it was issued for. */
fun ProEntitlementState.discountFor(plan: ProPlanId): Int =
    if (discountPct in 1..99 && discountPlan == plan.name) discountPct else 0
