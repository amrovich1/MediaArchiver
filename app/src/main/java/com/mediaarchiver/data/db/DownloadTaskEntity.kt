package com.mediaarchiver.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
enum class TaskStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED,
    CANCELLED;

    val isActiveQueue: Boolean
        get() = this == QUEUED || this == DOWNLOADING || this == PAUSED

    val isFinishedHistory: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED
}

@Serializable
enum class MediaType {
    VIDEO,
    AUDIO
}

@Serializable
enum class EngineKind {
    YTDLP,
    DIRECT,
    FTP,
    TORRENT
}

@Serializable
enum class AudioFormat(val ext: String, val label: String) {
    M4A("m4a", "M4A"),
    MP3("mp3", "MP3"),
    OPUS("opus", "OPUS"),
    FLAC("flac", "FLAC")
}

@Serializable
enum class VideoContainer(val ext: String, val label: String) {
    MP4("mp4", "MP4"),
    MKV("mkv", "MKV"),
    WEBM("webm", "WebM")
}

@Serializable
@Entity(tableName = "download_tasks")
data class DownloadTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val url: String,
    val title: String,
    val channelName: String = "",
    val playlistTitle: String = "",
    val platform: String = "",
    val thumbnailUrl: String = "",
    val durationSec: Int = 0,
    val mediaType: MediaType = MediaType.VIDEO,
    val targetFormat: String = "mp4",
    val maxHeight: Int = 720,
    val subtitleLang: String? = null,
    val clipStartSec: Int = -1,
    val clipEndSec: Int = -1,
    val estimatedBytes: Long = 0L,
    val preferredClient: String? = null,
    val preferredCookies: Boolean = false,
    val hasPreferred: Boolean = false,
    val status: TaskStatus = TaskStatus.QUEUED,
    val progress: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedText: String = "",
    val etaText: String = "",
    val statusMessage: String = "",
    val errorMessage: String = "",
    val outputUri: String? = null,
    val displayPath: String = "",
    val fileSizeBytes: Long = 0L,
    val priorityOrder: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long = 0L,
    // v3 organization & playback columns
    val isFavorite: Boolean = false,
    val notes: String = "",
    val collectionId: Long? = null,
    val watchPositionMs: Long = 0L,
    // v4 Phase 5 smart engine, conversion, clips, scheduling & limits
    val audioBitrateKbps: Int = 192,
    val embedArtwork: Boolean = true,
    val extraClipsSpec: String = "",
    val filenameTemplate: String = "",
    val speedLimitKbps: Int = 0,
    val scheduledAtMs: Long = 0L,
    val requireCharging: Boolean = false,
    val retryCount: Int = 0,
    // v5 Phase 6 hidden private vault & incognito download flags
    val isPrivateVault: Boolean = false,
    val skipCookies: Boolean = false,
    // v6 DirectDownloader engine & resume metadata
    val engineKind: EngineKind = EngineKind.YTDLP,
    val etag: String = "",
    val lastModified: String = "",
    val mimeType: String = "",
    val refererUrl: String = "",
    val supportsRange: Boolean = false,
    // v7 Universal Downloader (profiles, trace, headers/mirrors/checksum, torrent)
    val profileCategory: String = "OTHER",
    val resolutionTrace: String = "",
    val customHeadersJson: String = "",
    val basicAuthHeader: String = "",
    val mirrorsJson: String = "",
    val expectedChecksum: String = "",
    val checksumAlgorithm: String = "",
    val checksumStatus: String = "",
    val useAccountDomain: String = "",
    val pageSourceUrl: String = "",
    val torrentInfoHash: String = "",
    val torrentSelectedIndices: String = "",
    val torrentSequential: Boolean = false,
    val httpInsecureWarned: Boolean = false,
    val apkWarned: Boolean = false,
    // v8 Overhaul (30-day Trash, Duplicate SHA-256, Fast --load-info-json, Granular ErrorCode)
    val deletedAtMs: Long = 0L,
    val fileHashSha256: String = "",
    val infoJsonPath: String = "",
    val errorCode: String = ""
) {
    val hasClip: Boolean
        get() = (clipStartSec >= 0 && clipEndSec > clipStartSec) || extraClipsSpec.isNotBlank()

    val isAudioOnly: Boolean
        get() = mediaType == MediaType.AUDIO

    val isFromPlaylist: Boolean
        get() = playlistTitle.isNotBlank()

    val isScheduledFuture: Boolean
        get() = scheduledAtMs > System.currentTimeMillis()

    val isInTrash: Boolean
        get() = deletedAtMs > 0L
}
