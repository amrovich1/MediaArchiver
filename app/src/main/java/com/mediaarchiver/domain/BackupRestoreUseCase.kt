package com.mediaarchiver.domain

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.mediaarchiver.data.db.ArchiveOrganizationDao
import com.mediaarchiver.data.db.CollectionEntity
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.SiteRuleEntity
import com.mediaarchiver.data.db.SmartSearchEntity
import com.mediaarchiver.data.db.SubscriptionEntity
import com.mediaarchiver.data.db.TagEntity
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.TaskTagCrossRef
import com.mediaarchiver.data.db.WatchHistoryEntity
import com.mediaarchiver.data.prefs.GoogleDriveRestoreMode
import com.mediaarchiver.data.prefs.PreferencesBackupSnapshot
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.security.VeloSecurePrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class VeloBackupArchive(
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val tasks: List<DownloadTaskEntity> = emptyList(),
    val collections: List<CollectionEntity> = emptyList(),
    val tags: List<TagEntity> = emptyList(),
    val taskTagRefs: List<TaskTagCrossRef> = emptyList(),
    val smartSearches: List<SmartSearchEntity> = emptyList(),
    val watchHistory: List<WatchHistoryEntity> = emptyList(),
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val siteRules: List<SiteRuleEntity> = emptyList(),
    val linkedAccountDomains: List<String> = emptyList(),
    val preferences: PreferencesBackupSnapshot? = null,
    val encryptedCookiesPayload: String? = null
)

data class BackupOutcome(
    val tasksCount: Int,
    val collectionsCount: Int,
    val tagsCount: Int,
    val cookiesRestored: Int = 0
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

    suspend fun exportToPayload(
        includeCookies: Boolean = false,
        cookiePassphrase: String = ""
    ): Result<Pair<String, BackupOutcome>> = withContext(Dispatchers.IO) {
        runCatching {
            val tasks = taskDao.getAllTasks()
            val collections = orgDao.getAllCollections()
            val tags = orgDao.getAllTags()
            val refs = orgDao.getAllTaskTagCrossRefs()
            val searches = orgDao.getAllSmartSearches()
            val history = orgDao.getAllWatchHistory()
            val subs = orgDao.getAllSubscriptions()
            val rules = orgDao.getAllSiteRules()
            val prefs = settingsStore.exportSnapshot()
            val accountDomains = VeloSecurePrefs.listSiteCookies(context).map { it.domain }

            val encryptedCookies = if (includeCookies && cookiePassphrase.length >= 4) {
                val rawMap = VeloSecurePrefs.exportSiteCookiesMap(context)
                if (rawMap.isNotEmpty()) {
                    encryptCookiesMap(json.encodeToString(rawMap), cookiePassphrase)
                } else null
            } else null

            val archive = VeloBackupArchive(
                version = 2,
                exportedAt = System.currentTimeMillis(),
                tasks = tasks,
                collections = collections,
                tags = tags,
                taskTagRefs = refs,
                smartSearches = searches,
                watchHistory = history,
                subscriptions = subs,
                siteRules = rules,
                linkedAccountDomains = accountDomains,
                preferences = prefs,
                encryptedCookiesPayload = encryptedCookies
            )
            val payload = json.encodeToString(archive)
            payload to BackupOutcome(
                tasksCount = tasks.size,
                collectionsCount = collections.size,
                tagsCount = tags.size
            )
        }
    }

    suspend fun importFromPayload(
        raw: String,
        mode: GoogleDriveRestoreMode = GoogleDriveRestoreMode.MERGE,
        cookiePassphrase: String = ""
    ): Result<BackupOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val archive = json.decodeFromString<VeloBackupArchive>(raw)

            if (mode == GoogleDriveRestoreMode.REPLACE) {
                orgDao.deleteAllCrossRefs()
                orgDao.deleteAllWatchHistory()
                orgDao.deleteAllSmartSearches()
                orgDao.deleteAllSubscriptions()
                orgDao.deleteAllSiteRules()
                orgDao.deleteAllCollections()
                orgDao.deleteAllTags()
                taskDao.deleteAllTasks()
            }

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

            // Restore Task-Tag references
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

            // Restore Subscriptions
            val existingSubUrls = orgDao.getAllSubscriptions().map { it.feedUrl }.toSet()
            archive.subscriptions.forEach { sub ->
                if (sub.feedUrl !in existingSubUrls) {
                    orgDao.insertSubscription(sub.copy(id = 0L))
                }
            }

            // Restore Per-Site Rules
            archive.siteRules.forEach { rule ->
                orgDao.upsertSiteRule(rule)
            }

            // Restore Watch History
            archive.watchHistory.forEach { wh ->
                val mappedTaskId = taskIdMap[wh.taskId]
                if (mappedTaskId != null) {
                    orgDao.upsertWatchHistory(wh.copy(taskId = mappedTaskId))
                }
            }

            // Restore Preferences if present
            archive.preferences?.let { settingsStore.importSnapshot(it) }

            // Restore AES-256-GCM Encrypted Cookies only if payload present and passphrase valid
            var cookiesRestored = 0
            val encCookies = archive.encryptedCookiesPayload
            if (!encCookies.isNullOrBlank() && cookiePassphrase.length >= 4) {
                val decryptedJson = decryptCookiesMap(encCookies, cookiePassphrase)
                val map = json.decodeFromString<Map<String, String>>(decryptedJson)
                map.forEach { (domain, body) ->
                    if (VeloSecurePrefs.setSiteCookies(context, domain, body)) {
                        cookiesRestored++
                    }
                }
            }

            BackupOutcome(
                tasksCount = restoredTasks,
                collectionsCount = restoredCollections,
                tagsCount = restoredTags,
                cookiesRestored = cookiesRestored
            )
        }
    }

    suspend fun exportToUri(uri: Uri): Result<BackupOutcome> = withContext(Dispatchers.IO) {
        exportToPayload(includeCookies = false).map { (payload, outcome) ->
            context.contentResolver.openOutputStream(uri)?.use { stream ->
                stream.write(payload.toByteArray(Charsets.UTF_8))
                stream.flush()
            } ?: error("Unable to open destination file")
            outcome
        }
    }

    suspend fun importFromUri(uri: Uri): Result<BackupOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes().toString(Charsets.UTF_8)
            } ?: error("Unable to read backup file")
            importFromPayload(raw, mode = GoogleDriveRestoreMode.MERGE).getOrThrow()
        }
    }

    private fun encryptCookiesMap(plaintextJson: String, passphrase: String): String {
        val rng = SecureRandom()
        val salt = ByteArray(16).also { rng.nextBytes(it) }
        val iv = ByteArray(12).also { rng.nextBytes(it) }
        val key = deriveAesKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintextJson.toByteArray(Charsets.UTF_8))
        return listOf(
            "v1",
            Base64.encodeToString(salt, Base64.NO_WRAP),
            Base64.encodeToString(iv, Base64.NO_WRAP),
            Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        ).joinToString(":")
    }

    private fun decryptCookiesMap(packed: String, passphrase: String): String {
        val parts = packed.split(':')
        require(parts.size == 4 && parts[0] == "v1") { "Invalid encrypted cookies envelope" }
        val salt = Base64.decode(parts[1], Base64.DEFAULT)
        val iv = Base64.decode(parts[2], Base64.DEFAULT)
        val ciphertext = Base64.decode(parts[3], Base64.DEFAULT)
        val key = deriveAesKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, 65_536, 256)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }
}
