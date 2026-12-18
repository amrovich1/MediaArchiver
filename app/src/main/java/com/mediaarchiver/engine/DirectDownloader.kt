package com.mediaarchiver.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.mediaarchiver.data.db.DownloadSegmentDao
import com.mediaarchiver.data.db.DownloadSegmentEntity
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.URLDecoder
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

object DirectDownloader {

    internal const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private const val MIN_STORAGE_BUFFER_BYTES = 20L * 1024L * 1024L

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(com.mediaarchiver.security.VeloNetworkSecurity.configurableDns)
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
            .build()
    }

    val fastProbeClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val redirectCountLocal = ThreadLocal<Int>()

    fun buildTunedClient(
        connectTimeoutSec: Int = 20,
        readTimeoutSec: Int = 35,
        maxRedirects: Int = 10
    ): OkHttpClient {
        val cap = maxRedirects.coerceIn(1, 20)
        return httpClient.newBuilder()
            .connectTimeout(connectTimeoutSec.coerceIn(5, 120).toLong(), TimeUnit.SECONDS)
            .readTimeout(readTimeoutSec.coerceIn(5, 180).toLong(), TimeUnit.SECONDS)
            .writeTimeout(readTimeoutSec.coerceIn(5, 180).toLong(), TimeUnit.SECONDS)
            .addInterceptor { chain ->
                redirectCountLocal.set(0)
                try {
                    chain.proceed(chain.request())
                } finally {
                    redirectCountLocal.remove()
                }
            }
            .addNetworkInterceptor { chain ->
                val resp = chain.proceed(chain.request())
                if (resp.code in listOf(301, 302, 303, 307, 308)) {
                    val count = (redirectCountLocal.get() ?: 0) + 1
                    redirectCountLocal.set(count)
                    if (count > cap) {
                        resp.close()
                        throw IOException("Too many redirects (cap=$cap)")
                    }
                }
                resp
            }
            .build()
    }

    fun buildCookieHeader(
        ctx: Context,
        url: String,
        skipCookies: Boolean,
        accountDomain: String = ""
    ): String {
        if (skipCookies) return ""
        val accountDomain = accountDomain.ifBlank {
            FlavorEngineProvider.backend.cookieAliasDomain(url)
        }
        val lookupUrl = if (accountDomain.isNotBlank() && Uri.parse(url).host.orEmpty() != accountDomain) {
            val directFile = VeloSecurePrefs.resolveCookiesFileForUrl(ctx, url, Downloader.cookiesFile(ctx))
            if (directFile != null && directFile.exists()) url else "https://$accountDomain/"
        } else {
            url
        }
        val file = CookieSyncBridge.syncStoreToDisk(ctx, lookupUrl) ?: return ""
        if (!file.exists() || file.length() == 0L) return ""

        val parsedUri = runCatching { Uri.parse(url) }.getOrNull() ?: return ""
        val host = parsedUri.host?.lowercase(Locale.US).orEmpty()
        if (host.isBlank()) return ""
        val path = parsedUri.path?.ifBlank { "/" } ?: "/"
        val isHttps = parsedUri.scheme.equals("https", ignoreCase = true)
        val nowSec = System.currentTimeMillis() / 1000L

        val pairs = ArrayList<String>()
        runCatching {
            file.forEachLine { rawLine ->
                val line = rawLine.trim()
                if (line.isEmpty()) return@forEachLine
                val cleanLine = if (line.startsWith("#HttpOnly_")) {
                    line.removePrefix("#HttpOnly_")
                } else if (line.startsWith("#")) {
                    return@forEachLine
                } else {
                    line
                }
                val parts = cleanLine.split('\t')
                if (parts.size < 7) return@forEachLine
                val domain = parts[0].trim().lowercase(Locale.US).removePrefix(".")
                val cookiePath = parts[2].trim().ifBlank { "/" }
                val secure = parts[3].trim().equals("TRUE", ignoreCase = true)
                val expiry = parts[4].trim().toLongOrNull() ?: 0L
                val name = parts[5].trim()
                val value = parts[6].trim()

                if (name.isBlank()) return@forEachLine
                if (secure && !isHttps) return@forEachLine
                if (expiry in 1 until nowSec) return@forEachLine
                val domainMatch = host == domain || host.endsWith(".$domain") ||
                    (accountDomain.isNotBlank() && (accountDomain == domain || accountDomain.endsWith(".$domain")))
                val pathMatch = path.startsWith(cookiePath)
                if (domainMatch && pathMatch) {
                    pairs.add("$name=$value")
                }
            }
        }
        return pairs.joinToString("; ")
    }

    fun probeUrl(
        ctx: Context,
        url: String,
        referer: String = "",
        skipCookies: Boolean = false,
        fastTimeout: Boolean = false,
        customHeaders: Map<String, String> = emptyMap(),
        userAgent: String = DESKTOP_UA,
        basicAuthHeader: String = "",
        accountDomain: String = "",
        clientOverride: OkHttpClient? = null
    ): DirectFileInfo {
        val client = clientOverride ?: if (fastTimeout) fastProbeClient else httpClient
        val cookieHeader = buildCookieHeader(ctx, url, skipCookies, accountDomain)
        val ua = if (!skipCookies) {
            CookieSyncBridge.resolveEffectiveUserAgent(ctx, url, userAgent.ifBlank { DESKTOP_UA })
        } else {
            userAgent.ifBlank { DESKTOP_UA }
        }

        fun executeRequest(method: String, rangeHeader: String? = null): Response {
            val builder = Request.Builder()
                .url(url)
                .header("User-Agent", ua)
                .header("Accept", "*/*")
            customHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() && !k.equals("User-Agent", true)) {
                    builder.header(k.trim(), v.trim())
                }
            }
            if (referer.isNotBlank()) builder.header("Referer", referer)
            if (basicAuthHeader.isNotBlank()) builder.header("Authorization", basicAuthHeader)
            if (cookieHeader.isNotBlank()) builder.header("Cookie", cookieHeader)
            if (rangeHeader != null) builder.header("Range", rangeHeader)
            if (method == "HEAD") {
                builder.head()
            } else {
                builder.get()
            }
            return client.newCall(builder.build()).execute()
        }

        var response: Response? = null
        try {
            val headAttempt = runCatching { executeRequest("HEAD") }.getOrNull()
            if (headAttempt != null && headAttempt.isSuccessful) {
                response = headAttempt
            } else {
                headAttempt?.close()
                val rangeAttempt = runCatching { executeRequest("GET", "bytes=0-0") }.getOrNull()
                if (rangeAttempt != null && (rangeAttempt.isSuccessful || rangeAttempt.code == 206)) {
                    response = rangeAttempt
                } else {
                    rangeAttempt?.close()
                    response = executeRequest("GET", null)
                }
            }

            val resp = response ?: throw IOException("No response received")
            if (!resp.isSuccessful && resp.code != 206) {
                throw IOException("HTTP ${resp.code}")
            }

            val finalUrl = resp.request.url.toString()
            if (!skipCookies) {
                CookieSyncBridge.mergeResponseCookies(ctx, finalUrl, resp.headers("Set-Cookie"))
            }
            val rawMime = resp.header("Content-Type")
                ?.substringBefore(';')
                ?.trim()
                ?.lowercase(Locale.US)
                .orEmpty()
            val contentRange = resp.header("Content-Range").orEmpty()
            val contentLength = when {
                resp.code == 206 -> parseTotalFromContentRange(contentRange)
                else -> resp.header("Content-Length")?.toLongOrNull() ?: -1L
            }.coerceAtLeast(-1L)

            val acceptRanges = resp.header("Accept-Ranges").orEmpty()
            val supportsRange = (
                resp.code == 206 ||
                    acceptRanges.contains("bytes", ignoreCase = true) ||
                    contentRange.startsWith("bytes ", ignoreCase = true)
                ) && contentLength > 0L

            val etag = resp.header("ETag").orEmpty().trim()
            val lastModified = resp.header("Last-Modified").orEmpty().trim()
            val disposition = resp.header("Content-Disposition").orEmpty()
            val fileName = resolveFileName(disposition, finalUrl, rawMime)
            val resolvedMime = rawMime.ifBlank {
                val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
            }

            return DirectFileInfo(
                url = url,
                finalUrl = finalUrl,
                fileName = fileName,
                mimeType = resolvedMime,
                contentLength = if (contentLength > 0L) contentLength else 0L,
                supportsRange = supportsRange,
                etag = etag,
                lastModified = lastModified,
                platform = detectPlatform(finalUrl),
                refererUrl = referer,
                customHeaders = customHeaders,
                detectedCategory = DownloadFileCategory.classify(
                    url = finalUrl,
                    mimeType = resolvedMime,
                    fileName = fileName,
                    engineKind = com.mediaarchiver.data.db.EngineKind.DIRECT
                )
            )
        } finally {
            runCatching { response?.close() }
        }
    }

    fun probeUrlOptional(
        ctx: Context,
        url: String,
        referer: String = "",
        skipCookies: Boolean = false,
        fastTimeout: Boolean = true,
        customHeaders: Map<String, String> = emptyMap(),
        userAgent: String = DESKTOP_UA,
        basicAuthHeader: String = "",
        accountDomain: String = ""
    ): DirectFileInfo? = runCatching {
        probeUrl(
            ctx = ctx,
            url = url,
            referer = referer,
            skipCookies = skipCookies,
            fastTimeout = fastTimeout,
            customHeaders = customHeaders,
            userAgent = userAgent,
            basicAuthHeader = basicAuthHeader,
            accountDomain = accountDomain
        )
    }.getOrNull()

    private fun parseTotalFromContentRange(contentRange: String): Long {
        // e.g. "bytes 0-0/1048576"
        val slash = contentRange.lastIndexOf('/')
        if (slash < 0 || slash >= contentRange.length - 1) return -1L
        val raw = contentRange.substring(slash + 1).trim()
        return raw.toLongOrNull() ?: -1L
    }

    fun resolveFileName(contentDisposition: String, url: String, mimeType: String): String {
        var rawName: String? = null

        if (contentDisposition.isNotBlank()) {
            val extStar = Regex("""filename\*\s*=\s*(?:UTF-8''|utf-8''|)([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                .find(contentDisposition)?.groupValues?.getOrNull(1)
            if (!extStar.isNullOrBlank()) {
                rawName = runCatching {
                    URLDecoder.decode(extStar.trim().trim('"', '\''), "UTF-8")
                }.getOrNull()
            }
            if (rawName.isNullOrBlank()) {
                val plain = Regex("""filename\s*=\s*"([^"]+)"|filename\s*=\s*([^;\r\n]+)""", RegexOption.IGNORE_CASE)
                    .find(contentDisposition)
                rawName = (plain?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?: plain?.groupValues?.getOrNull(2))
                    ?.trim()
                    ?.trim('"', '\'')
            }
        }

        if (rawName.isNullOrBlank()) {
            val pathSegment = runCatching {
                Uri.parse(url).lastPathSegment
            }.getOrNull()
            if (!pathSegment.isNullOrBlank()) {
                rawName = runCatching { URLDecoder.decode(pathSegment, "UTF-8") }.getOrDefault(pathSegment)
            }
        }

        var cleaned = rawName.orEmpty()
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .trim()
            .take(120)

        if (cleaned.isBlank()) {
            cleaned = "velo_file_${System.currentTimeMillis()}"
        }

        val currentExt = cleaned.substringAfterLast('.', "").lowercase(Locale.US)
        val hasValidExt = currentExt.isNotBlank() && currentExt.length <= 6 && currentExt.all { it.isLetterOrDigit() }
        if (!hasValidExt) {
            val mappedExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
                ?: inferExtensionFromMime(mimeType)
            if (!mappedExt.isNullOrBlank()) {
                cleaned = "$cleaned.$mappedExt"
            }
        }
        return cleaned
    }

    private fun inferExtensionFromMime(mime: String): String? = when (mime.lowercase(Locale.US)) {
        "image/jpeg", "image/jpg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/gif" -> "gif"
        "image/avif" -> "avif"
        "application/pdf" -> "pdf"
        "application/zip" -> "zip"
        "application/vnd.android.package-archive" -> "apk"
        "video/mp4" -> "mp4"
        "audio/mpeg" -> "mp3"
        "audio/mp4" -> "m4a"
        else -> null
    }

    fun checkAvailableStorage(ctx: Context, requiredBytes: Long) {
        if (requiredBytes <= 0L) return
        val tmpRoot = Downloader.tempRoot(ctx).apply { mkdirs() }
        val tmpAvail = runCatching { StatFs(tmpRoot.path).availableBytes }.getOrDefault(Long.MAX_VALUE)
        val extAvail = runCatching {
            StatFs(Environment.getExternalStorageDirectory().path).availableBytes
        }.getOrDefault(Long.MAX_VALUE)
        val available = minOf(tmpAvail, extAvail)
        if (available < requiredBytes + MIN_STORAGE_BUFFER_BYTES) {
            throw DownloadFailedException("No space left on device (${formatBytes(available)} free, need ${formatBytes(requiredBytes)})")
        }
    }

    fun saveDirectToDownloads(
        ctx: Context,
        sourceFile: File,
        mimeType: String,
        preferredName: String,
        subfolder: String = "",
        existsPolicy: FileExistsPolicy = FileExistsPolicy.AUTO_RENAME
    ): SavedMediaResult {
        val cleanBase = VeloUrlSecurity.sanitizeFileName(preferredName.substringBeforeLast('.'))
            .ifBlank { "velo_download" }
        val extFromName = preferredName.substringAfterLast('.', "").lowercase(Locale.US)
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?: inferExtensionFromMime(mimeType)
        val ext = when {
            extFromName.isNotBlank() && extFromName.length <= 6 && extFromName.all { it.isLetterOrDigit() } -> extFromName
            !extFromMime.isNullOrBlank() -> extFromMime
            else -> ""
        }

        val cleanSub = subfolder
            .split('/')
            .map { VeloUrlSecurity.sanitizeFileName(it) }
            .filter { it.isNotBlank() }
            .joinToString("/")
        val relativePath = if (cleanSub.isNotBlank()) {
            "${Environment.DIRECTORY_DOWNLOADS}/Velo/$cleanSub"
        } else {
            "${Environment.DIRECTORY_DOWNLOADS}/Velo"
        }
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val resolver = ctx.contentResolver

        val initialName = if (ext.isNotBlank()) "$cleanBase.$ext" else cleanBase
        var finalDisplayName = initialName

        if (existsPolicy == FileExistsPolicy.REPLACE) {
            runCatching {
                resolver.delete(
                    collection,
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ? AND (${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?)",
                    arrayOf(finalDisplayName, "$relativePath/", relativePath)
                )
            }
        } else {
            // AUTO_RENAME (default) or ASK fallback: avoid overwriting existing files
            val existingNames = HashSet<String>()
            runCatching {
                resolver.query(
                    collection,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    "${MediaStore.MediaColumns.RELATIVE_PATH} = ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                    arrayOf("$relativePath/", relativePath),
                    null
                )?.use { cursor ->
                    val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                    while (cursor.moveToNext() && idx >= 0) {
                        cursor.getString(idx)?.let { existingNames.add(it.lowercase(Locale.US)) }
                    }
                }
            }
            if (finalDisplayName.lowercase(Locale.US) in existingNames) {
                var counter = 1
                while (counter <= 999) {
                    val candidate = if (ext.isNotBlank()) "${cleanBase}_$counter.$ext" else "${cleanBase}_$counter"
                    if (candidate.lowercase(Locale.US) !in existingNames) {
                        finalDisplayName = candidate
                        break
                    }
                    counter++
                }
            }
        }

        val effectiveMime = mimeType.takeIf { it.isNotBlank() && it != "application/octet-stream" }
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, finalDisplayName)
            put(MediaStore.MediaColumns.MIME_TYPE, effectiveMime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }

        val uri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create MediaStore entry in $relativePath")

        try {
            val out = resolver.openOutputStream(uri)
                ?: throw IllegalStateException("Could not open MediaStore stream")
            out.use { output ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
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
            fileSizeBytes = sourceFile.length()
        )
    }

    data class RefreshedLinkResult(
        val url: String,
        val engineKind: com.mediaarchiver.data.db.EngineKind,
        val refererUrl: String = "",
        val headersJson: String = "",
        val mimeType: String = "",
        val targetFormat: String = "mp4",
        val traceReport: String = ""
    )

    private fun serializeHeadersMap(headers: Map<String, String>): String {
        if (headers.isEmpty()) return ""
        val obj = org.json.JSONObject()
        headers.forEach { (k, v) ->
            if (k.isNotBlank() && v.isNotBlank()) obj.put(k.trim(), v.trim())
        }
        return if (obj.length() > 0) obj.toString() else ""
    }

    suspend fun refreshExpiredLinkDetailed(
        ctx: Context,
        pageUrl: String,
        originalTitle: String,
        preferredHeight: Int = 0
    ): RefreshedLinkResult? {
        if (pageUrl.isBlank()) return null
        val outcome = runCatching {
            LinkRouter.inspect(ctx, pageUrl, bypassCache = true)
        }.getOrNull() ?: return null
        val normalizedTarget = originalTitle.substringBeforeLast('.').lowercase(Locale.US)
        return when (outcome) {
            is InspectOutcome.DirectFile -> {
                val resolvedUrl = outcome.file.finalUrl.ifBlank { outcome.file.url }
                val ext = outcome.file.fileName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank { "bin" }
                RefreshedLinkResult(
                    url = resolvedUrl,
                    engineKind = if (resolvedUrl.startsWith("ftp://", ignoreCase = true)) {
                        com.mediaarchiver.data.db.EngineKind.FTP
                    } else {
                        com.mediaarchiver.data.db.EngineKind.DIRECT
                    },
                    refererUrl = outcome.file.refererUrl.ifBlank { pageUrl },
                    headersJson = serializeHeadersMap(outcome.file.customHeaders),
                    mimeType = outcome.file.mimeType,
                    targetFormat = ext,
                    traceReport = outcome.traceReport
                )
            }
            is InspectOutcome.PageMedia -> {
                val match = outcome.page.items.firstOrNull {
                    it.fileName.substringBeforeLast('.').lowercase(Locale.US) == normalizedTarget
                } ?: outcome.page.items.maxByOrNull { it.sizeBytes } ?: return null
                val ext = match.fileName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank { "jpg" }
                RefreshedLinkResult(
                    url = match.url,
                    engineKind = com.mediaarchiver.data.db.EngineKind.DIRECT,
                    refererUrl = match.refererUrl.ifBlank { pageUrl },
                    headersJson = "",
                    mimeType = match.mimeType,
                    targetFormat = ext,
                    traceReport = outcome.traceReport
                )
            }
            is InspectOutcome.YtDlpMedia -> {
                val info = outcome.info
                val pickedQuality = if (preferredHeight > 0) {
                    info.qualities.firstOrNull { it.height == preferredHeight && it.isMp4 && !it.isHls && it.streamUrl.isNotBlank() }
                        ?: info.qualities.firstOrNull { it.height == preferredHeight && it.streamUrl.isNotBlank() }
                        ?: info.qualities.filter { it.isMp4 && !it.isHls && it.streamUrl.isNotBlank() }.maxByOrNull { it.height }
                        ?: info.qualities.firstOrNull { it.streamUrl.isNotBlank() }
                } else {
                    info.qualities.filter { it.isMp4 && !it.isHls && it.streamUrl.isNotBlank() }.maxByOrNull { it.height }
                        ?: info.qualities.firstOrNull { it.streamUrl.isNotBlank() }
                }
                val directStream = pickedQuality?.streamUrl?.takeIf { it.isNotBlank() }
                    ?: info.directMediaUrl?.takeIf { it.isNotBlank() }
                val mergedHeaders = LinkedHashMap<String, String>().apply {
                    putAll(info.streamHeaders)
                    pickedQuality?.headers?.let { putAll(it) }
                }
                val ref = pickedQuality?.refererUrl?.ifBlank { info.refererUrl }?.ifBlank { pageUrl }
                    ?: info.refererUrl.ifBlank { pageUrl }
                if (directStream != null) {
                    val lowerNoQuery = directStream.substringBefore('?').lowercase(Locale.US)
                    val isAdaptive = pickedQuality?.isHls == true ||
                        lowerNoQuery.endsWith(".m3u8") ||
                        lowerNoQuery.endsWith(".mpd")
                    RefreshedLinkResult(
                        url = directStream,
                        engineKind = if (isAdaptive) {
                            com.mediaarchiver.data.db.EngineKind.YTDLP
                        } else {
                            com.mediaarchiver.data.db.EngineKind.DIRECT
                        },
                        refererUrl = ref,
                        headersJson = serializeHeadersMap(mergedHeaders),
                        mimeType = if (isAdaptive) "application/x-mpegURL" else "video/mp4",
                        targetFormat = "mp4",
                        traceReport = outcome.traceReport
                    )
                } else {
                    RefreshedLinkResult(
                        url = info.url.ifBlank { pageUrl },
                        engineKind = com.mediaarchiver.data.db.EngineKind.YTDLP,
                        refererUrl = ref,
                        headersJson = serializeHeadersMap(mergedHeaders),
                        mimeType = "",
                        targetFormat = "mp4",
                        traceReport = outcome.traceReport
                    )
                }
            }
            is InspectOutcome.TorrentMedia -> null
        }
    }

    suspend fun refreshExpiredLink(
        ctx: Context,
        pageUrl: String,
        originalTitle: String
    ): Pair<String, String>? {
        val detailed = refreshExpiredLinkDetailed(ctx, pageUrl, originalTitle) ?: return null
        return detailed.url to detailed.traceReport
    }

    fun saveSharedImagesToDownloads(ctx: Context, uris: List<Uri>): Int {
        if (uris.isEmpty()) return 0
        var savedCount = 0
        val resolver = ctx.contentResolver
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val relativePath = "${Environment.DIRECTORY_DOWNLOADS}/Velo"

        for ((index, sourceUri) in uris.withIndex()) {
            runCatching {
                val rawMime = resolver.getType(sourceUri).orEmpty().ifBlank { "image/jpeg" }
                var displayName = ""
                resolver.query(sourceUri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) displayName = cursor.getString(idx).orEmpty()
                        }
                    }
                val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
                    .takeIf { it.isNotBlank() && it.length <= 5 }
                    ?: MimeTypeMap.getSingleton().getExtensionFromMimeType(rawMime)
                    ?: "jpg"
                val baseName = FilenameTemplateFormatter.sanitizeSegment(
                    displayName.substringBeforeLast('.').ifBlank {
                        "shared_image_${System.currentTimeMillis()}_${index + 1}"
                    }
                )
                val finalName = "$baseName.$ext"

                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, finalName)
                    put(MediaStore.MediaColumns.MIME_TYPE, rawMime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val destUri = resolver.insert(collection, values) ?: return@runCatching
                try {
                    resolver.openInputStream(sourceUri)?.use { input ->
                        resolver.openOutputStream(destUri)?.use { output ->
                            input.copyTo(output, bufferSize = 32 * 1024)
                        } ?: throw IOException("Cannot open output stream")
                    } ?: throw IOException("Cannot open input stream")

                    val done = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(destUri, done, null, null)
                    savedCount++
                } catch (t: Throwable) {
                    runCatching { resolver.delete(destUri, null, null) }
                    throw t
                }
            }
        }
        return savedCount
    }
}

class DirectDownloadSession(
    private val ctx: Context,
    private val spec: DownloadSpec,
    private val segmentDao: DownloadSegmentDao,
    private val taskDao: DownloadTaskDao,
    private val isNetworkAvailable: () -> Boolean,
    private val listener: DownloadSession.Listener
) : ActiveDownloadSession {

    private val lock = ReentrantLock()
    private val unpaused = lock.newCondition()

    @Volatile
    private var paused = false

    @Volatile
    private var waitingForNetwork = false

    @Volatile
    private var cancelled = false

    @Volatile
    private var finishing = false

    private val activeCalls = Collections.synchronizedSet(HashSet<Call>())

    private val tunedClient: OkHttpClient by lazy {
        DirectDownloader.buildTunedClient(
            connectTimeoutSec = spec.connectTimeoutSec,
            readTimeoutSec = spec.readTimeoutSec,
            maxRedirects = spec.maxRedirects
        )
    }

    private val effectiveUserAgent: String
        get() = if (!spec.skipCookies) {
            CookieSyncBridge.resolveEffectiveUserAgent(
                ctx,
                spec.url,
                spec.customUserAgent.ifBlank { DirectDownloader.DESKTOP_UA }
            )
        } else {
            spec.customUserAgent.ifBlank { DirectDownloader.DESKTOP_UA }
        }

    private val maxSegmentRetries: Int
        get() = spec.maxRetries.coerceIn(1, 30)

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        this.waitingForNetwork = waitingForNetwork
        paused = true
        abortActiveCalls()
        return true
    }

    override fun resume() {
        lock.withLock {
            waitingForNetwork = false
            paused = false
            unpaused.signalAll()
        }
    }

    override fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        waitingForNetwork = false
        lock.withLock {
            paused = false
            unpaused.signalAll()
        }
        abortActiveCalls()
        return true
    }

    private fun abortActiveCalls() {
        val snapshot = synchronized(activeCalls) { activeCalls.toList() }
        snapshot.forEach { call ->
            runCatching { call.cancel() }
        }
    }

    override fun run(): SavedMediaResult {
        val dir = Downloader.taskDir(ctx, spec.taskId)
        dir.mkdirs()
        val partFile = File(dir, "payload.part")
        var savedOk = false

        try {
            if (!isNetworkAvailable()) {
                throw DownloadWaitingNetworkException()
            }

            listener.onStatus("جاري تحليل الرابط…")
            val candidateUrls = (listOf(spec.url) + spec.mirrors).filter { it.isNotBlank() }.distinct()
            var probe: DirectFileInfo? = null
            var lastProbeErr: Throwable? = null
            for (candidateUrl in candidateUrls) {
                try {
                    probe = DirectDownloader.probeUrl(
                        ctx = ctx,
                        url = candidateUrl,
                        referer = spec.refererUrl,
                        skipCookies = spec.skipCookies,
                        fastTimeout = false,
                        customHeaders = spec.customHeaders,
                        userAgent = effectiveUserAgent,
                        basicAuthHeader = spec.basicAuthHeader,
                        accountDomain = spec.useAccountDomain,
                        clientOverride = tunedClient
                    )
                    break
                } catch (e: IOException) {
                    lastProbeErr = e
                    if (cancelled) throw DownloadCancelledException()
                    if (waitingForNetwork || !isNetworkAvailable()) throw DownloadWaitingNetworkException()
                }
            }
            val resolvedProbe = probe ?: throw DownloadFailedException(
                lastProbeErr?.message ?: "Network probe failed"
            )

            val totalBytes = resolvedProbe.contentLength.coerceAtLeast(0L)
            val effectiveUrl = resolvedProbe.finalUrl.ifBlank { spec.url }
            val effectiveMime = resolvedProbe.mimeType.ifBlank { spec.mimeType }
            val cookieHeader = DirectDownloader.buildCookieHeader(
                ctx = ctx,
                url = effectiveUrl,
                skipCookies = spec.skipCookies,
                accountDomain = spec.useAccountDomain
            )

            runBlocking {
                taskDao.updateDirectMeta(
                    id = spec.taskId,
                    etag = resolvedProbe.etag,
                    lastModified = resolvedProbe.lastModified,
                    mimeType = effectiveMime,
                    supportsRange = resolvedProbe.supportsRange,
                    totalBytes = totalBytes
                )
            }

            var existingSegments = runBlocking { segmentDao.getByTaskId(spec.taskId) }
            val existingCompletedBytes = if (partFile.exists()) {
                existingSegments.sumOf { (it.currentOffset - it.startByte).coerceAtLeast(0L) }
            } else 0L

            if (totalBytes > 0L) {
                val remaining = (totalBytes - existingCompletedBytes).coerceAtLeast(0L)
                DirectDownloader.checkAvailableStorage(ctx, remaining)
            }

            // Validate saved segments match current server resource validator
            if (existingSegments.isNotEmpty()) {
                val etagMismatch = spec.etag.isNotBlank() && resolvedProbe.etag.isNotBlank() && spec.etag != resolvedProbe.etag
                val modMismatch = spec.lastModified.isNotBlank() && resolvedProbe.lastModified.isNotBlank() && spec.lastModified != resolvedProbe.lastModified
                val sizeMismatch = totalBytes > 0L && existingSegments.last().endByte != totalBytes - 1L
                if (!partFile.exists() || etagMismatch || modMismatch || sizeMismatch || !resolvedProbe.supportsRange) {
                    runBlocking { segmentDao.deleteByTaskId(spec.taskId) }
                    if (partFile.exists() && (etagMismatch || modMismatch || sizeMismatch || !resolvedProbe.supportsRange)) {
                        partFile.delete()
                    }
                    existingSegments = emptyList()
                }
            }

            val cappedParts = minOf(spec.directSegments, spec.maxConnectionsPerHost).coerceIn(1, 16)
            var segments = existingSegments
            if (segments.isEmpty()) {
                segments = createAndPersistSegments(
                    partFile = partFile,
                    totalBytes = totalBytes,
                    supportsRange = resolvedProbe.supportsRange,
                    requestedParts = cappedParts
                )
            }

            listener.onStatus("جاري التحميل…")

            var singleStreamRestart = false
            runSegmentLoop(
                partFile = partFile,
                targetUrl = effectiveUrl,
                probe = resolvedProbe,
                cookieHeader = cookieHeader,
                initialSegments = segments,
                onRestartSingleStream = { singleStreamRestart = true }
            )

            if (singleStreamRestart) {
                if (cancelled) throw DownloadCancelledException()
                if (waitingForNetwork) throw DownloadWaitingNetworkException()
                runBlocking { segmentDao.deleteByTaskId(spec.taskId) }
                partFile.delete()
                val singleSeg = createAndPersistSegments(
                    partFile = partFile,
                    totalBytes = totalBytes,
                    supportsRange = false,
                    requestedParts = 1
                )
                runSegmentLoop(
                    partFile = partFile,
                    targetUrl = effectiveUrl,
                    probe = resolvedProbe.copy(supportsRange = false),
                    cookieHeader = cookieHeader,
                    initialSegments = singleSeg,
                    onRestartSingleStream = {}
                )
            }

            if (cancelled) throw DownloadCancelledException()
            if (waitingForNetwork || !isNetworkAvailable()) throw DownloadWaitingNetworkException()

            // Verify file integrity before saving
            if (totalBytes > 0L && partFile.length() != totalBytes) {
                throw DownloadFailedException(
                    "File size mismatch (${partFile.length()} of $totalBytes bytes)"
                )
            }
            if (!partFile.exists() || partFile.length() <= 0L) {
                throw DownloadFailedException("Downloaded file is empty")
            }

            finishing = true
            val checksumResult = verifyChecksumIfRequested(partFile)
            listener.onStatus("جاري المعالجة…")

            val preferredName = resolveFinalDisplayName(spec, resolvedProbe)
            val targetSubfolder = spec.profileSubfolder.ifBlank { spec.profileCategory.defaultSubfolder }
            val saved = DirectDownloader.saveDirectToDownloads(
                ctx = ctx,
                sourceFile = partFile,
                mimeType = effectiveMime,
                preferredName = preferredName,
                subfolder = targetSubfolder,
                existsPolicy = spec.existsPolicy
            )
            savedOk = true
            runBlocking { segmentDao.deleteByTaskId(spec.taskId) }
            return saved.copy(checksumStatus = checksumResult)
        } finally {
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }

    private fun verifyChecksumIfRequested(file: File): String {
        val expected = spec.expectedChecksum.trim()
        if (expected.isBlank()) return ""
        listener.onStatus("جاري التحقق من السلامة…")
        val ok = VeloUrlSecurity.verifyChecksum(file, expected, spec.checksumAlgorithm)
        if (!ok) {
            throw DownloadFailedException(
                "فشل التحقق من Checksum (${spec.checksumAlgorithm.ifBlank { VeloUrlSecurity.detectChecksumAlgorithm(expected) }})"
            )
        }
        return "VERIFIED"
    }

    private fun resolveFinalDisplayName(spec: DownloadSpec, probe: DirectFileInfo): String {
        val rawPreferred = spec.title.ifBlank { probe.fileName }
        val extFromProbe = probe.fileName.substringAfterLast('.', "").lowercase(Locale.US)
        val currentExt = rawPreferred.substringAfterLast('.', "").lowercase(Locale.US)
        return if (currentExt.isBlank() || currentExt.length > 6 || !currentExt.all { it.isLetterOrDigit() }) {
            if (extFromProbe.isNotBlank()) "$rawPreferred.$extFromProbe" else rawPreferred
        } else {
            rawPreferred
        }
    }

    private fun createAndPersistSegments(
        partFile: File,
        totalBytes: Long,
        supportsRange: Boolean,
        requestedParts: Int
    ): List<DownloadSegmentEntity> {
        val partCount = when {
            !supportsRange || totalBytes <= 0L -> 1
            totalBytes < 2L * 1024L * 1024L -> 1
            totalBytes < 8L * 1024L * 1024L -> requestedParts.coerceIn(1, 4)
            else -> requestedParts.coerceIn(1, 16)
        }

        RandomAccessFile(partFile, "rw").use { raf ->
            if (totalBytes > 0L) {
                raf.setLength(totalBytes)
            } else {
                raf.setLength(0L)
            }
        }

        val draftSegments = if (totalBytes <= 0L || partCount == 1) {
            listOf(
                DownloadSegmentEntity(
                    taskId = spec.taskId,
                    segmentIndex = 0,
                    startByte = 0L,
                    endByte = if (totalBytes > 0L) totalBytes - 1L else -1L,
                    currentOffset = 0L,
                    completed = false
                )
            )
        } else {
            val chunkSize = totalBytes / partCount
            (0 until partCount).map { idx ->
                val start = idx * chunkSize
                val end = if (idx == partCount - 1) totalBytes - 1L else ((idx + 1) * chunkSize - 1L)
                DownloadSegmentEntity(
                    taskId = spec.taskId,
                    segmentIndex = idx,
                    startByte = start,
                    endByte = end,
                    currentOffset = start,
                    completed = false
                )
            }
        }

        return runBlocking {
            val insertedIds = segmentDao.insertAll(draftSegments)
            draftSegments.mapIndexed { idx, seg ->
                seg.copy(id = insertedIds[idx])
            }
        }
    }

    private fun runSegmentLoop(
        partFile: File,
        targetUrl: String,
        probe: DirectFileInfo,
        cookieHeader: String,
        initialSegments: List<DownloadSegmentEntity>,
        onRestartSingleStream: () -> Unit
    ) {
        val totalBytes = probe.contentLength.coerceAtLeast(0L)
        val offsets = Collections.synchronizedMap(HashMap<Long, AtomicLong>())
        val endBytesMap = Collections.synchronizedMap(HashMap<Long, AtomicLong>())
        val completedFlags = Collections.synchronizedMap(HashMap<Long, AtomicBoolean>())
        val coordinator = WorkStealingRangeCoordinator()
        initialSegments.forEach { seg ->
            val off = AtomicLong(seg.currentOffset)
            val endAtom = AtomicLong(seg.endByte)
            val doneAtom = AtomicBoolean(seg.completed)
            offsets[seg.id] = off
            endBytesMap[seg.id] = endAtom
            completedFlags[seg.id] = doneAtom
            coordinator.registerSlot(
                id = seg.id,
                startByte = seg.startByte,
                endByte = seg.endByte,
                currentOffset = off,
                completed = doneAtom
            )
        }
        val activeSlots = Collections.synchronizedList(initialSegments.toMutableList())
        val failureRef = AtomicReference<Throwable?>(null)
        val needsRestart = AtomicBoolean(false)

        fun computeDownloaded(): Long = activeSlots.toList().sumOf { seg ->
            val curr = offsets[seg.id]?.get() ?: seg.currentOffset
            (curr - seg.startByte).coerceAtLeast(0L)
        }

        fun computeSegmentFractions(): List<Float> = initialSegments.map { seg ->
            val effectiveEnd = endBytesMap[seg.id]?.get() ?: seg.endByte
            val len = if (effectiveEnd >= seg.startByte) (effectiveEnd - seg.startByte + 1L) else 0L
            if (len <= 0L) {
                if (completedFlags[seg.id]?.get() == true) 1f else 0f
            } else {
                val done = ((offsets[seg.id]?.get() ?: seg.currentOffset) - seg.startByte).coerceAtLeast(0L)
                (done.toDouble() / len.toDouble()).toFloat().coerceIn(0f, 1f)
            }
        }

        runBlocking(Dispatchers.IO) {
            var lastSpeedSampleBytes = computeDownloaded()
            var lastSpeedSampleMs = System.currentTimeMillis()
            var lastSpeedBps = 0L

            val tickerJob = launch {
                while (isActive) {
                    delay(900L)
                    if (cancelled || paused) continue

                    // Persist every original Room segment's current offset & potentially shrunk endByte once per tick
                    for (seg in initialSegments) {
                        val curr = offsets[seg.id]?.get() ?: seg.currentOffset
                        val done = completedFlags[seg.id]?.get() ?: seg.completed
                        runCatching { segmentDao.updateProgress(seg.id, curr, done) }
                    }

                    val now = System.currentTimeMillis()
                    val dl = computeDownloaded()
                    val dtMs = (now - lastSpeedSampleMs).coerceAtLeast(1L)
                    val deltaBytes = (dl - lastSpeedSampleBytes).coerceAtLeast(0L)
                    lastSpeedBps = (deltaBytes * 1000L) / dtMs
                    lastSpeedSampleBytes = dl
                    lastSpeedSampleMs = now

                    val speedStr = if (lastSpeedBps > 0L) "${formatBytes(lastSpeedBps)}/s" else ""
                    val etaStr = if (lastSpeedBps > 0L && totalBytes > dl) {
                        val remSec = ((totalBytes - dl) / lastSpeedBps).toInt()
                        formatTime(remSec)
                    } else ""
                    val frac = if (totalBytes > 0L) {
                        (dl.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                    } else 0f
                    val activeConn = activeSlots.toList().count { !(completedFlags[it.id]?.get() ?: false) }

                    listener.onProgress(
                        ProgressUpdate(
                            fraction = frac,
                            downloadedBytes = dl,
                            totalBytes = totalBytes,
                            speedText = speedStr,
                            etaText = etaStr,
                            activeConnections = activeConn,
                            segmentFractions = computeSegmentFractions()
                        )
                    )
                }
            }

            try {
                coroutineScope {
                    val jobs = initialSegments
                        .filter { !(completedFlags[it.id]?.get() ?: false) }
                        .map { initialSeg ->
                            async(Dispatchers.IO) {
                                var currentSeg: DownloadSegmentEntity? = initialSeg
                                while (currentSeg != null && !cancelled && !paused && !waitingForNetwork && !needsRestart.get()) {
                                    val slot = currentSeg
                                    val offAtom = offsets[slot.id]!!
                                    val endAtom = endBytesMap[slot.id]!!
                                    val doneAtom = completedFlags[slot.id]!!
                                    downloadSingleSegment(
                                        seg = slot,
                                        partFile = partFile,
                                        targetUrl = targetUrl,
                                        probe = probe,
                                        cookieHeader = cookieHeader,
                                        offsetAtom = offAtom,
                                        endByteAtom = endAtom,
                                        doneAtom = doneAtom,
                                        totalSegmentCount = initialSegments.size,
                                        onRestartSingleStream = {
                                            if (needsRestart.compareAndSet(false, true)) {
                                                abortActiveCalls()
                                            }
                                        }
                                    )
                                    // Try dynamic work-stealing from slower segments if range is supported and >2MB
                                    currentSeg = if (!cancelled && !paused && !waitingForNetwork && !needsRestart.get() &&
                                        probe.supportsRange && totalBytes >= 2L * 1024L * 1024L
                                    ) {
                                        coordinator.tryStealWork()?.let { stolen ->
                                            offsets[stolen.id] = stolen.currentOffset
                                            endBytesMap[stolen.id] = stolen.endByte
                                            completedFlags[stolen.id] = stolen.completed
                                            val stolenEntity = DownloadSegmentEntity(
                                                id = stolen.id,
                                                taskId = spec.taskId,
                                                segmentIndex = -1,
                                                startByte = stolen.startByte,
                                                endByte = stolen.endByte.get(),
                                                currentOffset = stolen.startByte,
                                                completed = false
                                            )
                                            activeSlots.add(stolenEntity)
                                            stolenEntity
                                        }
                                    } else {
                                        null
                                    }
                                }
                            }
                        }
                    jobs.awaitAll()
                }
            } catch (t: Throwable) {
                if (t !is CancellationException) {
                    failureRef.compareAndSet(null, t)
                }
            } finally {
                tickerJob.cancel()
                for (seg in initialSegments) {
                    val curr = offsets[seg.id]?.get() ?: seg.currentOffset
                    val done = completedFlags[seg.id]?.get() ?: seg.completed
                    runCatching { segmentDao.updateProgress(seg.id, curr, done) }
                }
                val dl = computeDownloaded()
                val frac = if (totalBytes > 0L) {
                    (dl.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                } else if (completedFlags.values.all { it.get() }) 1f else 0f
                listener.onProgress(
                    ProgressUpdate(
                        fraction = frac,
                        downloadedBytes = dl,
                        totalBytes = totalBytes,
                        speedText = "",
                        etaText = "",
                        activeConnections = 0,
                        segmentFractions = computeSegmentFractions()
                    )
                )
            }
        }

        if (needsRestart.get()) {
            onRestartSingleStream()
            return
        }

        val err = failureRef.get()
        if (err != null) throw err
        if (waitingForNetwork) throw DownloadWaitingNetworkException()
        if (paused && !cancelled) {
            throw DownloadWaitingNetworkException("paused")
        }
    }

    private suspend fun downloadSingleSegment(
        seg: DownloadSegmentEntity,
        partFile: File,
        targetUrl: String,
        probe: DirectFileInfo,
        cookieHeader: String,
        offsetAtom: AtomicLong,
        endByteAtom: AtomicLong,
        doneAtom: AtomicBoolean,
        totalSegmentCount: Int,
        onRestartSingleStream: () -> Unit
    ) {
        var retry = 0
        val urlsToTry = (listOf(targetUrl) + spec.mirrors).filter { it.isNotBlank() }.distinct()
        var urlIdx = 0

        while (true) {
            if (cancelled) throw DownloadCancelledException()
            if (waitingForNetwork) throw DownloadWaitingNetworkException()
            if (paused) return

            val currentOffset = offsetAtom.get()
            val dynamicEnd = endByteAtom.get()
            if (dynamicEnd >= 0L && currentOffset > dynamicEnd) {
                doneAtom.set(true)
                return
            }

            if (!isNetworkAvailable()) {
                waitingForNetwork = true
                throw DownloadWaitingNetworkException()
            }

            val currentUrl = urlsToTry[urlIdx.coerceIn(0, urlsToTry.lastIndex)]
            val cooldownMs = HostCircuitBreaker.cooldownRemainingMs(currentUrl)
            if (cooldownMs > 0L) {
                delay(minOf(cooldownMs, 8_000L))
            }
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", effectiveUserAgent)
                .header("Accept", "*/*")

            spec.customHeaders.forEach { (k, v) ->
                if (k.isNotBlank() && v.isNotBlank() && !k.equals("User-Agent", true)) {
                    reqBuilder.header(k.trim(), v.trim())
                }
            }
            if (probe.refererUrl.isNotBlank()) {
                reqBuilder.header("Referer", probe.refererUrl)
            }
            if (spec.basicAuthHeader.isNotBlank()) {
                reqBuilder.header("Authorization", spec.basicAuthHeader)
            }
            if (cookieHeader.isNotBlank()) {
                reqBuilder.header("Cookie", cookieHeader)
            }

            val useRange = probe.supportsRange && dynamicEnd >= 0L
            if (useRange) {
                reqBuilder.header("Range", "bytes=$currentOffset-$dynamicEnd")
                val validator = probe.etag.ifBlank { probe.lastModified }
                if (validator.isNotBlank() && currentOffset > seg.startByte) {
                    reqBuilder.header("If-Range", validator)
                }
            }

            val call = tunedClient.newCall(reqBuilder.build())
            activeCalls.add(call)
            var response: Response? = null
            try {
                response = call.execute()
                if (!spec.skipCookies) {
                    CookieSyncBridge.mergeResponseCookies(
                        ctx,
                        response.request.url.toString(),
                        response.headers("Set-Cookie")
                    )
                }
                val code = response.code

                // Server ignored Range or failed If-Range validation -> cleanly fall back to 1-part restart
                if (useRange && code == 200 && (currentOffset > seg.startByte || totalSegmentCount > 1)) {
                    onRestartSingleStream()
                    return
                }

                if (!response.isSuccessful && code != 206) {
                    HostCircuitBreaker.recordFailure(currentUrl, code)
                    val isPermanent = code in listOf(401, 403, 404, 410, 451)
                    if (isPermanent && urlIdx + 1 < urlsToTry.size) {
                        urlIdx++
                        retry = 0
                        continue
                    }
                    if (isPermanent || retry >= maxSegmentRetries) {
                        throw DownloadFailedException("HTTP $code")
                    }
                    retry++
                    delay(backoffMs(retry))
                    continue
                }

                HostCircuitBreaker.recordSuccess(currentUrl)
                val body = response.body ?: throw IOException("Empty response body")
                val input = body.byteStream()
                val buf = ByteArray(DeviceMemoryProfiler.capture(ctx).recommendedBufferBytes)
                val maxPerSegBps = if (spec.speedLimitKbps > 0) {
                    (spec.speedLimitKbps * 1024.0) / totalSegmentCount.coerceAtLeast(1)
                } else 0.0
                var writtenThisCall = 0L
                val startNano = System.nanoTime()

                RandomAccessFile(partFile, "rw").use { raf ->
                    raf.seek(currentOffset)
                    while (true) {
                        if (cancelled) throw DownloadCancelledException()
                        if (waitingForNetwork) throw DownloadWaitingNetworkException()
                        if (paused) return

                        val latestEnd = endByteAtom.get()
                        val maxAllowed = if (latestEnd >= 0L) {
                            minOf(buf.size.toLong(), (latestEnd - offsetAtom.get()) + 1L).toInt()
                        } else {
                            buf.size
                        }
                        if (maxAllowed <= 0) break

                        val read = input.read(buf, 0, maxAllowed)
                        if (read <= 0) break

                        GlobalSpeedLimiter.acquire(read)
                        raf.write(buf, 0, read)
                        offsetAtom.addAndGet(read.toLong())
                        writtenThisCall += read

                        if (maxPerSegBps > 0.0) {
                            val expectedNs = (writtenThisCall / maxPerSegBps) * 1_000_000_000.0
                            val elapsedNs = (System.nanoTime() - startNano).toDouble()
                            val sleepMs = ((expectedNs - elapsedNs) / 1_000_000.0).toLong()
                            if (sleepMs in 1L..2000L) {
                                Thread.sleep(sleepMs)
                            }
                        }
                    }
                }

                val finalEnd = endByteAtom.get()
                if (finalEnd < 0L || offsetAtom.get() > finalEnd) {
                    doneAtom.set(true)
                    return
                } else if (!paused && !cancelled && !waitingForNetwork) {
                    // Stream closed early before reaching seg.endByte; retry from currentOffset!
                    if (retry >= maxSegmentRetries) {
                        if (urlIdx + 1 < urlsToTry.size) {
                            urlIdx++
                            retry = 0
                        } else {
                            throw DownloadFailedException("Stream ended prematurely at ${offsetAtom.get()}")
                        }
                    } else {
                        retry++
                    }
                    delay(backoffMs(retry))
                } else {
                    return
                }
            } catch (e: IOException) {
                if (cancelled) throw DownloadCancelledException()
                if (waitingForNetwork || !isNetworkAvailable()) throw DownloadWaitingNetworkException()
                if (paused) return
                if (retry >= maxSegmentRetries) {
                    if (urlIdx + 1 < urlsToTry.size) {
                        urlIdx++
                        retry = 0
                    } else {
                        throw DownloadFailedException(e.message ?: "Connection dropped after $maxSegmentRetries retries")
                    }
                } else {
                    retry++
                }
                delay(backoffMs(retry))
            } finally {
                activeCalls.remove(call)
                runCatching { response?.close() }
            }
        }
    }

    private fun backoffMs(retry: Int): Long {
        val shift = (retry - 1).coerceIn(0, 5)
        return minOf(30_000L, 1_000L * (1L shl shift))
    }
}
