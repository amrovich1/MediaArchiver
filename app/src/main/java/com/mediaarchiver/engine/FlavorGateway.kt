package com.mediaarchiver.engine

import android.content.Context
import com.mediaarchiver.security.PlatformAccountPreset

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class UpdateAvailable(
        val currentVersion: String,
        val latestVersion: String,
        val releaseNotes: String,
        val downloadUrl: String
    ) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

interface FlavorEngineBackend {
    val resolvers: List<LinkResolver>
    val supportedPlatforms: List<String>
    val supportedCookieDomains: List<String>
    val accountPresets: List<PlatformAccountPreset>
    val knownSiteHosts: Set<String>
    val skipHeadProbeHosts: Set<String>

    fun isShortPostLink(url: String): Boolean
    suspend fun resolveShortPostFallback(url: String, ctx: ResolverContext, ytdlpErrorReason: String): InspectOutcome?
    fun cookieAliasDomain(url: String): String
    fun preNormalizeUrl(rawUrl: String): String

    fun initEngine(ctx: Context)
    fun getEngineVersion(ctx: Context): String?
    fun updateEngine(ctx: Context): String

    fun inspect(
        ctx: Context,
        url: String,
        customHeaders: Map<String, String> = emptyMap(),
        userAgentOverride: String? = null,
        forceSkipCookies: Boolean = false
    ): MediaInfo?

    fun cancelInspect()

    fun createStreamSession(
        ctx: Context,
        spec: DownloadSpec,
        listener: DownloadSession.Listener,
        isNetworkAvailable: () -> Boolean
    ): ActiveDownloadSession

    suspend fun headlessSniff(
        ctx: Context,
        targetUrl: String,
        timeoutMs: Long = 12_000L,
        skipCookies: Boolean = false
    ): Pair<String, List<QualityOption>>?

    fun checkForAppUpdate(): UpdateCheckResult?
}
