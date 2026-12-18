package com.mediaarchiver.ui.screens

import android.net.Uri
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.Locale

/**
 * Built-in browser AdBlock & tracker shield used by Velo Browser to block intrusive popup ads,
 * ad-network beacons, and third-party telemetry scripts cleanly without extra APK bloat.
 */
object BrowserAdBlockFilter {

    private val BLOCKED_AD_DOMAINS = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "pagead2.googlesyndication.com",
        "adnxs.com",
        "rubiconproject.com",
        "pubmatic.com",
        "openx.net",
        "criteo.com",
        "criteo.net",
        "taboola.com",
        "outbrain.com",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "exoclick.com",
        "juicyads.com",
        "trafficjunky.net",
        "mgid.com",
        "revcontent.com",
        "scorecardresearch.com",
        "quantserve.com",
        "moatads.com",
        "hotjar.com",
        "mixpanel.com",
        "segment.io",
        "amplitude.com",
        "ads.yahoo.com",
        "advertising.com",
        "amazon-adsystem.com",
        "smartadserver.com",
        "bidswitch.net",
        "casalemedia.com",
        "lijit.com",
        "yieldmo.com"
    )

    private val BLOCKED_PATH_HINTS = listOf(
        "/pagead/",
        "/adserver",
        "/popunder",
        "/vast.xml",
        "/vmap.xml",
        "ad_Impression",
        "prebid.js",
        "adsbygoogle.js"
    )

    fun isBlockedRequest(url: String, currentPageHost: String = ""): Boolean {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return false
        val lower = trimmed.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false

        val host = extractHost(lower)
        if (host.isBlank()) return false

        // Never break first-party main-page resources unless explicit ad script path
        val sameHost = currentPageHost.isNotBlank() &&
            (host == currentPageHost.lowercase(Locale.US) || host.endsWith(".${currentPageHost.lowercase(Locale.US)}"))

        if (!sameHost && BLOCKED_AD_DOMAINS.any { blocked -> host == blocked || host.endsWith(".$blocked") }) {
            return true
        }
        val pathAndQuery = lower.substringAfter(host, "")
        return BLOCKED_PATH_HINTS.any { hint -> pathAndQuery.contains(hint.lowercase(Locale.US)) }
    }

    fun emptyBlockedResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            ByteArrayInputStream(ByteArray(0))
        )
    }

    private fun extractHost(lowerUrl: String): String {
        val after = lowerUrl.substringAfter("://", "")
        val auth = after.substringBefore('/').substringBefore('?').substringBefore('#')
        return auth.substringAfter('@').substringBefore(':').removePrefix("www.")
    }
}
