package com.mediaarchiver.engine

import android.content.Context
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.domain.FilenameTemplateFormatter
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.net.URL
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantLock
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.concurrent.withLock

data class ParsedStreamManifest(
    val isMasterPlaylist: Boolean = false,
    val bestVariantUrl: String? = null,
    val initSegmentUrl: String? = null,
    val segmentUrls: List<String> = emptyList(),
    val isEncryptedOrDrm: Boolean = false,
    val preferredExt: String = "ts"
)

/**
 * Pure Kotlin HLS (.m3u8) and unencrypted DASH (.mpd) downloader used when native FFmpeg / yt-dlp
 * are excluded (e.g. Google Play flavor). Never circumvents DRM/EXT-X-KEY encryption: encrypted
 * streams cleanly return an explicit unsupported notice instead of attempting decryption bypass.
 */
object PlayStreamDownloader {

    fun parseHlsPlaylist(manifestText: String, baseUrl: String): ParsedStreamManifest {
        val lines = manifestText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val hasDrmKey = lines.any {
            it.startsWith("#EXT-X-KEY", ignoreCase = true) && !it.contains("METHOD=NONE", ignoreCase = true)
        } || lines.any { it.startsWith("#EXT-X-SESSION-KEY", ignoreCase = true) }

        if (hasDrmKey) {
            return ParsedStreamManifest(isEncryptedOrDrm = true)
        }

        // Check if master playlist with #EXT-X-STREAM-INF variants
        var highestBandwidth = -1L
        var bestVariant: String? = null
        var pendingBandwidth = -1L
        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF:", ignoreCase = true)) {
                pendingBandwidth = Regex("""BANDWIDTH=(\d+)""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            } else if (!line.startsWith("#") && pendingBandwidth >= 0L) {
                val resolved = resolveUrl(baseUrl, line)
                if (resolved != null && pendingBandwidth >= highestBandwidth) {
                    highestBandwidth = pendingBandwidth
                    bestVariant = resolved
                }
                pendingBandwidth = -1L
            }
        }
        if (bestVariant != null) {
            return ParsedStreamManifest(isMasterPlaylist = true, bestVariantUrl = bestVariant)
        }

        // Media playlist
        var initUrl: String? = null
        val segments = ArrayList<String>()
        var isFmp4 = false
        for (line in lines) {
            if (line.startsWith("#EXT-X-MAP:", ignoreCase = true)) {
                val uriPart = Regex("""URI=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(line)?.groupValues?.getOrNull(1)
                if (!uriPart.isNullOrBlank()) {
                    initUrl = resolveUrl(baseUrl, uriPart)
                    isFmp4 = true
                }
            } else if (!line.startsWith("#")) {
                resolveUrl(baseUrl, line)?.let { seg ->
                    segments.add(seg)
                    if (seg.substringBefore('?').endsWith(".m4s", true) ||
                        seg.substringBefore('?').endsWith(".mp4", true)
                    ) {
                        isFmp4 = true
                    }
                }
            }
        }
        return ParsedStreamManifest(
            isMasterPlaylist = false,
            initSegmentUrl = initUrl,
            segmentUrls = segments,
            isEncryptedOrDrm = false,
            preferredExt = if (isFmp4) "mp4" else "ts"
        )
    }

    fun parseDashMpd(manifestXml: String, baseUrl: String): ParsedStreamManifest {
        if (manifestXml.contains("ContentProtection", ignoreCase = true) ||
            manifestXml.contains("cenc:pssh", ignoreCase = true)
        ) {
            return ParsedStreamManifest(isEncryptedOrDrm = true)
        }

        return runCatching {
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
            }.newDocumentBuilder().parse(manifestXml.byteInputStream(Charsets.UTF_8))

            // Prefer highest bandwidth video AdaptationSet; fall back to BaseURL direct media if present
            val reps = doc.getElementsByTagName("Representation")
            var bestBaseUrl: String? = null
            var bestBandwidth = -1L
            for (i in 0 until reps.length) {
                val el = reps.item(i) as? org.w3c.dom.Element ?: continue
                val bw = el.getAttribute("bandwidth").toLongOrNull() ?: 0L
                val children = el.getElementsByTagName("BaseURL")
                if (children.length > 0) {
                    val raw = children.item(0)?.textContent?.trim().orEmpty()
                    val resolved = resolveUrl(baseUrl, raw)
                    if (resolved != null && bw >= bestBandwidth) {
                        bestBandwidth = bw
                        bestBaseUrl = resolved
                    }
                }
            }
            if (bestBaseUrl != null) {
                ParsedStreamManifest(
                    segmentUrls = listOf(bestBaseUrl),
                    preferredExt = if (bestBaseUrl.contains("webm", true)) "webm" else "mp4"
                )
            } else {
                ParsedStreamManifest()
            }
        }.getOrElse { ParsedStreamManifest() }
    }

    internal fun resolveUrl(baseUrl: String, relative: String): String? {
        val clean = relative.trim()
        if (clean.isBlank()) return null
        return runCatching { URL(URL(baseUrl), clean).toString() }.getOrNull()
    }
}

class PlayStreamSession(
    private val ctx: Context,
    private val spec: DownloadSpec,
    private val listener: DownloadSession.Listener,
    private val isNetworkAvailable: () -> Boolean = { true }
) : ActiveDownloadSession {

    private val lock = ReentrantLock()
    private val unpaused = lock.newCondition()
    private val activeDirectDelegate = java.util.concurrent.atomic.AtomicReference<ActiveDownloadSession?>(null)

    @Volatile
    private var paused = false

    @Volatile
    private var waitingForNetwork = false

    @Volatile
    private var cancelled = false

    @Volatile
    private var finishing = false

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        this.waitingForNetwork = waitingForNetwork
        paused = true
        activeDirectDelegate.get()?.pause(waitingForNetwork)
        return true
    }

    override fun resume() {
        lock.withLock {
            waitingForNetwork = false
            paused = false
            unpaused.signalAll()
        }
        activeDirectDelegate.get()?.resume()
    }

    override fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        waitingForNetwork = false
        lock.withLock {
            paused = false
            unpaused.signalAll()
        }
        activeDirectDelegate.get()?.cancel()
        return true
    }

    private fun waitIfPaused() {
        lock.withLock {
            while (paused && !cancelled && !waitingForNetwork) {
                unpaused.await()
            }
        }
    }

    override fun run(): SavedMediaResult {
        if (!isNetworkAvailable()) throw DownloadWaitingNetworkException()
        if (spec.estimatedBytes > 0L) {
            DirectDownloader.checkAvailableStorage(ctx, spec.estimatedBytes)
        }

        val urlLower = spec.url.substringBefore('?').lowercase(Locale.US)
        val isManifest = urlLower.endsWith(".m3u8") ||
            urlLower.endsWith(".mpd") ||
            spec.mimeType.contains("mpegurl", true) ||
            spec.mimeType.contains("dash+xml", true)

        if (!isManifest) {
            val db = runCatching { VeloDatabase.getInstance(ctx) }.getOrNull()
            if (db != null) {
                val directSess = DirectDownloadSession(
                    ctx = ctx,
                    spec = spec,
                    segmentDao = db.downloadSegmentDao(),
                    taskDao = db.downloadTaskDao(),
                    isNetworkAvailable = isNetworkAvailable,
                    listener = listener
                )
                activeDirectDelegate.set(directSess)
                try {
                    return directSess.run()
                } finally {
                    activeDirectDelegate.compareAndSet(directSess, null)
                }
            }
        }

        val dir = Downloader.taskDir(ctx, spec.taskId).apply { mkdirs() }
        var savedOk = false
        try {
            listener.onStatus("Fetching stream manifest…")
            val ua = spec.customUserAgent.ifBlank { Downloader.DESKTOP_UA }
            val cookieHdr = if (!spec.skipCookies) {
                DirectDownloader.buildCookieHeader(ctx, spec.url, false, spec.useAccountDomain)
            } else ""

            val client = DirectDownloader.buildTunedClient(
                connectTimeoutSec = spec.connectTimeoutSec,
                readTimeoutSec = spec.readTimeoutSec,
                maxRedirects = spec.maxRedirects
            )

            fun fetchText(url: String): String {
                val rb = Request.Builder().url(url).header("User-Agent", ua)
                if (spec.refererUrl.isNotBlank()) rb.header("Referer", spec.refererUrl)
                if (cookieHdr.isNotBlank()) rb.header("Cookie", cookieHdr)
                spec.customHeaders.forEach { (k, v) -> if (k.isNotBlank() && v.isNotBlank()) rb.header(k, v) }
                client.newCall(rb.build()).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw DownloadFailedException("Manifest HTTP ${resp.code}")
                    }
                    return resp.body?.string().orEmpty()
                }
            }

            var currentManifestUrl = spec.url
            var parsed = if (urlLower.endsWith(".mpd") || spec.mimeType.contains("dash+xml", true)) {
                PlayStreamDownloader.parseDashMpd(fetchText(currentManifestUrl), currentManifestUrl)
            } else {
                val first = PlayStreamDownloader.parseHlsPlaylist(fetchText(currentManifestUrl), currentManifestUrl)
                if (first.isMasterPlaylist && !first.bestVariantUrl.isNullOrBlank()) {
                    currentManifestUrl = first.bestVariantUrl
                    PlayStreamDownloader.parseHlsPlaylist(fetchText(currentManifestUrl), currentManifestUrl)
                } else {
                    first
                }
            }

            if (parsed.isEncryptedOrDrm) {
                throw DownloadFailedException("DRM/encrypted streams are not supported for offline download.")
            }

            val allUrls = ArrayList<String>().apply {
                parsed.initSegmentUrl?.let { add(it) }
                addAll(parsed.segmentUrls)
            }
            if (allUrls.isEmpty()) {
                throw DownloadFailedException("No playable open segments found in stream manifest.")
            }

            val segDir = File(dir, "segments").apply { mkdirs() }
            val downloadedBytes = AtomicLong(0L)
            val completedSegments = AtomicLong(0L)
            val totalSegments = allUrls.size.coerceAtLeast(1)
            val failedFlag = AtomicBoolean(false)
            val concurrency = spec.concurrentFragments.coerceIn(1, 6)

            listener.onStatus("Downloading open media segments…")
            runBlocking {
                coroutineScope {
                    val gate = Semaphore(concurrency)
                    allUrls.mapIndexed { idx, segUrl ->
                        async(Dispatchers.IO) {
                            gate.withPermit {
                                waitIfPaused()
                                if (cancelled) throw DownloadCancelledException()
                                if (waitingForNetwork || !isNetworkAvailable()) throw DownloadWaitingNetworkException()
                                val segFile = File(segDir, String.format(Locale.US, "seg_%06d.part", idx))
                                if (!segFile.exists() || segFile.length() == 0L) {
                                    val rb = Request.Builder().url(segUrl).header("User-Agent", ua)
                                    if (spec.refererUrl.isNotBlank()) rb.header("Referer", spec.refererUrl)
                                    if (cookieHdr.isNotBlank()) rb.header("Cookie", cookieHdr)
                                    client.newCall(rb.build()).execute().use { resp ->
                                        if (!resp.isSuccessful) {
                                            failedFlag.set(true)
                                            throw DownloadFailedException("Segment HTTP ${resp.code}")
                                        }
                                        val body = resp.body ?: throw DownloadFailedException("Empty segment")
                                        val tmpSeg = File(segDir, String.format(Locale.US, "seg_%06d.tmp", idx))
                                        body.byteStream().use { input ->
                                            FileOutputStream(tmpSeg).use { output ->
                                                val buf = ByteArray(16 * 1024)
                                                while (true) {
                                                    if (cancelled) throw DownloadCancelledException()
                                                    val r = input.read(buf)
                                                    if (r <= 0) break
                                                    output.write(buf, 0, r)
                                                    downloadedBytes.addAndGet(r.toLong())
                                                }
                                            }
                                        }
                                        tmpSeg.renameTo(segFile)
                                    }
                                } else {
                                    downloadedBytes.addAndGet(segFile.length())
                                }
                                val doneCount = completedSegments.incrementAndGet()
                                listener.onProgress(
                                    ProgressUpdate(
                                        fraction = (doneCount.toFloat() / totalSegments.toFloat()).coerceIn(0f, 1f),
                                        downloadedBytes = downloadedBytes.get(),
                                        totalBytes = maxOf(downloadedBytes.get(), spec.estimatedBytes),
                                        speedText = "",
                                        etaText = ""
                                    )
                                )
                            }
                        }
                    }.awaitAll()
                }
            }

            if (cancelled) throw DownloadCancelledException()
            if (waitingForNetwork) throw DownloadWaitingNetworkException()
            if (failedFlag.get()) throw DownloadFailedException("One or more media segments failed")

            finishing = true
            listener.onStatus("Assembling open media container…")
            val cleanBase = VeloUrlSecurity.sanitizeFileName(spec.title.ifBlank { "velo_stream_${spec.taskId}" })
                .ifBlank { "velo_stream_${spec.taskId}" }
            val ext = parsed.preferredExt
            val assembled = File(dir, "$cleanBase.$ext")
            FileOutputStream(assembled).use { out ->
                val buf = ByteArray(64 * 1024)
                for (idx in allUrls.indices) {
                    val segFile = File(segDir, String.format(Locale.US, "seg_%06d.part", idx))
                    if (segFile.exists()) {
                        segFile.inputStream().use { inp ->
                            while (true) {
                                val r = inp.read(buf)
                                if (r <= 0) break
                                out.write(buf, 0, r)
                            }
                        }
                    }
                }
            }

            val subfolder = when {
                spec.autoSubfolder && spec.platform.isNotBlank() ->
                    FilenameTemplateFormatter.formatSubfolderName(spec.platform)
                spec.profileSubfolder.isNotBlank() -> spec.profileSubfolder
                else -> ""
            }
            val displayName = FilenameTemplateFormatter.formatFilename(
                template = spec.filenameTemplate.ifBlank { "{title}" },
                title = cleanBase,
                platform = spec.platform.ifBlank { "Stream" },
                channel = spec.channelName,
                quality = "${spec.maxHeight}p",
                id = spec.taskId.toString()
            )
            savedOk = true
            return Downloader.saveToDevice(ctx, assembled, spec.audioOnly, subfolder, displayName)
        } finally {
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }
}
