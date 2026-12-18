package com.mediaarchiver.studio

import android.content.Context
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
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class StudioConversionPreset(
    val labelEn: String,
    val labelAr: String,
    val audioOnly: Boolean,
    val targetHeight: Int,
    val suffix: String
) {
    AUDIO_AAC("Extract Audio (M4A)", "استخراج صوت (M4A)", audioOnly = true, targetHeight = 0, suffix = "_audio.m4a"),
    COMPRESS_720P("Compress 720p MP4", "ضغط فيديو 720p MP4", audioOnly = false, targetHeight = 720, suffix = "_720p.mp4"),
    COMPRESS_480P("Compress 480p Compact", "ضغط اقتصادي 480p", audioOnly = false, targetHeight = 480, suffix = "_480p.mp4")
}

/**
 * On-device Media3 Transformer conversion engine (works identically on Play and Full flavors).
 */
object MediaConversionStudio {

    suspend fun convertUri(
        ctx: Context,
        inputUri: Uri,
        baseName: String,
        preset: StudioConversionPreset,
        onProgress: (Float) -> Unit = {}
    ): SavedMediaResult {
        val safeBase = VeloUrlSecurity.sanitizeFileName(baseName).substringBeforeLast('.').ifBlank { "velo_media" }
        val tmpDir = File(ctx.cacheDir, "studio_conv").apply { mkdirs() }
        val outFile = File(tmpDir, "${safeBase}${preset.suffix}")
        if (outFile.exists()) outFile.delete()

        runTransformer(ctx, inputUri, outFile, preset, onProgress)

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

    private suspend fun runTransformer(
        ctx: Context,
        inputUri: Uri,
        outputFile: File,
        preset: StudioConversionPreset,
        onProgress: (Float) -> Unit
    ) = suspendCancellableCoroutine { cont ->
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            val mediaItem = MediaItem.fromUri(inputUri)
            val editedBuilder = EditedMediaItem.Builder(mediaItem)
            if (preset.audioOnly) {
                editedBuilder.setRemoveVideo(true)
            } else {
                val scaleFactor = if (preset.targetHeight <= 480) 0.5f else 0.75f
                val videoFx = ScaleAndRotateTransformation.Builder()
                    .setScale(scaleFactor, scaleFactor)
                    .build()
                editedBuilder.setEffects(Effects(emptyList(), listOf(videoFx)))
            }

            val transformerBuilder = Transformer.Builder(ctx)
            if (preset.audioOnly) {
                transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
            } else {
                transformerBuilder.setVideoMimeType(MimeTypes.VIDEO_H264)
                transformerBuilder.setAudioMimeType(MimeTypes.AUDIO_AAC)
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
