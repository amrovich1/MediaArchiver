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

    @Query("SELECT * FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED') ORDER BY CASE WHEN completedAt > 0 THEN completedAt ELSE createdAt END DESC, id DESC")
    fun observeLibraryTasks(): Flow<List<DownloadTaskEntity>>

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

    @Query("UPDATE download_tasks SET status = 'QUEUED', progress = 0.0, downloadedBytes = 0, speedText = '', etaText = '', errorMessage = '', statusMessage = '' WHERE id = :id")
    suspend fun resetForRetry(id: Long)

    @Query("UPDATE download_tasks SET priorityOrder = :newPriority WHERE id = :id")
    suspend fun updatePriority(id: Long, newPriority: Long)

    @Query("UPDATE download_tasks SET status = 'QUEUED' WHERE status = 'DOWNLOADING'")
    suspend fun recoverInterruptedDownloads()

    @Query("DELETE FROM download_tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM download_tasks WHERE status IN ('QUEUED', 'DOWNLOADING', 'PAUSED')")
    suspend fun deleteAllActiveQueue()

    @Query("DELETE FROM download_tasks WHERE status IN ('COMPLETED', 'FAILED', 'CANCELLED')")
    suspend fun clearFinishedHistory()
}
