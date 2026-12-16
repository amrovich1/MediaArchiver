package com.mediaarchiver.data.prefs

import com.mediaarchiver.data.db.AudioFormat
import com.mediaarchiver.data.db.EngineKind
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.VideoContainer
import kotlinx.serialization.Serializable
import java.util.Locale

@Serializable
enum class DownloadFileCategory(
    val defaultSubfolder: String,
    val defaultSegments: Int
) {
    VIDEO("Video", 8),
    AUDIO("Audio", 4),
    IMAGE("Images", 4),
    DOCUMENT("Docs", 4),
    ARCHIVE("Archives", 8),
    APK("APK", 4),
    TORRENT("Torrents", 1),
    OTHER("Other", 8);

    companion object {
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "flv", "3gp")
        private val AUDIO_EXTS = setOf("mp3", "m4a", "opus", "flac", "ogg", "wav", "aac", "wma")
        private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif", "svg", "heic")
        private val DOC_EXTS = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "epub", "md", "rtf")
        private val ARCHIVE_EXTS = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "tgz", "iso", "dmg")
        private val APK_EXTS = setOf("apk", "apks", "xapk", "exe", "msi")

        fun classify(
            url: String = "",
            mimeType: String = "",
            fileName: String = "",
            engineKind: EngineKind = EngineKind.DIRECT,
            mediaType: MediaType = MediaType.VIDEO
        ): DownloadFileCategory {
            val lowerUrl = url.trim().lowercase(Locale.US)
            if (engineKind == EngineKind.TORRENT ||
                lowerUrl.startsWith("magnet:") ||
                lowerUrl.substringBefore('?').endsWith(".torrent") ||
                mimeType.equals("application/x-bittorrent", ignoreCase = true)
            ) {
                return TORRENT
            }

            val cleanTarget = fileName.ifBlank {
                lowerUrl.substringBefore('?').substringBefore('#').substringAfterLast('/')
            }
            val ext = cleanTarget.substringAfterLast('.', "").lowercase(Locale.US)
            val mime = mimeType.lowercase(Locale.US)

            return when {
                ext in APK_EXTS || mime == "application/vnd.android.package-archive" -> APK
                ext in ARCHIVE_EXTS || mime.contains("zip") || mime.contains("rar") || mime.contains("7z") || mime.contains("x-tar") -> ARCHIVE
                ext in DOC_EXTS || mime == "application/pdf" || mime.startsWith("text/") && !mime.contains("html") -> DOCUMENT
                ext in IMAGE_EXTS || mime.startsWith("image/") -> IMAGE
                ext in AUDIO_EXTS || mime.startsWith("audio/") || (engineKind == EngineKind.YTDLP && mediaType == MediaType.AUDIO) -> AUDIO
                ext in VIDEO_EXTS || mime.startsWith("video/") || engineKind == EngineKind.YTDLP -> VIDEO
                else -> OTHER
            }
        }
    }
}

@Serializable
enum class FileExistsPolicy {
    ASK,
    AUTO_RENAME,
    REPLACE
}

@Serializable
enum class UserAgentPreset {
    DESKTOP,
    MOBILE,
    CUSTOM
}

@Serializable
enum class GoogleDriveBackupSchedule {
    DAILY,
    WEEKLY,
    ON_CHANGE
}

@Serializable
enum class GoogleDriveRestoreMode {
    MERGE,
    REPLACE
}

@Serializable
data class DownloadPresetProfile(
    val id: String,
    val titleAr: String,
    val titleEn: String,
    val mediaType: MediaType = MediaType.VIDEO,
    val maxHeight: Int = 720,
    val videoContainer: VideoContainer = VideoContainer.MP4,
    val audioFormat: AudioFormat = AudioFormat.M4A,
    val audioBitrateKbps: Int = 192,
    val directSegments: Int = 8,
    val concurrentFragments: Int = 4,
    val speedLimitKbps: Int = 0
)

fun defaultDownloadPresetProfiles(): List<DownloadPresetProfile> = listOf(
    DownloadPresetProfile(
        id = "fast",
        titleAr = "سريع",
        titleEn = "Fast",
        mediaType = MediaType.VIDEO,
        maxHeight = 720,
        videoContainer = VideoContainer.MP4,
        audioFormat = AudioFormat.M4A,
        audioBitrateKbps = 192,
        directSegments = 12,
        concurrentFragments = 6,
        speedLimitKbps = 0
    ),
    DownloadPresetProfile(
        id = "best_quality",
        titleAr = "أعلى جودة",
        titleEn = "Highest Quality",
        mediaType = MediaType.VIDEO,
        maxHeight = 2160,
        videoContainer = VideoContainer.MP4,
        audioFormat = AudioFormat.FLAC,
        audioBitrateKbps = 320,
        directSegments = 8,
        concurrentFragments = 4,
        speedLimitKbps = 0
    ),
    DownloadPresetProfile(
        id = "data_saver",
        titleAr = "توفير البيانات",
        titleEn = "Data Saver",
        mediaType = MediaType.VIDEO,
        maxHeight = 480,
        videoContainer = VideoContainer.MP4,
        audioFormat = AudioFormat.M4A,
        audioBitrateKbps = 128,
        directSegments = 4,
        concurrentFragments = 2,
        speedLimitKbps = 0
    ),
    DownloadPresetProfile(
        id = "audio_only",
        titleAr = "صوت فقط",
        titleEn = "Audio Only",
        mediaType = MediaType.AUDIO,
        maxHeight = 720,
        videoContainer = VideoContainer.MP4,
        audioFormat = AudioFormat.M4A,
        audioBitrateKbps = 192,
        directSegments = 4,
        concurrentFragments = 2,
        speedLimitKbps = 0
    )
)

@Serializable
data class FileTypeProfile(
    val category: DownloadFileCategory,
    val subfolder: String = category.defaultSubfolder,
    val filenameTemplate: String = "{title}",
    val segments: Int = category.defaultSegments,
    val speedLimitKbps: Int = 0,
    val existsPolicy: FileExistsPolicy = FileExistsPolicy.AUTO_RENAME,
    val openAfterDownload: Boolean = false
)

fun defaultFileTypeProfiles(): Map<DownloadFileCategory, FileTypeProfile> =
    DownloadFileCategory.entries.associateWith { cat ->
        FileTypeProfile(
            category = cat,
            subfolder = cat.defaultSubfolder,
            filenameTemplate = "{title}",
            segments = cat.defaultSegments,
            speedLimitKbps = 0,
            existsPolicy = FileExistsPolicy.AUTO_RENAME,
            openAfterDownload = false
        )
    }
