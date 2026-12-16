package com.mediaarchiver.domain

import java.util.Locale

enum class ErrorCategory {
    AUTH_COOKIES,
    RATE_LIMIT_BOT,
    NETWORK_TIMEOUT,
    STORAGE_FULL,
    UNAVAILABLE_PRIVATE,
    FORMAT_UNSUPPORTED,
    GENERIC
}

enum class DiagnosticAction {
    OPEN_PRIVACY_SETTINGS,
    RETRY_LOWER_QUALITY,
    RETRY_NOW
}

enum class ErrorCode {
    AUTH_REQUIRED,
    COOKIE_EXPIRED,
    EXPIRED_URL,
    RATE_LIMIT_BOT,
    NETWORK_TIMEOUT,
    DNS_UNREACHABLE,
    GEO_BLOCKED,
    STORAGE_FULL,
    DRM_PROTECTED,
    CORRUPT_FILE,
    FORMAT_UNAVAILABLE,
    TORRENT_METADATA,
    GENERIC
}

enum class RecoveryAction {
    RETRY_NOW,
    RELOGIN_BROWSER,
    REFRESH_LINK,
    OPEN_BROWSER_SNIFFER,
    TRY_DIRECT_ENGINE,
    UPDATE_YTDLP,
    FREE_STORAGE,
    RETRY_LOWER_QUALITY
}

data class DiagnosticAdvice(
    val category: ErrorCategory,
    val action: DiagnosticAction,
    val isTransientForAutoRetry: Boolean
)

data class DetailedDiagnosis(
    val errorCode: ErrorCode,
    val recoveryAction: RecoveryAction,
    val category: ErrorCategory,
    val isTransient: Boolean
)

object ErrorDiagnostics {

    fun isGenuineAuthError(rawError: String): Boolean {
        val text = rawError.lowercase(Locale.US)
        if (text.contains("no video could be found in this tweet")) return false
        return text.contains("sign in to confirm") ||
            text.contains("login required") ||
            text.contains("registered users") ||
            text.contains("sign in to view") ||
            text.contains("use --cookies-from-browser") ||
            text.contains("cookies are no longer valid")
    }

    fun diagnoseDetailed(rawError: String, savedErrorCode: String = ""): DetailedDiagnosis {
        val explicitCode = runCatching {
            if (savedErrorCode.isNotBlank()) ErrorCode.valueOf(savedErrorCode) else null
        }.getOrNull()

        val text = rawError.lowercase(Locale.US)
        val detectedCode = explicitCode ?: when {
            text.contains("corrupt") || text.contains("file is empty") ||
                text.contains("size mismatch") || text.contains("checksum") -> ErrorCode.CORRUPT_FILE
            text.contains("drm") || text.contains("widevine") || text.contains("fairplay") ||
                text.contains("encrypted stream") -> ErrorCode.DRM_PROTECTED
            text.contains("no space") || text.contains("enospc") || text.contains("disk full") -> ErrorCode.STORAGE_FULL
            text.contains("geo-restricted") || text.contains("not available in your country") ||
                text.contains("451") -> ErrorCode.GEO_BLOCKED
            text.contains("cookies are no longer valid") || text.contains("session expired") -> ErrorCode.COOKIE_EXPIRED
            isGenuineAuthError(rawError) || text.contains("401") -> ErrorCode.AUTH_REQUIRED
            text.contains("http 403") || text.contains("http 410") || text.contains("403 forbidden") ||
                text.contains("signature") && text.contains("expired") || text.contains("url expired") -> ErrorCode.EXPIRED_URL
            text.contains("429") || text.contains("too many requests") || text.contains("rate limit") ||
                text.contains("po_token") -> ErrorCode.RATE_LIMIT_BOT
            text.contains("unable to resolve") || text.contains("unknownhost") ||
                text.contains("nodename nor servname") -> ErrorCode.DNS_UNREACHABLE
            text.contains("requested format") || text.contains("ffmpeg") ||
                text.contains("codec") || text.contains("remux") -> ErrorCode.FORMAT_UNAVAILABLE
            text.contains("torrent") || text.contains("magnet") -> ErrorCode.TORRENT_METADATA
            text.contains("timed out") || text.contains("timeout") || text.contains("reset by peer") ||
                text.contains("broken pipe") || text.contains("500") || text.contains("502") ||
                text.contains("503") || text.contains("504") || text.contains("socket") ||
                text.contains("connection") -> ErrorCode.NETWORK_TIMEOUT
            else -> ErrorCode.GENERIC
        }

        return when (detectedCode) {
            ErrorCode.AUTH_REQUIRED, ErrorCode.COOKIE_EXPIRED -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.RELOGIN_BROWSER,
                category = ErrorCategory.AUTH_COOKIES,
                isTransient = false
            )
            ErrorCode.EXPIRED_URL -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.REFRESH_LINK,
                category = ErrorCategory.UNAVAILABLE_PRIVATE,
                isTransient = false
            )
            ErrorCode.RATE_LIMIT_BOT -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = if (text.contains("po_token")) RecoveryAction.UPDATE_YTDLP else RecoveryAction.RETRY_NOW,
                category = ErrorCategory.RATE_LIMIT_BOT,
                isTransient = text.contains("429") || text.contains("too many requests")
            )
            ErrorCode.NETWORK_TIMEOUT, ErrorCode.DNS_UNREACHABLE -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.RETRY_NOW,
                category = ErrorCategory.NETWORK_TIMEOUT,
                isTransient = true
            )
            ErrorCode.STORAGE_FULL -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.FREE_STORAGE,
                category = ErrorCategory.STORAGE_FULL,
                isTransient = false
            )
            ErrorCode.DRM_PROTECTED -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.OPEN_BROWSER_SNIFFER,
                category = ErrorCategory.UNAVAILABLE_PRIVATE,
                isTransient = false
            )
            ErrorCode.GEO_BLOCKED -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.OPEN_BROWSER_SNIFFER,
                category = ErrorCategory.UNAVAILABLE_PRIVATE,
                isTransient = false
            )
            ErrorCode.FORMAT_UNAVAILABLE -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.RETRY_LOWER_QUALITY,
                category = ErrorCategory.FORMAT_UNSUPPORTED,
                isTransient = false
            )
            ErrorCode.CORRUPT_FILE -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.RETRY_NOW,
                category = ErrorCategory.GENERIC,
                isTransient = false
            )
            ErrorCode.TORRENT_METADATA -> DetailedDiagnosis(
                errorCode = detectedCode,
                recoveryAction = RecoveryAction.RETRY_NOW,
                category = ErrorCategory.GENERIC,
                isTransient = true
            )
            ErrorCode.GENERIC -> DetailedDiagnosis(
                errorCode = ErrorCode.GENERIC,
                recoveryAction = if (text.contains("unsupported url")) RecoveryAction.OPEN_BROWSER_SNIFFER else RecoveryAction.RETRY_NOW,
                category = ErrorCategory.GENERIC,
                isTransient = false
            )
        }
    }

    fun classify(rawError: String): DiagnosticAdvice {
        val detailed = diagnoseDetailed(rawError)
        val legacyAction = when (detailed.recoveryAction) {
            RecoveryAction.RELOGIN_BROWSER -> DiagnosticAction.OPEN_PRIVACY_SETTINGS
            RecoveryAction.RETRY_LOWER_QUALITY, RecoveryAction.FREE_STORAGE -> DiagnosticAction.RETRY_LOWER_QUALITY
            else -> DiagnosticAction.RETRY_NOW
        }
        return DiagnosticAdvice(
            category = detailed.category,
            action = legacyAction,
            isTransientForAutoRetry = detailed.isTransient
        )
    }
}
