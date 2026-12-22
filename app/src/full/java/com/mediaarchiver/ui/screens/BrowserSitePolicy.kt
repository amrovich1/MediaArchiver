package com.mediaarchiver.ui.screens

import android.net.Uri

/** Full edition: video pages are saved through the page extractor, never as raw stream pieces. */
internal object BrowserSitePolicy {
    private fun host(url: String) = Uri.parse(url).host.orEmpty().lowercase()

    private fun isVideoSite(url: String): Boolean = host(url).let { h ->
        h == "youtu.be" || h == "youtube.com" || h.endsWith(".youtube.com")
    }

    fun ignoresCapture(url: String, pageUrl: String): Boolean =
        host(url).endsWith("googlevideo.com") || isVideoSite(pageUrl)

    const val SITE_MODE_JS: String = """
        if (/(^|\.)youtube\.com$/i.test(location.hostname)) {
            mode = 'pages';
            pageLinks = 'a[href*="/watch?v="], a[href*="/shorts/"]';
        }
    """
}
