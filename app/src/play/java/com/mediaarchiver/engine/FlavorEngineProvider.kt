package com.mediaarchiver.engine

import android.content.Context
import com.mediaarchiver.security.PlatformAccountPreset

object FlavorEngineProvider {

    val backend: FlavorEngineBackend = object : FlavorEngineBackend {
        override val resolvers: List<LinkResolver> = emptyList()

        override val supportedPlatforms: List<String> = listOf(
            "Direct HTTP / HTTPS",
            "FTP / FTPS / SFTP",
            "SMB / LAN Share",
            "WebDAV / Nextcloud",
            "Magnet / Torrent (Open)",
            "HLS / DASH (Open Streams)",
            "Google Drive",
            "Dropbox",
            "OneDrive",
            "Box",
            "MediaFire",
            "Imgur",
            "GitHub Releases",
            "SourceForge",
            "Archive.org",
            "Unsplash",
            "Flickr",
            "Giphy",
            "SoundCloud (CC)",
            "Bandcamp (Open)",
            "RSS / Podcast"
        )

        override val supportedCookieDomains: List<String> = listOf(
            "archive.org",
            "vimeo.com",
            "soundcloud.com",
            "github.com",
            "dropbox.com",
            "drive.google.com"
        )

        override val accountPresets: List<PlatformAccountPreset> = listOf(
            PlatformAccountPreset("archive.org", "Archive.org", "https://archive.org/account/login", "https://archive.org/"),
            PlatformAccountPreset("vimeo.com", "Vimeo", "https://vimeo.com/log_in", "https://vimeo.com/"),
            PlatformAccountPreset("soundcloud.com", "SoundCloud", "https://soundcloud.com/signin", "https://soundcloud.com/"),
            PlatformAccountPreset("github.com", "GitHub", "https://github.com/login", "https://github.com/"),
            PlatformAccountPreset("dropbox.com", "Dropbox", "https://www.dropbox.com/login", "https://www.dropbox.com/"),
            PlatformAccountPreset(
                domain = "drive.google.com",
                displayName = "Google Drive",
                loginUrl = "https://accounts.google.com/",
                verifyUrl = "https://drive.google.com/",
                supportsEmbeddedLogin = false
            )
        )

        override val knownSiteHosts: Set<String> = setOf(
            "drive.google.com", "docs.google.com",
            "dropbox.com", "dropboxusercontent.com",
            "imgur.com", "i.imgur.com",
            "mediafire.com",
            "github.com", "raw.githubusercontent.com",
            "archive.org", "unsplash.com", "flickr.com",
            "giphy.com", "media.giphy.com",
            "soundcloud.com", "bandcamp.com",
            "sourceforge.net", "1drv.ms", "onedrive.live.com", "box.com"
        )

        override val skipHeadProbeHosts: Set<String> = setOf(
            "archive.org", "unsplash.com", "flickr.com", "giphy.com",
            "soundcloud.com", "bandcamp.com", "sourceforge.net"
        )

        override fun isShortPostLink(url: String): Boolean = false

        override suspend fun resolveShortPostFallback(
            url: String,
            ctx: ResolverContext,
            ytdlpErrorReason: String
        ): InspectOutcome? = null

        override fun cookieAliasDomain(url: String): String = ""

        override fun preNormalizeUrl(rawUrl: String): String = rawUrl

        override fun initEngine(ctx: Context) {
            // Pure Kotlin direct, HLS/DASH, FTP, and Torrent engines need no Python/yt-dlp runtime init.
        }

        override fun getEngineVersion(ctx: Context): String? = null

        override fun updateEngine(ctx: Context): String = "Google Play Core Engine Active"

        override fun inspect(
            ctx: Context,
            url: String,
            customHeaders: Map<String, String>,
            userAgentOverride: String?,
            forceSkipCookies: Boolean
        ): MediaInfo? = null

        override fun cancelInspect() = Unit

        override fun createStreamSession(
            ctx: Context,
            spec: DownloadSpec,
            listener: DownloadSession.Listener,
            isNetworkAvailable: () -> Boolean
        ): ActiveDownloadSession = PlayStreamSession(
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
        ): Pair<String, List<QualityOption>>? = null

        override fun checkForAppUpdate(): UpdateCheckResult? = null
    }
}
