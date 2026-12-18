package com.mediaarchiver.monetization

import android.app.Activity
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

interface BillingGateway {
    val supportsPlayBilling: Boolean
    val supportsOfflineSignedCodes: Boolean
    val entitlement: StateFlow<ProEntitlementState>
    val products: StateFlow<List<ProProductUi>>

    fun start()
    fun launchPurchase(activity: Activity, plan: ProPlanId)
    fun restorePurchases()
    fun openPlayPromoRedemption(activity: Activity)
    fun redeemSignedCode(rawCode: String): CodeRedeemOutcome
}

class VeloEntitlementManager(context: Context) {

    private val gateway: BillingGateway = FlavorBillingProvider.create(context.applicationContext)

    val supportsPlayStoreBilling: Boolean
        get() = gateway.supportsPlayBilling

    val supportsOfflineSignedCodes: Boolean
        get() = gateway.supportsOfflineSignedCodes

    val entitlement: StateFlow<ProEntitlementState> = gateway.entitlement
    val products: StateFlow<List<ProProductUi>> = gateway.products

    init {
        gateway.start()
    }

    fun launchPurchase(activity: Activity, plan: ProPlanId) =
        gateway.launchPurchase(activity, plan)

    fun restorePurchases() = gateway.restorePurchases()

    fun openPlayPromoRedemption(activity: Activity) =
        gateway.openPlayPromoRedemption(activity)

    fun redeemSignedCode(rawCode: String): CodeRedeemOutcome =
        gateway.redeemSignedCode(rawCode)

    companion object {
        fun defaultCatalog(): List<ProProductUi> = ProCatalogDefaults.buildDefaultProducts()
    }
}

object ProCatalogDefaults {
    fun buildDefaultProducts(): List<ProProductUi> = ProPlanId.entries.map { plan ->
        val fallbackSummary = "${plan.egpLabel} • ${plan.sarLabel} • ${plan.usdLabel}"
        val (badgeEn, badgeAr) = when (plan) {
            ProPlanId.WEEKLY -> "Flexible 7-day pass" to "اشتراك مرن 7 أيام"
            ProPlanId.MONTHLY -> "3-day free trial + 50% launch offer • Best Value" to "تجربة 3 أيام مجانية + خصم إطلاق 50% • الأفضل قيمة"
            ProPlanId.YEARLY -> "3-day free trial • Save 49%" to "تجربة 3 أيام مجانية • وفر 49%"
            ProPlanId.LIFETIME -> "One-time purchase • 50% launch offer" to "دفعة واحدة مدى الحياة • عرض إطلاق 50%"
        }
        ProProductUi(
            plan = plan,
            formattedPrice = plan.egpLabel,
            localizedFallbackSummary = fallbackSummary,
            offerBadgeEn = badgeEn,
            offerBadgeAr = badgeAr,
            isAvailableFromStore = false
        )
    }
}
