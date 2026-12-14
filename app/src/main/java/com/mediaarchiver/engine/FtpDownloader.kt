package com.mediaarchiver.engine

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.prefs.DownloadFileCategory
import com.mediaarchiver.security.VeloUrlSecurity
import org.apache.commons.net.ftp.FTP
import org.apache.commons.net.ftp.FTPClient
import org.apache.commons.net.ftp.FTPReply
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLDecoder
import java.util.Locale
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

data class FtpEndpoint(
    val host: String,
    val port: Int,
    val username: String,
    val password: String,
    val remotePath: String,
    val fileName: String
)

object FtpDownloader {

    fun parseFtpUrl(rawUrl: String): FtpEndpoint {
        val uri = Uri.parse(rawUrl.trim())
        val host = uri.host?.takeIf { it.isNotBlank() }
            ?: throw DownloadFailedException("Invalid FTP host")
        val port = if (uri.port > 0) uri.port else 21
        val userInfo = uri.userInfo.orEmpty()
        val username: String
        val password: String
        if (userInfo.contains(':')) {
            username = URLDecoder.decode(userInfo.substringBefore(':'), "UTF-8").ifBlank { "anonymous" }
            password = URLDecoder.decode(userInfo.substringAfter(':'), "UTF-8")
        } else if (userInfo.isNotBlank()) {
            username = URLDecoder.decode(userInfo, "UTF-8")
            password = ""
        } else {
            username = "anonymous"
            password = "anonymous@velo.app"
        }

        val rawPath = uri.encodedPath?.takeIf { it.isNotBlank() } ?: "/"
        val decodedPath = runCatching { URLDecoder.decode(rawPath, "UTF-8") }.getOrDefault(rawPath)
        val rawName = decodedPath.substringAfterLast('/', "").ifBlank { "ftp_file_${System.currentTimeMillis()}" }
        val safeName = VeloUrlSecurity.sanitizeFileName(rawName).ifBlank { "ftp_file_${System.currentTimeMillis()}" }
        return FtpEndpoint(
            host = host,
            port = port,
            username = username,
            password = password,
            remotePath = decodedPath,
            fileName = safeName
        )
    }

    fun inspectFtp(url: String, connectTimeoutMs: Int = 10_000, readTimeoutMs: Int = 15_000): DirectFileInfo {
        val endpoint = parseFtpUrl(url)
        val client = FTPClient().apply {
            connectTimeout = connectTimeoutMs
            defaultTimeout = readTimeoutMs
            controlEncoding = "UTF-8"
        }
        try {
            client.connect(endpoint.host, endpoint.port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw IOException("FTP server refused connection (${client.replyCode})")
            }
            if (!client.login(endpoint.username, endpoint.password)) {
                throw IOException("FTP login failed (${client.replyString?.trim()})")
            }
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)

            val sizeText = runCatching { client.getSize(endpoint.remotePath) }.getOrNull()
            val mlistSize = runCatching { client.mlistFile(endpoint.remotePath)?.size }.getOrNull()
            val listSize = runCatching {
                client.listFiles(endpoint.remotePath).firstOrNull()?.size
            }.getOrNull()

            val size = sizeText?.trim()?.toLongOrNull()
                ?: mlistSize?.takeIf { it > 0L }
                ?: listSize?.takeIf { it > 0L }
                ?: 0L

            val supportsRest = runCatching {
                val code = client.sendCommand("FEAT")
                code == 211 && client.replyString.contains("REST STREAM", ignoreCase = true)
            }.getOrDefault(true)

            val ext = endpoint.fileName.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"

            return DirectFileInfo(
                url = url,
                finalUrl = url,
                fileName = endpoint.fileName,
                mimeType = mime,
                contentLength = size,
                supportsRange = supportsRest && size > 0L,
                etag = "",
                lastModified = "",
                platform = "FTP",
                detectedCategory = DownloadFileCategory.classify(
                    url = url,
                    mimeType = mime,
                    fileName = endpoint.fileName,
                    engineKind = EngineKind.FTP
                )
            )
        } finally {
            runCatching {
                if (client.isConnected) {
                    client.logout()
                    client.disconnect()
                }
            }
        }
    }
}

class FtpDownloadSession(
    private val ctx: Context,
    private val spec: DownloadSpec,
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

    @Volatile
    private var activeClient: FTPClient? = null

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        this.waitingForNetwork = waitingForNetwork
        paused = true
        runCatching { activeClient?.abort() }
        runCatching { activeClient?.disconnect() }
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
        runCatching { activeClient?.abort() }
        runCatching { activeClient?.disconnect() }
        return true
    }

    override fun run(): SavedMediaResult {
        val dir = Downloader.taskDir(ctx, spec.taskId).apply { mkdirs() }
        val partFile = File(dir, "ftp_payload.part")
        var savedOk = false

        try {
            if (!isNetworkAvailable()) throw DownloadWaitingNetworkException()
            listener.onStatus("جاري تحليل الرابط…")

            val endpoint = FtpDownloader.parseFtpUrl(spec.url)
            val info = runCatching {
                FtpDownloader.inspectFtp(
                    url = spec.url,
                    connectTimeoutMs = spec.connectTimeoutSec.coerceIn(5, 60) * 1000,
                    readTimeoutMs = spec.readTimeoutSec.coerceIn(10, 120) * 1000
                )
            }.getOrNull()

            val totalBytes = info?.contentLength ?: spec.estimatedBytes
            val existingSize = if (partFile.exists()) partFile.length() else 0L
            if (totalBytes > 0L && existingSize < totalBytes) {
                DirectDownloader.checkAvailableStorage(ctx, totalBytes - existingSize)
            }

            val client = FTPClient().apply {
                connectTimeout = spec.connectTimeoutSec.coerceIn(5, 60) * 1000
                defaultTimeout = spec.readTimeoutSec.coerceIn(10, 120) * 1000
                controlEncoding = "UTF-8"
            }
            activeClient = client

            client.connect(endpoint.host, endpoint.port)
            if (!FTPReply.isPositiveCompletion(client.replyCode)) {
                throw DownloadFailedException("FTP server refused connection (${client.replyCode})")
            }
            if (!client.login(endpoint.username, endpoint.password)) {
                throw DownloadFailedException("FTP login failed")
            }
            client.enterLocalPassiveMode()
            client.setFileType(FTP.BINARY_FILE_TYPE)

            val canResume = existingSize > 0L && (totalBytes <= 0L || existingSize < totalBytes)
            val resumeOffset = if (canResume) {
                client.restartOffset = existingSize
                existingSize
            } else {
                0L
            }

            listener.onStatus("جاري التحميل…")

            val stream = client.retrieveFileStream(endpoint.remotePath)
                ?: throw DownloadFailedException("FTP file unavailable (${client.replyString?.trim()})")

            var downloaded = resumeOffset
            var lastTickMs = System.currentTimeMillis()
            var lastTickBytes = downloaded
            val maxBps = if (spec.speedLimitKbps > 0) spec.speedLimitKbps * 1024.0 else 0.0
            val startNano = System.nanoTime()

            stream.use { input ->
                FileOutputStream(partFile, canResume).use { output ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        if (cancelled) throw DownloadCancelledException()
                        if (waitingForNetwork || paused) {
                            throw DownloadWaitingNetworkException(if (paused) "paused" else "waiting_network")
                        }
                        if (!isNetworkAvailable()) throw DownloadWaitingNetworkException()

                        val read = input.read(buf)
                        if (read <= 0) break
                        output.write(buf, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        if (now - lastTickMs >= 800L) {
                            val dtMs = (now - lastTickMs).coerceAtLeast(1L)
                            val bps = ((downloaded - lastTickBytes) * 1000L) / dtMs
                            lastTickMs = now
                            lastTickBytes = downloaded
                            val speedStr = if (bps > 0L) "${formatBytes(bps)}/s" else ""
                            val etaStr = if (bps > 0L && totalBytes > downloaded) {
                                formatTime(((totalBytes - downloaded) / bps).toInt())
                            } else ""
                            val frac = if (totalBytes > 0L) {
                                (downloaded.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                            } else 0f
                            listener.onProgress(
                                ProgressUpdate(
                                    fraction = frac,
                                    downloadedBytes = downloaded,
                                    totalBytes = totalBytes,
                                    speedText = speedStr,
                                    etaText = etaStr,
                                    activeConnections = 1,
                                    segmentFractions = listOf(frac)
                                )
                            )
                        }

                        if (maxBps > 0.0) {
                            val writtenThisRun = downloaded - resumeOffset
                            val expectedNs = (writtenThisRun / maxBps) * 1_000_000_000.0
                            val elapsedNs = (System.nanoTime() - startNano).toDouble()
                            val sleepMs = ((expectedNs - elapsedNs) / 1_000_000.0).toLong()
                            if (sleepMs in 1L..2000L) Thread.sleep(sleepMs)
                        }
                    }
                }
            }

            if (!client.completePendingCommand()) {
                if (cancelled) throw DownloadCancelledException()
                if (waitingForNetwork || paused) throw DownloadWaitingNetworkException()
                throw DownloadFailedException("FTP transfer incomplete")
            }

            if (cancelled) throw DownloadCancelledException()
            finishing = true
            listener.onStatus("جاري المعالجة…")

            val verificationStatus = verifyChecksumIfNeeded(partFile)
            val saved = DirectDownloader.saveDirectToDownloads(
                ctx = ctx,
                sourceFile = partFile,
                mimeType = info?.mimeType ?: spec.mimeType.ifBlank { "application/octet-stream" },
                preferredName = spec.title.ifBlank { endpoint.fileName },
                subfolder = spec.profileSubfolder.ifBlank { DownloadFileCategory.OTHER.defaultSubfolder },
                existsPolicy = spec.existsPolicy
            )
            savedOk = true
            return saved.copy(checksumStatus = verificationStatus)
        } finally {
            runCatching {
                activeClient?.let {
                    if (it.isConnected) {
                        it.logout()
                        it.disconnect()
                    }
                }
            }
            activeClient = null
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }

    private fun verifyChecksumIfNeeded(file: File): String {
        val expected = spec.expectedChecksum.trim()
        if (expected.isBlank()) return ""
        val ok = VeloUrlSecurity.verifyChecksum(file, expected, spec.checksumAlgorithm)
        if (!ok) {
            throw DownloadFailedException("فشل التحقق من Checksum (${spec.checksumAlgorithm.ifBlank { "Hash" }})")
        }
        return "VERIFIED"
    }
}
