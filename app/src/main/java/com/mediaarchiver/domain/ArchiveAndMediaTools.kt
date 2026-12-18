package com.mediaarchiver.domain

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.os.Build
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.prefs.UserPreferences
import com.mediaarchiver.engine.DeviceMemoryProfiler
import com.mediaarchiver.security.VeloUrlSecurity
import org.apache.commons.compress.archivers.ArchiveEntry
import org.apache.commons.compress.archivers.ArchiveInputStream
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class UnpackSummary(
    val filesExtracted: Int,
    val totalBytesExtracted: Long,
    val outputDir: File
)

/**
 * Archive unpacking (.zip, .tar, .tar.gz/.tgz, .tar.xz/.txz, .7z) with Zip-Slip path traversal protection.
 */
object ArchiveUnpacker {

    fun unpack(archiveFile: File, targetDir: File): UnpackSummary {
        require(archiveFile.exists() && archiveFile.isFile) { "Archive file not found" }
        targetDir.mkdirs()
        val canonicalRoot = targetDir.canonicalPath + File.separator
        val nameLower = archiveFile.name.lowercase(Locale.US)

        var count = 0
        var totalBytes = 0L

        if (nameLower.endsWith(".7z")) {
            SevenZFile.builder().setFile(archiveFile).get().use { sevenZ ->
                var entry = sevenZ.nextEntry
                val buf = ByteArray(64 * 1024)
                while (entry != null) {
                    val out = resolveSafeOutput(targetDir, canonicalRoot, entry.name)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos ->
                            var read = sevenZ.read(buf)
                            while (read > 0) {
                                fos.write(buf, 0, read)
                                totalBytes += read
                                read = sevenZ.read(buf)
                            }
                        }
                        count++
                    }
                    entry = sevenZ.nextEntry
                }
            }
            return UnpackSummary(count, totalBytes, targetDir)
        }

        BufferedInputStream(FileInputStream(archiveFile)).use { rawIn ->
            val stream: ArchiveInputStream<out ArchiveEntry> = when {
                nameLower.endsWith(".tar.gz") || nameLower.endsWith(".tgz") ->
                    TarArchiveInputStream(GzipCompressorInputStream(rawIn))
                nameLower.endsWith(".tar.xz") || nameLower.endsWith(".txz") ->
                    TarArchiveInputStream(XZCompressorInputStream(rawIn))
                nameLower.endsWith(".tar") ->
                    TarArchiveInputStream(rawIn)
                else ->
                    ZipArchiveInputStream(rawIn)
            }
            stream.use { archiveIn ->
                var entry: ArchiveEntry? = archiveIn.nextEntry
                val buf = ByteArray(64 * 1024)
                while (entry != null) {
                    val out = resolveSafeOutput(targetDir, canonicalRoot, entry.name)
                    if (entry.isDirectory) {
                        out.mkdirs()
                    } else {
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { fos ->
                            var r = archiveIn.read(buf)
                            while (r > 0) {
                                fos.write(buf, 0, r)
                                totalBytes += r
                                r = archiveIn.read(buf)
                            }
                        }
                        count++
                    }
                    entry = archiveIn.nextEntry
                }
            }
        }
        return UnpackSummary(count, totalBytes, targetDir)
    }

    internal fun resolveSafeOutput(rootDir: File, canonicalRootWithSep: String, entryName: String): File {
        val candidate = File(rootDir, entryName)
        val canonicalCandidate = candidate.canonicalPath
        if (!canonicalCandidate.startsWith(canonicalRootWithSep)) {
            throw IOException("Blocked unsafe archive entry outside destination: $entryName")
        }
        return candidate
    }
}

/**
 * Converts HEIC / AVIF / WebP images into universally compatible JPEG or PNG files.
 */
object ImageFormatConverter {
    enum class OutputFormat(val ext: String, val compressFormat: Bitmap.CompressFormat) {
        JPEG("jpg", Bitmap.CompressFormat.JPEG),
        PNG("png", Bitmap.CompressFormat.PNG),
        WEBP("webp", if (Build.VERSION.SDK_INT >= 30) Bitmap.CompressFormat.WEBP_LOSSY else @Suppress("DEPRECATION") Bitmap.CompressFormat.WEBP)
    }

    fun convert(
        inputFile: File,
        outputFile: File,
        targetFormat: OutputFormat = OutputFormat.JPEG,
        quality: Int = 92
    ): Result<File> = runCatching {
        val source = ImageDecoder.createSource(inputFile)
        val bitmap = ImageDecoder.decodeBitmap(source)
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            bitmap.compress(targetFormat.compressFormat, quality.coerceIn(50, 100), fos)
        }
        bitmap.recycle()
        outputFile
    }
}

/**
 * Exports clean HTML/Markdown web snapshots locally without tracking scripts.
 */
object WebSnapshotSaver {
    fun saveSanitizedHtmlSnapshot(
        targetFile: File,
        pageUrl: String,
        title: String,
        rawHtml: String
    ): File {
        val stripped = rawHtml
            .replace(Regex("""<script\b[^>]*>.*?</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
        val headerComment = "<!-- Velo Web Snapshot | Source: ${VeloUrlSecurity.redactSensitiveUrl(pageUrl)} | Title: ${title.take(100)} -->\n"
        targetFile.parentFile?.mkdirs()
        targetFile.writeText(headerComment + stripped, Charsets.UTF_8)
        return targetFile
    }
}

/**
 * Exports a strictly sanitized ZIP bug report (with all URLs, tokens, and cookies redacted).
 */
object BugReportExporter {
    fun exportSanitizedZip(
        ctx: Context,
        prefs: UserPreferences,
        recentTasks: List<DownloadTaskEntity>
    ): File {
        val reportDir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val outZip = File(reportDir, "velo_bug_report_${System.currentTimeMillis()}.zip")
        val mem = DeviceMemoryProfiler.capture(ctx)

        val envReport = buildString {
            appendLine("App Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Flavor: ${if (BuildConfig.IS_PLAY_EDITION) "play" else "full"}")
            appendLine("Android SDK: ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("RAM: avail=${mem.availableRamMb}MB / total=${mem.totalRamMb}MB | cores=${mem.cpuCores}")
        }

        val prefsReport = buildString {
            appendLine("WiFi Only: ${prefs.wifiOnly}")
            appendLine("Parallel Max: ${prefs.maxConcurrentDownloads}")
            appendLine("Direct Segments: ${prefs.directSegments}")
            appendLine("Performance Mode: ${prefs.performanceMode}")
            appendLine("Global Speed Limit: ${prefs.globalSpeedLimitKbps} KB/s")
            appendLine("Custom DoH: ${com.mediaarchiver.security.VeloNetworkSecurity.activeDohMode.label}")
            appendLine("Privacy Consent Accepted: ${com.mediaarchiver.security.VeloSecurePrefs.isPrivacyConsentAccepted(ctx)}")
        }

        val tasksReport = buildString {
            recentTasks.take(25).forEach { t ->
                val redactedUrl = VeloUrlSecurity.redactSensitiveUrl(t.url)
                val redactedErr = VeloUrlSecurity.redactCookiesAndSecrets(
                    VeloUrlSecurity.redactSensitiveUrl(t.errorMessage)
                )
                appendLine("Task #${t.id} | engine=${t.engineKind} | status=${t.status} | code=${t.errorCode}")
                appendLine("  url=$redactedUrl")
                if (redactedErr.isNotBlank()) appendLine("  err=${redactedErr.take(240)}")
            }
        }

        ZipOutputStream(FileOutputStream(outZip)).use { zos ->
            fun addTextEntry(name: String, content: String) {
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
            addTextEntry("device_env.txt", envReport)
            addTextEntry("preferences_redacted.txt", prefsReport)
            addTextEntry("recent_tasks_redacted.txt", tasksReport)
        }
        return outZip
    }
}
