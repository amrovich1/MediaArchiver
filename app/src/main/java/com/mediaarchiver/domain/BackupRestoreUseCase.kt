package com.mediaarchiver.domain

import android.content.Context
import android.net.Uri
import com.mediaarchiver.data.db.ArchiveOrganizationDao
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.SmartSearchEntity
import com.mediaarchiver.data.db.SubscriptionEntity
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.TaskTagCrossRef
import com.mediaarchiver.data.db.WatchHistoryEntity
import com.mediaarchiver.data.prefs.PreferencesBackupSnapshot
import com.mediaarchiver.data.prefs.SettingsDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class VeloBackupArchive(
    val version: Int = 1,
    val exportedAt: Long = System.currentTimeMillis(),
    val tasks: List<DownloadTaskEntity> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val taskTagRefs: List<TaskTagCrossRef> = emptyList(),
    val smartSearches: List<SmartSearchEntity> = emptyList(),
    val watchHistory: List<WatchHistoryEntity> = emptyList(),
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val preferences: PreferencesBackupSnapshot? = null
)

data class BackupOutcome(
    val tasksCount: Int,
    val collectionsCount: Int,
    val tagsCount: Int
)

class BackupRestoreUseCase(
    private val context: Context,
    private val taskDao: DownloadTaskDao,
    private val orgDao: ArchiveOrganizationDao,
    private val settingsStore: SettingsDataStore
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun exportToUri(uri: Uri): Result<BackupOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val tasks = taskDao.getAllTasks()
            val collections = orgDao.getAllCollections()
            val tags = orgDao.getAllTags()
            val refs = orgDao.getAllTaskTagCrossRefs()
            val searches = orgDao.getAllSmartSearches()
            val history = orgDao.getAllWatchHistory()
            val subs = orgDao.getAllSubscriptions()
            val prefs = settingsStore.exportSnapshot()

            val archive = VeloBackupArchive(
                version = 1,
                exportedAt = System.currentTimeMillis(),
                tasks = tasks,
                collections = collections,
                tags = tags,
                taskTagRefs = refs,
                smartSearches = searches,
                watchHistory = history,
                subscriptions = subs,
                preferences = prefs
            )
            val payload = json.encodeToString(archive)
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open destination file")

            BackupOutcome(
                tasksCount = tasks.size,
                collectionsCount = collections.size,
                tagsCount = tags.size
            )
        }
    }

    suspend fun importFromUri(uri: Uri): Result<BackupOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("Unable to read backup file")

            val archive = json.decodeFromString<VeloBackupArchive>(raw)

            // Restore Collections (map old ID -> new ID by name)
            val existingCollections = orgDao.getAllCollections().associateBy { it.name.lowercase() }
            val collectionIdMap = mutableMapOf<Long, Long>()
            var restoredCollections = 0
            archive.collections.forEach { col ->
                val existing = existingCollections[col.name.lowercase()]
                if (existing != null) {
                    collectionIdMap[col.id] = existing.id
                } else {
                    val newId = orgDao.insertCollection(col.copy(id = 0L))
                    collectionIdMap[col.id] = newId
                    restoredCollections++
                }
            }

            // Restore Tags (map old ID -> new ID by name)
            val existingTags = orgDao.getAllTags().associateBy { it.name.lowercase() }
            val tagIdMap = mutableMapOf<Long, Long>()
            var restoredTags = 0
            archive.tags.forEach { tag ->
                val existing = existingTags[tag.name.lowercase()]
                if (existing != null) {
                    tagIdMap[tag.id] = existing.id
                } else {
                    val newId = orgDao.insertTag(tag.copy(id = 0L))
                    tagIdMap[tag.id] = newId
                    restoredTags++
                }
            }

            // Restore Tasks avoiding duplicates by URL + createdAt
            val existingKeys = taskDao.getAllTasks()
                .map { "${it.url}|${it.createdAt}" }
                .toMutableSet()
            val taskIdMap = mutableMapOf<Long, Long>()
            var restoredTasks = 0

            archive.tasks.forEach { task ->
                val key = "${task.url}|${task.createdAt}"
                if (existingKeys.add(key)) {
                    val mappedStatus = if (task.status == TaskStatus.DOWNLOADING) TaskStatus.PAUSED else task.status
                    val newId = taskDao.insert(
                        task.copy(
                            id = 0L,
                            status = mappedStatus,
                            collectionId = task.collectionId?.let { collectionIdMap[it] }
                        )
                    )
                    taskIdMap[task.id] = newId
                    restoredTasks++
                }
            }

            // Restore Task-Tag references for newly inserted tasks
            archive.taskTagRefs.forEach { ref ->
                val newTaskId = taskIdMap[ref.taskId]
                val newTagId = tagIdMap[ref.tagId]
                if (newTaskId != null && newTagId != null) {
                    orgDao.insertTaskTagCrossRef(TaskTagCrossRef(newTaskId, newTagId))
                }
            }

            // Restore Smart Searches
            val existingSearches = orgDao.getAllSmartSearches().map { it.name.lowercase() }.toSet()
            archive.smartSearches.forEach { s ->
                if (s.name.lowercase() !in existingSearches) {
                    orgDao.insertSmartSearch(
                        s.copy(
                            id = 0L,
                            collectionId = s.collectionId?.let { collectionIdMap[it] }
                        )
                    )
                }
            }

            // Restore Watch History for mapped tasks
            archive.watchHistory.forEach { wh ->
                val mappedTaskId = taskIdMap[wh.taskId]
                if (mappedTaskId != null) {
                    orgDao.upsertWatchHistory(wh.copy(taskId = mappedTaskId))
                }
            }

            // Restore Preferences if present
            archive.preferences?.let { settingsStore.importSnapshot(it) }

            BackupOutcome(
                tasksCount = restoredTasks,
                collectionsCount = restoredCollections,
                tagsCount = restoredTags
            )
        }
    }
}
