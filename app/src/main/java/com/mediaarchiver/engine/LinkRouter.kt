package com.mediaarchiver.engine

import android.content.Context
import android.util.LruCache
import com.mediaarchiver.data.db.HostReliabilityEntity
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.prefs.UserAgentPreset
import com.mediaarchiver.domain.ErrorDiagnostics
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class LinkCategory {
    TORRENT_OR_MAGNET,
    FTP,
    HTTP_DIRECT_EXTENSION,
    TWITTER_X,
    KNOWN_SITE_RESOLVER,
    WEB_MEDIA_PAGE
}

data class EarlyInspectMeta(
    val title: String,
    val thumbnailUrl: String,
    val platform: String
)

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
    private const val INSPECT_CACHE_TTL_MS = 3 * 60 * 1000L

    private data class CachedInspectEntry(
        val outcome: InspectOutcome,
        val timestampMs: Long
    )

    private val routerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inspectCache = object : LruCache<String, CachedInspectEntry>(32) {}
    private val cacheLock = Any()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<InspectOutcome>>()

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
        "pbs.twimg.com", "video.twimg.com",
        "pinterest.com", "pin.it", "pinimg.com"
    )

    private val SKIP_HEAD_PROBE_HOSTS = setOf(
        "youtube.com", "youtu.be", "youtube-nocookie.com",
        "tiktok.com", "vm.tiktok.com", "vt.tiktok.com",
        "instagram.com", "instagr.am",
        "facebook.com", "fb.watch", "fb.com",
        "x.com", "twitter.com", "fxtwitter.com", "vxtwitter.com", "t.co",
        "twitch.tv", "clips.twitch.tv",
        "reddit.com", "redd.it",
        "pinterest.com", "pin.it",
        "bilibili.com", "b23.tv",
        "vimeo.com",
        "soundcloud.com",
        "threads.net",
        "t.me", "telegram.me"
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
            (lower.startsWith("content://") && lower.contains("torrent"))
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

    fun invalidateCacheForUrl(url: String) {
        val normalized = url.trim()
        synchronized(cacheLock) {
            val snapshot = inspectCache.snapshot().keys
            snapshot.filter { it.startsWith("$normalized|") }.forEach { inspectCache.remove(it) }
        }
    }

    suspend fun inspect(
        ctx: Context,
        rawUrl: String,
        customHeaders: Map<String, String> = emptyMap(),
        skipCookies: Boolean = false,
        bypassCache: Boolean = false,
        onEarlyMeta: ((EarlyInspectMeta) -> Unit)? = null
    ): InspectOutcome = withContext(Dispatchers.IO) {
        val cleanKeyUrl = rawUrl.trim()
        val cacheKey = buildCacheKey(cleanKeyUrl, customHeaders, skipCookies)

        if (!bypassCache) {
            val cached = synchronized(cacheLock) { inspectCache.get(cacheKey) }
            if (cached != null && (System.currentTimeMillis() - cached.timestampMs) <= INSPECT_CACHE_TTL_MS) {
                return@withContext cached.outcome
            }
            val running = inFlight[cacheKey]
            if (running != null && running.isActive) {
                return@withContext running.await()
            }
        }

        val deferred = CompletableDeferred<InspectOutcome>()
        val existing = if (!bypassCache) inFlight.putIfAbsent(cacheKey, deferred) else null
        if (existing != null && existing.isActive) {
            return@withContext existing.await()
        }

        try {
            val outcome = executeInspectPipeline(
                ctx = ctx,
                rawUrl = cleanKeyUrl,
                customHeaders = customHeaders,
                skipCookies = skipCookies,
                onEarlyMeta = onEarlyMeta
            )
            if (!bypassCache) {
                synchronized(cacheLock) {
                    inspectCache.put(cacheKey, CachedInspectEntry(outcome, System.currentTimeMillis()))
                }
            }
            deferred.complete(outcome)
            outcome
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            inFlight.remove(cacheKey, deferred)
        }
    }

    private suspend fun executeInspectPipeline(
        ctx: Context,
        rawUrl: String,
        customHeaders: Map<String, String>,
        skipCookies: Boolean,
        onEarlyMeta: ((EarlyInspectMeta) -> Unit)?
    ): InspectOutcome = coroutineScope {
        val inspectStartMs = System.currentTimeMillis()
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
        val host = extractHost(resolvedUrl)
        val prefs = runCatching { SettingsDataStore(ctx).preferences.first() }.getOrNull()
        val baseUa = when (prefs?.userAgentPreset) {
            UserAgentPreset.MOBILE -> Downloader.BROWSER_UA_STRING
            UserAgentPreset.CUSTOM -> prefs.customUserAgent.ifBlank { DirectDownloader.DESKTOP_UA }
            else -> DirectDownloader.DESKTOP_UA
        }
        val ua = if (!skipCookies) {
            CookieSyncBridge.resolveEffectiveUserAgent(ctx, resolvedUrl, baseUa)
        } else baseUa

        val orgDao = runCatching { VeloDatabase.getInstance(ctx).archiveOrganizationDao() }.getOrNull()
        val hostRel = runCatching { orgDao?.getHostReliability(host) }.getOrNull()
        val siteRule = runCatching {
            orgDao?.getAllSiteRules()?.firstOrNull {
                host == it.hostPattern || host.endsWith(".${it.hostPattern}")
            }
        }.getOrNull()
        val preferredStrategy = siteRule?.preferredStrategy?.ifBlank { null }
            ?: hostRel?.winningStrategy?.ifBlank { null }
        val effectiveSkipCookies = skipCookies || (siteRule != null && !siteRule.useAccountCookies)

        fun persistSuccess(strategy: String) {
            val elapsed = (System.currentTimeMillis() - inspectStartMs).coerceAtLeast(1L)
            if (host.isBlank() || orgDao == null) return
            routerScope.launch {
                runCatching {
                    val prev = orgDao.getHostReliability(host) ?: HostReliabilityEntity(host = host)
                    val totalSucc = prev.successCount + 1
                    val avg = if (prev.lastAvgInspectMs <= 0L) elapsed else ((prev.lastAvgInspectMs * 3L + elapsed) / 4L)
                    orgDao.upsertHostReliability(
                        prev.copy(
                            winningStrategy = strategy,
                            successCount = totalSucc,
                            consecutiveFailures = 0,
                            lastAvgInspectMs = avg,
                            lastSuccessAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        fun persistFailure() {
            if (host.isBlank() || orgDao == null) return
            routerScope.launch {
                runCatching {
                    val prev = orgDao.getHostReliability(host) ?: HostReliabilityEntity(host = host)
                    orgDao.upsertHostReliability(
                        prev.copy(
                            failureCount = prev.failureCount + 1,
                            consecutiveFailures = prev.consecutiveFailures + 1,
                            lastFailureAtMs = System.currentTimeMillis()
                        )
                    )
                }
            }
        }

        val initialCategory = classifyLink(resolvedUrl)

        // Stage A: Magnet / .torrent or FTP
        if (initialCategory == LinkCategory.TORRENT_OR_MAGNET) {
            val t0 = System.currentTimeMillis()
            val torrentResult = runCatching { TorrentEngine.inspectTorrent(ctx, resolvedUrl) }
            val info = torrentResult.getOrNull()
            if (info != null) {
                record("A:Torrent", "OK", "${info.name} (${info.files.size} files)", t0)
                persistSuccess("torrent")
                return@coroutineScope attachTrace(InspectOutcome.TorrentMedia(info))
            }
            val err = torrentResult.exceptionOrNull()?.message ?: "Torrent metadata unavailable"
            record("A:Torrent", "FAIL", err, t0)
            persistFailure()
            throw DownloadFailedException("$err\n\n${formatTrace()}")
        }

        if (initialCategory == LinkCategory.FTP) {
            val t0 = System.currentTimeMillis()
            val ftpOutcome = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
                runCatching { FtpDownloader.inspectFtp(resolvedUrl) }.getOrNull()
            }
            if (ftpOutcome != null) {
                record("A:FTP", "OK", "${ftpOutcome.fileName} (${ftpOutcome.contentLength} B)", t0)
                persistSuccess("ftp")
                return@coroutineScope attachTrace(InspectOutcome.DirectFile(ftpOutcome))
            }
            record("A:FTP", "FAIL", "FTP inspect failed or timed out", t0)
            persistFailure()
            throw DownloadFailedException("تعذر فحص رابط FTP\n\n${formatTrace()}")
        }

        // Host-first optimization: skip slow HEAD probe on known social/video pages unless extension explicitly says direct file
        val isKnownStreamingHost = SKIP_HEAD_PROBE_HOSTS.any { host == it || host.endsWith(".$it") }
        val shouldSkipHeadProbe = isKnownStreamingHost && initialCategory != LinkCategory.HTTP_DIRECT_EXTENSION

        if (!shouldSkipHeadProbe) {
            val tB = System.currentTimeMillis()
            val probe = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
                DirectDownloader.probeUrlOptional(
                    ctx = ctx,
                    url = resolvedUrl,
                    skipCookies = effectiveSkipCookies,
                    fastTimeout = true,
                    customHeaders = customHeaders,
                    userAgent = ua
                )
            }
            if (probe != null && PageMediaScraper.isDirectDownloadableContent(probe, resolvedUrl)) {
                record("B:HEAD/Range", "OK", "${probe.mimeType} • ${probe.fileName}", tB)
                persistSuccess("direct")
                return@coroutineScope attachTrace(InspectOutcome.DirectFile(probe))
            } else {
                record("B:HEAD/Range", "SKIP", probe?.mimeType?.ifBlank { "no-mime" } ?: "timeout/non-direct", tB)
            }
        } else {
            record("B:HEAD/Range", "HOST_SKIP", "Skipped HEAD probe on streaming host $host", System.currentTimeMillis())
        }

        // Lightweight early OpenGraph preview in parallel when UI passes onEarlyMeta
        val earlyJob = if (onEarlyMeta != null && initialCategory != LinkCategory.HTTP_DIRECT_EXTENSION) {
            launch(Dispatchers.IO) {
                withTimeoutOrNull(2_800L) {
                    fetchQuickEarlyMeta(resolvedUrl, ua)?.let { onEarlyMeta(it) }
                }
            }
        } else null

        val resolverCtx = ResolverContext(
            appContext = ctx,
            httpClient = DirectDownloader.fastProbeClient,
            userAgent = ua,
            customHeaders = customHeaders,
            skipCookies = effectiveSkipCookies,
            trace = { msg -> record("C:ResolverNote", "INFO", msg, System.currentTimeMillis()) }
        )

        suspend fun runSiteResolvers(): InspectOutcome? {
            val matching = SiteResolverRegistry.resolvers.filter { it.canHandle(resolvedUrl) }
            for (resolver in matching) {
                val tC = System.currentTimeMillis()
                val outcome = withTimeoutOrNull(STAGE_TIMEOUT_MS) {
                    runCatching { resolver.resolve(resolvedUrl, resolverCtx) }.getOrNull()
                }
                if (outcome != null) {
                    record("C:${resolver.name}", "OK", "Resolved without cookies", tC)
                    return outcome
                }
                record("C:${resolver.name}", "FAIL", "No media or timed out", tC)
            }
            return null
        }

        var ytdlpErrorReason = ""
        suspend fun runYtDlpStage(): MediaInfo? {
            val tD = System.currentTimeMillis()
            val ytdlpInfo = withTimeoutOrNull(YTDLP_STAGE_TIMEOUT_MS) {
                runCatching {
                    Downloader.inspect(
                        ctx = ctx,
                        url = resolvedUrl,
                        customHeaders = customHeaders,
                        userAgentOverride = if (prefs?.userAgentPreset == UserAgentPreset.CUSTOM) prefs.customUserAgent else null,
                        forceSkipCookies = effectiveSkipCookies
                    )
                }.onFailure { err ->
                    if (err is DownloadCancelledException) throw err
                    ytdlpErrorReason = err.message ?: err.javaClass.simpleName
                }.getOrNull()
            }
            if (ytdlpInfo != null) {
                record("D:yt-dlp", "OK", "${ytdlpInfo.platform} • ${ytdlpInfo.title.take(40)}", tD)
            } else {
                if (ytdlpErrorReason.isBlank()) ytdlpErrorReason = "yt-dlp timed out or no formats"
                record("D:yt-dlp", "FAIL", ytdlpErrorReason.take(160), tD)
            }
            return ytdlpInfo
        }

        // Reliability-guided ordering: if a host historically wins with yt-dlp, run yt-dlp before SiteResolvers unless it's a known resolver site
        if (preferredStrategy == "ytdlp" && initialCategory != LinkCategory.KNOWN_SITE_RESOLVER) {
            val ytFirst = runYtDlpStage()
            if (ytFirst != null) {
                earlyJob?.cancel()
                persistSuccess("ytdlp")
                return@coroutineScope attachTrace(InspectOutcome.YtDlpMedia(ytFirst))
            }
            val cFallback = runSiteResolvers()
            if (cFallback != null) {
                earlyJob?.cancel()
                persistSuccess("resolver")
                return@coroutineScope attachTrace(cFallback)
            }
        } else {
            // Standard Stage C (fast cookie-less resolvers) -> Stage D (yt-dlp)
            val cOutcome = runSiteResolvers()
            if (cOutcome != null) {
                earlyJob?.cancel()
                persistSuccess("resolver")
                return@coroutineScope attachTrace(cOutcome)
            }
            val ytOutcome = runYtDlpStage()
            if (ytOutcome != null) {
                earlyJob?.cancel()
                persistSuccess("ytdlp")
                return@coroutineScope attachTrace(InspectOutcome.YtDlpMedia(ytOutcome))
            }
        }

        earlyJob?.cancel()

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
                persistSuccess("twitter_photo")
                return@coroutineScope attachTrace(twOutcome)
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
                    skipCookies = effectiveSkipCookies
                )
            }.getOrNull()
        }
        if (scraped != null && scraped.items.isNotEmpty()) {
            record("E:PageScraper", "OK", "${scraped.items.size} items extracted", tE)
            persistSuccess("scraper")
            return@coroutineScope attachTrace(InspectOutcome.PageMedia(scraped))
        }
        record("E:PageScraper", "FAIL", "No extractable media tags on page", tE)

        // Stage F: Automatic Headless Ghost Sniffer (12s, mobile UA, JS autoplay + request interception)
        val tF = System.currentTimeMillis()
        val ghostResult = runCatching {
            HeadlessGhostSniffer.sniff(
                ctx = ctx,
                targetUrl = resolvedUrl,
                timeoutMs = 12_000L,
                skipCookies = effectiveSkipCookies
            )
        }.getOrNull()

        if (ghostResult != null && ghostResult.items.isNotEmpty()) {
            record("F:GhostSniffer", "OK", ghostResult.traceNote, tF)
            persistSuccess("ghost_sniffer")
            val primary = ghostResult.items.first()
            val primaryHeaders = LinkedHashMap<String, String>().apply {
                if (primary.referer.isNotBlank()) put("Referer", primary.referer)
                if (primary.userAgent.isNotBlank()) put("User-Agent", primary.userAgent)
                if (primary.cookieHeader.isNotBlank()) put("Cookie", primary.cookieHeader)
            }
            val options = ghostResult.items.mapIndexed { idx, item ->
                val isHls = item.url.substringBefore('?').endsWith(".m3u8", true) ||
                    item.mimeType.contains("mpegurl", true)
                val isDash = item.url.substringBefore('?').endsWith(".mpd", true) ||
                    item.mimeType.contains("dash+xml", true)
                val guessedHeight = when {
                    item.url.contains("1080", true) -> 1080
                    item.url.contains("720", true) -> 720
                    item.url.contains("480", true) -> 480
                    item.url.contains("360", true) -> 360
                    else -> if (isHls || isDash) 720 else 480
                }
                val itemHeaders = LinkedHashMap<String, String>().apply {
                    if (item.referer.isNotBlank()) put("Referer", item.referer)
                    if (item.userAgent.isNotBlank()) put("User-Agent", item.userAgent)
                    if (item.cookieHeader.isNotBlank()) put("Cookie", item.cookieHeader)
                }
                QualityOption(
                    height = guessedHeight,
                    bytes = item.sizeBytes,
                    streamUrl = item.url,
                    isHls = isHls || isDash,
                    isMp4 = !isHls && !isDash,
                    label = when {
                        isHls -> "${guessedHeight}p HLS"
                        isDash -> "${guessedHeight}p DASH"
                        else -> "${guessedHeight}p MP4"
                    },
                    formatId = "ghost_$idx",
                    refererUrl = item.referer,
                    headers = itemHeaders
                )
            }
            return@coroutineScope attachTrace(
                InspectOutcome.YtDlpMedia(
                    MediaInfo(
                        url = resolvedUrl,
                        title = ghostResult.pageTitle.ifBlank { detectPlatform(resolvedUrl) },
                        uploader = detectPlatform(resolvedUrl),
                        platform = detectPlatform(resolvedUrl),
                        thumbnailUrl = "",
                        durationSec = 0,
                        qualities = options,
                        audioBytes = 0L,
                        subtitles = emptyList(),
                        isPlaylist = false,
                        playlistEntries = emptyList(),
                        bestClient = null,
                        bestUsedCookies = !effectiveSkipCookies,
                        directMediaUrl = primary.url,
                        refererUrl = primary.referer,
                        streamHeaders = primaryHeaders
                    )
                )
            )
        }
        record("F:GhostSniffer", "FAIL", ghostResult?.traceNote ?: "No media intercepted", tF)
        persistFailure()

        // Stage G: All automatic stages exhausted -> Genuine auth vs WebView Sniffer recommendation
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

    private fun fetchQuickEarlyMeta(url: String, ua: String): EarlyInspectMeta? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Accept", "text/html")
                .header("Range", "bytes=0-32767")
                .get()
                .build()
            DirectDownloader.fastProbeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) return@runCatching null
                val ct = resp.header("Content-Type").orEmpty()
                if (!ct.contains("html", ignoreCase = true) && !ct.contains("text/", ignoreCase = true)) {
                    return@runCatching null
                }
                val headBytes = resp.body?.byteStream()?.use { stream ->
                    val buf = ByteArray(32 * 1024)
                    var total = 0
                    while (total < buf.size) {
                        val r = stream.read(buf, total, buf.size - total)
                        if (r <= 0) break
                        total += r
                    }
                    String(buf, 0, total, Charsets.UTF_8)
                }.orEmpty()
                if (headBytes.isBlank()) return@runCatching null

                val ogTitle = Regex("""<meta[^>]+(?:property|name)=["'](?:og:title|twitter:title)["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(headBytes)?.groupValues?.getOrNull(1)?.trim()
                    ?: Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                        .find(headBytes)?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
                val ogImage = Regex("""<meta[^>]+(?:property|name)=["'](?:og:image|twitter:image)["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(headBytes)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")?.trim().orEmpty()

                if (ogTitle.isNullOrBlank()) return@runCatching null
                EarlyInspectMeta(
                    title = ogTitle.take(120),
                    thumbnailUrl = ogImage,
                    platform = detectPlatform(url)
                )
            }
        }.getOrNull()
    }

    private fun buildCacheKey(url: String, customHeaders: Map<String, String>, skipCookies: Boolean): String {
        val hdrKey = if (customHeaders.isEmpty()) "" else customHeaders.entries.sortedBy { it.key }.joinToString(",") { "${it.key}=${it.value}" }
        return "$url|$skipCookies|${hdrKey.hashCode()}"
    }

    private fun extractHost(url: String): String {
        val afterScheme = url.substringAfter("://", url)
        val authority = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        val hostPort = authority.substringAfter('@')
        return hostPort.substringBefore(':').lowercase(Locale.US).removePrefix("www.").removePrefix("m.")
    }
}
