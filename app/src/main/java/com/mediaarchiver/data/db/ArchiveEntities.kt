package com.mediaarchiver.data.db

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Fts4(contentEntity = DownloadTaskEntity::class)
@Entity(tableName = "download_tasks_fts")
data class DownloadTaskFtsEntity(
    val title: String,
    val channelName: String,
    val playlistTitle: String,
    val platform: String,
    val notes: String
)

@Serializable
@Entity(tableName = "collections")
data class CollectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorHex: Long = 0xFF2DD4BF,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val colorHex: Long = 0xFF2DD4BF
)

@Serializable
@Entity(
    tableName = "task_tag_cross_ref",
    primaryKeys = ["taskId", "tagId"],
    indices = [Index("tagId")]
)
data class TaskTagCrossRef(
    val taskId: Long,
    val tagId: Long
)

@Serializable
@Entity(tableName = "watch_history")
data class WatchHistoryEntity(
    @PrimaryKey val taskId: Long,
    val positionMs: Long,
    val durationMs: Long,
    val lastWatchedAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "smart_searches")
data class SmartSearchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    val query: String = "",
    val statusFilter: String = "ALL",
    val platformFilter: String? = null,
    val playlistOnly: Boolean = false,
    val favoriteOnly: Boolean = false,
    val collectionId: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Serializable
@Entity(tableName = "subscriptions")
data class SubscriptionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val feedUrl: String,
    val platform: String = "",
    val autoDownload: Boolean = false,
    val maxHeight: Int = 720,
    val lastCheckedAt: Long = 0L,
    val lastItemUrl: String = "",
    val enabled: Boolean = true,
    val keywordFilter: String = "",
    val audioOnly: Boolean = false
)

@Serializable
@Entity(tableName = "host_reliability")
data class HostReliabilityEntity(
    @PrimaryKey val host: String,
    val winningStrategy: String = "",
    val successCount: Int = 0,
    val failureCount: Int = 0,
    val consecutiveFailures: Int = 0,
    val lastAvgInspectMs: Long = 0L,
    val lastSuccessAtMs: Long = 0L,
    val lastFailureAtMs: Long = 0L,
    val lastAutoUpdateAttemptMs: Long = 0L
)

@Serializable
@Entity(tableName = "site_rules")
data class SiteRuleEntity(
    @PrimaryKey val hostPattern: String,
    val preferredMaxHeight: Int = 0,
    val preferredAudioOnly: Boolean = false,
    val preferredContainer: String = "",
    val customSubfolder: String = "",
    val preferredStrategy: String = "",
    val speedLimitKbps: Int = 0,
    val useAccountCookies: Boolean = true,
    val updatedAtMs: Long = System.currentTimeMillis()
)
