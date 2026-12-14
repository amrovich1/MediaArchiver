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
