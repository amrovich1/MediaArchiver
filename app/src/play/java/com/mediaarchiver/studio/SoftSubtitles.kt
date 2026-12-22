package com.mediaarchiver.studio

import android.content.Context
import android.net.Uri

/** Selectable subtitle tracks need FFmpeg, which the Play build does not ship. */
object SoftSubtitles {
    const val AVAILABLE = false

    @Suppress("UNUSED_PARAMETER")
    suspend fun mux(ctx: Context, video: Uri, cues: List<Cue>, base: String): String = error("unavailable")
}
