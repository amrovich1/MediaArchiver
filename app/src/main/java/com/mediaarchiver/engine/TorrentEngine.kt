package com.mediaarchiver.engine

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.libtorrent4j.AlertListener
import org.libtorrent4j.Priority
import org.libtorrent4j.SessionManager
import org.libtorrent4j.SessionParams
import org.libtorrent4j.SettingsPack
import org.libtorrent4j.TorrentFlags
import org.libtorrent4j.TorrentHandle
import org.libtorrent4j.TorrentInfo
import org.libtorrent4j.alerts.Alert
import org.libtorrent4j.alerts.AlertType
import org.libtorrent4j.alerts.SaveResumeDataAlert
import org.libtorrent4j.swig.settings_pack
import org.libtorrent4j.swig.torrent_flags_t
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

object TorrentEngine {

    @Volatile
    private var manager: SessionManager? = null

    @Volatile
    private var initFailed = false

    private val activeTorrentCount = AtomicInteger(0)

    fun isAvailable(): Boolean = getOrStartManager() != null

    @Synchronized
    internal fun getOrStartManager(): SessionManager? {
        if (initFailed) return null
        manager?.let { if (it.isRunning) return it }
        return try {
            val sm = SessionManager(false)
            val pack = SettingsPack().apply {
                setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
            }
            sm.start(SessionParams(pack))
            manager = sm
            sm
        } catch (_: Throwable) {
            initFailed = true
            null
        }
    }

    internal fun removeHandle(handle: TorrentHandle) {
        runCatching {
            getOrStartManager()?.remove(handle)
        }
    }

    fun shutdown() {
        runCatching {
            manager?.stop()
        }
        manager = null
    }

    fun inspectTorrent(ctx: Context, rawSource: String): TorrentInspectInfo {
        val sm = getOrStartManager()
            ?: throw DownloadFailedException("محرك التورنت غير مدعوم على معمارية هذا الجهاز")

        val ti = loadTorrentInfo(ctx, sm, rawSource)
        val storage = ti.files()
        val files = (0 until ti.numFiles()).map { idx ->
            TorrentFileEntry(
                index = idx,
                path = storage.filePath(idx),
                sizeBytes = storage.fileSize(idx).coerceAtLeast(0L),
                selected = true
            )
        }
        return TorrentInspectInfo(
            sourceUri = rawSource,
            name = ti.name().ifBlank { "Torrent_${System.currentTimeMillis()}" },
            infoHash = ti.infoHash().toHex(),
            totalBytes = ti.totalSize().coerceAtLeast(0L),
            files = files
        )
    }

    internal fun loadTorrentInfo(ctx: Context, sm: SessionManager, rawSource: String): TorrentInfo {
        val trimmed = rawSource.trim()
        val lower = trimmed.lowercase(Locale.US)
        val tmpDir = File(Downloader.tempRoot(ctx), "torrent_meta").apply { mkdirs() }

        return when {
            lower.startsWith("magnet:") -> {
                val data = sm.fetchMagnet(trimmed, 20, tmpDir)
                    ?: throw DownloadFailedException("تعذر جلب بيانات التورنت (Magnet Metadata Timeout)")
                TorrentInfo.bdecode(data)
            }
            lower.startsWith("content://") -> {
                val uri = Uri.parse(trimmed)
                val dest = File(tmpDir, "source_${System.currentTimeMillis()}.torrent")
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(dest).use { output -> input.copyTo(output) }
                } ?: throw DownloadFailedException("تعذر فتح ملف .torrent")
                TorrentInfo(dest)
            }
            lower.startsWith("file://") -> {
                val path = Uri.parse(trimmed).path ?: throw DownloadFailedException("مسار ملف تورنت غير صالح")
                TorrentInfo(File(path))
            }
            lower.startsWith("http://") || lower.startsWith("https://") -> {
                val dest = File(tmpDir, "remote_${System.currentTimeMillis()}.torrent")
                val ok = Downloader.downloadDirectToFile(trimmed, dest) { _, _ -> }
                if (!ok || !dest.exists() || dest.length() == 0L) {
                    throw DownloadFailedException("تعذر تنزيل ملف .torrent من الرابط")
                }
                TorrentInfo(dest)
            }
            else -> {
                val local = File(trimmed)
                if (!local.exists()) throw DownloadFailedException("ملف .torrent غير موجود")
                TorrentInfo(local)
            }
        }
    }

    internal fun tryAcquireActiveSlot(maxActive: Int): Boolean {
        val cap = maxActive.coerceIn(1, 3)
        while (true) {
            val current = activeTorrentCount.get()
            if (current >= cap) return false
            if (activeTorrentCount.compareAndSet(current, current + 1)) return true
        }
    }

    internal fun releaseActiveSlot() {
        activeTorrentCount.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    fun resolveTorrentDisplayName(ctx: Context, rawSource: String): String {
        val lower = rawSource.lowercase(Locale.US)
        if (lower.startsWith("magnet:")) {
            val dn = Regex("""[?&]dn=([^&]+)""").find(rawSource)?.groupValues?.getOrNull(1)
            if (!dn.isNullOrBlank()) {
                return runCatching { java.net.URLDecoder.decode(dn, "UTF-8") }.getOrDefault(dn)
            }
            return "Magnet Torrent"
        }
        if (lower.startsWith("content://")) {
            runCatching {
                ctx.contentResolver.query(Uri.parse(rawSource), arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c ->
                        if (c.moveToFirst()) {
                            val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) return c.getString(idx).removeSuffix(".torrent")
                        }
                    }
            }
        }
        return rawSource.substringAfterLast('/').substringBefore('?').removeSuffix(".torrent")
            .ifBlank { "Torrent" }
    }
}

class TorrentDownloadSession(
    private val ctx: Context,
    private val spec: DownloadSpec,
    private val isNetworkAvailable: () -> Boolean,
    private val isWifiConnected: () -> Boolean,
    private val maxActiveTorrents: Int = 3,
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

    @Volatile
    private var activeHandle: TorrentHandle? = null

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        this.waitingForNetwork = waitingForNetwork
        paused = true
        runCatching { activeHandle?.pause() }
        return true
    }

    override fun resume() {
        lock.withLock {
            waitingForNetwork = false
            paused = false
            unpaused.signalAll()
        }
        runCatching { activeHandle?.resume() }
    }

    override fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        waitingForNetwork = false
        lock.withLock {
            paused = false
            unpaused.signalAll()
        }
        runCatching {
            activeHandle?.let { handle ->
                handle.pause()
                TorrentEngine.removeHandle(handle)
            }
        }
        return true
    }

    override fun run(): SavedMediaResult {
        if (spec.torrentWifiOnly && !isWifiConnected()) {
            throw DownloadWaitingNetworkException("waiting_wifi")
        }
        if (!isNetworkAvailable()) {
            throw DownloadWaitingNetworkException()
        }
        if (!TorrentEngine.tryAcquireActiveSlot(maxActiveTorrents)) {
            throw DownloadWaitingNetworkException("torrent_slot_busy")
        }

        val dir = Downloader.taskDir(ctx, spec.taskId).apply { mkdirs() }
        val payloadDir = File(dir, "torrent_data").apply { mkdirs() }
        val resumeFile = File(ctx.filesDir, "torrent_resume/task_${spec.taskId}.fastresume").apply {
            parentFile?.mkdirs()
        }
        var savedOk = false

        try {
            val sm = TorrentEngine.getOrStartManager()
                ?: throw DownloadFailedException("محرك التورنت غير متاح على هذا الجهاز")

            listener.onStatus("جاري جلب بيانات التورنت…")
            val ti = TorrentEngine.loadTorrentInfo(ctx, sm, spec.url)
            val totalTorrentBytes = ti.totalSize().coerceAtLeast(0L)
            if (totalTorrentBytes > 0L) {
                DirectDownloader.checkAvailableStorage(ctx, totalTorrentBytes)
            }

            val priorities = Array(ti.numFiles()) { idx ->
                if (spec.torrentSelectedIndices.isEmpty() || idx in spec.torrentSelectedIndices) {
                    Priority.DEFAULT
                } else {
                    Priority.IGNORE
                }
            }

            val validResume = resumeFile.takeIf { it.exists() && it.length() > 0L }
            val initialFlags = if (spec.torrentSequential) {
                TorrentFlags.SEQUENTIAL_DOWNLOAD
            } else {
                torrent_flags_t()
            }
            sm.download(ti, payloadDir, validResume, priorities, null, initialFlags)

            var handle = sm.find(ti.infoHash())
            var waitCount = 0
            while (handle == null && waitCount < 20) {
                if (cancelled) throw DownloadCancelledException()
                Thread.sleep(200)
                handle = sm.find(ti.infoHash())
                waitCount++
            }
            if (handle == null) {
                throw DownloadFailedException("تعذر بدء جلسة التورنت")
            }
            activeHandle = handle

            if (spec.torrentSequential) {
                runCatching { handle.setFlags(TorrentFlags.SEQUENTIAL_DOWNLOAD) }
            }
            if (spec.speedLimitKbps > 0) {
                runCatching { handle.setDownloadLimit(spec.speedLimitKbps * 1024) }
            }
            runCatching { handle.resume() }

            listener.onStatus("جاري التحميل (تورنت)…")

            var lastResumeSaveMs = System.currentTimeMillis()
            while (true) {
                if (cancelled) throw DownloadCancelledException()
                if (spec.torrentWifiOnly && !isWifiConnected()) {
                    handle.pause()
                    throw DownloadWaitingNetworkException("waiting_wifi")
                }
                if (!isNetworkAvailable()) {
                    handle.pause()
                    throw DownloadWaitingNetworkException()
                }
                if (paused) {
                    saveResumeDataSync(sm, handle, resumeFile)
                    throw DownloadWaitingNetworkException("paused")
                }

                val status = handle.status()
                val err = status.errorCode()
                if (err != null && err.isError && status.isFinished.not()) {
                    throw DownloadFailedException("خطأ تورنت: ${err.message}")
                }

                val wanted = status.totalWanted().coerceAtLeast(1L)
                val done = status.totalWantedDone().coerceAtLeast(0L)
                val frac = status.progress().coerceIn(0f, 1f)
                val dlRate = status.downloadPayloadRate().toLong().coerceAtLeast(0L)
                val speedStr = if (dlRate > 0L) "${formatBytes(dlRate)}/s" else ""
                val etaStr = if (dlRate > 0L && wanted > done) {
                    formatTime(((wanted - done) / dlRate).toInt())
                } else ""

                listener.onProgress(
                    ProgressUpdate(
                        fraction = frac,
                        downloadedBytes = done,
                        totalBytes = wanted,
                        speedText = speedStr,
                        etaText = etaStr,
                        activeConnections = status.numPeers(),
                        segmentFractions = listOf(frac)
                    )
                )

                val now = System.currentTimeMillis()
                if (now - lastResumeSaveMs > 15_000L) {
                    lastResumeSaveMs = now
                    saveResumeDataSync(sm, handle, resumeFile)
                }

                if (status.isFinished || frac >= 0.9999f) {
                    break
                }
                Thread.sleep(900)
            }

            if (cancelled) throw DownloadCancelledException()
            finishing = true
            listener.onStatus("جاري الحفظ في Downloads/Velo/Torrents…")

            // Stop immediately after completion when seeding is disabled (default: false)
            if (!spec.torrentSeedAfterFinish) {
                runCatching { handle.pause() }
            }

            val exportedFiles = collectSelectedFiles(ti, payloadDir)
            if (exportedFiles.isEmpty()) {
                throw DownloadFailedException("لم يتم العثور على ملفات مكتملة داخل التورنت")
            }

            val torrentFolderName = VeloUrlSecurity.sanitizeFileName(
                spec.title.ifBlank { ti.name() }
            ).ifBlank { "Torrent_${spec.taskId}" }
            val subfolder = "${spec.profileSubfolder.ifBlank { DownloadFileCategory.TORRENT.defaultSubfolder }}/$torrentFolderName"

            var primaryResult: SavedMediaResult? = null
            var totalSavedBytes = 0L
            for (localFile in exportedFiles) {
                val ext = localFile.extension.lowercase(Locale.US)
                val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    ?: "application/octet-stream"
                val saved = DirectDownloader.saveDirectToDownloads(
                    ctx = ctx,
                    sourceFile = localFile,
                    mimeType = mime,
                    preferredName = localFile.name,
                    subfolder = subfolder,
                    existsPolicy = spec.existsPolicy
                )
                totalSavedBytes += localFile.length()
                if (primaryResult == null || localFile.length() > primaryResult.fileSizeBytes) {
                    primaryResult = saved
                }
            }

            if (!spec.torrentSeedAfterFinish) {
                runCatching { TorrentEngine.removeHandle(handle) }
            }
            resumeFile.delete()
            savedOk = true

            val chosen = primaryResult ?: throw DownloadFailedException("فشل حفظ ملفات التورنت")
            return chosen.copy(
                displayPath = if (exportedFiles.size > 1) {
                    "Downloads/Velo/$subfolder (${exportedFiles.size} ملفات)"
                } else {
                    chosen.displayPath
                },
                fileSizeBytes = totalSavedBytes
            )
        } finally {
            activeHandle = null
            TorrentEngine.releaseActiveSlot()
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
                if (cancelled) runCatching { resumeFile.delete() }
            }
        }
    }

    private fun collectSelectedFiles(ti: TorrentInfo, rootDir: File): List<File> {
        val storage = ti.files()
        val result = ArrayList<File>()
        for (i in 0 until ti.numFiles()) {
            if (spec.torrentSelectedIndices.isEmpty() || i in spec.torrentSelectedIndices) {
                val f = File(rootDir, storage.filePath(i))
                if (f.exists() && f.isFile && f.length() > 0L) {
                    result.add(f)
                }
            }
        }
        return result
    }

    private fun saveResumeDataSync(sm: SessionManager, handle: TorrentHandle, outFile: File) {
        runCatching {
            val latch = CountDownLatch(1)
            val listener = object : AlertListener {
                override fun types(): IntArray = intArrayOf(AlertType.SAVE_RESUME_DATA.swig())
                override fun alert(alert: Alert<*>) {
                    if (alert is SaveResumeDataAlert) {
                        runCatching {
                            val bytes = org.libtorrent4j.AddTorrentParams.writeResumeDataBuf(alert.params())
                            outFile.writeBytes(bytes)
                        }
                        latch.countDown()
                    }
                }
            }
            sm.addListener(listener)
            try {
                handle.saveResumeData()
                latch.await(2, TimeUnit.SECONDS)
            } finally {
                sm.removeListener(listener)
            }
        }
    }
}

