package com.mediaarchiver.transfer

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import java.util.UUID

/**
 * Generates QR bitmaps and hosts both:
 * 1) "Send from PC" browser upload portal (POST /upload raw body or file upload page)
 * 2) "Offline P2P LAN Share" direct HTTP server so nearby devices on the same Wi-Fi can pull a file without Internet
 */
object LanQrHelper {
    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? = runCatching {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        bmp
    }.getOrNull()

    fun findLocalIpv4Address(): String {
        val candidates = ArrayList<String>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
            while (interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                // Mobile data and VPN addresses are not reachable from the local network.
                if (listOf("rmnet", "ccmni", "tun", "dummy").any { nif.name.startsWith(it) }) continue
                val addrs = nif.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        candidates.add(addr.hostAddress ?: "")
                    }
                }
            }
        }
        return candidates.firstOrNull { it.startsWith("192.168.") }
            ?: candidates.firstOrNull { it.startsWith("10.") }
            ?: candidates.firstOrNull { it.isNotBlank() }
            ?: "127.0.0.1"
    }
}

class LanTransferHttpServer(private val ctx: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var serverSocket: ServerSocket? = null

    @Volatile
    var shareUri: Uri? = null

    @Volatile
    var shareFileName: String = "shared_file"

    @Volatile
    var serverPort: Int = 0
        private set

    @Volatile
    private var shareToken: String = ""

    /** New secret for every session, so old links and codes stop working. */
    private fun newToken(): String = UUID.randomUUID().toString().replace("-", "").take(16)

    fun start(
        onFileReceivedFromPc: (savedName: String) -> Unit
    ): String {
        stop()
        shareToken = newToken()
        val ss = ServerSocket(0)
        serverSocket = ss
        serverPort = ss.localPort
        val ip = LanQrHelper.findLocalIpv4Address()

        scope.launch {
            while (!ss.isClosed) {
                val client = runCatching { ss.accept() }.getOrNull() ?: break
                launch { runCatching { handleClient(client, onFileReceivedFromPc) } }
            }
        }
        return "http://$ip:$serverPort/p/$shareToken"
    }

    fun shareDownloadUrl(): String? {
        if (shareUri == null || serverPort <= 0) return null
        val ip = LanQrHelper.findLocalIpv4Address()
        return "http://$ip:$serverPort/share/$shareToken/${Uri.encode(shareFileName)}"
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverPort = 0
        shareUri = null
    }

    private fun handleClient(
        socket: Socket,
        onFileReceivedFromPc: (String) -> Unit
    ) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val input = BufferedInputStream(sock.getInputStream())
            val output = sock.getOutputStream()

            val headerBytes = ByteArrayOutputStream()
            var prev4 = 0
            while (headerBytes.size() < 16_384) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                prev4 = (prev4 shl 8) or (b and 0xFF)
                if (prev4 == 0x0D0A0D0A) break
            }
            val headerStr = headerBytes.toString("UTF-8")
            val requestLine = headerStr.lineSequence().firstOrNull().orEmpty()
            val parts = requestLine.split(' ')
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.US)
            val path = parts[1]

            if (method == "GET" && path.startsWith("/share/$shareToken")) {
                val targetUri = shareUri
                if (targetUri == null) {
                    writeTextResponse(output, "404 Not Found", "No file selected for LAN sharing.")
                    return
                }
                val fileSize = queryUriSize(targetUri)
                val safeDispName = shareFileName.replace("\"", "_").replace("\r", "").replace("\n", "")
                val hdr = buildString {
                    append("HTTP/1.1 200 OK\r\n")
                    append("Content-Type: application/octet-stream\r\n")
                    append("Content-Disposition: attachment; filename=\"$safeDispName\"\r\n")
                    if (fileSize > 0L) append("Content-Length: $fileSize\r\n")
                    append("Connection: close\r\n\r\n")
                }
                output.write(hdr.toByteArray(Charsets.UTF_8))
                ctx.contentResolver.openInputStream(targetUri)?.use { src ->
                    src.copyTo(output, bufferSize = 64 * 1024)
                }
                output.flush()
                return
            }

            if (method == "POST" && path.startsWith("/upload/$shareToken?")) {
                val contentLength = Regex("""(?im)^Content-Length:\s*(\d+)""")
                    .find(headerStr)?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                val rawName = Regex("""[?&]name=([^&\s]+)""").find(path)?.groupValues?.getOrNull(1)
                    ?.let { runCatching { Uri.decode(it) }.getOrNull() }
                    ?: "pc_upload_${System.currentTimeMillis()}.bin"
                val safeName = VeloUrlSecurity.sanitizeFileName(rawName)
                if (contentLength <= 0L || contentLength > 4L * 1024L * 1024L * 1024L) {
                    writeTextResponse(output, "400 Bad Request", "Invalid Content-Length.")
                    return
                }
                val tmpDir = File(ctx.cacheDir, "pc_uploads").apply { mkdirs() }
                val tmpFile = File(tmpDir, safeName)
                if (!tmpFile.canonicalPath.startsWith(tmpDir.canonicalPath + File.separator)) {
                    writeTextResponse(output, "400 Bad Request", "Invalid filename.")
                    return
                }
                var remaining = contentLength
                val buf = ByteArray(64 * 1024)
                FileOutputStream(tmpFile).use { fos ->
                    while (remaining > 0L) {
                        val toRead = minOf(buf.size.toLong(), remaining).toInt()
                        val r = input.read(buf, 0, toRead)
                        if (r <= 0) break
                        fos.write(buf, 0, r)
                        remaining -= r
                    }
                }
                if (remaining == 0L && tmpFile.exists() && tmpFile.length() > 0L) {
                    DirectDownloader.saveDirectToDownloads(
                        ctx = ctx,
                        sourceFile = tmpFile,
                        mimeType = "application/octet-stream",
                        preferredName = safeName,
                        subfolder = "FromPC",
                        existsPolicy = FileExistsPolicy.AUTO_RENAME
                    )
                    tmpFile.delete()
                    writeTextResponse(output, "200 OK", "Uploaded '$safeName' to Downloads/Velo/FromPC!")
                    onFileReceivedFromPc(safeName)
                } else {
                    tmpFile.delete()
                    writeTextResponse(output, "400 Bad Request", "Incomplete or empty upload.")
                }
                return
            }

            // Serve clean browser upload portal UI
            if (method != "GET" || path != "/p/$shareToken") {
                writeTextResponse(output, "403 Forbidden", "Scan the code shown on your phone. امسح الكود الظاهر على الموبايل.")
                return
            }
            val html = """
                <!doctype html><html><head><meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1"><title>Velo</title>
                <style>
                body{font-family:system-ui,sans-serif;background:#0b1220;color:#f8fafc;display:grid;place-items:center;min-height:100vh;margin:0}
                main{background:#152033;border:2px solid #243049;border-radius:24px;padding:28px;width:min(90vw,380px);text-align:center}
                input{width:100%;margin:16px 0;color:#f8fafc}
                button{width:100%;background:#58cc02;color:#fff;border:0;border-bottom:4px solid #46a302;padding:14px;border-radius:16px;font-size:16px;font-weight:800;cursor:pointer}
                button:disabled{opacity:.5}
                </style></head><body><main>
                <h2>Velo</h2><p dir="rtl">اختر ملفاً لإرساله للموبايل</p><p>Pick a file to send to your phone</p>
                <input type="file" id="f"><button id="b" onclick="send()">إرسال · Send</button><p id="s"></p>
                </main><script>
                async function send(){
                  const file=document.getElementById('f').files[0], s=document.getElementById('s'), b=document.getElementById('b');
                  if(!file){return;}
                  b.disabled=true; s.textContent='جارٍ الإرسال… Sending…';
                  try{
                    const res=await fetch('/upload/$shareToken?name='+encodeURIComponent(file.name),{method:'POST',body:file});
                    s.textContent=res.ok?'✓ تم الإرسال · Sent':'✗ فشل الإرسال · Failed';
                  }catch(e){s.textContent='✗ الموبايل غير متاح · Phone not reachable';}
                  b.disabled=false;
                }
                </script></body></html>
            """.trimIndent()
            val bodyBytes = html.toByteArray(Charsets.UTF_8)
            val hdr = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bodyBytes.size}\r\nConnection: close\r\n\r\n"
            output.write(hdr.toByteArray(Charsets.UTF_8))
            output.write(bodyBytes)
            output.flush()
        }
    }

    private fun queryUriSize(uri: Uri): Long {
        return runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getLong(0) else -1L
            } ?: -1L
        }.getOrDefault(-1L)
    }

    private fun writeTextResponse(out: java.io.OutputStream, status: String, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val hdr = "HTTP/1.1 $status\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(hdr.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }
}
