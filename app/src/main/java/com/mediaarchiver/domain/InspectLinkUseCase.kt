package com.mediaarchiver.domain

import android.content.Context
import com.mediaarchiver.data.prefs.RecentCaptureLink
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.InspectOutcome
import com.mediaarchiver.engine.PageMediaScraper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InspectLinkUseCase(
    private val context: Context,
    private val settingsStore: SettingsDataStore
) {
    suspend operator fun invoke(
        url: String,
        customHeaders: Map<String, String> = emptyMap(),
        skipCookies: Boolean = false,
        bypassCache: Boolean = false,
        onEarlyMeta: ((com.mediaarchiver.engine.EarlyInspectMeta) -> Unit)? = null
    ): Result<InspectOutcome> = withContext(Dispatchers.IO) {
        val result = runCatching {
            com.mediaarchiver.engine.LinkRouter.inspect(
                ctx = context,
                rawUrl = url,
                customHeaders = customHeaders,
                skipCookies = skipCookies,
                bypassCache = bypassCache,
                onEarlyMeta = onEarlyMeta
            )
        }
        result.getOrNull()?.let { outcome ->
            val recent = when (outcome) {
                is InspectOutcome.YtDlpMedia -> RecentCaptureLink(
                    url = url,
                    title = outcome.info.title.ifBlank { url },
                    platform = outcome.info.platform,
                    thumbnailUrl = outcome.info.thumbnailUrl,
                    durationSec = outcome.info.durationSec
                )
                is InspectOutcome.DirectFile -> RecentCaptureLink(
                    url = url,
                    title = outcome.file.fileName.ifBlank { url },
                    platform = outcome.file.platform,
                    thumbnailUrl = if (outcome.file.mimeType.startsWith("image/", ignoreCase = true)) {
                        outcome.file.finalUrl.ifBlank { outcome.file.url }
                    } else "",
                    durationSec = 0
                )
                is InspectOutcome.PageMedia -> RecentCaptureLink(
                    url = url,
                    title = outcome.page.pageTitle.ifBlank { url },
                    platform = outcome.page.platform,
                    thumbnailUrl = outcome.page.items.firstOrNull { it.isImage && !it.isSmallIcon }?.previewUrl.orEmpty(),
                    durationSec = 0
                )
                is InspectOutcome.TorrentMedia -> RecentCaptureLink(
                    url = url,
                    title = outcome.torrent.name.ifBlank { url },
                    platform = "Torrent",
                    thumbnailUrl = "",
                    durationSec = 0
                )
            }
            settingsStore.addRecentLink(recent)
        }
        result
    }

    fun cancelOngoing() {
        Downloader.cancelInspect()
    }
}
