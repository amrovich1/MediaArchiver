package com.mediaarchiver.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.provider.OpenableColumns
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Local audio, image, PDF and ZIP tools. Each result is (saved name, size in bytes). */
object StudioExtras {
    data class Done(val name: String, val bytes: Long)

    fun displayName(ctx: Context, uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull() ?: "file"

    private fun temp(ctx: Context, name: String): File {
        val dir = File(ctx.cacheDir, "studio_extra").apply { mkdirs() }
        return File(dir, VeloUrlSecurity.sanitizeFileName(name))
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
        val first = displayName(ctx, uris.first()).substringBeforeLast('.')
        val out = temp(ctx, "$first.zip")
        val used = HashSet<String>()
        ZipOutputStream(FileOutputStream(out).buffered()).use { zip ->
            uris.forEachIndexed { i, uri ->
                var name = displayName(ctx, uri)
                if (!used.add(name)) name = "${i}_$name"
                zip.putNextEntry(ZipEntry(name))
                open(ctx, uri).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        save(ctx, out, "application/zip", "Compressed")
    }

    suspend fun unzip(ctx: Context, uri: Uri): Done = withContext(Dispatchers.IO) {
        var count = 0
        var total = 0L
        ZipInputStream(open(ctx, uri).buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                // Only the base name is used, so an entry can't escape the folder.
                val out = temp(ctx, entry.name.substringAfterLast('/').substringAfterLast('\\'))
                FileOutputStream(out).use { sink ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = zip.read(buf)
                        if (n < 0) break
                        total += n
                        check(total < 4L shl 30) { "archive too large" }
                        sink.write(buf, 0, n)
                    }
                }
                save(ctx, out, "application/octet-stream", "Extracted")
                check(++count <= 2000) { "too many files" }
            }
        }
        check(count > 0) { "not a readable zip" }
        Done("$count", total)
    }

    private fun decodeImage(ctx: Context, uri: Uri): Bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val side = maxOf(info.size.width, info.size.height)
            if (side > 4096) decoder.setTargetSampleSize((side + 4095) / 4096)
        }

    suspend fun compressImage(ctx: Context, uri: Uri, quality: Int): Done = withContext(Dispatchers.IO) {
        val source = decodeImage(ctx, uri)
        // JPEG has no transparency, so transparent areas become white.
        val flat = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        android.graphics.Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(source, 0f, 0f, null) }
        val out = temp(ctx, displayName(ctx, uri).substringBeforeLast('.') + "_small.jpg")
        FileOutputStream(out).use { flat.compress(Bitmap.CompressFormat.JPEG, quality, it) }
        source.recycle()
        flat.recycle()
        save(ctx, out, "image/jpeg", "Compressed")
    }

    /** Rebuilds each page as a JPEG. Best for scans; text is no longer selectable. */
    suspend fun compressPdf(ctx: Context, uri: Uri): Done = withContext(Dispatchers.IO) {
        val out = temp(ctx, displayName(ctx, uri).substringBeforeLast('.') + "_small.pdf")
        val descriptor = ctx.contentResolver.openFileDescriptor(uri, "r") ?: error("unreadable")
        PdfRenderer(descriptor).use { pdf ->
            FileOutputStream(out).buffered().use { stream ->
                var position = 0L
                val offsets = sortedMapOf<Int, Long>()
                fun write(bytes: ByteArray) { stream.write(bytes); position += bytes.size }
                fun text(s: String) = write(s.toByteArray(Charsets.US_ASCII))
                fun obj(id: Int, body: String) { offsets[id] = position; text("$id 0 obj\n$body\nendobj\n") }
                val pages = pdf.pageCount
                text("%PDF-1.4\n")
                obj(1, "<</Type/Catalog/Pages 2 0 R>>")
                obj(2, "<</Type/Pages/Count $pages/Kids[${(0 until pages).joinToString(" ") { "${3 + it * 3} 0 R" }}]>>")
                for (i in 0 until pages) {
                    val id = 3 + i * 3
                    pdf.openPage(i).use { page ->
                        val w = page.width
                        val h = page.height
                        val bitmap = Bitmap.createBitmap(w * 3 / 2, h * 3 / 2, Bitmap.Config.ARGB_8888)
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        val jpeg = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 65, jpeg)
                        val draw = "q $w 0 0 $h 0 0 cm /I Do Q"
                        obj(id, "<</Type/Page/Parent 2 0 R/MediaBox[0 0 $w $h]/Resources<</XObject<</I ${id + 2} 0 R>>>>/Contents ${id + 1} 0 R>>")
                        obj(id + 1, "<</Length ${draw.length}>>\nstream\n$draw\nendstream")
                        offsets[id + 2] = position
                        text("${id + 2} 0 obj\n<</Type/XObject/Subtype/Image/Width ${bitmap.width}/Height ${bitmap.height}/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode/Length ${jpeg.size()}>>\nstream\n")
                        write(jpeg.toByteArray())
                        text("\nendstream\nendobj\n")
                        bitmap.recycle()
                    }
                }
                val xref = position
                text("xref\n0 ${offsets.size + 1}\n0000000000 65535 f \n")
                offsets.values.forEach { text(String.format(java.util.Locale.US, "%010d 00000 n \n", it)) }
                text("trailer\n<</Size ${offsets.size + 1}/Root 1 0 R>>\nstartxref\n$xref\n%%EOF")
            }
        }
        save(ctx, out, "application/pdf", "Compressed")
    }

    /** kbps == 0 writes lossless WAV, otherwise AAC in M4A at that bitrate. */
    suspend fun convertAudio(ctx: Context, uri: Uri, kbps: Int): Done = withContext(Dispatchers.IO) {
        val wav = kbps == 0
        val base = displayName(ctx, uri).substringBeforeLast('.')
        val out = temp(ctx, if (wav) "$base.wav" else "${base}_${kbps}k.m4a")
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var encoder: MediaCodec? = null
        var muxer: MediaMuxer? = null
        var raf: RandomAccessFile? = null
        try {
            extractor.setDataSource(ctx, uri, null)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("no audio")
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            val dec = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            decoder = dec
            dec.configure(input, null, null, 0)
            dec.start()

            var rate = 0
            var channels = 0
            var frames = 0L
            var muxTrack = -1
            val info = MediaCodec.BufferInfo()
            val encodedInfo = MediaCodec.BufferInfo()

            fun drain(end: Boolean) {
                val enc = encoder ?: return
                while (true) {
                    val index = enc.dequeueOutputBuffer(encodedInfo, if (end) 10_000L else 0L)
                    if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        muxTrack = muxer!!.addTrack(enc.outputFormat)
                        muxer!!.start()
                    } else if (index >= 0) {
                        val config = encodedInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
                        if (!config && encodedInfo.size > 0) {
                            muxer!!.writeSampleData(muxTrack, enc.getOutputBuffer(index)!!, encodedInfo)
                        }
                        enc.releaseOutputBuffer(index, false)
                        if (encodedInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    } else if (!end) {
                        return
                    }
                }
            }

            fun encode(pcm: ByteArray, end: Boolean) {
                val enc = encoder ?: return
                var offset = 0
                var sentEnd = false
                do {
                    val index = enc.dequeueInputBuffer(10_000L)
                    if (index < 0) { drain(false); continue }
                    val buffer = enc.getInputBuffer(index)!!
                    buffer.clear()
                    val frameBytes = 2 * channels
                    val size = minOf(buffer.remaining() / frameBytes * frameBytes, pcm.size - offset)
                    buffer.put(pcm, offset, size)
                    offset += size
                    val flags = if (end && offset >= pcm.size) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    enc.queueInputBuffer(index, 0, size, frames * 1_000_000L / rate, flags)
                    if (flags != 0) sentEnd = true
                    frames += size / frameBytes
                    drain(false)
                } while (offset < pcm.size || (end && !sentEnd))
            }

            var inputDone = false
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
                if (index < 0) continue
                if (info.size > 0) {
                    if (rate == 0) {
                        val format = dec.outputFormat
                        rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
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
                    val data = ByteArray(info.size)
                    dec.getOutputBuffer(index)!!.apply { position(info.offset) }.get(data)
                    if (wav) raf!!.write(data) else encode(data, false)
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
            }
            if (!wav) {
                encode(ByteArray(0), true)
                drain(true)
                muxer!!.stop()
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
