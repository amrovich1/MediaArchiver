package com.mediaarchiver

import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.domain.BulkRenameRule
import com.mediaarchiver.domain.ErrorCode
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.domain.RecoveryAction
import com.mediaarchiver.domain.SmartRenameEngine
import com.mediaarchiver.engine.FormatFallbackLadder
import com.mediaarchiver.engine.FormatFallbackStage
import com.mediaarchiver.engine.LinkCategory
import com.mediaarchiver.engine.LinkRouter
import com.mediaarchiver.engine.PinterestParser
import com.mediaarchiver.engine.SniffedMediaItem
import com.mediaarchiver.engine.TwitterResolver
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.security.VeloUrlSecurity
import com.mediaarchiver.ui.screens.CapturedBrowserMedia
import com.mediaarchiver.ui.screens.SniffMediaKind
import com.mediaarchiver.ui.screens.UrlRouteDecision
import com.mediaarchiver.ui.screens.VeloBrowserEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class VeloUnitTests {

    @Test
    fun `twitter syndication token is deterministic and strips zeroes and dots`() {
        val id = "1850000000000000000"
        val token1 = TwitterResolver.computeSyndicationToken(id)
        val token2 = TwitterResolver.computeSyndicationToken(id)
        assertEquals(token1, token2)
        assertTrue(token1.isNotBlank())
        assertFalse(token1.contains('0'))
        assertFalse(token1.contains('.'))
    }

    @Test
    fun `twitter parser selects highest bitrate mp4 and upgrades twimg to orig`() {
        val syndicationJson = """
            {
              "id_str": "1234567890",
              "text": "Sample tweet video",
              "user": { "screen_name": "velo_app", "name": "Velo" },
              "photos": [
                { "url": "https://pbs.twimg.com/media/AbcDef.jpg?name=small" }
              ],
              "video": {
                "poster": "https://pbs.twimg.com/ext_tw_video_thumb/1.jpg",
                "variants": [
                  { "src": "https://video.twimg.com/vid/pl/master.m3u8", "type": "application/x-mpegURL" },
                  { "src": "https://video.twimg.com/vid/320x180/low.mp4", "type": "video/mp4", "bitrate": 256000 },
                  { "src": "https://video.twimg.com/vid/1280x720/hd.mp4", "type": "video/mp4", "bitrate": 2176000 }
                ]
              }
            }
        """.trimIndent()

        val parsed = TwitterResolver.parseSyndicationOrFxJson(
            rawJson = syndicationJson,
            sourceUrl = "https://x.com/velo_app/status/1234567890",
            fallbackTweetId = "1234567890"
        )
        assertNotNull(parsed)
        assertEquals("Velo (@velo_app)", parsed!!.author)
        assertEquals("https://video.twimg.com/vid/1280x720/hd.mp4", parsed.videoUrl)
        assertEquals(
            listOf("https://pbs.twimg.com/media/AbcDef.jpg?name=orig"),
            parsed.photoUrls
        )
    }

    @Test
    fun `twitter parser handles fxtwitter nested tweet json`() {
        val fxJson = """
            {
              "code": 200,
              "tweet": {
                "id": "9988776655",
                "text": "FxTwitter photo post",
                "author": { "name": "Tester", "screen_name": "tester" },
                "media": {
                  "photos": [
                    { "url": "https://pbs.twimg.com/media/XYZ123.png" }
                  ]
                }
              }
            }
        """.trimIndent()

        val parsed = TwitterResolver.parseSyndicationOrFxJson(
            rawJson = fxJson,
            sourceUrl = "https://twitter.com/tester/status/9988776655"
        )
        assertNotNull(parsed)
        assertEquals("Tester (@tester)", parsed!!.author)
        assertNull(parsed.videoUrl)
        assertEquals(
            listOf("https://pbs.twimg.com/media/XYZ123.png?name=orig"),
            parsed.photoUrls
        )
    }

    @Test
    fun `sanitizeFileName removes path traversal and dangerous characters`() {
        val dirty = "../../etc/passwd\u0000:<>|*?.apk"
        val clean = VeloUrlSecurity.sanitizeFileName(dirty)
        assertFalse(clean.contains(".."))
        assertFalse(clean.contains("/"))
        assertFalse(clean.contains("\\"))
        assertFalse(clean.contains("\u0000"))
        assertFalse(clean.contains(":"))
        assertTrue(clean.endsWith(".apk"))
    }

    @Test
    fun `redactSensitiveUrl masks tokens and basic auth credentials`() {
        val raw = "https://alice:supersecret@cdn.example.com/file.mp4?token=abc123&expires=9999&quality=1080p"
        val redacted = VeloUrlSecurity.redactSensitiveUrl(raw)
        assertFalse(redacted.contains("alice"))
        assertFalse(redacted.contains("supersecret"))
        assertFalse(redacted.contains("abc123"))
        assertFalse(redacted.contains("9999"))
        assertTrue(redacted.contains("quality=1080p"))
        assertTrue(redacted.contains("token=***"))
    }

    @Test
    fun `expandPatternRanges zero-pads and respects cap`() {
        val expanded = VeloUrlSecurity.expandPatternRanges("https://example.com/ep_[001-004].mp4")
        assertEquals(
            listOf(
                "https://example.com/ep_001.mp4",
                "https://example.com/ep_002.mp4",
                "https://example.com/ep_003.mp4",
                "https://example.com/ep_004.mp4"
            ),
            expanded
        )

        val capped = VeloUrlSecurity.expandPatternRanges("https://example.com/f_[1-999].jpg", maxExpansion = 25)
        assertEquals(25, capped.size)
        assertEquals("https://example.com/f_1.jpg", capped.first())
        assertEquals("https://example.com/f_25.jpg", capped.last())
    }

    @Test
    fun `checksum detection and file verification work for md5 and sha256`() {
        val tmp = File.createTempFile("velo_hash_test", ".bin")
        try {
            val payload = "Velo universal downloader test payload".toByteArray(Charsets.UTF_8)
            tmp.writeBytes(payload)

            val sha256 = MessageDigest.getInstance("SHA-256")
                .digest(payload)
                .joinToString("") { "%02x".format(it) }
            val md5 = MessageDigest.getInstance("MD5")
                .digest(payload)
                .joinToString("") { "%02x".format(it) }

            assertEquals("SHA-256", VeloUrlSecurity.detectChecksumAlgorithm(sha256))
            assertEquals("MD5", VeloUrlSecurity.detectChecksumAlgorithm(md5))
            assertTrue(VeloUrlSecurity.verifyChecksum(tmp, sha256))
            assertTrue(VeloUrlSecurity.verifyChecksum(tmp, md5))
            assertFalse(VeloUrlSecurity.verifyChecksum(tmp, "0".repeat(64)))
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun `linkRouter classifyLink routes all expected categories accurately`() {
        assertEquals(
            LinkCategory.TORRENT_OR_MAGNET,
            LinkRouter.classifyLink("magnet:?xt=urn:btih:0123456789abcdef")
        )
        assertEquals(
            LinkCategory.TORRENT_OR_MAGNET,
            LinkRouter.classifyLink("https://mirror.org/ubuntu-24.04.torrent?dl=1")
        )
        assertEquals(
            LinkCategory.FTP,
            LinkRouter.classifyLink("ftp://ftp.example.org/pub/archive.tar.gz")
        )
        assertEquals(
            LinkCategory.TWITTER_X,
            LinkRouter.classifyLink("https://x.com/user/status/1845678901234567890")
        )
        assertEquals(
            LinkCategory.KNOWN_SITE_RESOLVER,
            LinkRouter.classifyLink("https://drive.google.com/file/d/1ABCdef/view")
        )
        assertEquals(
            LinkCategory.HTTP_DIRECT_EXTENSION,
            LinkRouter.classifyLink("https://files.example.com/releases/app-release.apk")
        )
        assertEquals(
            LinkCategory.WEB_MEDIA_PAGE,
            LinkRouter.classifyLink("https://www.youtube.com/watch?v=dQw4w9WgXcQ")
        )
    }

    @Test
    fun `downloadFileCategory classifies file types and packages correctly`() {
        assertEquals(
            DownloadFileCategory.APK,
            DownloadFileCategory.classify(fileName = "velo.apk", mimeType = "application/vnd.android.package-archive")
        )
        assertEquals(
            DownloadFileCategory.DOCUMENT,
            DownloadFileCategory.classify(url = "https://site.org/report.pdf")
        )
        assertEquals(
            DownloadFileCategory.ARCHIVE,
            DownloadFileCategory.classify(url = "https://site.org/bundle.tar.gz")
        )
        assertEquals(
            DownloadFileCategory.IMAGE,
            DownloadFileCategory.classify(url = "https://pbs.twimg.com/media/123.jpg?name=orig")
        )
        assertEquals(
            DownloadFileCategory.TORRENT,
            DownloadFileCategory.classify(url = "magnet:?xt=urn:btih:abcdef")
        )
        assertEquals(
            DownloadFileCategory.AUDIO,
            DownloadFileCategory.classify(engineKind = EngineKind.YTDLP, mediaType = MediaType.AUDIO)
        )
        assertTrue(VeloUrlSecurity.isExecutableOrPackage("installer.apk", ""))
    }

    @Test
    fun `browserEngine routes schemes safely without crashing on intent`() {
        assertEquals(UrlRouteDecision.LOAD_IN_WEBVIEW, VeloBrowserEngine.routeUrl("https://x.com/home"))
        assertEquals(UrlRouteDecision.LOAD_IN_WEBVIEW, VeloBrowserEngine.routeUrl("http://example.com/video.mp4"))
        assertEquals(UrlRouteDecision.SEND_MAGNET_TO_VELO, VeloBrowserEngine.routeUrl("magnet:?xt=urn:btih:012345"))
        assertEquals(UrlRouteDecision.IGNORE_SAFELY, VeloBrowserEngine.routeUrl("intent://open#Intent;end"))
        assertEquals(UrlRouteDecision.IGNORE_SAFELY, VeloBrowserEngine.routeUrl("javascript:void(0)"))
    }

    @Test
    fun `browserEngine classifies media and suppresses segment noise`() {
        assertEquals(
            SniffMediaKind.HLS_MANIFEST,
            VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/live/master.m3u8?token=abc")
        )
        assertEquals(
            SniffMediaKind.DASH_MANIFEST,
            VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/stream/manifest.mpd")
        )
        assertEquals(
            SniffMediaKind.VIDEO,
            VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/videoplayback?mime=video&itag=22")
        )
        assertEquals(
            SniffMediaKind.AUDIO,
            VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/audio/track.m4a")
        )
        assertEquals(
            SniffMediaKind.ARCHIVE_OR_DOC,
            VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/release/app.apk")
        )
        assertNull(VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/hls/seg-001.ts"))
        assertNull(VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/dash/chunk-004.m4s"))
        assertNull(VeloBrowserEngine.classifySniffUrl("https://cdn.example.com/assets/style.css"))
        assertNull(VeloBrowserEngine.classifySniffUrl("blob:https://example.com/1234-5678"))
        assertTrue(VeloBrowserEngine.isBlobOrDataUrl("blob:https://example.com/abc"))
    }

    @Test
    fun `browserEngine prioritizes manifests over regular items`() {
        val mp4 = CapturedBrowserMedia(
            item = SniffedMediaItem("https://cdn.example.com/clip.mp4", "clip.mp4", "video/mp4"),
            kind = SniffMediaKind.VIDEO,
            normalizedKey = "clip"
        )
        val hls = CapturedBrowserMedia(
            item = SniffedMediaItem("https://cdn.example.com/master.m3u8", "master.m3u8", "application/x-mpegURL"),
            kind = SniffMediaKind.HLS_MANIFEST,
            normalizedKey = "hls"
        )
        val sorted = VeloBrowserEngine.prioritizeCapturedItems(listOf(mp4, hls))
        assertEquals(SniffMediaKind.HLS_MANIFEST, sorted.first().kind)
    }

    @Test
    fun `securePrefs validates known platform session cookies`() {
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("x.com", setOf("guest_id", "auth_token")))
        assertFalse(VeloSecurePrefs.hasRequiredSessionCookie("x.com", setOf("guest_id", "ct0")))
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("instagram.com", setOf("mid", "sessionid")))
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("facebook.com", setOf("c_user", "xs")))
        assertFalse(VeloSecurePrefs.hasRequiredSessionCookie("facebook.com", setOf("c_user")))
        assertTrue(VeloSecurePrefs.hasRequiredSessionCookie("tiktok.com", setOf("sid_tt")))
    }

    @Test
    fun `pinterest parser extracts pin id, mp4+hls variants preferring highest mp4, and orig image`() {
        assertEquals("987654321", PinterestParser.extractPinId("https://www.pinterest.com/pin/987654321/"))
        val html = """
            <html><head>
            <meta property="og:title" content="Neon Tokyo Wallpaper" />
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"987654321":{"title":"Neon Tokyo Pin","videos":{"video_list":{"V_480P":{"url":"https://v1.pinimg.com/videos/mc/480p/aa/bb/cc.mp4","height":480,"width":270},"V_720P":{"url":"https://v1.pinimg.com/videos/mc/720p/aa/bb/cc.mp4","height":720,"width":405},"V_HLSV4":{"url":"https://v1.pinimg.com/videos/mc/hls/aa/bb/cc.m3u8","height":720},"V_HLSV3_MOBILE":{"url":"https://v1.pinimg.com/videos/mc/hls/aa/bb/cc_mobile.m3u8"}}},"images":{"orig":{"url":"https://i.pinimg.com/originals/11/22/33.jpg"}}}}}}}
            </script>
            </head><body></body></html>
        """.trimIndent()
        val parsed = PinterestParser.parsePinterestHtml(html, "https://www.pinterest.com/pin/987654321/")
        assertNotNull(parsed)
        assertEquals("987654321", parsed!!.pinId)
        assertEquals("https://v1.pinimg.com/videos/mc/720p/aa/bb/cc.mp4", parsed.videoUrl)
        assertFalse(parsed.isHls)
        assertEquals(4, parsed.videoVariants.size)
        assertTrue(parsed.videoVariants.first().isMp4)
        assertEquals(720, parsed.videoVariants.first().height)
        assertTrue(parsed.imageUrls.contains("https://i.pinimg.com/originals/11/22/33.jpg"))
    }

    @Test
    fun `pinterest parser handles hls-only, story pin, carousel, single image, empty response, and iht expMp4`() {
        // 1) HLS only
        val hlsOnlyHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"111222333":{"title":"HLS Only Pin","videos":{"video_list":{"V_HLSV4":{"url":"https://v1.pinimg.com/videos/mc/hls/11/22/33.m3u8","height":720},"V_HLSV3_MOBILE":{"url":"https://v1.pinimg.com/videos/mc/hls/11/22/33_m.m3u8"}}}}}}}}
            </script>
        """.trimIndent()
        val hlsPin = PinterestParser.parsePinterestHtml(hlsOnlyHtml, "https://www.pinterest.com/pin/111222333/")
        assertNotNull(hlsPin)
        assertTrue(hlsPin!!.isHls)
        assertEquals("https://v1.pinimg.com/videos/mc/hls/11/22/33.m3u8", hlsPin.videoUrl)
        assertEquals(2, hlsPin.videoVariants.size)

        // 2) Story pin
        val storyHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"222333444":{"title":"Idea Story","story_pin_data":{"pages":[{"blocks":[{"type":"story_pin_video_block","video":{"video_list":{"V_EXP7":{"url":"https://v1.pinimg.com/videos/iht/720p/st/or/y.mp4","height":720}}}}]}]}}}}}}
            </script>
        """.trimIndent()
        val storyPin = PinterestParser.parsePinterestHtml(storyHtml, "https://www.pinterest.com/pin/222333444/")
        assertNotNull(storyPin)
        assertEquals("https://v1.pinimg.com/videos/iht/720p/st/or/y.mp4", storyPin!!.videoUrl)
        assertFalse(storyPin.isHls)

        // 3) Single image strictly reads images.orig.url without rewriting small URLs
        val singleImgHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"333444555":{"title":"Artwork","images":{"236x":{"url":"https://i.pinimg.com/236x/aa/bb/cc.jpg"},"orig":{"url":"https://i.pinimg.com/originals/aa/bb/cc_real_orig.png"}}}}}}}
            </script>
        """.trimIndent()
        val imgPin = PinterestParser.parsePinterestHtml(singleImgHtml, "https://www.pinterest.com/pin/333444555/")
        assertNotNull(imgPin)
        assertNull(imgPin!!.videoUrl)
        assertEquals(listOf("https://i.pinimg.com/originals/aa/bb/cc_real_orig.png"), imgPin.imageUrls)

        // Ensures small 236x-only without orig is NOT fabricated into /originals/
        val noOrigImgHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"333444556":{"title":"ThumbOnly","images":{"236x":{"url":"https://i.pinimg.com/236x/dd/ee/ff.jpg"}}}}}}}
            </script>
        """.trimIndent()
        assertNull(PinterestParser.parsePinterestHtml(noOrigImgHtml, "https://www.pinterest.com/pin/333444556/"))

        // 4) Carousel data
        val carouselHtml = """
            <script id="__PWS_DATA__" type="application/json">
              {"props":{"initialReduxState":{"pins":{"444555666":{"title":"Carousel Set","carousel_data":{"carousel_slots":[{"images":{"orig":{"url":"https://i.pinimg.com/originals/c1.jpg"}}},{"images":{"orig":{"url":"https://i.pinimg.com/originals/c2.jpg"}}}]}}}}}}
            </script>
        """.trimIndent()
        val carouselPin = PinterestParser.parsePinterestHtml(carouselHtml, "https://www.pinterest.com/pin/444555666/")
        assertNotNull(carouselPin)
        assertEquals(
            listOf("https://i.pinimg.com/originals/c1.jpg", "https://i.pinimg.com/originals/c2.jpg"),
            carouselPin!!.imageUrls
        )

        // 5) Empty / blank response
        assertNull(PinterestParser.parsePinterestHtml("", "https://www.pinterest.com/pin/999/"))
        assertNull(PinterestParser.parsePinterestHtml("<html><body>No media</body></html>", "https://www.pinterest.com/pin/999/"))

        // 6) iht/expMp4 links in escaped JSON/HTML
        val expMp4Html = """
            <html><body>
              <script>window.__DATA__ = {"v":"https:\/\/v1.pinimg.com\/videos\/iht\/expMp4\/ab\/cd\/ef_720w.mp4?tag=1"};</script>
            </body></html>
        """.trimIndent()
        val expPin = PinterestParser.parsePinterestHtml(expMp4Html, "https://www.pinterest.com/pin/555666777/")
        assertNotNull(expPin)
        assertEquals("https://v1.pinimg.com/videos/iht/expMp4/ab/cd/ef_720w.mp4?tag=1", expPin!!.videoUrl)
        assertFalse(expPin.isHls)
        assertTrue(expPin.videoVariants.first().isMp4)
    }

    @Test
    fun `format fallback ladder walks stages, parses dump json, and picks best direct url`() {
        assertTrue(FormatFallbackLadder.isFormatUnavailableError("[Pinterest] 123: Requested format is not available"))
        assertEquals(FormatFallbackStage.UNIVERSAL_BEST, FormatFallbackLadder.nextStage(FormatFallbackStage.PRIMARY_SELECTOR))
        assertEquals(FormatFallbackStage.NO_FORMAT_FILTER, FormatFallbackLadder.nextStage(FormatFallbackStage.UNIVERSAL_BEST))
        assertEquals(FormatFallbackStage.DUMP_JSON_DIRECT_PICK, FormatFallbackLadder.nextStage(FormatFallbackStage.NO_FORMAT_FILTER))
        assertEquals(FormatFallbackStage.GHOST_SNIFFER, FormatFallbackLadder.nextStage(FormatFallbackStage.DUMP_JSON_DIRECT_PICK))
        assertNull(FormatFallbackLadder.nextStage(FormatFallbackStage.GHOST_SNIFFER))

        val dumpJson = """
            {
              "id": "pin123",
              "http_headers": {"User-Agent": "CustomUA"},
              "formats": [
                {"format_id": "hls-720", "ext": "mp4", "protocol": "m3u8_native", "width": 720, "height": 1280, "vcodec": "avc1", "acodec": "mp4a", "tbr": 1500.0, "url": "https://cdn.example.com/stream.m3u8"},
                {"format_id": "mp4-480", "ext": "mp4", "protocol": "https", "width": 480, "height": 854, "vcodec": "avc1", "acodec": "mp4a", "tbr": 900.0, "url": "https://cdn.example.com/low.mp4"},
                {"format_id": "mp4-1080", "ext": "mp4", "protocol": "https", "width": 1080, "height": 1920, "vcodec": "avc1", "acodec": "mp4a", "tbr": 2400.0, "url": "https://cdn.example.com/hd.mp4"}
              ]
            }
        """.trimIndent()
        val candidates = FormatFallbackLadder.parseDumpJsonFormats(dumpJson)
        assertEquals(3, candidates.size)
        val picked = FormatFallbackLadder.pickBestDirectFormat(candidates, audioOnly = false)
        assertNotNull(picked)
        assertEquals("mp4-1080", picked!!.formatId)
        assertEquals("https://cdn.example.com/hd.mp4", picked.url)
        val traceLines = FormatFallbackLadder.formatTraceLines(candidates)
        assertEquals(3, traceLines.size)
        assertTrue(traceLines.any { it.contains("format_id=hls-720") && it.contains("protocol=m3u8_native") })
    }

    @Test
    fun `filename template formatter expands seq zero-padded and preserves arabic characters`() {
        val formatted = FilenameTemplateFormatter.formatFilename(
            template = "{seq} - {title} ({quality})",
            title = "مراجعة هاتف سامسونج",
            platform = "YouTube",
            channel = "قناة التقنية",
            quality = "1080p",
            id = "abc123",
            seq = 3
        )
        assertTrue(formatted.startsWith("03 - "))
        assertTrue(formatted.contains("مراجعة هاتف سامسونج"))
        assertTrue(formatted.contains("1080p"))
    }

    @Test
    fun `error diagnostics maps errors to accurate recovery actions`() {
        val authDiag = ErrorDiagnostics.diagnoseDetailed("HTTP Error 401: login required to confirm you are not a bot")
        assertEquals(ErrorCode.AUTH_REQUIRED, authDiag.errorCode)
        assertEquals(RecoveryAction.RELOGIN_BROWSER, authDiag.recoveryAction)

        val storageDiag = ErrorDiagnostics.diagnoseDetailed("java.io.IOException: write failed: ENOSPC (No space left on device)")
        assertEquals(ErrorCode.STORAGE_FULL, storageDiag.errorCode)
        assertEquals(RecoveryAction.FREE_STORAGE, storageDiag.recoveryAction)

        val formatDiag = ErrorDiagnostics.diagnoseDetailed("Requested format is not available")
        assertEquals(ErrorCode.FORMAT_UNAVAILABLE, formatDiag.errorCode)
        assertEquals(RecoveryAction.RETRY_NOW, formatDiag.recoveryAction)
    }

    @Test
    fun `smart rename engine generates clean sequential and prefix previews`() {
        val sample = listOf(
            DownloadTaskEntity(id = 1L, url = "https://example.com/1", title = "clip_one"),
            DownloadTaskEntity(id = 2L, url = "https://example.com/2", title = "clip_two")
        )
        val seqPreview = SmartRenameEngine.previewBulkRename(
            sample,
            BulkRenameRule.Sequential(baseTitle = "Episode", startAt = 5)
        )
        assertEquals("Episode 05", seqPreview[0].newBaseName)
        assertEquals("Episode 06", seqPreview[1].newBaseName)

        val prefixPreview = SmartRenameEngine.previewBulkRename(
            sample,
            BulkRenameRule.AddPrefix("[Velo] ")
        )
        assertEquals("[Velo] clip_one", prefixPreview[0].newBaseName)
    }
}
