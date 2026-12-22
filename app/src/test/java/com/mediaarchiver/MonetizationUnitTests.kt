package com.mediaarchiver

import com.mediaarchiver.monetization.CodeRejectReason
import com.mediaarchiver.monetization.CodeVerifyResult
import com.mediaarchiver.monetization.EntitlementCodeVerifier
import com.mediaarchiver.monetization.EntitlementSource
import com.mediaarchiver.monetization.ProCatalogDefaults
import com.mediaarchiver.monetization.ProEntitlementState
import com.mediaarchiver.monetization.ProPlanId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class MonetizationUnitTests {

    private fun generateEcP256KeyPair(): KeyPair {
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"))
        return gen.generateKeyPair()
    }

    private fun signEntitlementCode(
        keyPair: KeyPair,
        payloadJson: String
    ): String {
        val payloadB64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(payloadJson.toByteArray(Charsets.UTF_8))
        val signingInput = "${EntitlementCodeVerifier.PREFIX}.$payloadB64"
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(signingInput.toByteArray(Charsets.UTF_8))
        val derSigB64 = Base64.getUrlEncoder().withoutPadding().encodeToString(signer.sign())
        return "$signingInput.$derSigB64"
    }

    @Test
    fun `pro catalog prices and trials match finalized tiers`() {
        assertEquals("19 EGP", ProPlanId.WEEKLY.egpLabel)
        assertEquals("5 SAR", ProPlanId.WEEKLY.sarLabel)
        assertEquals("$0.79", ProPlanId.WEEKLY.usdLabel)
        assertEquals(0, ProPlanId.WEEKLY.trialDays)

        assertEquals("49 EGP", ProPlanId.MONTHLY.egpLabel)
        assertEquals("12 SAR", ProPlanId.MONTHLY.sarLabel)
        assertEquals("$1.99", ProPlanId.MONTHLY.usdLabel)
        assertEquals(3, ProPlanId.MONTHLY.trialDays)
        assertEquals(50, ProPlanId.MONTHLY.launchOfferPct)
        assertFalse(ProPlanId.MONTHLY.isBestValue)

        assertEquals("299 EGP", ProPlanId.YEARLY.egpLabel)
        assertEquals("75 SAR", ProPlanId.YEARLY.sarLabel)
        assertEquals("$11.99", ProPlanId.YEARLY.usdLabel)
        assertEquals(3, ProPlanId.YEARLY.trialDays)
        assertTrue(ProPlanId.YEARLY.isBestValue)

        assertEquals("599 EGP", ProPlanId.LIFETIME.egpLabel)
        assertEquals("149 SAR", ProPlanId.LIFETIME.sarLabel)
        assertEquals("$24.99", ProPlanId.LIFETIME.usdLabel)
        assertFalse(ProPlanId.LIFETIME.isSubscription)

        val uiCatalog = ProCatalogDefaults.buildDefaultProducts()
        assertEquals(4, uiCatalog.size)
        assertTrue(uiCatalog.first { it.plan == ProPlanId.YEARLY }.offerBadgeEn.contains("Best value"))
        assertTrue(uiCatalog.first { it.plan == ProPlanId.LIFETIME }.offerBadgeAr.contains("50%"))
    }

    @Test
    fun `ecdsa p256 entitlement verifier validates authentic lifetime and timed discount codes`() {
        val kp = generateEcP256KeyPair()
        val pubSpkiB64 = Base64.getEncoder().encodeToString(kp.public.encoded)

        val lifetimeCode = signEntitlementCode(
            kp,
            """{"id":"LAUNCH-01","plan":"lifetime","pct":100,"days":0,"exp":0,"tier":"pro","note":"VIP tester"}"""
        )
        val lifetimeRes = EntitlementCodeVerifier.verify(
            rawCode = lifetimeCode,
            nowEpochSec = 1_750_000_000L,
            publicKeySpkiBase64 = pubSpkiB64
        )
        assertTrue(lifetimeRes is CodeVerifyResult.Valid)
        val payload = (lifetimeRes as CodeVerifyResult.Valid).payload
        assertEquals("LAUNCH-01", payload.codeId)
        assertEquals(100, payload.discountPct)
        assertEquals(0, payload.durationDays)
        assertEquals("VIP tester", payload.note)

        val discountCode = signEntitlementCode(
            kp,
            """{"id":"HALF-30D","plan":"monthly","pct":50,"days":30,"exp":1800000000,"tier":"pro","note":"Half off"}"""
        )
        val discountRes = EntitlementCodeVerifier.verify(
            rawCode = discountCode,
            nowEpochSec = 1_750_000_000L,
            publicKeySpkiBase64 = pubSpkiB64
        )
        assertTrue(discountRes is CodeVerifyResult.Valid)
        assertEquals(50, (discountRes as CodeVerifyResult.Valid).payload.discountPct)
    }

    @Test
    fun `ecdsa verifier rejects empty, malformed, tampered, wrong-key, and expired codes`() {
        val kp = generateEcP256KeyPair()
        val otherKp = generateEcP256KeyPair()
        val pubSpkiB64 = Base64.getEncoder().encodeToString(kp.public.encoded)

        assertEquals(
            CodeVerifyResult.Invalid(CodeRejectReason.EMPTY),
            EntitlementCodeVerifier.verify("   ", publicKeySpkiBase64 = pubSpkiB64)
        )
        assertEquals(
            CodeVerifyResult.Invalid(CodeRejectReason.MALFORMED),
            EntitlementCodeVerifier.verify("BAD_PREFIX.abc.def", publicKeySpkiBase64 = pubSpkiB64)
        )

        val validCode = signEntitlementCode(
            kp,
            """{"id":"TAMPER-1","plan":"monthly","pct":100,"days":30,"exp":1900000000,"tier":"pro"}"""
        )
        // Tamper payload character
        val parts = validCode.split('.')
        val tamperedPayload = parts[1].replaceFirstChar { if (it == 'A') 'B' else 'A' }
        val tamperedCode = "${parts[0]}.$tamperedPayload.${parts[2]}"
        assertEquals(
            CodeVerifyResult.Invalid(CodeRejectReason.INVALID_SIGNATURE),
            EntitlementCodeVerifier.verify(tamperedCode, publicKeySpkiBase64 = pubSpkiB64)
        )

        // Signed by rogue private key
        val rogueCode = signEntitlementCode(
            otherKp,
            """{"id":"ROGUE-1","plan":"lifetime","pct":100,"days":0,"exp":0,"tier":"pro"}"""
        )
        assertEquals(
            CodeVerifyResult.Invalid(CodeRejectReason.INVALID_SIGNATURE),
            EntitlementCodeVerifier.verify(rogueCode, publicKeySpkiBase64 = pubSpkiB64)
        )

        // Expired redemption deadline
        val expiredCode = signEntitlementCode(
            kp,
            """{"id":"OLD-1","plan":"weekly","pct":100,"days":7,"exp":1700000000,"tier":"pro"}"""
        )
        assertEquals(
            CodeVerifyResult.Invalid(CodeRejectReason.EXPIRED),
            EntitlementCodeVerifier.verify(
                expiredCode,
                nowEpochSec = 1_750_000_000L,
                publicKeySpkiBase64 = pubSpkiB64
            )
        )
    }

    @Test
    fun `pro entitlement state tracks lifetime and timed expiration accurately`() {
        val lifetime = ProEntitlementState(
            isProActive = true,
            source = EntitlementSource.PLAY_LIFETIME,
            expiresAtMs = 0L
        )
        assertTrue(lifetime.isLifetime)
        assertFalse(lifetime.isExpiredAt(9_999_999_999_000L))

        val timed = ProEntitlementState(
            isProActive = true,
            source = EntitlementSource.SIGNED_CODE,
            expiresAtMs = 1_750_000_000_000L
        )
        assertFalse(timed.isLifetime)
        assertFalse(timed.isExpiredAt(1_749_999_999_000L))
        assertTrue(timed.isExpiredAt(1_750_000_001_000L))
    }
}
