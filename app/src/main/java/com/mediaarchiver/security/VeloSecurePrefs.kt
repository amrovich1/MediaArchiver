package com.mediaarchiver.security

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale

data class SiteCookieEntry(
    val domain: String,
    val lineCount: Int,
    val updatedAtMs: Long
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
    private const val KEY_SITE_DOMAINS = "site_cookie_domains"
    private const val SITE_COOKIE_PREFIX = "site_cookie_body_"
    private const val SITE_COOKIE_TIME_PREFIX = "site_cookie_time_"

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

    // ---------- App Lock (PIN + Biometric) ----------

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

    // ---------- Per-Site Cookies Manager ----------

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
            .replace(Regex("[^a-z0-9.-]"), "")
    }

    fun setSiteCookies(ctx: Context, rawDomain: String, content: String): Boolean {
        val domain = normalizeDomain(rawDomain)
        val cleanContent = content.trim()
        if (domain.isBlank() || cleanContent.isBlank()) return false
        val prefs = getPrefs(ctx)
        val existingDomains = prefs.getStringSet(KEY_SITE_DOMAINS, emptySet())?.toMutableSet() ?: mutableSetOf()
        existingDomains.add(domain)
        prefs.edit()
            .putStringSet(KEY_SITE_DOMAINS, existingDomains)
            .putString("$SITE_COOKIE_PREFIX$domain", cleanContent)
            .putLong("$SITE_COOKIE_TIME_PREFIX$domain", System.currentTimeMillis())
            .apply()
        writeSiteCookieFile(ctx, domain, cleanContent)
        return true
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
            SiteCookieEntry(domain = domain, lineCount = lines.coerceAtLeast(1), updatedAtMs = updated)
        }.sortedBy { it.domain }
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
