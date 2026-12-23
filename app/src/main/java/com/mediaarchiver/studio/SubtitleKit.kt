package com.mediaarchiver.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.effect.TextureOverlay
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.google.common.collect.ImmutableList
import com.mediaarchiver.data.prefs.FileExistsPolicy
import com.mediaarchiver.engine.DirectDownloader
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** words = (start ms, word), filled only when the file itself carries word timings. */
data class Cue(val start: Long, val end: Long, val text: String, val words: List<Pair<Long, String>> = emptyList())

data class Parsed(val cues: List<Cue>, val dropped: Int)

object SubtitleKit {
    private val time = Regex("(?:(\\d+):)?(\\d{1,2}):(\\d{2})[.,](\\d{1,3})")
    private val tags = Regex("<[^>]*>|\\{[^}]*\\}")
    private val vttWord = Regex("<((?:\\d+:)?\\d{2}:\\d{2}\\.\\d{3})>([^<]*)")
    private val karaoke = Regex("\\{\\\\[kK][fo]?(\\d+)\\}([^{]*)")
    private val microDvd = Regex("^\\{(\\d+)\\}\\{(\\d+)\\}(.*)$")

    private fun ms(value: String): Long? {
        val m = time.find(value) ?: return null
        val (h, min, s, f) = m.destructured
        return ((h.toLongOrNull() ?: 0L) * 3600 + min.toLong() * 60 + s.toLong()) * 1000 + f.padEnd(3, '0').toLong()
    }

    fun read(ctx: Context, uri: Uri): Parsed {
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: error("unreadable")
        check(bytes.size < 5_000_000) { "not a subtitle file" }
        val utf8 = String(bytes, Charsets.UTF_8)
        // Older Arabic subtitle files are usually Windows-1256.
        val text = if ('\uFFFD' in utf8) String(bytes, Charset.forName("windows-1256")) else utf8
        return parse(text.removePrefix("\uFEFF"))
    }

    fun parse(text: String): Parsed {
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n")
        val cues = ArrayList<Cue>()
        var dropped = 0
        fun clean(raw: String): String {
            dropped += tags.findAll(raw).count()
            return tags.replace(raw, "").trim()
        }
        var fps = 23.976
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val dvd = microDvd.find(line)
            if (line.startsWith("Dialogue:")) {
                val part = line.removePrefix("Dialogue:").split(",", limit = 10)
                val start = part.getOrNull(1)?.let { ms(it) }
                val end = part.getOrNull(2)?.let { ms(it) }
                if (part.size == 10 && start != null && end != null) {
                    var at: Long = start
                    val words = karaoke.findAll(part[9]).map { m ->
                        val word = at to m.groupValues[2]
                        at += m.groupValues[1].toLong() * 10
                        word
                    }.toList()
                    val body = part[9].replace("\\N", "\n").replace("\\n", "\n")
                    cues.add(Cue(start, end, clean(body), words))
                }
            } else if (dvd != null) {
                val (a, b, body) = dvd.destructured
                val rate = body.toDoubleOrNull()
                if (a == "1" && b == "1" && rate != null) fps = rate
                else cues.add(Cue((a.toLong() * 1000 / fps).toLong(), (b.toLong() * 1000 / fps).toLong(), clean(body.replace('|', '\n'))))
            } else if ("-->" in line) {
                val start = ms(line.substringBefore("-->"))
                val end = ms(line.substringAfter("-->"))
                val body = StringBuilder()
                while (i + 1 < lines.size && lines[i + 1].isNotBlank()) body.appendLine(lines[++i])
                if (start != null && end != null) {
                    val raw = body.toString().trim()
                    val timed = vttWord.findAll(raw).map { (ms(it.groupValues[1]) ?: start) to it.groupValues[2] }.toList()
                    val words = if (timed.isEmpty()) timed else {
                        val lead = raw.substringBefore('<')
                        if (lead.isBlank()) timed else listOf(start to lead) + timed
                    }
                    cues.add(Cue(start, end, clean(raw), words))
                }
            }
            i++
        }
        return Parsed(cues.filter { it.text.isNotBlank() }.sortedBy { it.start }, dropped)
    }

    fun shift(cues: List<Cue>, offset: Long) = cues.mapNotNull { c ->
        if (c.end + offset <= 0) null
        else Cue((c.start + offset).coerceAtLeast(0), c.end + offset, c.text, c.words.map { (it.first + offset).coerceAtLeast(0) to it.second })
    }

    private fun stamp(v: Long, format: String): String {
        val h = v / 3_600_000
        val m = v / 60_000 % 60
        val s = v / 1000 % 60
        return when (format) {
            "ass" -> String.format(Locale.US, "%d:%02d:%02d.%02d", h, m, s, v % 1000 / 10)
            "srt" -> String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, v % 1000)
            else -> String.format(Locale.US, "%02d:%02d:%02d.%03d", h, m, s, v % 1000)
        }
    }

    fun write(cues: List<Cue>, format: String): String = buildString {
        if (format == "vtt") append("WEBVTT\n\n")
        if (format == "ass") {
            append("[Script Info]\nScriptType: v4.00+\n\n[V4+ Styles]\n")
            append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n")
            append("Style: Default,Arial,20,&H00FFFFFF,&H000000FF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,2,0,2,10,10,10,1\n\n")
            append("[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n")
        }
        cues.forEachIndexed { index, c ->
            if (format == "ass") {
                append("Dialogue: 0,${stamp(c.start, format)},${stamp(c.end, format)},Default,,0,0,0,,${c.text.replace("\n", "\\N")}\n")
            } else {
                if (format == "srt") append("${index + 1}\n")
                append("${stamp(c.start, format)} --> ${stamp(c.end, format)}\n${c.text}\n\n")
            }
        }
    }

    fun save(ctx: Context, cues: List<Cue>, base: String, format: String): String {
        val file = File(ctx.cacheDir, VeloUrlSecurity.sanitizeFileName("$base.$format"))
        file.writeText(write(cues, format))
        return publish(ctx, file, if (format == "vtt") "text/vtt" else "application/octet-stream")
    }

    private fun publish(ctx: Context, file: File, mime: String): String = try {
        DirectDownloader.saveDirectToDownloads(ctx, file, mime, file.name, "Subtitles", FileExistsPolicy.AUTO_RENAME)
        file.name
    } finally {
        file.delete()
    }

    /** Text tracks that Android itself can read (mainly MP4; some MKV files expose none). */
    suspend fun extract(ctx: Context, uri: Uri, base: String): List<String> = withContext(Dispatchers.IO) {
        val probe = MediaExtractor()
        val tracks = try {
            probe.setDataSource(ctx, uri, null)
            (0 until probe.trackCount).filter {
                val mime = probe.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty()
                mime.startsWith("text/") || mime == "application/x-subrip"
            }
        } finally {
            probe.release()
        }
        tracks.mapIndexedNotNull { n, track ->
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(ctx, uri, null)
                extractor.selectTrack(track)
                val timed3g = extractor.getTrackFormat(track).getString(MediaFormat.KEY_MIME) == "text/3gpp-tt"
                val buffer = ByteBuffer.allocate(256 * 1024)
                val samples = ArrayList<Pair<Long, String>>()
                while (true) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val data = ByteArray(size)
                    buffer.position(0)
                    buffer.get(data)
                    buffer.clear()
                    val body = if (timed3g && size >= 2) {
                        val length = ((data[0].toInt() and 255) shl 8) or (data[1].toInt() and 255)
                        String(data, 2, minOf(length, size - 2), Charsets.UTF_8)
                    } else {
                        String(data, Charsets.UTF_8)
                    }
                    samples.add(extractor.sampleTime / 1000 to body.trim())
                    extractor.advance()
                }
                val cues = samples.mapIndexedNotNull { i, s ->
                    if (s.second.isBlank()) null else Cue(s.first, samples.getOrNull(i + 1)?.first ?: (s.first + 3000), s.second)
                }
                if (cues.isEmpty()) null else save(ctx, cues, "${base}_track${n + 1}", "srt")
            } finally {
                extractor.release()
            }
        }
    }

    /** Draws the lines into the picture. Re-encodes the video. */
    suspend fun burnIn(ctx: Context, video: Uri, cues: List<Cue>, base: String): String {
        val (width, height) = withContext(Dispatchers.IO) {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(ctx, video)
                val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: error("no video")
                val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: error("no video")
                val turn = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
                val rawW = if (turn % 180 != 0) h else w
                val rawH = if (turn % 180 != 0) w else h
                (rawW and 1.inv()).coerceAtLeast(2) to (rawH and 1.inv()).coerceAtLeast(2)
            } finally {
                r.release()
            }
        }
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (minOf(width, height) * 0.055f).coerceAtLeast(16f)
            setShadowLayer(textSize / 8f, 0f, 0f, Color.BLACK)
        }
        val overlay = object : BitmapOverlay() {
            private var shown = ""
            override fun getBitmap(presentationTimeUs: Long): Bitmap {
                val now = presentationTimeUs / 1000
                val text = cues.filter { now >= it.start && now < it.end }.joinToString("\n") { it.text }
                if (text != shown) {
                    shown = text
                    bitmap.eraseColor(Color.TRANSPARENT)
                    if (text.isNotEmpty()) {
                        val layoutWidth = (width * 0.9f).toInt().coerceAtLeast(1)
                        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, layoutWidth)
                            .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
                        val canvas = Canvas(bitmap)
                        canvas.translate(width * 0.05f, (height * 0.94f - layout.height).coerceAtLeast(0f))
                        layout.draw(canvas)
                    }
                }
                return bitmap
            }
        }
        val safeBase = VeloUrlSecurity.sanitizeFileName(base).ifBlank { "media" }
        val out = File(ctx.cacheDir, VeloUrlSecurity.sanitizeFileName("${safeBase}_subtitled.mp4"))
        try {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine<Unit> { done ->
                    val transformer = Transformer.Builder(ctx)
                        .setVideoMimeType(MimeTypes.VIDEO_H264)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (done.isActive) done.resume(Unit)
                            }

                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                if (done.isActive) done.resumeWithException(exportException)
                            }
                        })
                        .build()
                    val item = EditedMediaItem.Builder(MediaItem.fromUri(video))
                        .setEffects(Effects(emptyList(), listOf(OverlayEffect(ImmutableList.of<TextureOverlay>(overlay)))))
                        .build()
                    done.invokeOnCancellation { android.os.Handler(android.os.Looper.getMainLooper()).post { transformer.cancel() } }
                    transformer.start(item, out.path)
                }
            }
            return withContext(Dispatchers.IO) { publish(ctx, out, "video/mp4") }
        } finally {
            runCatching { out.delete() }
        }
    }
}
