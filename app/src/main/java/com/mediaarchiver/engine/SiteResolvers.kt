package com.mediaarchiver.engine

import android.content.Context
import android.net.Uri
import com.mediaarchiver.security.VeloUrlSecurity
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit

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

data class PinterestVideoVariant(
    val key: String,
    val url: String,
    val height: Int,
    val width: Int,
    val isMp4: Boolean,
    val isHls: Boolean,
    val thumbnailUrl: String = ""
)

data class PinterestExtractedPin(
    val pinId: String,
    val title: String,
    val author: String,
    val videoUrl: String? = null,
    val isHls: Boolean = false,
    val thumbnailUrl: String = "",
    val imageUrls: List<String> = emptyList(),
    val videoVariants: List<PinterestVideoVariant> = emptyList(),
    val extractionSource: String = ""
)

object PinterestParser {

    fun isPinterestHost(rawUrl: String): Boolean {
        val afterScheme = rawUrl.trim().substringAfter("://", rawUrl.trim())
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore(':')
            .lowercase(Locale.US)
            .removePrefix("www.")
            .removePrefix("m.")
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

    private fun unescapeUrl(raw: String): String {
        return raw
            .replace("\\u002F", "/", ignoreCase = true)
            .replace("\\u0026", "&", ignoreCase = true)
            .replace("\\/", "/")
            .replace("&amp;", "&")
            .trim()
    }

    private fun inferHeightFromKeyOrUrl(key: String, url: String, rawHeight: Int, rawWidth: Int, isHls: Boolean): Int {
        if (rawHeight in 144..4320) return rawHeight
        Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE).find(key)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            if (it in 144..4320) return it
        }
        Regex("""/(\d{3,4})p/""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            if (it in 144..4320) return it
        }
        if (rawWidth in 144..4320) return rawWidth
        return if (isHls) 720 else 480
    }

    fun parsePinterestHtml(html: String, pageUrl: String): PinterestExtractedPin? {
        if (html.isBlank()) return null
        val pinId = extractPinId(pageUrl).orEmpty()
        var bestTitle = ""
        var bestAuthor = ""
        val variantMap = LinkedHashMap<String, PinterestVideoVariant>()
        val imageCandidates = LinkedHashSet<String>()
        var thumbUrl = ""
        var extractedByJson = false
        var extractedByRegex = false
        var extractedByOg = false

        fun addVideoCandidate(key: String, rawUrl: String, height: Int, width: Int, thumb: String) {
            val clean = unescapeUrl(rawUrl)
            if (!clean.startsWith("http://", true) && !clean.startsWith("https://", true)) return
            val pathNoQuery = clean.substringBefore('#').substringBefore('?').lowercase(Locale.US)
            if (pathNoQuery.endsWith(".ts") || pathNoQuery.endsWith(".m4s") || pathNoQuery.endsWith(".cmfv")) return
            val isHls = pathNoQuery.endsWith(".m3u8") ||
                key.contains("HLS", ignoreCase = true) ||
                clean.contains(".m3u8", ignoreCase = true)
            val isMp4 = !isHls && (
                pathNoQuery.endsWith(".mp4") ||
                    clean.contains("expMp4", ignoreCase = true) ||
                    clean.contains("/iht/", ignoreCase = true) && !clean.contains(".m3u8", true) ||
                    key.contains("720P", ignoreCase = true) ||
                    key.contains("480P", ignoreCase = true) ||
                    key.contains("360P", ignoreCase = true) ||
                    key.contains("EXP", ignoreCase = true)
                )
            val effectiveHeight = inferHeightFromKeyOrUrl(key, clean, height, width, isHls)
            val existing = variantMap[clean]
            val candidate = PinterestVideoVariant(
                key = key.ifBlank { existing?.key.orEmpty() },
                url = clean,
                height = maxOf(effectiveHeight, existing?.height ?: 0),
                width = maxOf(width, existing?.width ?: 0),
                isMp4 = isMp4 || (existing?.isMp4 == true && !isHls),
                isHls = isHls,
                thumbnailUrl = thumb.takeIf { it.startsWith("http") } ?: existing?.thumbnailUrl.orEmpty()
            )
            variantMap[clean] = candidate
            if (candidate.thumbnailUrl.isNotBlank() && thumbUrl.isBlank()) {
                thumbUrl = candidate.thumbnailUrl
            }
        }

        fun collectVideoListObj(videoList: JSONObject?) {
            if (videoList == null) return
            val keys = videoList.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = videoList.optJSONObject(k) ?: continue
                val vUrl = item.optString("url").trim()
                if (vUrl.isNotBlank()) {
                    val h = item.optInt("height", 0)
                    val w = item.optInt("width", 0)
                    val tUrl = unescapeUrl(item.optString("thumbnail").trim())
                    addVideoCandidate(k, vUrl, h, w, tUrl)
                    extractedByJson = true
                }
            }
        }

        fun collectOrigImagesObj(images: JSONObject?) {
            if (images == null) return
            // Strictly read images.orig.url (or explicit originals object in JSON), never rewrite smaller sizes.
            val orig = images.optJSONObject("orig") ?: images.optJSONObject("originals")
            val iUrl = orig?.optString("url").orEmpty().let(::unescapeUrl)
            if (iUrl.startsWith("http") && !iUrl.contains("/avatars/")) {
                imageCandidates.add(iUrl)
                if (thumbUrl.isBlank()) thumbUrl = iUrl
                extractedByJson = true
            }
        }

        fun collectStoryPinData(story: JSONObject?) {
            if (story == null) return
            val pages = story.optJSONArray("pages") ?: return
            for (pIdx in 0 until pages.length()) {
                val page = pages.optJSONObject(pIdx) ?: continue
                val blocks = page.optJSONArray("blocks") ?: continue
                for (bIdx in 0 until blocks.length()) {
                    val block = blocks.optJSONObject(bIdx) ?: continue
                    val videoObj = block.optJSONObject("video")
                    if (videoObj != null) {
                        collectVideoListObj(videoObj.optJSONObject("video_list") ?: videoObj)
                    }
                    val imageObj = block.optJSONObject("image")
                    if (imageObj != null) {
                        collectOrigImagesObj(imageObj.optJSONObject("images"))
                    }
                }
            }
        }

        fun collectCarouselData(carousel: JSONObject?) {
            if (carousel == null) return
            val slots = carousel.optJSONArray("carousel_slots")
                ?: carousel.optJSONArray("slots")
                ?: return
            for (i in 0 until slots.length()) {
                val slot = slots.optJSONObject(i) ?: continue
                collectVideoListObj(
                    slot.optJSONObject("video_list")
                        ?: slot.optJSONObject("videos")?.optJSONObject("video_list")
                )
                collectOrigImagesObj(slot.optJSONObject("images"))
            }
        }

        fun collectFromJsonNode(node: Any?, depth: Int = 0) {
            if (node == null || depth > 22) return
            when (node) {
                is JSONObject -> {
                    val nodeId = node.optString("id", "")
                    val matchesTarget = pinId.isBlank() || nodeId == pinId || !node.has("id")
                    if (matchesTarget) {
                        val t = node.optString("title")
                            .ifBlank { node.optString("grid_title") }
                            .ifBlank { node.optString("seo_title") }
                            .ifBlank { node.optString("description") }
                            .trim()
                        if (t.isNotBlank() && bestTitle.isBlank()) {
                            bestTitle = t.replace(Regex("\\s+"), " ").take(90)
                        }
                        val pinner = node.optJSONObject("pinner") ?: node.optJSONObject("creator")
                        val uName = pinner?.optString("username")?.ifBlank { pinner.optString("full_name") }.orEmpty()
                        if (uName.isNotBlank() && bestAuthor.isBlank()) {
                            bestAuthor = uName
                        }
                    }

                    collectVideoListObj(node.optJSONObject("video_list"))
                    collectVideoListObj(node.optJSONObject("videos")?.optJSONObject("video_list"))
                    collectOrigImagesObj(node.optJSONObject("images"))
                    collectStoryPinData(node.optJSONObject("story_pin_data"))
                    collectCarouselData(node.optJSONObject("carousel_data"))

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        if (k == "related_pins" || k == "closeup_user_note" || k == "comments" || k == "board_feed") {
                            continue
                        }
                        collectFromJsonNode(node.opt(k), depth + 1)
                    }
                }
                is JSONArray -> {
                    val limit = minOf(node.length(), 40)
                    for (i in 0 until limit) {
                        collectFromJsonNode(node.opt(i), depth + 1)
                    }
                }
            }
        }

        // (d) Parse __PWS_DATA__, application/json, relay-response, or direct JSON body
        val trimmed = html.trim()
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            runCatching {
                if (trimmed.startsWith("{")) collectFromJsonNode(JSONObject(trimmed))
                else collectFromJsonNode(JSONArray(trimmed))
            }
        }

        val scriptRegex = Regex(
            """<script[^>]*(?:id=["']__PWS_DATA__["']|type=["']application/json["']|data-relay-response=["']true["'])[^>]*>(.*?)</script>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )
        for (match in scriptRegex.findAll(html)) {
            val rawJson = match.groupValues.getOrNull(1)?.trim().orEmpty()
            if (!rawJson.startsWith("{") && !rawJson.startsWith("[")) continue
            runCatching {
                if (rawJson.startsWith("{")) collectFromJsonNode(JSONObject(rawJson))
                else collectFromJsonNode(JSONArray(rawJson))
            }
        }

        // (e) OpenGraph video / metadata
        val ogVideo = extractMetaContent(html, "og:video:secure_url")
            ?: extractMetaContent(html, "og:video")
            ?: extractMetaContent(html, "og:video:url")
        if (!ogVideo.isNullOrBlank() && ogVideo.startsWith("http")) {
            val clean = unescapeUrl(ogVideo)
            addVideoCandidate("OG_VIDEO", clean, 720, 0, thumbUrl)
            extractedByOg = true
        }
        val ogTitle = extractMetaContent(html, "og:title") ?: extractMetaContent(html, "twitter:title")
        if (bestTitle.isBlank() && !ogTitle.isNullOrBlank()) {
            bestTitle = ogTitle.replace(Regex("\\s+"), " ").trim().take(90)
        }
        val ogImage = extractMetaContent(html, "og:image:secure_url")
            ?: extractMetaContent(html, "og:image")
            ?: extractMetaContent(html, "twitter:image")
        if (!ogImage.isNullOrBlank() && ogImage.startsWith("http") && !ogImage.contains("pinterest_logo", true)) {
            val cleanImg = unescapeUrl(ogImage)
            if (thumbUrl.isBlank()) thumbUrl = cleanImg
            if (imageCandidates.isEmpty() && cleanImg.contains("/originals/", ignoreCase = true)) {
                imageCandidates.add(cleanImg)
            }
        }

        // (f) Regex scan for pinimg videos (including iht/expMp4 and HLS) & /originals/ images
        val videoScanRegex = Regex(
            """https?://v\d*\.pinimg\.com/videos/[^"'\s\\<>]+?\.(?:mp4|m3u8)[^"'\s\\<>]*""",
            RegexOption.IGNORE_CASE
        )
        videoScanRegex.findAll(html.replace("\\u002F", "/").replace("\\/", "/")).forEach { m ->
            val raw = m.value
            val before = variantMap.size
            val keyHint = when {
                raw.contains("expMp4", true) -> "EXP_MP4"
                raw.contains(".m3u8", true) -> "REGEX_HLS"
                else -> "REGEX_MP4"
            }
            addVideoCandidate(keyHint, raw, 0, 0, thumbUrl)
            if (variantMap.size > before) extractedByRegex = true
        }
        if (imageCandidates.isEmpty()) {
            Regex(
                """https?://i\.pinimg\.com/originals/[^"'\s\\<>]+\.(?:jpg|jpeg|png|webp|gif)""",
                RegexOption.IGNORE_CASE
            ).findAll(html.replace("\\u002F", "/").replace("\\/", "/"))
                .take(8)
                .forEach { m ->
                    imageCandidates.add(unescapeUrl(m.value))
                    extractedByRegex = true
                }
        }

        val sortedVariants = variantMap.values.sortedWith(
            compareByDescending<PinterestVideoVariant> { it.isMp4 && !it.isHls }
                .thenByDescending { it.height }
                .thenByDescending { it.width }
                .thenByDescending { it.url.contains("expMp4", true) || it.url.contains("/iht/", true) }
        )
        val chosenVideo = sortedVariants.firstOrNull()

        if (chosenVideo == null && imageCandidates.isEmpty()) return null
        val fallbackTitle = bestTitle.ifBlank {
            if (pinId.isNotBlank()) "Pinterest Pin $pinId" else "Pinterest Pin"
        }
        val sourceTag = listOfNotNull(
            if (extractedByJson) "(d)json" else null,
            if (extractedByOg) "(e)og" else null,
            if (extractedByRegex) "(f)regex" else null
        ).joinToString("+")

        return PinterestExtractedPin(
            pinId = pinId.ifBlank { "pin" },
            title = fallbackTitle,
            author = bestAuthor.ifBlank { "Pinterest" },
            videoUrl = chosenVideo?.url,
            isHls = chosenVideo?.isHls == true,
            thumbnailUrl = thumbUrl.ifBlank { chosenVideo?.thumbnailUrl.orEmpty() }.ifBlank { imageCandidates.firstOrNull().orEmpty() },
            imageUrls = imageCandidates.toList(),
            videoVariants = sortedVariants,
            extractionSource = sourceTag
        )
    }
}

class PinterestResolver : LinkResolver {
    override val name: String = "Pinterest"

    override fun canHandle(url: String): Boolean = PinterestParser.isPinterestHost(url)

    private class MemoryCookieJar : CookieJar {
        private val store = ArrayList<Cookie>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            for (c in cookies) {
                store.removeAll { it.name == c.name && it.domain == c.domain }
                store.add(c)
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            return store.filter { it.expiresAt >= now && it.matches(url) }
        }

        @Synchronized
        fun cookieValue(name: String): String =
            store.lastOrNull { it.name.equals(name, ignoreCase = true) }?.value.orEmpty()

        @Synchronized
        fun buildHeader(): String =
            store.joinToString("; ") { "${it.name}=${it.value}" }
    }

    private data class PageAttemptResult(
        val finalUrl: String,
        val httpCode: Int,
        val pin: PinterestExtractedPin?,
        val apiHttpCode: Int?,
        val userAgent: String,
        val sessionCookieHeader: String,
        val usedAccountCookies: Boolean
    )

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

        val desktopUa = DirectDownloader.DESKTOP_UA
        val mobileUa = Downloader.BROWSER_UA_STRING
        var bestPin: PinterestExtractedPin? = null
        var bestFinalUrl = url
        var bestUa = desktopUa
        var bestSessionCookie = ""
        var bestUsedAccountCookies = false

        fun updateBest(attempt: PageAttemptResult): Boolean {
            val p = attempt.pin ?: return false
            val currentHasVideo = bestPin?.videoVariants?.isNotEmpty() == true
            val nextHasVideo = p.videoVariants.isNotEmpty()
            val shouldPromote = bestPin == null ||
                (!currentHasVideo && nextHasVideo) ||
                (nextHasVideo && p.videoVariants.size > (bestPin?.videoVariants?.size ?: 0)) ||
                (!currentHasVideo && p.imageUrls.size > (bestPin?.imageUrls?.size ?: 0))
            if (shouldPromote) {
                bestPin = p
                bestFinalUrl = attempt.finalUrl
                bestUa = attempt.userAgent
                bestSessionCookie = attempt.sessionCookieHeader
                bestUsedAccountCookies = attempt.usedAccountCookies
            }
            return p.videoVariants.isNotEmpty()
        }

        // (a) Anonymous session WITHOUT account cookies (Desktop UA)
        val attemptA = runPinterestAttempt(
            rawUrl = url,
            ua = desktopUa,
            ctx = ctx,
            withAccountCookies = false,
            stageTag = "(a)anon-desktop"
        )
        if (updateBest(attemptA)) {
            return buildOutcome(bestPin!!, bestFinalUrl, bestUa, bestSessionCookie, bestUsedAccountCookies, ctx)
        }

        // (b) With account cookies if available and allowed
        if (!ctx.skipCookies) {
            val acctCookies = runCatching {
                DirectDownloader.buildCookieHeader(ctx.appContext, "https://www.pinterest.com/", skipCookies = false)
            }.getOrDefault("")
            if (acctCookies.isNotBlank()) {
                val attemptB = runPinterestAttempt(
                    rawUrl = bestFinalUrl,
                    ua = desktopUa,
                    ctx = ctx,
                    withAccountCookies = true,
                    stageTag = "(b)account-cookies"
                )
                if (updateBest(attemptB)) {
                    return buildOutcome(bestPin!!, bestFinalUrl, bestUa, bestSessionCookie, bestUsedAccountCookies, ctx)
                }
            } else {
                ctx.trace("(b)account-cookies -> SKIP (no stored session)")
            }
        }

        // (c) Mobile User-Agent anonymous session
        val attemptC = runPinterestAttempt(
            rawUrl = bestFinalUrl,
            ua = mobileUa,
            ctx = ctx,
            withAccountCookies = false,
            stageTag = "(c)mobile-ua"
        )
        updateBest(attemptC)

        val pin = bestPin ?: return null
        return buildOutcome(pin, bestFinalUrl, bestUa, bestSessionCookie, bestUsedAccountCookies, ctx)
    }

    private fun runPinterestAttempt(
        rawUrl: String,
        ua: String,
        ctx: ResolverContext,
        withAccountCookies: Boolean,
        stageTag: String
    ): PageAttemptResult {
        val cookieJar = MemoryCookieJar()
        val shortClient = ctx.httpClient.newBuilder()
            .cookieJar(cookieJar)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val acctCookieHeader = if (withAccountCookies) {
            runCatching {
                DirectDownloader.buildCookieHeader(ctx.appContext, "https://www.pinterest.com/", skipCookies = false)
            }.getOrDefault("")
        } else ""

        // Anonymous bootstrap to acquire csrftoken and _pinterest_sess when not relying on account cookies
        if (!withAccountCookies) {
            val bootReq = Request.Builder()
                .url("https://www.pinterest.com/")
                .header("User-Agent", ua)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            val bootCode = runCatching {
                shortClient.newCall(bootReq).execute().use { it.code }
            }.getOrDefault(-1)
            val hasCsrf = cookieJar.cookieValue("csrftoken").isNotBlank()
            val hasSess = cookieJar.cookieValue("_pinterest_sess").isNotBlank()
            ctx.trace("$stageTag bootstrap HTTP $bootCode (csrf=$hasCsrf, sess=$hasSess)")
        }

        // Fetch pin page
        var pageCode = -1
        var finalUrl = rawUrl
        var html = ""
        runCatching {
            val reqB = Request.Builder()
                .url(rawUrl)
                .header("User-Agent", ua)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Referer", "https://www.pinterest.com/")
            if (acctCookieHeader.isNotBlank()) {
                reqB.header("Cookie", acctCookieHeader)
            }
            shortClient.newCall(reqB.build()).execute().use { resp ->
                pageCode = resp.code
                finalUrl = resp.request.url.toString()
                html = resp.body?.string().orEmpty()
            }
        }

        var parsed = if (html.isNotBlank()) PinterestParser.parsePinterestHtml(html, finalUrl) else null
        if (parsed != null) {
            ctx.trace("$stageTag page HTTP $pageCode -> ${parsed.extractionSource} (videos=${parsed.videoVariants.size}, images=${parsed.imageUrls.size})")
        } else {
            val note = if (html.isBlank()) "empty body" else "no media in HTML"
            ctx.trace("$stageTag page HTTP $pageCode -> $note")
        }

        var apiCode: Int? = null
        if (parsed == null || parsed.videoVariants.isEmpty()) {
            val pinId = PinterestParser.extractPinId(finalUrl)
            if (pinId.isNullOrBlank()) {
                ctx.trace("$stageTag pinId non-numeric/missing, advancing stage")
            } else {
                val csrf = if (withAccountCookies) {
                    Regex("""(?:^|;\s*)csrftoken=([^;]+)""").find(acctCookieHeader)?.groupValues?.getOrNull(1).orEmpty()
                        .ifBlank { cookieJar.cookieValue("csrftoken") }
                } else {
                    cookieJar.cookieValue("csrftoken")
                }
                val resourceUrl = "https://www.pinterest.com/resource/PinResource/get/" +
                    "?source_url=%2Fpin%2F$pinId%2F" +
                    "&data=%7B%22options%22%3A%7B%22id%22%3A%22$pinId%22%2C%22field_set_key%22%3A%22detailed%22%7D%7D"
                val apiReqB = Request.Builder()
                    .url(resourceUrl)
                    .header("User-Agent", ua)
                    .header("Accept", "application/json, text/javascript, */*; q=0.01")
                    .header("X-Requested-With", "XMLHttpRequest")
                    .header("X-Pinterest-PWS-Handler", "www/pin/[id].js")
                    .header("Referer", "https://www.pinterest.com/pin/$pinId/")
                if (csrf.isNotBlank()) apiReqB.header("X-CSRFToken", csrf)
                if (acctCookieHeader.isNotBlank()) apiReqB.header("Cookie", acctCookieHeader)

                var apiBody = ""
                runCatching {
                    shortClient.newCall(apiReqB.build()).execute().use { resp ->
                        apiCode = resp.code
                        apiBody = resp.body?.string().orEmpty()
                    }
                }
                if (apiBody.isNotBlank()) {
                    val apiParsed = PinterestParser.parsePinterestHtml(apiBody, finalUrl)
                    if (apiParsed != null && (parsed == null || apiParsed.videoVariants.isNotEmpty() || apiParsed.imageUrls.size > parsed.imageUrls.size)) {
                        parsed = apiParsed
                    }
                    ctx.trace("$stageTag PinResource HTTP ${apiCode ?: -1} -> videos=${apiParsed?.videoVariants?.size ?: 0}, images=${apiParsed?.imageUrls?.size ?: 0}")
                } else {
                    ctx.trace("$stageTag PinResource HTTP ${apiCode ?: -1} -> empty")
                }
            }
        }

        val capturedCookie = if (withAccountCookies) acctCookieHeader else cookieJar.buildHeader()
        return PageAttemptResult(
            finalUrl = finalUrl,
            httpCode = pageCode,
            pin = parsed,
            apiHttpCode = apiCode,
            userAgent = ua,
            sessionCookieHeader = capturedCookie,
            usedAccountCookies = withAccountCookies
        )
    }

    private fun buildOutcome(
        pin: PinterestExtractedPin,
        finalUrl: String,
        usedUa: String,
        sessionCookieHeader: String,
        usedAccountCookies: Boolean,
        ctx: ResolverContext
    ): InspectOutcome? {
        val safeTitle = VeloUrlSecurity.sanitizeFileName(pin.title).ifBlank { "pinterest_${pin.pinId}" }

        if (pin.videoVariants.isNotEmpty()) {
            val streamHeaders = LinkedHashMap<String, String>().apply {
                put("Referer", "https://www.pinterest.com/")
                put("User-Agent", usedUa)
                if (sessionCookieHeader.isNotBlank()) {
                    put("Cookie", sessionCookieHeader)
                }
            }
            val options = pin.videoVariants.mapIndexed { idx, v ->
                val effHeight = if (v.height > 0) v.height else if (v.width > 0) v.width else if (v.isHls) 720 else 480
                val proto = when {
                    v.isHls -> "HLS"
                    v.isMp4 -> "MP4"
                    else -> "Video"
                }
                val baseLabel = if (effHeight > 0) "${effHeight}p $proto" else proto
                val hasDuplicateLabel = pin.videoVariants.count {
                    val h2 = if (it.height > 0) it.height else if (it.width > 0) it.width else if (it.isHls) 720 else 480
                    h2 == effHeight && it.isHls == v.isHls && it.isMp4 == v.isMp4
                } > 1
                val displayLabel = if (hasDuplicateLabel && v.key.isNotBlank()) {
                    "$baseLabel (${v.key})"
                } else {
                    baseLabel
                }
                QualityOption(
                    height = effHeight,
                    fps = 0,
                    bytes = 0L,
                    isHdr = false,
                    streamUrl = v.url,
                    isHls = v.isHls,
                    isMp4 = v.isMp4,
                    label = displayLabel,
                    formatId = v.key.ifBlank { "pin_$idx" },
                    refererUrl = "https://www.pinterest.com/",
                    headers = streamHeaders
                )
            }.distinctBy { it.streamUrl }

            val primaryVariant = pin.videoVariants.first()
            ctx.trace("Pinterest direct stream variants=${options.size} (selected=${if (primaryVariant.isHls) "HLS" else "MP4"} ${primaryVariant.height}p)")
            return InspectOutcome.YtDlpMedia(
                MediaInfo(
                    url = finalUrl,
                    title = pin.title,
                    uploader = pin.author,
                    platform = "Pinterest",
                    thumbnailUrl = pin.thumbnailUrl,
                    durationSec = 0,
                    qualities = options,
                    audioBytes = 0L,
                    subtitles = emptyList(),
                    isPlaylist = false,
                    playlistEntries = emptyList(),
                    bestClient = null,
                    bestUsedCookies = usedAccountCookies,
                    directMediaUrl = primaryVariant.url,
                    mediaId = pin.pinId,
                    refererUrl = "https://www.pinterest.com/",
                    streamHeaders = streamHeaders
                )
            )
        }

        if (pin.imageUrls.size == 1) {
            val imgUrl = pin.imageUrls.first()
            val probed = DirectDownloader.probeUrlOptional(
                ctx = ctx.appContext,
                url = imgUrl,
                referer = "https://www.pinterest.com/",
                skipCookies = true,
                fastTimeout = true
            )
            val ext = (probed?.fileName ?: imgUrl).substringBefore('?').substringAfterLast('.', "jpg")
                .ifBlank { "jpg" }
            ctx.trace("Pinterest single orig image resolved")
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
                    refererUrl = "https://www.pinterest.com/"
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
                    refererUrl = "https://www.pinterest.com/"
                )
            }
            ctx.trace("Pinterest multi-image orig pin (${items.size})")
            return InspectOutcome.PageMedia(
                ScrapedPageResult(pageUrl = finalUrl, pageTitle = pin.title, platform = "Pinterest", items = items)
            )
        }

        return null
    }
}
