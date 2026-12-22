package com.mediaarchiver.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadTaskDao {

    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED') ORDER BY CASE status WHEN 'DOWNLOADING' THEN 0 WHEN 'PAUSED' THEN 1 ELSE 2 END, priorityOrder ASC, id ASC")
    fun observeQueueTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED') AND deletedAtMs = 0 ORDER BY CASE WHEN completedAt > 0 THEN completedAt ELSE createdAt END DESC, id DESC")
    fun observeLibraryTasks(): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks WHERE deletedAtMs > 0 ORDER BY deletedAtMs DESC, id DESC")
    fun observeTrashTasks(): Flow<List<DownloadTaskEntity>>

    @Query(
        """
        SELECT download_tasks.* FROM download_tasks
        JOIN download_tasks_fts ON download_tasks.id = download_tasks_fts.docid
        WHERE download_tasks_fts MATCH :ftsQuery
          AND download_tasks.status IN ('COMPLETED', 'FAILED')
          AND download_tasks.deletedAtMs = 0
        ORDER BY CASE WHEN download_tasks.completedAt > 0 THEN download_tasks.completedAt ELSE download_tasks.createdAt END DESC, download_tasks.id DESC
        """
    )
    fun searchLibraryFts(ftsQuery: String): Flow<List<DownloadTaskEntity>>

    @Query("SELECT * FROM download_tasks ORDER BY id ASC")
    suspend fun getAllTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED') AND deletedAtMs = 0 AND isPrivateVault = 0")
    suspend fun getAllLibraryTasksOnce(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status = 'COMPLETED' AND deletedAtMs = 0 AND isPrivateVault = 0")
    suspend fun getCompletedTasksOnce(): List<DownloadTaskEntity>

    @Query("SELECT COUNT(*) FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    fun observeActiveQueueCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM download_tasks WHERE status = 'DOWNLOADING'")
    fun observeRunningCount(): Flow<Int>

    @Query("SELECT * FROM download_tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): DownloadTaskEntity?

    @Query("SELECT * FROM download_tasks WHERE status = 'QUEUED' ORDER BY priorityOrder ASC, id ASC LIMIT :limit")
    suspend fun getNextQueued(limit: Int): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status = 'DOWNLOADING'")
    suspend fun getRunningTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status = 'PAUSED'")
    suspend fun getPausedTasks(): List<DownloadTaskEntity>

    @Query("SELECT * FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    suspend fun getAllActiveQueueTasks(): List<DownloadTaskEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: DownloadTaskEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<DownloadTaskEntity>): List<Long>

    @Query("UPDATE download_tasks SET status = :status, statusMessage = :message WHERE id = :id")
    suspend fun updateStatus(id: Long, status: TaskStatus, message: String)

    @Query("UPDATE download_tasks SET progress = :progress, downloadedBytes = :downloaded, totalBytes = :total, speedText = :speed, etaText = :eta WHERE id = :id")
    suspend fun updateProgress(
        id: Long,
        progress: Float,
        downloaded: Long,
        total: Long,
        speed: String,
        eta: String
    )

    @Query("UPDATE download_tasks SET status = 'COMPLETED', progress = 1.0, outputUri = :outputUri, displayPath = :displayPath, fileSizeBytes = :fileSize, completedAt = :completedAt, speedText = '', etaText = '', errorMessage = '', statusMessage = :message WHERE id = :id")
    suspend fun markCompleted(
        id: Long,
        outputUri: String,
        displayPath: String,
        fileSize: Long,
        completedAt: Long,
        message: String
    )

    @Query("UPDATE download_tasks SET status = 'FAILED', errorMessage = :error, statusMessage = :message, speedText = '', etaText = '', completedAt = :failedAt WHERE id = :id")
    suspend fun markFailed(
        id: Long,
        error: String,
        message: String,
        failedAt: Long
    )

    @Query("UPDATE download_tasks SET status = 'QUEUED', speedText = '', etaText = '', errorMessage = '', errorCode = '', statusMessage = '', infoJsonPath = '' WHERE id = :id")
    suspend fun resetForRetry(id: Long)

    @Query("SELECT id FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED', 'FAILED')")
    suspend fun getResumableTaskIds(): List<Long>

    @Query("UPDATE download_tasks SET etag = :etag, lastModified = :lastModified, mimeType = :mimeType, supportsRange = :supportsRange, totalBytes = CASE WHEN :totalBytes > 0 THEN :totalBytes ELSE totalBytes END WHERE id = :id")
    suspend fun updateDirectMeta(
        id: Long,
        etag: String,
        lastModified: String,
        mimeType: String,
        supportsRange: Boolean,
        totalBytes: Long
    )

    @Query("UPDATE download_tasks SET checksumStatus = :status WHERE id = :id")
    suspend fun updateChecksumStatus(id: Long, status: String)

    @Query("UPDATE download_tasks SET url = :newUrl, resolutionTrace = :trace, status = 'QUEUED', errorMessage = '', errorCode = '', statusMessage = '', speedText = '', etaText = '', infoJsonPath = '' WHERE id = :id")
    suspend fun updateRefreshedUrl(id: Long, newUrl: String, trace: String)

    @Query("UPDATE download_tasks SET url = :newUrl, engineKind = :engineKind, refererUrl = :refererUrl, customHeadersJson = :customHeadersJson, mimeType = :mimeType, targetFormat = :targetFormat, pageSourceUrl = :pageSourceUrl, infoJsonPath = '', resolutionTrace = :trace, status = 'QUEUED', errorMessage = '', errorCode = '', statusMessage = '', speedText = '', etaText = '', progress = 0.0, downloadedBytes = 0, totalBytes = 0, outputUri = NULL, displayPath = '', fileSizeBytes = 0, completedAt = 0 WHERE id = :id")
    suspend fun updateRefreshedTask(
        id: Long,
        newUrl: String,
        engineKind: EngineKind,
        refererUrl: String,
        customHeadersJson: String,
        mimeType: String,
        targetFormat: String,
        pageSourceUrl: String,
        trace: String
    )

    @Query("UPDATE download_tasks SET url = :sourceUrl, engineKind = :engineKind, infoJsonPath = '', status = 'QUEUED', progress = 0.0, downloadedBytes = 0, totalBytes = 0, outputUri = NULL, displayPath = '', fileSizeBytes = 0, completedAt = 0, errorMessage = '', errorCode = '', statusMessage = '', speedText = '', etaText = '', resolutionTrace = '' WHERE id = :id")
    suspend fun resetForFullReextract(id: Long, sourceUrl: String, engineKind: EngineKind)

    @Query("UPDATE download_tasks SET resolutionTrace = :trace WHERE id = :id")
    suspend fun updateTrace(id: Long, trace: String)

    @Query("SELECT * FROM download_tasks WHERE (url = :url OR (title = :title AND :title != '')) AND status IN ('QUEUED', 'DOWNLOADING', 'PAUSED', 'COMPLETED') ORDER BY id DESC LIMIT 1")
    suspend fun findDuplicateActiveOrCompleted(url: String, title: String): DownloadTaskEntity?

    @Query("UPDATE download_tasks SET priorityOrder = :newPriority WHERE id = :id")
    suspend fun updatePriority(id: Long, newPriority: Long)

    @androidx.room.Transaction
    suspend fun reorderPriorities(orderedIds: List<Long>) {
        val base = System.currentTimeMillis()
        orderedIds.forEachIndexed { index, taskId ->
            updatePriority(taskId, base + index)
        }
    }

    @Query("UPDATE download_tasks SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("UPDATE download_tasks SET isPrivateVault = :isPrivate WHERE id = :id")
    suspend fun setPrivateVault(id: Long, isPrivate: Boolean)

    @Query("UPDATE download_tasks SET isPrivateVault = :isPrivate, outputUri = :uri, displayPath = :path WHERE id = :id")
    suspend fun setVaultLocation(id: Long, isPrivate: Boolean, uri: String, path: String)

    @Query("UPDATE download_tasks SET notes = :notes WHERE id = :id")
    suspend fun updateNotes(id: Long, notes: String)

    @Query("UPDATE download_tasks SET collectionId = :collectionId WHERE id = :id")
    suspend fun setCollection(id: Long, collectionId: Long?)

    @Query("UPDATE download_tasks SET watchPositionMs = :positionMs WHERE id = :id")
    suspend fun updateWatchPosition(id: Long, positionMs: Long)

    @Query("UPDATE download_tasks SET speedLimitKbps = :limitKbps WHERE id = :id")
    suspend fun updateSpeedLimit(id: Long, limitKbps: Int)

    @Query("UPDATE download_tasks SET retryCount = retryCount + 1 WHERE id = :id")
    suspend fun incrementRetryCount(id: Long)

    @Query("UPDATE download_tasks SET retryCount = 0 WHERE id = :id")
    suspend fun resetRetryCount(id: Long)

    @Query("UPDATE download_tasks SET scheduledAtMs = :scheduledAtMs, requireCharging = :requireCharging WHERE id = :id")
    suspend fun updateSchedule(id: Long, scheduledAtMs: Long, requireCharging: Boolean)

    @Query("UPDATE download_tasks SET status = 'QUEUED' WHERE status = 'DOWNLOADING'")
    suspend fun recoverInterruptedDownloads()

    @Query("UPDATE download_tasks SET deletedAtMs = :deletedAtMs WHERE id = :id AND isPrivateVault = 0")
    suspend fun moveToTrash(id: Long, deletedAtMs: Long)

    @Query("UPDATE download_tasks SET deletedAtMs = :deletedAtMs WHERE id IN (:ids) AND isPrivateVault = 0")
    suspend fun moveToTrashByIds(ids: List<Long>, deletedAtMs: Long)

    @Query("UPDATE download_tasks SET deletedAtMs = 0 WHERE id = :id")
    suspend fun restoreFromTrash(id: Long)

    @Query("UPDATE download_tasks SET deletedAtMs = 0 WHERE id IN (:ids)")
    suspend fun restoreFromTrashByIds(ids: List<Long>)

    @Query("SELECT * FROM download_tasks WHERE deletedAtMs > 0 AND deletedAtMs < :cutoffMs")
    suspend fun getExpiredTrashTasks(cutoffMs: Long): List<DownloadTaskEntity>

    @Query("DELETE FROM download_tasks WHERE deletedAtMs > 0 AND deletedAtMs < :cutoffMs")
    suspend fun purgeExpiredTrash(cutoffMs: Long)

    @Query("SELECT * FROM download_tasks WHERE deletedAtMs > 0")
    suspend fun getAllTrashTasks(): List<DownloadTaskEntity>

    @Query("DELETE FROM download_tasks WHERE deletedAtMs > 0")
    suspend fun emptyTrash()

    @Query("UPDATE download_tasks SET title = :title, outputUri = :outputUri, displayPath = :displayPath WHERE id = :id")
    suspend fun markRenamed(id: Long, title: String, outputUri: String?, displayPath: String)

    @Query("UPDATE download_tasks SET fileHashSha256 = :hash WHERE id = :id")
    suspend fun updateFileHash(id: Long, hash: String)

    @Query("UPDATE download_tasks SET infoJsonPath = :path WHERE id = :id")
    suspend fun updateInfoJsonPath(id: Long, path: String)

    @Query("UPDATE download_tasks SET status = 'FAILED', errorCode = :errorCode, errorMessage = :error, statusMessage = :message, speedText = '', etaText = '', completedAt = :failedAt WHERE id = :id")
    suspend fun markFailedWithCode(
        id: Long,
        errorCode: String,
        error: String,
        message: String,
        failedAt: Long
    )

    @Query("SELECT * FROM download_tasks WHERE fileHashSha256 = :hash AND :hash != '' AND deletedAtMs = 0 AND status = 'COMPLETED' ORDER BY id ASC")
    suspend fun findTasksBySha256(hash: String): List<DownloadTaskEntity>

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM download_tasks WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    suspend fun deleteAllActiveQueue()

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED') AND deletedAtMs = 0")
    suspend fun clearFinishedHistory()

    @Query("DELETE FROM download_tasks")
    suspend fun deleteAllTasks()
}
