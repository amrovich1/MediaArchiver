package com.mediaarchiver.data.repository

import com.mediaarchiver.data.db.ArchiveOrganizationDao
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.SmartSearchEntity
import com.mediaarchiver.data.db.SubscriptionEntity
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.data.db.TaskTagCrossRef
import com.mediaarchiver.data.db.WatchHistoryEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ArchiveRepository(
    private val taskDao: DownloadTaskDao,
    private val orgDao: ArchiveOrganizationDao
) {
    val libraryTasks: Flow<List<DownloadTaskEntity>> = taskDao.observeLibraryTasks()
    val collections: Flow<List<CollectionEntity>> = orgDao.observeCollections()
    val tags: Flow<List<TagEntity>> = orgDao.observeTags()
    val smartSearches: Flow<List<SmartSearchEntity>> = orgDao.observeSmartSearches()
    val subscriptions: Flow<List<SubscriptionEntity>> = orgDao.observeSubscriptions()

    val taskTagsMap: Flow<Map<Long, Set<Long>>> = orgDao.observeAllTaskTagCrossRefs().map { refs ->
        refs.groupBy({ it.taskId }, { it.tagId }).mapValues { it.value.toSet() }
    }

    fun searchLibraryFts(rawQuery: String): Flow<List<DownloadTaskEntity>> {
        val ftsQuery = buildSafeFtsQuery(rawQuery)
        return if (ftsQuery.isBlank()) {
            taskDao.observeLibraryTasks()
        } else {
            taskDao.searchLibraryFts(ftsQuery)
        }
    }

    suspend fun setFavorite(taskId: Long, isFavorite: Boolean) {
        taskDao.setFavorite(taskId, isFavorite)
    }

    suspend fun setPrivateVault(taskId: Long, isPrivate: Boolean) {
        taskDao.setPrivateVault(taskId, isPrivate)
    }

    suspend fun updateNotes(taskId: Long, notes: String) {
        taskDao.updateNotes(taskId, notes.trim())
    }

    suspend fun assignCollection(taskId: Long, collectionId: Long?) {
        taskDao.setCollection(taskId, collectionId)
    }

    suspend fun createCollection(name: String, colorHex: Long): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return 0L
        return orgDao.insertCollection(CollectionEntity(name = clean, colorHex = colorHex))
    }

    suspend fun deleteCollection(collectionId: Long) {
        orgDao.clearCollectionFromTasks(collectionId)
        orgDao.deleteCollection(collectionId)
    }

    suspend fun createTag(name: String, colorHex: Long): Long {
        val clean = name.trim()
        if (clean.isEmpty()) return 0L
        return orgDao.insertTag(TagEntity(name = clean, colorHex = colorHex))
    }

    suspend fun deleteTag(tagId: Long) {
        orgDao.deleteCrossRefsForTag(tagId)
        orgDao.deleteTag(tagId)
    }

    suspend fun toggleTaskTag(taskId: Long, tagId: Long, currentlyAttached: Boolean) {
        if (currentlyAttached) {
            orgDao.removeTaskTagCrossRef(taskId, tagId)
        } else {
            orgDao.insertTaskTagCrossRef(TaskTagCrossRef(taskId = taskId, tagId = tagId))
        }
    }

    suspend fun saveSmartSearch(search: SmartSearchEntity): Long {
        return orgDao.insertSmartSearch(search)
    }

    suspend fun deleteSmartSearch(id: Long) {
        orgDao.deleteSmartSearch(id)
    }

    suspend fun createSubscription(
        title: String,
        feedUrl: String,
        platform: String,
        autoDownload: Boolean,
        maxHeight: Int,
        keywordFilter: String = "",
        audioOnly: Boolean = false,
        lastItemUrl: String = ""
    ): Long {
        val cleanUrl = feedUrl.trim()
        if (cleanUrl.isBlank()) return 0L
        val cleanTitle = title.trim().ifBlank { cleanUrl }
        return orgDao.insertSubscription(
            SubscriptionEntity(
                title = cleanTitle,
                feedUrl = cleanUrl,
                platform = platform.trim(),
                autoDownload = autoDownload,
                maxHeight = maxHeight,
                lastCheckedAt = if (lastItemUrl.isNotBlank()) System.currentTimeMillis() else 0L,
                lastItemUrl = lastItemUrl,
                enabled = true,
                keywordFilter = keywordFilter.trim(),
                audioOnly = audioOnly
            )
        )
    }

    suspend fun toggleSubscriptionEnabled(id: Long, enabled: Boolean) {
        orgDao.setSubscriptionEnabled(id, enabled)
    }

    suspend fun toggleSubscriptionAutoDownload(id: Long, autoDownload: Boolean) {
        orgDao.setSubscriptionAutoDownload(id, autoDownload)
    }

    suspend fun deleteSubscription(id: Long) {
        orgDao.deleteSubscription(id)
    }

    suspend fun recordWatchPosition(taskId: Long, positionMs: Long, durationMs: Long) {
        val clamped = positionMs.coerceAtLeast(0L)
        taskDao.updateWatchPosition(taskId, clamped)
        orgDao.upsertWatchHistory(
            WatchHistoryEntity(
                taskId = taskId,
                positionMs = clamped,
                durationMs = durationMs.coerceAtLeast(0L),
                lastWatchedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun getSavedWatchPosition(taskId: Long): Long {
        val fromHistory = orgDao.getWatchHistory(taskId)?.positionMs ?: 0L
        if (fromHistory > 0L) return fromHistory
        return taskDao.getById(taskId)?.watchPositionMs ?: 0L
    }

    companion object {
        fun buildSafeFtsQuery(raw: String): String {
            val tokens = raw.trim()
                .split(Regex("\\s+"))
                .map { token ->
                    token.replace(Regex("[\"*():^\\-\\\\]"), "").trim()
                }
                .filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return ""
            return tokens.joinToString(" ") { "\"$it\"*" }
        }
    }
}
