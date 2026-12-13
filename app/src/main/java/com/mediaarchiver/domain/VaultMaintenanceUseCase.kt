package com.mediaarchiver.domain

import android.content.Context
import android.net.Uri
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.engine.detectPlatform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class StorageBucketStat(
    val label: String,
    val bytes: Long,
    val itemCount: Int,
    val fraction: Float
)

data class VaultHealthReport(
    val totalVaultBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val audioBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val totalCompletedCount: Int = 0,
    val totalFailedCount: Int = 0,
    val platformStats: List<StorageBucketStat> = emptyList(),
    val channelStats: List<StorageBucketStat> = emptyList(),
    val missingFileItems: List<DownloadTaskEntity> = emptyList(),
    val duplicateItems: List<DownloadTaskEntity> = emptyList()
)

class VaultMaintenanceUseCase(
    private val context: Context,
    private val dao: DownloadTaskDao
) {
    suspend fun scanVaultHealth(): VaultHealthReport = withContext(Dispatchers.IO) {
        val allLibrary = dao.getAllLibraryTasksOnce()
        val completed = allLibrary.filter { it.status == TaskStatus.COMPLETED }
        val failed = allLibrary.filter { it.status == TaskStatus.FAILED }

        var totalBytes = 0L
        var videoBytes = 0L
        var audioBytes = 0L

        completed.forEach { task ->
            val size = task.fileSizeBytes.coerceAtLeast(0L)
            totalBytes += size
            if (task.mediaType == MediaType.AUDIO) {
                audioBytes += size
            } else {
                videoBytes += size
            }
        }

        val tempDir = File(context.cacheDir, "velo_temp")
        val tempBytes = if (tempDir.exists()) {
            tempDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else 0L

        val denom = totalBytes.coerceAtLeast(1L).toFloat()

        val platformStats = completed
            .groupBy { it.platform.ifBlank { detectPlatform(it.url) } }
            .map { (platform, list) ->
                val sum = list.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
                StorageBucketStat(
                    label = platform,
                    bytes = sum,
                    itemCount = list.size,
                    fraction = (sum / denom).coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.bytes }
            .take(6)

        val channelStats = completed
            .filter { it.channelName.isNotBlank() }
            .groupBy { it.channelName }
            .map { (channel, list) ->
                val sum = list.sumOf { it.fileSizeBytes.coerceAtLeast(0L) }
                StorageBucketStat(
                    label = channel,
                    bytes = sum,
                    itemCount = list.size,
                    fraction = (sum / denom).coerceIn(0f, 1f)
                )
            }
            .sortedByDescending { it.bytes }
            .take(5)

        // Missing file detection via SAF/MediaStore AssetFileDescriptor check
        val missing = completed.filter { task ->
            val uriStr = task.outputUri
            if (uriStr.isNullOrBlank()) {
                true
            } else {
                val exists = runCatching {
                    context.contentResolver.openAssetFileDescriptor(Uri.parse(uriStr), "r")?.use { true } ?: false
                }.getOrDefault(false)
                !exists
            }
        }

        // Duplicate detection: keeps newest copy per canonical URL + mediaType + clip signature
        val seenKeys = mutableSetOf<String>()
        val duplicates = mutableListOf<DownloadTaskEntity>()
        allLibrary
            .sortedByDescending { if (it.completedAt > 0L) it.completedAt else it.createdAt }
            .forEach { task ->
                val canonicalUrl = task.url.trim().lowercase()
                    .substringBefore("?si=")
                    .substringBefore("&si=")
                    .substringBefore("?igsh=")
                val key = "$canonicalUrl|${task.mediaType.name}|${task.clipStartSec}:${task.clipEndSec}"
                if (!seenKeys.add(key)) {
                    duplicates.add(task)
                }
            }

        VaultHealthReport(
            totalVaultBytes = totalBytes,
            videoBytes = videoBytes,
            audioBytes = audioBytes,
            tempCacheBytes = tempBytes,
            totalCompletedCount = completed.size,
            totalFailedCount = failed.size,
            platformStats = platformStats,
            channelStats = channelStats,
            missingFileItems = missing,
            duplicateItems = duplicates
        )
    }

    suspend fun removeRecordsByIds(ids: List<Long>) = withContext(Dispatchers.IO) {
        if (ids.isEmpty()) return@withContext
        dao.deleteByIds(ids)
    }
}
