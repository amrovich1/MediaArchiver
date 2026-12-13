package com.mediaarchiver.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.repository.DownloadRepository
import com.mediaarchiver.engine.detectPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Calendar

enum class LibraryFilter {
    ALL,
    COMPLETED,
    FAILED,
    VIDEO,
    AUDIO,
    CLIPPED
}

enum class DateFilterPreset {
    ALL,
    LAST_24H,
    LAST_7D,
    LAST_30D,
    LAST_YEAR,
    CUSTOM
}

enum class DateUnit {
    DAYS,
    MONTHS,
    YEARS
}

enum class LibrarySort {
    NEWEST,
    OLDEST,
    LARGEST,
    TITLE
}

data class LibraryFilterState(
    val statusFilter: LibraryFilter = LibraryFilter.ALL,
    val selectedPlatform: String? = null,
    val playlistOnly: Boolean = false,
    val datePreset: DateFilterPreset = DateFilterPreset.ALL,
    val customDateAmount: Int = 7,
    val customDateUnit: DateUnit = DateUnit.DAYS,
    val sort: LibrarySort = LibrarySort.NEWEST
) {
    val activeFilterCount: Int
        get() = listOf(
            statusFilter != LibraryFilter.ALL,
            selectedPlatform != null,
            playlistOnly,
            datePreset != DateFilterPreset.ALL,
            sort != LibrarySort.NEWEST
        ).count { it }
}

class LibraryViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = DownloadRepository(application)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _filterState = MutableStateFlow(LibraryFilterState())
    val filterState: StateFlow<LibraryFilterState> = _filterState.asStateFlow()

    val availablePlatforms: StateFlow<List<String>> = repository.libraryTasks
        .map { tasks ->
            tasks.map { it.platform.ifBlank { detectPlatform(it.url) } }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
        }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5000),
            emptyList()
        )

    val filteredTasks: StateFlow<List<DownloadTaskEntity>> = combine(
        repository.libraryTasks,
        _searchQuery,
        _filterState
    ) { tasks, query, filters ->
        val q = query.trim().lowercase()
        val cutoffMs = computeDateCutoffMs(filters)

        val matched = tasks.filter { task ->
            val matchesStatus = when (filters.statusFilter) {
                LibraryFilter.ALL -> true
                LibraryFilter.COMPLETED -> task.status == TaskStatus.COMPLETED
                LibraryFilter.FAILED -> task.status == TaskStatus.FAILED
                LibraryFilter.VIDEO -> task.mediaType == MediaType.VIDEO && task.status == TaskStatus.COMPLETED
                LibraryFilter.AUDIO -> task.mediaType == MediaType.AUDIO && task.status == TaskStatus.COMPLETED
                LibraryFilter.CLIPPED -> task.hasClip
            }
            val taskPlatform = task.platform.ifBlank { detectPlatform(task.url) }
            val matchesPlatform = filters.selectedPlatform == null ||
                taskPlatform.equals(filters.selectedPlatform, ignoreCase = true)

            val matchesPlaylist = !filters.playlistOnly || task.isFromPlaylist

            val taskTime = if (task.completedAt > 0L) task.completedAt else task.createdAt
            val matchesDate = cutoffMs == null || taskTime >= cutoffMs

            val matchesQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                task.playlistTitle.lowercase().contains(q) ||
                task.channelName.lowercase().contains(q) ||
                taskPlatform.lowercase().contains(q) ||
                task.url.lowercase().contains(q)

            matchesStatus && matchesPlatform && matchesPlaylist && matchesDate && matchesQuery
        }

        when (filters.sort) {
            LibrarySort.NEWEST -> matched.sortedByDescending {
                if (it.completedAt > 0L) it.completedAt else it.createdAt
            }
            LibrarySort.OLDEST -> matched.sortedBy {
                if (it.completedAt > 0L) it.completedAt else it.createdAt
            }
            LibrarySort.LARGEST -> matched.sortedByDescending { it.fileSizeBytes }
            LibrarySort.TITLE -> matched.sortedBy { it.title.lowercase() }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private fun computeDateCutoffMs(filters: LibraryFilterState): Long? {
        if (filters.datePreset == DateFilterPreset.ALL) return null
        val cal = Calendar.getInstance()
        when (filters.datePreset) {
            DateFilterPreset.ALL -> return null
            DateFilterPreset.LAST_24H -> cal.add(Calendar.HOUR_OF_DAY, -24)
            DateFilterPreset.LAST_7D -> cal.add(Calendar.DAY_OF_YEAR, -7)
            DateFilterPreset.LAST_30D -> cal.add(Calendar.DAY_OF_YEAR, -30)
            DateFilterPreset.LAST_YEAR -> cal.add(Calendar.YEAR, -1)
            DateFilterPreset.CUSTOM -> {
                val amt = filters.customDateAmount.coerceAtLeast(1)
                when (filters.customDateUnit) {
                    DateUnit.DAYS -> cal.add(Calendar.DAY_OF_YEAR, -amt)
                    DateUnit.MONTHS -> cal.add(Calendar.MONTH, -amt)
                    DateUnit.YEARS -> cal.add(Calendar.YEAR, -amt)
                }
            }
        }
        return cal.timeInMillis
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: LibraryFilter) {
        _filterState.update { it.copy(statusFilter = filter) }
    }

    fun onPlatformFilterChange(platform: String?) {
        _filterState.update { it.copy(selectedPlatform = platform) }
    }

    fun onPlaylistOnlyChange(playlistOnly: Boolean) {
        _filterState.update { it.copy(playlistOnly = playlistOnly) }
    }

    fun onDatePresetChange(preset: DateFilterPreset) {
        _filterState.update { it.copy(datePreset = preset) }
    }

    fun onCustomDateAmountChange(amount: Int) {
        _filterState.update {
            it.copy(
                datePreset = DateFilterPreset.CUSTOM,
                customDateAmount = amount.coerceIn(1, 9999)
            )
        }
    }

    fun onCustomDateUnitChange(unit: DateUnit) {
        _filterState.update {
            it.copy(
                datePreset = DateFilterPreset.CUSTOM,
                customDateUnit = unit
            )
        }
    }

    fun onSortChange(sort: LibrarySort) {
        _filterState.update { it.copy(sort = sort) }
    }

    fun resetFilters() {
        _filterState.value = LibraryFilterState()
    }

    fun retryTask(taskId: Long) {
        viewModelScope.launch {
            repository.retryTask(taskId)
        }
    }

    fun redownloadTask(task: DownloadTaskEntity) {
        viewModelScope.launch {
            if (task.status == TaskStatus.FAILED) {
                repository.retryTask(task.id)
            } else {
                val fresh = task.copy(
                    id = 0L,
                    status = TaskStatus.QUEUED,
                    progress = 0f,
                    downloadedBytes = 0L,
                    totalBytes = 0L,
                    speedText = "",
                    etaText = "",
                    statusMessage = "",
                    errorMessage = "",
                    outputUri = null,
                    displayPath = "",
                    fileSizeBytes = 0L,
                    priorityOrder = -System.currentTimeMillis(),
                    createdAt = System.currentTimeMillis(),
                    completedAt = 0L
                )
                repository.enqueue(fresh, prioritize = true)
            }
        }
    }

    fun deleteItem(task: DownloadTaskEntity, deleteMediaFile: Boolean) {
        viewModelScope.launch {
            repository.deleteHistoryItem(task, deleteMediaFile)
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
        }
    }
}
