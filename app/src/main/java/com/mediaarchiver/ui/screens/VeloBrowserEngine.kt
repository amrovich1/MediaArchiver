package com.mediaarchiver.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.MimeTypeMap
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.SniffedMediaItem
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicInteger

internal data class RawSniffCandidate(
    val url: String,
    val titleHint: String = "",
    val mimeHint: String = "",
    val pageUrl: String = "",
    val fromJs: Boolean = false
)

internal enum class SniffMediaKind {
    HLS_MANIFEST,
    DASH_MANIFEST,
    VIDEO,
    AUDIO,
    ARCHIVE_OR_DOC
}

internal data class CapturedBrowserMedia(
    val item: SniffedMediaItem,
    val kind: SniffMediaKind,
    val normalizedKey: String,
    val probedSizeBytes: Long? = null,
    val isProbingSize: Boolean = false,
    /** Download through the page extractor instead of the raw URL. */
    val viaPage: Boolean = false,
    /** The site already named this file; do not rename it to the page title. */
    val keepName: Boolean = false
)

internal enum class UrlRouteDecision {
    LOAD_IN_WEBVIEW,
    SEND_MAGNET_TO_VELO,
    IGNORE_SAFELY
}

internal object VeloBrowserEngine {

    private const val MAX_JS_PAYLOAD_CHARS = 8192
    private const val MAX_PENDING_QUEUE_SIZE = 600
    const val MAX_DIAGNOSTIC_URLS = 20

    private val CAPTURE_EXTENSIONS = setOf(
        "mp4", "webm", "m4v", "mkv", "mov", "avi",
        "mp3", "m4a", "aac", "opus", "flac", "ogg", "wav",
        "m3u8", "mpd",
        "zip", "rar", "7z", "pdf", "apk", "torrent"
    )

    private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "m4v", "mkv", "mov", "avi")
    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "opus", "flac", "ogg", "wav")
    private val ARCHIVE_DOC_EXTENSIONS = setOf("zip", "rar", "7z", "pdf", "apk", "torrent")

    private val NOISE_EXTENSIONS = setOf(
        "js", "mjs", "css", "woff", "woff2", "ttf", "otf", "eot",
        "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "avif",
        "html", "htm", "xhtml", "php", "asp", "aspx", "jsp", "vtt", "srt", "map"
    )

    private val SEGMENT_EXTENSIONS = setOf("ts", "m4s", "cmf", "cmfa", "cmfv", "key")

    private val SEGMENT_PATH_HINTS = listOf(
        "/seg-", "/seg_", "segment-", "segment_", "/chunk-", "/chunk_",
        "/frag-", "/frag_", "init.mp4", "init.m4s", "_init.mp4", "-init.mp4"
    )

    private val STREAM_ENDPOINT_HINTS = listOf(
        "videoplayback", "mime=video", "mime=audio",
        "/manifest", "master.m3u8", "playlist.m3u8", "index.m3u8"
    )

    fun buildCleanMobileUserAgent(context: Context): String {
        val raw = runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull().orEmpty()
        if (raw.isBlank()) {
            return "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        }
        return raw
            .replace("; wv", "", ignoreCase = true)
            .replace(";wv", "", ignoreCase = true)
            .replace("Version/4.0 ", "", ignoreCase = true)
            .replace(Regex("\\s{2,}"), " ")
            .trim()
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun configureWebViewSettings(
        webView: WebView,
        desktopMode: Boolean,
        cleanMobileUa: String,
        isPopup: Boolean = false
    ) {
        val activeUa = if (desktopMode) DirectDownloader.DESKTOP_UA else cleanMobileUa
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(true)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            useWideViewPort = true
            loadWithOverviewMode = true
            builtInZoomControls = !isPopup
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            userAgentString = activeUa
        }
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
                WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, true)
            }
            if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                WebSettingsCompat.setRequestedWithHeaderOriginAllowList(webView.settings, emptySet())
            }
        }
        runCatching {
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webView, true)
            }
        }
    }

    fun routeUrl(url: String?): UrlRouteDecision {
        val trimmed = url?.trim().orEmpty()
        if (trimmed.isBlank()) return UrlRouteDecision.IGNORE_SAFELY
        val lower = trimmed.lowercase(Locale.US)
        return when {
            lower.startsWith("http://") || lower.startsWith("https://") -> UrlRouteDecision.LOAD_IN_WEBVIEW
            lower == "about:blank" -> UrlRouteDecision.LOAD_IN_WEBVIEW
            lower.startsWith("magnet:") -> UrlRouteDecision.SEND_MAGNET_TO_VELO
            else -> UrlRouteDecision.IGNORE_SAFELY
        }
    }

    fun isBlobOrDataUrl(url: String?): Boolean {
        val lower = url?.trim()?.lowercase(Locale.US).orEmpty()
        return lower.startsWith("blob:") || lower.startsWith("data:")
    }

    fun isSegmentOrInitChunk(url: String): Boolean {
        val clean = url.substringBefore('#')
        val withoutQuery = clean.substringBefore('?').lowercase(Locale.US)
        val ext = extractExtension(withoutQuery)
        if (ext in SEGMENT_EXTENSIONS) return true
        val lowerFull = clean.lowercase(Locale.US)
        if (SEGMENT_PATH_HINTS.any { lowerFull.contains(it) }) return true
        if (lowerFull.contains("&sq=") || lowerFull.contains("?sq=")) return true
        if (ext == "mp4" && (lowerFull.contains("/range/") || lowerFull.contains("bytestart="))) return true
        return false
    }

    fun classifySniffUrl(url: String, mimeHint: String = ""): SniffMediaKind? {
        val trimmed = url.trim()
        if (trimmed.isBlank() || isBlobOrDataUrl(trimmed)) return null
        val lowerFull = trimmed.lowercase(Locale.US)
        if (!lowerFull.startsWith("http://") && !lowerFull.startsWith("https://")) return null

        val pathOnly = lowerFull.substringBefore('#').substringBefore('?')
        val ext = extractExtension(pathOnly)
        if (ext in NOISE_EXTENSIONS) return null
        if (isSegmentOrInitChunk(trimmed)) return null

        val lowerMime = mimeHint.lowercase(Locale.US)
        if (ext == "m3u8" || lowerMime.contains("mpegurl") ||
            lowerFull.contains("master.m3u8") || lowerFull.contains("playlist.m3u8") || lowerFull.contains("index.m3u8")
        ) {
            return SniffMediaKind.HLS_MANIFEST
        }
        if (ext == "mpd" || lowerMime.contains("dash+xml")) {
            return SniffMediaKind.DASH_MANIFEST
        }
        if (ext in VIDEO_EXTENSIONS || lowerMime.startsWith("video/") || lowerFull.contains("mime=video")) {
            return SniffMediaKind.VIDEO
        }
        if (ext in AUDIO_EXTENSIONS || lowerMime.startsWith("audio/") || lowerFull.contains("mime=audio")) {
            return SniffMediaKind.AUDIO
        }
        if (ext in ARCHIVE_DOC_EXTENSIONS) {
            return SniffMediaKind.ARCHIVE_OR_DOC
        }
        if (STREAM_ENDPOINT_HINTS.any { lowerFull.contains(it) }) {
            return if (lowerFull.contains("/manifest")) SniffMediaKind.HLS_MANIFEST else SniffMediaKind.VIDEO
        }
        return null
    }

    fun normalizeDedupeKey(url: String): String {
        val parsed = runCatching { Uri.parse(url.trim()) }.getOrNull() ?: return url.trim()
        val host = parsed.host?.lowercase(Locale.US).orEmpty()
        val path = parsed.path.orEmpty()
        val itag = parsed.getQueryParameter("itag")
        return if (!itag.isNullOrBlank() && host.contains("googlevideo.com")) {
            "$host$path?itag=$itag"
        } else {
            val cleanQuery = parsed.encodedQuery
                ?.split('&')
                ?.filterNot { param ->
                    val key = param.substringBefore('=').lowercase(Locale.US)
                    key == "_" || key == "cb" || key == "cachebust" || key == "t" || key == "rnd"
                }
                ?.joinToString("&")
                .orEmpty()
            if (cleanQuery.isBlank()) "$host$path" else "$host$path?$cleanQuery"
        }
    }

    fun deriveDisplayName(url: String, kind: SniffMediaKind, titleHint: String): String {
        val cleanTitle = titleHint.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .take(72)
            .trim()
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val rawSeg = parsed?.lastPathSegment.orEmpty().substringBefore('?')
        val extFromUrl = extractExtension(url.substringBefore('#').substringBefore('?'))
        val targetExt = when (kind) {
            SniffMediaKind.HLS_MANIFEST -> "m3u8"
            SniffMediaKind.DASH_MANIFEST -> "mpd"
            SniffMediaKind.VIDEO -> extFromUrl.takeIf { it in VIDEO_EXTENSIONS } ?: "mp4"
            SniffMediaKind.AUDIO -> extFromUrl.takeIf { it in AUDIO_EXTENSIONS } ?: "m4a"
            SniffMediaKind.ARCHIVE_OR_DOC -> extFromUrl.takeIf { it in ARCHIVE_DOC_EXTENSIONS } ?: "bin"
        }
        val base = when {
            rawSeg.contains('.') && !rawSeg.startsWith("videoplayback", ignoreCase = true) ->
                rawSeg.substringBeforeLast('.').take(64).ifBlank { cleanTitle }
            cleanTitle.isNotBlank() -> cleanTitle
            else -> "velo_capture_${System.currentTimeMillis() % 100_000}"
        }
        return "$base.$targetExt"
    }

    fun inferMimeType(url: String, kind: SniffMediaKind, mimeHint: String): String {
        if (mimeHint.isNotBlank()) return mimeHint.substringBefore(';').trim()
        val ext = extractExtension(url.substringBefore('#').substringBefore('?'))
        val system = if (ext.isNotBlank()) MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) else null
        if (!system.isNullOrBlank()) return system
        return when (kind) {
            SniffMediaKind.HLS_MANIFEST -> "application/x-mpegURL"
            SniffMediaKind.DASH_MANIFEST -> "application/dash+xml"
            SniffMediaKind.VIDEO -> "video/mp4"
            SniffMediaKind.AUDIO -> "audio/mp4"
            SniffMediaKind.ARCHIVE_OR_DOC -> "application/octet-stream"
        }
    }

    fun prioritizeCapturedItems(items: List<CapturedBrowserMedia>): List<CapturedBrowserMedia> {
        val hasManifest = items.any {
            it.kind == SniffMediaKind.HLS_MANIFEST || it.kind == SniffMediaKind.DASH_MANIFEST
        }
        val filtered = if (hasManifest) {
            items.filterNot { isSegmentOrInitChunk(it.item.url) }
        } else {
            items
        }
        return filtered.sortedWith(
            compareBy<CapturedBrowserMedia> {
                when (it.kind) {
                    SniffMediaKind.HLS_MANIFEST -> 0
                    SniffMediaKind.DASH_MANIFEST -> 1
                    SniffMediaKind.VIDEO -> 2
                    SniffMediaKind.AUDIO -> 3
                    SniffMediaKind.ARCHIVE_OR_DOC -> 4
                }
            }
        )
    }

    suspend fun probeSniffedSize(
        url: String,
        referer: String,
        userAgent: String,
        cookieHeader: String
    ): Long = withContext(Dispatchers.IO) {
        if (!url.startsWith("http://", ignoreCase = true) &&
            !url.startsWith("https://", ignoreCase = true)
        ) {
            return@withContext -1L
        }
        fun Request.Builder.applyHeaders(): Request.Builder {
            if (userAgent.isNotBlank()) header("User-Agent", userAgent)
            if (referer.isNotBlank()) header("Referer", referer)
            if (cookieHeader.isNotBlank()) header("Cookie", cookieHeader)
            return this
        }

        val headLen = runCatching {
            val req = Request.Builder().url(url).head().applyHeaders().build()
            DirectDownloader.fastProbeClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) -1L
                else resp.header("Content-Length")?.toLongOrNull() ?: -1L
            }
        }.getOrDefault(-1L)
        if (headLen > 0L) return@withContext headLen

        val rangeLen = runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Range", "bytes=0-0")
                .applyHeaders()
                .build()
            DirectDownloader.fastProbeClient.newCall(req).execute().use { resp ->
                val contentRange = resp.header("Content-Range")
                val totalFromRange = contentRange?.substringAfter('/')?.trim()?.toLongOrNull()
                if (totalFromRange != null && totalFromRange > 0L) {
                    totalFromRange
                } else {
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                }
            }
        }.getOrDefault(-1L)
        return@withContext rangeLen
    }

    fun parseBridgePayload(rawPayload: String): Pair<RawSniffCandidate?, Boolean> {
        if (rawPayload.isBlank() || rawPayload.length > MAX_JS_PAYLOAD_CHARS) {
            return null to false
        }
        return runCatching {
            val json = JSONObject(rawPayload)
            val url = json.optString("url").trim()
            if (isBlobOrDataUrl(url)) {
                return@runCatching null to true
            }
            if (!url.startsWith("http://", ignoreCase = true) &&
                !url.startsWith("https://", ignoreCase = true)
            ) {
                return@runCatching null to false
            }
            val title = json.optString("title").trim()
            val mime = json.optString("mime").trim()
            val page = json.optString("page").trim()
            RawSniffCandidate(
                url = url,
                titleHint = title,
                mimeHint = mime,
                pageUrl = page,
                fromJs = true
            ) to false
        }.getOrDefault(null to false)
    }

    fun redactUrlForDiagnostics(url: String): String =
        VeloUrlSecurity.redactSensitiveUrl(url)

    private fun extractExtension(pathWithoutQuery: String): String {
        val lastSeg = pathWithoutQuery.substringAfterLast('/')
        if (!lastSeg.contains('.')) return ""
        return lastSeg.substringAfterLast('.').lowercase(Locale.US)
    }

    const val SNIFFER_HOOK_JS: String = """
        (function() {
            if (window.__veloHooked) return;
            window.__veloHooked = true;
            function emit(url, mime) {
                try {
                    if (!url || typeof url !== 'string') return;
                    var u = url.trim();
                    if (!u) return;
                    if (u.indexOf('http://') !== 0 && u.indexOf('https://') !== 0 && u.indexOf('blob:') !== 0) return;
                    if (u.length > 6000) return;
                    var payload = JSON.stringify({
                        url: u,
                        title: (document.title || '').slice(0, 120),
                        mime: (mime || '').slice(0, 80),
                        page: (location.href || '').slice(0, 400)
                    });
                    if (window.__veloBridge && typeof window.__veloBridge.postMessage === 'function') {
                        window.__veloBridge.postMessage(payload);
                    } else if (window.__veloCompat && typeof window.__veloCompat.report === 'function') {
                        window.__veloCompat.report(payload);
                    }
                } catch (e) {}
            }
            try {
                var origFetch = window.fetch;
                if (typeof origFetch === 'function') {
                    window.fetch = function(input, init) {
                        try {
                            var reqUrl = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                            if (reqUrl) emit(reqUrl, '');
                        } catch (e) {}
                        return origFetch.apply(this, arguments);
                    };
                }
            } catch (e) {}
            try {
                var origOpen = XMLHttpRequest.prototype.open;
                XMLHttpRequest.prototype.open = function(method, url) {
                    try {
                        if (typeof url === 'string') emit(url, '');
                    } catch (e) {}
                    return origOpen.apply(this, arguments);
                };
            } catch (e) {}
            try {
                var desc = Object.getOwnPropertyDescriptor(HTMLMediaElement.prototype, 'src');
                if (desc && typeof desc.set === 'function') {
                    Object.defineProperty(HTMLMediaElement.prototype, 'src', {
                        configurable: true,
                        enumerable: desc.enumerable,
                        get: desc.get,
                        set: function(val) {
                            try {
                                if (typeof val === 'string') emit(val, '');
                            } catch (e) {}
                            return desc.set.call(this, val);
                        }
                    });
                }
            } catch (e) {}
            function scanDom() {
                try {
                    var els = document.querySelectorAll('video, audio, source');
                    for (var i = 0; i < els.length; i++) {
                        var el = els[i];
                        var src = el.currentSrc || el.src || el.getAttribute('src') || '';
                        var type = el.getAttribute('type') || '';
                        if (src) emit(src, type);
                    }
                } catch (e) {}
            }
            try {
                var obs = new MutationObserver(function() { scanDom(); });
                if (document.documentElement) {
                    obs.observe(document.documentElement, {
                        childList: true,
                        subtree: true,
                        attributes: true,
                        attributeFilter: ['src']
                    });
                }
            } catch (e) {}
            scanDom();
            setInterval(scanDom, 1500);
        })();
    """
}

internal class SnifferCandidateBuffer {
    private val queue = ConcurrentLinkedQueue<RawSniffCandidate>()
    private val approxSize = AtomicInteger(0)

    fun offer(candidate: RawSniffCandidate) {
        if (approxSize.get() >= 600) return
        if (queue.offer(candidate)) {
            approxSize.incrementAndGet()
        }
    }

    fun drainAll(): List<RawSniffCandidate> {
        val out = ArrayList<RawSniffCandidate>()
        while (true) {
            val item = queue.poll() ?: break
            approxSize.decrementAndGet()
            out.add(item)
        }
        return out
    }

    fun clear() {
        while (queue.poll() != null) {
            approxSize.decrementAndGet()
        }
        approxSize.set(0)
    }
}

internal class VeloSnifferJsBridge(
    private val onCandidate: (RawSniffCandidate) -> Unit,
    private val onBlobSeen: () -> Unit,
    private val onMark: (BrowserMark) -> Unit = {},
    private val onToggleBars: () -> Unit = {}
) {
    @JavascriptInterface
    fun report(payload: String) {
        if (BrowserMarkers.isToggleBars(payload)) {
            onToggleBars()
            return
        }
        BrowserMarkers.parse(payload)?.let {
            onMark(it)
            return
        }
        val (candidate, isBlob) = VeloBrowserEngine.parseBridgePayload(payload)
        if (isBlob) {
            onBlobSeen()
        } else if (candidate != null) {
            onCandidate(candidate)
        }
    }
}
