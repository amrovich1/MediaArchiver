package com.mediaarchiver.domain

import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.repository.DownloadRepository
import kotlinx.coroutines.flow.Flow

class ManageQueueUseCase(
    private val repository: DownloadRepository
) {
    val queueTasks: Flow<List<DownloadTaskEntity>> = repository.queueTasks
    val activeQueueCount: Flow<Int> = repository.activeQueueCount

    fun pauseTask(taskId: Long) = repository.pauseTask(taskId)

    fun resumeTask(taskId: Long) = repository.resumeTask(taskId)

    fun cancelTask(taskId: Long) = repository.cancelTask(taskId)

    fun pauseAll() = repository.pauseAll()

    fun resumeAll() = repository.resumeAll()

    fun cancelAllActive() = repository.cancelAllActive()

    suspend fun moveToTop(taskId: Long) = repository.moveToTop(taskId)

    suspend fun reorderQueuedTasks(orderedIds: List<Long>) {
        repository.reorderQueue(orderedIds)
    }

    suspend fun updateSpeedLimit(taskId: Long, limitKbps: Int) {
        repository.updateTaskSpeedLimit(taskId, limitKbps)
    }

    suspend fun updateSchedule(taskId: Long, scheduledAtMs: Long, requireCharging: Boolean) {
        repository.updateTaskSchedule(taskId, scheduledAtMs, requireCharging)
    }

    suspend fun refreshExpiredLink(taskId: Long): Boolean =
        repository.refreshExpiredTaskLink(taskId)

    suspend fun retryTask(taskId: Long) {
        repository.retryTask(taskId)
    }

    suspend fun retryTaskWithLowerQuality(taskId: Long, fallbackMaxHeight: Int = 480) {
        repository.retryTaskWithLowerQuality(taskId, fallbackMaxHeight)
    }
}
