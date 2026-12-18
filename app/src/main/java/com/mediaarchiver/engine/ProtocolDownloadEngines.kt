package com.mediaarchiver.engine

import android.content.Context
import android.net.Uri
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.JSch
import com.jcraft.jsch.Session
import com.jcraft.jsch.SftpProgressMonitor
import com.mediaarchiver.security.VeloUrlSecurity
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.util.EnumSet
import java.util.Locale
import java.util.Properties
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

data class WebDavEntry(
    val href: String,
    val displayName: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

/**
 * SFTP download session backed by JSch (sftp://user:pass@host:port/remote/path).
 */
class SftpDownloadSession(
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
    private var cancelled = false

    @Volatile
    private var finishing = false

    @Volatile
    private var jschSession: Session? = null

    @Volatile
    private var sftpChannel: ChannelSftp? = null

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        paused = true
        return true
    }

    override fun resume() {
        lock.withLock {
            paused = false
            unpaused.signalAll()
        }
    }

    override fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        lock.withLock {
            paused = false
            unpaused.signalAll()
        }
        runCatching { sftpChannel?.disconnect() }
        runCatching { jschSession?.disconnect() }
        return true
    }

    override fun run(): SavedMediaResult {
        if (!isNetworkAvailable()) throw DownloadWaitingNetworkException()
        val parsed = runCatching { Uri.parse(spec.url.trim()) }.getOrNull()
            ?: throw DownloadFailedException("Invalid SFTP URI")
        val host = parsed.host?.takeIf { it.isNotBlank() }
            ?: throw DownloadFailedException("SFTP host missing")
        val port = parsed.port.takeIf { it in 1..65535 } ?: 22
        val remotePath = parsed.path?.ifBlank { "/" } ?: "/"

        val userInfo = parsed.userInfo.orEmpty()
        val user = userInfo.substringBefore(':').ifBlank { "anonymous" }.let { decodeUriComp(it) }
        val pass = userInfo.substringAfter(':', "").let { decodeUriComp(it) }

        val dir = Downloader.taskDir(ctx, spec.taskId).apply { mkdirs() }
        val rawName = VeloUrlSecurity.sanitizeFileName(
            spec.title.ifBlank { remotePath.substringAfterLast('/') }.ifBlank { "sftp_file_${spec.taskId}" }
        )
        val partFile = File(dir, "$rawName.part")
        var savedOk = false

        try {
            listener.onStatus("Connecting via SFTP…")
            val jsch = JSch()
            val session = jsch.getSession(user, host, port).apply {
                if (pass.isNotBlank()) setPassword(pass)
                val cfg = Properties()
                cfg["StrictHostKeyChecking"] = "no"
                setConfig(cfg)
                timeout = (spec.connectTimeoutSec * 1000).coerceIn(10_000, 60_000)
            }
            jschSession = session
            session.connect()

            val channel = session.openChannel("sftp") as ChannelSftp
            sftpChannel = channel
            channel.connect()

            val attrs = runCatching { channel.stat(remotePath) }.getOrNull()
            val totalBytes = attrs?.size?.coerceAtLeast(0L) ?: 0L
            if (totalBytes > 0L) {
                DirectDownloader.checkAvailableStorage(ctx, totalBytes)
            }

            listener.onStatus("Downloading via SFTP…")
            var copied = 0L
            var lastSpeedAt = System.currentTimeMillis()
            var lastSpeedBytes = 0L

            FileOutputStream(partFile).use { fos ->
                val monitor = object : SftpProgressMonitor {
                    override fun init(op: Int, src: String?, dest: String?, max: Long) {}
                    override fun count(count: Long): Boolean {
                        if (cancelled) return false
                        while (paused && !cancelled) {
                            lock.withLock { unpaused.await() }
                        }
                        if (cancelled) return false
                        GlobalSpeedLimiter.acquire(count.toInt())
                        copied += count
                        val now = System.currentTimeMillis()
                        if (now - lastSpeedAt >= 750L) {
                            val dt = (now - lastSpeedAt).coerceAtLeast(1L)
                            val bps = ((copied - lastSpeedBytes) * 1000L) / dt
                            lastSpeedAt = now
                            lastSpeedBytes = copied
                            val frac = if (totalBytes > 0L) {
                                (copied.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                            } else 0f
                            val speedStr = if (bps > 0L) "${formatBytes(bps)}/s" else ""
                            val etaStr = if (bps > 0L && totalBytes > copied) {
                                formatTime(((totalBytes - copied) / bps).toInt())
                            } else ""
                            listener.onProgress(
                                ProgressUpdate(
                                    fraction = frac,
                                    downloadedBytes = copied,
                                    totalBytes = totalBytes,
                                    speedText = speedStr,
                                    etaText = etaStr,
                                    activeConnections = 1,
                                    segmentFractions = listOf(frac)
                                )
                            )
                        }
                        return true
                    }

                    override fun end() {}
                }
                channel.get(remotePath, fos, monitor)
            }

            if (cancelled) throw DownloadCancelledException()
            if (!partFile.exists() || partFile.length() == 0L) {
                throw DownloadFailedException("Empty SFTP payload")
            }
            finishing = true
            val subfolder = spec.profileSubfolder.ifBlank { spec.profileCategory.defaultSubfolder }
            val saved = DirectDownloader.saveDirectToDownloads(
                ctx = ctx,
                sourceFile = partFile,
                mimeType = spec.mimeType.ifBlank { "application/octet-stream" },
                preferredName = rawName,
                subfolder = subfolder,
                existsPolicy = spec.existsPolicy
            )
            savedOk = true
            return saved
        } catch (e: DownloadCancelledException) {
            throw e
        } catch (e: DownloadFailedException) {
            throw e
        } catch (t: Throwable) {
            throw DownloadFailedException(t.message ?: "SFTP transfer failed")
        } finally {
            runCatching { sftpChannel?.disconnect() }
            runCatching { jschSession?.disconnect() }
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }
}

/**
 * SMB2/SMB3 LAN share download session backed by smbj (smb://user:pass@host/share/path/to/file).
 */
class SmbDownloadSession(
    private val ctx: Context,
    private val spec: DownloadSpec,
    private val isNetworkAvailable: () -> Boolean,
    private val listener: DownloadSession.Listener
) : ActiveDownloadSession {

    @Volatile
    private var paused = false

    @Volatile
    private var cancelled = false

    @Volatile
    private var finishing = false

    override fun isPaused(): Boolean = paused

    override fun pause(waitingForNetwork: Boolean): Boolean {
        if (finishing || cancelled) return false
        paused = true
        return true
    }

    override fun resume() {
        paused = false
    }

    override fun cancel(): Boolean {
        if (finishing) return false
        cancelled = true
        return true
    }

    override fun run(): SavedMediaResult {
        if (!isNetworkAvailable()) throw DownloadWaitingNetworkException()
        val uri = runCatching { Uri.parse(spec.url.trim()) }.getOrNull()
            ?: throw DownloadFailedException("Invalid SMB URI")
        val host = uri.host?.takeIf { it.isNotBlank() }
            ?: throw DownloadFailedException("SMB host missing")
        val segments = uri.pathSegments.filter { it.isNotBlank() }
        if (segments.size < 2) {
            throw DownloadFailedException("SMB URL must include share and file path (smb://host/share/file)")
        }
        val shareName = segments.first()
        val smbPath = segments.drop(1).joinToString("\\")

        val userInfo = uri.userInfo.orEmpty()
        val user = userInfo.substringBefore(':').let { decodeUriComp(it) }
        val pass = userInfo.substringAfter(':', "").let { decodeUriComp(it) }

        val dir = Downloader.taskDir(ctx, spec.taskId).apply { mkdirs() }
        val rawName = VeloUrlSecurity.sanitizeFileName(
            spec.title.ifBlank { segments.last() }.ifBlank { "smb_file_${spec.taskId}" }
        )
        val partFile = File(dir, "$rawName.part")
        var savedOk = false

        val client = SMBClient()
        try {
            listener.onStatus("Connecting to SMB share…")
            val connection = client.connect(host)
            val auth = if (user.isNotBlank()) {
                AuthenticationContext(user, pass.toCharArray(), "")
            } else {
                AuthenticationContext.anonymous()
            }
            val session = connection.authenticate(auth)
            val share = session.connectShare(shareName) as? DiskShare
                ?: throw DownloadFailedException("Target SMB share '$shareName' is not a disk share")

            val fileInfo = share.getFileInformation(smbPath)
            val totalBytes = fileInfo.standardInformation.endOfFile.coerceAtLeast(0L)
            if (totalBytes > 0L) DirectDownloader.checkAvailableStorage(ctx, totalBytes)

            listener.onStatus("Downloading via SMB…")
            share.openFile(
                smbPath,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            ).use { smbFile ->
                smbFile.inputStream.use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var copied = 0L
                        var lastReport = System.currentTimeMillis()
                        var lastBytes = 0L
                        while (true) {
                            if (cancelled) throw DownloadCancelledException()
                            while (paused && !cancelled) Thread.sleep(250L)
                            val read = input.read(buf)
                            if (read <= 0) break
                            GlobalSpeedLimiter.acquire(read)
                            output.write(buf, 0, read)
                            copied += read

                            val now = System.currentTimeMillis()
                            if (now - lastReport >= 700L) {
                                val dt = (now - lastReport).coerceAtLeast(1L)
                                val bps = ((copied - lastBytes) * 1000L) / dt
                                lastReport = now
                                lastBytes = copied
                                val frac = if (totalBytes > 0L) {
                                    (copied.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f)
                                } else 0f
                                val speedStr = if (bps > 0L) "${formatBytes(bps)}/s" else ""
                                val etaStr = if (bps > 0L && totalBytes > copied) {
                                    formatTime(((totalBytes - copied) / bps).toInt())
                                } else ""
                                listener.onProgress(
                                    ProgressUpdate(
                                        fraction = frac,
                                        downloadedBytes = copied,
                                        totalBytes = totalBytes,
                                        speedText = speedStr,
                                        etaText = etaStr,
                                        activeConnections = 1,
                                        segmentFractions = listOf(frac)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (cancelled) throw DownloadCancelledException()
            finishing = true
            val subfolder = spec.profileSubfolder.ifBlank { spec.profileCategory.defaultSubfolder }
            val saved = DirectDownloader.saveDirectToDownloads(
                ctx = ctx,
                sourceFile = partFile,
                mimeType = spec.mimeType.ifBlank { "application/octet-stream" },
                preferredName = rawName,
                subfolder = subfolder,
                existsPolicy = spec.existsPolicy
            )
            savedOk = true
            return saved
        } catch (e: DownloadCancelledException) {
            throw e
        } catch (e: DownloadFailedException) {
            throw e
        } catch (t: Throwable) {
            throw DownloadFailedException(t.message ?: "SMB download failed")
        } finally {
            runCatching { client.close() }
            if (savedOk || cancelled) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }
}

/**
 * WebDAV client supporting PROPFIND (Depth:1), GET, and PUT (used by WebDAV / Nextcloud Auto-Sync).
 */
object WebDavClient {
    private val propfindBody = """
        <?xml version="1.0" encoding="utf-8"?>
        <d:propfind xmlns:d="DAV:">
          <d:prop>
            <d:displayname/>
            <d:getcontentlength/>
            <d:resourcetype/>
          </d:prop>
        </d:propfind>
    """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaTypeOrNull())

    fun listDirectory(
        url: String,
        username: String = "",
        password: String = "",
        client: OkHttpClient = DirectDownloader.httpClient
    ): Result<List<WebDavEntry>> = runCatching {
        val reqBuilder = Request.Builder()
            .url(url)
            .method("PROPFIND", propfindBody)
            .header("Depth", "1")
        if (username.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(username, password))
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 207) {
                throw IllegalStateException("WebDAV PROPFIND failed: HTTP ${resp.code}")
            }
            val xml = resp.body?.string().orEmpty()
            parseMultiStatusXml(xml)
        }
    }

    fun uploadFile(
        remoteFileUrl: String,
        localFile: File,
        username: String = "",
        password: String = "",
        mimeType: String = "application/octet-stream",
        client: OkHttpClient = DirectDownloader.httpClient
    ): Result<Int> = runCatching {
        val reqBuilder = Request.Builder()
            .url(remoteFileUrl)
            .put(localFile.asRequestBody(mimeType.toMediaTypeOrNull()))
        if (username.isNotBlank()) {
            reqBuilder.header("Authorization", Credentials.basic(username, password))
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful && resp.code !in listOf(200, 201, 204)) {
                throw IllegalStateException("WebDAV PUT failed: HTTP ${resp.code}")
            }
            resp.code
        }
    }

    internal fun parseMultiStatusXml(xml: String): List<WebDavEntry> {
        if (xml.isBlank()) return emptyList()
        val responseRegex = Regex("""<(?:\w+:)?response\b[^>]*>(.*?)</(?:\w+:)?response>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val hrefRegex = Regex("""<(?:\w+:)?href[^>]*>(.*?)</(?:\w+:)?href>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val nameRegex = Regex("""<(?:\w+:)?displayname[^>]*>(.*?)</(?:\w+:)?displayname>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val sizeRegex = Regex("""<(?:\w+:)?getcontentlength[^>]*>(\d+)</(?:\w+:)?getcontentlength>""", RegexOption.IGNORE_CASE)
        val collectionRegex = Regex("""<(?:\w+:)?collection\b""", RegexOption.IGNORE_CASE)

        return responseRegex.findAll(xml).mapNotNull { match ->
            val block = match.groupValues[1]
            val href = hrefRegex.find(block)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (href.isBlank()) return@mapNotNull null
            val display = nameRegex.find(block)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: href.trimEnd('/').substringAfterLast('/')
            val size = sizeRegex.find(block)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
            val isDir = collectionRegex.containsMatchIn(block) || href.endsWith("/")
            WebDavEntry(href = href, displayName = display, isDirectory = isDir, sizeBytes = size)
        }.toList()
    }
}

private fun decodeUriComp(value: String): String {
    return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}
