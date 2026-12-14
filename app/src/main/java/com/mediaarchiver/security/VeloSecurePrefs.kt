package com.mediaarchiver.security

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class AccountStatus {
    SIGNED_IN,
    EXPIRED,
    SIGNED_OUT
}

data class SiteCookieEntry(
    val domain: String,
    val lineCount: Int,
    val updatedAtMs: Long,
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
    private const val KEY_SITE_DOMAINS = "site_cookie_domains"
    private const val SITE_COOKIE_PREFIX = "site_cookie_body_"
    private const val SITE_COOKIE_TIME_PREFIX = "site_cookie_time_"
    private const val SITE_COOKIE_STATUS_PREFIX = "site_cookie_status_"

    val PLATFORM_ACCOUNT_PRESETS: List<PlatformAccountPreset> = listOf(
        PlatformAccountPreset("x.com", "Twitter / X", "https://x.com/i/flow/login", "https://x.com/home"),
        PlatformAccountPreset("instagram.com", "Instagram", "https://www.instagram.com/accounts/login/", "https://www.instagram.com/"),
        PlatformAccountPreset("facebook.com", "Facebook", "https://m.facebook.com/login/", "https://m.facebook.com/"),
        PlatformAccountPreset("tiktok.com", "TikTok", "https://www.tiktok.com/login", "https://www.tiktok.com/"),
        PlatformAccountPreset("reddit.com", "Reddit", "https://www.reddit.com/login/", "https://www.reddit.com/"),
        PlatformAccountPreset("pinterest.com", "Pinterest", "https://www.pinterest.com/login/", "https://www.pinterest.com/"),
        PlatformAccountPreset("vimeo.com", "Vimeo", "https://vimeo.com/log_in", "https://vimeo.com/"),
        PlatformAccountPreset("twitch.tv", "Twitch", "https://www.twitch.tv/login", "https://www.twitch.tv/"),
        PlatformAccountPreset("bilibili.com", "Bilibili", "https://passport.bilibili.com/login", "https://www.bilibili.com/"),
        PlatformAccountPreset("soundcloud.com", "SoundCloud", "https://soundcloud.com/signin", "https://soundcloud.com/"),
        PlatformAccountPreset("t.me", "Telegram", "https://web.telegram.org/", "https://t.me/"),
        PlatformAccountPreset(
            domain = "youtube.com",
            displayName = "YouTube",
            loginUrl = "https://accounts.google.com/",
            verifyUrl = "https://www.youtube.com/",
            supportsEmbeddedLogin = false
        )
    )

    val SUPPORTED_COOKIE_DOMAINS = listOf(
        "youtube.com",
        "instagram.com",
        "tiktok.com",
        "x.com",
        "facebook.com",
        "reddit.com",
        "t.me"
    )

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
            } catch (e: Exception) {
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

    // ---------- App Lock & Accounts Biometric Lock ----------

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

    fun clearLock(ctx: Context) {
        getPrefs(ctx).edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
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
            normalized == "pinterest.com" || normalized.endsWith(".pinterest.com") -> {
                urls.addAll(
                    listOf(
                        "https://www.pinterest.com/",
                        "https://pinterest.com/"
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
        return when {
            d == "twitter.com" || d.endsWith(".twitter.com") || d.endsWith(".x.com") -> "x.com"
            d == "instagr.am" || d.endsWith(".instagram.com") -> "instagram.com"
            d == "fb.com" || d.endsWith(".facebook.com") -> "facebook.com"
            d.endsWith(".tiktok.com") -> "tiktok.com"
            d.endsWith(".reddit.com") -> "reddit.com"
            d.endsWith("telegram.org") || d.endsWith("telegram.me") || d.endsWith("telegram.dog") -> "t.me"
            d.endsWith(".twitch.tv") -> "twitch.tv"
            d.endsWith(".bilibili.com") -> "bilibili.com"
            d.endsWith(".pinterest.com") -> "pinterest.com"
            d.endsWith(".vimeo.com") -> "vimeo.com"
            d.endsWith(".soundcloud.com") -> "soundcloud.com"
            d == "youtu.be" || d.endsWith("youtube.com") || d == "accounts.google.com" -> "youtube.com"
            else -> d
        }
    }

    fun isGoogleOrYoutubeUrl(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host.orEmpty().lowercase(Locale.US) }.getOrDefault("")
        return host == "accounts.google.com" ||
            host.endsWith("youtube.com") ||
            host == "youtu.be" ||
            host.endsWith("youtube-nocookie.com")
    }

    fun hasRequiredSessionCookie(canonicalDomain: String, cookieNames: Set<String>): Boolean {
        if (cookieNames.isEmpty()) return false
        val lowerNames = cookieNames.map { it.lowercase(Locale.US) }.toSet()
        return when (canonicalDomain) {
            "x.com" -> "auth_token" in lowerNames
            "instagram.com" -> "sessionid" in lowerNames
            "facebook.com" -> "c_user" in lowerNames && "xs" in lowerNames
            "tiktok.com" -> "sessionid" in lowerNames || "sid_tt" in lowerNames || "sessionid_ss" in lowerNames
            "reddit.com" -> "reddit_session" in lowerNames || "token_v2" in lowerNames
            "t.me" -> "stel_ssid" in lowerNames || "stel_token" in lowerNames || "user_auth" in lowerNames
            "twitch.tv" -> "auth-token" in lowerNames
            "bilibili.com" -> "sessdata" in lowerNames
            "pinterest.com" -> "_pinterest_sess" in lowerNames || "_auth" in lowerNames
            "vimeo.com" -> "vimeo" in lowerNames || "vuid" in lowerNames
            "soundcloud.com" -> "oauth_token" in lowerNames
            "youtube.com" -> "sid" in lowerNames || "__secure-1psid" in lowerNames || "__secure-3psid" in lowerNames || "sapisid" in lowerNames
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

    fun setSiteCookies(ctx: Context, rawDomain: String, content: String): Boolean {
        val domain = canonicalPlatformDomain(rawDomain)
        val cleanContent = content.trim()
        if (domain.isBlank() || cleanContent.isBlank()) return false
        val prefs = getPrefs(ctx)
        val existingDomains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existingDomains.add(domain)
        prefs.edit()
            .putStringSet(KEY_SITE_DOMAINS, existingDomains)
            .putString("$SITE_COOKIE_PREFIX$domain", cleanContent)
            .putLong("$SITE_COOKIE_TIME_PREFIX$domain", System.currentTimeMillis())
            .putString("$SITE_COOKIE_STATUS_PREFIX$domain", AccountStatus.SIGNED_IN.name)
            .apply()
        writeSiteCookieFile(ctx, domain, cleanContent)
        return true
    }

    /**
     * Converts WebView cookies captured across one or more related URLs into
     * Netscape cookies.txt format (1-year expiry, accurate HTTPS secure flag)
     * and persists them encrypted without ever logging cookie values.
     */
    fun saveWebViewCookiesByUrlMap(
        ctx: Context,
        rawDomainOrUrl: String,
        cookiesByUrl: Map<String, String>,
        requireSessionCookie: Boolean = true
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
        data class NetscapeRecord(val domain: String, val secure: Boolean, val name: String, val value: String)
        val deduped = LinkedHashMap<String, NetscapeRecord>()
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
                        deduped["$netscapeDomain|$name"] = NetscapeRecord(
                            domain = netscapeDomain,
                            secure = isHttps,
                            name = name,
                            value = value
                        )
                    }
                }
            }
        }

        if (deduped.isEmpty()) {
            return WebViewCookieSaveResult(
                saved = false,
                cookieCount = 0,
                missingSessionCookie = true,
                targetDomain = canonical
            )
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
        deduped.values.forEach { rec ->
            val secureFlag = if (rec.secure) "TRUE" else "FALSE"
            lines.add("${rec.domain}\tTRUE\t/\t$secureFlag\t$expiry\t${rec.name}\t${rec.value}")
        }

        val ok = setSiteCookies(ctx, canonical, lines.joinToString("\n"))
        return WebViewCookieSaveResult(
            saved = ok,
            cookieCount = deduped.size,
            missingSessionCookie = !hasSession,
            targetDomain = canonical
        )
    }

    /**
     * Validates pasted Netscape cookies.txt OR a raw HTTP `Cookie` header string
     * (`name=value; name2=value2`) and normalizes it into Netscape format with 1-year expiry.
     */
    fun parseAndValidateCookiesInput(rawText: String, targetDomain: String): ParsedCookieImport {
        val cleanDomain = canonicalPlatformDomain(targetDomain).ifBlank { "youtube.com" }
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

        // Fallback: parse raw Cookie header format "key=val; key2=val2"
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

    /**
     * Converts an HTTP `Cookie` header captured from WebView CookieManager into
     * Netscape cookies.txt format and persists it encrypted without logging cookie values.
     */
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
        val domain = normalizeDomain(rawDomain)
        if (domain.isBlank()) return
        getPrefs(ctx).edit().putString("$SITE_COOKIE_STATUS_PREFIX$domain", status.name).apply()
    }

    /**
     * Lightweight on-demand validation using stored cookies for a given account domain.
     * Updates status to SIGNED_IN or EXPIRED without throwing or logging secrets.
     */
    fun verifyAccountSession(ctx: Context, rawDomain: String): AccountStatus {
        val domain = normalizeDomain(rawDomain)
        val prefs = getPrefs(ctx)
        val body = prefs.getString("$SITE_COOKIE_PREFIX$domain", null)
        if (body.isNullOrBlank()) {
            return AccountStatus.SIGNED_OUT
        }
        val preset = PLATFORM_ACCOUNT_PRESETS.firstOrNull { it.domain == domain }
        val verifyUrl = preset?.verifyUrl ?: "https://$domain/"
        val cookieHeader = buildHeaderFromNetscape(body)
        if (cookieHeader.isBlank()) {
            setAccountStatus(ctx, domain, AccountStatus.EXPIRED)
            return AccountStatus.EXPIRED
        }

        val resultStatus = runCatching {
            val client = OkHttpClient.Builder()
                .followRedirects(false)
                .connectTimeout(7, TimeUnit.SECONDS)
                .readTimeout(7, TimeUnit.SECONDS)
                .build()
            val req = Request.Builder()
                .url(verifyUrl)
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
                .header("Cookie", cookieHeader)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val location = resp.header("Location").orEmpty().lowercase(Locale.US)
                val redirectedToLogin = resp.code in 300..399 &&
                    (location.contains("login") || location.contains("signin") || location.contains("accounts.google"))
                when {
                    resp.code == 401 || resp.code == 403 || redirectedToLogin -> AccountStatus.EXPIRED
                    resp.code in 200..399 -> AccountStatus.SIGNED_IN
                    else -> AccountStatus.EXPIRED
                }
            }
        }.getOrDefault(AccountStatus.EXPIRED)

        setAccountStatus(ctx, domain, resultStatus)
        return resultStatus
    }

    private fun buildHeaderFromNetscape(netscapeBody: String): String {
        val pairs = ArrayList<String>()
        netscapeBody.lines().forEach { raw ->
            val line = raw.trim()
            if (line.isEmpty()) return@forEach
            val clean = if (line.startsWith("#HttpOnly_")) line.removePrefix("#HttpOnly_")
            else if (line.startsWith("#")) return@forEach
            else line
            val parts = clean.split('\t')
            if (parts.size >= 7 && parts[5].isNotBlank()) {
                pairs.add("${parts[5].trim()}=${parts[6].trim()}")
            }
        }
        return pairs.joinToString("; ")
    }

    fun removeSiteCookies(ctx: Context, rawDomain: String) {
        val domain = normalizeDomain(rawDomain)
        if (domain.isBlank()) return
        val prefs = getPrefs(ctx)
        val existingDomains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existingDomains.remove(domain)
        prefs.edit()
            .putStringSet(KEY_SITE_DOMAINS, existingDomains)
            .remove("$SITE_COOKIE_PREFIX$domain")
            .remove("$SITE_COOKIE_TIME_PREFIX$domain")
            .remove("$SITE_COOKIE_STATUS_PREFIX$domain")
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
            val status = runCatching {
                AccountStatus.valueOf(prefs.getString("$SITE_COOKIE_STATUS_PREFIX$domain", AccountStatus.SIGNED_IN.name)!!)
            }.getOrDefault(AccountStatus.SIGNED_IN)
            SiteCookieEntry(
                domain = domain,
                lineCount = lines.coerceAtLeast(1),
                updatedAtMs = updated,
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
                    isCustom = true,
                    supportsEmbeddedLogin = true
                )
            )
        }
        return items
    }

    fun resolveCookiesFileForUrl(ctx: Context, url: String, globalFallback: File): File? {
        val host = normalizeDomain(url)
        val prefs = getPrefs(ctx)
        val domains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet()).orEmpty()
        val matchedDomain = domains.firstOrNull { d ->
            host == d || host.endsWith(".$d") ||
                (d == "youtube.com" && (host == "youtu.be" || host.endsWith("youtube-nocookie.com"))) ||
                (d == "instagram.com" && host == "instagr.am") ||
                (d == "x.com" && (host == "twitter.com" || host.endsWith(".twitter.com"))) ||
                (d == "t.me" && (host.endsWith("telegram.me") || host.endsWith("telegram.dog")))
        }
        if (matchedDomain != null) {
            val file = siteCookieFile(ctx, matchedDomain)
            if (!file.exists() || file.length() == 0L) {
                val body = prefs.getString("$SITE_COOKIE_PREFIX$matchedDomain", null)
                if (!body.isNullOrBlank()) {
                    writeSiteCookieFile(ctx, matchedDomain, body)
                }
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
}
