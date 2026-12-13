package com.mediaarchiver.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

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

enum class MediaType {
    VIDEO,
    AUDIO
}

enum class AudioFormat(val ext: String, val label: String) {
    M4A("m4a", "M4A"),
    MP3("mp3", "MP3"),
    OPUS("opus", "OPUS")
}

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
    val completedAt: Long = 0L
) {
    val hasClip: Boolean
        get() = clipStartSec >= 0 && clipEndSec > clipStartSec

    val isAudioOnly: Boolean
        get() = mediaType == MediaType.AUDIO

    val isFromPlaylist: Boolean
        get() = playlistTitle.isNotBlank()
}
