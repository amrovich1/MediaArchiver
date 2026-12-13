package com.mediaarchiver.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArchiveOrganizationDao {

    // Collections
    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    fun observeCollections(): Flow<List<CollectionEntity>>

    @Query("SELECT * FROM collections ORDER BY createdAt DESC")
    suspend fun getAllCollections(): List<CollectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollection(collection: CollectionEntity): Long

    @Query("DELETE FROM collections WHERE id = :collectionId")
    suspend fun deleteCollection(collectionId: Long)

    @Query("UPDATE download_tasks SET collectionId = NULL WHERE collectionId = :collectionId")
    suspend fun clearCollectionFromTasks(collectionId: Long)

    // Tags & Task-Tag cross refs
    @Query("SELECT * FROM tags ORDER BY name ASC")
    fun observeTags(): Flow<List<TagEntity>>

    @Query("SELECT * FROM tags ORDER BY name ASC")
    suspend fun getAllTags(): List<TagEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTag(tag: TagEntity): Long

    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteTag(tagId: Long)

    @Query("DELETE FROM task_tag_cross_ref WHERE tagId = :tagId")
    suspend fun deleteCrossRefsForTag(tagId: Long)

    @Query("DELETE FROM task_tag_cross_ref WHERE taskId = :taskId")
    suspend fun deleteCrossRefsForTask(taskId: Long)

    @Query("SELECT * FROM task_tag_cross_ref")
    fun observeAllTaskTagCrossRefs(): Flow<List<TaskTagCrossRef>>

    @Query("SELECT * FROM task_tag_cross_ref")
    suspend fun getAllTaskTagCrossRefs(): List<TaskTagCrossRef>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTaskTagCrossRef(ref: TaskTagCrossRef)

    @Query("DELETE FROM task_tag_cross_ref WHERE taskId = :taskId AND tagId = :tagId")
    suspend fun removeTaskTagCrossRef(taskId: Long, tagId: Long)

    // Watch History
    @Query("SELECT * FROM watch_history ORDER BY lastWatchedAt DESC")
    suspend fun getAllWatchHistory(): List<WatchHistoryEntity>

    @Query("SELECT * FROM watch_history WHERE taskId = :taskId LIMIT 1")
    suspend fun getWatchHistory(taskId: Long): WatchHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchHistory(entry: WatchHistoryEntity)

    @Query("DELETE FROM watch_history WHERE taskId = :taskId")
    suspend fun deleteWatchHistory(taskId: Long)

    // Smart Searches
    @Query("SELECT * FROM smart_searches ORDER BY createdAt DESC")
    fun observeSmartSearches(): Flow<List<SmartSearchEntity>>

    @Query("SELECT * FROM smart_searches ORDER BY createdAt DESC")
    suspend fun getAllSmartSearches(): List<SmartSearchEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSmartSearch(search: SmartSearchEntity): Long

    @Query("DELETE FROM smart_searches WHERE id = :id")
    suspend fun deleteSmartSearch(id: Long)

    // Subscriptions (for Phase 5 WorkManager & Backup)
    @Query("SELECT * FROM subscriptions ORDER BY id DESC")
    fun observeSubscriptions(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions ORDER BY id DESC")
    suspend fun getAllSubscriptions(): List<SubscriptionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscription(sub: SubscriptionEntity): Long

    @Query("UPDATE subscriptions SET lastCheckedAt = :checkedAt, lastItemUrl = :lastUrl WHERE id = :id")
    suspend fun markSubscriptionChecked(id: Long, checkedAt: Long, lastUrl: String)

    @Query("UPDATE subscriptions SET enabled = :enabled WHERE id = :id")
    suspend fun setSubscriptionEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE subscriptions SET autoDownload = :autoDownload WHERE id = :id")
    suspend fun setSubscriptionAutoDownload(id: Long, autoDownload: Boolean)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun deleteSubscription(id: Long)
}
