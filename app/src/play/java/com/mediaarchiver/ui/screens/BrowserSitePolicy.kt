package com.mediaarchiver.ui.screens

/** Play edition: direct files only. Streamed players get no marker and their pieces are never captured. */
internal object BrowserSitePolicy {
    fun ignoresCapture(url: String, pageUrl: String): Boolean =
        url.substringBefore('?').contains("/videoplayback")

    const val SITE_MODE_JS: String = "pageMarks = false;"
}
