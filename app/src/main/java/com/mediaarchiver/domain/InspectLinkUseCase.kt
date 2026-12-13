package com.mediaarchiver.domain

import android.content.Context
import com.mediaarchiver.data.prefs.RecentCaptureLink
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.engine.MediaInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InspectLinkUseCase(
    private val context: Context,
    private val settingsStore: SettingsDataStore
) {
    suspend operator fun invoke(url: String): Result<MediaInfo> = withContext(Dispatchers.IO) {
        val result = runCatching { Downloader.inspect(context, url) }
        result.getOrNull()?.let { info ->
            settingsStore.addRecentLink(
                RecentCaptureLink(
                    url = url,
                    title = info.title.ifBlank { url },
                    platform = info.platform,
                    thumbnailUrl = info.thumbnailUrl,
                    durationSec = info.durationSec
                )
            )
        }
        result
    }

    fun cancelOngoing() {
        Downloader.cancelInspect()
    }
}
