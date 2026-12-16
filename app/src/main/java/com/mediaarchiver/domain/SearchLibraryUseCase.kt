package com.mediaarchiver.domain

import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.engine.detectPlatform
import com.mediaarchiver.ui.viewmodel.DateFilterPreset
import com.mediaarchiver.ui.viewmodel.DateUnit
import com.mediaarchiver.ui.viewmodel.LibraryFilter
import com.mediaarchiver.ui.viewmodel.LibraryFilterState
import com.mediaarchiver.ui.viewmodel.LibrarySort
import java.util.Calendar

class SearchLibraryUseCase {

    fun filterAndSort(
        tasks: List<DownloadTaskEntity>,
        taskTagsMap: Map<Long, Set<Long>>,
        query: String,
        filters: LibraryFilterState
    ): List<DownloadTaskEntity> {
        val q = query.trim().lowercase()
        val cutoffMs = computeDateCutoffMs(filters)

        val matched = tasks.filter { task ->
            val matchesStatus = when (filters.statusFilter) {
                LibraryFilter.PRIVATE_VAULT -> task.isPrivateVault
                LibraryFilter.ALL -> !task.isPrivateVault
                LibraryFilter.COMPLETED -> !task.isPrivateVault && task.status == TaskStatus.COMPLETED
                LibraryFilter.FAILED -> !task.isPrivateVault && task.status == TaskStatus.FAILED
                LibraryFilter.VIDEO -> !task.isPrivateVault && task.mediaType == MediaType.VIDEO && task.status == TaskStatus.COMPLETED
                LibraryFilter.AUDIO -> !task.isPrivateVault && task.mediaType == MediaType.AUDIO && task.status == TaskStatus.COMPLETED
                LibraryFilter.CLIPPED -> !task.isPrivateVault && task.hasClip
            }
            val taskPlatform = task.platform.ifBlank { detectPlatform(task.url) }
            val matchesPlatform = filters.selectedPlatform == null ||
                taskPlatform.equals(filters.selectedPlatform, ignoreCase = true)

            val matchesPlaylist = !filters.playlistOnly || task.isFromPlaylist
            val matchesFavorite = !filters.favoriteOnly || task.isFavorite
            val matchesCollection = filters.selectedCollectionId == null ||
                task.collectionId == filters.selectedCollectionId
            val matchesTag = filters.selectedTagId == null ||
                (taskTagsMap[task.id]?.contains(filters.selectedTagId) == true)

            val taskTime = if (task.completedAt > 0L) task.completedAt else task.createdAt
            val matchesDate = cutoffMs == null || taskTime >= cutoffMs

            val matchesQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                task.playlistTitle.lowercase().contains(q) ||
                task.channelName.lowercase().contains(q) ||
                task.notes.lowercase().contains(q) ||
                taskPlatform.lowercase().contains(q) ||
                task.url.lowercase().contains(q)

            matchesStatus &&
                matchesPlatform &&
                matchesPlaylist &&
                matchesFavorite &&
                matchesCollection &&
                matchesTag &&
                matchesDate &&
                matchesQuery
        }

        return when (filters.sort) {
            LibrarySort.NEWEST -> matched.sortedByDescending {
                if (it.completedAt > 0L) it.completedAt else it.createdAt
            }
            LibrarySort.OLDEST -> matched.sortedBy {
                if (it.completedAt > 0L) it.completedAt else it.createdAt
            }
            LibrarySort.LARGEST -> matched.sortedByDescending { it.fileSizeBytes }
            LibrarySort.TITLE -> matched.sortedBy { it.title.lowercase() }
        }
    }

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
}
