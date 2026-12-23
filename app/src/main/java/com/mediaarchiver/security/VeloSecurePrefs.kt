package com.mediaarchiver.security

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.webkit.CookieManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import androidx.webkit.CookieManagerCompat
import androidx.webkit.WebViewFeature
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

enum class AccountStatus {
    SIGNED_IN,
    UNVERIFIED,
    EXPIRED,
    SIGNED_OUT
}

data class SiteCookieEntry(
    val domain: String,
    val lineCount: Int,
    val updatedAtMs: Long,
    val lastVerifiedAtMs: Long = 0L,
    val preferredUserAgent: String = "",
    val status: AccountStatus = AccountStatus.SIGNED_IN
)

data class PlatformAccountPreset(
    val domain: String,
    val displayName: String,
    val loginUrl: String,
    val verifyUrl: String,
    val supportsEmbeddedLogin: Boolean = true
)

data class PlatformAccountItem(
    val domain: String,
    val displayName: String,
    val loginUrl: String,
    val verifyUrl: String,
    val status: AccountStatus,
    val cookieCount: Int,
    val updatedAtMs: Long,
    val lastVerifiedAtMs: Long = 0L,
    val preferredUserAgent: String = "",
    val isCustom: Boolean = false,
    val supportsEmbeddedLogin: Boolean = true
)

object VeloSecurePrefs {

    private const val PREF_FILE = "velo_secure_prefs"
    private const val LEGACY_PREF_FILE = "contentslayer_prefs"
    private const val KEY_PO_TOKEN = "po_token"
    private const val KEY_VISITOR_DATA = "visitor_data"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_APP_LOCK = "app_lock_enabled"
    private const val KEY_BIOMETRIC_LOCK = "biometric_lock_enabled"
    private const val KEY_ACCOUNTS_BIOMETRIC_LOCK = "accounts_biometric_lock"
    private const val KEY_DECOY_PIN_HASH = "decoy_pin_hash"
    private const val KEY_DECOY_PIN_SALT = "decoy_pin_salt"
    private const val KEY_SITE_DOMAINS = "site_cookie_domains"
    private const val SITE_COOKIE_PREFIX = "site_cookie_body_"
    private const val SITE_COOKIE_TIME_PREFIX = "site_cookie_time_"
    private const val SITE_COOKIE_STATUS_PREFIX = "site_cookie_status_"
    private const val SITE_COOKIE_VERIFIED_PREFIX = "site_cookie_verified_"
    private const val SITE_COOKIE_UA_PREFIX = "site_cookie_ua_"

    val PLATFORM_ACCOUNT_PRESETS: List<PlatformAccountPreset>
        get() = com.mediaarchiver.engine.FlavorEngineProvider.backend.accountPresets

    val SUPPORTED_COOKIE_DOMAINS: List<String>
        get() = com.mediaarchiver.engine.FlavorEngineProvider.backend.supportedCookieDomains

    @Volatile
    private var cachedPrefs: SharedPreferences? = null

    private fun getPrefs(context: Context): SharedPreferences {
        cachedPrefs?.let { return it }
        synchronized(this) {
            cachedPrefs?.let { return it }
            val appCtx = context.applicationContext
            val created = try {
                val masterKey = MasterKey.Builder(appCtx)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    appCtx,
                    PREF_FILE,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            } catch (_: Exception) {
                try {
                    appCtx.deleteSharedPreferences(PREF_FILE)
                } catch (_: Exception) {}
                appCtx.getSharedPreferences(PREF_FILE, Context.MODE_PRIVATE)
            }
            migrateLegacyTokensIfNeeded(appCtx, created)
            cachedPrefs = created
            return created
        }
    }

    private fun migrateLegacyTokensIfNeeded(ctx: Context, secure: SharedPreferences) {
        val legacy = ctx.getSharedPreferences(LEGACY_PREF_FILE, Context.MODE_PRIVATE)
        val legacyPo = legacy.getString(KEY_PO_TOKEN, null)
        val legacyVisitor = legacy.getString(KEY_VISITOR_DATA, null)
        if (!legacyPo.isNullOrBlank() || !legacyVisitor.isNullOrBlank()) {
            secure.edit().apply {
                if (!legacyPo.isNullOrBlank() && secure.getString(KEY_PO_TOKEN, null).isNullOrBlank()) {
                    putString(KEY_PO_TOKEN, legacyPo.trim())
                }
                if (!legacyVisitor.isNullOrBlank() && secure.getString(KEY_VISITOR_DATA, null).isNullOrBlank()) {
                    putString(KEY_VISITOR_DATA, legacyVisitor.trim())
                }
            }.apply()
            legacy.edit().remove(KEY_PO_TOKEN).remove(KEY_VISITOR_DATA).apply()
        }
    }

    // ---------- PO Token & Visitor Data ----------

    fun getPoToken(ctx: Context): String = getPrefs(ctx).getString(KEY_PO_TOKEN, "") ?: ""

    fun setPoToken(ctx: Context, value: String) {
        getPrefs(ctx).edit().putString(KEY_PO_TOKEN, value.trim()).apply()
    }

    fun getVisitorData(ctx: Context): String = getPrefs(ctx).getString(KEY_VISITOR_DATA, "") ?: ""

    fun setVisitorData(ctx: Context, value: String) {
        getPrefs(ctx).edit().putString(KEY_VISITOR_DATA, value.trim()).apply()
    }

    // ---------- App Lock & Biometric Lock ----------

    fun isAppLockEnabled(ctx: Context): Boolean =
        getPrefs(ctx).getBoolean(KEY_APP_LOCK, false) && hasPin(ctx)

    fun setAppLockEnabled(ctx: Context, enabled: Boolean) {
        getPrefs(ctx).edit().putBoolean(KEY_APP_LOCK, enabled && hasPin(ctx)).apply()
    }

    fun isBiometricEnabled(ctx: Context): Boolean =
        getPrefs(ctx).getBoolean(KEY_BIOMETRIC_LOCK, true)

    fun setBiometricEnabled(ctx: Context, enabled: Boolean) {
        getPrefs(ctx).edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
    }

    fun isAccountsBiometricLockEnabled(ctx: Context): Boolean =
        getPrefs(ctx).getBoolean(KEY_ACCOUNTS_BIOMETRIC_LOCK, false)

    fun setAccountsBiometricLockEnabled(ctx: Context, enabled: Boolean) {
        getPrefs(ctx).edit().putBoolean(KEY_ACCOUNTS_BIOMETRIC_LOCK, enabled).apply()
    }

    fun hasPin(ctx: Context): Boolean =
        !getPrefs(ctx).getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun setPin(ctx: Context, pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length !in 4..6 || !clean.all { it.isDigit() }) return false
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val salt = Base64.getEncoder().encodeToString(saltBytes)
        val hash = sha256(clean, salt)
        getPrefs(ctx).edit()
            .putString(KEY_PIN_SALT, salt)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_APP_LOCK, true)
            .apply()
        return true
    }

    fun verifyPin(ctx: Context, pin: String): Boolean {
        val prefs = getPrefs(ctx)
        val salt = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expected = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return sha256(pin.trim(), salt) == expected
    }

    enum class PinVerifyResult { INVALID, PRIMARY, DECOY }

    fun hasDecoyPin(ctx: Context): Boolean =
        !getPrefs(ctx).getString(KEY_DECOY_PIN_HASH, null).isNullOrBlank()

    fun setDecoyPin(ctx: Context, pin: String): Boolean {
        val clean = pin.trim()
        if (clean.length !in 4..6 || !clean.all { it.isDigit() }) return false
        if (verifyPin(ctx, clean)) return false
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val salt = Base64.getEncoder().encodeToString(saltBytes)
        val hash = sha256(clean, salt)
        getPrefs(ctx).edit()
            .putString(KEY_DECOY_PIN_SALT, salt)
            .putString(KEY_DECOY_PIN_HASH, hash)
            .apply()
        return true
    }

    fun clearDecoyPin(ctx: Context) {
        getPrefs(ctx).edit()
            .remove(KEY_DECOY_PIN_SALT)
            .remove(KEY_DECOY_PIN_HASH)
            .apply()
    }

    fun verifyPinKind(ctx: Context, pin: String): PinVerifyResult {
        val clean = pin.trim()
        if (verifyPin(ctx, clean)) return PinVerifyResult.PRIMARY
        val prefs = getPrefs(ctx)
        val decoySalt = prefs.getString(KEY_DECOY_PIN_SALT, null)
        val decoyExpected = prefs.getString(KEY_DECOY_PIN_HASH, null)
        if (!decoySalt.isNullOrBlank() && !decoyExpected.isNullOrBlank()) {
            if (sha256(clean, decoySalt) == decoyExpected) return PinVerifyResult.DECOY
        }
        return PinVerifyResult.INVALID
    }

    fun clearLock(ctx: Context) {
        getPrefs(ctx).edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .remove(KEY_DECOY_PIN_SALT)
            .remove(KEY_DECOY_PIN_HASH)
            .putBoolean(KEY_APP_LOCK, false)
            .apply()
    }

    private fun sha256(pin: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest("$salt:$pin".toByteArray(Charsets.UTF_8))
        return Base64.getEncoder().encodeToString(digest)
    }

    // ---------- Per-Site Accounts & Cookies Manager ----------

    data class WebViewCookieSaveResult(
        val saved: Boolean,
        val cookieCount: Int,
        val missingSessionCookie: Boolean,
        val targetDomain: String
    )

    data class SessionDetectionResult(
        val domain: String,
        val cookieCount: Int,
        val hasSessionCookie: Boolean
    )

    data class ParsedCookieImport(
        val valid: Boolean,
        val count: Int,
        val netscapeBody: String
    )

    data class NetscapeCookieRecord(
        val domain: String,
        val includeSubdomains: Boolean,
        val path: String,
        val secure: Boolean,
        val expirySec: Long,
        val httpOnly: Boolean,
        val name: String,
        val value: String
    ) {
        fun toNetscapeLine(): String {
            val prefix = if (httpOnly) "#HttpOnly_" else ""
            val sub = if (includeSubdomains) "TRUE" else "FALSE"
            val sec = if (secure) "TRUE" else "FALSE"
            return "$prefix$domain\t$sub\t$path\t$sec\t$expirySec\t$name\t$value"
        }
    }

    fun relatedUrlsForDomain(rawDomainOrUrl: String, currentPageUrl: String? = null): List<String> {
        val normalized = normalizeDomain(rawDomainOrUrl)
        val urls = LinkedHashSet<String>()
        currentPageUrl?.trim()?.takeIf {
            it.startsWith("http://", true) || it.startsWith("https://", true)
        }?.let { urls.add(it) }

        when {
            normalized == "x.com" || normalized.endsWith(".x.com") ||
                normalized == "twitter.com" || normalized.endsWith(".twitter.com") -> {
                urls.addAll(
                    listOf(
                        "https://x.com/",
                        "https://www.x.com/",
                        "https://mobile.x.com/",
                        "https://twitter.com/",
                        "https://mobile.twitter.com/"
                    )
                )
            }
            normalized == "instagram.com" || normalized.endsWith(".instagram.com") || normalized == "instagr.am" -> {
                urls.addAll(
                    listOf(
                        "https://www.instagram.com/",
                        "https://instagram.com/",
                        "https://i.instagram.com/"
                    )
                )
            }
            normalized == "facebook.com" || normalized.endsWith(".facebook.com") || normalized == "fb.com" -> {
                urls.addAll(
                    listOf(
                        "https://m.facebook.com/",
                        "https://www.facebook.com/",
                        "https://facebook.com/",
                        "https://mbasic.facebook.com/",
                        "https://fb.com/"
                    )
                )
            }
            normalized == "tiktok.com" || normalized.endsWith(".tiktok.com") -> {
                urls.addAll(
                    listOf(
                        "https://www.tiktok.com/",
                        "https://tiktok.com/",
                        "https://m.tiktok.com/"
                    )
                )
            }
            normalized == "reddit.com" || normalized.endsWith(".reddit.com") -> {
                urls.addAll(
                    listOf(
                        "https://www.reddit.com/",
                        "https://reddit.com/",
                        "https://old.reddit.com/",
                        "https://oauth.reddit.com/"
                    )
                )
            }
            normalized == "t.me" || normalized.endsWith("telegram.org") || normalized.endsWith("telegram.me") -> {
                urls.addAll(
                    listOf(
                        "https://web.telegram.org/",
                        "https://t.me/",
                        "https://telegram.org/"
                    )
                )
            }
            normalized == "twitch.tv" || normalized.endsWith(".twitch.tv") -> {
                urls.addAll(
                    listOf(
                        "https://www.twitch.tv/",
                        "https://twitch.tv/",
                        "https://id.twitch.tv/"
                    )
                )
            }
            normalized == "bilibili.com" || normalized.endsWith(".bilibili.com") -> {
                urls.addAll(
                    listOf(
                        "https://www.bilibili.com/",
                        "https://bilibili.com/",
                        "https://passport.bilibili.com/"
                    )
                )
            }
            normalized == "pinterest.com" || normalized.endsWith(".pinterest.com") || normalized == "pin.it" -> {
                urls.addAll(
                    listOf(
                        "https://www.pinterest.com/",
                        "https://pinterest.com/",
                        "https://in.pinterest.com/",
                        "https://uk.pinterest.com/"
                    )
                )
            }
            normalized == "vimeo.com" || normalized.endsWith(".vimeo.com") -> {
                urls.addAll(
                    listOf(
                        "https://vimeo.com/",
                        "https://www.vimeo.com/"
                    )
                )
            }
            normalized == "soundcloud.com" || normalized.endsWith(".soundcloud.com") -> {
                urls.addAll(
                    listOf(
                        "https://soundcloud.com/",
                        "https://www.soundcloud.com/"
                    )
                )
            }
            normalized.isNotBlank() -> {
                urls.add("https://$normalized/")
                urls.add("https://www.$normalized/")
            }
        }
        return urls.toList()
    }

    fun canonicalPlatformDomain(rawDomainOrUrl: String): String {
        val d = normalizeDomain(rawDomainOrUrl)
        if (!com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) {
            return when {
                d.endsWith(".archive.org") -> "archive.org"
                d.endsWith(".vimeo.com") -> "vimeo.com"
                d.endsWith(".soundcloud.com") -> "soundcloud.com"
                d.endsWith(".github.com") -> "github.com"
                d.endsWith(".dropbox.com") -> "dropbox.com"
                d == "docs.google.com" || d.endsWith("drive.google.com") -> "drive.google.com"
                else -> d
            }
        }
        return when {
            d == "twitter.com" || d.endsWith(".twitter.com") || d.endsWith(".x.com") -> "x.com"
            d == "instagr.am" || d.endsWith(".instagram.com") -> "instagram.com"
            d == "fb.com" || d.endsWith(".facebook.com") -> "facebook.com"
            d.endsWith(".tiktok.com") -> "tiktok.com"
            d.endsWith(".reddit.com") -> "reddit.com"
            d.endsWith("telegram.org") || d.endsWith("telegram.me") || d.endsWith("telegram.dog") -> "t.me"
            d.endsWith(".twitch.tv") -> "twitch.tv"
            d.endsWith(".bilibili.com") -> "bilibili.com"
            d == "pin.it" || d == "pinterest.com" || d.endsWith(".pinterest.com") ||
                d.startsWith("pinterest.") -> "pinterest.com"
            d.endsWith(".vimeo.com") -> "vimeo.com"
            d.endsWith(".soundcloud.com") -> "soundcloud.com"
            d == "youtu.be" || d.endsWith("youtube.com") || d == "accounts.google.com" -> "youtube.com"
            else -> d
        }
    }

    fun isGoogleOrYoutubeUrl(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        if (!com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) {
            return host == "accounts.google.com"
        }
        return host == "accounts.google.com" ||
            host.endsWith("youtube.com") ||
            host == "youtu.be" ||
            host.endsWith("youtube-nocookie.com")
    }

    fun hasRequiredSessionCookie(canonicalDomain: String, cookieNames: Set<String>): Boolean {
        if (cookieNames.isEmpty()) return false
        val lowerNames = cookieNames.map { it.lowercase(Locale.US) }.toSet()
        if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) {
            when (canonicalDomain) {
                "x.com" -> return "auth_token" in lowerNames
                "instagram.com" -> return "sessionid" in lowerNames
                "facebook.com" -> return "c_user" in lowerNames && "xs" in lowerNames
                "tiktok.com" -> return "sessionid" in lowerNames || "sid_tt" in lowerNames || "sessionid_ss" in lowerNames
                "reddit.com" -> return "reddit_session" in lowerNames || "token_v2" in lowerNames
                "t.me" -> return "stel_ssid" in lowerNames || "stel_token" in lowerNames || "user_auth" in lowerNames
                "twitch.tv" -> return "auth-token" in lowerNames
                "bilibili.com" -> return "sessdata" in lowerNames
                "pinterest.com" -> return "_pinterest_sess" in lowerNames || "_auth" in lowerNames
                "youtube.com" -> return "sid" in lowerNames || "__secure-1psid" in lowerNames || "__secure-3psid" in lowerNames || "sapisid" in lowerNames
            }
        }
        return when (canonicalDomain) {
            "vimeo.com" -> "vimeo" in lowerNames || "vuid" in lowerNames
            "soundcloud.com" -> "oauth_token" in lowerNames
            "github.com" -> "user_session" in lowerNames || "logged_in" in lowerNames
            else -> lowerNames.any { name ->
                name.contains("sess") || name.contains("auth") || name.contains("token") ||
                    name.contains("sid") || name.contains("login") || name.contains("jwt")
            }
        }
    }

    fun inspectWebViewCookieJar(
        rawDomainOrUrl: String,
        cookieHeadersByUrl: Map<String, String>
    ): SessionDetectionResult {
        val canonical = canonicalPlatformDomain(rawDomainOrUrl)
        val names = LinkedHashSet<String>()
        cookieHeadersByUrl.values.forEach { header ->
            header.split(';').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val name = pair.substring(0, idx).trim()
                    val value = pair.substring(idx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        names.add(name)
                    }
                }
            }
        }
        return SessionDetectionResult(
            domain = canonical,
            cookieCount = names.size,
            hasSessionCookie = hasRequiredSessionCookie(canonical, names)
        )
    }

    fun normalizeDomain(rawDomain: String): String {
        val trimmed = rawDomain.trim().lowercase(Locale.US)
        val extracted = if (trimmed.contains("://")) {
            Uri.parse(trimmed).host.orEmpty()
        } else {
            trimmed.substringBefore('/')
        }
        return extracted
            .removePrefix("www.")
            .removePrefix("m.")
            .removePrefix("mobile.")
            .replace(Regex("[^a-z0-9.-]"), "")
    }

    fun setSiteCookies(
        ctx: Context,
        rawDomain: String,
        content: String,
        userAgent: String? = null
    ): Boolean {
        val domain = canonicalPlatformDomain(rawDomain)
        val cleanContent = content.trim()
        if (domain.isBlank() || cleanContent.isBlank()) return false
        val prefs = getPrefs(ctx)
        val existingDomains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existingDomains.add(domain)
        val editor = prefs.edit()
            .putStringSet(KEY_SITE_DOMAINS, existingDomains)
            .putString("$SITE_COOKIE_PREFIX$domain", cleanContent)
            .putLong("$SITE_COOKIE_TIME_PREFIX$domain", System.currentTimeMillis())
            .putLong("$SITE_COOKIE_VERIFIED_PREFIX$domain", System.currentTimeMillis())
            .putString("$SITE_COOKIE_STATUS_PREFIX$domain", AccountStatus.SIGNED_IN.name)
        if (!userAgent.isNullOrBlank()) {
            editor.putString("$SITE_COOKIE_UA_PREFIX$domain", userAgent.trim())
        }
        editor.apply()
        writeSiteCookieFile(ctx, domain, cleanContent)
        return true
    }

    fun getSiteUserAgent(ctx: Context, rawDomainOrUrl: String): String {
        val canonical = canonicalPlatformDomain(rawDomainOrUrl)
        if (canonical.isBlank()) return ""
        return getPrefs(ctx).getString("$SITE_COOKIE_UA_PREFIX$canonical", "") ?: ""
    }

    fun setSiteUserAgent(ctx: Context, rawDomainOrUrl: String, userAgent: String) {
        val canonical = canonicalPlatformDomain(rawDomainOrUrl)
        if (canonical.isBlank() || userAgent.isBlank()) return
        getPrefs(ctx).edit().putString("$SITE_COOKIE_UA_PREFIX$canonical", userAgent.trim()).apply()
    }

    /**
     * Reads full cookie attributes from WebView CookieManager using CookieManagerCompat.getCookieInfo
     * when supported (preserving exact Domain, Path, Secure, HttpOnly, and real Expires/Max-Age),
     * falling back cleanly to CookieManager.getCookie(url) on older WebView builds.
     */
    fun saveFromCookieManager(
        ctx: Context,
        rawDomainOrUrl: String,
        currentPageUrl: String? = null,
        userAgent: String? = null,
        requireSessionCookie: Boolean = true
    ): WebViewCookieSaveResult {
        val canonical = canonicalPlatformDomain(rawDomainOrUrl)
        if (canonical.isBlank()) {
            return WebViewCookieSaveResult(false, 0, true, canonical)
        }
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }

        val relatedUrls = relatedUrlsForDomain(canonical, currentPageUrl)
        val records = LinkedHashMap<String, NetscapeCookieRecord>()
        val collectedNames = LinkedHashSet<String>()
        val defaultExpiry = (System.currentTimeMillis() / 1000L) + 365L * 24L * 3600L

        val supportsCookieInfo = runCatching {
            WebViewFeature.isFeatureSupported(WebViewFeature.GET_COOKIE_INFO)
        }.getOrDefault(false)

        if (supportsCookieInfo) {
            relatedUrls.forEach { url ->
                val infoList = runCatching { CookieManagerCompat.getCookieInfo(cm, url) }.getOrNull().orEmpty()
                infoList.forEach { setCookieLine ->
                    parseSetCookieToRecord(setCookieLine, url, defaultExpiry)?.let { rec ->
                        collectedNames.add(rec.name)
                        records["${rec.domain}|${rec.path}|${rec.name}"] = rec
                    }
                }
            }
        }

        // Supplement / fallback with CookieManager.getCookie() for any cookie not returned by getCookieInfo
        relatedUrls.forEach { url ->
            val header = cm.getCookie(url).orEmpty()
            if (header.isBlank()) return@forEach
            val host = normalizeDomain(url).ifBlank { canonical }
            val netscapeDomain = ".$host"
            val isHttps = url.trim().startsWith("https://", ignoreCase = true)
            header.split(';').forEach { pair ->
                val trimmed = pair.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0) {
                    val name = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        collectedNames.add(name)
                        val exactKey = records.keys.firstOrNull { it.endsWith("|$name") }
                        if (exactKey == null) {
                            records["$netscapeDomain|/|$name"] = NetscapeCookieRecord(
                                domain = netscapeDomain,
                                includeSubdomains = true,
                                path = "/",
                                secure = isHttps,
                                expirySec = defaultExpiry,
                                httpOnly = false,
                                name = name,
                                value = value
                            )
                        }
                    }
                }
            }
        }

        if (records.isEmpty()) {
            return WebViewCookieSaveResult(false, 0, true, canonical)
        }

        val hasSession = hasRequiredSessionCookie(canonical, collectedNames)
        if (requireSessionCookie && !hasSession) {
            return WebViewCookieSaveResult(
                saved = false,
                cookieCount = collectedNames.size,
                missingSessionCookie = true,
                targetDomain = canonical
            )
        }

        val lines = ArrayList<String>(records.size + 2)
        lines.add("# Netscape HTTP Cookie File")
        lines.add("# Velo Encrypted Account Cookies")
        records.values.forEach { lines.add(it.toNetscapeLine()) }

        val ok = setSiteCookies(ctx, canonical, lines.joinToString("\n"), userAgent = userAgent)
        return WebViewCookieSaveResult(
            saved = ok,
            cookieCount = records.size,
            missingSessionCookie = !hasSession,
            targetDomain = canonical
        )
    }

    /**
     * Merges `Set-Cookie` headers from HTTP responses back into stored site cookies so active sessions never go stale.
     */
    fun mergeSetCookieHeaders(ctx: Context, url: String, setCookieHeaders: List<String>) {
        if (setCookieHeaders.isEmpty()) return
        val canonical = canonicalPlatformDomain(url)
        if (canonical.isBlank()) return
        val prefs = getPrefs(ctx)
        val existingDomains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet()).orEmpty()
        if (canonical !in existingDomains) return

        val existingBody = prefs.getString("$SITE_COOKIE_PREFIX$canonical", null).orEmpty()
        val records = parseNetscapeRecords(existingBody)
        val defaultExpiry = (System.currentTimeMillis() / 1000L) + 365L * 24L * 3600L
        var updated = false

        setCookieHeaders.forEach { headerLine ->
            parseSetCookieToRecord(headerLine, url, defaultExpiry)?.let { rec ->
                val key = "${rec.domain}|${rec.path}|${rec.name}"
                if (rec.value.isBlank() || rec.value.equals("deleted", ignoreCase = true) || rec.expirySec in 1L..10L) {
                    if (records.remove(key) != null) updated = true
                } else {
                    records[key] = rec
                    updated = true
                }
            }
        }

        if (updated && records.isNotEmpty()) {
            val lines = ArrayList<String>(records.size + 2)
            lines.add("# Netscape HTTP Cookie File")
            lines.add("# Velo Encrypted Account Cookies")
            records.values.forEach { lines.add(it.toNetscapeLine()) }
            setSiteCookies(ctx, canonical, lines.joinToString("\n"))
        }
    }

    fun getNetscapeRecordsForDomain(ctx: Context, rawDomainOrUrl: String): List<NetscapeCookieRecord> {
        val canonical = canonicalPlatformDomain(rawDomainOrUrl)
        if (canonical.isBlank()) return emptyList()
        val body = getPrefs(ctx).getString("$SITE_COOKIE_PREFIX$canonical", null).orEmpty()
        return parseNetscapeRecords(body).values.toList()
    }

    fun exportSiteCookiesMap(ctx: Context): Map<String, String> {
        val prefs = getPrefs(ctx)
        val domains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet()).orEmpty()
        val result = LinkedHashMap<String, String>()
        domains.forEach { domain ->
            val body = prefs.getString("$SITE_COOKIE_PREFIX$domain", null)
            if (!body.isNullOrBlank()) {
                result[domain] = body
            }
        }
        return result
    }

    private fun parseNetscapeRecords(body: String): LinkedHashMap<String, NetscapeCookieRecord> {
        val map = LinkedHashMap<String, NetscapeCookieRecord>()
        body.lines().forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@forEach
            val httpOnly = trimmed.startsWith("#HttpOnly_")
            val clean = if (httpOnly) trimmed.removePrefix("#HttpOnly_") else if (trimmed.startsWith("#")) return@forEach else trimmed
            val parts = clean.split('\t')
            if (parts.size >= 7 && parts[5].isNotBlank()) {
                val rec = NetscapeCookieRecord(
                    domain = parts[0].trim(),
                    includeSubdomains = parts[1].trim().equals("TRUE", ignoreCase = true),
                    path = parts[2].trim().ifBlank { "/" },
                    secure = parts[3].trim().equals("TRUE", ignoreCase = true),
                    expirySec = parts[4].trim().toLongOrNull() ?: 0L,
                    httpOnly = httpOnly,
                    name = parts[5].trim(),
                    value = parts[6].trim()
                )
                map["${rec.domain}|${rec.path}|${rec.name}"] = rec
            }
        }
        return map
    }

    private fun parseSetCookieToRecord(
        setCookieLine: String,
        sourceUrl: String,
        defaultExpirySec: Long
    ): NetscapeCookieRecord? {
        val segments = setCookieLine.split(';')
        val nameVal = segments.firstOrNull()?.trim() ?: return null
        val eqIdx = nameVal.indexOf('=')
        if (eqIdx <= 0) return null
        val name = nameVal.substring(0, eqIdx).trim()
        val value = nameVal.substring(eqIdx + 1).trim()
        if (name.isBlank()) return null

        val sourceHost = runCatching { Uri.parse(sourceUrl).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        var domain = if (sourceHost.isNotBlank()) ".$sourceHost" else ""
        var includeSub = true
        var path = "/"
        var secure = sourceUrl.startsWith("https://", ignoreCase = true)
        var httpOnly = false
        var expirySec = defaultExpirySec

        segments.drop(1).forEach { attr ->
            val trimmedAttr = attr.trim()
            val aEq = trimmedAttr.indexOf('=')
            val attrName = (if (aEq > 0) trimmedAttr.substring(0, aEq) else trimmedAttr).trim().lowercase(Locale.US)
            val attrVal = if (aEq > 0) trimmedAttr.substring(aEq + 1).trim() else ""
            when (attrName) {
                "domain" -> {
                    val cleanDom = attrVal.lowercase(Locale.US)
                    if (cleanDom.isNotBlank()) {
                        domain = if (cleanDom.startsWith(".")) cleanDom else ".$cleanDom"
                        includeSub = true
                    }
                }
                "path" -> if (attrVal.isNotBlank()) path = attrVal
                "secure" -> secure = true
                "httponly" -> httpOnly = true
                "max-age" -> {
                    val secs = attrVal.toLongOrNull()
                    if (secs != null) {
                        expirySec = if (secs <= 0L) 1L else (System.currentTimeMillis() / 1000L) + secs
                    }
                }
                "expires" -> {
                    parseHttpDateEpochSec(attrVal)?.let { expirySec = it }
                }
            }
        }

        if (domain.isBlank()) return null
        return NetscapeCookieRecord(
            domain = domain,
            includeSubdomains = includeSub,
            path = path,
            secure = secure,
            expirySec = expirySec,
            httpOnly = httpOnly,
            name = name,
            value = value
        )
    }

    private fun parseHttpDateEpochSec(raw: String): Long? {
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss z",
            "EEE, dd-MMM-yyyy HH:mm:ss z",
            "EEE, dd-MMM-yy HH:mm:ss z",
            "EEE MMM dd HH:mm:ss yyyy"
        )
        for (pattern in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("GMT")
                }
                val date = fmt.parse(raw.trim())
                if (date != null) return date.time / 1000L
            }
        }
        return null
    }

    fun saveWebViewCookiesByUrlMap(
        ctx: Context,
        rawDomainOrUrl: String,
        cookiesByUrl: Map<String, String>,
        requireSessionCookie: Boolean = true,
        userAgent: String? = null
    ): WebViewCookieSaveResult {
        val canonical = canonicalPlatformDomain(rawDomainOrUrl)
        if (canonical.isBlank() || cookiesByUrl.isEmpty()) {
            return WebViewCookieSaveResult(
                saved = false,
                cookieCount = 0,
                missingSessionCookie = true,
                targetDomain = canonical
            )
        }

        val expiry = (System.currentTimeMillis() / 1000L) + 365L * 24L * 3600L
        val deduped = LinkedHashMap<String, NetscapeCookieRecord>()
        val collectedNames = LinkedHashSet<String>()

        cookiesByUrl.forEach { (url, header) ->
            if (header.isBlank()) return@forEach
            val host = normalizeDomain(url).ifBlank { canonical }
            val netscapeDomain = ".$host"
            val isHttps = url.trim().startsWith("https://", ignoreCase = true)
            header.split(';').forEach { pair ->
                val trimmed = pair.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0) {
                    val name = trimmed.substring(0, eqIdx).trim()
                    val value = trimmed.substring(eqIdx + 1).trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        collectedNames.add(name)
                        deduped["$netscapeDomain|$name"] = NetscapeCookieRecord(
                            domain = netscapeDomain,
                            includeSubdomains = true,
                            path = "/",
                            secure = isHttps,
                            expirySec = expiry,
                            httpOnly = false,
                            name = name,
                            value = value
                        )
                    }
                }
            }
        }

        if (deduped.isEmpty()) {
            return WebViewCookieSaveResult(false, 0, true, canonical)
        }

        val hasSession = hasRequiredSessionCookie(canonical, collectedNames)
        if (requireSessionCookie && !hasSession) {
            return WebViewCookieSaveResult(
                saved = false,
                cookieCount = collectedNames.size,
                missingSessionCookie = true,
                targetDomain = canonical
            )
        }

        val lines = ArrayList<String>(deduped.size + 2)
        lines.add("# Netscape HTTP Cookie File")
        lines.add("# Velo Encrypted Account Cookies")
        deduped.values.forEach { lines.add(it.toNetscapeLine()) }

        val ok = setSiteCookies(ctx, canonical, lines.joinToString("\n"), userAgent = userAgent)
        return WebViewCookieSaveResult(
            saved = ok,
            cookieCount = deduped.size,
            missingSessionCookie = !hasSession,
            targetDomain = canonical
        )
    }

    fun parseAndValidateCookiesInput(rawText: String, targetDomain: String): ParsedCookieImport {
        val defaultDomain = if (com.mediaarchiver.BuildConfig.ENABLE_SOCIAL_RESOLVERS) "youtube.com" else "archive.org"
        val cleanDomain = canonicalPlatformDomain(targetDomain).ifBlank { defaultDomain }
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return ParsedCookieImport(valid = false, count = 0, netscapeBody = "")

        val netscapeLines = trimmed.lines().filter { line ->
            val t = line.trim()
            if (t.isEmpty()) return@filter false
            val body = if (t.startsWith("#HttpOnly_")) t.removePrefix("#HttpOnly_")
            else if (t.startsWith("#")) return@filter false
            else t
            val cols = body.split('\t')
            cols.size >= 7 && cols[0].isNotBlank() && cols[5].isNotBlank()
        }

        if (netscapeLines.isNotEmpty()) {
            val out = ArrayList<String>(netscapeLines.size + 2)
            out.add("# Netscape HTTP Cookie File")
            out.add("# Imported Velo Cookies")
            netscapeLines.forEach { out.add(it.trim()) }
            return ParsedCookieImport(valid = true, count = netscapeLines.size, netscapeBody = out.joinToString("\n"))
        }

        val expiry = (System.currentTimeMillis() / 1000L) + 365L * 24L * 3600L
        val out = ArrayList<String>()
        out.add("# Netscape HTTP Cookie File")
        out.add("# Imported Velo Cookies")
        var count = 0
        trimmed.split(';').forEach { pair ->
            val p = pair.trim()
            val eqIdx = p.indexOf('=')
            if (eqIdx > 0) {
                val name = p.substring(0, eqIdx).trim()
                val value = p.substring(eqIdx + 1).trim()
                if (name.isNotBlank() && value.isNotBlank() && !name.contains('\t') && !name.contains('\n')) {
                    out.add(".$cleanDomain\tTRUE\t/\tTRUE\t$expiry\t$name\t$value")
                    count++
                }
            }
        }
        return if (count > 0) {
            ParsedCookieImport(valid = true, count = count, netscapeBody = out.joinToString("\n"))
        } else {
            ParsedCookieImport(valid = false, count = 0, netscapeBody = "")
        }
    }

    fun saveWebViewCookiesAsNetscape(ctx: Context, rawDomain: String, rawCookieHeader: String): Int {
        val domain = canonicalPlatformDomain(rawDomain)
        if (domain.isBlank() || rawCookieHeader.isBlank()) return 0
        val res = saveWebViewCookiesByUrlMap(
            ctx = ctx,
            rawDomainOrUrl = domain,
            cookiesByUrl = mapOf("https://$domain/" to rawCookieHeader),
            requireSessionCookie = false
        )
        return if (res.saved) res.cookieCount else 0
    }

    fun setAccountStatus(ctx: Context, rawDomain: String, status: AccountStatus) {
        val domain = canonicalPlatformDomain(rawDomain)
        if (domain.isBlank()) return
        getPrefs(ctx).edit()
            .putString("$SITE_COOKIE_STATUS_PREFIX$domain", status.name)
            .putLong("$SITE_COOKIE_VERIFIED_PREFIX$domain", System.currentTimeMillis())
            .apply()
    }

    /**
     * Tolerant session verification:
     * - 401 or redirect straight to login/signin/accounts.google -> EXPIRED.
     * - Missing or locally-expired required session cookie -> EXPIRED.
     * - 403 / 429 / 5xx / generic redirects / IO timeouts -> UNVERIFIED (never wipes a valid session!).
     */
    fun verifyAccountSession(ctx: Context, rawDomain: String): AccountStatus {
        val domain = canonicalPlatformDomain(rawDomain)
        val prefs = getPrefs(ctx)
        val body = prefs.getString("$SITE_COOKIE_PREFIX$domain", null)
        if (body.isNullOrBlank()) {
            return AccountStatus.SIGNED_OUT
        }

        val records = parseNetscapeRecords(body).values
        val nowSec = System.currentTimeMillis() / 1000L
        val validRecords = records.filter { it.expirySec == 0L || it.expirySec > nowSec }
        val validNames = validRecords.map { it.name }.toSet()
        if (validRecords.isEmpty() || !hasRequiredSessionCookie(domain, validNames)) {
            setAccountStatus(ctx, domain, AccountStatus.EXPIRED)
            return AccountStatus.EXPIRED
        }

        val preset = PLATFORM_ACCOUNT_PRESETS.firstOrNull { it.domain == domain }
        val verifyUrl = preset?.verifyUrl ?: "https://$domain/"
        val cookieHeader = buildHeaderFromRecords(validRecords)
        if (cookieHeader.isBlank()) {
            setAccountStatus(ctx, domain, AccountStatus.EXPIRED)
            return AccountStatus.EXPIRED
        }

        val ua = getSiteUserAgent(ctx, domain).ifBlank {
            "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }

        val resultStatus = runCatching {
            val client = OkHttpClient.Builder()
                .followRedirects(false)
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(7, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(verifyUrl)
                .header("User-Agent", ua)
                .header("Accept", "text/html,application/xhtml+xml,*/*")
                .header("Cookie", cookieHeader)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val setCookies = resp.headers("Set-Cookie")
                if (setCookies.isNotEmpty()) {
                    mergeSetCookieHeaders(ctx, verifyUrl, setCookies)
                }
                val location = resp.header("Location").orEmpty().lowercase(Locale.US)
                val redirectedToLogin = resp.code in 300..399 &&
                    (location.contains("/login") || location.contains("/signin") ||
                        location.contains("/flow/login") || location.contains("accounts.google"))
                when {
                    resp.code == 401 || redirectedToLogin -> AccountStatus.EXPIRED
                    resp.code == 403 || resp.code == 429 || resp.code >= 500 -> AccountStatus.UNVERIFIED
                    resp.code in 200..399 -> AccountStatus.SIGNED_IN
                    else -> AccountStatus.UNVERIFIED
                }
            }
        }.getOrDefault(AccountStatus.UNVERIFIED)

        setAccountStatus(ctx, domain, resultStatus)
        return resultStatus
    }

    private fun buildHeaderFromRecords(records: Collection<NetscapeCookieRecord>): String {
        return records.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun removeSiteCookies(ctx: Context, rawDomain: String) {
        val domain = canonicalPlatformDomain(rawDomain)
        if (domain.isBlank()) return
        val prefs = getPrefs(ctx)
        val existingDomains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existingDomains.remove(domain)
        prefs.edit()
            .putStringSet(KEY_SITE_DOMAINS, existingDomains)
            .remove("$SITE_COOKIE_PREFIX$domain")
            .remove("$SITE_COOKIE_TIME_PREFIX$domain")
            .remove("$SITE_COOKIE_STATUS_PREFIX$domain")
            .remove("$SITE_COOKIE_VERIFIED_PREFIX$domain")
            .remove("$SITE_COOKIE_UA_PREFIX$domain")
            .apply()
        siteCookieFile(ctx, domain).delete()
    }

    fun clearAllSiteCookies(ctx: Context) {
        val prefs = getPrefs(ctx)
        val existing = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet()).orEmpty().toList()
        val editor = prefs.edit().remove(KEY_SITE_DOMAINS)
        for (domain in existing) {
            editor.remove("$SITE_COOKIE_PREFIX$domain")
            editor.remove("$SITE_COOKIE_TIME_PREFIX$domain")
            editor.remove("$SITE_COOKIE_STATUS_PREFIX$domain")
            editor.remove("$SITE_COOKIE_VERIFIED_PREFIX$domain")
            editor.remove("$SITE_COOKIE_UA_PREFIX$domain")
            siteCookieFile(ctx, domain).delete()
        }
        editor.apply()
    }

    fun listSiteCookies(ctx: Context): List<SiteCookieEntry> {
        val prefs = getPrefs(ctx)
        val domains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet()).orEmpty()
        return domains.mapNotNull { domain ->
            val body = prefs.getString("$SITE_COOKIE_PREFIX$domain", null) ?: return@mapNotNull null
            val lines = body.lines().count { it.isNotBlank() && !it.startsWith("#") }
            val updated = prefs.getLong("$SITE_COOKIE_TIME_PREFIX$domain", 0L)
            val verified = prefs.getLong("$SITE_COOKIE_VERIFIED_PREFIX$domain", updated)
            val ua = prefs.getString("$SITE_COOKIE_UA_PREFIX$domain", "") ?: ""
            val status = runCatching {
                AccountStatus.valueOf(prefs.getString("$SITE_COOKIE_STATUS_PREFIX$domain", AccountStatus.SIGNED_IN.name)!!)
            }.getOrDefault(AccountStatus.SIGNED_IN)
            SiteCookieEntry(
                domain = domain,
                lineCount = lines.coerceAtLeast(1),
                updatedAtMs = updated,
                lastVerifiedAtMs = verified,
                preferredUserAgent = ua,
                status = status
            )
        }.sortedBy { it.domain }
    }

    fun listPlatformAccounts(ctx: Context): List<PlatformAccountItem> {
        val savedMap = listSiteCookies(ctx).associateBy { it.domain }
        val items = ArrayList<PlatformAccountItem>()
        for (preset in PLATFORM_ACCOUNT_PRESETS) {
            val saved = savedMap[preset.domain]
            items.add(
                PlatformAccountItem(
                    domain = preset.domain,
                    displayName = preset.displayName,
                    loginUrl = preset.loginUrl,
                    verifyUrl = preset.verifyUrl,
                    status = saved?.status ?: AccountStatus.SIGNED_OUT,
                    cookieCount = saved?.lineCount ?: 0,
                    updatedAtMs = saved?.updatedAtMs ?: 0L,
                    lastVerifiedAtMs = saved?.lastVerifiedAtMs ?: 0L,
                    preferredUserAgent = saved?.preferredUserAgent.orEmpty(),
                    isCustom = false,
                    supportsEmbeddedLogin = preset.supportsEmbeddedLogin
                )
            )
        }
        val presetDomains = PLATFORM_ACCOUNT_PRESETS.map { it.domain }.toSet()
        savedMap.values.filter { it.domain !in presetDomains }.forEach { entry ->
            items.add(
                PlatformAccountItem(
                    domain = entry.domain,
                    displayName = entry.domain,
                    loginUrl = "https://${entry.domain}/",
                    verifyUrl = "https://${entry.domain}/",
                    status = entry.status,
                    cookieCount = entry.lineCount,
                    updatedAtMs = entry.updatedAtMs,
                    lastVerifiedAtMs = entry.lastVerifiedAtMs,
                    preferredUserAgent = entry.preferredUserAgent,
                    isCustom = true,
                    supportsEmbeddedLogin = true
                )
            )
        }
        return items
    }

    fun resolveCookiesFileForUrl(ctx: Context, url: String, globalFallback: File): File? {
        val canonical = canonicalPlatformDomain(url)
        val prefs = getPrefs(ctx)
        val domains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet()).orEmpty()
        val host = normalizeDomain(url)
        val matchedDomain = domains.firstOrNull { d ->
            d == canonical || host == d || host.endsWith(".$d")
        }
        if (matchedDomain != null) {
            val file = siteCookieFile(ctx, matchedDomain)
            val body = prefs.getString("$SITE_COOKIE_PREFIX$matchedDomain", null)
            if (!body.isNullOrBlank()) {
                // Keep disk cookies.txt file synced with encrypted store (WebView/store is source of truth)
                writeSiteCookieFile(ctx, matchedDomain, body)
            }
            if (file.exists() && file.length() > 0L) return file
        }
        return if (globalFallback.exists() && globalFallback.length() > 0L) globalFallback else null
    }

    private fun siteCookieFile(ctx: Context, domain: String): File {
        val dir = File(ctx.filesDir, "site_cookies").apply { mkdirs() }
        return File(dir, "cookies_${domain.replace('.', '_')}.txt")
    }

    private fun writeSiteCookieFile(ctx: Context, domain: String, content: String) {
        runCatching {
            siteCookieFile(ctx, domain).writeText(content)
        }
    }

    // ---------- Pro Entitlements, Signed Code Replay Guard & Privacy Consent ----------

    private const val KEY_PRO_ACTIVE = "pro_entitlement_active"
    private const val KEY_PRO_SOURCE = "pro_entitlement_source"
    private const val KEY_PRO_PRODUCT = "pro_entitlement_product"
    private const val KEY_PRO_EXPIRES_MS = "pro_entitlement_expires_ms"
    private const val KEY_PRO_DISCOUNT_PCT = "pro_entitlement_discount_pct"
    private const val KEY_PRO_NOTE = "pro_entitlement_note"
    private const val KEY_PRO_REDEEMED_CODES = "pro_redeemed_code_ids"
    private const val KEY_PRIVACY_CONSENT_ACCEPTED = "privacy_consent_accepted_v1"

    fun loadProEntitlement(ctx: Context): com.mediaarchiver.monetization.ProEntitlementState {
        val prefs = getPrefs(ctx)
        val active = prefs.getBoolean(KEY_PRO_ACTIVE, false)
        val src = runCatching {
            com.mediaarchiver.monetization.EntitlementSource.valueOf(
                prefs.getString(KEY_PRO_SOURCE, com.mediaarchiver.monetization.EntitlementSource.FREE.name)!!
            )
        }.getOrDefault(com.mediaarchiver.monetization.EntitlementSource.FREE)
        val productId = prefs.getString(KEY_PRO_PRODUCT, "") ?: ""
        val expiresMs = prefs.getLong(KEY_PRO_EXPIRES_MS, 0L)
        val discountPct = prefs.getInt(KEY_PRO_DISCOUNT_PCT, 0)
        val note = prefs.getString(KEY_PRO_NOTE, "") ?: ""
        val state = com.mediaarchiver.monetization.ProEntitlementState(
            isProActive = active,
            source = src,
            activeProductId = productId,
            expiresAtMs = expiresMs,
            discountPct = discountPct,
            discountPlan = prefs.getString("pro_discount_plan", "").orEmpty(),
            note = note
        )
        // Activations from plan-less (old owner / any-plan) codes are revoked.
        val anyPlan = state.isProActive &&
            state.source == com.mediaarchiver.monetization.EntitlementSource.SIGNED_CODE && state.discountPlan.isBlank()
        if (state.isExpiredAt() || anyPlan) {
            clearProEntitlement(ctx)
            return com.mediaarchiver.monetization.ProEntitlementState()
        }
        return state
    }

    fun saveProEntitlement(ctx: Context, state: com.mediaarchiver.monetization.ProEntitlementState) {
        getPrefs(ctx).edit()
            .putBoolean(KEY_PRO_ACTIVE, state.isProActive)
            .putString(KEY_PRO_SOURCE, state.source.name)
            .putString(KEY_PRO_PRODUCT, state.activeProductId)
            .putLong(KEY_PRO_EXPIRES_MS, state.expiresAtMs)
            .putInt(KEY_PRO_DISCOUNT_PCT, state.discountPct)
            .putString("pro_discount_plan", state.discountPlan)
            .putString(KEY_PRO_NOTE, state.note)
            .apply()
    }

    private const val KEY_PRO_REVOKED_CODES = "pro_revoked_code_ids"

    fun clearProEntitlement(ctx: Context) {
        val prefs = getPrefs(ctx)
        val activeId = prefs.getString(KEY_PRO_PRODUCT, "").orEmpty().trim()
        val edit = prefs.edit()
            .putBoolean(KEY_PRO_ACTIVE, false)
            .putString(KEY_PRO_SOURCE, com.mediaarchiver.monetization.EntitlementSource.FREE.name)
            .putString(KEY_PRO_PRODUCT, "")
            .putLong(KEY_PRO_EXPIRES_MS, 0L)
            .putInt(KEY_PRO_DISCOUNT_PCT, 0)
            .putString("pro_discount_plan", "")
            .putString(KEY_PRO_NOTE, "")
        if (activeId.isNotEmpty() && !activeId.startsWith("velo_pro_")) {
            val redeemed = prefs.getStringSet(KEY_PRO_REDEEMED_CODES, emptySet())?.toMutableSet() ?: mutableSetOf()
            redeemed.add(activeId)
            val revoked = prefs.getStringSet(KEY_PRO_REVOKED_CODES, emptySet())?.toMutableSet() ?: mutableSetOf()
            revoked.add(activeId)
            edit.putStringSet(KEY_PRO_REDEEMED_CODES, redeemed)
            edit.putStringSet(KEY_PRO_REVOKED_CODES, revoked)
        }
        edit.apply()
    }

    fun isCodeRedeemed(ctx: Context, codeId: String): Boolean {
        val id = codeId.trim()
        val prefs = getPrefs(ctx)
        val redeemed = prefs.getStringSet(KEY_PRO_REDEEMED_CODES, emptySet()).orEmpty()
        val revoked = prefs.getStringSet(KEY_PRO_REVOKED_CODES, emptySet()).orEmpty()
        return id in redeemed || id in revoked
    }

    fun markCodeRedeemed(ctx: Context, codeId: String) {
        val prefs = getPrefs(ctx)
        val set = prefs.getStringSet(KEY_PRO_REDEEMED_CODES, emptySet())?.toMutableSet() ?: mutableSetOf()
        set.add(codeId.trim())
        prefs.edit().putStringSet(KEY_PRO_REDEEMED_CODES, set).apply()
    }

    fun unmarkCodeRedeemed(ctx: Context, codeId: String) {
        val trimmed = codeId.trim()
        if (trimmed.isEmpty()) return
        val prefs = getPrefs(ctx)
        val revoked = prefs.getStringSet(KEY_PRO_REVOKED_CODES, emptySet()).orEmpty()
        if (trimmed in revoked) return
        val set = prefs.getStringSet(KEY_PRO_REDEEMED_CODES, emptySet())?.toMutableSet() ?: return
        if (set.remove(trimmed)) {
            prefs.edit().putStringSet(KEY_PRO_REDEEMED_CODES, set).apply()
        }
    }

    fun isPrivacyConsentAccepted(ctx: Context): Boolean =
        getPrefs(ctx).getBoolean(KEY_PRIVACY_CONSENT_ACCEPTED, false)

    fun setPrivacyConsentAccepted(ctx: Context, accepted: Boolean) {
        getPrefs(ctx).edit().putBoolean(KEY_PRIVACY_CONSENT_ACCEPTED, accepted).apply()
    }

    // ---------- Automation Recipes, WebDAV Auto-Sync & Decoy Vault PIN ----------

    private const val KEY_AUTOMATION_RULES_JSON = "automation_rules_json_v1"
    private const val KEY_WEBDAV_CONFIG_JSON = "webdav_sync_config_json_v1"
    private const val KEY_VAULT_PIN_SALT = "vault_pin_salt_v1"
    private const val KEY_VAULT_REAL_PIN_HASH = "vault_real_pin_hash_v1"
    private const val KEY_VAULT_DECOY_PIN_HASH = "vault_decoy_pin_hash_v1"
    private val automationJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    fun loadAutomationRules(ctx: Context): List<com.mediaarchiver.domain.AutomationRule> {
        val raw = getPrefs(ctx).getString(KEY_AUTOMATION_RULES_JSON, "") ?: ""
        return com.mediaarchiver.domain.AutomationRecipesEngine.decodeRules(raw)
    }

    fun saveAutomationRules(ctx: Context, rules: List<com.mediaarchiver.domain.AutomationRule>) {
        val encoded = com.mediaarchiver.domain.AutomationRecipesEngine.encodeRules(rules)
        getPrefs(ctx).edit().putString(KEY_AUTOMATION_RULES_JSON, encoded).apply()
    }

    fun loadWebDavConfig(ctx: Context): com.mediaarchiver.domain.WebDavSyncConfig {
        val raw = getPrefs(ctx).getString(KEY_WEBDAV_CONFIG_JSON, "") ?: ""
        if (raw.isBlank()) return com.mediaarchiver.domain.WebDavSyncConfig()
        return runCatching {
            automationJson.decodeFromString<com.mediaarchiver.domain.WebDavSyncConfig>(raw)
        }.getOrDefault(com.mediaarchiver.domain.WebDavSyncConfig())
    }

    fun saveWebDavConfig(ctx: Context, config: com.mediaarchiver.domain.WebDavSyncConfig) {
        val encoded = automationJson.encodeToString(
            com.mediaarchiver.domain.WebDavSyncConfig.serializer(),
            config
        )
        getPrefs(ctx).edit().putString(KEY_WEBDAV_CONFIG_JSON, encoded).apply()
    }

    fun hasVaultPinConfigured(ctx: Context): Boolean {
        val realHash = getPrefs(ctx).getString(KEY_VAULT_REAL_PIN_HASH, "").orEmpty()
        return realHash.isNotBlank()
    }

    fun setVaultPins(ctx: Context, realPin: String, decoyPin: String) {
        val trimmedReal = realPin.trim()
        val trimmedDecoy = decoyPin.trim()
        if (trimmedReal.isBlank()) {
            getPrefs(ctx).edit()
                .remove(KEY_VAULT_PIN_SALT)
                .remove(KEY_VAULT_REAL_PIN_HASH)
                .remove(KEY_VAULT_DECOY_PIN_HASH)
                .apply()
            return
        }
        val salt = VaultSecurityPlus.generateSaltB64()
        val realHash = VaultSecurityPlus.hashPin(trimmedReal, salt)
        val decoyHash = if (trimmedDecoy.isNotBlank() && trimmedDecoy != trimmedReal) {
            VaultSecurityPlus.hashPin(trimmedDecoy, salt)
        } else ""
        getPrefs(ctx).edit()
            .putString(KEY_VAULT_PIN_SALT, salt)
            .putString(KEY_VAULT_REAL_PIN_HASH, realHash)
            .putString(KEY_VAULT_DECOY_PIN_HASH, decoyHash)
            .apply()
    }

    fun vaultPinLength(ctx: Context): Int = getPrefs(ctx).getInt("vault_pin_length", 0)

    fun saveVaultPinLength(ctx: Context, length: Int) {
        getPrefs(ctx).edit().putInt("vault_pin_length", length).apply()
    }

    /** For PINs made before lengths were stored; skipped with a decoy, whose length may differ. */
    fun learnVaultPinLength(ctx: Context, length: Int) {
        if (getPrefs(ctx).getString(KEY_VAULT_DECOY_PIN_HASH, "").isNullOrBlank()) saveVaultPinLength(ctx, length)
    }

    /** Keeps the salt so the decoy PIN stays valid. */
    fun setVaultRealPin(ctx: Context, pin: String): Boolean {
        val salt = getPrefs(ctx).getString(KEY_VAULT_PIN_SALT, "").orEmpty()
        if (salt.isBlank()) return false
        val hash = VaultSecurityPlus.hashPin(pin, salt)
        if (hash == getPrefs(ctx).getString(KEY_VAULT_DECOY_PIN_HASH, "")) return false
        val changedLength = pin.length != vaultPinLength(ctx)
        getPrefs(ctx).edit().putString(KEY_VAULT_REAL_PIN_HASH, hash).apply {
            if (changedLength) remove(KEY_VAULT_DECOY_PIN_HASH)
        }.putInt("vault_pin_length", pin.length).apply()
        return true
    }

    /** Blank removes the decoy PIN. */
    fun setVaultDecoyPin(ctx: Context, pin: String): Boolean {
        val salt = getPrefs(ctx).getString(KEY_VAULT_PIN_SALT, "").orEmpty()
        if (salt.isBlank()) return false
        if (pin.isNotBlank() && vaultPinLength(ctx) > 0 && pin.length != vaultPinLength(ctx)) return false
        val hash = if (pin.isBlank()) "" else VaultSecurityPlus.hashPin(pin, salt)
        if (hash.isNotBlank() && hash == getPrefs(ctx).getString(KEY_VAULT_REAL_PIN_HASH, "")) return false
        getPrefs(ctx).edit().putString(KEY_VAULT_DECOY_PIN_HASH, hash).apply()
        return true
    }

    fun hasVaultDecoy(ctx: Context): Boolean =
        !getPrefs(ctx).getString(KEY_VAULT_DECOY_PIN_HASH, "").isNullOrBlank()

    const val VAULT_MAX_TRIES_PER_LOCK = 5

    /** Milliseconds left before another PIN try is allowed. */
    fun vaultLockRemainingMs(ctx: Context): Long =
        (getPrefs(ctx).getLong("vault_lock_until", 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    fun vaultAttemptsLeftBeforeLock(ctx: Context): Int {
        if (vaultLockRemainingMs(ctx) > 0L) return 0
        val fails = getPrefs(ctx).getInt("vault_fails", 0)
        val mod = fails % VAULT_MAX_TRIES_PER_LOCK
        return VAULT_MAX_TRIES_PER_LOCK - mod
    }

    /** Every 5th wrong PIN locks entry: 30s, then doubling, up to 1 hour. */
    fun noteVaultFail(ctx: Context) {
        val fails = getPrefs(ctx).getInt("vault_fails", 0) + 1
        val edit = getPrefs(ctx).edit().putInt("vault_fails", fails)
        if (fails % VAULT_MAX_TRIES_PER_LOCK == 0) {
            val waitMs = (30_000L shl (fails / VAULT_MAX_TRIES_PER_LOCK - 1).coerceAtMost(7)).coerceAtMost(3_600_000L)
            edit.putLong("vault_lock_until", System.currentTimeMillis() + waitMs)
        }
        edit.apply()
    }

    fun clearVaultFails(ctx: Context) {
        getPrefs(ctx).edit().remove("vault_fails").remove("vault_lock_until").apply()
    }

    fun hasVaultRecovery(ctx: Context): Boolean =
        !getPrefs(ctx).getString("vault_recovery_hash", "").isNullOrBlank()

    fun saveVaultRecovery(ctx: Context, code: String) {
        val salt = VaultSecurityPlus.generateSaltB64()
        getPrefs(ctx).edit()
            .putString("vault_recovery_salt", salt)
            .putString("vault_recovery_hash", VaultSecurityPlus.hashPin(code, salt))
            .apply()
    }

    fun clearVaultRecovery(ctx: Context) {
        getPrefs(ctx).edit().remove("vault_recovery_hash").remove("vault_recovery_salt").apply()
    }

    fun checkVaultRecovery(ctx: Context, code: String): Boolean {
        val salt = getPrefs(ctx).getString("vault_recovery_salt", "").orEmpty()
        val clean = code.uppercase().filter { it.isLetterOrDigit() }
        return salt.isNotBlank() &&
            VaultSecurityPlus.hashPin(clean, salt) == getPrefs(ctx).getString("vault_recovery_hash", "")
    }

    fun verifyVaultPin(ctx: Context, enteredPin: String): VaultPinUnlockOutcome {
        val prefs = getPrefs(ctx)
        val salt = prefs.getString(KEY_VAULT_PIN_SALT, "").orEmpty()
        val realHash = prefs.getString(KEY_VAULT_REAL_PIN_HASH, "").orEmpty()
        val decoyHash = prefs.getString(KEY_VAULT_DECOY_PIN_HASH, "").orEmpty()
        if (salt.isBlank() || realHash.isBlank()) return VaultPinUnlockOutcome.NOT_CONFIGURED
        return VaultSecurityPlus.verifyPinAgainstHashes(
            enteredPin = enteredPin,
            saltB64 = salt,
            realHashB64 = realHash,
            decoyHashB64 = decoyHash
        )
    }
}
