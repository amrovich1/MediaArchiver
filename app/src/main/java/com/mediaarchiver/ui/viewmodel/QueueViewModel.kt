package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.QueueRuntimeState
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.di.VeloAppContainer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class QueueViewModel(application: Application) : AndroidViewModel(application) {

    private val queueUseCase = VeloAppContainer.from(application).manageQueueUseCase

    val queueTasks: StateFlow<List<DownloadTaskEntity>> = queueUseCase.queueTasks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val waitingForWifi: StateFlow<Boolean> = QueueRuntimeState.waitingForWifi
    val waitingForCharging: StateFlow<Boolean> = QueueRuntimeState.waitingForCharging
    val waitingForInternet: StateFlow<Boolean> = QueueRuntimeState.waitingForInternet
    val taskTelemetry: StateFlow<Map<Long, com.mediaarchiver.TaskTelemetry>> = QueueRuntimeState.taskTelemetry

    private val _taskPendingCancel = MutableStateFlow<DownloadTaskEntity?>(null)
    val taskPendingCancel: StateFlow<DownloadTaskEntity?> = _taskPendingCancel.asStateFlow()

    private val _showClearAllConfirm = MutableStateFlow(false)
    val showClearAllConfirm: StateFlow<Boolean> = _showClearAllConfirm.asStateFlow()

    fun pauseTask(taskId: Long) = queueUseCase.pauseTask(taskId)

    fun resumeTask(taskId: Long) = queueUseCase.resumeTask(taskId)

    fun togglePauseResume(task: DownloadTaskEntity) {
        if (task.status == TaskStatus.DOWNLOADING) {
            queueUseCase.pauseTask(task.id)
        } else {
            queueUseCase.resumeTask(task.id)
        }
    }

    fun pauseAll() = queueUseCase.pauseAll()

    fun resumeAll() = queueUseCase.resumeAll()

    fun moveToTop(taskId: Long) {
        viewModelScope.launch {
            queueUseCase.moveToTop(taskId)
        }
    }

    fun moveQueuedItem(fromTaskId: Long, toIndexOffset: Int) {
        val queued = queueTasks.value.filter { it.status == TaskStatus.QUEUED }.toMutableList()
        val idx = queued.indexOfFirst { it.id == fromTaskId }
        if (idx < 0) return
        val targetIdx = (idx + toIndexOffset).coerceIn(0, queued.lastIndex)
        if (targetIdx == idx) return
        val item = queued.removeAt(idx)
        queued.add(targetIdx, item)
        viewModelScope.launch {
            queueUseCase.reorderQueuedTasks(queued.map { it.id })
        }
    }

    fun persistQueuedOrder(orderedIds: List<Long>) {
        if (orderedIds.isEmpty()) return
        viewModelScope.launch {
            queueUseCase.reorderQueuedTasks(orderedIds)
        }
    }

    fun requestCancel(task: DownloadTaskEntity) {
        _taskPendingCancel.value = task
    }

    fun dismissCancel() {
        _taskPendingCancel.value = null
    }

    fun confirmCancel() {
        val target = _taskPendingCancel.value ?: return
        _taskPendingCancel.value = null
        queueUseCase.cancelTask(target.id)
    }

    fun requestCancelAll() {
        _showClearAllConfirm.value = true
    }

    fun dismissCancelAll() {
        _showClearAllConfirm.value = false
    }

    fun confirmCancelAll() {
        _showClearAllConfirm.value = false
        queueUseCase.cancelAllActive()
    }

    fun updateTaskSpeedLimit(taskId: Long, limitKbps: Int) {
        viewModelScope.launch {
            queueUseCase.updateSpeedLimit(taskId, limitKbps)
        }
    }

    fun updateTaskSchedule(taskId: Long, delayMinutes: Int, requireCharging: Boolean) {
        val scheduledAtMs = if (delayMinutes > 0) {
            System.currentTimeMillis() + delayMinutes * 60_000L
        } else 0L
        viewModelScope.launch {
            queueUseCase.updateSchedule(taskId, scheduledAtMs, requireCharging)
        }
    }

    fun refreshExpiredLink(taskId: Long) {
        com.mediaarchiver.DownloadService.refreshTaskLink(getApplication(), taskId)
    }

    fun retryTask(taskId: Long) {
        viewModelScope.launch {
            queueUseCase.retryTask(taskId)
        }
    }

    fun retryTaskWithLowerQuality(taskId: Long) {
        viewModelScope.launch {
            queueUseCase.retryTaskWithLowerQuality(taskId, 480)
        }
    }
}
