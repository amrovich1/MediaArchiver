package com.mediaarchiver

import com.mediaarchiver.engine.FlavorEngineProvider
import com.mediaarchiver.engine.PlayStreamDownloader
import com.mediaarchiver.security.VeloSecurePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayComplianceUnitTests {

    @Test
    fun `play flavor disables yt-dlp, self-updater, and social resolvers`() {
        assertTrue(BuildConfig.IS_PLAY_EDITION)
        assertFalse(BuildConfig.ENABLE_YTDLP)
        assertFalse(BuildConfig.ENABLE_SELF_UPDATER)
        assertFalse(BuildConfig.ENABLE_SOCIAL_RESOLVERS)

        val backend = FlavorEngineProvider.backend
        assertTrue(backend.resolvers.isEmpty())
        assertNull(backend.checkForAppUpdate())
        assertEquals("", backend.cookieAliasDomain("https://i.pinimg.com/originals/1.jpg"))
        assertEquals("https://example.com/a", backend.preNormalizeUrl("https://example.com/a"))
    }

    @Test
    fun `play flavor lists contain zero social video platforms`() {
        val backend = FlavorEngineProvider.backend
        val blockedNames = listOf("youtube", "tiktok", "instagram", "pinterest", "twitter", "facebook")
        val blockedDomains = listOf("x.com", "t.me", "youtube.com", "tiktok.com", "instagram.com", "pinterest.com", "facebook.com")
        val platformText = backend.supportedPlatforms.joinToString(" ").lowercase()
        val domains = (backend.supportedCookieDomains + VeloSecurePrefs.PLATFORM_ACCOUNT_PRESETS.map { it.domain })
            .map { it.lowercase() }

        blockedNames.forEach { term ->
            assertFalse("Play flavor platforms must not expose $term", platformText.contains(term))
            assertFalse("Play flavor domains must not expose $term", domains.any { it.contains(term) })
        }
        blockedDomains.forEach { blockedDomain ->
            assertFalse(
                "Play flavor domains must not expose $blockedDomain",
                domains.any { it == blockedDomain || it.endsWith(".$blockedDomain") }
            )
        }
        assertFalse(backend.isShortPostLink("https://x.com/user/status/123"))
    }

    @Test
    fun `play stream downloader selects highest HLS master variant and rejects encrypted DRM`() {
        val master = """
            #EXTM3U
            #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=640x360
            360p/index.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3200000,RESOLUTION=1920x1080
            1080p/index.m3u8
        """.trimIndent()
        val parsedMaster = PlayStreamDownloader.parseHlsPlaylist(master, "https://cdn.example.com/hls/master.m3u8")
        assertTrue(parsedMaster.isMasterPlaylist)
        assertFalse(parsedMaster.isEncryptedOrDrm)
        assertEquals("https://cdn.example.com/hls/1080p/index.m3u8", parsedMaster.bestVariantUrl)

        val encrypted = """
            #EXTM3U
            #EXT-X-KEY:METHOD=AES-128,URI="https://cdn.example.com/key"
            #EXTINF:6.0,
            seg1.ts
        """.trimIndent()
        val parsedDrm = PlayStreamDownloader.parseHlsPlaylist(encrypted, "https://cdn.example.com/hls/playlist.m3u8")
        assertTrue(parsedDrm.isEncryptedOrDrm)
    }

    @Test
    fun `play stream downloader parses open HLS segments and rejects protected DASH MPD`() {
        val media = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:4.0,
            seg0.m4s
            #EXTINF:4.0,
            seg1.m4s
        """.trimIndent()
        val parsed = PlayStreamDownloader.parseHlsPlaylist(media, "https://cdn.example.com/live/index.m3u8")
        assertFalse(parsed.isMasterPlaylist)
        assertFalse(parsed.isEncryptedOrDrm)
        assertEquals("https://cdn.example.com/live/init.mp4", parsed.initSegmentUrl)
        assertEquals(2, parsed.segmentUrls.size)
        assertEquals("mp4", parsed.preferredExt)

        val protectedMpd = """<MPD><Period><AdaptationSet><ContentProtection schemeIdUri="urn:mpeg:dash:mp4protection:2011"/></AdaptationSet></Period></MPD>"""
        val drmMpd = PlayStreamDownloader.parseDashMpd(protectedMpd, "https://cdn.example.com/manifest.mpd")
        assertTrue(drmMpd.isEncryptedOrDrm)

        val openMpd = """
            <MPD>
              <Period>
                <AdaptationSet>
                  <Representation bandwidth="500000"><BaseURL>low.mp4</BaseURL></Representation>
                  <Representation bandwidth="2500000"><BaseURL>high.mp4</BaseURL></Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        val parsedMpd = PlayStreamDownloader.parseDashMpd(openMpd, "https://cdn.example.com/dash/manifest.mpd")
        assertFalse(parsedMpd.isEncryptedOrDrm)
        assertEquals(listOf("https://cdn.example.com/dash/high.mp4"), parsedMpd.segmentUrls)
    }
}
