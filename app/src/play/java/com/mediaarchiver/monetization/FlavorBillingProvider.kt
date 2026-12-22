package com.mediaarchiver.monetization

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.system.LauncherIconManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/**
 * Google Play Store Billing 8.0 provider for the Play flavor.
 * Strictly follows Google Play Payments Policy: Play Subscriptions/INAPP + Play Promo Codes only.
 */
object FlavorBillingProvider {
    fun create(ctx: Context): BillingGateway = PlayBillingGateway(ctx.applicationContext)
}

private class PlayBillingGateway(
    private val ctx: Context
) : BillingGateway, PurchasesUpdatedListener {

    override val supportsPlayBilling: Boolean = true
    override val supportsOfflineSignedCodes: Boolean = false

    private val _entitlement = MutableStateFlow(VeloSecurePrefs.loadProEntitlement(ctx))
    override val entitlement: StateFlow<ProEntitlementState> = _entitlement.asStateFlow()

    private val _products = MutableStateFlow(VeloEntitlementManager.defaultCatalog())
    override val products: StateFlow<List<ProProductUi>> = _products.asStateFlow()

    private val productDetailsMap = ConcurrentHashMap<String, ProductDetails>()

    private val billingClient: BillingClient = BillingClient.newBuilder(ctx)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    override fun start() {
        connectAndQuery()
    }

    private fun connectAndQuery() {
        if (billingClient.isReady) {
            queryAllProducts()
            restorePurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryAllProducts()
                    restorePurchases()
                } else {
                    Log.w("PlayBillingGateway", "Billing setup code=${result.responseCode}: ${result.debugMessage}")
                }
            }

            override fun onBillingServiceDisconnected() {
                // AutoServiceReconnection handles reconnects cleanly
            }
        })
    }

    private fun queryAllProducts() {
        val subsList = ProPlanId.entries.filter { it.isSubscription }.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it.productId)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val inappList = ProPlanId.entries.filter { !it.isSubscription }.map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(it.productId)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }

        if (subsList.isNotEmpty()) {
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(subsList).build()
            ) { result, productResult ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    productResult.productDetailsList.forEach { pd ->
                        productDetailsMap[pd.productId] = pd
                    }
                    refreshCatalogUi()
                }
            }
        }

        if (inappList.isNotEmpty()) {
            billingClient.queryProductDetailsAsync(
                QueryProductDetailsParams.newBuilder().setProductList(inappList).build()
            ) { result, productResult ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    productResult.productDetailsList.forEach { pd ->
                        productDetailsMap[pd.productId] = pd
                    }
                    refreshCatalogUi()
                }
            }
        }
    }

    private fun refreshCatalogUi() {
        val defaults = VeloEntitlementManager.defaultCatalog()
        _products.value = defaults.map { item ->
            val details = productDetailsMap[item.plan.productId]
            val price = if (item.plan.isSubscription) {
                val offers = details?.subscriptionOfferDetails.orEmpty()
                offers.lastOrNull()?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice
                    ?: offers.firstOrNull()?.pricingPhases?.pricingPhaseList?.firstOrNull()?.formattedPrice
            } else {
                details?.oneTimePurchaseOfferDetails?.formattedPrice
            }
            if (!price.isNullOrBlank()) {
                item.copy(
                    formattedPrice = price,
                    isAvailableFromStore = true
                )
            } else {
                item
            }
        }
    }

    override fun launchPurchase(activity: Activity, plan: ProPlanId) {
        if (!billingClient.isReady) {
            _entitlement.value = _entitlement.value.copy(
                billingStatusMessage = "Connecting to Google Play..."
            )
            connectAndQuery()
            return
        }
        val details = productDetailsMap[plan.productId]
        if (details == null) {
            _entitlement.value = _entitlement.value.copy(
                billingStatusMessage = "Product not configured in Play Console yet (${plan.productId})."
            )
            queryAllProducts()
            return
        }
        val paramsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
        if (plan.isSubscription) {
            val offerToken = details.subscriptionOfferDetails
                ?.firstOrNull { !it.offerId.isNullOrBlank() }
                ?.offerToken
                ?: details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            if (!offerToken.isNullOrBlank()) {
                paramsBuilder.setOfferToken(offerToken)
            }
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(paramsBuilder.build()))
            .build()
        billingClient.launchBillingFlow(activity, flowParams)
    }

    override fun restorePurchases() {
        if (!billingClient.isReady) {
            connectAndQuery()
            return
        }
        val activeOwned = ArrayList<Purchase>()
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        ) { subsRes, subsPurchases ->
            if (subsRes.responseCode == BillingClient.BillingResponseCode.OK) {
                activeOwned.addAll(subsPurchases)
            }
            billingClient.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
            ) { inappRes, inappPurchases ->
                if (inappRes.responseCode == BillingClient.BillingResponseCode.OK) {
                    activeOwned.addAll(inappPurchases)
                }
                applyOwnedPurchases(activeOwned)
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    applyOwnedPurchases(purchases)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _entitlement.value = _entitlement.value.copy(billingStatusMessage = "")
            }
            else -> {
                _entitlement.value = _entitlement.value.copy(
                    billingStatusMessage = result.debugMessage.ifBlank { "Google Play Billing code ${result.responseCode}" }
                )
            }
        }
    }

    private fun applyOwnedPurchases(purchases: List<Purchase>) {
        var foundLifetime: Purchase? = null
        var foundSub: Purchase? = null
        var hasPending = false

        for (p in purchases) {
            when (p.purchaseState) {
                Purchase.PurchaseState.PURCHASED -> {
                    if (!p.isAcknowledged) {
                        val ack = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(p.purchaseToken)
                            .build()
                        billingClient.acknowledgePurchase(ack) { }
                    }
                    if (ProPlanId.LIFETIME.productId in p.products) {
                        foundLifetime = p
                    } else if (p.products.any { ProPlanId.fromProductId(it) != null }) {
                        foundSub = p
                    }
                }
                Purchase.PurchaseState.PENDING -> {
                    hasPending = true
                }
            }
        }

        val next = when {
            foundLifetime != null -> ProEntitlementState(
                isProActive = true,
                source = EntitlementSource.PLAY_LIFETIME,
                activeProductId = ProPlanId.LIFETIME.productId,
                expiresAtMs = 0L,
                billingStatusMessage = ""
            )
            foundSub != null -> ProEntitlementState(
                isProActive = true,
                source = EntitlementSource.PLAY_SUBSCRIPTION,
                activeProductId = foundSub.products.firstOrNull().orEmpty(),
                // Renewing Play subscriptions stay valid while returned by queryPurchasesAsync;
                // store 35d soft window refreshed on every foreground restore
                expiresAtMs = System.currentTimeMillis() + 35L * 86_400_000L,
                billingStatusMessage = ""
            )
            hasPending -> _entitlement.value.copy(
                isPendingPurchase = true,
                billingStatusMessage = "Purchase pending Play Store confirmation"
            )
            else -> ProEntitlementState(isProActive = false)
        }

        VeloSecurePrefs.saveProEntitlement(ctx, next)
        _entitlement.value = next
        if (!next.isProActive && LauncherIconManager.isGoldEnabled(ctx)) {
            LauncherIconManager.applyLauncherColor(ctx, useGold = false)
        }
    }

    override fun openPlayPromoRedemption(activity: Activity) {
        val redeemUri = Uri.parse("https://play.google.com/redeem")
        runCatching {
            activity.startActivity(Intent(Intent.ACTION_VIEW, redeemUri))
        }
    }

    override fun redeemSignedCode(rawCode: String, plan: ProPlanId): CodeRedeemOutcome =
        CodeRedeemOutcome.Rejected(CodeRejectReason.UNSUPPORTED_FOR_FLAVOR)

    override fun clearEntitlement() {
        VeloSecurePrefs.clearProEntitlement(ctx)
        if (LauncherIconManager.isGoldEnabled(ctx)) {
            LauncherIconManager.applyLauncherColor(ctx, useGold = false)
        }
        _entitlement.value = ProEntitlementState(
            isProActive = false,
            source = EntitlementSource.FREE
        )
    }
}
