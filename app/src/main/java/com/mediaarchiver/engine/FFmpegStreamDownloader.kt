package com.mediaarchiver.engine

import android.content.Context
import com.mediaarchiver.security.VeloUrlSecurity
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.concurrent.atomic.AtomicReference

/**
 * Downloads HLS (.m3u8) / DASH (.mpd) streams directly via bundled FFmpeg (-c copy, no re-encoding),
 * supporting Pause/Cancel, CRLF HTTP headers, and time-based progress reporting.
 */
object FFmpegStreamDownloader {

    private val durationRegex = Regex("""Duration:\s*(\d{2}):(\d{2}):(\d{2})\.(\d{2})""")
    private val timeRegex = Regex("""time=(\d{2}):(\d{2}):(\d{2})\.(\d{2})""")
    private val sizeKbRegex = Regex("""size=\s*(\d+)\s*kB""", RegexOption.IGNORE_CASE)

    fun resolveFFmpegBinary(ctx: Context): File? {
        Downloader.ensureInit(ctx)
        val candidates = listOf(
            File(ctx.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffmpeg"),
            File(ctx.filesDir, "youtubedl-android/packages/ffmpeg/usr/bin/ffmpeg"),
            File(ctx.applicationInfo.nativeLibraryDir, "libffmpeg.so")
        )
        return candidates.firstOrNull { it.exists() && it.canExecute() }
            ?: candidates.firstOrNull { it.exists() }
    }

    fun downloadCopy(
        ctx: Context,
        streamUrl: String,
        destFile: File,
        userAgent: String,
        refererUrl: String,
        cookieHeader: String = "",
        customHeaders: Map<String, String> = emptyMap(),
        audioOnly: Boolean = false,
        clipStartSec: Int = -1,
        clipEndSec: Int = -1,
        processHolder: AtomicReference<Process?>? = null,
        isCancelled: () -> Boolean = { false },
        onStatus: (String) -> Unit = {},
        onProgress: (ProgressUpdate) -> Unit = {}
    ): Result<File> {
        val ffmpeg = resolveFFmpegBinary(ctx)
            ?: return Result.failure(IllegalStateException("FFmpeg binary not available"))

        destFile.parentFile?.mkdirs()

        val firstAttempt = executeSinglePass(
            ctx = ctx,
            ffmpeg = ffmpeg,
            streamUrl = streamUrl,
            destFile = destFile,
            userAgent = userAgent,
            refererUrl = refererUrl,
            cookieHeader = cookieHeader,
            customHeaders = customHeaders,
            audioOnly = audioOnly,
            clipStartSec = clipStartSec,
            clipEndSec = clipEndSec,
            useAdtsFilter = !audioOnly && destFile.extension.equals("mp4", ignoreCase = true) &&
                streamUrl.contains(".m3u8", ignoreCase = true),
            processHolder = processHolder,
            isCancelled = isCancelled,
            onStatus = onStatus,
            onProgress = onProgress
        )

        if (firstAttempt.isSuccess || isCancelled()) {
            return firstAttempt
        }

        // Fallback retry without -bsf:a aac_adtstoasc for non-ADTS streams (e.g. Opus/MP3/already MP4)
        val firstErr = firstAttempt.exceptionOrNull()?.message.orEmpty()
        if (!audioOnly && destFile.extension.equals("mp4", ignoreCase = true) &&
            streamUrl.contains(".m3u8", ignoreCase = true) &&
            (firstErr.contains("aac_adtstoasc", true) || firstErr.contains("bitstream filter", true))
        ) {
            runCatching { destFile.delete() }
            return executeSinglePass(
                ctx = ctx,
                ffmpeg = ffmpeg,
                streamUrl = streamUrl,
                destFile = destFile,
                userAgent = userAgent,
                refererUrl = refererUrl,
                cookieHeader = cookieHeader,
                customHeaders = customHeaders,
                audioOnly = false,
                clipStartSec = clipStartSec,
                clipEndSec = clipEndSec,
                useAdtsFilter = false,
                processHolder = processHolder,
                isCancelled = isCancelled,
                onStatus = onStatus,
                onProgress = onProgress
            )
        }
        return firstAttempt
    }

    private fun executeSinglePass(
        ctx: Context,
        ffmpeg: File,
        streamUrl: String,
        destFile: File,
        userAgent: String,
        refererUrl: String,
        cookieHeader: String,
        customHeaders: Map<String, String>,
        audioOnly: Boolean,
        clipStartSec: Int,
        clipEndSec: Int,
        useAdtsFilter: Boolean,
        processHolder: AtomicReference<Process?>?,
        isCancelled: () -> Boolean,
        onStatus: (String) -> Unit,
        onProgress: (ProgressUpdate) -> Unit
    ): Result<File> {
        val cmd = ArrayList<String>()
        cmd.add(ffmpeg.absolutePath)
        cmd.add("-y")
        cmd.add("-nostdin")
        cmd.add("-loglevel")
        cmd.add("info")

        val effectiveUa = userAgent.ifBlank { DirectDownloader.DESKTOP_UA }
        cmd.add("-user_agent")
        cmd.add(effectiveUa)

        val headerLines = buildString {
            val seen = HashSet<String>()
            fun addHdr(k: String, v: String) {
                val cleanK = k.trim()
                val cleanV = v.trim()
                if (cleanK.isBlank() || cleanV.isBlank()) return
                val lower = cleanK.lowercase()
                if (lower == "user-agent" || !seen.add(lower)) return
                append(cleanK).append(": ").append(cleanV).append("\r\n")
            }
            if (refererUrl.isNotBlank()) addHdr("Referer", refererUrl)
            if (cookieHeader.isNotBlank()) addHdr("Cookie", cookieHeader)
            customHeaders.forEach { (k, v) -> addHdr(k, v) }
        }
        if (headerLines.isNotBlank()) {
            cmd.add("-headers")
            cmd.add(headerLines)
        }

        if (clipStartSec >= 0 && clipEndSec > clipStartSec) {
            cmd.add("-ss")
            cmd.add(clipStartSec.toString())
            cmd.add("-t")
            cmd.add((clipEndSec - clipStartSec).toString())
        }

        cmd.add("-i")
        cmd.add(streamUrl)
        cmd.add("-c")
        cmd.add("copy")

        if (useAdtsFilter) {
            cmd.add("-bsf:a")
            cmd.add("aac_adtstoasc")
        }
        if (!audioOnly && destFile.extension.equals("mp4", ignoreCase = true)) {
            cmd.add("-movflags")
            cmd.add("+faststart")
        }
        cmd.add(destFile.absolutePath)

        onStatus("جاري التحميل (FFmpeg Copy)…")

        val pb = ProcessBuilder(cmd).redirectErrorStream(true)
        val env = pb.environment()
        val libPaths = listOf(
            File(ctx.noBackupFilesDir, "youtubedl-android/packages/ffmpeg/usr/lib").absolutePath,
            File(ctx.filesDir, "youtubedl-android/packages/ffmpeg/usr/lib").absolutePath,
            ctx.applicationInfo.nativeLibraryDir
        ).filter { it.isNotBlank() }
        val existingLd = env["LD_LIBRARY_PATH"].orEmpty()
        env["LD_LIBRARY_PATH"] = if (existingLd.isNotBlank()) {
            "${libPaths.joinToString(":")}:$existingLd"
        } else {
            libPaths.joinToString(":")
        }

        val proc = try {
            pb.start()
        } catch (t: Throwable) {
            return Result.failure(t)
        }
        processHolder?.set(proc)

        val logTail = ArrayDeque<String>(24)
        var durationMs = 0L

        try {
            BufferedReader(InputStreamReader(proc.inputStream)).use { reader ->
                while (true) {
                    if (isCancelled()) {
                        runCatching { proc.destroyForcibly() }
                        return Result.failure(DownloadCancelledException())
                    }
                    val rawLine = reader.readLine() ?: break
                    val cleanLine = VeloUrlSecurity.redactCookiesAndSecrets(rawLine.trim())
                    if (cleanLine.isNotEmpty()) {
                        if (logTail.size >= 20) logTail.removeFirst()
                        logTail.addLast(cleanLine)
                    }

                    if (durationMs <= 0L) {
                        durationRegex.find(rawLine)?.let { m ->
                            durationMs = parseHmsToMs(m)
                        }
                    }

                    val timeMatch = timeRegex.find(rawLine)
                    val sizeKb = sizeKbRegex.find(rawLine)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                    if (timeMatch != null) {
                        val currentMs = parseHmsToMs(timeMatch)
                        val frac = if (durationMs > 0L) {
                            (currentMs.toDouble() / durationMs.toDouble()).toFloat().coerceIn(0f, 0.99f)
                        } else {
                            0f
                        }
                        val bytes = sizeKb * 1024L
                        onProgress(
                            ProgressUpdate(
                                fraction = frac,
                                downloadedBytes = bytes,
                                totalBytes = if (frac > 0.05f && bytes > 0L) (bytes / frac).toLong() else 0L,
                                speedText = "",
                                etaText = ""
                            )
                        )
                    }
                }
            }

            val exitCode = proc.waitFor()
            if (isCancelled()) {
                return Result.failure(DownloadCancelledException())
            }
            if (exitCode == 0 && destFile.exists() && destFile.length() > 1024L) {
                onProgress(
                    ProgressUpdate(
                        fraction = 1f,
                        downloadedBytes = destFile.length(),
                        totalBytes = destFile.length(),
                        speedText = "",
                        etaText = ""
                    )
                )
                return Result.success(destFile)
            }
            val msg = logTail.lastOrNull { it.contains("error", true) || it.contains("403", true) || it.contains("invalid", true) }
                ?: logTail.lastOrNull()
                ?: "FFmpeg exited with code $exitCode"
            return Result.failure(DownloadFailedException(msg))
        } catch (t: Throwable) {
            return Result.failure(t)
        } finally {
            processHolder?.compareAndSet(proc, null)
            runCatching { proc.destroyForcibly() }
        }
    }

    private fun parseHmsToMs(m: MatchResult): Long {
        val h = m.groupValues[1].toLongOrNull() ?: 0L
        val min = m.groupValues[2].toLongOrNull() ?: 0L
        val s = m.groupValues[3].toLongOrNull() ?: 0L
        val cs = m.groupValues[4].toLongOrNull() ?: 0L
        return ((h * 3600L + min * 60L + s) * 1000L) + (cs * 10L)
    }
}
