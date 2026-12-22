package com.mediaarchiver.monetization

/** Single gate for activation codes. A later online authority adds revocation and remaining time here. */
interface EntitlementAuthority {
    fun verify(rawCode: String): CodeVerifyResult
    suspend fun status(codeId: String): CodeStatus
}

data class CodeStatus(val revoked: Boolean = false, val expiresAtMs: Long? = null)

object OfflineSignedAuthority : EntitlementAuthority {
    override fun verify(rawCode: String) = EntitlementCodeVerifier.verify(rawCode)
    override suspend fun status(codeId: String) = CodeStatus()
}
