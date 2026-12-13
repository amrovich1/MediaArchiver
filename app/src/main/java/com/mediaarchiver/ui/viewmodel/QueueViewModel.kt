package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.QueueRuntimeState
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class QueueViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DownloadRepository(application)

    val queueTasks: StateFlow<List<DownloadTaskEntity>> = repository.queueTasks.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val waitingForWifi: StateFlow<Boolean> = QueueRuntimeState.waitingForWifi

    private val _taskPendingCancel = MutableStateFlow<DownloadTaskEntity?>(null)
    val taskPendingCancel: StateFlow<DownloadTaskEntity?> = _taskPendingCancel.asStateFlow()

    private val _showClearAllConfirm = MutableStateFlow(false)
    val showClearAllConfirm: StateFlow<Boolean> = _showClearAllConfirm.asStateFlow()

    fun pauseTask(taskId: Long) = repository.pauseTask(taskId)

    fun resumeTask(taskId: Long) = repository.resumeTask(taskId)

    fun pauseAll() = repository.pauseAll()

    fun resumeAll() = repository.resumeAll()

    fun moveToTop(taskId: Long) {
        viewModelScope.launch {
            repository.moveToTop(taskId)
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
        repository.cancelTask(target.id)
    }

    fun requestCancelAll() {
        _showClearAllConfirm.value = true
    }

    fun dismissCancelAll() {
        _showClearAllConfirm.value = false
    }

    fun confirmCancelAll() {
        _showClearAllConfirm.value = false
        repository.cancelAllActive()
    }
}
