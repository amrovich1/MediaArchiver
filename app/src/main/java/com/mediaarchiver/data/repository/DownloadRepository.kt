package com.mediaarchiver.data.repository

import android.content.Context
import android.net.Uri
import com.mediaarchiver.DownloadService
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.system.VeloGlanceWidget
import com.mediaarchiver.transfer.TransferCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class DownloadRepository(
    private val context: Context,
    private val dao: DownloadTaskDao = VeloDatabase.getInstance(context).downloadTaskDao()
) {
    val appContext: Context
        get() = context.applicationContext

    val queueTasks: Flow<List<DownloadTaskEntity>> = dao.observeQueueTasks()
    val libraryTasks: Flow<List<DownloadTaskEntity>> = dao.observeLibraryTasks()
    val trashTasks: Flow<List<DownloadTaskEntity>> = dao.observeTrashTasks()
    val activeQueueCount: Flow<Int> = dao.observeActiveQueueCount()
    val runningCount: Flow<Int> = dao.observeRunningCount()

    suspend fun enqueue(task: DownloadTaskEntity, prioritize: Boolean = false): Long {
        val item = if (prioritize) {
            task.copy(priorityOrder = -System.currentTimeMillis())
        } else {
            task
        }
        val id = dao.insert(item)
        TransferCoordinator.scheduleOrWakeQueue(context)
        VeloGlanceWidget.requestUpdate(context)
        return id
    }

    suspend fun enqueueBatch(tasks: List<DownloadTaskEntity>) {
        if (tasks.isEmpty()) return
        dao.insertAll(tasks)
        TransferCoordinator.scheduleOrWakeQueue(context)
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
        TransferCoordinator.scheduleOrWakeQueue(context)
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
                errorCode = "",
                statusMessage = ""
            )
        )
        TransferCoordinator.scheduleOrWakeQueue(context)
    }

    suspend fun updateTaskSpeedLimit(taskId: Long, limitKbps: Int) {
        dao.updateSpeedLimit(taskId, limitKbps.coerceAtLeast(0))
    }

    suspend fun updateTaskSchedule(taskId: Long, scheduledAtMs: Long, requireCharging: Boolean) {
        dao.updateSchedule(taskId, scheduledAtMs.coerceAtLeast(0L), requireCharging)
        TransferCoordinator.scheduleOrWakeQueue(context)
    }

    suspend fun moveToTrash(taskId: Long) {
        dao.moveToTrash(taskId, System.currentTimeMillis())
    }

    suspend fun moveToTrashByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.moveToTrashByIds(ids, System.currentTimeMillis())
    }

    suspend fun restoreFromTrash(taskId: Long) {
        dao.restoreFromTrash(taskId)
    }

    suspend fun restoreFromTrashByIds(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.restoreFromTrashByIds(ids)
    }

    suspend fun emptyTrashPermanently(deleteMediaFiles: Boolean = true): Int {
        val trashed = dao.getAllTrashTasks()
        if (trashed.isEmpty()) return 0
        withContext(Dispatchers.IO) {
            trashed.forEach { task ->
                if (deleteMediaFiles && !task.outputUri.isNullOrBlank()) {
                    runCatching {
                        context.contentResolver.delete(Uri.parse(task.outputUri), null, null)
                    }
                }
                com.mediaarchiver.engine.Downloader.taskDir(context, task.id).deleteRecursively()
            }
        }
        dao.emptyTrash()
        return trashed.size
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

    suspend fun renameTaskFile(
        task: DownloadTaskEntity,
        newBaseName: String
    ): Result<com.mediaarchiver.domain.SingleRenameOutcome> {
        return com.mediaarchiver.domain.SmartRenameEngine.renameTaskFile(
            context = context,
            taskDao = dao,
            task = task,
            requestedBaseName = newBaseName
        )
    }

    suspend fun findDuplicateGroups(): List<List<DownloadTaskEntity>> {
        val completed = dao.getCompletedTasksOnce()
        val byHash = completed
            .filter { it.fileHashSha256.isNotBlank() }
            .groupBy { it.fileHashSha256 }
            .values
            .filter { it.size >= 2 }
        val hashClaimedIds = byHash.flatten().map { it.id }.toSet()
        val bySizeAndTitle = completed
            .filter { it.id !in hashClaimedIds && it.fileSizeBytes > 0L }
            .groupBy { "${it.fileSizeBytes}|${it.title.trim().lowercase()}" }
            .values
            .filter { it.size >= 2 }
        return (byHash + bySizeAndTitle).sortedByDescending { group ->
            group.firstOrNull()?.fileSizeBytes ?: 0L
        }
    }

    suspend fun clearFinishedFromQueue() {
        val running = dao.getRunningTasks()
        if (running.isEmpty()) {
            // Cancelled tasks are already excluded from observeQueueTasks
        }
    }

    suspend fun clearAllHistory() {
        val finished = dao.getAllLibraryTasksOnce()
        if (finished.isNotEmpty()) {
            dao.moveToTrashByIds(finished.map { it.id }, System.currentTimeMillis())
        }
    }

    suspend fun getById(id: Long): DownloadTaskEntity? = dao.getById(id)

    suspend fun markStatus(id: Long, status: TaskStatus, message: String) {
        dao.updateStatus(id, status, message)
    }

    suspend fun findDuplicate(url: String, title: String): DownloadTaskEntity? =
        dao.findDuplicateActiveOrCompleted(url, title)

    suspend fun refreshExpiredTaskLink(taskId: Long): Boolean = withContext(Dispatchers.IO) {
        val current = dao.getById(taskId) ?: return@withContext false
        val candidates = listOf(current.pageSourceUrl, current.refererUrl, current.url)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        if (candidates.isEmpty()) return@withContext false

        candidates.forEach { com.mediaarchiver.engine.LinkRouter.invalidateCacheForUrl(it) }
        var matchedSource = candidates.first()
        var refreshed: com.mediaarchiver.engine.DirectDownloader.RefreshedLinkResult? = null
        for (candidate in candidates) {
            val res = runCatching {
                com.mediaarchiver.engine.DirectDownloader.refreshExpiredLinkDetailed(
                    ctx = context,
                    pageUrl = candidate,
                    originalTitle = current.title,
                    preferredHeight = current.maxHeight
                )
            }.getOrNull()
            if (res != null) {
                matchedSource = candidate
                refreshed = res
                break
            }
        }
        val valid = refreshed ?: return@withContext false
        runCatching { com.mediaarchiver.engine.Downloader.taskDir(context, taskId).deleteRecursively() }
        dao.resetRetryCount(taskId)
        dao.updateRefreshedTask(
            id = taskId,
            newUrl = valid.url,
            engineKind = valid.engineKind,
            refererUrl = valid.refererUrl.ifBlank { matchedSource },
            customHeadersJson = valid.headersJson.ifBlank { current.customHeadersJson },
            mimeType = valid.mimeType.ifBlank { current.mimeType },
            targetFormat = valid.targetFormat.ifBlank { current.targetFormat },
            pageSourceUrl = matchedSource,
            trace = valid.traceReport
        )
        TransferCoordinator.scheduleOrWakeQueue(context)
        true
    }

    suspend fun reextractAndRetryTask(task: DownloadTaskEntity) = withContext(Dispatchers.IO) {
        val candidates = listOf(task.pageSourceUrl, task.refererUrl, task.url)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
        val sourceUrl = candidates.firstOrNull() ?: return@withContext
        candidates.forEach { com.mediaarchiver.engine.LinkRouter.invalidateCacheForUrl(it) }

        var matchedSource = sourceUrl
        var refreshed: com.mediaarchiver.engine.DirectDownloader.RefreshedLinkResult? = null
        for (candidate in candidates) {
            val res = runCatching {
                com.mediaarchiver.engine.DirectDownloader.refreshExpiredLinkDetailed(
                    ctx = context,
                    pageUrl = candidate,
                    originalTitle = task.title,
                    preferredHeight = task.maxHeight
                )
            }.getOrNull()
            if (res != null) {
                matchedSource = candidate
                refreshed = res
                break
            }
        }

        if (task.status == TaskStatus.FAILED) {
            runCatching { com.mediaarchiver.engine.Downloader.taskDir(context, task.id).deleteRecursively() }
            dao.resetRetryCount(task.id)
            if (refreshed != null) {
                dao.updateRefreshedTask(
                    id = task.id,
                    newUrl = refreshed.url,
                    engineKind = refreshed.engineKind,
                    refererUrl = refreshed.refererUrl.ifBlank { matchedSource },
                    customHeadersJson = refreshed.headersJson.ifBlank { task.customHeadersJson },
                    mimeType = refreshed.mimeType.ifBlank { task.mimeType },
                    targetFormat = refreshed.targetFormat.ifBlank { task.targetFormat },
                    pageSourceUrl = matchedSource,
                    trace = refreshed.traceReport
                )
            } else {
                dao.resetForFullReextract(task.id, matchedSource, task.engineKind)
            }
            TransferCoordinator.scheduleOrWakeQueue(context)
        } else {
            val now = System.currentTimeMillis()
            val fresh = task.copy(
                id = 0L,
                url = refreshed?.url ?: matchedSource,
                pageSourceUrl = matchedSource,
                engineKind = refreshed?.engineKind ?: task.engineKind,
                refererUrl = refreshed?.refererUrl?.ifBlank { matchedSource } ?: task.refererUrl,
                customHeadersJson = refreshed?.headersJson?.ifBlank { task.customHeadersJson } ?: task.customHeadersJson,
                mimeType = refreshed?.mimeType?.ifBlank { task.mimeType } ?: task.mimeType,
                targetFormat = refreshed?.targetFormat?.ifBlank { task.targetFormat } ?: task.targetFormat,
                resolutionTrace = refreshed?.traceReport.orEmpty(),
                infoJsonPath = "",
                status = TaskStatus.QUEUED,
                progress = 0f,
                downloadedBytes = 0L,
                totalBytes = 0L,
                speedText = "",
                etaText = "",
                statusMessage = "",
                errorMessage = "",
                errorCode = "",
                retryCount = 0,
                outputUri = null,
                displayPath = "",
                fileSizeBytes = 0L,
                priorityOrder = -now,
                createdAt = now,
                completedAt = 0L
            )
            enqueue(fresh, prioritize = true)
        }
    }
}
