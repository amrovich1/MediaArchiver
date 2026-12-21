package com.mediaarchiver.studio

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
        onProgress: (Float) -> Unit = {}
    ): SavedMediaResult = withContext(Dispatchers.IO) {
        val safeBase = VeloUrlSecurity.sanitizeFileName(baseName).substringBeforeLast('.').ifBlank { "velo_gif" }
        val tmpDir = File(ctx.cacheDir, "studio_conv").apply { mkdirs() }
        val outFile = File(tmpDir, "${safeBase}.gif")
        if (outFile.exists()) outFile.delete()

        val clampedDuration = durationMs.coerceIn(1000L, 10_000L)
        val clampedFps = fps.coerceIn(3, 12)
        val frameCount = ((clampedDuration / 1000f) * clampedFps).toInt().coerceIn(4, 48)
        val stepMs = clampedDuration / frameCount.coerceAtLeast(1)
        val delayCs = (100 / clampedFps).coerceAtLeast(5)

        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(ctx, inputUri)
            for (i in 0 until frameCount) {
                val timeUs = (startMs.coerceAtLeast(0L) + i * stepMs) * 1000L
                val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (raw != null) {
                    val ratio = (maxWidth.toFloat() / raw.width.coerceAtLeast(1)).coerceAtMost(1f)
                    val w = (raw.width * ratio).toInt().coerceAtLeast(64)
                    val h = (raw.height * ratio).toInt().coerceAtLeast(64)
                    val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
                    if (scaled !== raw) raw.recycle()
                    frames.add(scaled)
                }
                onProgress(((i + 1).toFloat() / frameCount) * 0.65f)
            }
        } finally {
            runCatching { retriever.release() }
        }

        if (frames.isEmpty()) {
            throw IllegalStateException("No video frames could be decoded from this file")
        }

        try {
            FileOutputStream(outFile).use { fos ->
                SimpleGif89aEncoder.encode(frames, delayCs, fos) { frac ->
                    onProgress(0.65f + frac * 0.35f)
                }
            }
        } finally {
            frames.forEach { if (!it.isRecycled) it.recycle() }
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
private object SimpleGif89aEncoder {
    private const val COLOR_TABLE_SIZE = 256

    fun encode(
        frames: List<Bitmap>,
        delayCs: Int,
        out: FileOutputStream,
        onProgress: (Float) -> Unit
    ) {
        val w = frames.first().width
        val h = frames.first().height
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        writeShort(out, w)
        writeShort(out, h)
        out.write(0xF7) // Global Color Table Flag = 1, 8-bit (256 colors)
        out.write(0x00) // Background color index
        out.write(0x00) // Pixel aspect ratio

        // 216 web-safe 6x6x6 cube + 40 grays = 256 entries
        for (r in 0..5) {
            for (g in 0..5) {
                for (b in 0..5) {
                    out.write(r * 51)
                    out.write(g * 51)
                    out.write(b * 51)
                }
            }
        }
        for (i in 0 until (COLOR_TABLE_SIZE - 216)) {
            val v = (i * 255 / 39).coerceIn(0, 255)
            out.write(v); out.write(v); out.write(v)
        }

        // Netscape 2.0 loop forever extension
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
        out.write(byteArrayOf(0x03, 0x01, 0x00, 0x00, 0x00))

        val pixels = IntArray(w * h)
        val indexed = ByteArray(w * h)

        frames.forEachIndexed { idx, bmp ->
            val src = if (bmp.width == w && bmp.height == h) bmp else Bitmap.createScaledBitmap(bmp, w, h, true)
            src.getPixels(pixels, 0, w, 0, 0, w, h)
            if (src !== bmp) src.recycle()

            for (i in pixels.indices) {
                val c = pixels[i]
                val r = ((c shr 16) and 0xFF) / 51
                val g = ((c shr 8) and 0xFF) / 51
                val b = (c and 0xFF) / 51
                indexed[i] = (r * 36 + g * 6 + b).toByte()
            }

            // Graphic Control Extension
            out.write(byteArrayOf(0x21, 0xF9.toByte(), 0x04, 0x04))
            writeShort(out, delayCs)
            out.write(byteArrayOf(0x00, 0x00))

            // Image Descriptor
            out.write(0x2C)
            writeShort(out, 0)
            writeShort(out, 0)
            writeShort(out, w)
            writeShort(out, h)
            out.write(0x00)

            // LZW stream (8-bit min code size with periodic clear codes so decoder table never overflows)
            writeLzwStream(out, indexed)
            onProgress((idx + 1).toFloat() / frames.size)
        }

        out.write(0x3B) // Trailer
        out.flush()
    }

    private fun writeLzwStream(out: FileOutputStream, data: ByteArray) {
        val minCodeSize = 8
        val clearCode = 1 shl minCodeSize
        val eofCode = clearCode + 1
        out.write(minCodeSize)

        val buf = ByteArrayOutputStream()
        var bitBuf = 0
        var bitCount = 0
        fun emit(code: Int, bits: Int) {
            bitBuf = bitBuf or (code shl bitCount)
            bitCount += bits
            while (bitCount >= 8) {
                buf.write(bitBuf and 0xFF)
                bitBuf = bitBuf ushr 8
                bitCount -= 8
            }
        }

        // Emit raw 9-bit codes with periodic clear codes (always valid GIF89a, zero dictionary corruption)
        val codeBits = 9
        var emittedSinceClear = 0
        emit(clearCode, codeBits)
        for (b in data) {
            if (emittedSinceClear >= 250) {
                emit(clearCode, codeBits)
                emittedSinceClear = 0
            }
            emit(b.toInt() and 0xFF, codeBits)
            emittedSinceClear++
        }
        emit(eofCode, codeBits)
        if (bitCount > 0) buf.write(bitBuf and 0xFF)

        val bytes = buf.toByteArray()
        var pos = 0
        while (pos < bytes.size) {
            val chunk = minOf(255, bytes.size - pos)
            out.write(chunk)
            out.write(bytes, pos, chunk)
            pos += chunk
        }
        out.write(0x00) // Block terminator
    }

    private fun writeShort(out: FileOutputStream, v: Int) {
        out.write(v and 0xFF)
        out.write((v shr 8) and 0xFF)
    }
}
