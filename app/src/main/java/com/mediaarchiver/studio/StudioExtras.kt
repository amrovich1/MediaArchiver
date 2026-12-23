package com.mediaarchiver.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.domain.ArchiveUnpacker
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Local audio, image, PDF and ZIP tools. Each result is (saved name, size in bytes). */
object StudioExtras {
    data class Done(val name: String, val bytes: Long)

    private val videoExts = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "flv", "ts", "mts")
    private val audioExts = setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr")
    private val imageExts = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif")
    private val archiveExts = setOf("zip", "tar", "tgz", "txz", "7z", "gz", "xz")

    fun displayName(ctx: Context, uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "file"

    fun fileSize(ctx: Context, uri: Uri): Long = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
            ?.use { if (it.moveToFirst()) it.getLong(0) else -1L }
            ?.takeIf { it > 0L }
            ?: ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length }
            ?: 0L
    }.getOrDefault(0L).coerceAtLeast(0L)

    fun extOf(name: String): String = name.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.US)

    fun mimeForName(name: String): String {
        val ext = extOf(name)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: when (ext) {
                "mkv" -> "video/x-matroska"
                "mp4", "m4v" -> "video/mp4"
                "webm" -> "video/webm"
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "wav" -> "audio/wav"
                "flac" -> "audio/flac"
                "srt" -> "application/x-subrip"
                "vtt" -> "text/vtt"
                "zip" -> "application/zip"
                "7z" -> "application/x-7z-compressed"
                "pdf" -> "application/pdf"
                else -> "application/octet-stream"
            }
    }

    fun isVideoFile(name: String, mime: String): Boolean =
        mime.startsWith("video/", ignoreCase = true) || extOf(name) in videoExts

    fun isAudioFile(name: String, mime: String): Boolean =
        mime.startsWith("audio/", ignoreCase = true) || extOf(name) in audioExts

    fun isImageFile(name: String, mime: String): Boolean =
        mime.startsWith("image/", ignoreCase = true) || extOf(name) in imageExts

    fun isPdfFile(name: String, mime: String): Boolean =
        mime.equals("application/pdf", ignoreCase = true) || extOf(name) == "pdf"

    fun isArchiveFile(name: String, mime: String): Boolean {
        val lowerName = name.lowercase(Locale.US)
        val lowerMime = mime.lowercase(Locale.US)
        return lowerName.endsWith(".tar.gz") || lowerName.endsWith(".tar.xz") ||
            extOf(name) in archiveExts ||
            lowerMime in setOf(
                "application/zip",
                "application/x-zip-compressed",
                "application/x-zip",
                "multipart/x-zip",
                "application/x-7z-compressed",
                "application/x-tar",
                "application/gzip",
                "application/x-gzip",
                "application/x-xz"
            )
    }

    private fun temp(ctx: Context, name: String): File {
        val dir = File(ctx.cacheDir, "studio_extra").apply { mkdirs() }
        val safe = VeloUrlSecurity.sanitizeFileName(name).ifBlank { "file_${System.currentTimeMillis()}" }
        return File(dir, safe)
    }

    private fun save(ctx: Context, file: File, mime: String, folder: String): Done {
        val done = Done(file.name, file.length())
        try {
            DirectDownloader.saveDirectToDownloads(
                ctx = ctx,
                sourceFile = file,
                mimeType = mime,
                preferredName = file.name,
                subfolder = folder,
                existsPolicy = FileExistsPolicy.AUTO_RENAME
            )
        } finally {
            file.delete()
        }
        return done
    }

    private fun open(ctx: Context, uri: Uri) =
        ctx.contentResolver.openInputStream(uri) ?: error("unreadable")

    suspend fun zip(ctx: Context, uris: List<Uri>): Done = withContext(Dispatchers.IO) {
        check(uris.isNotEmpty()) { "no files" }
        val first = displayName(ctx, uris.first()).substringBeforeLast('.').ifBlank { "archive" }
        val out = temp(ctx, "$first.zip")
        val used = HashSet<String>()
        ZipOutputStream(FileOutputStream(out).buffered()).use { zip ->
            uris.forEachIndexed { i, uri ->
                var name = VeloUrlSecurity.sanitizeFileName(displayName(ctx, uri)).ifBlank { "file_$i" }
                if (!used.add(name.lowercase(Locale.US))) {
                    val dot = name.lastIndexOf('.')
                    name = if (dot > 0) "${name.substring(0, dot)}_$i${name.substring(dot)}" else "${name}_$i"
                    used.add(name.lowercase(Locale.US))
                }
                zip.putNextEntry(ZipEntry(name))
                open(ctx, uri).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        save(ctx, out, "application/zip", "Compressed")
    }

    suspend fun unzip(ctx: Context, uri: Uri): Done = withContext(Dispatchers.IO) {
        val originalName = displayName(ctx, uri)
        val mime = ctx.contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
        val base = VeloUrlSecurity.sanitizeFileName(
            originalName
                .replace(Regex("\\.(tar\\.gz|tar\\.xz)$", RegexOption.IGNORE_CASE), "")
                .substringBeforeLast('.')
        ).ifBlank { "extracted" }
        val archiveFileName = when {
            isArchiveFile(originalName, "") -> VeloUrlSecurity.sanitizeFileName(originalName)
            mime.contains("7z") -> "$base.7z"
            mime.contains("tar") -> "$base.tar"
            mime.contains("gzip") -> "$base.tar.gz"
            mime.contains("xz") -> "$base.tar.xz"
            else -> "$base.zip"
        }

        val workDir = File(ctx.cacheDir, "studio_unzip_${System.currentTimeMillis()}").apply { mkdirs() }
        val archiveFile = File(workDir, archiveFileName)
        val extractDir = File(workDir, "out").apply { mkdirs() }
        var count = 0
        var total = 0L

        try {
            open(ctx, uri).use { input ->
                FileOutputStream(archiveFile).buffered().use { output ->
                    input.copyTo(output)
                }
            }
            check(archiveFile.length() > 0L) { "empty archive" }

            // Primary: Apache Commons Compress unpacker (handles .zip, .tar, .tar.gz, .tar.xz, .7z with Zip-Slip guard)
            val unpackedByCommons = runCatching {
                ArchiveUnpacker.unpack(archiveFile, extractDir)
            }.getOrNull()

            val extractedFiles = if (unpackedByCommons != null && unpackedByCommons.filesExtracted > 0) {
                extractDir.walkTopDown().filter { it.isFile && it.length() >= 0L }.toList()
            } else {
                // Fallback for streaming-only or unusual ZIP archives
                extractDir.listFiles()?.forEach { it.deleteRecursively() }
                val fallbackList = ArrayList<File>()
                val canonicalRoot = extractDir.canonicalPath + File.separator
                ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        try {
                            if (entry.isDirectory) continue
                            val cleanParts = entry.name
                                .replace('\\', '/')
                                .split('/')
                                .filter { it.isNotBlank() && it != "." && it != ".." }
                                .map { VeloUrlSecurity.sanitizeFileName(it) }
                                .filter { it.isNotBlank() }
                            if (cleanParts.isEmpty()) continue
                            val target = File(extractDir, cleanParts.joinToString(File.separator))
                            if (!target.canonicalPath.startsWith(canonicalRoot)) continue
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { sink ->
                                while (true) {
                                    val n = zis.read(buf)
                                    if (n < 0) break
                                    total += n
                                    check(total < 4L shl 30) { "archive too large" }
                                    sink.write(buf, 0, n)
                                }
                            }
                            fallbackList.add(target)
                            check(fallbackList.size <= 2000) { "too many files" }
                        } finally {
                            runCatching { zis.closeEntry() }
                        }
                    }
                }
                total = 0L
                fallbackList
            }

            check(extractedFiles.isNotEmpty()) { "not a readable archive" }
            val folder = "Extracted/$base"
            for (file in extractedFiles) {
                val len = file.length()
                total += len
                check(total < 4L shl 30) { "archive too large" }
                val inferredMime = mimeForName(file.name)
                DirectDownloader.saveDirectToDownloads(
                    ctx = ctx,
                    sourceFile = file,
                    mimeType = inferredMime,
                    preferredName = file.name,
                    subfolder = folder,
                    existsPolicy = FileExistsPolicy.AUTO_RENAME
                )
                count++
                check(count <= 2000) { "too many files" }
            }
            Done("$count", total)
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun decodeImage(ctx: Context, uri: Uri): Bitmap =
        runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = maxOf(info.size.width, info.size.height)
                if (side > 4096) decoder.setTargetSampleSize((side + 4095) / 4096)
            }
        }.getOrElse {
            open(ctx, uri).use { stream ->
                BitmapFactory.decodeStream(stream) ?: error("unreadable image")
            }
        }

    suspend fun compressImage(ctx: Context, uri: Uri, quality: Int): Done = withContext(Dispatchers.IO) {
        val source = decodeImage(ctx, uri)
        val flat = Bitmap.createBitmap(source.width.coerceAtLeast(1), source.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val out = temp(ctx, displayName(ctx, uri).substringBeforeLast('.').ifBlank { "image" } + "_small.jpg")
        try {
            // JPEG has no transparency, so transparent areas become white.
            android.graphics.Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(source, 0f, 0f, null) }
            FileOutputStream(out).use { flat.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(20, 95), it) }
        } finally {
            source.recycle()
            flat.recycle()
        }
        save(ctx, out, "image/jpeg", "Compressed")
    }

    /** Rebuilds each page as a JPEG. Best for scans; text is no longer selectable. */
    suspend fun compressPdf(ctx: Context, uri: Uri): Done = withContext(Dispatchers.IO) {
        val out = temp(ctx, displayName(ctx, uri).substringBeforeLast('.').ifBlank { "document" } + "_small.pdf")
        val descriptor = ctx.contentResolver.openFileDescriptor(uri, "r") ?: error("unreadable")
        PdfRenderer(descriptor).use { pdf ->
            val pages = pdf.pageCount
            check(pages > 0) { "empty pdf" }
            FileOutputStream(out).buffered().use { stream ->
                var position = 0L
                val offsets = sortedMapOf<Int, Long>()
                fun write(bytes: ByteArray) { stream.write(bytes); position += bytes.size }
                fun text(s: String) = write(s.toByteArray(Charsets.US_ASCII))
                fun obj(id: Int, body: String) { offsets[id] = position; text("$id 0 obj\n$body\nendobj\n") }
                text("%PDF-1.4\n")
                obj(1, "<</Type/Catalog/Pages 2 0 R>>")
                obj(2, "<</Type/Pages/Count $pages/Kids[${(0 until pages).joinToString(" ") { "${3 + it * 3} 0 R" }}]>>")
                for (i in 0 until pages) {
                    val id = 3 + i * 3
                    pdf.openPage(i).use { page ->
                        val w = page.width.coerceAtLeast(1)
                        val h = page.height.coerceAtLeast(1)
                        val maxSide = maxOf(w, h) * 1.5f
                        val scale = if (maxSide > 1800f) 1800f / maxOf(w, h) else 1.5f
                        val bw = (w * scale).toInt().coerceAtLeast(1)
                        val bh = (h * scale).toInt().coerceAtLeast(1)
                        val bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                            val jpeg = ByteArrayOutputStream()
                            bitmap.compress(Bitmap.CompressFormat.JPEG, 65, jpeg)
                            val draw = "q $w 0 0 $h 0 0 cm /I Do Q"
                            obj(id, "<</Type/Page/Parent 2 0 R/MediaBox[0 0 $w $h]/Resources<</XObject<</I ${id + 2} 0 R>>>>/Contents ${id + 1} 0 R>>")
                            obj(id + 1, "<</Length ${draw.length}>>\nstream\n$draw\nendstream")
                            offsets[id + 2] = position
                            text("${id + 2} 0 obj\n<</Type/XObject/Subtype/Image/Width $bw/Height $bh/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode/Length ${jpeg.size()}>>\nstream\n")
                            write(jpeg.toByteArray())
                            text("\nendstream\nendobj\n")
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
                val xref = position
                text("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
                offsets.values.forEach { text(String.format(Locale.US, "%010d 00000 n \n", it)) }
                text("trailer\n<</Size ${offsets.size + 1}/Root 1 0 R>>\nstartxref\n$xref\n%%EOF")
            }
        }
        save(ctx, out, "application/pdf", "Compressed")
    }

    /** kbps == 0 writes lossless WAV, otherwise AAC in M4A at that bitrate. */
    suspend fun convertAudio(ctx: Context, uri: Uri, kbps: Int): Done = withContext(Dispatchers.IO) {
        val wav = kbps == 0
        val base = displayName(ctx, uri).substringBeforeLast('.').ifBlank { "audio" }
        val out = temp(ctx, if (wav) "$base.wav" else "${base}_${kbps}k.m4a")
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var raf: RandomAccessFile? = null
        try {
            extractor.setDataSource(ctx, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("no audio")
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            val decMime = input.getString(MediaFormat.KEY_MIME) ?: error("no audio mime")
            val dec = MediaCodec.createDecoderByType(decMime)
            decoder = dec
            runCatching { input.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT) }
            dec.configure(input, null, null, 0)
            dec.start()

            var rate = 0
            var channels = 0
            var isFloatPcm = false
            val bytesPerSample = 2
            var frames = 0L
            var muxTrack = -1
            val info = MediaCodec.BufferInfo()
            val encodedInfo = MediaCodec.BufferInfo()

            fun drain(end: Boolean) {
                val enc = encoder ?: return
                var emptyTries = 0
                while (true) {
                    val index = enc.dequeueOutputBuffer(encodedInfo, if (end) 10_000L else 0L)
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val activeMuxer = muxer ?: return
                        muxTrack = activeMuxer.addTrack(enc.outputFormat)
                        activeMuxer.start()
                        muxerStarted = true
                    } else if (index >= 0) {
                        emptyTries = 0
                        val config = encodedInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (!config && encodedInfo.size > 0 && muxerStarted && muxTrack >= 0) {
                            muxer?.writeSampleData(muxTrack, enc.getOutputBuffer(index)!!, encodedInfo)
                        }
                        enc.releaseOutputBuffer(index, false)
                        if (encodedInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    } else if (!end) {
                        return
                    } else if (++emptyTries > 150) {
                        return
                    }
                }
            }

            fun encode(pcm: ByteArray, end: Boolean) {
                val enc = encoder ?: return
                var offset = 0
                var sentEnd = false
                val frameBytes = (bytesPerSample * channels).coerceAtLeast(2)
                do {
                    val index = enc.dequeueInputBuffer(10_000L)
                    if (index < 0) {
                        drain(false)
                        continue
                    }
                    val buffer = enc.getInputBuffer(index)!!
                    buffer.clear()
                    val capacity = (buffer.remaining() / frameBytes) * frameBytes
                    val size = minOf(capacity, pcm.size - offset).coerceAtLeast(0)
                    if (size > 0) {
                        buffer.put(pcm, offset, size)
                        offset += size
                    }
                    val flags = if (end && offset >= pcm.size) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    enc.queueInputBuffer(index, 0, size, frames * 1_000_000L / rate.coerceAtLeast(1), flags)
                    if (flags != 0) sentEnd = true
                    frames += size / frameBytes
                    drain(false)
                } while (offset < pcm.size || (end && !sentEnd))
            }

            fun floatPcmToPcm16(data: ByteArray): ByteArray {
                val fb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
                val outBuf = ByteBuffer.allocate(fb.remaining() * 2).order(ByteOrder.LITTLE_ENDIAN)
                while (fb.hasRemaining()) {
                    val sample = (fb.get().coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    outBuf.putShort(sample)
                }
                return outBuf.array()
            }

            var inputDone = false
            var emptyOutputTries = 0
            while (true) {
                if (!inputDone) {
                    val index = dec.dequeueInputBuffer(10_000L)
                    if (index >= 0) {
                        val size = extractor.readSampleData(dec.getInputBuffer(index)!!, 0)
                        if (size < 0) {
                            dec.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            dec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val index = dec.dequeueOutputBuffer(info, 10_000L)
                if (index < 0) {
                    if (inputDone && index == MediaCodec.INFO_TRY_AGAIN_LATER && ++emptyOutputTries > 200) break
                    continue
                }
                emptyOutputTries = 0
                if (info.size > 0) {
                    if (rate == 0) {
                        val format = dec.outputFormat
                        rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        val pcmEncoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        } else AudioFormat.ENCODING_PCM_16BIT
                        isFloatPcm = pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
                        if (wav) {
                            raf = RandomAccessFile(out, "rw").apply { setLength(0); write(ByteArray(44)) }
                        } else {
                            val target = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels)
                            target.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                            target.setInteger(MediaFormat.KEY_BIT_RATE, kbps * 1000)
                            val enc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                            encoder = enc
                            enc.configure(target, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            enc.start()
                            muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                        }
                    }
                    val raw = ByteArray(info.size)
                    dec.getOutputBuffer(index)!!.apply { position(info.offset) }.get(raw)
                    val pcm = if (isFloatPcm) floatPcmToPcm16(raw) else raw
                    if (wav) raf!!.write(pcm) else encode(pcm, false)
                }
                dec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
            }
            check(rate > 0) { "no audio" }
            raf?.let {
                val size = (it.length() - 44).toInt()
                val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                header.put("RIFF".toByteArray()).putInt(size + 36).put("WAVEfmt ".toByteArray())
                header.putInt(16).putShort(1).putShort(channels.toShort()).putInt(rate)
                header.putInt(rate * channels * 2).putShort((channels * 2).toShort()).putShort(16)
                header.put("data".toByteArray()).putInt(size)
                it.seek(0)
                it.write(header.array())
                it.close()
                raf = null
            }
            if (!wav) {
                encode(ByteArray(0), true)
                drain(true)
                if (muxerStarted) muxer?.stop()
                check(out.length() > 0L) { "audio encode failed" }
            }
            save(ctx, out, if (wav) "audio/wav" else "audio/mp4", "Converted")
        } finally {
            runCatching { raf?.close() }
            runCatching { muxer?.release() }
            runCatching { encoder?.release() }
            runCatching { decoder?.release() }
            extractor.release()
            out.delete()
        }
    }
}
