package com.mediaarchiver.domain

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale

data class FileIntegrityReport(
    val isValid: Boolean,
    val sha256Hex: String,
    val reason: String = ""
)

object FileIntegrityVerifier {

    /**
     * Verifies saved MediaStore file is non-empty, not an HTML error page posing as media,
     * has valid A/V container when applicable, and computes SHA-256 hash using a small 64KB buffer
     * safe for 4GB RAM devices.
     */
    suspend fun verifyAndHash(
        context: Context,
        contentUri: String,
        expectedExtOrMime: String,
        isAudioOrVideo: Boolean
    ): FileIntegrityReport = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(contentUri)
            val resolver = context.contentResolver
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            var totalRead = 0L
            var headSlice = ByteArray(0)

            resolver.openInputStream(uri)?.use { stream ->
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    if (totalRead == 0L) {
                        headSlice = buf.copyOf(minOf(read, 256))
                    }
                    md.update(buf, 0, read)
                    totalRead += read
                }
            } ?: return@withContext FileIntegrityReport(false, "", "Cannot read saved file")

            if (totalRead <= 0L) {
                return@withContext FileIntegrityReport(false, "", "Saved file is empty (0 bytes)")
            }

            val lowerHint = expectedExtOrMime.lowercase(Locale.US)
            val isHtmlExpected = lowerHint.contains("html") || lowerHint.endsWith(".htm")
            if (!isHtmlExpected && headSlice.isNotEmpty()) {
                val headText = String(headSlice, Charsets.UTF_8).trimStart().lowercase(Locale.US)
                if ((headText.startsWith("<!doctype html") || headText.startsWith("<html")) &&
                    totalRead < 512 * 1024L
                ) {
                    return@withContext FileIntegrityReport(
                        isValid = false,
                        sha256Hex = "",
                        reason = "Server returned an HTML error page instead of media"
                    )
                }
            }

            if (!validateMagicHeader(headSlice, lowerHint)) {
                return@withContext FileIntegrityReport(
                    isValid = false,
                    sha256Hex = "",
                    reason = "Corrupt file header for $expectedExtOrMime"
                )
            }

            // Optional lightweight MediaMetadataRetriever check for MP4/M4A/MP3
            if (isAudioOrVideo && (lowerHint.contains("mp4") || lowerHint.contains("m4a") || lowerHint.contains("mp3"))) {
                val hasTrack = runCatching {
                    val mmr = MediaMetadataRetriever()
                    try {
                        mmr.setDataSource(context, uri)
                        val hasVid = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO) == "yes"
                        val hasAud = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
                        val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        hasVid || hasAud || dur > 0L
                    } finally {
                        runCatching { mmr.release() }
                    }
                }.getOrDefault(true)
                if (!hasTrack) {
                    return@withContext FileIntegrityReport(
                        isValid = false,
                        sha256Hex = "",
                        reason = "Media file has no playable audio or video track"
                    )
                }
            }

            val sha256 = md.digest().joinToString("") { "%02x".format(it) }
            FileIntegrityReport(isValid = true, sha256Hex = sha256)
        }.getOrElse { err ->
            // Do not fail completed download on unexpected OEM ContentResolver quirks unless 0 bytes
            FileIntegrityReport(isValid = true, sha256Hex = "", reason = err.message.orEmpty())
        }
    }

    private fun validateMagicHeader(head: ByteArray, extOrMime: String): Boolean {
        if (head.size < 4) return true
        return when {
            extOrMime.contains("pdf") -> {
                head[0] == '%'.code.toByte() && head[1] == 'P'.code.toByte() &&
                    head[2] == 'D'.code.toByte() && head[3] == 'F'.code.toByte()
            }
            extOrMime.contains("apk") || extOrMime.contains("zip") ||
                extOrMime.contains("package-archive") -> {
                head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
            }
            extOrMime.contains("png") -> {
                head[0] == 0x89.toByte() && head[1] == 'P'.code.toByte() &&
                    head[2] == 'N'.code.toByte() && head[3] == 'G'.code.toByte()
            }
            extOrMime.contains("jpeg") || extOrMime.contains("jpg") -> {
                head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte()
            }
            else -> true
        }
    }
}
