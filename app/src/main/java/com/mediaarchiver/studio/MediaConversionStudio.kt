package com.mediaarchiver.studio

import kotlinx.coroutines.ensureActive
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.engine.SavedMediaResult
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class StudioConversionPreset(
    val labelEn: String,
    val labelAr: String,
    val audioOnly: Boolean,
    val targetHeight: Int,
    val suffix: String,
    val scaleFactor: Float = 1f,
    val rotationDeg: Float = 0f,
    val removeAudio: Boolean = false
) {
    AUDIO_AAC("Extract Audio (M4A)", "استخراج صوت (M4A)", audioOnly = true, targetHeight = 0, suffix = "_audio.m4a"),
    COMPRESS_720P("Compress 720p MP4", "ضغط فيديو 720p MP4", audioOnly = false, targetHeight = 720, suffix = "_720p.mp4", scaleFactor = 0.75f),
    COMPRESS_480P("Compress 480p Compact", "ضغط اقتصادي 480p", audioOnly = false, targetHeight = 480, suffix = "_480p.mp4", scaleFactor = 0.5f),
    CONVERT_MP4("Convert to H.264 MP4", "تحويل إلى MP4 قياسي", audioOnly = false, targetHeight = 1080, suffix = "_h264.mp4", scaleFactor = 1f),
    MUTE_VIDEO("Remove Audio Track", "كتم وإزالة الصوت", audioOnly = false, targetHeight = 0, suffix = "_muted.mp4", scaleFactor = 1f, removeAudio = true),
    ROTATE_90("Rotate 90° Clockwise", "تدوير 90° مع عقارب الساعة", audioOnly = false, targetHeight = 0, suffix = "_rot90.mp4", scaleFactor = 1f, rotationDeg = 90f)
}

/**
 * On-device Media3 Transformer conversion engine (works identically on Play and Full flavors).
 */
object MediaConversionStudio {

    suspend fun probeDurationMs(ctx: Context, inputUri: Uri): Long = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(ctx, inputUri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun convertUri(
        ctx: Context,
        inputUri: Uri,
        baseName: String,
        preset: StudioConversionPreset,
        trimStartMs: Long = 0L,
        trimEndMs: Long = 0L,
        onProgress: (Float) -> Unit = {}
    ): SavedMediaResult {
        val safeBase = VeloUrlSecurity.sanitizeFileName(baseName).substringBeforeLast('.').ifBlank { "velo_media" }
        val tmpDir = File(ctx.cacheDir, "studio_conv").apply { mkdirs() }
        val outFile = File(tmpDir, "${safeBase}${preset.suffix}")
        if (outFile.exists()) outFile.delete()

        runTransformer(ctx, inputUri, outFile, preset, trimStartMs, trimEndMs, onProgress)

        val mime = if (preset.audioOnly) "audio/mp4" else "video/mp4"
        val saved = DirectDownloader.saveDirectToDownloads(
            ctx = ctx,
            sourceFile = outFile,
            mimeType = mime,
            preferredName = outFile.name,
            subfolder = "Converted",
            existsPolicy = FileExistsPolicy.AUTO_RENAME
        )
        runCatching { outFile.delete() }
        return saved
    }

    const val GIF_MAX_MS = 60_000L
    const val GIF_MAX_FRAMES = 900

    suspend fun trimUri(
        ctx: Context,
        inputUri: Uri,
        baseName: String,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit = {}
    ): SavedMediaResult {
        val safeBase = VeloUrlSecurity.sanitizeFileName(baseName).substringBeforeLast('.').ifBlank { "velo_clip" }
        val tmpDir = File(ctx.cacheDir, "studio_conv").apply { mkdirs() }
        val outFile = File(tmpDir, "${safeBase}_trim.mp4")
        if (outFile.exists()) outFile.delete()

        runTransformer(
            ctx = ctx,
            inputUri = inputUri,
            outputFile = outFile,
            preset = StudioConversionPreset.CONVERT_MP4,
            trimStartMs = startMs.coerceAtLeast(0L),
            trimEndMs = endMs.coerceAtLeast(startMs + 500L),
            onProgress = onProgress
        )

        val saved = DirectDownloader.saveDirectToDownloads(
            ctx = ctx,
            sourceFile = outFile,
            mimeType = "video/mp4",
            preferredName = outFile.name,
            subfolder = "Converted",
            existsPolicy = FileExistsPolicy.AUTO_RENAME
        )
        runCatching { outFile.delete() }
        return saved
    }

    /**
     * Extracts real video frames via MediaMetadataRetriever and writes a valid animated GIF89a.
     */
    suspend fun exportAnimatedGif(
        ctx: Context,
        inputUri: Uri,
        baseName: String,
        startMs: Long,
        durationMs: Long,
        fps: Int = 6,
        maxWidth: Int = 320,
        colors: Int = 256,
        onProgress: (Float) -> Unit = {}
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        val safeBase = VeloUrlSecurity.sanitizeFileName(baseName).substringBeforeLast('.').ifBlank { "velo_gif" }
        val tmpDir = File(ctx.cacheDir, "studio_conv").apply { mkdirs() }
        val outFile = File(tmpDir, "${safeBase}.gif")
        if (outFile.exists()) outFile.delete()

        val duration = durationMs.coerceIn(500L, GIF_MAX_MS)
        val rate = fps.coerceIn(1, 30)
        val frameCount = (duration * rate / 1000L).toInt().coerceIn(2, GIF_MAX_FRAMES)
        val stepUs = duration * 1000L / frameCount

        val retriever = MediaMetadataRetriever()
        var width = 0
        var height = 0
        // Frames are decoded one at a time, so long clips don't run out of memory.
        fun frame(index: Int): Bitmap? {
            val timeUs = startMs.coerceAtLeast(0L) * 1000L + index * stepUs
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST) ?: return null
            if (width == 0) {
                width = minOf(maxWidth, raw.width).coerceAtLeast(64)
                height = (raw.height * width / raw.width).coerceAtLeast(2)
            }
            val scaled = Bitmap.createScaledBitmap(raw, width, height, true)
            if (scaled !== raw) raw.recycle()
            return scaled
        }
        try {
            retriever.setDataSource(ctx, inputUri)
            val samples = (0 until 8).mapNotNull { frame(it * frameCount / 8) }
            if (samples.isEmpty()) throw IllegalStateException("No video frames could be decoded from this file")
            FileOutputStream(outFile).buffered().use { out ->
                val gif = StreamingGifEncoder(out, width, height, samples, colors)
                samples.forEach { it.recycle() }
                for (i in 0 until frameCount) {
                    ensureActive()
                    val bitmap = frame(i) ?: continue
                    // Rounding per frame keeps the total playback time accurate.
                    val delay = ((i + 1) * duration / frameCount / 10 - i * duration / frameCount / 10).toInt()
                    gif.add(bitmap, delay.coerceAtLeast(2))
                    bitmap.recycle()
                    onProgress((i + 1f) / frameCount)
                }
                gif.finish()
            }
        } finally {
            runCatching { retriever.release() }
        }

        val saved = DirectDownloader.saveDirectToDownloads(
            ctx = ctx,
            sourceFile = outFile,
            mimeType = "image/gif",
            preferredName = outFile.name,
            subfolder = "Converted",
            existsPolicy = FileExistsPolicy.AUTO_RENAME
        )
        runCatching { outFile.delete() }
        onProgress(1f)
        saved
    }

    /**
     * Converts an .srt or .vtt subtitle file cleanly between SRT and WebVTT formats.
     */
    suspend fun convertSubtitleFile(
        ctx: Context,
        inputUri: Uri,
        baseName: String,
        toVtt: Boolean
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        val rawText = ctx.contentResolver.openInputStream(inputUri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
            ?: throw IllegalStateException("Unable to read subtitle file")
        val converted = if (toVtt) {
            val body = rawText.replace(Regex("(\\d{2}:\\d{2}:\\d{2}),(\\d{3})"), "$1.$2").trim()
            if (body.startsWith("WEBVTT")) body else "WEBVTT\n\n$body\n"
        } else {
            val stripped = rawText.removePrefix("\uFEFF").replace(Regex("^WEBVTT.*\\R+", RegexOption.IGNORE_CASE), "")
            stripped.replace(Regex("(\\d{2}:\\d{2}:\\d{2})\\.(\\d{3})"), "$1,$2").trim() + "\n"
        }
        val safeBase = VeloUrlSecurity.sanitizeFileName(baseName).substringBeforeLast('.').ifBlank { "velo_subs" }
        val ext = if (toVtt) "vtt" else "srt"
        val mime = if (toVtt) "text/vtt" else "application/x-subrip"
        val tmpDir = File(ctx.cacheDir, "studio_conv").apply { mkdirs() }
        val outFile = File(tmpDir, "${safeBase}_converted.$ext")
        outFile.writeText(converted, Charsets.UTF_8)
        val saved = DirectDownloader.saveDirectToDownloads(
            ctx = ctx,
            sourceFile = outFile,
            mimeType = mime,
            preferredName = outFile.name,
            subfolder = "Converted",
            existsPolicy = FileExistsPolicy.AUTO_RENAME
        )
        runCatching { outFile.delete() }
        saved
    }

    private suspend fun runTransformer(
        ctx: Context,
        inputUri: Uri,
        outputFile: File,
        preset: StudioConversionPreset,
        trimStartMs: Long,
        trimEndMs: Long,
        onProgress: (Float) -> Unit
    ) = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val mediaItemBuilder = MediaItem.Builder().setUri(inputUri)
            if (trimEndMs > trimStartMs && trimEndMs > 0L) {
                mediaItemBuilder.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(trimEndMs)
                        .build()
                )
            }
            val mediaItem = mediaItemBuilder.build()
            val editedBuilder = EditedMediaItem.Builder(mediaItem)
            if (preset.audioOnly) {
                editedBuilder.setRemoveVideo(true)
            } else {
                if (preset.removeAudio) editedBuilder.setRemoveAudio(true)
                if (preset.scaleFactor != 1f || preset.rotationDeg != 0f) {
                    val videoFx = ScaleAndRotateTransformation.Builder()
                        .setScale(preset.scaleFactor, preset.scaleFactor)
                        .setRotationDegrees(preset.rotationDeg)
                        .build()
                    editedBuilder.setEffects(Effects(emptyList(), listOf(videoFx)))
                }
            }

            val transformerBuilder = Transformer.Builder(ctx)
            if (preset.audioOnly) {
                transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            } else {
                transformerBuilder.setVideoMimeType(MimeTypes.VIDEO_H264)
                if (!preset.removeAudio) {
                    transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
                }
            }

            lateinit var transformer: Transformer
            val progressHolder = ProgressHolder()
            val pollRunnable = object : Runnable {
                override fun run() {
                    if (!cont.isActive) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onProgress((progressHolder.progress / 100f).coerceIn(0f, 0.99f))
                    }
                    if (cont.isActive) {
                        mainHandler.postDelayed(this, 350L)
                    }
                }
            }

            transformerBuilder.addListener(object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    mainHandler.removeCallbacks(pollRunnable)
                    onProgress(1f)
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException
                ) {
                    mainHandler.removeCallbacks(pollRunnable)
                    if (cont.isActive) cont.resumeWithException(exportException)
                }
            })

            transformer = transformerBuilder.build()
            transformer.start(editedBuilder.build(), outputFile.absolutePath)
            mainHandler.postDelayed(pollRunnable, 300L)

            cont.invokeOnCancellation {
                mainHandler.post {
                    mainHandler.removeCallbacks(pollRunnable)
                    runCatching { transformer.cancel() }
                }
            }
        }
    }
}

/**
 * Pure-Kotlin compact animated GIF89a writer using a fixed 6-6-6 RGB palette (216 colors)
 * and uncompressed/simple LZW blocks so exported GIFs open universally on Android & web.
 */
