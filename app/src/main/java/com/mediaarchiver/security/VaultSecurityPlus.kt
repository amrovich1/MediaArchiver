package com.mediaarchiver.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

enum class VaultPinUnlockOutcome {
    NOT_CONFIGURED,
    REAL_VAULT,
    DECOY_EMPTY_VAULT,
    INVALID_PIN
}

/**
 * Provides salted SHA-256 Primary + Decoy PIN verification for the Private Vault.
 */
object VaultSecurityPlus {

    fun hashPin(pin: String, saltB64: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(Base64.getDecoder().decode(saltB64))
        digest.update(pin.trim().toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest.digest())
    }

    fun generateSaltB64(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun verifyPinAgainstHashes(
        enteredPin: String,
        saltB64: String,
        realHashB64: String,
        decoyHashB64: String
    ): VaultPinUnlockOutcome {
        if (realHashB64.isBlank()) return VaultPinUnlockOutcome.NOT_CONFIGURED
        if (enteredPin.isBlank()) return VaultPinUnlockOutcome.INVALID_PIN
        val enteredHash = hashPin(enteredPin, saltB64)
        return when {
            MessageDigest.isEqual(enteredHash.toByteArray(), realHashB64.toByteArray()) ->
                VaultPinUnlockOutcome.REAL_VAULT
            decoyHashB64.isNotBlank() && MessageDigest.isEqual(enteredHash.toByteArray(), decoyHashB64.toByteArray()) ->
                VaultPinUnlockOutcome.DECOY_EMPTY_VAULT
            else -> VaultPinUnlockOutcome.INVALID_PIN
        }
    }
}
