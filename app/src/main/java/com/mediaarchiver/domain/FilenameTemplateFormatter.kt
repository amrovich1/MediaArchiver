package com.mediaarchiver.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FilenameTemplateFormatter {

    val AVAILABLE_TOKENS = listOf(
        "{title}",
        "{platform}",
        "{channel}",
        "{date}",
        "{quality}",
        "{seq}",
        "{id}"
    )

    fun formatFilename(
        template: String,
        title: String,
        platform: String,
        channel: String,
        quality: String,
        id: String,
        timestampMs: Long = System.currentTimeMillis(),
        seq: Int = 1
    ): String {
        val rawTemplate = template.trim().ifBlank { "{title}" }
        val dateText = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))
        val safeTitle = sanitizeSegment(title).ifBlank { "media" }
        val safePlatform = sanitizeSegment(platform).ifBlank { "Web" }
        val safeChannel = sanitizeSegment(channel).ifBlank { "Unknown" }
        val safeQuality = sanitizeSegment(quality).ifBlank { "best" }
        val safeId = sanitizeSegment(id).ifBlank { timestampMs.toString() }
        val seqText = String.format(Locale.US, "%02d", seq.coerceAtLeast(1))

        val replaced = rawTemplate
            .replace("{title}", safeTitle, ignoreCase = true)
            .replace("{platform}", safePlatform, ignoreCase = true)
            .replace("{channel}", safeChannel, ignoreCase = true)
            .replace("{date}", dateText, ignoreCase = true)
            .replace("{quality}", safeQuality, ignoreCase = true)
            .replace("{seq}", seqText, ignoreCase = true)
            .replace("{id}", safeId, ignoreCase = true)

        return sanitizeSegment(replaced)
            .ifBlank { safeTitle }
            .take(120)
            .trimEnd('.', '_', '-', ' ')
            .ifBlank { "media_$timestampMs" }
    }

    fun sanitizeSegment(raw: String): String {
        return com.mediaarchiver.security.VeloUrlSecurity.sanitizeFileName(raw)
    }

    fun formatSubfolderName(platform: String): String {
        return sanitizeSegment(platform).take(40)
    }

    fun samplePreview(template: String, isArabic: Boolean): String {
        val sampleTitle = if (isArabic) "مراجعة_التقنية" else "Tech_Review"
        val sampleChannel = if (isArabic) "القناة_التقنية" else "VeloLab"
        return formatFilename(
            template = template,
            title = sampleTitle,
            platform = if (com.mediaarchiver.BuildConfig.IS_PLAY_EDITION) "Archive.org" else "YouTube",
            channel = sampleChannel,
            quality = "1080p",
            id = "sample_01",
            seq = 1
        ) + ".mp4"
    }
}
