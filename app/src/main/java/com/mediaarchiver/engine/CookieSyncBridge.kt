package com.mediaarchiver.engine

import android.content.Context
import android.webkit.CookieManager
import com.mediaarchiver.security.VeloSecurePrefs
import java.io.File

/**
 * Single bridge keeping Android WebView CookieManager, VeloSecurePrefs (EncryptedSharedPreferences),
 * and Netscape cookies.txt files synchronized before and after downloads or browser sessions.
 */
object CookieSyncBridge {

    fun syncWebViewToStore(
        ctx: Context,
        targetDomainOrUrl: String,
        currentPageUrl: String? = null,
        userAgent: String? = null,
        requireSessionCookie: Boolean = true
    ): VeloSecurePrefs.WebViewCookieSaveResult {
        return VeloSecurePrefs.saveFromCookieManager(
            ctx = ctx,
            rawDomainOrUrl = targetDomainOrUrl,
            currentPageUrl = currentPageUrl,
            userAgent = userAgent,
            requireSessionCookie = requireSessionCookie
        )
    }

    /**
     * Pushes encrypted stored cookies for a domain back into WebView CookieManager when opening VeloBrowserScreen
     * so sessions persist seamlessly across WebView process restarts.
     */
    fun syncStoreToWebView(ctx: Context, domainOrUrl: String) {
        runCatching {
            val canonical = VeloSecurePrefs.canonicalPlatformDomain(domainOrUrl)
            if (canonical.isBlank()) return
            val records = VeloSecurePrefs.getNetscapeRecordsForDomain(ctx, canonical)
            if (records.isEmpty()) return
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            val nowSec = System.currentTimeMillis() / 1000L
            records.forEach { rec ->
                if (rec.expirySec in 1L until nowSec) return@forEach
                val cleanHost = rec.domain.removePrefix(".")
                if (cleanHost.isBlank()) return@forEach
                val scheme = if (rec.secure) "https" else "http"
                val url = "$scheme://$cleanHost${rec.path.ifBlank { "/" }}"
                val headerValue = buildString {
                    append("${rec.name}=${rec.value}; Domain=${rec.domain}; Path=${rec.path.ifBlank { "/" }}")
                    if (rec.secure) append("; Secure")
                    if (rec.httpOnly) append("; HttpOnly")
                    if (rec.expirySec > nowSec) {
                        append("; Max-Age=${rec.expirySec - nowSec}")
                    }
                }
                cm.setCookie(url, headerValue)
            }
            cm.flush()
        }
    }

    /**
     * Ensures the on-disk cookies.txt file for [url] matches EncryptedSharedPreferences before starting yt-dlp/OkHttp.
     */
    fun syncStoreToDisk(ctx: Context, url: String): File? {
        return VeloSecurePrefs.resolveCookiesFileForUrl(ctx, url, Downloader.cookiesFile(ctx))
    }

    /**
     * Merges response Set-Cookie headers back into EncryptedSharedPreferences + disk cookies.txt.
     */
    fun mergeResponseCookies(ctx: Context, url: String, setCookieHeaders: List<String>) {
        if (setCookieHeaders.isEmpty()) return
        VeloSecurePrefs.mergeSetCookieHeaders(ctx, url, setCookieHeaders)
    }

    fun resolveEffectiveUserAgent(ctx: Context, url: String, globalFallbackUa: String): String {
        val siteUa = VeloSecurePrefs.getSiteUserAgent(ctx, url)
        return siteUa.ifBlank { globalFallbackUa }
    }
}
