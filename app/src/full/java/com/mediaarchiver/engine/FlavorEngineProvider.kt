package com.mediaarchiver.engine

import android.content.Context
import com.mediaarchiver.security.PlatformAccountPreset

object FlavorEngineProvider {

    val backend: FlavorEngineBackend = object : FlavorEngineBackend {
        override val resolvers: List<LinkResolver> = listOf(
            TwimgDirectResolver(),
            TwitterLinkResolver(),
            PinterestResolver(),
            RedditResolver()
        )

        override val supportedPlatforms: List<String> = listOf(
            "YouTube",
            "Telegram",
            "TikTok",
            "Instagram",
            "X / Twitter",
            "Facebook",
            "Threads",
            "Reddit",
            "Snapchat",
            "Pinterest",
            "Twitch",
            "SoundCloud",
            "Vimeo",
            "Bilibili",
            "Google Drive",
            "Dropbox",
            "Imgur",
            "MediaFire",
            "GitHub",
            "Archive.org",
            "RSS / Podcast"
        )

        override val supportedCookieDomains: List<String> = listOf(
            "youtube.com",
            "instagram.com",
            "tiktok.com",
            "x.com",
            "facebook.com",
            "reddit.com",
            "pinterest.com",
            "t.me"
        )

        override val accountPresets: List<PlatformAccountPreset> = listOf(
            PlatformAccountPreset("x.com", "Twitter / X", "https://x.com/i/flow/login", "https://x.com/home"),
            PlatformAccountPreset("instagram.com", "Instagram", "https://www.instagram.com/accounts/login/", "https://www.instagram.com/"),
            PlatformAccountPreset("facebook.com", "Facebook", "https://m.facebook.com/login/", "https://m.facebook.com/"),
            PlatformAccountPreset("tiktok.com", "TikTok", "https://www.tiktok.com/login", "https://www.tiktok.com/"),
            PlatformAccountPreset("reddit.com", "Reddit", "https://www.reddit.com/login/", "https://www.reddit.com/"),
            PlatformAccountPreset("pinterest.com", "Pinterest", "https://www.pinterest.com/login/", "https://www.pinterest.com/"),
            PlatformAccountPreset("vimeo.com", "Vimeo", "https://vimeo.com/log_in", "https://vimeo.com/"),
            PlatformAccountPreset("twitch.tv", "Twitch", "https://www.twitch.tv/login", "https://www.twitch.tv/"),
            PlatformAccountPreset("bilibili.com", "Bilibili", "https://passport.bilibili.com/login", "https://www.bilibili.com/"),
            PlatformAccountPreset("soundcloud.com", "SoundCloud", "https://soundcloud.com/signin", "https://soundcloud.com/"),
            PlatformAccountPreset("t.me", "Telegram", "https://web.telegram.org/", "https://t.me/"),
            PlatformAccountPreset(
                domain = "youtube.com",
                displayName = "YouTube",
                loginUrl = "https://accounts.google.com/",
                verifyUrl = "https://www.youtube.com/",
                supportsEmbeddedLogin = false
            )
        )

        override val knownSiteHosts: Set<String> = setOf(
            "drive.google.com", "docs.google.com",
            "dropbox.com", "dropboxusercontent.com",
            "imgur.com", "i.imgur.com",
            "reddit.com", "redd.it", "v.redd.it",
            "mediafire.com",
            "github.com", "raw.githubusercontent.com",
            "pbs.twimg.com", "video.twimg.com",
            "pinterest.com", "pin.it", "pinimg.com",
            "archive.org", "unsplash.com", "flickr.com",
            "giphy.com", "media.giphy.com",
            "soundcloud.com", "bandcamp.com",
            "sourceforge.net", "1drv.ms", "onedrive.live.com", "box.com"
        )

        override val skipHeadProbeHosts: Set<String> = setOf(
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

        override fun isShortPostLink(url: String): Boolean =
            TwitterResolver.isTwitterHost(url) && TwitterResolver.extractTweetId(url) != null

        override suspend fun resolveShortPostFallback(
            url: String,
            ctx: ResolverContext,
            ytdlpErrorReason: String
        ): InspectOutcome? {
            return if (ytdlpErrorReason.contains("No video could be found in this tweet", ignoreCase = true) ||
                TwitterResolver.isTwitterHost(url)
            ) {
                TwitterLinkResolver().resolve(url, ctx)
            } else null
        }

        override fun cookieAliasDomain(url: String): String =
            if (url.contains("pinimg.com", true)) "pinterest.com" else ""

        override fun preNormalizeUrl(rawUrl: String): String =
            FullYtDlpEngine.resolveInstagramUrl(rawUrl)

        override fun initEngine(ctx: Context) {
            FullYtDlpEngine.ensureInit(ctx)
        }

        override fun getEngineVersion(ctx: Context): String? =
            FullYtDlpEngine.getEngineVersion(ctx)

        override fun updateEngine(ctx: Context): String =
            FullYtDlpEngine.updateEngine(ctx)

        override fun inspect(
            ctx: Context,
            url: String,
            customHeaders: Map<String, String>,
            userAgentOverride: String?,
            forceSkipCookies: Boolean
        ): MediaInfo? = FullYtDlpEngine.inspect(
            ctx = ctx,
            url = url,
            customHeaders = customHeaders,
            userAgentOverride = userAgentOverride,
            forceSkipCookies = forceSkipCookies
        )

        override fun cancelInspect() {
            FullYtDlpEngine.cancelInspect()
        }

        override fun createStreamSession(
            ctx: Context,
            spec: DownloadSpec,
            listener: DownloadSession.Listener,
            isNetworkAvailable: () -> Boolean
        ): ActiveDownloadSession = FullDownloadSession(
            ctx = ctx,
            spec = spec,
            listener = listener,
            isNetworkAvailable = isNetworkAvailable
        )

        override suspend fun headlessSniff(
            ctx: Context,
            targetUrl: String,
            timeoutMs: Long,
            skipCookies: Boolean
        ): Pair<String, List<QualityOption>>? {
            val ghost = HeadlessGhostSniffer.sniff(
                ctx = ctx,
                targetUrl = targetUrl,
                timeoutMs = timeoutMs,
                skipCookies = skipCookies
            ) ?: return null
            if (ghost.items.isEmpty()) return null
            val options = ghost.items.mapIndexed { idx, item ->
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
            return ghost.pageTitle to options
        }

        override fun checkForAppUpdate(): UpdateCheckResult? =
            AppUpdater.checkForUpdate()
    }
}
