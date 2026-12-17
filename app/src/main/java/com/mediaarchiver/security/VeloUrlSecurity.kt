package com.mediaarchiver.security

import java.io.File
import java.security.MessageDigest
import java.util.Locale

object VeloUrlSecurity {

    private val SENSITIVE_QUERY_KEYS = setOf(
        "token", "access_token", "refresh_token", "id_token", "auth",
        "sig", "signature", "expires", "expire", "exp", "key", "api_key",
        "apikey", "secret", "password", "pass", "cookie", "cookies",
        "session", "sid", "phpsessid", "x-amz-signature", "x-amz-credential",
        "x-amz-security-token", "x-goog-signature", "x-goog-credential",
        "policy", "hash", "hmac", "oauth_token", "code"
    )

    private val RANGE_PATTERN = Regex("""\[(\d{1,5})-(\d{1,5})\]""")

    /**
     * Strictly removes path traversal sequences (../, ..\), directory separators,
     * control characters, and OS-forbidden filename characters.
     */
    fun sanitizeFileName(raw: String, maxLength: Int = 120): String {
        var cleaned = raw
            .replace("\u0000", "")
            .replace("..\\", "_")
            .replace("../", "_")
            .replace("/..", "_")
            .replace("\\..", "_")
            .replace(Regex("""[\r\n\t]+"""), " ")
            .replace(Regex("""[\\/:*?"<>|]+"""), "_")

        // Collapse any remaining ".." runs that could look like parent segments
        while (cleaned.contains("..")) {
            cleaned = cleaned.replace("..", ".")
        }

        cleaned = cleaned
            .replace(Regex("""\s{2,}"""), " ")
            .replace(Regex("""_{2,}"""), "_")
            .trim(' ', '.', '_', '-')

        if (cleaned == "." || cleaned == "..") {
            cleaned = ""
        }
        return cleaned.take(maxLength).trimEnd(' ', '.', '_', '-')
    }

    /**
     * Redacts sensitive query parameters and Basic Auth credentials from URLs before logging/tracing.
     */
    fun redactSensitiveUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""

        // Mask user:password@ in URL authority
        val withoutCreds = trimmed.replace(
            Regex("""([a-zA-Z][a-zA-Z0-9+.-]*://)([^/@\s]+):([^/@\s]+)@"""),
            "$1***:***@"
        )

        val qIdx = withoutCreds.indexOf('?')
        if (qIdx < 0 || qIdx >= withoutCreds.length - 1) return withoutCreds

        val base = withoutCreds.substring(0, qIdx)
        val fragmentIdx = withoutCreds.indexOf('#', qIdx)
        val query = if (fragmentIdx >= 0) {
            withoutCreds.substring(qIdx + 1, fragmentIdx)
        } else {
            withoutCreds.substring(qIdx + 1)
        }
        val fragment = if (fragmentIdx >= 0) withoutCreds.substring(fragmentIdx) else ""

        val maskedParams = query.split('&').joinToString("&") { pair ->
            val eqIdx = pair.indexOf('=')
            if (eqIdx <= 0) {
                pair
            } else {
                val key = pair.substring(0, eqIdx)
                val lowerKey = key.lowercase(Locale.US)
                val isSensitive = lowerKey in SENSITIVE_QUERY_KEYS ||
                    lowerKey.contains("token") ||
                    lowerKey.contains("secret") ||
                    lowerKey.contains("signature") ||
                    lowerKey.contains("auth") ||
                    lowerKey.contains("cookie") ||
                    lowerKey.contains("password")
                if (isSensitive) "$key=***" else pair
            }
        }
        return "$base?$maskedParams$fragment"
    }

    /**
     * Strips Cookie/Authorization header values from arbitrary diagnostic strings.
     */
    fun redactCookiesAndSecrets(text: String): String {
        return text
            .replace(Regex("""(?im)^(cookie|set-cookie|authorization|x-csrftoken)\s*:\s*.*$"""), "$1: [REDACTED]")
            .replace(Regex("""(?i)(cookie|authorization|bearer|basic|x-csrftoken)\s+[A-Za-z0-9+/=._-]{8,}"""), "$1 [REDACTED]")
            .replace(Regex("""(?i)(csrftoken|_pinterest_sess|_auth|_b|sessionid|sid)\s*=\s*[^;\s&"']+"""), "$1=[REDACTED]")
    }

    fun isInsecureHttpUrl(url: String): Boolean {
        val lower = url.trim().lowercase(Locale.US)
        return lower.startsWith("http://")
    }

    fun isExecutableOrPackage(fileName: String, mimeType: String, url: String = ""): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val urlExt = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('/', "")
            .substringAfterLast('.', "")
            .lowercase(Locale.US)
        val lowerMime = mimeType.lowercase(Locale.US)
        val execExts = setOf("apk", "apks", "xapk", "exe", "msi", "bat", "cmd", "sh", "dmg")
        return ext in execExts ||
            urlExt in execExts ||
            lowerMime == "application/vnd.android.package-archive" ||
            lowerMime == "application/x-msdownload" ||
            lowerMime == "application/x-dosexec"
    }

    /**
     * Expands bracketed numeric ranges like `https://example.com/file_[001-010].jpg`
     * up to 500 items safely per pattern.
     */
    fun expandPatternRanges(rawLine: String, maxExpansion: Int = 500): List<String> {
        val line = rawLine.trim()
        if (line.isBlank()) return emptyList()
        val match = RANGE_PATTERN.find(line) ?: return listOf(line)
        val startStr = match.groupValues[1]
        val endStr = match.groupValues[2]
        val startNum = startStr.toIntOrNull() ?: return listOf(line)
        val endNum = endStr.toIntOrNull() ?: return listOf(line)
        if (endNum < startNum) return listOf(line)

        val width = if (startStr.startsWith("0") && startStr.length > 1) startStr.length else 0
        val count = (endNum - startNum + 1).coerceAtMost(maxExpansion)
        val prefix = line.substring(0, match.range.first)
        val suffix = line.substring(match.range.last + 1)
        return (0 until count).map { offset ->
            val n = startNum + offset
            val formatted = if (width > 0) n.toString().padStart(width, '0') else n.toString()
            "$prefix$formatted$suffix"
        }
    }

    fun detectChecksumAlgorithm(expected: String): String? {
        val clean = expected.trim().lowercase(Locale.US)
        if (!clean.matches(Regex("[0-9a-f]+"))) return null
        return when (clean.length) {
            32 -> "MD5"
            40 -> "SHA-1"
            64 -> "SHA-256"
            else -> null
        }
    }

    fun computeFileChecksum(file: File, algorithm: String): String {
        val digestAlgo = when (algorithm.uppercase(Locale.US)) {
            "MD5" -> "MD5"
            "SHA1", "SHA-1" -> "SHA-1"
            else -> "SHA-256"
        }
        val md = MessageDigest.getInstance(digestAlgo)
        val buf = ByteArray(64 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifyChecksum(file: File, expected: String, algorithmHint: String = ""): Boolean {
        val cleanExpected = expected.trim().lowercase(Locale.US)
        if (cleanExpected.isBlank()) return true
        val algo = algorithmHint.takeIf { it.isNotBlank() }
            ?: detectChecksumAlgorithm(cleanExpected)
            ?: "SHA-256"
        val actual = computeFileChecksum(file, algo)
        return actual.equals(cleanExpected, ignoreCase = true)
    }
}
