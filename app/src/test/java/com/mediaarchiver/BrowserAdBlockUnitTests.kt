package com.mediaarchiver

import com.mediaarchiver.ui.screens.BrowserAdBlockFilter
import com.mediaarchiver.ui.screens.BrowserMarkers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun `browser empty-area script uses passive non-blocking listeners and excludes media, shadow controls, and youtube overlays`() {
        val js = BrowserMarkers.script("mode = 'pages';")
        assertTrue(js.contains("passive: true"))
        assertTrue(js.contains("deepElementsFromPoint"))
        assertTrue(js.contains("isInsideMediaPlayerRect"))
        assertTrue(js.contains("mediaSnapshot"))
        assertTrue(js.contains("composedPath"))
        assertTrue(js.contains("ytm-"))
        assertTrue(js.contains("#movie_player"))
        assertFalse(js.contains("ev.preventDefault()"))
        // Velo mark button click is isolated only to b.__item download button, never general page clicks.
        assertTrue(BrowserMarkers.isToggleBars("{\"toggleBars\":1}"))
        assertFalse(BrowserMarkers.isToggleBars("{\"toggleBars\":0}"))
        val mark = BrowserMarkers.parse("{\"mark\":1,\"url\":\"https://example.com/video.mp4\",\"type\":\"video\",\"title\":\"Clip\"}")
        assertNotNull(mark)
        assertEquals("https://example.com/video.mp4", mark?.url)
        assertNull(BrowserMarkers.parse("{\"mark\":1,\"url\":\"javascript:alert(1)\"}"))
    }
}
