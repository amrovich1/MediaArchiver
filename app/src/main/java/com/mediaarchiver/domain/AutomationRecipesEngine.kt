package com.mediaarchiver.domain

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.engine.WebDavClient
import com.mediaarchiver.security.VeloSecurePrefs
import com.mediaarchiver.security.VeloUrlSecurity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@Serializable
data class AutomationRule(
    val id: String,
    val name: String,
    val domainContains: String,
    val targetSubfolder: String,
    val wifiOnly: Boolean = false,
    val enabled: Boolean = true
)

@Serializable
data class WebDavSyncConfig(
    val enabled: Boolean = false,
    val serverBaseUrl: String = "",
    val username: String = "",
    val password: String = "",
    val wifiOnly: Boolean = true
)

data class AutomationMatch(
    val ruleName: String,
    val targetSubfolder: String,
    val forceWifiOnly: Boolean
)

/**
 * Rule-based download automation engine (domain/category -> auto subfolder & Wi-Fi rules).
 */
object AutomationRecipesEngine {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeRules(rules: List<AutomationRule>): String = json.encodeToString(rules)

    fun decodeRules(raw: String): List<AutomationRule> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AutomationRule>>(raw) }.getOrDefault(emptyList())
    }

    fun evaluate(url: String, rules: List<AutomationRule>): AutomationMatch? {
        val lowerUrl = url.trim().lowercase(Locale.US)
        if (lowerUrl.isBlank()) return null
        val matched = rules.firstOrNull { rule ->
            rule.enabled &&
                rule.domainContains.isNotBlank() &&
                lowerUrl.contains(rule.domainContains.trim().lowercase(Locale.US))
        } ?: return null
        return AutomationMatch(
            ruleName = matched.name,
            targetSubfolder = matched.targetSubfolder.trim(),
            forceWifiOnly = matched.wifiOnly
        )
    }
}

/**
 * Background WebDAV / Nextcloud Auto-Sync Worker uploading recent completed library items.
 */
class WebDavSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val config = VeloSecurePrefs.loadWebDavConfig(applicationContext)
        if (!config.enabled || config.serverBaseUrl.isBlank()) {
            return Result.success()
        }
        val baseUrl = config.serverBaseUrl.trimEnd('/')
        val dao = VeloDatabase.getInstance(applicationContext).downloadTaskDao()
        val recentCompleted = dao.getCompletedTasksOnce().takeLast(5)
        if (recentCompleted.isEmpty()) return Result.success()

        val tempDir = File(applicationContext.cacheDir, "webdav_stage").apply { mkdirs() }
        var uploaded = 0
        for (task in recentCompleted) {
            val uriStr = task.outputUri ?: continue
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: continue
            val fileName = VeloUrlSecurity.sanitizeFileName("${task.title}.${task.targetFormat.ifBlank { "bin" }}")
            val stageFile = File(tempDir, fileName)
            val copied = runCatching {
                applicationContext.contentResolver.openInputStream(uri)?.use { src ->
                    FileOutputStream(stageFile).use { fos -> src.copyTo(fos) }
                    true
                } ?: false
            }.getOrDefault(false)
            if (copied && stageFile.exists() && stageFile.length() > 0L) {
                val destUrl = "$baseUrl/${Uri.encode(fileName)}"
                val res = WebDavClient.uploadFile(
                    remoteFileUrl = destUrl,
                    localFile = stageFile,
                    username = config.username,
                    password = config.password
                )
                if (res.isSuccess) uploaded++
                stageFile.delete()
            }
        }
        return if (uploaded > 0 || recentCompleted.all { it.status == TaskStatus.COMPLETED }) {
            Result.success()
        } else {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "velo_webdav_sync"

        fun triggerImmediateSync(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<WebDavSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
