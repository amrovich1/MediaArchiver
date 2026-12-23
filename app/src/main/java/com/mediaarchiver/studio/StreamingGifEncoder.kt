package com.mediaarchiver.studio

import android.graphics.Bitmap
import java.io.OutputStream

/** GIF89a with a palette built from the clip, LZW compression and unchanged pixels left transparent. */
internal class StreamingGifEncoder(
    private val out: OutputStream,
    private val width: Int,
    private val height: Int,
    samples: List<Bitmap>,
    colors: Int
) {
    private val palette = medianCut(samples, colors.coerceIn(16, 256) - 1)
    private val transparent = 255
    private val lookup = IntArray(32768) { -1 }
    private val pixels = IntArray(width * height)
    private val canvas = IntArray(width * height) { -1 }

    init {
        out.write("GIF89a".toByteArray())
        short(width); short(height)
        out.write(0xF7); out.write(0); out.write(0)
        for (i in 0 until 256) {
            val c = palette.getOrElse(i) { 0 }
            out.write(c shr 16 and 255); out.write(c shr 8 and 255); out.write(c and 255)
        }
        out.write(byteArrayOf(0x21, 0xFF.toByte(), 0x0B))
        out.write("NETSCAPE2.0".toByteArray())
        out.write(byteArrayOf(3, 1, 0, 0, 0))
    }

    fun add(frame: Bitmap, delayCs: Int) {
        frame.getPixels(pixels, 0, width, 0, 0, width, height)
        val indexed = IntArray(pixels.size) { i ->
            val index = nearest(pixels[i])
            if (index == canvas[i]) transparent else index.also { canvas[i] = it }
        }
        out.write(byteArrayOf(0x21, 0xF9.toByte(), 4, 0x05))
        short(delayCs)
        out.write(transparent); out.write(0)
        out.write(0x2C)
        short(0); short(0); short(width); short(height)
        out.write(0)
        lzw(indexed)
    }

    fun finish() = out.write(0x3B)

    private fun nearest(color: Int): Int {
        val key = (color shr 9 and 0x7C00) or (color shr 6 and 0x3E0) or (color shr 3 and 0x1F)
        if (lookup[key] >= 0) return lookup[key]
        var best = 0
        var bestDistance = Int.MAX_VALUE
        for (i in palette.indices) {
            val r = (color shr 16 and 255) - (palette[i] shr 16 and 255)
            val g = (color shr 8 and 255) - (palette[i] shr 8 and 255)
            val b = (color and 255) - (palette[i] and 255)
            val d = 2 * r * r + 4 * g * g + 3 * b * b
            if (d < bestDistance) { bestDistance = d; best = i }
        }
        lookup[key] = best
        return best
    }

    private fun medianCut(samples: List<Bitmap>, count: Int): IntArray {
        val all = ArrayList<Int>()
        samples.forEach { bitmap ->
            val data = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(data, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            for (i in data.indices step maxOf(1, data.size / 6000)) all.add(data[i] and 0xFFFFFF)
        }
        if (all.isEmpty()) return intArrayOf(0x000000)
        val boxes = mutableListOf<List<Int>>(all)
        fun range(box: List<Int>, shift: Int) =
            box.maxOf { it shr shift and 255 } - box.minOf { it shr shift and 255 }
        fun spread(box: List<Int>) = maxOf(range(box, 16), range(box, 8), range(box, 0))
        val spreads = mutableListOf(spread(all))
        while (boxes.size < count) {
            val i = spreads.indices.maxByOrNull { spreads[it].toLong() * boxes[it].size } ?: break
            if (spreads[i] == 0) break
            val box = boxes[i]
            val shift = intArrayOf(16, 8, 0).maxByOrNull { range(box, it) } ?: 0
            val sorted = box.sortedBy { it shr shift and 255 }
            val low = sorted.subList(0, sorted.size / 2)
            val high = sorted.subList(sorted.size / 2, sorted.size)
            boxes[i] = low
            spreads[i] = spread(low)
            boxes.add(high)
            spreads.add(spread(high))
        }
        return IntArray(boxes.size) { n ->
            val box = boxes[n]
            fun average(shift: Int) = (box.sumOf { (it shr shift and 255).toLong() } / box.size).toInt()
            (average(16) shl 16) or (average(8) shl 8) or average(0)
        }
    }

    private fun lzw(data: IntArray) {
        out.write(8)
        val block = ByteArray(255)
        var length = 0
        var bits = 0
        var bitCount = 0
        var codeSize = 9
        var next = 258
        val table = HashMap<Int, Int>()
        fun flush() {
            if (length > 0) { out.write(length); out.write(block, 0, length); length = 0 }
        }
        fun emit(code: Int) {
            bits = bits or (code shl bitCount)
            bitCount += codeSize
            while (bitCount >= 8) {
                block[length++] = bits.toByte()
                bits = bits ushr 8
                bitCount -= 8
                if (length == 255) flush()
            }
        }
        emit(256)
        if (data.isEmpty()) {
            emit(257)
            if (bitCount > 0) block[length++] = bits.toByte()
            flush()
            out.write(0)
            return
        }
        var prefix = data[0]
        for (i in 1 until data.size) {
            val value = data[i]
            val key = (prefix shl 8) or value
            val found = table[key]
            if (found != null) {
                prefix = found
                continue
            }
            emit(prefix)
            if (next < 4096) {
                if (next == (1 shl codeSize)) codeSize++
                table[key] = next++
            } else {
                emit(256)
                table.clear()
                codeSize = 9
                next = 258
            }
            prefix = value
        }
        emit(prefix)
        emit(257)
        if (bitCount > 0) block[length++] = bits.toByte()
        flush()
        out.write(0)
    }

    private fun short(v: Int) {
        out.write(v and 255)
        out.write(v shr 8 and 255)
    }
}
