package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.repository.DownloadRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class LibraryFilter {
    ALL,
    VIDEO,
    AUDIO,
    CLIPPED,
    FAILED
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DownloadRepository(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filter = MutableStateFlow(LibraryFilter.ALL)
    val filter: StateFlow<LibraryFilter> = _filter.asStateFlow()

    val filteredTasks: StateFlow<List<DownloadTaskEntity>> = combine(
        repository.libraryTasks,
        _searchQuery,
        _filter
    ) { tasks, query, filter ->
        val q = query.trim().lowercase()
        tasks.filter { task ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.VIDEO -> task.mediaType == MediaType.VIDEO && task.status == TaskStatus.COMPLETED
                LibraryFilter.AUDIO -> task.mediaType == MediaType.AUDIO && task.status == TaskStatus.COMPLETED
                LibraryFilter.CLIPPED -> task.hasClip
                LibraryFilter.FAILED -> task.status == TaskStatus.FAILED
            }
            val matchesQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                task.channelName.lowercase().contains(q) ||
                task.url.lowercase().contains(q)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: LibraryFilter) {
        _filter.value = filter
    }

    fun retryTask(taskId: Long) {
        viewModelScope.launch {
            repository.retryTask(taskId)
        }
    }

    fun deleteItem(task: DownloadTaskEntity, deleteMediaFile: Boolean) {
        viewModelScope.launch {
            repository.deleteHistoryItem(task, deleteMediaFile)
        }
    }
}
