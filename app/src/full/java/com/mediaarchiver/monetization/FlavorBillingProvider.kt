package com.mediaarchiver.monetization

import android.app.Activity
import android.content.Context
import com.mediaarchiver.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.system.LauncherIconManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Full flavor billing provider: locked to FREE by default for all users (including the owner).
 * Velo Premium unlocks strictly via cryptographically signed ECDSA P-256 Entitlement Codes
 * (`VELO1.<b64>.<sig>`) stored in hardware-backed encrypted preferences, and can be revoked anytime.
 */
object FlavorBillingProvider {
    fun create(ctx: Context): BillingGateway = FullSignedCodeBillingGateway(ctx.applicationContext)
}

private class FullSignedCodeBillingGateway(
    private val ctx: Context
) : BillingGateway {

    override val supportsPlayBilling: Boolean = false
    override val supportsOfflineSignedCodes: Boolean = true

    private val authority: EntitlementAuthority = OfflineSignedAuthority

    private fun revalidate() {
        val current = _entitlement.value
        if (BuildConfig.OWNER_BUILD || current.activeProductId.isBlank()) return
        CoroutineScope(Dispatchers.Main).launch {
            val status = authority.status(current.activeProductId)
            val expiry = status.expiresAtMs
            if (status.revoked || (expiry != null && expiry < System.currentTimeMillis())) clearEntitlement()
        }
    }

    private fun resolveOwnerOrSaved(): ProEntitlementState {
        if (BuildConfig.OWNER_BUILD) {
            return ProEntitlementState(
                isProActive = true,
                source = EntitlementSource.SIGNED_CODE,
                activeProductId = "owner",
                discountPct = 100
            )
        }
        val saved = VeloSecurePrefs.loadProEntitlement(ctx)
        return if (saved.isProActive && !saved.isExpiredAt()) {
            saved
        } else {
            ProEntitlementState(
                isProActive = false,
                source = EntitlementSource.FREE,
                activeProductId = "",
                expiresAtMs = 0L,
                discountPct = 0,
                note = "",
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
        revalidate()
    }

    override fun launchPurchase(activity: Activity, plan: ProPlanId) {
        val current = resolveOwnerOrSaved()
        _entitlement.value = current.copy(
            billingStatusMessage = if (current.isProActive) {
                ""
            } else {
                "Enter a signed activation code via \"Have a redeem code?\" to unlock Velo Premium."
            }
        )
    }

    override fun restorePurchases() {
        _entitlement.value = resolveOwnerOrSaved()
    }

    override fun openPlayPromoRedemption(activity: Activity) {
        // Not applicable in Full flavor
    }

    override fun redeemSignedCode(rawCode: String): CodeRedeemOutcome {
        when (val verified = authority.verify(rawCode)) {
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
                        discountPlan = payload.plan,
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
