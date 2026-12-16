package com.mediaarchiver.engine

import android.content.Context
import android.net.Uri
import com.mediaarchiver.security.VeloUrlSecurity
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URL
import java.util.Locale

data class ResolverContext(
    val appContext: Context,
    val httpClient: OkHttpClient,
    val userAgent: String,
    val customHeaders: Map<String, String> = emptyMap(),
    val skipCookies: Boolean = false,
    val trace: (String) -> Unit = {}
)

interface LinkResolver {
    val name: String
    fun canHandle(url: String): Boolean
    suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome?
}

object SiteResolverRegistry {

    val resolvers: List<LinkResolver> = listOf(
        TwimgDirectResolver(),
        TwitterLinkResolver(),
        PinterestResolver(),
        GoogleDriveResolver(),
        DropboxResolver(),
        ImgurResolver(),
        RedditResolver(),
        MediaFireResolver(),
        GitHubResolver()
    )

    internal fun buildBrowserRequest(
        url: String,
        ctx: ResolverContext,
        accept: String = "*/*"
    ): Request {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", ctx.userAgent.ifBlank { DirectDownloader.DESKTOP_UA })
            .header("Accept", accept)
            .header("Accept-Language", "en-US,en;q=0.9,ar;q=0.8")
        ctx.customHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                builder.header(k, v)
            }
        }
        // 1DM-style: reuse the in-app login session. Pinterest hides video_list
        // and 403s its PinResource API for unauthenticated fetches, so resolver
        // page/API requests must carry the stored account cookies.
        if (!ctx.skipCookies && ctx.customHeaders.keys.none { it.equals("Cookie", true) }) {
            val cookieHeader = runCatching {
                DirectDownloader.buildCookieHeader(ctx.appContext, url, skipCookies = false)
            }.getOrDefault("")
            if (cookieHeader.isNotBlank()) builder.header("Cookie", cookieHeader)
        }
        return builder.build()
    }

    internal fun fetchText(url: String, ctx: ResolverContext, accept: String = "text/html,*/*"): Pair<String, String>? {
        return runCatching {
            ctx.httpClient.newCall(buildBrowserRequest(url, ctx, accept)).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val finalUrl = resp.request.url.toString()
                val body = resp.body?.string().orEmpty()
                finalUrl to body
            }
        }.getOrNull()
    }
}

class TwimgDirectResolver : LinkResolver {
    override val name: String = "TwimgDirect"

    override fun canHandle(url: String): Boolean = TwitterResolver.isDirectTwimgUrl(url)

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val normalized = TwitterResolver.normalizeTwimgOriginalUrl(url)
        val probed = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = normalized,
            referer = "https://x.com/",
            skipCookies = true,
            fastTimeout = true
        ) ?: return null
        ctx.trace("Direct twimg -> ${probed.fileName}")
        return InspectOutcome.DirectFile(probed)
    }
}

class TwitterLinkResolver : LinkResolver {
    override val name: String = "Twitter/X"

    override fun canHandle(url: String): Boolean =
        TwitterResolver.isTwitterHost(url) && TwitterResolver.extractTweetId(url) != null

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val resolved = TwitterResolver.resolve(url, ctx.httpClient, ctx.trace) ?: return null
        val tweetTitle = resolved.text.replace(Regex("\\s+"), " ").trim().take(80)
            .ifBlank { "${resolved.author} • ${resolved.tweetId}" }

        // If tweet contains a video, return MediaInfo or direct video file with thumbnail
        val videoUrl = resolved.videoUrl
        if (!videoUrl.isNullOrBlank()) {
            val probed = DirectDownloader.probeUrlOptional(
                ctx = ctx.appContext,
                url = videoUrl,
                referer = "https://x.com/",
                skipCookies = true,
                fastTimeout = true
            )
            if (probed != null && !probed.mimeType.contains("html", ignoreCase = true)) {
                val safeTitle = VeloUrlSecurity.sanitizeFileName(tweetTitle).ifBlank { "tweet_${resolved.tweetId}" }
                val cleanExt = probed.fileName.substringAfterLast('.', "mp4").ifBlank { "mp4" }
                return InspectOutcome.DirectFile(
                    probed.copy(
                        fileName = "$safeTitle.$cleanExt",
                        platform = "X / Twitter",
                        refererUrl = "https://x.com/"
                    )
                )
            }
            return InspectOutcome.YtDlpMedia(
                MediaInfo(
                    url = url,
                    title = tweetTitle,
                    uploader = resolved.author,
                    platform = "X / Twitter",
                    thumbnailUrl = resolved.thumbnailUrl,
                    durationSec = 0,
                    qualities = listOf(QualityOption(720)),
                    audioBytes = 0L,
                    subtitles = emptyList(),
                    isPlaylist = false,
                    playlistEntries = emptyList(),
                    bestClient = null,
                    bestUsedCookies = false,
                    directMediaUrl = videoUrl,
                    mediaId = resolved.tweetId
                )
            )
        }

        // Photo tweet(s)
        if (resolved.photoUrls.size == 1) {
            val photoUrl = resolved.photoUrls.first()
            val probed = DirectDownloader.probeUrlOptional(
                ctx = ctx.appContext,
                url = photoUrl,
                referer = "https://x.com/",
                skipCookies = true,
                fastTimeout = true
            )
            val safeTitle = VeloUrlSecurity.sanitizeFileName(tweetTitle).ifBlank { "tweet_${resolved.tweetId}" }
            val ext = (probed?.fileName ?: photoUrl).substringAfterLast('.', "jpg")
                .substringBefore('?').ifBlank { "jpg" }
            return InspectOutcome.DirectFile(
                DirectFileInfo(
                    url = photoUrl,
                    finalUrl = probed?.finalUrl ?: photoUrl,
                    fileName = "$safeTitle.$ext",
                    mimeType = probed?.mimeType ?: "image/jpeg",
                    contentLength = probed?.contentLength ?: 0L,
                    supportsRange = probed?.supportsRange ?: true,
                    etag = probed?.etag.orEmpty(),
                    lastModified = probed?.lastModified.orEmpty(),
                    platform = "X / Twitter",
                    refererUrl = "https://x.com/"
                )
            )
        }

        if (resolved.photoUrls.size > 1) {
            val items = resolved.photoUrls.mapIndexed { idx, photoUrl ->
                val probed = DirectDownloader.probeUrlOptional(
                    ctx = ctx.appContext,
                    url = photoUrl,
                    referer = "https://x.com/",
                    skipCookies = true,
                    fastTimeout = true
                )
                val safeTitle = VeloUrlSecurity.sanitizeFileName(tweetTitle).ifBlank { "tweet_${resolved.tweetId}" }
                val ext = (probed?.fileName ?: photoUrl).substringAfterLast('.', "jpg")
                    .substringBefore('?').ifBlank { "jpg" }
                ScrapedMediaItem(
                    url = probed?.finalUrl ?: photoUrl,
                    fileName = "${safeTitle}_${idx + 1}.$ext",
                    mimeType = probed?.mimeType ?: "image/jpeg",
                    sizeBytes = probed?.contentLength ?: 0L,
                    isImage = true,
                    isVideoOrAudio = false,
                    isSmallIcon = false,
                    previewUrl = photoUrl,
                    refererUrl = "https://x.com/"
                )
            }
            return InspectOutcome.PageMedia(
                ScrapedPageResult(
                    pageUrl = url,
                    pageTitle = tweetTitle,
                    platform = "X / Twitter",
                    items = items
                )
            )
        }

        return null
    }
}

class GoogleDriveResolver : LinkResolver {
    override val name: String = "GoogleDrive"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("drive.google.com") || host.endsWith("docs.google.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val fileId = extractDriveFileId(url) ?: return null
        val baseDownloadUrl = "https://drive.google.com/uc?export=download&id=$fileId"
        val probe = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = baseDownloadUrl,
            referer = url,
            skipCookies = ctx.skipCookies,
            fastTimeout = true
        )
        if (probe != null && !probe.mimeType.contains("html", ignoreCase = true)) {
            ctx.trace("Drive direct uc?export=download succeeded")
            return InspectOutcome.DirectFile(probe.copy(platform = "Google Drive"))
        }

        // Large file warning page: parse confirm token / action URL
        val (_, html) = SiteResolverRegistry.fetchText(baseDownloadUrl, ctx) ?: return null
        val confirmUrl = parseDriveConfirmUrl(html, fileId) ?: return null
        val confirmedProbe = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = confirmUrl,
            referer = baseDownloadUrl,
            skipCookies = ctx.skipCookies,
            fastTimeout = true
        ) ?: return null
        if (confirmedProbe.mimeType.contains("html", ignoreCase = true)) return null
        ctx.trace("Drive confirm token extracted")
        return InspectOutcome.DirectFile(confirmedProbe.copy(platform = "Google Drive"))
    }

    private fun extractDriveFileId(url: String): String? {
        Regex("""/file/d/([A-Za-z0-9_-]{10,})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        Regex("""[?&]id=([A-Za-z0-9_-]{10,})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        Regex("""/uc\?.*id=([A-Za-z0-9_-]{10,})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    private fun parseDriveConfirmUrl(html: String, fileId: String): String? {
        val confirmVal = Regex("""name=["']confirm["']\s+value=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
            ?: Regex("""confirm=([0-9A-Za-z_-]+)""").find(html)?.groupValues?.getOrNull(1)
        val uuidVal = Regex("""name=["']uuid["']\s+value=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)
        return if (!confirmVal.isNullOrBlank()) {
            buildString {
                append("https://drive.usercontent.google.com/download?id=").append(fileId)
                append("&export=download&confirm=").append(confirmVal)
                if (!uuidVal.isNullOrBlank()) append("&uuid=").append(uuidVal)
            }
        } else {
            null
        }
    }
}

class DropboxResolver : LinkResolver {
    override val name: String = "Dropbox"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("dropbox.com") || host.endsWith("dropboxusercontent.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val directUrl = forceDl1(url)
        val probe = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = directUrl,
            referer = "https://www.dropbox.com/",
            skipCookies = true,
            fastTimeout = true
        ) ?: return null
        if (probe.mimeType.contains("html", ignoreCase = true)) return null
        ctx.trace("Dropbox dl=1 resolved")
        return InspectOutcome.DirectFile(probe.copy(platform = "Dropbox"))
    }

    private fun forceDl1(url: String): String {
        return when {
            Regex("""[?&]dl=\d""").containsMatchIn(url) ->
                url.replace(Regex("""([?&])dl=\d"""), "$1dl=1")
            url.contains('?') -> "$url&dl=1"
            else -> "$url?dl=1"
        }
    }
}

class ImgurResolver : LinkResolver {
    override val name: String = "Imgur"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("imgur.com") || host == "i.imgur.com"
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val directProbe = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = url,
            referer = "https://imgur.com/",
            skipCookies = true,
            fastTimeout = true
        )
        if (directProbe != null && !directProbe.mimeType.contains("html", ignoreCase = true)) {
            return InspectOutcome.DirectFile(directProbe.copy(platform = "Imgur"))
        }

        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val ogVideo = extractMetaContent(html, "og:video")
            ?: extractMetaContent(html, "og:video:secure_url")
        val ogImage = extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image")
        val mediaUrl = (ogVideo ?: ogImage)?.replace("&amp;", "&") ?: return null
        val mediaProbe = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = mediaUrl,
            referer = finalUrl,
            skipCookies = true,
            fastTimeout = true
        ) ?: return null
        if (mediaProbe.mimeType.contains("html", ignoreCase = true)) return null
        ctx.trace("Imgur OG media resolved")
        return InspectOutcome.DirectFile(mediaProbe.copy(platform = "Imgur"))
    }
}

class RedditResolver : LinkResolver {
    override val name: String = "Reddit"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("reddit.com") || host == "redd.it" || host == "v.redd.it"
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        if (url.contains("v.redd.it", ignoreCase = true) || url.contains("i.redd.it", ignoreCase = true)) {
            val directProbe = DirectDownloader.probeUrlOptional(ctx.appContext, url, fastTimeout = true)
            if (directProbe != null && !directProbe.mimeType.contains("html", ignoreCase = true)) {
                return InspectOutcome.DirectFile(directProbe.copy(platform = "Reddit"))
            }
        }

        val base = url.substringBefore('?').trimEnd('/')
        val jsonUrl = if (base.endsWith(".json")) base else "$base.json"
        val (_, jsonRaw) = SiteResolverRegistry.fetchText(jsonUrl, ctx, "application/json") ?: return null

        return runCatching {
            val arr = org.json.JSONArray(jsonRaw)
            val postData = arr.getJSONObject(0)
                .getJSONObject("data")
                .getJSONArray("children")
                .getJSONObject(0)
                .getJSONObject("data")

            val title = postData.optString("title").ifBlank { "Reddit Post" }.take(90)
            val author = postData.optString("author").let { if (it.isNotBlank()) "u/$it" else "Reddit" }
            val thumb = postData.optString("thumbnail").takeIf { it.startsWith("http") }.orEmpty()

            // Video / HLS / DASH: keep on MediaInfo if yt-dlp can merge audio+video, or fallback mp4
            val redditVideo = postData.optJSONObject("secure_media")?.optJSONObject("reddit_video")
                ?: postData.optJSONObject("media")?.optJSONObject("reddit_video")
            if (redditVideo != null) {
                val hlsUrl = redditVideo.optString("hls_url")
                val fallbackMp4 = redditVideo.optString("fallback_url").replace("&amp;", "&")
                val chosenVideo = hlsUrl.ifBlank { fallbackMp4 }
                if (chosenVideo.isNotBlank()) {
                    ctx.trace("Reddit .json video metadata extracted")
                    return InspectOutcome.YtDlpMedia(
                        MediaInfo(
                            url = url,
                            title = title,
                            uploader = author,
                            platform = "Reddit",
                            thumbnailUrl = thumb,
                            durationSec = redditVideo.optInt("duration", 0),
                            qualities = listOf(QualityOption(720), QualityOption(480)),
                            audioBytes = 0L,
                            subtitles = emptyList(),
                            isPlaylist = false,
                            playlistEntries = emptyList(),
                            bestClient = null,
                            bestUsedCookies = false,
                            directMediaUrl = fallbackMp4.ifBlank { chosenVideo }
                        )
                    )
                }
            }

            // Gallery images
            val mediaMeta = postData.optJSONObject("media_metadata")
            if (mediaMeta != null && mediaMeta.length() > 0) {
                val items = ArrayList<ScrapedMediaItem>()
                val keys = mediaMeta.keys()
                var idx = 1
                while (keys.hasNext()) {
                    val key = keys.next()
                    val entry = mediaMeta.optJSONObject(key) ?: continue
                    val u = entry.optJSONObject("s")?.optString("u")?.replace("&amp;", "&")
                        ?: continue
                    val ext = u.substringBefore('?').substringAfterLast('.', "jpg").ifBlank { "jpg" }
                    items.add(
                        ScrapedMediaItem(
                            url = u,
                            fileName = "${VeloUrlSecurity.sanitizeFileName(title)}_$idx.$ext",
                            mimeType = "image/$ext",
                            sizeBytes = 0L,
                            isImage = true,
                            isVideoOrAudio = false,
                            isSmallIcon = false,
                            previewUrl = u,
                            refererUrl = url
                        )
                    )
                    idx++
                }
                if (items.isNotEmpty()) {
                    ctx.trace("Reddit gallery (${items.size} items)")
                    return InspectOutcome.PageMedia(
                        ScrapedPageResult(pageUrl = url, pageTitle = title, platform = "Reddit", items = items)
                    )
                }
            }

            val destUrl = postData.optString("url_overridden_by_dest").ifBlank { postData.optString("url") }
                .replace("&amp;", "&")
            if (destUrl.isNotBlank() && !destUrl.contains("reddit.com")) {
                val probed = DirectDownloader.probeUrlOptional(ctx.appContext, destUrl, referer = url, fastTimeout = true)
                if (probed != null && !probed.mimeType.contains("html", ignoreCase = true)) {
                    ctx.trace("Reddit linked direct file resolved")
                    return InspectOutcome.DirectFile(probed.copy(platform = "Reddit"))
                }
            }
            null
        }.getOrNull()
    }
}

class MediaFireResolver : LinkResolver {
    override val name: String = "MediaFire"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("mediafire.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val directHref = Regex(
            """href=["'](https?://download\d*\.mediafire\.com/[^"']+)["']""",
            RegexOption.IGNORE_CASE
        ).find(html)?.groupValues?.getOrNull(1)
            ?: Regex(
                """aria-label=["']Download file["'][^>]*href=["']([^"']+)["']""",
                RegexOption.IGNORE_CASE
            ).find(html)?.groupValues?.getOrNull(1)
            ?: return null

        val probed = DirectDownloader.probeUrlOptional(
            ctx = ctx.appContext,
            url = directHref,
            referer = finalUrl,
            skipCookies = true,
            fastTimeout = true
        ) ?: return null
        if (probed.mimeType.contains("html", ignoreCase = true)) return null
        ctx.trace("MediaFire direct link extracted")
        return InspectOutcome.DirectFile(probed.copy(platform = "MediaFire"))
    }
}

class GitHubResolver : LinkResolver {
    override val name: String = "GitHub"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("github.com") || host.endsWith("githubusercontent.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        // Convert /blob/ -> raw.githubusercontent.com
        val blobConverted = if (url.contains("github.com/", ignoreCase = true) && url.contains("/blob/")) {
            url.replace("https://github.com/", "https://raw.githubusercontent.com/")
                .replace("/blob/", "/")
        } else {
            url
        }

        if (blobConverted != url ||
            url.contains("raw.githubusercontent.com", ignoreCase = true) ||
            url.contains("/releases/download/", ignoreCase = true) ||
            url.endsWith(".zip", ignoreCase = true) ||
            url.endsWith(".apk", ignoreCase = true)
        ) {
            val probed = DirectDownloader.probeUrlOptional(
                ctx = ctx.appContext,
                url = blobConverted,
                referer = url,
                skipCookies = true,
                fastTimeout = true
            )
            if (probed != null && !probed.mimeType.contains("html", ignoreCase = true)) {
                ctx.trace("GitHub direct asset resolved")
                return InspectOutcome.DirectFile(probed.copy(platform = "GitHub"))
            }
        }

        // Release page -> list release downloadable assets
        if (url.contains("/releases", ignoreCase = true)) {
            val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
            val assets = Regex("""href=["']([^"']*/releases/download/[^"']+)["']""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .mapNotNull { m ->
                    val raw = m.groupValues[1].replace("&amp;", "&")
                    runCatching { URL(URL(finalUrl), raw).toString() }.getOrNull()
                }
                .distinct()
                .take(25)
                .toList()

            if (assets.size == 1) {
                val probed = DirectDownloader.probeUrlOptional(ctx.appContext, assets.first(), referer = finalUrl, fastTimeout = true)
                if (probed != null && !probed.mimeType.contains("html", ignoreCase = true)) {
                    return InspectOutcome.DirectFile(probed.copy(platform = "GitHub"))
                }
            } else if (assets.isNotEmpty()) {
                val items = assets.map { assetUrl ->
                    val name = DirectDownloader.resolveFileName("", assetUrl, "")
                    ScrapedMediaItem(
                        url = assetUrl,
                        fileName = name,
                        mimeType = "application/octet-stream",
                        sizeBytes = 0L,
                        isImage = false,
                        isVideoOrAudio = false,
                        isSmallIcon = false,
                        refererUrl = finalUrl
                    )
                }
                ctx.trace("GitHub release assets (${items.size})")
                return InspectOutcome.PageMedia(
                    ScrapedPageResult(pageUrl = finalUrl, pageTitle = "GitHub Release Assets", platform = "GitHub", items = items)
                )
            }
        }
        return null
    }
}

private fun extractMetaContent(html: String, key: String): String? {
    val metaRegex = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
    for (match in metaRegex.findAll(html)) {
        val tag = match.value
        val hasProp = Regex("""\b(?:property|name)\s*=\s*["']${Regex.escape(key)}["']""", RegexOption.IGNORE_CASE)
            .containsMatchIn(tag)
        if (!hasProp) continue
        val content = Regex("""\bcontent\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
            .find(tag)
        val value = content?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
        if (!value.isNullOrBlank()) return value.trim()
    }
    return null
}

data class PinterestExtractedPin(
    val pinId: String,
    val title: String,
    val author: String,
    val videoUrl: String? = null,
    val isHls: Boolean = false,
    val thumbnailUrl: String = "",
    val imageUrls: List<String> = emptyList()
)

object PinterestParser {

    fun isPinterestHost(rawUrl: String): Boolean {
        val afterScheme = rawUrl.trim().substringAfter("://", rawUrl.trim())
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
            .lowercase(Locale.US)
            .removePrefix("www.")
        return host == "pin.it" ||
            host == "pinterest.com" ||
            host.endsWith(".pinterest.com") ||
            host.startsWith("pinterest.") ||
            host.endsWith("pinimg.com")
    }

    fun isDirectPinimgMedia(rawUrl: String): Boolean {
        val afterScheme = rawUrl.trim().substringAfter("://", rawUrl.trim())
        val host = afterScheme.substringBefore('/').substringBefore('?').lowercase(Locale.US)
        return host.endsWith("pinimg.com")
    }

    fun extractPinId(url: String): String? {
        Regex("""/pin/(?:[^/?#]*--)?(\d{6,})""").find(url)?.groupValues?.getOrNull(1)?.let { return it }
        Regex("""[?&](?:pin_?id|id)=(\d{6,})""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.getOrNull(1)?.let { return it }
        return null
    }

    fun parsePinterestHtml(html: String, pageUrl: String): PinterestExtractedPin? {
        val pinId = extractPinId(pageUrl).orEmpty()
        var bestTitle = ""
        var bestAuthor = ""
        val videoCandidates = ArrayList<Triple<String, Int, Boolean>>() // url, width, isMp4
        val imageCandidates = LinkedHashSet<String>()
        var thumbUrl = ""

        fun collectFromJsonNode(node: Any?, depth: Int = 0) {
            if (node == null || depth > 14) return
            when (node) {
                is JSONObject -> {
                    val nodeId = node.optString("id", "")
                    val matchesTarget = pinId.isBlank() || nodeId == pinId || !node.has("id")
                    if (matchesTarget) {
                        val t = node.optString("title").ifBlank { node.optString("grid_title") }
                            .ifBlank { node.optString("description") }.trim()
                        if (t.isNotBlank() && bestTitle.isBlank()) {
                            bestTitle = t.replace(Regex("\\s+"), " ").take(90)
                        }
                        val pinner = node.optJSONObject("pinner") ?: node.optJSONObject("creator")
                        val uName = pinner?.optString("username")?.ifBlank { pinner.optString("full_name") }.orEmpty()
                        if (uName.isNotBlank() && bestAuthor.isBlank()) {
                            bestAuthor = uName
                        }
                    }

                    // video_list
                    val videoList = node.optJSONObject("video_list")
                        ?: node.optJSONObject("videos")?.optJSONObject("video_list")
                    if (videoList != null) {
                        val keys = videoList.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val item = videoList.optJSONObject(k) ?: continue
                            val vUrl = item.optString("url").replace("\\u002F", "/").trim()
                            if (vUrl.startsWith("http")) {
                                val w = item.optInt("width", 0)
                                val isMp4 = vUrl.substringBefore('?').endsWith(".mp4", ignoreCase = true) ||
                                    k.contains("720P", ignoreCase = true) ||
                                    k.contains("EXP", ignoreCase = true)
                                val isHls = vUrl.contains(".m3u8", ignoreCase = true) || k.contains("HLS", ignoreCase = true)
                                videoCandidates.add(Triple(vUrl, w, isMp4 && !isHls))
                                val tUrl = item.optString("thumbnail").trim()
                                if (tUrl.startsWith("http") && thumbUrl.isBlank()) thumbUrl = tUrl
                            }
                        }
                    }

                    // images.orig
                    val images = node.optJSONObject("images")
                    if (images != null) {
                        val orig = images.optJSONObject("orig")
                            ?: images.optJSONObject("originals")
                            ?: images.optJSONObject("736x")
                            ?: images.optJSONObject("564x")
                        val iUrl = orig?.optString("url").orEmpty().replace("\\u002F", "/").trim()
                        if (iUrl.startsWith("http") && !iUrl.contains("/avatars/")) {
                            imageCandidates.add(iUrl)
                            if (thumbUrl.isBlank()) thumbUrl = iUrl
                        }
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == "related_pins" || k == "closeup_user_note" || k == "comments") continue
                        collectFromJsonNode(node.opt(k), depth + 1)
                    }
                }
                is org.json.JSONArray -> {
                    val limit = minOf(node.length(), 40)
                    for (i in 0 until limit) {
                        collectFromJsonNode(node.opt(i), depth + 1)
                    }
                }
            }
        }

        // 1) Parse __PWS_DATA__ and script[type="application/json"] blocks
        val scriptRegex = Regex(
            """<script[^>]*(?:id=["']__PWS_DATA__["']|type=["']application/json["']|data-relay-response=["']true["'])[^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (match in scriptRegex.findAll(html)) {
            val rawJson = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (!rawJson.startsWith("{") && !rawJson.startsWith("[")) continue
            runCatching {
                if (rawJson.startsWith("{")) collectFromJsonNode(JSONObject(rawJson))
                else collectFromJsonNode(org.json.JSONArray(rawJson))
            }
        }

        // 2) Fallback regex scan for raw pinimg MP4 / HLS / originals inside inline scripts
        if (videoCandidates.isEmpty()) {
            Regex("""https?://v\d*\.pinimg\.com/videos/[^"'\s\\<>]+?\.(?:mp4|m3u8)[^"'\s\\<>]*""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .forEach { m ->
                    val raw = m.value.replace("\\u002F", "/")
                    val isMp4 = raw.substringBefore('?').endsWith(".mp4", ignoreCase = true)
                    videoCandidates.add(Triple(raw, if (raw.contains("720p", true)) 720 else 480, isMp4))
                }
        }
        if (imageCandidates.isEmpty()) {
            Regex("""https?://i\.pinimg\.com/(?:originals|736x)/[^"'\s\\<>]+\.(?:jpg|jpeg|png|webp|gif)""", RegexOption.IGNORE_CASE)
                .findAll(html)
                .take(8)
                .forEach { m ->
                    imageCandidates.add(m.value.replace("\\u002F", "/"))
                }
        }

        // 3) OpenGraph fallback
        val ogVideo = extractMetaContent(html, "og:video:secure_url")
            ?: extractMetaContent(html, "og:video")
            ?: extractMetaContent(html, "og:video:url")
        if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http")) {
            val clean = ogVideo.replace("&amp;", "&")
            val isMp4 = clean.substringBefore('?').endsWith(".mp4", ignoreCase = true)
            videoCandidates.add(Triple(clean, 720, isMp4))
        }
        val ogTitle = extractMetaContent(html, "og:title") ?: extractMetaContent(html, "twitter:title")
        if (bestTitle.isBlank() && !ogTitle.isNullOrBlank()) {
            bestTitle = ogTitle.replace(Regex("\\s+"), " ").trim().take(90)
        }
        val ogImage = extractMetaContent(html, "og:image:secure_url")
            ?: extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image")
        if (!ogImage.isNullOrBlank() && ogImage.startsWith("http") && !ogImage.contains("pinterest_logo", true)) {
            val cleanImg = ogImage.replace("&amp;", "&")
            if (thumbUrl.isBlank()) thumbUrl = cleanImg
            if (imageCandidates.isEmpty()) imageCandidates.add(cleanImg)
        }

        val chosenVideo = videoCandidates.sortedWith(
            compareByDescending<Triple<String, Int, Boolean>> { it.third } // prefer MP4 over HLS
                .thenByDescending { it.second }
        ).firstOrNull()

        if (chosenVideo == null && imageCandidates.isEmpty()) return null
        val fallbackTitle = bestTitle.ifBlank {
            if (pinId.isNotBlank()) "Pinterest Pin $pinId" else "Pinterest Pin"
        }
        return PinterestExtractedPin(
            pinId = pinId.ifBlank { "pin" },
            title = fallbackTitle,
            author = bestAuthor.ifBlank { "Pinterest" },
            videoUrl = chosenVideo?.first,
            isHls = chosenVideo != null && !chosenVideo.third && chosenVideo.first.contains(".m3u8", ignoreCase = true),
            thumbnailUrl = thumbUrl.ifBlank { imageCandidates.firstOrNull().orEmpty() },
            imageUrls = imageCandidates.toList()
        )
    }
}

class PinterestResolver : LinkResolver {
    override val name: String = "Pinterest"

    override fun canHandle(url: String): Boolean = PinterestParser.isPinterestHost(url)

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        if (PinterestParser.isDirectPinimgMedia(url)) {
            val direct = DirectDownloader.probeUrlOptional(
                ctx = ctx.appContext,
                url = url,
                referer = "https://www.pinterest.com/",
                skipCookies = true,
                fastTimeout = true
            )
            if (direct != null && !direct.mimeType.contains("html", ignoreCase = true)) {
                ctx.trace("Pinterest direct pinimg media")
                return InspectOutcome.DirectFile(direct.copy(platform = "Pinterest"))
            }
        }

        val fetched = fetchPinterestPage(url, ctx)
        val finalUrl = fetched?.first ?: url
        var parsed = fetched?.second?.let { PinterestParser.parsePinterestHtml(it, finalUrl) }

        if (parsed == null || parsed.videoUrl.isNullOrBlank()) {
            val pinId = PinterestParser.extractPinId(finalUrl)
            if (!pinId.isNullOrBlank()) {
                val resourceUrl = "https://www.pinterest.com/resource/PinResource/get/" +
                    "?source_url=%2Fpin%2F$pinId%2F" +
                    "&data=%7B%22options%22%3A%7B%22id%22%3A%22$pinId%22%2C%22field_set_key%22%3A%22detailed%22%7D%7D"
                val apiCtx = ctx.copy(
                    customHeaders = ctx.customHeaders + mapOf(
                        "X-Pinterest-PWS-Handler" to "www/pin/[id].js",
                        "X-Requested-With" to "XMLHttpRequest",
                        "Referer" to "https://www.pinterest.com/pin/$pinId/"
                    )
                )
                val (_, apiJson) = SiteResolverRegistry.fetchText(resourceUrl, apiCtx, "application/json")
                    ?: (resourceUrl to "")
                if (apiJson.isNotBlank()) {
                    val apiParsed = PinterestParser.parsePinterestHtml("<script type=\"application/json\">$apiJson</script>", finalUrl)
                    if (apiParsed != null && (parsed == null || !apiParsed.videoUrl.isNullOrBlank())) {
                        parsed = apiParsed
                    }
                }
            }
        }

        val pin = parsed ?: return null
        val safeTitle = VeloUrlSecurity.sanitizeFileName(pin.title).ifBlank { "pinterest_${pin.pinId}" }

        if (!pin.videoUrl.isNullOrBlank()) {
            if (!pin.isHls) {
                // pinimg iht/expMp4 URLs 403 without the session context;
                // downloader sites proxy them server-side, on-device we must
                // probe/download with the stored Pinterest cookies (1DM-style).
                val probed = DirectDownloader.probeUrlOptional(
                    ctx = ctx.appContext,
                    url = pin.videoUrl,
                    referer = "https://www.pinterest.com/",
                    skipCookies = ctx.skipCookies,
                    fastTimeout = true,
                    accountDomain = "pinterest.com"
                )
                if (probed != null && !probed.mimeType.contains("html", ignoreCase = true)) {
                    val ext = probed.fileName.substringAfterLast('.', "mp4").ifBlank { "mp4" }
                    ctx.trace("Pinterest video MP4 resolved")
                    return InspectOutcome.DirectFile(
                        probed.copy(
                            fileName = "$safeTitle.$ext",
                            platform = "Pinterest",
                            refererUrl = "https://www.pinterest.com/"
                        )
                    )
                }
            }
            ctx.trace("Pinterest video stream resolved")
            return InspectOutcome.YtDlpMedia(
                MediaInfo(
                    url = finalUrl,
                    title = pin.title,
                    uploader = pin.author,
                    platform = "Pinterest",
                    thumbnailUrl = pin.thumbnailUrl,
                    durationSec = 0,
                    qualities = listOf(QualityOption(720), QualityOption(480)),
                    audioBytes = 0L,
                    subtitles = emptyList(),
                    isPlaylist = false,
                    playlistEntries = emptyList(),
                    bestClient = null,
                    bestUsedCookies = !ctx.skipCookies,
                    directMediaUrl = pin.videoUrl,
                    mediaId = pin.pinId
                )
            )
        }

        if (pin.videoUrl.isNullOrBlank()) {
            ctx.trace("Pinterest: no direct video in page/API, delegating to yt-dlp")
            return null
        }

        if (pin.imageUrls.size == 1) {
            val imgUrl = pin.imageUrls.first()
            val probed = DirectDownloader.probeUrlOptional(
                ctx = ctx.appContext,
                url = imgUrl,
                referer = finalUrl,
                skipCookies = true,
                fastTimeout = true
            )
            val ext = (probed?.fileName ?: imgUrl).substringBefore('?').substringAfterLast('.', "jpg")
                .ifBlank { "jpg" }
            ctx.trace("Pinterest image pin resolved")
            return InspectOutcome.DirectFile(
                DirectFileInfo(
                    url = imgUrl,
                    finalUrl = probed?.finalUrl ?: imgUrl,
                    fileName = "$safeTitle.$ext",
                    mimeType = probed?.mimeType ?: "image/jpeg",
                    contentLength = probed?.contentLength ?: 0L,
                    supportsRange = probed?.supportsRange ?: true,
                    etag = probed?.etag.orEmpty(),
                    lastModified = probed?.lastModified.orEmpty(),
                    platform = "Pinterest",
                    refererUrl = finalUrl
                )
            )
        }

        if (pin.imageUrls.size > 1) {
            val items = pin.imageUrls.mapIndexed { idx, imgUrl ->
                val ext = imgUrl.substringBefore('?').substringAfterLast('.', "jpg").ifBlank { "jpg" }
                ScrapedMediaItem(
                    url = imgUrl,
                    fileName = "${safeTitle}_${idx + 1}.$ext",
                    mimeType = "image/$ext",
                    sizeBytes = 0L,
                    isImage = true,
                    isVideoOrAudio = false,
                    isSmallIcon = false,
                    previewUrl = imgUrl,
                    refererUrl = finalUrl
                )
            }
            ctx.trace("Pinterest multi-image pin (${items.size})")
            return InspectOutcome.PageMedia(
                ScrapedPageResult(pageUrl = finalUrl, pageTitle = pin.title, platform = "Pinterest", items = items)
            )
        }

        return null
    }

    private fun fetchPinterestPage(rawUrl: String, ctx: ResolverContext): Pair<String, String>? {
        return SiteResolverRegistry.fetchText(
            url = rawUrl,
            ctx = ctx,
            accept = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        )
    }
}
