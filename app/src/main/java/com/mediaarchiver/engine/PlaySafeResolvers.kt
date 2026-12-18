package com.mediaarchiver.engine

import android.net.Uri
import com.mediaarchiver.security.VeloUrlSecurity
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Open, Creative-Commons, Cloud-Storage, and Syndication resolvers safe for Google Play.
 */

class ArchiveOrgResolver : LinkResolver {
    override val name: String = "Archive.org"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host == "archive.org" || host.endsWith(".archive.org")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val directProbe = DirectDownloader.probeUrlOptional(ctx.appContext, url, fastTimeout = true)
        if (directProbe != null && !directProbe.mimeType.contains("html", true)) {
            ctx.trace("Archive.org direct file resolved")
            return InspectOutcome.DirectFile(directProbe.copy(platform = "Archive.org"))
        }
        val identifier = Regex("""archive\.org/(?:details|download)/([^/?#]+)""", RegexOption.IGNORE_CASE)
            .find(url)?.groupValues?.getOrNull(1) ?: return null
        val (_, metaBody) = SiteResolverRegistry.fetchText(
            "https://archive.org/metadata/$identifier",
            ctx,
            "application/json"
        ) ?: return null

        return runCatching {
            val root = JSONObject(metaBody)
            val meta = root.optJSONObject("metadata")
            val title = meta?.optString("title")?.ifBlank { identifier } ?: identifier
            val files = root.optJSONArray("files") ?: return@runCatching null
            val items = ArrayList<ScrapedMediaItem>()
            for (i in 0 until files.length()) {
                val f = files.optJSONObject(i) ?: continue
                val name = f.optString("name", "").trim()
                if (name.isBlank() || name.endsWith("_meta.xml", true) || name.endsWith("_files.xml", true)) continue
                val source = f.optString("source", "")
                if (source.equals("metadata", true)) continue
                val dlUrl = "https://archive.org/download/$identifier/${name.replace(" ", "%20")}"
                val size = f.optString("size").toLongOrNull() ?: f.optLong("size", 0L)
                val ext = name.substringAfterLast('.', "").lowercase(Locale.US)
                val isImg = ext in setOf("jpg", "jpeg", "png", "webp", "gif")
                val isAv = ext in setOf("mp4", "mkv", "webm", "mp3", "m4a", "flac", "ogg", "wav")
                items.add(
                    ScrapedMediaItem(
                        url = dlUrl,
                        fileName = VeloUrlSecurity.sanitizeFileName(name),
                        mimeType = if (isImg) "image/$ext" else if (isAv) "media/$ext" else "application/octet-stream",
                        sizeBytes = size,
                        isImage = isImg,
                        isVideoOrAudio = isAv,
                        isSmallIcon = false,
                        refererUrl = url
                    )
                )
            }
            if (items.size == 1) {
                val single = items.first()
                InspectOutcome.DirectFile(
                    DirectFileInfo(
                        url = single.url,
                        finalUrl = single.url,
                        fileName = single.fileName,
                        mimeType = single.mimeType,
                        contentLength = single.sizeBytes,
                        supportsRange = true,
                        etag = "",
                        lastModified = "",
                        platform = "Archive.org",
                        refererUrl = url
                    )
                )
            } else if (items.isNotEmpty()) {
                ctx.trace("Archive.org item files=${items.size}")
                InspectOutcome.PageMedia(
                    ScrapedPageResult(pageUrl = url, pageTitle = title.take(90), platform = "Archive.org", items = items.take(80))
                )
            } else null
        }.getOrNull()
    }
}

class UnsplashResolver : LinkResolver {
    override val name: String = "Unsplash"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("unsplash.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        if (url.contains("images.unsplash.com", true)) {
            val probe = DirectDownloader.probeUrlOptional(ctx.appContext, url, fastTimeout = true)
            if (probe != null && !probe.mimeType.contains("html", true)) {
                return InspectOutcome.DirectFile(probe.copy(platform = "Unsplash"))
            }
        }
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val ogImage = extractMetaContent(html, "og:image")
            ?: Regex("""https://images\.unsplash\.com/photo-[^"'\s<>]+""", RegexOption.IGNORE_CASE)
                .find(html)?.value ?: return null
        val cleanUrl = ogImage.replace("&amp;", "&")
        val probed = DirectDownloader.probeUrlOptional(ctx.appContext, cleanUrl, referer = finalUrl, fastTimeout = true)
            ?: return null
        val title = (extractMetaContent(html, "og:title") ?: "unsplash_photo").let(VeloUrlSecurity::sanitizeFileName)
        val ext = probed.fileName.substringAfterLast('.', "jpg").ifBlank { "jpg" }
        ctx.trace("Unsplash image extracted")
        return InspectOutcome.DirectFile(
            probed.copy(fileName = "$title.$ext", platform = "Unsplash", refererUrl = finalUrl)
        )
    }
}

class FlickrResolver : LinkResolver {
    override val name: String = "Flickr"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("flickr.com") || host.endsWith("staticflickr.com") || host == "flic.kr"
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        if (url.contains("staticflickr.com", true)) {
            val probe = DirectDownloader.probeUrlOptional(ctx.appContext, url, fastTimeout = true)
            if (probe != null && !probe.mimeType.contains("html", true)) {
                return InspectOutcome.DirectFile(probe.copy(platform = "Flickr"))
            }
        }
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val media = extractMetaContent(html, "og:image")
            ?: Regex("""https://live\.staticflickr\.com/[^"'\s<>]+""", RegexOption.IGNORE_CASE).find(html)?.value
            ?: return null
        val clean = media.replace("&amp;", "&")
        val probed = DirectDownloader.probeUrlOptional(ctx.appContext, clean, referer = finalUrl, fastTimeout = true)
            ?: return null
        return InspectOutcome.DirectFile(probed.copy(platform = "Flickr", refererUrl = finalUrl))
    }
}

class GiphyResolver : LinkResolver {
    override val name: String = "Giphy"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("giphy.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val probe = DirectDownloader.probeUrlOptional(ctx.appContext, url, fastTimeout = true)
        if (probe != null && !probe.mimeType.contains("html", true)) {
            return InspectOutcome.DirectFile(probe.copy(platform = "Giphy"))
        }
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val mp4OrGif = extractMetaContent(html, "og:video:secure_url")
            ?: extractMetaContent(html, "og:video")
            ?: extractMetaContent(html, "og:image")
            ?: return null
        val clean = mp4OrGif.replace("&amp;", "&")
        val mediaProbe = DirectDownloader.probeUrlOptional(ctx.appContext, clean, referer = finalUrl, fastTimeout = true)
            ?: return null
        return InspectOutcome.DirectFile(mediaProbe.copy(platform = "Giphy", refererUrl = finalUrl))
    }
}

class SoundCloudCcResolver : LinkResolver {
    override val name: String = "SoundCloud CC"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("soundcloud.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val downloadable = Regex(""""downloadable"\s*:\s*true""", RegexOption.IGNORE_CASE).containsMatchIn(html)
        val hasOpenLicense = Regex(""""license"\s*:\s*"cc-[^"]+"""", RegexOption.IGNORE_CASE).containsMatchIn(html)
        if (!downloadable && !hasOpenLicense) return null
        val directMp3 = Regex(""""download_url"\s*:\s*"(https:[^"]+)"""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.replace("\\/", "/") ?: return null
        val probed = DirectDownloader.probeUrlOptional(ctx.appContext, directMp3, referer = finalUrl, fastTimeout = true)
            ?: return null
        if (probed.mimeType.contains("html", true)) return null
        ctx.trace("SoundCloud open downloadable track resolved")
        return InspectOutcome.DirectFile(probed.copy(platform = "SoundCloud"))
    }
}

class BandcampCcResolver : LinkResolver {
    override val name: String = "Bandcamp Open Audio"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("bandcamp.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val isFreeDownload = Regex(""""freeDownloadPage"\s*:\s*"https:""", RegexOption.IGNORE_CASE).containsMatchIn(html)
        if (!isFreeDownload) return null
        val mp3Url = Regex(""""mp3-128"\s*:\s*"(https:[^"]+)"""")
            .find(html)?.groupValues?.getOrNull(1)?.replace("\\u0026", "&")?.replace("\\/", "/")
            ?: return null
        val probed = DirectDownloader.probeUrlOptional(ctx.appContext, mp3Url, referer = finalUrl, fastTimeout = true)
            ?: return null
        ctx.trace("Bandcamp free track preview resolved")
        return InspectOutcome.DirectFile(probed.copy(platform = "Bandcamp"))
    }
}

class RssPodcastResolver : LinkResolver {
    override val name: String = "RSS / Podcast"

    override fun canHandle(url: String): Boolean {
        val lower = url.substringBefore('?').lowercase(Locale.US)
        return lower.endsWith(".rss") || lower.endsWith(".xml") || lower.endsWith("/feed") || lower.contains("/podcast")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val (finalUrl, xml) = SiteResolverRegistry.fetchText(url, ctx, "application/rss+xml, application/xml, text/xml")
            ?: return null
        if (!xml.contains("<enclosure", ignoreCase = true) && !xml.contains("<rss", ignoreCase = true)) return null
        return runCatching {
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
                .parse(xml.byteInputStream(Charsets.UTF_8))
            val enclosures = doc.getElementsByTagName("enclosure")
            val items = ArrayList<ScrapedMediaItem>()
            for (i in 0 until minOf(enclosures.length, 40)) {
                val el = enclosures.item(i) as? org.w3c.dom.Element ?: continue
                val mediaUrl = el.getAttribute("url").trim()
                if (!mediaUrl.startsWith("http", true)) continue
                val mime = el.getAttribute("type").ifBlank { "audio/mpeg" }
                val size = el.getAttribute("length").toLongOrNull() ?: 0L
                val name = DirectDownloader.resolveFileName("", mediaUrl, mime)
                items.add(
                    ScrapedMediaItem(
                        url = mediaUrl,
                        fileName = name,
                        mimeType = mime,
                        sizeBytes = size,
                        isImage = mime.startsWith("image/", true),
                        isVideoOrAudio = mime.startsWith("audio/", true) || mime.startsWith("video/", true),
                        isSmallIcon = false,
                        refererUrl = finalUrl
                    )
                )
            }
            if (items.size == 1) {
                val s = items.first()
                InspectOutcome.DirectFile(
                    DirectFileInfo(
                        url = s.url,
                        finalUrl = s.url,
                        fileName = s.fileName,
                        mimeType = s.mimeType,
                        contentLength = s.sizeBytes,
                        supportsRange = true,
                        etag = "",
                        lastModified = "",
                        platform = "Podcast / RSS",
                        refererUrl = finalUrl
                    )
                )
            } else if (items.isNotEmpty()) {
                val feedTitle = doc.getElementsByTagName("title").item(0)?.textContent?.trim()?.take(80)
                    ?: "Podcast / RSS Feed"
                InspectOutcome.PageMedia(
                    ScrapedPageResult(pageUrl = finalUrl, pageTitle = feedTitle, platform = "Podcast / RSS", items = items)
                )
            } else null
        }.getOrNull()
    }
}

class SourceForgeResolver : LinkResolver {
    override val name: String = "SourceForge"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("sourceforge.net")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val directUrl = if (url.contains("/files/", true) && !url.endsWith("/download", true)) {
            "${url.trimEnd('/')}/download"
        } else url
        val probe = DirectDownloader.probeUrlOptional(ctx.appContext, directUrl, referer = url, fastTimeout = true)
        if (probe != null && !probe.mimeType.contains("html", true)) {
            return InspectOutcome.DirectFile(probe.copy(platform = "SourceForge"))
        }
        val (_, html) = SiteResolverRegistry.fetchText(directUrl, ctx) ?: return null
        val mirrorUrl = Regex("""https?://downloads\.sourceforge\.net/[^"'\s<>]+""", RegexOption.IGNORE_CASE)
            .find(html)?.value?.replace("&amp;", "&") ?: return null
        val mirrorProbe = DirectDownloader.probeUrlOptional(ctx.appContext, mirrorUrl, referer = directUrl, fastTimeout = true)
            ?: return null
        return InspectOutcome.DirectFile(mirrorProbe.copy(platform = "SourceForge", refererUrl = directUrl))
    }
}

class OneDriveResolver : LinkResolver {
    override val name: String = "OneDrive"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host == "1drv.ms" || host.endsWith("onedrive.live.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val dlUrl = if (url.contains("download=1", true)) url
        else if (url.contains('?')) "$url&download=1" else "$url?download=1"
        val probe = DirectDownloader.probeUrlOptional(ctx.appContext, dlUrl, referer = url, fastTimeout = true)
        if (probe != null && !probe.mimeType.contains("html", true)) {
            return InspectOutcome.DirectFile(probe.copy(platform = "OneDrive"))
        }
        return null
    }
}

class BoxResolver : LinkResolver {
    override val name: String = "Box"

    override fun canHandle(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("box.com")
    }

    override suspend fun resolve(url: String, ctx: ResolverContext): InspectOutcome? {
        val directProbe = DirectDownloader.probeUrlOptional(ctx.appContext, url, fastTimeout = true)
        if (directProbe != null && !directProbe.mimeType.contains("html", true)) {
            return InspectOutcome.DirectFile(directProbe.copy(platform = "Box"))
        }
        val (finalUrl, html) = SiteResolverRegistry.fetchText(url, ctx) ?: return null
        val dl = Regex("""https://[^"'\s<>]*box\.com/shared/static/[^"'\s<>]+""", RegexOption.IGNORE_CASE)
            .find(html)?.value?.replace("&amp;", "&") ?: return null
        val probed = DirectDownloader.probeUrlOptional(ctx.appContext, dl, referer = finalUrl, fastTimeout = true)
            ?: return null
        return InspectOutcome.DirectFile(probed.copy(platform = "Box", refererUrl = finalUrl))
    }
}
