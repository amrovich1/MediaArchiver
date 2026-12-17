package com.mediaarchiver.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.VideoContainer
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.security.VeloSecurePrefs
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

internal enum class UserAgentMode { DEFAULT, DESKTOP, MOBILE }

internal data class Attempt(
    val client: String?,
    val useCookies: Boolean,
    val uaMode: UserAgentMode = UserAgentMode.DEFAULT
) {
    fun label(): String {
        val name = client ?: when (uaMode) {
            UserAgentMode.DESKTOP -> "desktop"
            UserAgentMode.MOBILE -> "mobile"
            UserAgentMode.DEFAULT -> "default"
        }
        return if (useCookies) "$name + cookies" else name
    }
}

private fun jsonStr(o: JSONObject, key: String): String? {
    if (o.isNull(key)) return null
    val v = o.optString(key, "")
    return if (v.isEmpty()) null else v
}

private fun jsonNum(o: JSONObject, key: String): Double {
    if (o.isNull(key)) return 0.0
    return o.optDouble(key, 0.0)
}

object Downloader {

    private const val TASK_ID_PREFIX = "velo-dl-"
    private const val INSPECT_ID_PREFIX = "velo-inspect-"
    internal const val BROWSER_UA_STRING =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val BROWSER_UA = BROWSER_UA_STRING
    private const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Volatile
    private var ready = false

    private val inspectGeneration = AtomicInteger(0)

    @Volatile
    private var inspectProcessId: String? = null

    private val YT_CLIENTS: List<String?> = listOf(
        null, "android_vr", "tv", "mweb"
    )

    private val COOKIE_UNSUPPORTED = setOf("ios", "android")

    private val TERMINAL_ERRORS = listOf("Unsupported URL", "is not a valid URL")

    fun processIdForTask(taskId: Long): String = "$TASK_ID_PREFIX$taskId"

    @Synchronized
    internal fun ensureInit(ctx: Context) {
        if (ready) return
        val appCtx = ctx.applicationContext
        try {
            YoutubeDL.getInstance().init(appCtx)
        } catch (t: Throwable) {
            Log.e("Downloader", "YoutubeDL init failed", t)
            throw DownloadFailedException("Engine init error: ${t.message ?: t.javaClass.simpleName}")
        }
        try {
            FFmpeg.getInstance().init(appCtx)
        } catch (t: Throwable) {
            Log.e("Downloader", "FFmpeg init failed", t)
        }
        ready = true
    }

    fun initEngineAsync(ctx: Context) {
        try {
            ensureInit(ctx)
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

    // ---------- YouTube Advanced Settings (Encrypted) ----------

    fun getPoToken(ctx: Context): String = VeloSecurePrefs.getPoToken(ctx)

    fun setPoToken(ctx: Context, value: String) {
        VeloSecurePrefs.setPoToken(ctx, value)
    }

    fun getVisitorData(ctx: Context): String = VeloSecurePrefs.getVisitorData(ctx)

    fun setVisitorData(ctx: Context, value: String) {
        VeloSecurePrefs.setVisitorData(ctx, value)
    }

    private fun poTokenArg(raw: String): String? {
        val t = raw.filter { !it.isWhitespace() }.trim('"', '\'')
        if (t.isEmpty()) return null
        return if (t.contains("+")) t else "web.gvs+$t,web_safari.gvs+$t,mweb.gvs+$t"
    }

    // ---------- Engine & Cache ----------

    fun getEngineVersion(ctx: Context): String? {
        return try {
            ensureInit(ctx)
            YoutubeDL.getInstance().versionName(ctx)
        } catch (_: Throwable) {
            null
        }
    }

    fun updateEngine(ctx: Context): String {
        return try {
            ensureInit(ctx)
            val status = YoutubeDL.getInstance().updateYoutubeDL(ctx, YoutubeDL.UpdateChannel._NIGHTLY)
            val version = runCatching { YoutubeDL.getInstance().versionName(ctx) }.getOrNull().orEmpty()
            if (version.isNotBlank()) {
                runCatching {
                    runBlocking { SettingsDataStore(ctx).setEngineVersion(version) }
                }
            }
            "$status • v$version"
        } catch (t: Throwable) {
            throw DownloadFailedException(t.message ?: "Engine update failed")
        }
    }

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

    // ---------- Platform & Attempts ----------

    internal fun isYoutube(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase()
        return host.endsWith("youtube.com") || host.endsWith("youtu.be") ||
            host.endsWith("youtube-nocookie.com")
    }

    internal fun isTelegram(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host == "t.me" || host.endsWith("telegram.me") || host.endsWith("telegram.dog")
    }

    internal fun isInstagram(url: String): Boolean {
        val host = (Uri.parse(url).host ?: "").lowercase(Locale.US)
        return host.endsWith("instagram.com") || host == "instagr.am"
    }

    internal fun resolveInstagramUrl(rawUrl: String): String {
        if (!isInstagram(rawUrl)) return rawUrl
        val needsResolve = rawUrl.contains("/share/", ignoreCase = true) ||
            (Uri.parse(rawUrl).host ?: "").equals("instagr.am", ignoreCase = true)
        var current = rawUrl
        if (needsResolve) {
            repeat(4) {
                try {
                    val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                        instanceFollowRedirects = false
                        connectTimeout = 8_000
                        readTimeout = 8_000
                        setRequestProperty("User-Agent", DESKTOP_UA)
                    }
                    val code = conn.responseCode
                    val location = conn.getHeaderField("Location")
                    conn.disconnect()
                    if (code in 300..399 && !location.isNullOrBlank()) {
                        current = if (location.startsWith("http")) location else URL(URL(current), location).toString()
                    } else {
                        return@repeat
                    }
                } catch (_: Throwable) {
                    return@repeat
                }
            }
        }
        return current
    }

    internal fun buildAttempts(url: String, haveCookies: Boolean, preferred: Attempt?): List<Attempt> {
        val list = ArrayList<Attempt>()
        if (isYoutube(url)) {
            if (haveCookies) {
                for (client in YT_CLIENTS) {
                    if (client == null || client !in COOKIE_UNSUPPORTED) {
                        list.add(Attempt(client, true))
                    }
                }
            }
            for (client in YT_CLIENTS) {
                list.add(Attempt(client, false))
            }
        } else if (isInstagram(url)) {
            if (haveCookies) {
                list.add(Attempt(null, true, UserAgentMode.DESKTOP))
                list.add(Attempt(null, true, UserAgentMode.MOBILE))
            }
            list.add(Attempt(null, false, UserAgentMode.DESKTOP))
            list.add(Attempt(null, false, UserAgentMode.MOBILE))
        } else {
            if (haveCookies) list.add(Attempt(null, true))
            list.add(Attempt(null, false))
        }

        if (preferred != null) {
            val index = list.indexOf(preferred)
            if (index > 0) {
                list.removeAt(index)
                list.add(0, preferred)
            } else if (index < 0) {
                list.add(0, preferred)
            }
        }
        return list
    }

    internal fun addAttemptOptions(
        request: YoutubeDLRequest,
        ctx: Context,
        attempt: Attempt,
        youtube: Boolean,
        instagram: Boolean = false,
        targetUrl: String = "",
        customHeaders: Map<String, String> = emptyMap(),
        userAgentOverride: String? = null,
        accountDomainOverride: String = ""
    ) {
        request.addOption("--socket-timeout", "25")
        request.addOption("--geo-bypass")

        if (attempt.useCookies) {
            val lookupUrl = if (accountDomainOverride.isNotBlank()) "https://$accountDomainOverride/" else targetUrl
            val resolvedCookies = if (lookupUrl.isNotBlank()) {
                CookieSyncBridge.syncStoreToDisk(ctx, lookupUrl)
            } else {
                cookiesFile(ctx).takeIf { it.exists() && it.length() > 0L }
            }
            if (resolvedCookies != null) {
                request.addOption("--cookies", resolvedCookies.absolutePath)
            }
        }

        if (youtube) {
            val args = ArrayList<String>()
            if (attempt.client != null) {
                args.add("player_client=${attempt.client}")
            }
            val poToken = poTokenArg(getPoToken(ctx))
            if (poToken != null) {
                args.add("po_token=$poToken")
            }
            val visitor = getVisitorData(ctx).trim()
            if (visitor.isNotEmpty() && !attempt.useCookies) {
                args.add("player_skip=webpage,configs")
                args.add("visitor_data=$visitor")
            }
            if (args.isNotEmpty()) {
                request.addOption("--extractor-args", "youtube:${args.joinToString(";")}")
            }
        } else {
            val defaultAttemptUa = when (attempt.uaMode) {
                UserAgentMode.DESKTOP -> DESKTOP_UA
                UserAgentMode.MOBILE, UserAgentMode.DEFAULT -> BROWSER_UA
            }
            val ua = userAgentOverride?.takeIf { it.isNotBlank() }
                ?: if (attempt.useCookies && targetUrl.isNotBlank()) {
                    CookieSyncBridge.resolveEffectiveUserAgent(ctx, targetUrl, defaultAttemptUa)
                } else {
                    defaultAttemptUa
                }
            request.addOption("--user-agent", ua)
            request.addOption("--add-header", "Accept-Language:en-US,en;q=0.9")
            if (instagram) {
                request.addOption("--add-header", "Referer:https://www.instagram.com/")
                request.addOption("--add-header", "Origin:https://www.instagram.com")
            }
        }
        customHeaders.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) {
                if (k.equals("User-Agent", ignoreCase = true) && !userAgentOverride.isNullOrBlank()) {
                    return@forEach
                }
                request.addOption("--add-header", "$k:$v")
            }
        }
    }

    // ---------- Telegram Public Post Fallback ----------

    internal fun inspectTelegramEmbed(url: String): MediaInfo? {
        if (!isTelegram(url)) return null
        return try {
            val base = url.substringBefore("?")
            val embedUrl = "$base?embed=1&mode=tme"
            val conn = (URL(embedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", BROWSER_UA)
            }
            if (conn.responseCode !in 200..299) return null
            val html = conn.inputStream.bufferedReader().use { it.readText() }

            val videoSrc = Regex("""<video[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
                ?: Regex("""<meta[^>]+property=["']og:video["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")

            if (videoSrc.isNullOrBlank()) return null

            val thumb = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
                ?: Regex("""background-image:url\(['"]?([^'")]+)['"]?\)""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1).orEmpty()

            val author = Regex("""<a[^>]+class=["'][^"']*tgme_widget_message_owner_name[^"']*["'][^>]*>([^<]+)</a>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.trim().orEmpty()

            val titleMatch = Regex("""<div[^>]+class=["'][^"']*tgme_widget_message_text[^"']*["'][^>]*>(.*?)</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), " ")
                ?.replace("&amp;", "&")
                ?.replace("&quot;", "\"")
                ?.replace("&#39;", "'")
                ?.trim()
                ?.take(90)

            val title = titleMatch?.takeIf { it.isNotBlank() } ?: author.ifBlank { "Telegram Media" }

            MediaInfo(
                url = url,
                title = title,
                uploader = author,
                platform = "Telegram",
                thumbnailUrl = thumb,
                durationSec = 0,
                qualities = listOf(QualityOption(720)),
                audioBytes = 0L,
                subtitles = emptyList(),
                isPlaylist = false,
                playlistEntries = emptyList(),
                bestClient = null,
                bestUsedCookies = false,
                directMediaUrl = videoSrc
            )
        } catch (_: Throwable) {
            null
        }
    }

    // ---------- Instagram Public Embed Fallback ----------

    internal fun inspectInstagramEmbed(url: String): MediaInfo? {
        if (!isInstagram(url)) return null
        val shortcode = Regex("""instagram\.com/(?:reel|reels|p|tv)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
            .find(url)?.groupValues?.getOrNull(1) ?: return null
        return try {
            val embedUrl = "https://www.instagram.com/p/$shortcode/embed/captioned/"
            val conn = (URL(embedUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 12_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", DESKTOP_UA)
                setRequestProperty("Referer", "https://www.instagram.com/")
                setRequestProperty("Accept-Language", "en-US,en;q=0.9")
            }
            if (conn.responseCode !in 200..299) return null
            val html = conn.inputStream.bufferedReader().use { it.readText() }

            fun unescapeJsonUrl(raw: String): String = raw
                .replace("\\u0026", "&")
                .replace("\\/", "/")
                .replace("&amp;", "&")

            val rawVideo = Regex(""""video_url"\s*:\s*"([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1)?.let(::unescapeJsonUrl)
                ?: Regex("""<video[^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
                ?: Regex("""<meta[^>]+property=["']og:video["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")

            if (rawVideo.isNullOrBlank()) return null

            val thumb = Regex(""""display_url"\s*:\s*"([^"]+)"""")
                .find(html)?.groupValues?.getOrNull(1)?.let(::unescapeJsonUrl)
                ?: Regex("""<img[^>]+class=["'][^"']*EmbeddedMediaImage[^"']*["'][^>]+src=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
                ?: Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&")
                    .orEmpty()

            val author = Regex("""<span[^>]+class=["'][^"']*UsernameText[^"']*["'][^>]*>([^<]+)</span>""", RegexOption.IGNORE_CASE)
                .find(html)?.groupValues?.getOrNull(1)?.trim()
                ?: Regex(""""username"\s*:\s*"([^"]+)"""")
                    .find(html)?.groupValues?.getOrNull(1)?.trim()
                ?: ""

            val caption = Regex("""<div[^>]+class=["'][^"']*Caption["'][^>]*>(.*?)</div>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.getOrNull(1)
                ?.replace(Regex("<[^>]+>"), " ")
                ?.replace("&amp;", "&")
                ?.replace("&quot;", "\"")
                ?.replace("&#39;", "'")
                ?.replace(Regex("\\s+"), " ")
                ?.trim()
                ?.take(90)

            val title = caption?.takeIf { it.isNotBlank() }
                ?: if (author.isNotBlank()) "Instagram • @$author" else "Instagram Reel"

            MediaInfo(
                url = url,
                title = title,
                uploader = if (author.isNotBlank()) "@$author" else "Instagram",
                platform = "Instagram",
                thumbnailUrl = thumb,
                durationSec = 0,
                qualities = listOf(QualityOption(720)),
                audioBytes = 0L,
                subtitles = emptyList(),
                isPlaylist = false,
                playlistEntries = emptyList(),
                bestClient = null,
                bestUsedCookies = false,
                directMediaUrl = rawVideo
            )
        } catch (_: Throwable) {
            null
        }
    }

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

    internal fun translateYtdlpStatusLine(rawLine: String): String? {
        val trimmed = rawLine.trimStart()
        if (!trimmed.startsWith("[")) return null
        return when {
            trimmed.contains("Extracting", ignoreCase = true) -> "جاري تحليل الرابط…"
            trimmed.contains("Downloading webpage", ignoreCase = true) ||
                trimmed.contains("Downloading m3u8", ignoreCase = true) ||
                trimmed.contains("m3u8", ignoreCase = true) -> "جاري جلب الصيغ…"
            trimmed.startsWith("[download] Destination", ignoreCase = true) -> "جاري التحميل…"
            trimmed.startsWith("[Merger]", ignoreCase = true) -> "جاري دمج الصوت والفيديو…"
            trimmed.startsWith("[ExtractAudio]", ignoreCase = true) ||
                trimmed.startsWith("[VideoRemuxer]", ignoreCase = true) ||
                trimmed.startsWith("[EmbedThumbnail]", ignoreCase = true) ||
                trimmed.startsWith("[Metadata]", ignoreCase = true) -> "جاري المعالجة…"
            else -> null
        }
    }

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
    ): MediaInfo {
        ensureInit(ctx)
        val generation = inspectGeneration.incrementAndGet()
        val resolvedUrl = resolveInstagramUrl(url)
        val youtube = isYoutube(resolvedUrl)
        val instagram = isInstagram(resolvedUrl)

        val haveCookies = !forceSkipCookies && hasCookiesForUrl(ctx, resolvedUrl)
        val storedPreferred = if (youtube) {
            runCatching {
                val (isSet, pair) = runBlocking { SettingsDataStore(ctx).getLastSuccessfulClientPair() }
                if (isSet) Attempt(pair.first, pair.second && haveCookies) else null
            }.getOrNull()
        } else null

        val attempts = buildAttempts(resolvedUrl, haveCookies, storedPreferred)
        val errors = ArrayList<String>()

        for (attempt in attempts) {
            if (inspectGeneration.get() != generation) throw DownloadCancelledException()

            val processId = INSPECT_ID_PREFIX + generation
            inspectProcessId = processId

            var raw: String? = null
            var failure: String? = null
            try {
                val request = YoutubeDLRequest(resolvedUrl)
                request.addOption("--dump-single-json")
                request.addOption("--flat-playlist")
                request.addOption("--skip-download")
                request.addOption("--no-warnings")
                addAttemptOptions(
                    request = request,
                    ctx = ctx,
                    attempt = attempt,
                    youtube = youtube,
                    instagram = instagram,
                    targetUrl = resolvedUrl,
                    customHeaders = customHeaders,
                    userAgentOverride = userAgentOverride
                )
                val response = YoutubeDL.getInstance().execute(request, processId) { _, _, _ -> }
                raw = response.out
            } catch (t: Throwable) {
                if (inspectGeneration.get() != generation) throw DownloadCancelledException()
                failure = extractReason(t)
            }

            if (raw != null) {
                val info = parseInfo(resolvedUrl, raw, attempt)
                if (info != null) {
                    if (youtube) {
                        runCatching {
                            runBlocking {
                                SettingsDataStore(ctx).setLastSuccessfulClient(attempt.client, attempt.useCookies)
                            }
                        }
                    }
                    val savedInfoJsonPath = if (!info.isPlaylist && customHeaders.isEmpty() && !forceSkipCookies) {
                        saveInspectInfoJson(ctx, resolvedUrl, raw)
                    } else ""
                    return info.copy(infoJsonPath = savedInfoJsonPath)
                }
                failure = "Could not parse link metadata"
            }

            val reason = failure ?: "Unknown error"
            errors.add("${attempt.label()}: $reason")
            if (isTerminal(reason)) break
        }

        // Telegram public channel/post embed fallback if yt-dlp couldn't extract directly
        if (isTelegram(resolvedUrl)) {
            if (inspectGeneration.get() != generation) throw DownloadCancelledException()
            val tgInfo = inspectTelegramEmbed(resolvedUrl)
            if (tgInfo != null) return tgInfo
        }

        // Instagram public embed fallback if yt-dlp hits login wall or rate-limit
        if (instagram) {
            if (inspectGeneration.get() != generation) throw DownloadCancelledException()
            val igInfo = inspectInstagramEmbed(resolvedUrl)
            if (igInfo != null) return igInfo
        }

        throw DownloadFailedException(summarize(errors, attempts.size))
    }

    fun cancelInspect() {
        inspectGeneration.incrementAndGet()
        val id = inspectProcessId
        if (id != null) {
            try {
                YoutubeDL.getInstance().destroyProcessById(id)
            } catch (_: Throwable) {
            }
        }
    }

    internal fun saveInspectInfoJson(ctx: Context, url: String, raw: String): String {
        return runCatching {
            val start = raw.indexOf('{')
            val end = raw.lastIndexOf('}')
            if (start < 0 || end <= start) return@runCatching ""
            val jsonSlice = raw.substring(start, end + 1)
            if (jsonSlice.length > 2 * 1024 * 1024) return@runCatching ""
            val hash = java.security.MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
                .take(16)
            val cacheDir = File(ctx.cacheDir, "yt_info").apply { mkdirs() }
            // Keep cache tidy (max 24 entries)
            val existing = cacheDir.listFiles()?.sortedBy { it.lastModified() }.orEmpty()
            if (existing.size >= 24) {
                existing.take(existing.size - 20).forEach { runCatching { it.delete() } }
            }
            val outFile = File(cacheDir, "info_$hash.json")
            outFile.writeText(jsonSlice, Charsets.UTF_8)
            outFile.absolutePath
        }.getOrDefault("")
    }

    private class VideoFormat(
        val ext: String,
        val size: Long,
        val muxed: Boolean,
        val fps: Int,
        val isHdr: Boolean
    )

    private fun formatSize(f: JSONObject, durationSec: Int): Long {
        var size = jsonNum(f, "filesize").toLong()
        if (size <= 0) size = jsonNum(f, "filesize_approx").toLong()
        if (size <= 0 && durationSec > 0) {
            size = (jsonNum(f, "tbr") * 125.0 * durationSec).toLong()
        }
        return if (size > 0) size else 0L
    }

    private fun parseInfo(url: String, raw: String, attempt: Attempt): MediaInfo? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = try {
            JSONObject(raw.substring(start, end + 1))
        } catch (_: Throwable) {
            return null
        }

        val mediaId = jsonStr(root, "id") ?: ""
        val title = jsonStr(root, "title") ?: url
        val uploader = jsonStr(root, "uploader")
            ?: jsonStr(root, "channel")
            ?: jsonStr(root, "extractor_key")
            ?: ""
        val extractorKey = jsonStr(root, "extractor_key")
        val platform = detectPlatform(url, extractorKey)
        val thumb = jsonStr(root, "thumbnail") ?: extractBestThumb(root)

        val entriesArray = root.optJSONArray("entries")
        if (entriesArray != null && entriesArray.length() > 0) {
            val items = ArrayList<PlaylistEntry>()
            for (i in 0 until entriesArray.length()) {
                val item = entriesArray.optJSONObject(i) ?: continue
                val entryId = jsonStr(item, "id") ?: i.toString()
                val entryTitle = jsonStr(item, "title") ?: "Item ${i + 1}"
                val entryUrl = jsonStr(item, "webpage_url")
                    ?: jsonStr(item, "url")
                    ?: continue
                val fullUrl = if (entryUrl.startsWith("http")) entryUrl
                else if (isYoutube(url)) "https://www.youtube.com/watch?v=$entryUrl"
                else entryUrl
                val entryDur = jsonNum(item, "duration").toInt()
                val entryThumb = jsonStr(item, "thumbnail") ?: extractBestThumb(item)
                items.add(PlaylistEntry(entryId, entryTitle, fullUrl, entryDur, entryThumb))
            }
            if (items.isNotEmpty()) {
                val playlistThumb = thumb.ifEmpty { items.firstOrNull()?.thumbnailUrl ?: "" }
                return MediaInfo(
                    url = url,
                    title = title,
                    uploader = uploader,
                    platform = platform,
                    thumbnailUrl = playlistThumb,
                    durationSec = 0,
                    qualities = defaultPlaylistQualities(),
                    audioBytes = 0L,
                    subtitles = emptyList(),
                    isPlaylist = true,
                    playlistEntries = items,
                    bestClient = attempt.client,
                    bestUsedCookies = attempt.useCookies,
                    mediaId = mediaId
                )
            }
        }

        val duration = jsonNum(root, "duration").toInt()
        val byHeight = HashMap<Int, ArrayList<VideoFormat>>()
        var audioBest = 0L
        var audioBestIsM4a = false

        val formats = root.optJSONArray("formats")
        if (formats != null) {
            for (i in 0 until formats.length()) {
                val f = formats.optJSONObject(i) ?: continue
                val vcodec = jsonStr(f, "vcodec") ?: "none"
                val acodec = jsonStr(f, "acodec") ?: "none"
                val ext = jsonStr(f, "ext") ?: ""
                val height = jsonNum(f, "height").toInt()
                val fps = jsonNum(f, "fps").toInt()
                val dynRange = jsonStr(f, "dynamic_range") ?: "SDR"
                val isHdr = dynRange.contains("HDR", ignoreCase = true) || dynRange.contains("HLG", ignoreCase = true)
                val size = formatSize(f, duration)
                val hasVideo = vcodec != "none"
                val hasAudio = acodec != "none"

                if (hasVideo && height > 0) {
                    byHeight.getOrPut(height) { ArrayList() }
                        .add(VideoFormat(ext, size, hasAudio, fps, isHdr))
                } else if (!hasVideo && hasAudio) {
                    val isM4a = ext == "m4a"
                    if ((isM4a && !audioBestIsM4a) || (isM4a == audioBestIsM4a && size > audioBest)) {
                        audioBest = size
                        audioBestIsM4a = isM4a
                    }
                }
            }
        }

        val qualities = byHeight.entries
            .filter { it.key >= 144 }
            .sortedByDescending { it.key }
            .map { entry ->
                val list = entry.value
                val mp4 = list.filter { it.ext == "mp4" }
                val pool = if (mp4.isNotEmpty()) mp4 else list
                val chosen = pool.maxByOrNull { it.size }!!
                val maxFps = pool.maxOfOrNull { it.fps } ?: chosen.fps
                val anyHdr = pool.any { it.isHdr }
                val total = if (chosen.size > 0) {
                    chosen.size + (if (chosen.muxed) 0L else audioBest)
                } else {
                    0L
                }
                QualityOption(entry.key, maxFps, total, anyHdr)
            }

        val subtitles = parseSubtitles(root)
        val chapters = parseChapters(root, duration)

        return MediaInfo(
            url = url,
            title = title,
            uploader = uploader,
            platform = platform,
            thumbnailUrl = thumb,
            durationSec = duration,
            qualities = qualities,
            audioBytes = audioBest,
            subtitles = subtitles,
            isPlaylist = false,
            playlistEntries = emptyList(),
            bestClient = attempt.client,
            bestUsedCookies = attempt.useCookies,
            chapters = chapters,
            mediaId = mediaId
        )
    }

    private fun parseChapters(root: JSONObject, totalDurationSec: Int): List<ChapterOption> {
        val arr = root.optJSONArray("chapters") ?: return emptyList()
        val result = ArrayList<ChapterOption>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val start = jsonNum(item, "start_time").toInt().coerceAtLeast(0)
            var end = jsonNum(item, "end_time").toInt()
            if (end <= start && totalDurationSec > start) {
                end = totalDurationSec
            }
            if (end <= start) continue
            val chapterTitle = jsonStr(item, "title")?.trim().takeIf { !it.isNullOrBlank() }
                ?: "Chapter ${i + 1}"
            result.add(ChapterOption(title = chapterTitle, startSec = start, endSec = end))
        }
        return result
    }

    private fun extractBestThumb(obj: JSONObject): String {
        val thumbs = obj.optJSONArray("thumbnails") ?: return ""
        var best = ""
        for (i in 0 until thumbs.length()) {
            val t = thumbs.optJSONObject(i) ?: continue
            val u = jsonStr(t, "url")
            if (u != null) best = u
        }
        return best
    }

    private fun parseSubtitles(root: JSONObject): List<SubtitleOption> {
        val result = ArrayList<SubtitleOption>()
        val seen = HashSet<String>()

        fun collect(obj: JSONObject?, auto: Boolean, limit: Int) {
            if (obj == null) return
            val keys = obj.keys()
            val priority = listOf("ar", "en", "fr", "es", "de", "tr")
            val allKeys = ArrayList<String>()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k != "live_chat") allKeys.add(k)
            }
            val ordered = allKeys.sortedBy { k ->
                val idx = priority.indexOfFirst { k.startsWith(it, ignoreCase = true) }
                if (idx >= 0) idx else 99
            }
            var added = 0
            for (code in ordered) {
                if (added >= limit) break
                if (code in seen) continue
                seen.add(code)
                val langName = Locale(code.substringBefore("-")).getDisplayLanguage(Locale.getDefault())
                    .ifBlank { code.uppercase(Locale.US) }
                val label = if (auto) "$langName (Auto)" else langName
                result.add(SubtitleOption(code, label, auto))
                added++
            }
        }

        collect(root.optJSONObject("subtitles"), auto = false, limit = 6)
        collect(root.optJSONObject("automatic_captions"), auto = true, limit = 3)
        return result
    }

    private fun defaultPlaylistQualities(): List<QualityOption> = listOf(
        QualityOption(2160),
        QualityOption(1440),
        QualityOption(1080),
        QualityOption(720),
        QualityOption(480),
        QualityOption(360)
    )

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

// ============================ Progress Parser ============================

private class ProgressTracker(
    private val estimated: Long
) {
    private var completed = 0L
    private var streamTotal = 0L
    private var lastPercent = 0f

    private val sizeRegex = Regex("of\\s+~?\\s*([0-9]+(?:\\.[0-9]+)?)\\s*([KMGT]?i?B)")
    private val speedRegex = Regex("at\\s+([0-9]+(?:\\.[0-9]+)?\\s*[KMGT]?i?B/s)")
    private val etaRegex = Regex("ETA\\s+([0-9:]+)")

    private fun unitMultiplier(unit: String): Double {
        val u = unit.uppercase(Locale.US)
        return when {
            u.startsWith("T") -> 1024.0 * 1024.0 * 1024.0 * 1024.0
            u.startsWith("G") -> 1024.0 * 1024.0 * 1024.0
            u.startsWith("M") -> 1024.0 * 1024.0
            u.startsWith("K") -> 1024.0
            else -> 1.0
        }
    }

    @Synchronized
    fun onNewProcess() {
        if (lastPercent >= 99.5f) {
            completed += streamTotal
            streamTotal = 0L
        }
        lastPercent = 0f
    }

    @Synchronized
    fun update(percent: Float, line: String): ProgressUpdate {
        val p = percent.coerceIn(0f, 100f)

        if (lastPercent - p > 40f) {
            completed += streamTotal
            streamTotal = 0L
        }

        val match = sizeRegex.find(line)
        if (match != null) {
            val value = match.groupValues[1].toDoubleOrNull()
            if (value != null) {
                streamTotal = (value * unitMultiplier(match.groupValues[2])).toLong()
            }
        }
        lastPercent = p

        val downloaded = completed + (streamTotal * (p / 100.0)).toLong()
        val known = completed + streamTotal
        val total = if (estimated > 0) maxOf(estimated, downloaded) else maxOf(known, downloaded)
        val fraction = if (total > 0) {
            (downloaded.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
        } else {
            p / 100f
        }
        val speed = speedRegex.find(line)?.groupValues?.getOrNull(1) ?: ""
        val eta = etaRegex.find(line)?.groupValues?.getOrNull(1) ?: ""
        return ProgressUpdate(
            fraction = fraction,
            downloadedBytes = downloaded,
            totalBytes = total,
            speedText = speed,
            etaText = eta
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
    private val ctx: Context,
    private val spec: DownloadSpec,
    private val listener: Listener,
    private val isNetworkAvailable: () -> Boolean = { true }
) : ActiveDownloadSession {

    interface Listener {
        fun onStatus(text: String)
        fun onProgress(update: ProgressUpdate)
    }

    private val lock = ReentrantLock()
    private val unpaused = lock.newCondition()
    private val processId = Downloader.processIdForTask(spec.taskId)
    private val activeFfmpegProc = java.util.concurrent.atomic.AtomicReference<Process?>(null)
    private val activeFallbackDirectSession = java.util.concurrent.atomic.AtomicReference<ActiveDownloadSession?>(null)

    @Volatile
    private var paused = false

    @Volatile
    private var waitingForNetwork = false

    @Volatile
    private var cancelled = false

    @Volatile
    private var finishing = false

    @Volatile
    private var lastEmittedStatus = ""

    private val tracker = ProgressTracker(spec.estimatedBytes)

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        this.waitingForNetwork = waitingForNetwork
        paused = true
        killProcess()
        Thread {
            for (i in 1..3) {
                try {
                    Thread.sleep(500)
                } catch (_: InterruptedException) {
                    return@Thread
                }
                if (paused && !cancelled) {
                    killProcess()
                } else {
                    return@Thread
                }
            }
        }.start()
        return true
    }

    override fun resume() {
        lock.withLock {
            waitingForNetwork = false
            paused = false
            unpaused.signalAll()
        }
        activeFallbackDirectSession.get()?.resume()
    }

    override fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        waitingForNetwork = false
        lock.withLock {
            paused = false
            unpaused.signalAll()
        }
        killProcess()
        return true
    }

    private fun killProcess() {
        try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Throwable) {
        }
        runCatching { activeFfmpegProc.get()?.destroyForcibly() }
        runCatching {
            if (cancelled) activeFallbackDirectSession.get()?.cancel()
            else activeFallbackDirectSession.get()?.pause(waitingForNetwork)
        }
    }

    private fun waitIfPaused() {
        lock.withLock {
            while (paused && !cancelled && !waitingForNetwork) {
                unpaused.await()
            }
        }
    }

    private fun emitStatusIfNew(text: String) {
        if (text.isNotBlank() && text != lastEmittedStatus) {
            lastEmittedStatus = text
            listener.onStatus(text)
        }
    }

    internal fun buildRequest(
        targetUrl: String,
        dir: File,
        attempt: Attempt,
        youtube: Boolean,
        instagram: Boolean,
        infoJsonFile: File? = null,
        fallbackStage: FormatFallbackStage = FormatFallbackStage.PRIMARY_SELECTOR
    ): YoutubeDLRequest {
        val request = if (infoJsonFile != null && infoJsonFile.exists()) {
            YoutubeDLRequest(emptyList<String>()).apply {
                addOption("--load-info-json", infoJsonFile.absolutePath)
            }
        } else {
            YoutubeDLRequest(targetUrl)
        }
        request.addOption("--no-playlist")
        request.addOption("--no-mtime")
        request.addOption("--embed-metadata")
        request.addOption("--continue")
        request.addOption("--retries", "10")
        request.addOption("--fragment-retries", "10")
        request.addOption("--file-access-retries", "5")
        request.addOption("--concurrent-fragments", spec.concurrentFragments.coerceIn(1, 8).toString())
        val isPinterest = targetUrl.contains("pinterest.", true) || targetUrl.contains("pin.it", true)
        if (!isPinterest) {
            request.addOption("--http-chunk-size", "10M")
        }

        if (spec.embedArtwork && (spec.audioOnly || spec.videoContainer != VideoContainer.WEBM)) {
            request.addOption("--embed-thumbnail")
        }
        if (spec.speedLimitKbps > 0) {
            request.addOption("--limit-rate", "${spec.speedLimitKbps}K")
        }

        if (spec.skipCookies) {
            request.addOption("--no-cache-dir")
        }

        val suffix = if (spec.hasPrimaryClip) " clip_${spec.clipStart}-${spec.clipEnd}" else ""
        request.addOption("-o", "${dir.absolutePath}/%(title).50s$suffix [%(id)s].%(ext)s")

        val mergedHeaders = LinkedHashMap<String, String>()
        if (spec.refererUrl.isNotBlank()) mergedHeaders["Referer"] = spec.refererUrl
        if (spec.basicAuthHeader.isNotBlank()) mergedHeaders["Authorization"] = spec.basicAuthHeader
        mergedHeaders.putAll(spec.customHeaders)

        Downloader.addAttemptOptions(
            request = request,
            ctx = ctx,
            attempt = attempt,
            youtube = youtube,
            instagram = instagram,
            targetUrl = targetUrl,
            customHeaders = mergedHeaders,
            userAgentOverride = spec.customUserAgent.takeIf { it.isNotBlank() },
            accountDomainOverride = spec.useAccountDomain
        )

        when (fallbackStage) {
            FormatFallbackStage.UNIVERSAL_BEST -> {
                if (spec.audioOnly) {
                    request.addOption("-f", "ba/b")
                    request.addOption("-x")
                } else {
                    request.addOption("-f", "b/bv*+ba")
                }
            }
            FormatFallbackStage.NO_FORMAT_FILTER -> {
                if (spec.audioOnly) {
                    request.addOption("-x")
                }
            }
            FormatFallbackStage.PRIMARY_SELECTOR -> {
                if (spec.audioOnly) {
                    val fmt = spec.audioFormat.ext
                    if (fmt == "m4a") {
                        request.addOption("-f", "ba[ext=m4a]/ba/b")
                    } else {
                        request.addOption("-f", "ba/b")
                    }
                    request.addOption("-x")
                    request.addOption("--audio-format", fmt)
                    if (fmt != AudioFormat.FLAC.ext) {
                        request.addOption("--audio-quality", "${spec.audioBitrateKbps}K")
                    }
                } else {
                    val h = spec.maxHeight
                    val filter = if (h > 0) "[height<=?$h]" else ""
                    if (isPinterest) {
                        val wFilter = if (h > 0) "[width<=?$h]" else ""
                        request.addOption("-f", "b[ext=mp4]$wFilter/b$wFilter/b[ext=mp4]/b")
                    } else {
                        request.addOption("-f", "bv*$filter+ba/b$filter/b")
                    }
                    if (spec.videoContainer == VideoContainer.MP4) {
                        request.addOption("-S", "res,ext:mp4:m4a")
                        request.addOption("--merge-output-format", "mp4")
                    } else {
                        request.addOption("-S", "res")
                        request.addOption("--merge-output-format", spec.videoContainer.ext)
                        request.addOption("--remux-video", spec.videoContainer.ext)
                    }

                    if (!spec.subtitleLang.isNullOrBlank()) {
                        request.addOption("--write-subs")
                        request.addOption("--write-auto-subs")
                        request.addOption("--sub-langs", spec.subtitleLang)
                        request.addOption("--embed-subs")
                    }
                }
            }
            else -> Unit
        }

        if (spec.hasPrimaryClip) {
            request.addOption(
                "--download-sections",
                "*${clockString(spec.clipStart)}-${clockString(spec.clipEnd)}"
            )
        }
        for ((s, e) in spec.extraClips) {
            if (s >= 0 && e > s) {
                request.addOption(
                    "--download-sections",
                    "*${clockString(s)}-${clockString(e)}"
                )
            }
        }
        return request
    }

    private fun findResult(dir: File): File? {
        val allowed = if (spec.audioOnly) {
            setOf("m4a", "mp3", "opus", "flac", "ogg", "aac")
        } else {
            setOf("mp4", "mkv", "webm", "mov")
        }
        val leftover = Regex("\\.(f[0-9]+|temp)\\.[A-Za-z0-9]+$")
        return dir.listFiles()
            ?.filter {
                it.isFile && it.extension.lowercase() in allowed && !leftover.containsMatchIn(it.name)
            }
            ?.maxByOrNull { it.length() }
    }

    private fun resolveSubfolderAndDisplayName(file: File, fallbackTitle: String): Pair<String, String?> {
        val subfolder = when {
            spec.autoSubfolder && spec.platform.isNotBlank() ->
                FilenameTemplateFormatter.formatSubfolderName(spec.platform)
            spec.profileSubfolder.isNotBlank() -> spec.profileSubfolder
            else -> ""
        }
        val template = spec.filenameTemplate.trim()
        val rawName = file.nameWithoutExtension
        val extractedId = Regex("\\[([A-Za-z0-9_-]{4,})]$")
            .find(rawName)?.groupValues?.getOrNull(1)
            ?: spec.taskId.toString()
        val effectiveTitle = spec.title.ifBlank {
            rawName.substringBeforeLast(" [").ifBlank { fallbackTitle }
        }
        val qualityTag = if (spec.audioOnly) spec.audioFormat.label else "${spec.maxHeight}p"
        val rendered = FilenameTemplateFormatter.formatFilename(
            template = template.ifBlank { "{title}" },
            title = effectiveTitle,
            platform = spec.platform,
            channel = spec.channelName,
            quality = qualityTag,
            id = extractedId
        )
        return subfolder to rendered
    }

    private fun saveProducedFile(file: File, fallbackTitle: String): SavedMediaResult {
        finishing = true
        emitStatusIfNew("جاري المعالجة…")
        val (subfolder, customName) = resolveSubfolderAndDisplayName(file, fallbackTitle)
        return Downloader.saveToDevice(ctx, file, spec.audioOnly, subfolder, customName)
    }

    private fun downloadViaDirectOrFfmpeg(
        dir: File,
        streamUrl: String,
        isStreamManifest: Boolean,
        referer: String,
        userAgent: String,
        cookieHeader: String,
        extraHeaders: Map<String, String>,
        suggestedTitle: String,
        traceEntries: MutableList<String>
    ): SavedMediaResult? {
        val cleanTitle = com.mediaarchiver.security.VeloUrlSecurity.sanitizeFileName(
            suggestedTitle.ifBlank { spec.title }.ifBlank { "velo_media_${spec.taskId}" }
        ).ifBlank { "velo_media_${spec.taskId}" }
        val ext = if (spec.audioOnly) spec.audioFormat.ext else spec.videoContainer.ext
        val destFile = File(dir, "$cleanTitle.$ext")

        val mergedHeaders = LinkedHashMap<String, String>()
        mergedHeaders.putAll(spec.customHeaders)
        mergedHeaders.putAll(extraHeaders)
        if (cookieHeader.isNotBlank()) mergedHeaders["Cookie"] = cookieHeader
        if (referer.isNotBlank()) mergedHeaders["Referer"] = referer
        if (userAgent.isNotBlank()) mergedHeaders["User-Agent"] = userAgent

        if (isStreamManifest || streamUrl.contains(".m3u8", true) || streamUrl.contains(".mpd", true)) {
            emitStatusIfNew("جاري التحميل (FFmpeg)…")
            val ffRes = FFmpegStreamDownloader.downloadCopy(
                ctx = ctx,
                streamUrl = streamUrl,
                destFile = destFile,
                userAgent = userAgent.ifBlank { spec.customUserAgent.ifBlank { Downloader.BROWSER_UA_STRING } },
                refererUrl = referer.ifBlank { spec.refererUrl },
                cookieHeader = cookieHeader,
                customHeaders = mergedHeaders,
                audioOnly = spec.audioOnly,
                clipStartSec = spec.clipStart,
                clipEndSec = spec.clipEnd,
                processHolder = activeFfmpegProc,
                isCancelled = { cancelled || paused || waitingForNetwork },
                onStatus = { emitStatusIfNew(it) },
                onProgress = { listener.onProgress(it) }
            )
            if (cancelled) throw DownloadCancelledException()
            if (waitingForNetwork) throw DownloadWaitingNetworkException()
            if (ffRes.isSuccess) {
                traceEntries.add("FFmpeg-Copy OK -> ${destFile.name} (${destFile.length()} B)")
                return saveProducedFile(ffRes.getOrThrow(), cleanTitle)
            }
            traceEntries.add("FFmpeg-Copy FAIL -> ${ffRes.exceptionOrNull()?.message ?: "unknown"}")
            return null
        }

        // Direct HTTP(S) stream: prefer multi-connection DirectDownloadSession when DB is accessible, fallback to stream copy
        val probeSpec = spec.copy(
            url = streamUrl,
            refererUrl = referer.ifBlank { spec.refererUrl },
            customUserAgent = userAgent.ifBlank { spec.customUserAgent },
            customHeaders = mergedHeaders,
            title = cleanTitle,
            mimeType = if (spec.audioOnly) "audio/${spec.audioFormat.ext}" else "video/mp4"
        )
        val db = runCatching { com.mediaarchiver.data.db.VeloDatabase.getInstance(ctx) }.getOrNull()
        if (db != null) {
            val directAttempt = runCatching {
                val directSess = DirectDownloadSession(
                    ctx = ctx,
                    spec = probeSpec,
                    segmentDao = db.downloadSegmentDao(),
                    taskDao = db.downloadTaskDao(),
                    isNetworkAvailable = isNetworkAvailable,
                    listener = listener
                )
                activeFallbackDirectSession.set(directSess)
                try {
                    directSess.run()
                } finally {
                    activeFallbackDirectSession.compareAndSet(directSess, null)
                }
            }
            if (cancelled) throw DownloadCancelledException()
            if (waitingForNetwork) throw DownloadWaitingNetworkException()
            if (directAttempt.isSuccess) {
                traceEntries.add("DirectDownloadSession OK -> ${cleanTitle}")
                return directAttempt.getOrThrow()
            }
            traceEntries.add("DirectDownloadSession FAIL -> ${directAttempt.exceptionOrNull()?.message ?: "unknown"}")
        }

        emitStatusIfNew("جاري التحميل المباشر…")
        val ok = Downloader.downloadDirectToFile(
            directUrl = streamUrl,
            destFile = destFile,
            referer = referer.ifBlank { spec.refererUrl }.takeIf { it.isNotBlank() },
            speedLimitKbps = spec.speedLimitKbps
        ) { dl, tot ->
            val frac = if (tot > 0) (dl.toFloat() / tot.toFloat()).coerceIn(0f, 1f) else 0f
            listener.onProgress(ProgressUpdate(frac, dl, tot, "", ""))
        }
        if (cancelled) throw DownloadCancelledException()
        if (ok) {
            traceEntries.add("DirectStream OK -> ${destFile.name}")
            return saveProducedFile(destFile, cleanTitle)
        }
        traceEntries.add("DirectStream FAIL")
        return null
    }

    private fun runDumpJsonDirectPick(
        targetUrl: String,
        dir: File,
        attempt: Attempt,
        youtube: Boolean,
        instagram: Boolean,
        traceEntries: MutableList<String>
    ): SavedMediaResult? {
        emitStatusIfNew("جاري استخراج الصيغ مباشرة…")
        val mergedHeaders = LinkedHashMap<String, String>()
        if (spec.refererUrl.isNotBlank()) mergedHeaders["Referer"] = spec.refererUrl
        if (spec.basicAuthHeader.isNotBlank()) mergedHeaders["Authorization"] = spec.basicAuthHeader
        mergedHeaders.putAll(spec.customHeaders)

        val request = YoutubeDLRequest(targetUrl).apply {
            addOption("--dump-single-json")
            addOption("--no-playlist")
            addOption("--skip-download")
            addOption("--no-warnings")
            Downloader.addAttemptOptions(
                request = this,
                ctx = ctx,
                attempt = attempt,
                youtube = youtube,
                instagram = instagram,
                targetUrl = targetUrl,
                customHeaders = mergedHeaders,
                userAgentOverride = spec.customUserAgent.takeIf { it.isNotBlank() },
                accountDomainOverride = spec.useAccountDomain
            )
        }

        val rawOut = runCatching {
            YoutubeDL.getInstance().execute(request, "$processId-dump").out
        }.onFailure { err ->
            traceEntries.add("Stage 4 (--dump-single-json) [${attempt.label()}] FAIL: ${Downloader.extractReason(err)}")
        }.getOrNull() ?: return null

        val formats = FormatFallbackLadder.parseDumpJsonFormats(rawOut)
        val formattedList = FormatFallbackLadder.formatTraceLines(formats)
        if (formattedList.isNotEmpty()) {
            traceEntries.add("Stage 4 formats (${formats.size}):\n  " + formattedList.joinToString("\n  "))
        } else {
            traceEntries.add("Stage 4 (--dump-single-json): 0 formats parsed")
        }

        val picked = FormatFallbackLadder.pickBestDirectFormat(formats, spec.audioOnly) ?: return null
        val isManifest = FormatFallbackLadder.isStreamProtocol(picked.protocol, picked.url, picked.ext)
        val reqUa = picked.httpHeaders.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value
            ?: spec.customUserAgent.ifBlank { Downloader.BROWSER_UA_STRING }
        val reqRef = picked.httpHeaders.entries.firstOrNull { it.key.equals("Referer", true) }?.value
            ?: spec.refererUrl
        val reqCookie = picked.httpHeaders.entries.firstOrNull { it.key.equals("Cookie", true) }?.value.orEmpty()

        traceEntries.add(
            "Stage 4 picked format_id=${picked.formatId} ext=${picked.ext} protocol=${picked.protocol} ${picked.width}x${picked.height}"
        )
        return downloadViaDirectOrFfmpeg(
            dir = dir,
            streamUrl = picked.url,
            isStreamManifest = isManifest,
            referer = reqRef,
            userAgent = reqUa,
            cookieHeader = reqCookie,
            extraHeaders = picked.httpHeaders,
            suggestedTitle = spec.title,
            traceEntries = traceEntries
        )
    }

    override fun run(): SavedMediaResult {
        Downloader.ensureInit(ctx)

        if (!isNetworkAvailable()) {
            throw DownloadWaitingNetworkException()
        }

        if (spec.estimatedBytes > 0L) {
            DirectDownloader.checkAvailableStorage(ctx, spec.estimatedBytes)
        }

        val dir = Downloader.taskDir(ctx, spec.taskId)
        dir.mkdirs()

        val traceEntries = ArrayList<String>()
        val resolvedUrl = Downloader.resolveInstagramUrl(spec.url)
        val youtube = Downloader.isYoutube(resolvedUrl)
        val instagram = Downloader.isInstagram(resolvedUrl)
        val useCookiesForSession = !spec.skipCookies && Downloader.hasCookiesForUrl(ctx, resolvedUrl)

        var savedOk = false
        try {
            // Direct manifest (.m3u8 / .mpd) fast path: copy directly via FFmpeg without invoking yt-dlp page extraction
            val isDirectManifest = resolvedUrl.substringBefore('?').endsWith(".m3u8", true) ||
                resolvedUrl.substringBefore('?').endsWith(".mpd", true) ||
                spec.mimeType.contains("mpegurl", true) ||
                spec.mimeType.contains("dash+xml", true)
            if (isDirectManifest) {
                traceEntries.add("Direct manifest fast-path detected")
                val cookieHdr = if (!spec.skipCookies) {
                    DirectDownloader.buildCookieHeader(ctx, resolvedUrl, skipCookies = false, accountDomain = spec.useAccountDomain)
                } else ""
                val directResult = downloadViaDirectOrFfmpeg(
                    dir = dir,
                    streamUrl = resolvedUrl,
                    isStreamManifest = true,
                    referer = spec.refererUrl,
                    userAgent = spec.customUserAgent,
                    cookieHeader = cookieHdr,
                    extraHeaders = spec.customHeaders,
                    suggestedTitle = spec.title,
                    traceEntries = traceEntries
                )
                if (directResult != null) {
                    savedOk = true
                    return directResult
                }
            }

            // If a raw Pinterest page URL reached DownloadSession directly, resolve it via PinterestResolver first
            if (PinterestParser.isPinterestHost(resolvedUrl) && !PinterestParser.isDirectPinimgMedia(resolvedUrl) && !isDirectManifest) {
                val pinOutcome = runCatching {
                    runBlocking {
                        PinterestResolver().resolve(
                            url = resolvedUrl,
                            ctx = ResolverContext(
                                appContext = ctx,
                                httpClient = DirectDownloader.fastProbeClient,
                                userAgent = spec.customUserAgent.ifBlank { DirectDownloader.DESKTOP_UA },
                                customHeaders = spec.customHeaders,
                                skipCookies = spec.skipCookies,
                                trace = { msg -> traceEntries.add("Pinterest: $msg") }
                            )
                        )
                    }
                }.getOrNull()
                if (pinOutcome is InspectOutcome.YtDlpMedia && !pinOutcome.info.directMediaUrl.isNullOrBlank()) {
                    val chosen = pinOutcome.info.qualities.firstOrNull { !it.isHls && it.streamUrl.isNotBlank() }
                        ?: pinOutcome.info.qualities.firstOrNull { it.streamUrl.isNotBlank() }
                    val streamUrl = chosen?.streamUrl ?: pinOutcome.info.directMediaUrl!!
                    val isHls = chosen?.isHls ?: streamUrl.contains(".m3u8", true)
                    val dlRes = downloadViaDirectOrFfmpeg(
                        dir = dir,
                        streamUrl = streamUrl,
                        isStreamManifest = isHls,
                        referer = "https://www.pinterest.com/",
                        userAgent = chosen?.headers?.get("User-Agent") ?: spec.customUserAgent,
                        cookieHeader = chosen?.headers?.get("Cookie").orEmpty(),
                        extraHeaders = chosen?.headers ?: pinOutcome.info.streamHeaders,
                        suggestedTitle = pinOutcome.info.title,
                        traceEntries = traceEntries
                    )
                    if (dlRes != null) {
                        savedOk = true
                        return dlRes
                    }
                } else if (pinOutcome is InspectOutcome.DirectFile) {
                    val imgRes = downloadViaDirectOrFfmpeg(
                        dir = dir,
                        streamUrl = pinOutcome.file.finalUrl.ifBlank { pinOutcome.file.url },
                        isStreamManifest = false,
                        referer = pinOutcome.file.refererUrl,
                        userAgent = spec.customUserAgent,
                        cookieHeader = "",
                        extraHeaders = pinOutcome.file.customHeaders,
                        suggestedTitle = pinOutcome.file.fileName.substringBeforeLast('.'),
                        traceEntries = traceEntries
                    )
                    if (imgRes != null) {
                        savedOk = true
                        return imgRes
                    }
                }
            }

            val preferred = if (spec.hasPreferred && !(spec.skipCookies && spec.preferredCookies)) {
                Attempt(spec.preferredClient, spec.preferredCookies)
            } else if (youtube) {
                runCatching {
                    val (isSet, pair) = runBlocking { SettingsDataStore(ctx).getLastSuccessfulClientPair() }
                    if (isSet) Attempt(pair.first, pair.second && useCookiesForSession) else null
                }.getOrNull()
            } else null

            val attempts = Downloader.buildAttempts(resolvedUrl, useCookiesForSession, preferred)
            val errors = ArrayList<String>()
            val validInfoJsonFile = spec.infoJsonPath
                .takeIf { it.isNotBlank() && !spec.skipCookies }
                ?.let { File(it) }
                ?.takeIf {
                    it.exists() && it.length() > 128L &&
                        (System.currentTimeMillis() - it.lastModified()) < 2 * 60 * 60 * 1000L
                }
            var tryInfoJsonFirst = validInfoJsonFile != null

            var index = 0
            while (index < attempts.size) {
                val attempt = attempts[index]
                var stage = FormatFallbackStage.PRIMARY_SELECTOR

                while (true) {
                    waitIfPaused()
                    if (cancelled) throw DownloadCancelledException()
                    if (waitingForNetwork || !isNetworkAvailable()) throw DownloadWaitingNetworkException()

                    if (stage == FormatFallbackStage.DUMP_JSON_DIRECT_PICK) {
                        val dumpPickedResult = runDumpJsonDirectPick(
                            targetUrl = resolvedUrl,
                            dir = dir,
                            attempt = attempt,
                            youtube = youtube,
                            instagram = instagram,
                            traceEntries = traceEntries
                        )
                        if (cancelled) throw DownloadCancelledException()
                        if (waitingForNetwork) throw DownloadWaitingNetworkException()
                        if (dumpPickedResult != null) {
                            savedOk = true
                            return dumpPickedResult
                        }
                        break
                    }

                    val usingCachedInfoJson = tryInfoJsonFirst && index == 0 && stage == FormatFallbackStage.PRIMARY_SELECTOR
                    emitStatusIfNew(
                        when {
                            usingCachedInfoJson -> "جاري التحميل…"
                            stage != FormatFallbackStage.PRIMARY_SELECTOR -> "جاري الإصلاح التلقائي للصيغة…"
                            else -> "جاري تحليل الرابط…"
                        }
                    )
                    tracker.onNewProcess()

                    var threw: Throwable? = null
                    try {
                        val request = buildRequest(
                            targetUrl = resolvedUrl,
                            dir = dir,
                            attempt = attempt,
                            youtube = youtube,
                            instagram = instagram,
                            infoJsonFile = if (usingCachedInfoJson) validInfoJsonFile else null,
                            fallbackStage = stage
                        )
                        YoutubeDL.getInstance().execute(request, processId) { percent, _, line ->
                            Downloader.translateYtdlpStatusLine(line)?.let { mapped ->
                                emitStatusIfNew(mapped)
                            }
                            val update = tracker.update(percent, line)
                            listener.onProgress(update)
                            if (percent >= 99.5f &&
                                lastEmittedStatus != "جاري دمج الصوت والفيديو…" &&
                                lastEmittedStatus != "جاري المعالجة…"
                            ) {
                                emitStatusIfNew("جاري المعالجة…")
                            }
                        }
                    } catch (t: Throwable) {
                        threw = t
                    }

                    if (cancelled) throw DownloadCancelledException()
                    if (waitingForNetwork || (!isNetworkAvailable() && paused)) {
                        throw DownloadWaitingNetworkException()
                    }

                    val result = findResult(dir)
                    if (result != null) {
                        if (youtube) {
                            runCatching {
                                runBlocking {
                                    SettingsDataStore(ctx).setLastSuccessfulClient(attempt.client, attempt.useCookies)
                                }
                            }
                        }
                        savedOk = true
                        return saveProducedFile(result, spec.title)
                    }

                    if (waitingForNetwork) throw DownloadWaitingNetworkException()
                    if (paused) continue

                    if (!isNetworkAvailable()) {
                        throw DownloadWaitingNetworkException()
                    }

                    val reason = if (threw != null) {
                        Downloader.extractReason(threw)
                    } else {
                        "No media file produced"
                    }
                    traceEntries.add("Attempt[${attempt.label()}] Stage[$stage] FAIL: $reason")

                    if (usingCachedInfoJson) {
                        tryInfoJsonFirst = false
                        runCatching { validInfoJsonFile?.delete() }
                        errors.add("${attempt.label()} (cached-info): $reason")
                        continue
                    }

                    // Format fallback ladder inside the SAME attempt before switching client or failing
                    if (FormatFallbackLadder.isFormatUnavailableError(reason) || stage == FormatFallbackStage.PRIMARY_SELECTOR) {
                        val next = FormatFallbackLadder.nextStage(stage)
                        if (next != null && next != FormatFallbackStage.GHOST_SNIFFER) {
                            stage = next
                            continue
                        }
                    }

                    errors.add("${attempt.label()}: $reason")
                    if (Downloader.isTerminal(reason)) {
                        index = attempts.size
                    }
                    break
                }
                index++
            }

            // Stage 5: Automatic Headless Ghost Sniffer (12s) before legacy embeds / failure
            val sniffSourceUrl = spec.pageSourceUrl.ifBlank { resolvedUrl }
            if (!cancelled && sniffSourceUrl.startsWith("http", ignoreCase = true)) {
                emitStatusIfNew("جاري الفحص الذكي عبر المتصفح الشبحي…")
                val ghostResult = runCatching {
                    runBlocking {
                        HeadlessGhostSniffer.sniff(
                            ctx = ctx,
                            targetUrl = sniffSourceUrl,
                            timeoutMs = 12_000L,
                            skipCookies = spec.skipCookies
                        )
                    }
                }.getOrNull()
                if (ghostResult != null) {
                    traceEntries.add(ghostResult.traceNote)
                    for (sniffed in ghostResult.items.take(3)) {
                        if (cancelled) throw DownloadCancelledException()
                        val isStream = FormatFallbackLadder.isStreamProtocol("", sniffed.url, "")
                        val dlRes = downloadViaDirectOrFfmpeg(
                            dir = dir,
                            streamUrl = sniffed.url,
                            isStreamManifest = isStream,
                            referer = sniffed.referer.ifBlank { sniffSourceUrl },
                            userAgent = sniffed.userAgent,
                            cookieHeader = sniffed.cookieHeader,
                            extraHeaders = emptyMap(),
                            suggestedTitle = ghostResult.pageTitle.ifBlank { spec.title },
                            traceEntries = traceEntries
                        )
                        if (dlRes != null) {
                            savedOk = true
                            return dlRes
                        }
                    }
                } else {
                    traceEntries.add("Stage 5 GhostSniffer failed/empty")
                }
            }

            // Telegram public post fallback download
            if (Downloader.isTelegram(resolvedUrl) && !spec.audioOnly && !cancelled) {
                val tgInfo = Downloader.inspectTelegramEmbed(resolvedUrl)
                val direct = tgInfo?.directMediaUrl
                if (!direct.isNullOrBlank()) {
                    emitStatusIfNew("جاري التحميل…")
                    val safeName = tgInfo.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(45).ifBlank { "telegram_video" }
                    val dest = File(dir, "$safeName.mp4")
                    val ok = Downloader.downloadDirectToFile(
                        directUrl = direct,
                        destFile = dest,
                        speedLimitKbps = spec.speedLimitKbps
                    ) { dl, tot ->
                        val frac = if (tot > 0) (dl.toFloat() / tot.toFloat()).coerceIn(0f, 1f) else 0f
                        listener.onProgress(ProgressUpdate(frac, dl, tot, "", ""))
                    }
                    if (cancelled) throw DownloadCancelledException()
                    if (ok) {
                        savedOk = true
                        return saveProducedFile(dest, tgInfo.title)
                    }
                }
            }

            // Instagram public embed fallback download
            if (instagram && !spec.audioOnly && !cancelled) {
                val igInfo = Downloader.inspectInstagramEmbed(resolvedUrl)
                val direct = igInfo?.directMediaUrl
                if (!direct.isNullOrBlank()) {
                    emitStatusIfNew("جاري التحميل…")
                    val safeName = igInfo.title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(45).ifBlank { "instagram_reel" }
                    val dest = File(dir, "$safeName.mp4")
                    val ok = Downloader.downloadDirectToFile(
                        directUrl = direct,
                        destFile = dest,
                        referer = "https://www.instagram.com/",
                        speedLimitKbps = spec.speedLimitKbps
                    ) { dl, tot ->
                        val frac = if (tot > 0) (dl.toFloat() / tot.toFloat()).coerceIn(0f, 1f) else 0f
                        listener.onProgress(ProgressUpdate(frac, dl, tot, "", ""))
                    }
                    if (cancelled) throw DownloadCancelledException()
                    if (ok) {
                        savedOk = true
                        return saveProducedFile(dest, igInfo.title)
                    }
                }
            }

            val baseErr = Downloader.summarize(errors, attempts.size.coerceAtLeast(1))
            val friendly = if (com.mediaarchiver.domain.ErrorDiagnostics.isGenuineAuthError(baseErr)) {
                "$baseErr\nتنبيه: يتطلب هذا المحتوى جلسة حساب مسجّلة من الإعدادات ← الحسابات."
            } else baseErr
            val sanitizedTrace = com.mediaarchiver.security.VeloUrlSecurity.redactCookiesAndSecrets(
                com.mediaarchiver.security.VeloUrlSecurity.redactSensitiveUrl(
                    traceEntries.joinToString("\n") { "• $it" }
                )
            )
            throw DownloadFailedException(friendly, traceReport = sanitizedTrace)
        } finally {
            // Forbidden to delete taskDir / .part / .ytdl on pause, network drop, or failure!
            // Only delete after verified MediaStore save or explicit user cancellation.
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }
}
