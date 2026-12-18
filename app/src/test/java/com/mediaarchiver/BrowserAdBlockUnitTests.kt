package com.mediaarchiver

import com.mediaarchiver.ui.screens.BrowserAdBlockFilter
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrowserAdBlockUnitTests {

    @Test
    fun `adblock filter blocks ad networks and tracking scripts while allowing legitimate hosts`() {
        assertTrue(BrowserAdBlockFilter.isBlockedRequest("https://googleads.g.doubleclick.net/pagead/view", "archive.org"))
        assertTrue(BrowserAdBlockFilter.isBlockedRequest("https://cdn.taboola.com/libtrc/loader.js", "example.com"))
        assertTrue(BrowserAdBlockFilter.isBlockedRequest("https://site.com/ads/popunder.js", "site.com"))

        assertFalse(BrowserAdBlockFilter.isBlockedRequest("https://archive.org/download/sample.mp4", "archive.org"))
        assertFalse(BrowserAdBlockFilter.isBlockedRequest("https://cdn.example.com/hls/master.m3u8", "example.com"))
        assertFalse(BrowserAdBlockFilter.isBlockedRequest("blob:https://example.com/123", "example.com"))
    }
}
