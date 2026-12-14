package com.mediaarchiver.engine

import android.content.Context
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.UserAgentPreset
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

enum class LinkCategory {
    TORRENT_OR_MAGNET,
    FTP,
    HTTP_DIRECT_EXTENSION,
    TWITTER_X,
    KNOWN_SITE_RESOLVER,
    WEB_MEDIA_PAGE
}

class AuthRequiredException(
    val rawUrl: String,
    val traceReport: String,
    message: String
) : Exception(message)

class SnifferRecommendedException(
    val rawUrl: String,
    val traceReport: String,
    message: String
) : Exception(message)

object LinkRouter {

    private const val STAGE_TIMEOUT_MS = 8_000L
    private const val YTDLP_STAGE_TIMEOUT_MS = 25_000L

    private val DIRECT_FILE_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "mp3", "m4a", "opus", "flac", "wav",
        "jpg", "jpeg", "png", "webp", "gif", "avif", "bmp",
        "pdf", "zip", "rar", "7z", "tar", "gz", "iso", "dmg",
        "apk", "apks", "xapk", "exe", "msi", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "epub"
    )

    private val KNOWN_SITE_HOSTS = setOf(
        "drive.google.com", "docs.google.com",
        "dropbox.com", "dropboxusercontent.com",
        "imgur.com", "i.imgur.com",
        "reddit.com", "redd.it", "v.redd.it",
        "mediafire.com",
        "github.com", "raw.githubusercontent.com",
        "pbs.twimg.com", "video.twimg.com"
    )

    /**
     * Pure JVM-safe link pre-classification for routing and unit testing.
     */
    fun classifyLink(rawUrl: String): LinkCategory {
        val trimmed = rawUrl.trim()
        val lower = trimmed.lowercase(Locale.US)
        val pathNoQuery = lower.substringBefore('?').substringBefore('#')
        if (lower.startsWith("magnet:") ||
            pathNoQuery.endsWith(".torrent") ||
            lower.startsWith("content://") && lower.contains("torrent")
        ) {
            return LinkCategory.TORRENT_OR_MAGNET
        }
        if (lower.startsWith("ftp://")) {
            return LinkCategory.FTP
        }
        val host = extractHost(trimmed)
        if (TwitterResolver.isTwitterHost(trimmed) && TwitterResolver.extractTweetId(trimmed) != null) {
            return LinkCategory.TWITTER_X
        }
        if (KNOWN_SITE_HOSTS.any { host == it || host.endsWith(".$it") }) {
            return LinkCategory.KNOWN_SITE_RESOLVER
        }
        val ext = pathNoQuery.substringAfterLast('/', "").substringAfterLast('.', "")
        if (ext in DIRECT_FILE_EXTENSIONS) {
            return LinkCategory.HTTP_DIRECT_EXTENSION
        }
        return LinkCategory.WEB_MEDIA_PAGE
    }

    suspend fun inspect(
        ctx: Context,
        rawUrl: String,
        customHeaders: Map<String, String> = emptyMap(),
        skipCookies: Boolean = false
    ): InspectOutcome = withContext(Dispatchers.IO) {
        val traces = ArrayList<ResolutionTraceEntry>()

        fun record(stage: String, status: String, detail: String, startMs: Long) {
            val safeDetail = VeloUrlSecurity.redactCookiesAndSecrets(
                VeloUrlSecurity.redactSensitiveUrl(detail)
            )
            traces.add(
                ResolutionTraceEntry(
                    stage = stage,
                    status = status,
                    detail = safeDetail,
                    elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(0L)
                )
            )
        }

        fun formatTrace(): String = traces.joinToString("\n") { entry ->
            "• [${entry.stage}] ${entry.status} (${entry.elapsedMs}ms): ${entry.detail}"
        }

        fun attachTrace(outcome: InspectOutcome): InspectOutcome {
            val report = formatTrace()
            return when (outcome) {
                is InspectOutcome.DirectFile -> outcome.copy(traceReport = report)
                is InspectOutcome.YtDlpMedia -> outcome.copy(traceReport = report)
                is InspectOutcome.PageMedia -> outcome.copy(traceReport = report)
                is InspectOutcome.TorrentMedia -> outcome.copy(traceReport = report)
            }
        }

        val resolvedUrl = Downloader.resolveInstagramUrl(rawUrl.trim())
        val prefs = runCatching { SettingsDataStore(ctx).preferences.first() }.getOrNull()
        val ua = when (prefs?.userAgentPreset) {
            UserAgentPreset.MOBILE -> Downloader.BROWSER_UA_STRING
            UserAgentPreset.CUSTOM -> prefs.customUserAgent.ifBlank { DirectDownloader.DESKTOP_UA }
            else -> DirectDownloader.DESKTOP_UA
        }

        val initialCategory = classifyLink(resolvedUrl)

        // Stage A: Magnet / .torrent or FTP
        if (initialCategory == LinkCategory.TORRENT_OR_MAGNET) {
            val t0 = System.currentTimeMillis()
            val torrentResult = runCatching { TorrentEngine.inspectTorrent(ctx, resolvedUrl) }
            val info = torrentResult.getOrNull()
            if (info != null) {
                record("A:Torrent", "OK", "${info.name} (${info.files.size} files)", t0)
                return@withContext attachTrace(InspectOutcome.TorrentMedia(info))
            }
            val err = torrentResult.exceptionOrNull()?.message ?: "Torrent metadata unavailable"
            record("A:Torrent", "FAIL", err, t0)
            throw DownloadFailedException("$err\n\n${formatTrace()}")
        }

        if (initialCategory == LinkCategory.FTP) {
            val t0 = System.currentTimeMillis()
            val ftpOutcome = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
                runCatching { FtpDownloader.inspectFtp(resolvedUrl) }.getOrNull()
            }
            if (ftpOutcome != null) {
                record("A:FTP", "OK", "${ftpOutcome.fileName} (${ftpOutcome.contentLength} B)", t0)
                return@withContext attachTrace(InspectOutcome.DirectFile(ftpOutcome))
            }
            record("A:FTP", "FAIL", "FTP inspect failed or timed out", t0)
            throw DownloadFailedException("تعذر فحص رابط FTP\n\n${formatTrace()}")
        }

        // Stage B: HEAD / GET Range probe — non-HTML goes straight to DirectDownloader (8s timeout)
        val tB = System.currentTimeMillis()
        val probe = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
            DirectDownloader.probeUrlOptional(
                ctx = ctx,
                url = resolvedUrl,
                skipCookies = skipCookies,
                fastTimeout = true,
                customHeaders = customHeaders,
                userAgent = ua
            )
        }
        if (probe != null && PageMediaScraper.isDirectDownloadableContent(probe, resolvedUrl)) {
            record("B:HEAD/Range", "OK", "${probe.mimeType} • ${probe.fileName}", tB)
            return@withContext attachTrace(InspectOutcome.DirectFile(probe))
        } else {
            record("B:HEAD/Range", "SKIP", probe?.mimeType?.ifBlank { "no-mime" } ?: "timeout/non-direct", tB)
        }

        // Stage C: Cookie-less SiteResolvers (Twitter/X, Twimg, Drive, Dropbox, Imgur, Reddit, MediaFire, GitHub)
        val resolverCtx = ResolverContext(
            appContext = ctx,
            httpClient = DirectDownloader.fastProbeClient,
            userAgent = ua,
            customHeaders = customHeaders,
            skipCookies = skipCookies,
            trace = { msg -> record("C:ResolverNote", "INFO", msg, System.currentTimeMillis()) }
        )
        for (resolver in SiteResolverRegistry.resolvers) {
            if (!resolver.canHandle(resolvedUrl)) continue
            val tC = System.currentTimeMillis()
            val outcome = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
                runCatching { resolver.resolve(resolvedUrl, resolverCtx) }.getOrNull()
            }
            if (outcome != null) {
                record("C:${resolver.name}", "OK", "Resolved without cookies", tC)
                return@withContext attachTrace(outcome)
            }
            record("C:${resolver.name}", "FAIL", "No media or timed out", tC)
        }

        // Stage D: yt-dlp with existing client rotation (also handles HLS / DASH / m3u8)
        val tD = System.currentTimeMillis()
        var ytdlpErrorReason = ""
        val ytdlpInfo = withTimeoutOrNull(YTDLP_STAGE_TIMEOUT_MS) {
            runCatching {
                Downloader.inspect(
                    ctx = ctx,
                    url = resolvedUrl,
                    customHeaders = customHeaders,
                    userAgentOverride = if (prefs?.userAgentPreset == UserAgentPreset.CUSTOM) prefs.customUserAgent else null,
                    forceSkipCookies = skipCookies
                )
            }.onFailure { err ->
                if (err is DownloadCancelledException) throw err
                ytdlpErrorReason = err.message ?: err.javaClass.simpleName
            }.getOrNull()
        }
        if (ytdlpInfo != null) {
            record("D:yt-dlp", "OK", "${ytdlpInfo.platform} • ${ytdlpInfo.title.take(40)}", tD)
            return@withContext attachTrace(InspectOutcome.YtDlpMedia(ytdlpInfo))
        }
        if (ytdlpErrorReason.isBlank()) ytdlpErrorReason = "yt-dlp timed out or no formats"
        record("D:yt-dlp", "FAIL", ytdlpErrorReason.take(160), tD)

        // Special safeguard for X/Twitter photo tweets where yt-dlp says "No video could be found in this tweet"
        if (ytdlpErrorReason.contains("No video could be found in this tweet", ignoreCase = true) ||
            TwitterResolver.isTwitterHost(resolvedUrl)
        ) {
            val tTw = System.currentTimeMillis()
            val twOutcome = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
                runCatching { TwitterLinkResolver().resolve(resolvedUrl, resolverCtx) }.getOrNull()
            }
            if (twOutcome != null) {
                record("D2:TwitterPhotoFallback", "OK", "Extracted photo/media", tTw)
                return@withContext attachTrace(twOutcome)
            }
            record("D2:TwitterPhotoFallback", "FAIL", "No tweet photo found", tTw)
        }

        // Stage E: PageMediaScraper (OpenGraph + JSON-LD + <img> + <video> + <a>) — ALWAYS runs before any cookie prompt!
        val tE = System.currentTimeMillis()
        val scraped = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
            runCatching {
                PageMediaScraper.scrapeHtmlPage(
                    ctx = ctx,
                    pageUrl = resolvedUrl,
                    userAgent = ua,
                    customHeaders = customHeaders,
                    skipCookies = skipCookies
                )
            }.getOrNull()
        }
        if (scraped != null && scraped.items.isNotEmpty()) {
            record("E:PageScraper", "OK", "${scraped.items.size} items extracted", tE)
            return@withContext attachTrace(InspectOutcome.PageMedia(scraped))
        }
        record("E:PageScraper", "FAIL", "No extractable media tags on page", tE)

        // Stage F: All automatic stages exhausted -> Genuine auth vs WebView Sniffer recommendation
        val report = formatTrace()
        if (ErrorDiagnostics.isGenuineAuthError(ytdlpErrorReason) ||
            PageMediaScraper.isStoryOrAuthError(resolvedUrl, ytdlpErrorReason)
        ) {
            val msg = PageMediaScraper.buildFriendlyAuthMessage(resolvedUrl, ytdlpErrorReason)
            throw AuthRequiredException(rawUrl = resolvedUrl, traceReport = report, message = msg)
        }

        throw SnifferRecommendedException(
            rawUrl = resolvedUrl,
            traceReport = report,
            message = "تعذر استخراج الملف تلقائياً عبر المراحل المباشرة. يمكنك فتح الصفحة في متصفح الالتقاط داخل التطبيق لالتقاط الميديا أو التحميل مباشرة."
        )
    }

    private fun extractHost(url: String): String {
        val afterScheme = url.substringAfter("://", url)
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfter('@')
        return hostPort.substringBefore(':').lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
    }
}
