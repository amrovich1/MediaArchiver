package com.mediaarchiver.studio

import android.content.Context
import android.net.Uri
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.FFmpegStreamDownloader
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Adds a selectable subtitle track without re-encoding (FFmpeg, Full only). */
object SoftSubtitles {
    const val AVAILABLE = true

    suspend fun mux(ctx: Context, video: Uri, cues: List<Cue>, base: String): String = withContext(Dispatchers.IO) {
        val ffmpeg = FFmpegStreamDownloader.resolveFFmpegBinary(ctx) ?: error("FFmpeg missing")
        val dir = File(ctx.cacheDir, "soft_subs").apply { mkdirs() }
        try {
            val mp4 = ctx.contentResolver.getType(video) == "video/mp4"
            val input = File(dir, "in.bin")
            (ctx.contentResolver.openInputStream(video) ?: error("unreadable")).use { source ->
                input.outputStream().use { source.copyTo(it) }
            }
            val subs = File(dir, "in.srt").apply { writeText(SubtitleKit.write(cues, "srt")) }
            val ext = if (mp4) "mp4" else "mkv"
            val out = File(dir, VeloUrlSecurity.sanitizeFileName("${base}_subtitled.$ext"))
            val builder = ProcessBuilder(
                ffmpeg.absolutePath, "-y", "-i", input.path, "-i", subs.path,
                "-map", "0:v", "-map", "0:a?", "-map", "1:0",
                "-c", "copy", "-c:s", if (mp4) "mov_text" else "srt", out.path
            ).redirectErrorStream(true)
            builder.environment()["LD_LIBRARY_PATH"] = listOf(
                File(ctx.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib").absolutePath,
                File(ctx.filesDir, "youtubedl-android/packages/ffmpeg/usr/lib").absolutePath,
                ctx.applicationInfo.nativeLibraryDir
            ).joinToString(":")
            val process = builder.start()
            process.inputStream.bufferedReader().forEachLine { }
            check(process.waitFor() == 0 && out.length() > 0L) { "mux failed" }
            DirectDownloader.saveDirectToDownloads(
                ctx, out, if (mp4) "video/mp4" else "video/x-matroska", out.name, "Subtitles", FileExistsPolicy.AUTO_RENAME
            )
            out.name
        } finally {
            dir.deleteRecursively()
        }
    }
}
