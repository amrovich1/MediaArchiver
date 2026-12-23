package com.mediaarchiver.domain

import kotlinx.coroutines.flow.MutableStateFlow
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
    val enabled: Boolean = true,
    val mediaType: String = TYPE_ANY,
    val keywordContains: String = ""
)

const val TYPE_ANY = "ANY"
const val TYPE_VIDEO = "VIDEO"
const val TYPE_AUDIO = "AUDIO"

data class AutomationPreset(
    val id: String,
    val title: String,
    val rule: AutomationRule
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
 * Rule-based download automation engine (domain/keyword/category -> auto subfolder & Wi-Fi rules).
 */
object AutomationRecipesEngine {
    private val json = Json { ignoreUnknownKeys = true }

    fun encodeRules(rules: List<AutomationRule>): String = json.encodeToString(rules)

    fun decodeRules(raw: String): List<AutomationRule> {
        if (raw.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<AutomationRule>>(raw) }.getOrDefault(emptyList())
    }

    /** First enabled rule that matches wins. isAudio = null means the type is not known yet. */
    fun evaluate(url: String, rules: List<AutomationRule>, isAudio: Boolean? = null): AutomationMatch? {
        val link = url.trim().lowercase(Locale.US)
        if (link.isBlank()) return null
        val matched = rules.firstOrNull { it.enabled && matches(it, link, isAudio) } ?: return null
        return AutomationMatch(
            ruleName = matched.name,
            targetSubfolder = matched.targetSubfolder.trim(),
            forceWifiOnly = matched.wifiOnly
        )
    }

    private fun matches(rule: AutomationRule, link: String, isAudio: Boolean?): Boolean {
        val typeOk = when (rule.mediaType) {
            TYPE_VIDEO -> isAudio == false
            TYPE_AUDIO -> isAudio == true
            else -> true
        }
        val kw = rule.keywordContains.trim().lowercase(Locale.US)
        val kwOk = kw.isBlank() || kw.split(',', ' ').map { it.trim() }.filter { it.isNotEmpty() }.any { link.contains(it) }
        val site = rule.domainContains.trim().lowercase(Locale.US)
        if (site.isBlank()) {
            return typeOk && kwOk && (rule.mediaType != TYPE_ANY || kw.isNotBlank())
        }
        if ('.' !in site) return typeOk && kwOk && link.contains(site)
        // A full domain matches the host only, not text elsewhere in the link.
        val host = link.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore(':')
        return typeOk && kwOk && (host == site || host.endsWith(".$site"))
    }

    fun cleanSite(input: String): String = input.trim().lowercase(Locale.US)
        .substringAfter("://").removePrefix("www.").substringBefore('/')

    fun cleanFolder(input: String): String =
        input.filter { it.isLetterOrDigit() || it in " _-" }.trim().take(40)

    fun summary(rule: AutomationRule, ar: Boolean): String {
        val what = when (rule.mediaType) {
            TYPE_VIDEO -> if (ar) "فيديو" else "a video"
            TYPE_AUDIO -> if (ar) "ملف صوتي" else "an audio file"
            else -> if (ar) "أي ملف" else "anything"
        }
        val from = rule.domainContains.ifBlank { if (ar) "أي موقع" else "any site" }
        val kwPart = rule.keywordContains.trim().takeIf { it.isNotBlank() }?.let {
            if (ar) " (كلمة: $it)" else " (matching '$it')"
        }.orEmpty()
        val actions = listOfNotNull(
            rule.targetSubfolder.takeIf { it.isNotBlank() }?.let { if (ar) "احفظه في Velo/$it" else "save it to Velo/$it" },
            if (rule.wifiOnly) { if (ar) "حمّله على الواي فاي فقط" else "download on Wi-Fi only" } else null
        ).joinToString(if (ar) " و" else " and ")
        return if (ar) "عند تحميل $what من $from$kwPart: $actions" else "When you download $what from $from$kwPart, $actions."
    }

    fun presetTemplates(ar: Boolean): List<AutomationPreset> = listOf(
        AutomationPreset(
            id = "preset_audio",
            title = if (ar) "الصوتيات والموسيقى (MP3)" else "Audio & Music (Music)",
            rule = AutomationRule(
                id = "",
                name = "Music",
                domainContains = "",
                targetSubfolder = "Music",
                wifiOnly = false,
                enabled = true,
                mediaType = TYPE_AUDIO
            )
        ),
        AutomationPreset(
            id = "preset_hd_wifi",
            title = if (ar) "فيديو HD على Wi-Fi" else "HD Videos on Wi-Fi",
            rule = AutomationRule(
                id = "",
                name = "Videos_HD",
                domainContains = "",
                targetSubfolder = "Videos_HD",
                wifiOnly = true,
                enabled = true,
                mediaType = TYPE_VIDEO
            )
        ),
        AutomationPreset(
            id = "preset_reels",
            title = if (ar) "ريلز ومقاطع Instagram" else "Instagram Reels",
            rule = AutomationRule(
                id = "",
                name = "Reels",
                domainContains = "instagram.com",
                targetSubfolder = "Reels",
                wifiOnly = false,
                enabled = true,
                mediaType = TYPE_VIDEO,
                keywordContains = "reel"
            )
        ),
        AutomationPreset(
            id = "preset_shorts",
            title = if (ar) "مقاطع TikTok" else "TikTok Clips",
            rule = AutomationRule(
                id = "",
                name = "TikTok",
                domainContains = "tiktok.com",
                targetSubfolder = "TikTok",
                wifiOnly = false,
                enabled = true,
                mediaType = TYPE_VIDEO
            )
        ),
        AutomationPreset(
            id = "preset_study",
            title = if (ar) "محاضرات وشروحات" else "Courses & Lectures",
            rule = AutomationRule(
                id = "",
                name = "Lectures",
                domainContains = "",
                targetSubfolder = "Lectures",
                wifiOnly = true,
                enabled = true,
                mediaType = TYPE_VIDEO,
                keywordContains = "lecture,course,playlist"
            )
        ),
        AutomationPreset(
            id = "preset_archives",
            title = if (ar) "ملفات مضغوطة ومستندات" else "Archives & Releases",
            rule = AutomationRule(
                id = "",
                name = "Releases",
                domainContains = "github.com",
                targetSubfolder = "Releases",
                wifiOnly = true,
                enabled = true,
                mediaType = TYPE_ANY
            )
        )
    )
}

/**
 * Background WebDAV / Nextcloud Auto-Sync Worker uploading recent completed library items.
 */
class WebDavSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val config = VeloSecurePrefs.loadWebDavConfig(ctx)
        if (!config.enabled || config.serverBaseUrl.isBlank()) return finish(Status(DONE))
        val base = config.serverBaseUrl.trimEnd('/')
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val sentKey = "sent_" + base.hashCode()
        val sent = prefs.getStringSet(sentKey, emptySet()).orEmpty().toMutableSet()
        // The query already excludes Secret Vault and trashed items.
        val pending = VeloDatabase.getInstance(ctx).downloadTaskDao().getCompletedTasksOnce()
            .filter { !it.isPrivateVault && !it.outputUri.isNullOrBlank() && it.id.toString() !in sent }
        val dir = File(ctx.cacheDir, "webdav_stage").apply { mkdirs() }
        var uploaded = 0
        var failed = 0
        var lastError = ""
        for ((index, task) in pending.withIndex()) {
            live.value = Status(RUNNING, index, pending.size)
            // The id keeps two files with the same title from overwriting each other.
            val name = VeloUrlSecurity.sanitizeFileName(
                "${task.title.take(80)}_${task.id}.${task.targetFormat.ifBlank { "bin" }}"
            )
            val stage = File(dir, name)
            try {
                ctx.contentResolver.openInputStream(Uri.parse(task.outputUri))?.use { input ->
                    FileOutputStream(stage).use { input.copyTo(it) }
                } ?: error("unreadable")
                val code = WebDavClient.uploadFile(
                    remoteFileUrl = "$base/${Uri.encode(name)}",
                    localFile = stage,
                    username = config.username,
                    password = config.password
                ).getOrThrow()
                if (code !in 200..299) error("HTTP $code")
                sent.add(task.id.toString())
                prefs.edit().putStringSet(sentKey, sent.toSet()).apply()
                uploaded++
            } catch (e: Exception) {
                failed++
                lastError = e.message.orEmpty()
            } finally {
                stage.delete()
            }
        }
        val result = finish(Status(DONE, uploaded, pending.size, failed, lastError))
        return if (failed > 0 && runAttemptCount < 2) Result.retry() else result
    }

    private fun finish(status: Status): Result {
        live.value = status
        if (status.total > 0) {
            applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putLong("last_at", System.currentTimeMillis())
                .putInt("last_ok", status.done)
                .putInt("last_failed", status.failed)
                .putString("last_error", status.error)
                .apply()
        }
        return Result.success()
    }

    data class Status(
        val phase: Int,
        val done: Int = 0,
        val total: Int = 0,
        val failed: Int = 0,
        val error: String = ""
    )

    companion object {
        private const val WORK_NAME = "velo_webdav_sync"
        const val PREFS = "velo_sync_state"
        const val QUEUED = 1
        const val RUNNING = 2
        const val DONE = 3
        val live = MutableStateFlow<Status?>(null)

        fun triggerImmediateSync(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WebDavSyncWorker>()
                .setConstraints(constraints)
                .build()
            if (live.value?.phase != RUNNING) live.value = Status(QUEUED)
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
