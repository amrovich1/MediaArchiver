package com.mediaarchiver.monetization

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

data class VerifiedEntitlementPayload(
    val codeId: String,
    val discountPct: Int,
    val durationDays: Int, // 0 = Lifetime
    val expiresAtEpochSec: Long, // 0 = no redemption deadline
    val tier: String,
    val note: String,
    val plan: String = "" // ProPlanId name a discount belongs to
)

sealed interface CodeVerifyResult {
    data class Valid(val payload: VerifiedEntitlementPayload) : CodeVerifyResult
    data class Invalid(val reason: CodeRejectReason) : CodeVerifyResult
}

/**
 * Offline ECDSA P-256 (SHA256withECDSA) entitlement code verifier.
 * Format: VELO1.<base64url_utf8_json>.<base64url_der_signature>
 *
 * Security invariant: ONLY the X.509 SPKI public key resides in the APK; the signing private key
 * stays strictly outside the Android app in developer-only tools/.
 */
object EntitlementCodeVerifier {

    const val PREFIX = "VELO1"

    // Default P-256 SPKI Public Key (rotate via tools/generate_code.py --keygen before public Full distribution)
    const val DEFAULT_PUBLIC_KEY_SPKI_B64 =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEXnmL9YnXCFZR7dd09Cl/4HBZ6BCYZbkam4SSM1f1Rl2JzoHIB++723mU4DAHs11FCl7U9OQrJKlULp9qfReniw=="

    fun verify(
        rawCode: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        publicKeySpkiBase64: String = DEFAULT_PUBLIC_KEY_SPKI_B64
    ): CodeVerifyResult {
        val cleaned = rawCode.trim()
        if (cleaned.isEmpty()) return CodeVerifyResult.Invalid(CodeRejectReason.EMPTY)

        val parts = cleaned.split('.')
        if (parts.size != 3 || !parts[0].equals(PREFIX, ignoreCase = false)) {
            return CodeVerifyResult.Invalid(CodeRejectReason.MALFORMED)
        }

        val payloadBytes = decodeBase64Url(parts[1])
            ?: return CodeVerifyResult.Invalid(CodeRejectReason.MALFORMED)
        val sigBytes = decodeBase64Url(parts[2])
            ?: return CodeVerifyResult.Invalid(CodeRejectReason.MALFORMED)

        val signatureValid = runCatching {
            val pubKey = loadPublicKey(publicKeySpkiBase64)
            val signingInput = "${parts[0]}.${parts[1]}".toByteArray(Charsets.UTF_8)
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(pubKey)
                update(signingInput)
                verify(sigBytes)
            }
        }.getOrDefault(false)

        if (!signatureValid) {
            return CodeVerifyResult.Invalid(CodeRejectReason.INVALID_SIGNATURE)
        }

        val obj = runCatching {
            Json.parseToJsonElement(String(payloadBytes, Charsets.UTF_8)).jsonObject
        }.getOrNull() ?: return CodeVerifyResult.Invalid(CodeRejectReason.MALFORMED)

        val codeId = obj["id"]?.jsonPrimitive?.content?.trim().orEmpty()
        val pct = obj["pct"]?.jsonPrimitive?.intOrNull ?: 100
        val days = obj["days"]?.jsonPrimitive?.intOrNull ?: -1
        val exp = obj["exp"]?.jsonPrimitive?.longOrNull ?: 0L
        val tier = obj["tier"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank { "pro" }
        val note = obj["note"]?.jsonPrimitive?.content?.trim().orEmpty()

        if (codeId.isBlank() || pct !in 1..100 || days < 0) {
            return CodeVerifyResult.Invalid(CodeRejectReason.MALFORMED)
        }
        val plan = obj["plan"]?.jsonPrimitive?.content?.trim()?.uppercase().orEmpty()
        if (pct < 100 && ProPlanId.entries.none { it.name == plan }) {
            return CodeVerifyResult.Invalid(CodeRejectReason.PLAN_MISSING)
        }
        if (exp > 0L && nowEpochSec > exp) {
            return CodeVerifyResult.Invalid(CodeRejectReason.EXPIRED)
        }

        return CodeVerifyResult.Valid(
            VerifiedEntitlementPayload(
                codeId = codeId,
                plan = plan,
                discountPct = pct,
                durationDays = days,
                expiresAtEpochSec = exp,
                tier = tier,
                note = note
            )
        )
    }

    private fun loadPublicKey(spkiBase64: String): PublicKey {
        val der = Base64.getDecoder().decode(spkiBase64.trim())
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(der))
    }

    private fun decodeBase64Url(input: String): ByteArray? = runCatching {
        Base64.getUrlDecoder().decode(input)
    }.getOrNull()
}
