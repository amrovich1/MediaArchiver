package com.mediaarchiver.data.repository

import android.content.Context
import android.net.Uri
import com.mediaarchiver.DownloadService
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.system.VeloGlanceWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadTaskDao = VeloDatabase.getInstance(context).downloadTaskDao()
) {
    val queueTasks: Flow<List<DownloadTaskEntity>> = dao.observeQueueTasks()
    val libraryTasks: Flow<List<DownloadTaskEntity>> = dao.observeLibraryTasks()
    val activeQueueCount: Flow<Int> = dao.observeActiveQueueCount()
    val runningCount: Flow<Int> = dao.observeRunningCount()

    suspend fun enqueue(task: DownloadTaskEntity, prioritize: Boolean = false): Long {
        val item = if (prioritize) {
            task.copy(priorityOrder = -System.currentTimeMillis())
        } else {
            task
        }
        val id = dao.insert(item)
        DownloadService.wakeQueue(context)
        VeloGlanceWidget.requestUpdate(context)
        return id
    }

    suspend fun enqueueBatch(tasks: List<DownloadTaskEntity>) {
        if (tasks.isEmpty()) return
        dao.insertAll(tasks)
        DownloadService.wakeQueue(context)
        VeloGlanceWidget.requestUpdate(context)
    }

    fun pauseTask(taskId: Long) {
        DownloadService.pauseTask(context, taskId)
    }

    fun resumeTask(taskId: Long) {
        DownloadService.resumeTask(context, taskId)
    }

    fun cancelTask(taskId: Long) {
        DownloadService.cancelTask(context, taskId)
    }

    fun pauseAll() {
        DownloadService.pauseAll(context)
    }

    fun resumeAll() {
        DownloadService.resumeAll(context)
    }

    fun cancelAllActive() {
        DownloadService.cancelAll(context)
    }

    suspend fun moveToTop(taskId: Long) {
        val currentMin = -System.currentTimeMillis()
        dao.updatePriority(taskId, currentMin)
    }

    suspend fun reorderQueue(orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        dao.reorderPriorities(orderedIds)
    }

    suspend fun retryTask(taskId: Long) {
        dao.resetRetryCount(taskId)
        dao.resetForRetry(taskId)
        DownloadService.wakeQueue(context)
    }

    suspend fun retryTaskWithLowerQuality(taskId: Long, fallbackMaxHeight: Int = 480) {
        val current = dao.getById(taskId) ?: return
        dao.insert(
            current.copy(
                maxHeight = minOf(current.maxHeight, fallbackMaxHeight),
                status = TaskStatus.QUEUED,
                progress = 0f,
                downloadedBytes = 0L,
                speedText = "",
                etaText = "",
                errorMessage = "",
                statusMessage = ""
            )
        )
        DownloadService.wakeQueue(context)
    }

    suspend fun updateTaskSpeedLimit(taskId: Long, limitKbps: Int) {
        dao.updateSpeedLimit(taskId, limitKbps.coerceAtLeast(0))
    }

    suspend fun updateTaskSchedule(taskId: Long, scheduledAtMs: Long, requireCharging: Boolean) {
        dao.updateSchedule(taskId, scheduledAtMs.coerceAtLeast(0L), requireCharging)
        DownloadService.wakeQueue(context)
    }

    suspend fun deleteHistoryItem(task: DownloadTaskEntity, deleteMediaFile: Boolean) {
        withContext(Dispatchers.IO) {
            if (deleteMediaFile && !task.outputUri.isNullOrBlank()) {
                runCatching {
                    context.contentResolver.delete(Uri.parse(task.outputUri), null, null)
                }
            }
            com.mediaarchiver.engine.Downloader.taskDir(context, task.id).deleteRecursively()
        }
        dao.deleteById(task.id)
    }

    suspend fun clearFinishedFromQueue() {
        val running = dao.getRunningTasks()
        if (running.isEmpty()) {
            // Cancelled tasks are already excluded from observeQueueTasks
        }
    }

    suspend fun clearAllHistory() {
        dao.clearFinishedHistory()
    }

    suspend fun getById(id: Long): DownloadTaskEntity? = dao.getById(id)

    suspend fun markStatus(id: Long, status: TaskStatus, message: String) {
        dao.updateStatus(id, status, message)
    }

    suspend fun findDuplicate(url: String, title: String): DownloadTaskEntity? =
        dao.findDuplicateActiveOrCompleted(url, title)

    suspend fun refreshExpiredTaskLink(taskId: Long): Boolean {
        val current = dao.getById(taskId) ?: return false
        val pageUrl = current.pageSourceUrl.ifBlank { current.refererUrl }.ifBlank { current.url }
        val refreshed = com.mediaarchiver.engine.DirectDownloader.refreshExpiredLink(
            ctx = context,
            pageUrl = pageUrl,
            originalTitle = current.title
        ) ?: return false
        dao.updateRefreshedUrl(taskId, refreshed.first, refreshed.second)
        DownloadService.wakeQueue(context)
        return true
    }
}
