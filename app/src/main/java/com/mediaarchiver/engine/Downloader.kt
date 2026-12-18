package com.mediaarchiver.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.security.VeloSecurePrefs
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

object Downloader {

    internal const val BROWSER_UA_STRING =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    internal const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val TERMINAL_ERRORS = listOf("Unsupported URL", "is not a valid URL")

    fun initEngineAsync(ctx: Context) {
        try {
            FlavorEngineProvider.backend.initEngine(ctx)
        } catch (t: Throwable) {
            Log.e("Downloader", "Background engine init failed", t)
        }
    }

    // ---------- Cookies ----------

    internal fun cookiesFile(ctx: Context): File = File(ctx.filesDir, "cookies.txt")

    fun hasCookies(ctx: Context): Boolean =
        cookiesFile(ctx).let { it.exists() && it.length() > 0 } ||
            VeloSecurePrefs.listSiteCookies(ctx).isNotEmpty()

    fun hasCookiesForUrl(ctx: Context, url: String): Boolean =
        VeloSecurePrefs.resolveCookiesFileForUrl(ctx, url, cookiesFile(ctx)) != null

    fun importCookies(ctx: Context, uri: Uri): Boolean {
        return try {
            val input = ctx.contentResolver.openInputStream(uri) ?: return false
            input.use { i ->
                cookiesFile(ctx).outputStream().use { o -> i.copyTo(o) }
            }
            cookiesFile(ctx).length() > 0
        } catch (_: Throwable) {
            false
        }
    }

    fun clearCookies(ctx: Context) {
        cookiesFile(ctx).delete()
        VeloSecurePrefs.clearAllSiteCookies(ctx)
    }

    // ---------- Advanced Tokens (Encrypted) ----------

    fun getPoToken(ctx: Context): String = VeloSecurePrefs.getPoToken(ctx)

    fun setPoToken(ctx: Context, value: String) {
        VeloSecurePrefs.setPoToken(ctx, value)
    }

    fun getVisitorData(ctx: Context): String = VeloSecurePrefs.getVisitorData(ctx)

    fun setVisitorData(ctx: Context, value: String) {
        VeloSecurePrefs.setVisitorData(ctx, value)
    }

    // ---------- Engine & Cache ----------

    fun getEngineVersion(ctx: Context): String? =
        FlavorEngineProvider.backend.getEngineVersion(ctx)

    fun updateEngine(ctx: Context): String =
        FlavorEngineProvider.backend.updateEngine(ctx)

    fun tempRoot(ctx: Context): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, "tmp")

    fun taskDir(ctx: Context, taskId: Long): File =
        File(tempRoot(ctx), "task_$taskId")

    fun clearTempCache(ctx: Context, activeTaskIds: Set<Long> = emptySet()): Long {
        val root = tempRoot(ctx)
        if (!root.exists()) return 0L
        var freed = 0L
        root.listFiles()?.forEach { child ->
            val id = child.name.removePrefix("task_").toLongOrNull()
            if (id == null || id !in activeTaskIds) {
                freed += dirSize(child)
                child.deleteRecursively()
            }
        }
        return freed
    }

    private fun dirSize(file: File): Long {
        if (!file.exists()) return 0L
        if (file.isFile) return file.length()
        return file.listFiles()?.sumOf { dirSize(it) } ?: 0L
    }

    internal fun preNormalizeUrl(rawUrl: String): String =
        FlavorEngineProvider.backend.preNormalizeUrl(rawUrl)

    internal fun downloadDirectToFile(
        directUrl: String,
        destFile: File,
        referer: String? = null,
        speedLimitKbps: Int = 0,
        onProgress: (Long, Long) -> Unit
    ): Boolean {
        return try {
            val conn = (URL(directUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", DESKTOP_UA)
                if (!referer.isNullOrBlank()) {
                    setRequestProperty("Referer", referer)
                }
            }
            if (conn.responseCode !in 200..299) return false
            val total = conn.contentLengthLong.coerceAtLeast(0L)
            var downloaded = 0L
            val maxBytesPerSec = if (speedLimitKbps > 0) speedLimitKbps * 1024.0 else 0.0
            val startNano = System.nanoTime()
            conn.inputStream.use { input ->
                destFile.outputStream().use { output ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                        if (maxBytesPerSec > 0.0) {
                            val expectedNs = (downloaded / maxBytesPerSec) * 1_000_000_000.0
                            val elapsedNs = (System.nanoTime() - startNano).toDouble()
                            val sleepMs = ((expectedNs - elapsedNs) / 1_000_000.0).toLong()
                            if (sleepMs in 1L..2000L) {
                                Thread.sleep(sleepMs)
                            }
                        }
                    }
                }
            }
            destFile.exists() && destFile.length() > 0L
        } catch (_: Throwable) {
            false
        }
    }

    // ---------- Error & Status Helpers ----------

    internal fun extractReason(t: Throwable): String {
        val text = t.message ?: t.toString()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val line = lines.lastOrNull { it.startsWith("ERROR:") }
            ?: lines.lastOrNull()
            ?: "Unknown error"
        return line.removePrefix("ERROR:").trim().take(300)
    }

    internal fun isTerminal(reason: String): Boolean =
        TERMINAL_ERRORS.any { reason.contains(it, ignoreCase = true) }

    internal fun summarize(errors: List<String>, total: Int): String {
        val grouped = LinkedHashMap<String, MutableList<String>>()
        for (item in errors) {
            val idx = item.indexOf(": ")
            val label = if (idx > 0) item.substring(0, idx) else ""
            val reason = if (idx > 0) item.substring(idx + 2) else item
            grouped.getOrPut(reason) { ArrayList() }.add(label)
        }

        val sb = StringBuilder()
        sb.append("(${errors.size}/$total)\n")
        var shown = 0
        for ((reason, labels) in grouped) {
            if (shown >= 3) break
            sb.append("• ").append(reason).append(" [").append(labels.joinToString(", ")).append("]\n")
            shown++
        }
        return sb.toString().trim()
    }

    // ---------- Link Inspection ----------

    fun inspect(
        ctx: Context,
        url: String,
        customHeaders: Map<String, String> = emptyMap(),
        userAgentOverride: String? = null,
        forceSkipCookies: Boolean = false
    ): MediaInfo? = FlavorEngineProvider.backend.inspect(
        ctx = ctx,
        url = url,
        customHeaders = customHeaders,
        userAgentOverride = userAgentOverride,
        forceSkipCookies = forceSkipCookies
    )

    fun cancelInspect() {
        FlavorEngineProvider.backend.cancelInspect()
    }

    internal fun saveToDevice(
        ctx: Context,
        file: File,
        audio: Boolean,
        subfolder: String = "",
        customDisplayName: String? = null
    ): SavedMediaResult {
        val ext = file.extension.lowercase()
        val systemMime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        val mime = if (audio) {
            if (systemMime != null && systemMime.startsWith("audio/")) systemMime else "audio/mp4"
        } else {
            if (systemMime != null && systemMime.startsWith("video/")) systemMime else "video/mp4"
        }

        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        val collection = if (audio) {
            MediaStore.Audio.Media.getContentUri(volume)
        } else {
            MediaStore.Video.Media.getContentUri(volume)
        }
        val baseFolder = if (audio) "Music" else "Movies"
        val cleanSub = FilenameTemplateFormatter.sanitizeSegment(subfolder)
        val relativePath = if (cleanSub.isNotBlank()) "$baseFolder/Velo/$cleanSub" else "$baseFolder/Velo"
        val finalDisplayName = if (!customDisplayName.isNullOrBlank()) {
            val cleanBase = FilenameTemplateFormatter.sanitizeSegment(customDisplayName)
            if (cleanBase.isNotBlank()) "$cleanBase.$ext" else file.name
        } else {
            file.name
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, finalDisplayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val resolver = ctx.contentResolver
        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create MediaStore entry")

        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open MediaStore stream")
            out.use { output ->
                file.inputStream().use { input -> input.copyTo(output) }
            }
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }

        val done = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        resolver.update(uri, done, null, null)

        return SavedMediaResult(
            displayPath = "$relativePath/$finalDisplayName",
            contentUri = uri.toString(),
            fileSizeBytes = file.length()
        )
    }
}

// ============================ Format Fallback Ladder ============================

enum class FormatFallbackStage {
    PRIMARY_SELECTOR,
    UNIVERSAL_BEST,
    NO_FORMAT_FILTER,
    DUMP_JSON_DIRECT_PICK,
    GHOST_SNIFFER
}

data class DumpFormatCandidate(
    val formatId: String,
    val ext: String,
    val protocol: String,
    val width: Int,
    val height: Int,
    val url: String,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val tbr: Double,
    val httpHeaders: Map<String, String> = emptyMap()
)

object FormatFallbackLadder {

    private val FORMAT_ERROR_HINTS = listOf(
        "requested format is not available",
        "format is not available",
        "no video formats found",
        "requested format",
        "only images are available"
    )

    fun isFormatUnavailableError(reason: String): Boolean {
        val lower = reason.lowercase(Locale.US)
        return FORMAT_ERROR_HINTS.any { lower.contains(it) }
    }

    fun ytdlpStages(): List<FormatFallbackStage> = listOf(
        FormatFallbackStage.PRIMARY_SELECTOR,
        FormatFallbackStage.UNIVERSAL_BEST,
        FormatFallbackStage.NO_FORMAT_FILTER,
        FormatFallbackStage.DUMP_JSON_DIRECT_PICK
    )

    fun nextStage(current: FormatFallbackStage): FormatFallbackStage? = when (current) {
        FormatFallbackStage.PRIMARY_SELECTOR -> FormatFallbackStage.UNIVERSAL_BEST
        FormatFallbackStage.UNIVERSAL_BEST -> FormatFallbackStage.NO_FORMAT_FILTER
        FormatFallbackStage.NO_FORMAT_FILTER -> FormatFallbackStage.DUMP_JSON_DIRECT_PICK
        FormatFallbackStage.DUMP_JSON_DIRECT_PICK -> FormatFallbackStage.GHOST_SNIFFER
        FormatFallbackStage.GHOST_SNIFFER -> null
    }

    fun isStreamProtocol(protocol: String, url: String, ext: String): Boolean {
        val p = protocol.lowercase(Locale.US)
        val u = url.substringBefore('?').lowercase(Locale.US)
        val e = ext.lowercase(Locale.US)
        return p.contains("m3u8") ||
            p.contains("dash") ||
            p.contains("mpd") ||
            u.endsWith(".m3u8") ||
            u.endsWith(".mpd") ||
            e == "m3u8" ||
            e == "mpd"
    }

    fun parseDumpJsonFormats(rawJson: String): List<DumpFormatCandidate> {
        val start = rawJson.indexOf('{')
        val end = rawJson.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyList()
        val root = runCatching { JSONObject(rawJson.substring(start, end + 1)) }.getOrNull() ?: return emptyList()

        val result = ArrayList<DumpFormatCandidate>()
        fun parseHeaderObj(obj: JSONObject?): Map<String, String> {
            if (obj == null) return emptyMap()
            val map = LinkedHashMap<String, String>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optString(k, "")
                if (k.isNotBlank() && v.isNotBlank()) map[k] = v
            }
            return map
        }

        val rootHeaders = parseHeaderObj(root.optJSONObject("http_headers"))
        val formats = root.optJSONArray("formats")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val fUrl = f.optString("url", "").trim()
                val fmtId = f.optString("format_id", "").ifBlank { "fmt_$i" }
                val ext = f.optString("ext", "")
                val proto = f.optString("protocol", "")
                val w = f.optInt("width", 0)
                val h = f.optInt("height", 0)
                val vcodec = f.optString("vcodec", "none")
                val acodec = f.optString("acodec", "none")
                val tbr = f.optDouble("tbr", 0.0).takeIf { !it.isNaN() } ?: 0.0
                val hdrs = rootHeaders + parseHeaderObj(f.optJSONObject("http_headers"))
                result.add(
                    DumpFormatCandidate(
                        formatId = fmtId,
                        ext = ext,
                        protocol = proto,
                        width = w,
                        height = h,
                        url = fUrl,
                        hasVideo = vcodec != "none" && vcodec.isNotBlank(),
                        hasAudio = acodec != "none" && acodec.isNotBlank(),
                        tbr = tbr,
                        httpHeaders = hdrs
                    )
                )
            }
        }

        if (result.isEmpty()) {
            val topUrl = root.optString("url", "").trim()
            if (topUrl.startsWith("http", ignoreCase = true)) {
                result.add(
                    DumpFormatCandidate(
                        formatId = root.optString("format_id", "direct"),
                        ext = root.optString("ext", "mp4"),
                        protocol = root.optString("protocol", "https"),
                        width = root.optInt("width", 0),
                        height = root.optInt("height", 0),
                        url = topUrl,
                        hasVideo = true,
                        hasAudio = true,
                        tbr = root.optDouble("tbr", 0.0).takeIf { !it.isNaN() } ?: 0.0,
                        httpHeaders = rootHeaders
                    )
                )
            }
        }
        return result
    }

    fun pickBestDirectFormat(candidates: List<DumpFormatCandidate>, audioOnly: Boolean): DumpFormatCandidate? {
        val valid = candidates.filter {
            val u = it.url.trim().lowercase(Locale.US)
            u.startsWith("http://") || u.startsWith("https://")
        }
        if (valid.isEmpty()) return null
        return if (audioOnly) {
            valid.sortedWith(
                compareByDescending<DumpFormatCandidate> { it.hasAudio && !it.hasVideo }
                    .thenByDescending { it.ext.equals("m4a", true) || it.ext.equals("mp3", true) }
                    .thenByDescending { !isStreamProtocol(it.protocol, it.url, it.ext) }
                    .thenByDescending { it.tbr }
            ).firstOrNull()
        } else {
            valid.sortedWith(
                compareByDescending<DumpFormatCandidate> { it.hasVideo && it.hasAudio }
                    .thenByDescending { it.hasVideo }
                    .thenByDescending { it.height }
                    .thenByDescending { it.width }
                    .thenByDescending { !isStreamProtocol(it.protocol, it.url, it.ext) }
                    .thenByDescending { it.ext.equals("mp4", true) }
                    .thenByDescending { it.tbr }
            ).firstOrNull()
        }
    }

    fun formatTraceLines(candidates: List<DumpFormatCandidate>): List<String> {
        if (candidates.isEmpty()) return emptyList()
        return candidates.take(25).map { c ->
            "format_id=${c.formatId} ext=${c.ext.ifBlank { "?" }} protocol=${c.protocol.ifBlank { "?" }} width=${c.width} height=${c.height}"
        }
    }
}

// ============================ Task Download Session ============================

class DownloadSession(
    ctx: Context,
    spec: DownloadSpec,
    listener: Listener,
    isNetworkAvailable: () -> Boolean = { true }
) : ActiveDownloadSession {

    interface Listener {
        fun onStatus(text: String)
        fun onProgress(update: ProgressUpdate)
    }

    private val delegate: ActiveDownloadSession =
        FlavorEngineProvider.backend.createStreamSession(ctx, spec, listener, isNetworkAvailable)

    override fun isPaused(): Boolean = delegate.isPaused()
    override fun pause(waitingForNetwork: Boolean): Boolean = delegate.pause(waitingForNetwork)
    override fun resume() = delegate.resume()
    override fun cancel(): Boolean = delegate.cancel()
    override fun run(): SavedMediaResult = delegate.run()
}
