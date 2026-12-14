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

data class DiagnosticAdvice(
    val category: ErrorCategory,
    val action: DiagnosticAction,
    val isTransientForAutoRetry: Boolean
)

object ErrorDiagnostics {

    fun classify(rawError: String): DiagnosticAdvice {
        val text = rawError.lowercase(Locale.US)
        return when {
            text.contains("no space") ||
                text.contains("enospc") ||
                text.contains("disk full") ||
                text.contains("storage") -> {
                DiagnosticAdvice(
                    category = ErrorCategory.STORAGE_FULL,
                    action = DiagnosticAction.RETRY_LOWER_QUALITY,
                    isTransientForAutoRetry = false
                )
            }

            text.contains("sign in to confirm") ||
                text.contains("bot") ||
                text.contains("429") ||
                text.contains("too many requests") ||
                text.contains("po_token") ||
                text.contains("rate limit") -> {
                DiagnosticAdvice(
                    category = ErrorCategory.RATE_LIMIT_BOT,
                    action = DiagnosticAction.OPEN_PRIVACY_SETTINGS,
                    isTransientForAutoRetry = false
                )
            }

            text.contains("login required") ||
                text.contains("cookies") ||
                text.contains("logged in") ||
                text.contains("authentication") ||
                text.contains("requested content is not available") ||
                text.contains("401") ||
                text.contains("403") ||
                text.contains("private") ||
                text.contains("members-only") -> {
                DiagnosticAdvice(
                    category = ErrorCategory.AUTH_COOKIES,
                    action = DiagnosticAction.OPEN_PRIVACY_SETTINGS,
                    isTransientForAutoRetry = false
                )
            }

            text.contains("video unavailable") ||
                text.contains("404") ||
                text.contains("removed") ||
                text.contains("geo-restricted") -> {
                DiagnosticAdvice(
                    category = ErrorCategory.UNAVAILABLE_PRIVATE,
                    action = DiagnosticAction.RETRY_NOW,
                    isTransientForAutoRetry = false
                )
            }

            text.contains("requested format is not available") ||
                text.contains("ffmpeg") ||
                text.contains("remux") ||
                text.contains("codec") -> {
                DiagnosticAdvice(
                    category = ErrorCategory.FORMAT_UNSUPPORTED,
                    action = DiagnosticAction.RETRY_LOWER_QUALITY,
                    isTransientForAutoRetry = false
                )
            }

            text.contains("timed out") ||
                text.contains("timeout") ||
                text.contains("reset by peer") ||
                text.contains("broken pipe") ||
                text.contains("unable to resolve") ||
                text.contains("500") ||
                text.contains("502") ||
                text.contains("503") ||
                text.contains("504") ||
                text.contains("socket") ||
                text.contains("network") -> {
                DiagnosticAdvice(
                    category = ErrorCategory.NETWORK_TIMEOUT,
                    action = DiagnosticAction.RETRY_NOW,
                    isTransientForAutoRetry = true
                )
            }

            else -> DiagnosticAdvice(
                category = ErrorCategory.GENERIC,
                action = DiagnosticAction.RETRY_NOW,
                isTransientForAutoRetry = false
            )
        }
    }
}
