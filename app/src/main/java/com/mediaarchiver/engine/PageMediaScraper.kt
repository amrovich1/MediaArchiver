package com.mediaarchiver.engine

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.mediaarchiver.domain.ErrorDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Locale

object PageMediaScraper {

    private const val MAX_HTML_BYTES = 2 * 1024 * 1024
    private const val SMALL_ICON_THRESHOLD_BYTES = 12L * 1024L

    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")
    private val VIDEO_AUDIO_EXTS = setOf(
        "mp4", "mkv", "webm", "mov", "m4v", "m3u8", "mpd",
        "mp3", "m4a", "opus", "flac", "ogg", "wav"
    )
    private val ARCHIVE_DOC_EXTS = setOf(
        "pdf", "zip", "rar", "7z", "tar", "gz", "apk", "exe", "dmg", "iso",
        "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "json"
    )
    private val ALL_DOWNLOAD_EXTS = IMAGE_EXTS + VIDEO_AUDIO_EXTS + ARCHIVE_DOC_EXTS

    suspend fun inspectSmart(ctx: Context, rawUrl: String): InspectOutcome {
        return LinkRouter.inspect(ctx, rawUrl)
    }

    internal fun isDirectDownloadableContent(probe: DirectFileInfo, url: String): Boolean {
        val mime = probe.mimeType.lowercase(Locale.US)
        if (mime.isBlank()) return false
        if (mime.contains("text/html") || mime.contains("application/xhtml")) return false
        if (mime.startsWith("image/") ||
            mime.startsWith("video/") ||
            mime.startsWith("audio/") ||
            mime == "application/pdf" ||
            mime == "application/zip" ||
            mime == "application/x-zip-compressed" ||
            mime == "application/x-rar-compressed" ||
            mime == "application/x-7z-compressed" ||
            mime == "application/vnd.android.package-archive" ||
            mime == "application/x-bittorrent" ||
            mime == "application/octet-stream"
        ) {
            return true
        }
        val pathExt = Uri.parse(probe.finalUrl.ifBlank { url }).lastPathSegment
            ?.substringAfterLast('.', "")
            ?.lowercase(Locale.US)
            .orEmpty()
        return pathExt in ALL_DOWNLOAD_EXTS
    }

    /**
     * Strictly matches genuine platform authentication walls.
     * NEVER triggers on generic "cookies", "401", "403", "private", or
     * Twitter's "No video could be found in this tweet".
     */
    internal fun isStoryOrAuthError(url: String, reason: String): Boolean {
        if (reason.contains("No video could be found in this tweet", ignoreCase = true)) {
            return false
        }
        if (ErrorDiagnostics.isGenuineAuthError(reason)) {
            return true
        }
        val lowerUrl = url.lowercase(Locale.US)
        val isStoryUrl = lowerUrl.contains("/stories/")
        return isStoryUrl && reason.contains("login", ignoreCase = true)
    }

    internal fun buildFriendlyAuthMessage(url: String, reason: String): String {
        val platform = detectPlatform(url)
        val isStory = url.contains("/stories/", ignoreCase = true)
        return buildString {
            if (isStory) {
                append("هذه الحالة/القصة ($platform) تتطلب تسجيل دخول لحسابك.\n")
            } else {
                append("هذا المحتوى ($platform) مقيد بحساب أو يتطلب تسجيل دخول.\n")
            }
            append("يمكنك تسجيل الدخول مرة واحدة من الإعدادات ← الحسابات ثم إعادة المحاولة.")
            if (reason.isNotBlank()) {
                append("\n\nالتفاصيل: ${reason.take(180)}")
            }
        }
    }

    suspend fun scrapeHtmlPage(
        ctx: Context,
        pageUrl: String,
        userAgent: String = DirectDownloader.DESKTOP_UA,
        customHeaders: Map<String, String> = emptyMap(),
        skipCookies: Boolean = false
    ): ScrapedPageResult? = coroutineScope {
        val cookieHeader = DirectDownloader.buildCookieHeader(ctx, pageUrl, skipCookies = skipCookies)
        val effectiveUa = if (!skipCookies) {
            CookieSyncBridge.resolveEffectiveUserAgent(ctx, pageUrl, userAgent.ifBlank { DirectDownloader.DESKTOP_UA })
        } else {
            userAgent.ifBlank { DirectDownloader.DESKTOP_UA }
        }
        val reqBuilder = Request.Builder()
            .url(pageUrl)
            .header("User-Agent", effectiveUa)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
        customHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) reqBuilder.header(k, v)
        }
        if (cookieHeader.isNotBlank()) {
            reqBuilder.header("Cookie", cookieHeader)
        }

        val (finalPageUrl, html) = DirectDownloader.httpClient.newCall(reqBuilder.build()).execute().use { resp ->
            val resolvedFinalUrl = resp.request.url.toString()
            if (!skipCookies) {
                CookieSyncBridge.mergeResponseCookies(ctx, resolvedFinalUrl, resp.headers("Set-Cookie"))
            }
            if (!resp.isSuccessful) return@coroutineScope null
            val contentType = resp.header("Content-Type").orEmpty()
            if (contentType.isNotBlank() &&
                !contentType.contains("html", ignoreCase = true) &&
                !contentType.contains("text/", ignoreCase = true)
            ) {
                return@coroutineScope null
            }
            val bodyStr = resp.body?.byteStream()?.use { stream ->
                val bytes = ByteArray(MAX_HTML_BYTES)
                var total = 0
                while (total < MAX_HTML_BYTES) {
                    val read = stream.read(bytes, total, MAX_HTML_BYTES - total)
                    if (read <= 0) break
                    total += read
                }
                String(bytes, 0, total, Charsets.UTF_8)
            }.orEmpty()
            resolvedFinalUrl to bodyStr
        }

        if (html.isBlank()) return@coroutineScope null

        val pageTitle = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.getOrNull(1)
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.take(100)
            .orEmpty()
            .ifBlank { detectPlatform(finalPageUrl) }

        val candidates = LinkedHashMap<String, Boolean>() // url -> htmlIconHint

        fun addCandidate(rawSrc: String?, iconHint: Boolean) {
            val abs = resolveAbsoluteUrl(finalPageUrl, rawSrc) ?: return
            if (!abs.startsWith("http://", true) && !abs.startsWith("https://", true)) return
            val prevHint = candidates[abs]
            if (prevHint == null) {
                candidates[abs] = iconHint
            } else if (!iconHint) {
                candidates[abs] = false
            }
        }

        // 1) OpenGraph / Twitter image & video meta tags
        val metaRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (match in metaRegex.findAll(html)) {
            val tag = match.value
            val key = attrValue(tag, "property") ?: attrValue(tag, "name") ?: continue
            if (key.equals("og:image", true) ||
                key.equals("og:image:secure_url", true) ||
                key.equals("twitter:image", true) ||
                key.equals("twitter:image:src", true) ||
                key.equals("og:video", true) ||
                key.equals("og:video:url", true) ||
                key.equals("og:video:secure_url", true)
            ) {
                addCandidate(attrValue(tag, "content"), iconHint = false)
            }
        }

        // 2) JSON-LD (<script type="application/ld+json">) media URLs
        val ldJsonRegex = Regex(
            """<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (match in ldJsonRegex.findAll(html)) {
            val rawJson = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (rawJson.isNotBlank()) {
                extractJsonLdUrls(rawJson).forEach { mediaUrl ->
                    addCandidate(mediaUrl, iconHint = false)
                }
            }
        }

        // 3) <img> tags (srcset highest resolution + lazy-load attrs + src)
        val imgRegex = Regex("""<img\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (match in imgRegex.findAll(html)) {
            val tag = match.value
            val widthAttr = attrValue(tag, "width")?.toIntOrNull()
            val heightAttr = attrValue(tag, "height")?.toIntOrNull()
            val classAttr = attrValue(tag, "class").orEmpty().lowercase(Locale.US)
            val altAttr = attrValue(tag, "alt").orEmpty().lowercase(Locale.US)

            val bestFromSrcSet = pickHighestFromSrcSet(
                attrValue(tag, "srcset") ?: attrValue(tag, "data-srcset")
            )
            val chosenSrc = bestFromSrcSet
                ?: attrValue(tag, "data-original")
                ?: attrValue(tag, "data-lazy-src")
                ?: attrValue(tag, "data-src")
                ?: attrValue(tag, "src")
                ?: continue

            val smallByDim = (widthAttr != null && widthAttr in 1..63) || (heightAttr != null && heightAttr in 1..63)
            val smallByText = isLikelySmallIconUrlOrClass(chosenSrc, "$classAttr $altAttr")
            addCandidate(chosenSrc, iconHint = smallByDim || smallByText)
        }

        // 4) <video>, <audio>, <source>
        val mediaTagRegex = Regex("""<(?:video|audio|source)\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (match in mediaTagRegex.findAll(html)) {
            val tag = match.value
            val src = attrValue(tag, "src") ?: attrValue(tag, "data-src") ?: continue
            addCandidate(src, iconHint = false)
        }

        // 5) <a href="..."> pointing directly to downloadable files/images
        val anchorRegex = Regex("""<a\b[^>]*>""", RegexOption.IGNORE_CASE)
        for (match in anchorRegex.findAll(html)) {
            val href = attrValue(match.value, "href") ?: continue
            val cleanPath = href.substringBefore('?').substringBefore('#')
            val ext = cleanPath.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext in ALL_DOWNLOAD_EXTS) {
                addCandidate(href, iconHint = isLikelySmallIconUrlOrClass(href, ""))
            }
        }

        val limitedCandidates = candidates.entries.take(36)
        if (limitedCandidates.isEmpty()) return@coroutineScope null

        val semaphore = Semaphore(6)
        val probedItems = limitedCandidates.map { (candidateUrl, iconHint) ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val probe = DirectDownloader.probeUrlOptional(
                        ctx = ctx,
                        url = candidateUrl,
                        referer = finalPageUrl,
                        skipCookies = skipCookies,
                        fastTimeout = true
                    )
                    val mime = probe?.mimeType.orEmpty().lowercase(Locale.US)
                    if (mime.contains("text/html") || mime.contains("application/xhtml")) {
                        return@withPermit null
                    }
                    val size = probe?.contentLength?.coerceAtLeast(0L) ?: 0L
                    val fileName = probe?.fileName ?: DirectDownloader.resolveFileName("", candidateUrl, mime)
                    val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)

                    val isImg = mime.startsWith("image/") || ext in IMAGE_EXTS
                    val isAV = mime.startsWith("video/") || mime.startsWith("audio/") || ext in VIDEO_AUDIO_EXTS
                    val smallBySize = size in 1L until SMALL_ICON_THRESHOLD_BYTES
                    val isSmallIcon = iconHint || smallBySize || isLikelySmallIconUrlOrClass(candidateUrl, "")

                    val effectiveMime = mime.ifBlank {
                        MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
                    }

                    ScrapedMediaItem(
                        url = probe?.finalUrl ?: candidateUrl,
                        fileName = fileName,
                        mimeType = effectiveMime,
                        sizeBytes = size,
                        isImage = isImg,
                        isVideoOrAudio = isAV,
                        isSmallIcon = isSmallIcon,
                        previewUrl = if (isImg) (probe?.finalUrl ?: candidateUrl) else "",
                        refererUrl = finalPageUrl
                    )
                }
            }
        }.awaitAll().filterNotNull()

        val deduped = probedItems
            .distinctBy { it.url }
            .sortedWith(
                compareBy<ScrapedMediaItem> { it.isSmallIcon }
                    .thenByDescending { it.sizeBytes }
                    .thenByDescending { it.isImage }
            )

        ScrapedPageResult(
            pageUrl = finalPageUrl,
            pageTitle = pageTitle,
            platform = detectPlatform(finalPageUrl),
            items = deduped
        )
    }

    private fun extractJsonLdUrls(rawJson: String): List<String> {
        val urls = LinkedHashSet<String>()
        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    listOf("contentUrl", "embedUrl", "thumbnailUrl", "url", "image", "video").forEach { key ->
                        val v = node.opt(key)
                        when (v) {
                            is String -> if (v.startsWith("http", true)) urls.add(v)
                            is JSONObject -> walk(v)
                            is JSONArray -> walk(v)
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k !in setOf("contentUrl", "embedUrl", "thumbnailUrl", "url", "image", "video")) {
                            val child = node.opt(k)
                            if (child is JSONObject || child is JSONArray) walk(child)
                        }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val item = node.opt(i)
                        if (item is String && item.startsWith("http", true)) urls.add(item)
                        else walk(item)
                    }
                }
            }
        }
        runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) walk(JSONArray(trimmed))
            else if (trimmed.startsWith("{")) walk(JSONObject(trimmed))
        }
        return urls.toList()
    }

    private fun resolveAbsoluteUrl(baseUrl: String, raw: String?): String? {
        val trimmed = raw?.trim()?.replace("&amp;", "&") ?: return null
        if (trimmed.isBlank() ||
            trimmed.startsWith("data:", true) ||
            trimmed.startsWith("javascript:", true) ||
            trimmed.startsWith("blob:", true)
        ) {
            return null
        }
        return runCatching {
            if (trimmed.startsWith("//")) {
                val baseScheme = Uri.parse(baseUrl).scheme ?: "https"
                "$baseScheme:$trimmed"
            } else {
                URL(URL(baseUrl), trimmed).toString()
            }
        }.getOrNull()
    }

    private fun attrValue(tag: String, attrName: String): String? {
        val pattern = Regex(
            """\b$attrName\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))""",
            RegexOption.IGNORE_CASE
        )
        val m = pattern.find(tag) ?: return null
        return m.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim()
    }

    private fun pickHighestFromSrcSet(srcset: String?): String? {
        if (srcset.isNullOrBlank()) return null
        var bestUrl: String? = null
        var bestScore = -1.0
        for (entry in srcset.split(',')) {
            val parts = entry.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (parts.isEmpty()) continue
            val urlPart = parts[0]
            val descriptor = parts.getOrNull(1)?.lowercase(Locale.US).orEmpty()
            val score = when {
                descriptor.endsWith("w") -> descriptor.removeSuffix("w").toDoubleOrNull() ?: 0.0
                descriptor.endsWith("x") -> (descriptor.removeSuffix("x").toDoubleOrNull() ?: 1.0) * 1000.0
                else -> 1.0
            }
            if (score > bestScore) {
                bestScore = score
                bestUrl = urlPart
            }
        }
        return bestUrl
    }

    private fun isLikelySmallIconUrlOrClass(url: String, extraText: String): Boolean {
        val lower = "${url.lowercase(Locale.US)} ${extraText.lowercase(Locale.US)}"
        if (lower.endsWith(".ico") || lower.contains(".ico?")) return true
        val markers = listOf(
            "favicon", "apple-touch-icon", "/icon", "icon-", "_icon",
            "sprite", "emoji", "badge", "16x16", "24x24", "32x32", "48x48",
            "logo-small", "avatar_small", "spinner", "loader"
        )
        return markers.any { lower.contains(it) }
    }
}
