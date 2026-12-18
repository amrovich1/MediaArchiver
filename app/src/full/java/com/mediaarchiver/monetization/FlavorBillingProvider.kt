package com.mediaarchiver.monetization

import android.app.Activity
import android.content.Context
import com.mediaarchiver.security.VeloSecurePrefs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Unrestricted Full flavor billing provider: uses cryptographically signed ECDSA P-256
 * Entitlement Codes (`VELO1.<b64>.<sig>`) stored in hardware-backed encrypted preferences.
 */
object FlavorBillingProvider {
    fun create(ctx: Context): BillingGateway = FullSignedCodeBillingGateway(ctx.applicationContext)
}

private class FullSignedCodeBillingGateway(
    private val ctx: Context
) : BillingGateway {

    override val supportsPlayBilling: Boolean = false
    override val supportsOfflineSignedCodes: Boolean = true

    private fun resolveOwnerOrSaved(): ProEntitlementState {
        val saved = VeloSecurePrefs.loadProEntitlement(ctx)
        return if (saved.isProActive && !saved.isExpiredAt()) {
            saved
        } else {
            ProEntitlementState(
                isProActive = true,
                source = EntitlementSource.OWNER_LIFETIME,
                activeProductId = "owner_full",
                expiresAtMs = 0L,
                discountPct = 100,
                note = "Owner Full Edition",
                billingStatusMessage = ""
            )
        }
    }

    private val _entitlement = MutableStateFlow(resolveOwnerOrSaved())
    override val entitlement: StateFlow<ProEntitlementState> = _entitlement.asStateFlow()

    private val _products = MutableStateFlow(VeloEntitlementManager.defaultCatalog())
    override val products: StateFlow<List<ProProductUi>> = _products.asStateFlow()

    override fun start() {
        _entitlement.value = resolveOwnerOrSaved()
    }

    override fun launchPurchase(activity: Activity, plan: ProPlanId) {
        _entitlement.value = resolveOwnerOrSaved().copy(
            billingStatusMessage = "Full Edition already unlocks all Velo Premium tools for the owner."
        )
    }

    override fun restorePurchases() {
        _entitlement.value = resolveOwnerOrSaved()
    }

    override fun openPlayPromoRedemption(activity: Activity) {
        // Not applicable in Full flavor
    }

    override fun redeemSignedCode(rawCode: String): CodeRedeemOutcome {
        when (val verified = EntitlementCodeVerifier.verify(rawCode)) {
            is CodeVerifyResult.Invalid -> {
                return CodeRedeemOutcome.Rejected(verified.reason)
            }
            is CodeVerifyResult.Valid -> {
                val payload = verified.payload
                if (VeloSecurePrefs.isCodeRedeemed(ctx, payload.codeId)) {
                    return CodeRedeemOutcome.Rejected(CodeRejectReason.ALREADY_REDEEMED)
                }
                VeloSecurePrefs.markCodeRedeemed(ctx, payload.codeId)

                val nowMs = System.currentTimeMillis()
                val expiryMs = if (payload.durationDays == 0) {
                    0L
                } else {
                    nowMs + payload.durationDays.toLong() * 86_400_000L
                }

                return if (payload.discountPct >= 100) {
                    val unlocked = ProEntitlementState(
                        isProActive = true,
                        source = EntitlementSource.SIGNED_CODE,
                        activeProductId = payload.codeId,
                        expiresAtMs = expiryMs,
                        discountPct = 100,
                        note = payload.note,
                        billingStatusMessage = ""
                    )
                    VeloSecurePrefs.saveProEntitlement(ctx, unlocked)
                    _entitlement.value = unlocked
                    CodeRedeemOutcome.UnlockedPro(
                        codeId = payload.codeId,
                        days = payload.durationDays,
                        expiresAtMs = expiryMs,
                        note = payload.note
                    )
                } else {
                    val coupon = _entitlement.value.copy(
                        discountPct = payload.discountPct,
                        note = payload.note
                    )
                    VeloSecurePrefs.saveProEntitlement(ctx, coupon)
                    _entitlement.value = coupon
                    CodeRedeemOutcome.DiscountApplied(
                        codeId = payload.codeId,
                        discountPct = payload.discountPct,
                        days = payload.durationDays,
                        note = payload.note
                    )
                }
            }
        }
    }
}
