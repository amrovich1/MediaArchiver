package com.mediaarchiver.engine

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.mediaarchiver.security.VeloUrlSecurity
import com.mediaarchiver.ui.screens.RawSniffCandidate
import com.mediaarchiver.ui.screens.SniffMediaKind
import com.mediaarchiver.ui.screens.VeloBrowserEngine
import com.mediaarchiver.ui.screens.VeloSnifferJsBridge
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class GhostSniffResult(
    val pageUrl: String,
    val pageTitle: String,
    val items: List<SniffedMediaItem>,
    val traceNote: String
)

/**
 * Automatic headless WebView sniffer with Mobile UA, network request interception,
 * JS video autoplay + DOM/performance resource scanning, 12-second timeout,
 * ad/small-icon filtering, quality ranking, and deterministic teardown.
 */
object HeadlessGhostSniffer {

    private const val TIMEOUT_MS = 12_000L
    private const val POST_FIRST_HIT_SETTLE_MS = 3_200L

    private val AD_HOST_HINTS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com",
        "googletagmanager.com", "google-analytics.com", "amazon-adsystem.com",
        "adnxs.com", "taboola.com", "outbrain.com", "pubmatic.com", "rubiconproject.com",
        "criteo.com", "scorecardresearch.com", "quantserve.com", "hotjar.com",
        "facebook.net", "connect.facebook.net", "ads.", "adservice."
    )

    private val SMALL_ASSET_HINTS = listOf(
        "favicon", "sprite", "pixel.", "/pixel", "1x1", "avatar", "emoji", "sticker"
    )

    private val COLLECT_AND_PLAY_JS = """
        (function() {
            try {
                var mediaEls = document.querySelectorAll('video, audio');
                for (var i = 0; i < mediaEls.length; i++) {
                    var el = mediaEls[i];
                    try {
                        el.muted = true;
                        el.setAttribute('playsinline', '');
                        var p = el.play();
                        if (p && typeof p.catch === 'function') p.catch(function(){});
                    } catch (e) {}
                    var src = el.currentSrc || el.src || el.getAttribute('src') || '';
                    if (src && window.__veloCompat) {
                        window.__veloCompat.report(JSON.stringify({
                            url: src,
                            title: document.title || '',
                            mime: el.getAttribute('type') || '',
                            page: location.href || ''
                        }));
                    }
                }
                var sources = document.querySelectorAll('video source, audio source');
                for (var j = 0; j < sources.length; j++) {
                    var s = sources[j];
                    var sUrl = s.src || s.getAttribute('src') || '';
                    if (sUrl && window.__veloCompat) {
                        window.__veloCompat.report(JSON.stringify({
                            url: sUrl,
                            title: document.title || '',
                            mime: s.getAttribute('type') || '',
                            page: location.href || ''
                        }));
                    }
                }
                if (window.performance && typeof performance.getEntriesByType === 'function') {
                    var entries = performance.getEntriesByType('resource') || [];
                    for (var k = 0; k < entries.length; k++) {
                        var name = entries[k] && entries[k].name ? entries[k].name : '';
                        if (name && window.__veloCompat) {
                            window.__veloCompat.report(JSON.stringify({
                                url: name,
                                title: document.title || '',
                                mime: '',
                                page: location.href || ''
                            }));
                        }
                    }
                }
            } catch (e) {}
        })();
    """.trimIndent()

    internal data class InternalCapture(
        val item: SniffedMediaItem,
        val kind: SniffMediaKind,
        val score: Int
    )

    internal fun isAdOrNoiseUrl(rawUrl: String): Boolean {
        val lower = rawUrl.trim().lowercase(Locale.US)
        if (AD_HOST_HINTS.any { lower.contains(it) }) return true
        if (SMALL_ASSET_HINTS.any { lower.contains(it) }) return true
        if (VeloBrowserEngine.isSegmentOrInitChunk(rawUrl)) return true
        return false
    }

    internal fun scoreMediaCandidate(url: String, kind: SniffMediaKind, mimeHint: String): Int {
        val lower = url.lowercase(Locale.US)
        val resScore = when {
            lower.contains("2160") || lower.contains("4k") -> 2160
            lower.contains("1440") -> 1440
            lower.contains("1080") -> 1080
            lower.contains("720") -> 720
            lower.contains("540") -> 540
            lower.contains("480") -> 480
            lower.contains("360") -> 360
            lower.contains("240") -> 240
            else -> 500
        }
        val kindBonus = when (kind) {
            SniffMediaKind.VIDEO -> if (lower.contains(".mp4") || mimeHint.contains("mp4", true)) 3000 else 2500
            SniffMediaKind.HLS_MANIFEST -> 2200
            SniffMediaKind.DASH_MANIFEST -> 2000
            SniffMediaKind.AUDIO -> 1000
            SniffMediaKind.ARCHIVE_OR_DOC -> 200
        }
        return kindBonus + resScore
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun sniff(
        ctx: Context,
        targetUrl: String,
        timeoutMs: Long = TIMEOUT_MS,
        skipCookies: Boolean = false
    ): GhostSniffResult {
        val appCtx = ctx.applicationContext
        val candidates = ConcurrentHashMap<String, InternalCapture>()
        val firstMediaSignal = CompletableDeferred<Unit>()
        val pageTitleRef = java.util.concurrent.atomic.AtomicReference("")
        val currentPageUrlRef = java.util.concurrent.atomic.AtomicReference(targetUrl)

        val mobileUa = runCatching { VeloBrowserEngine.buildCleanMobileUserAgent(appCtx) }
            .getOrDefault(Downloader.BROWSER_UA_STRING)

        fun acceptCandidate(
            candidateUrl: String,
            mimeHint: String,
            titleHint: String,
            referer: String,
            requestUa: String
        ) {
            val trimmed = candidateUrl.trim()
            if (trimmed.isBlank() || isAdOrNoiseUrl(trimmed)) return
            val kind = VeloBrowserEngine.classifySniffUrl(trimmed, mimeHint) ?: return
            if (kind == SniffMediaKind.ARCHIVE_OR_DOC) return
            val dedupeKey = VeloBrowserEngine.normalizeDedupeKey(trimmed)
            val cookieHeader = if (!skipCookies) {
                runCatching { CookieManager.getInstance().getCookie(trimmed).orEmpty() }.getOrDefault("")
            } else ""
            val resolvedReferer = referer.ifBlank { currentPageUrlRef.get().ifBlank { targetUrl } }
            val resolvedUa = requestUa.ifBlank { mobileUa }
            val title = titleHint.ifBlank { pageTitleRef.get() }
            val item = SniffedMediaItem(
                url = trimmed,
                fileName = VeloBrowserEngine.deriveDisplayName(trimmed, kind, title),
                mimeType = VeloBrowserEngine.inferMimeType(trimmed, kind, mimeHint),
                referer = resolvedReferer,
                userAgent = resolvedUa,
                cookieHeader = cookieHeader,
                sizeBytes = 0L
            )
            val score = scoreMediaCandidate(trimmed, kind, mimeHint)
            val existing = candidates[dedupeKey]
            if (existing == null || score > existing.score) {
                candidates[dedupeKey] = InternalCapture(item = item, kind = kind, score = score)
                firstMediaSignal.complete(Unit)
            }
        }

        var webView: WebView? = null
        try {
            val setupOk = withContext(Dispatchers.Main) {
                runCatching {
                    val wv = WebView(appCtx)
                    webView = wv
                    VeloBrowserEngine.configureWebViewSettings(
                        webView = wv,
                        desktopMode = false,
                        cleanMobileUa = mobileUa,
                        isPopup = true
                    )
                    if (skipCookies) {
                        runCatching { CookieManager.getInstance().setAcceptCookie(false) }
                    } else {
                        val existingCookie = runCatching {
                            DirectDownloader.buildCookieHeader(appCtx, targetUrl, skipCookies = false)
                        }.getOrDefault("")
                        if (existingCookie.isNotBlank()) {
                            val cm = CookieManager.getInstance()
                            existingCookie.split(';').forEach { pair ->
                                val cleanPair = pair.trim()
                                if (cleanPair.contains('=')) {
                                    cm.setCookie(targetUrl, cleanPair)
                                }
                            }
                            cm.flush()
                        }
                    }

                    val bridge = VeloSnifferJsBridge(
                        onCandidate = { raw: RawSniffCandidate ->
                            if (raw.titleHint.isNotBlank() && pageTitleRef.get().isBlank()) {
                                pageTitleRef.set(raw.titleHint)
                            }
                            acceptCandidate(
                                candidateUrl = raw.url,
                                mimeHint = raw.mimeHint,
                                titleHint = raw.titleHint,
                                referer = raw.pageUrl.ifBlank { targetUrl },
                                requestUa = mobileUa
                            )
                        },
                        onBlobSeen = {}
                    )
                    wv.addJavascriptInterface(bridge, "__veloCompat")

                    wv.webViewClient = object : WebViewClient() {
                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.isNotBlank()) {
                                val headers = request?.requestHeaders.orEmpty()
                                val accept = headers.entries.firstOrNull { it.key.equals("Accept", true) }?.value.orEmpty()
                                val referer = headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value.orEmpty()
                                val reqUa = headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value.orEmpty()
                                acceptCandidate(
                                    candidateUrl = reqUrl,
                                    mimeHint = accept,
                                    titleHint = pageTitleRef.get(),
                                    referer = referer,
                                    requestUa = reqUa
                                )
                            }
                            return super.shouldInterceptRequest(view, request)
                        }

                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            super.onPageFinished(view, finishedUrl)
                            if (!finishedUrl.isNullOrBlank()) {
                                currentPageUrlRef.set(finishedUrl)
                            }
                            val title = view?.title?.trim().orEmpty()
                            if (title.isNotBlank() && pageTitleRef.get().isBlank()) {
                                pageTitleRef.set(title)
                            }
                            view?.evaluateJavascript(VeloBrowserEngine.SNIFFER_HOOK_JS, null)
                            view?.evaluateJavascript(COLLECT_AND_PLAY_JS, null)
                        }
                    }

                    wv.loadUrl(targetUrl)
                    true
                }.getOrDefault(false)
            }

            if (!setupOk) {
                return GhostSniffResult(
                    pageUrl = targetUrl,
                    pageTitle = "",
                    items = emptyList(),
                    traceNote = "GhostSniffer unavailable in current environment"
                )
            }

            // Wait up to timeoutMs (12s); once first valid media arrives, give JS/player a brief settle window for higher quality variants
            withTimeoutOrNull(timeoutMs) {
                firstMediaSignal.await()
                delay(POST_FIRST_HIT_SETTLE_MS)
                withContext(Dispatchers.Main) {
                    webView?.evaluateJavascript(COLLECT_AND_PLAY_JS, null)
                }
                delay(600L)
            }
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.apply {
                        stopLoading()
                        loadUrl("about:blank")
                        removeJavascriptInterface("__veloCompat")
                        clearHistory()
                        removeAllViews()
                        destroy()
                    }
                }
                webView = null
            }
        }

        // Probe size on top candidates briefly to discard tiny tracking icons and rank MP4 sizes cleanly
        val sorted = candidates.values
            .sortedByDescending { it.score }
            .take(8)
            .map { cap ->
                val probedSize = runCatching {
                    withTimeoutOrNull(2_000L) {
                        VeloBrowserEngine.probeSniffedSize(
                            url = cap.item.url,
                            referer = cap.item.referer,
                            userAgent = cap.item.userAgent,
                            cookieHeader = cap.item.cookieHeader
                        )
                    } ?: -1L
                }.getOrDefault(-1L)
                cap to probedSize
            }
            .filter { (cap, size) ->
                // Discard tiny non-manifest media files (< 32 KB) that slipped past extension filters (e.g. tiny reaction clips/ads)
                cap.kind == SniffMediaKind.HLS_MANIFEST ||
                    cap.kind == SniffMediaKind.DASH_MANIFEST ||
                    size <= 0L ||
                    size >= 32 * 1024L
            }
            .sortedWith(
                compareByDescending<Pair<InternalCapture, Long>> { it.first.score }
                    .thenByDescending { it.second }
            )
            .map { (cap, size) ->
                if (size > 0L) cap.item.copy(sizeBytes = size) else cap.item
            }

        val safeHost = VeloUrlSecurity.redactSensitiveUrl(targetUrl)
        return GhostSniffResult(
            pageUrl = currentPageUrlRef.get().ifBlank { targetUrl },
            pageTitle = pageTitleRef.get().ifBlank { detectPlatform(targetUrl) },
            items = sorted,
            traceNote = "GhostSniffer(${safeHost}) captured=${sorted.size} mobileUA=true timeout=12s"
        )
    }
}
