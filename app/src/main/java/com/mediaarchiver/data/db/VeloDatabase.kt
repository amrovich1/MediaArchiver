package com.mediaarchiver.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

class VeloTypeConverters {
    @TypeConverter
    fun fromTaskStatus(value: TaskStatus): String = value.name

    @TypeConverter
    fun toTaskStatus(value: String): TaskStatus =
        runCatching { TaskStatus.valueOf(value) }.getOrDefault(TaskStatus.QUEUED)

    @TypeConverter
    fun fromMediaType(value: MediaType): String = value.name

    @TypeConverter
    fun toMediaType(value: String): MediaType =
        runCatching { MediaType.valueOf(value) }.getOrDefault(MediaType.VIDEO)

    @TypeConverter
    fun fromEngineKind(value: EngineKind): String = value.name

    @TypeConverter
    fun toEngineKind(value: String): EngineKind =
        runCatching { EngineKind.valueOf(value) }.getOrDefault(EngineKind.YTDLP)
}

@Database(
    entities = [
        DownloadTaskEntity::class,
        DownloadTaskFtsEntity::class,
        CollectionEntity::class,
        TagEntity::class,
        TaskTagCrossRef::class,
        WatchHistoryEntity::class,
        SmartSearchEntity::class,
        SubscriptionEntity::class,
        DownloadSegmentEntity::class,
        HostReliabilityEntity::class,
        SiteRuleEntity::class
    ],
    version = 8,
    exportSchema = false
)
@TypeConverters(VeloTypeConverters::class)
abstract class VeloDatabase : RoomDatabase() {
    abstract fun downloadTaskDao(): DownloadTaskDao
    abstract fun archiveOrganizationDao(): ArchiveOrganizationDao
    abstract fun downloadSegmentDao(): DownloadSegmentDao

    companion object {
        @Volatile
        private var INSTANCE: VeloDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN playlistTitle TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN platform TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Extend download_tasks with favorite, notes, collectionId, watchPositionMs
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN isFavorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN collectionId INTEGER")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN watchPositionMs INTEGER NOT NULL DEFAULT 0")

                // 2. Create FTS4 virtual table & sync triggers matching Room's Fts4 contentEntity schema
                db.execSQL(
                    "CREATE VIRTUAL TABLE IF NOT EXISTS `download_tasks_fts` USING FTS4(" +
                        "`title` TEXT NOT NULL, `channelName` TEXT NOT NULL, " +
                        "`playlistTitle` TEXT NOT NULL, `platform` TEXT NOT NULL, " +
                        "`notes` TEXT NOT NULL, content=`download_tasks`)"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_download_tasks_fts_BEFORE_UPDATE` " +
                        "BEFORE UPDATE ON `download_tasks` BEGIN DELETE FROM `download_tasks_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_download_tasks_fts_BEFORE_DELETE` " +
                        "BEFORE DELETE ON `download_tasks` BEGIN DELETE FROM `download_tasks_fts` WHERE `docid`=OLD.`rowid`; END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_download_tasks_fts_AFTER_UPDATE` " +
                        "AFTER UPDATE ON `download_tasks` BEGIN INSERT INTO `download_tasks_fts`(`docid`, `title`, `channelName`, `playlistTitle`, `platform`, `notes`) " +
                        "VALUES (NEW.`rowid`, NEW.`title`, NEW.`channelName`, NEW.`playlistTitle`, NEW.`platform`, NEW.`notes`); END"
                )
                db.execSQL(
                    "CREATE TRIGGER IF NOT EXISTS `room_fts_content_sync_download_tasks_fts_AFTER_INSERT` " +
                        "AFTER INSERT ON `download_tasks` BEGIN INSERT INTO `download_tasks_fts`(`docid`, `title`, `channelName`, `playlistTitle`, `platform`, `notes`) " +
                        "VALUES (NEW.`rowid`, NEW.`title`, NEW.`channelName`, NEW.`playlistTitle`, NEW.`platform`, NEW.`notes`); END"
                )
                db.execSQL("INSERT INTO `download_tasks_fts`(`download_tasks_fts`) VALUES('rebuild')")

                // 3. Create collections, tags, cross-ref, watch_history, smart_searches, subscriptions
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `collections` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`colorHex` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tags` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`colorHex` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `task_tag_cross_ref` (" +
                        "`taskId` INTEGER NOT NULL, " +
                        "`tagId` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`taskId`, `tagId`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_task_tag_cross_ref_tagId` ON `task_tag_cross_ref` (`tagId`)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch_history` (" +
                        "`taskId` INTEGER NOT NULL, " +
                        "`positionMs` INTEGER NOT NULL, " +
                        "`durationMs` INTEGER NOT NULL, " +
                        "`lastWatchedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`taskId`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `smart_searches` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`query` TEXT NOT NULL, " +
                        "`statusFilter` TEXT NOT NULL, " +
                        "`platformFilter` TEXT, " +
                        "`playlistOnly` INTEGER NOT NULL, " +
                        "`favoriteOnly` INTEGER NOT NULL, " +
                        "`collectionId` INTEGER, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `subscriptions` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`feedUrl` TEXT NOT NULL, " +
                        "`platform` TEXT NOT NULL, " +
                        "`autoDownload` INTEGER NOT NULL, " +
                        "`maxHeight` INTEGER NOT NULL, " +
                        "`lastCheckedAt` INTEGER NOT NULL, " +
                        "`lastItemUrl` TEXT NOT NULL, " +
                        "`enabled` INTEGER NOT NULL)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN audioBitrateKbps INTEGER NOT NULL DEFAULT 192")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN embedArtwork INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN extraClipsSpec TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN filenameTemplate TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN speedLimitKbps INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN scheduledAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN requireCharging INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN retryCount INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE subscriptions ADD COLUMN keywordFilter TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE subscriptions ADD COLUMN audioOnly INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN isPrivateVault INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN skipCookies INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN engineKind TEXT NOT NULL DEFAULT 'YTDLP'")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN etag TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN lastModified TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN mimeType TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN refererUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN supportsRange INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `download_segments` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`taskId` INTEGER NOT NULL, " +
                        "`segmentIndex` INTEGER NOT NULL, " +
                        "`startByte` INTEGER NOT NULL, " +
                        "`endByte` INTEGER NOT NULL, " +
                        "`currentOffset` INTEGER NOT NULL, " +
                        "`completed` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`taskId`) REFERENCES `download_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_download_segments_taskId` ON `download_segments` (`taskId`)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN profileCategory TEXT NOT NULL DEFAULT 'OTHER'")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN resolutionTrace TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN customHeadersJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN basicAuthHeader TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN mirrorsJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN expectedChecksum TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN checksumAlgorithm TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN checksumStatus TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN useAccountDomain TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN pageSourceUrl TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN torrentInfoHash TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN torrentSelectedIndices TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN torrentSequential INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN httpInsecureWarned INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN apkWarned INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN deletedAtMs INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN fileHashSha256 TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN infoJsonPath TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE download_tasks ADD COLUMN errorCode TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `host_reliability` (" +
                        "`host` TEXT NOT NULL, " +
                        "`winningStrategy` TEXT NOT NULL, " +
                        "`successCount` INTEGER NOT NULL, " +
                        "`failureCount` INTEGER NOT NULL, " +
                        "`consecutiveFailures` INTEGER NOT NULL, " +
                        "`lastAvgInspectMs` INTEGER NOT NULL, " +
                        "`lastSuccessAtMs` INTEGER NOT NULL, " +
                        "`lastFailureAtMs` INTEGER NOT NULL, " +
                        "`lastAutoUpdateAttemptMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`host`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `site_rules` (" +
                        "`hostPattern` TEXT NOT NULL, " +
                        "`preferredMaxHeight` INTEGER NOT NULL, " +
                        "`preferredAudioOnly` INTEGER NOT NULL, " +
                        "`preferredContainer` TEXT NOT NULL, " +
                        "`customSubfolder` TEXT NOT NULL, " +
                        "`preferredStrategy` TEXT NOT NULL, " +
                        "`speedLimitKbps` INTEGER NOT NULL, " +
                        "`useAccountCookies` INTEGER NOT NULL, " +
                        "`updatedAtMs` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`hostPattern`))"
                )
            }
        }

        fun getInstance(context: Context): VeloDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appContext = context.applicationContext
                    var db: VeloDatabase? = null
                    try {
                        db = Room.databaseBuilder(
                            appContext,
                            VeloDatabase::class.java,
                            "velo_archive.db"
                        )
                            .addMigrations(
                                MIGRATION_1_2,
                                MIGRATION_2_3,
                                MIGRATION_3_4,
                                MIGRATION_4_5,
                                MIGRATION_5_6,
                                MIGRATION_6_7,
                                MIGRATION_7_8
                            )
                            .fallbackToDestructiveMigration()
                            .build()
                        db.openHelper.writableDatabase
                    } catch (t: Throwable) {
                        try {
                            appContext.deleteDatabase("velo_archive.db")
                        } catch (_: Throwable) {}
                        db = Room.databaseBuilder(
                            appContext,
                            VeloDatabase::class.java,
                            "velo_archive.db"
                        )
                            .fallbackToDestructiveMigration()
                            .build()
                        db.openHelper.writableDatabase
                    }
                    db!!.also { INSTANCE = it }
                }
            }
        }
    }
}
