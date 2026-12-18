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
import com.mediaarchiver.engine.SniffedMediaItem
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
    fun `linkRouter classifyLink routes flavor-agnostic categories accurately`() {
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
            LinkCategory.KNOWN_SITE_RESOLVER,
            LinkRouter.classifyLink("https://drive.google.com/file/d/1ABCdef/view")
        )
        assertEquals(
            LinkCategory.HTTP_DIRECT_EXTENSION,
            LinkRouter.classifyLink("https://files.example.com/releases/app-release.apk")
        )
        assertEquals(
            LinkCategory.KNOWN_SITE_RESOLVER,
            LinkRouter.classifyLink("https://archive.org/details/sample_media_item")
        )
        assertEquals(
            LinkCategory.WEB_MEDIA_PAGE,
            LinkRouter.classifyLink("https://media.example.org/watch/sample-item")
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
            DownloadFileCategory.classify(url = "https://cdn.example.com/photos/123.jpg")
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
        assertEquals(UrlRouteDecision.LOAD_IN_WEBVIEW, VeloBrowserEngine.routeUrl("https://archive.org/"))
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
    fun `format fallback ladder walks stages, parses dump json, and picks best direct url`() {
        assertTrue(FormatFallbackLadder.isFormatUnavailableError("[Extractor] 123: Requested format is not available"))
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
            platform = "Archive",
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
