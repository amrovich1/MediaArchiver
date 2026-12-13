package com.mediaarchiver.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediaarchiver.DownloadService
import com.mediaarchiver.MainActivity
import com.mediaarchiver.R
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.MediaType
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.engine.Downloader
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class SubscriptionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = VeloDatabase.getInstance(applicationContext)
        val orgDao = db.archiveOrganizationDao()
        val taskDao = db.downloadTaskDao()
        val prefs = SettingsDataStore(applicationContext).preferences.first()

        val subs = orgDao.getAllSubscriptions().filter { it.enabled }
        if (subs.isEmpty()) return Result.success()

        var anyQueued = false
        for (sub in subs) {
            val info = runCatching { Downloader.inspect(applicationContext, sub.feedUrl) }.getOrNull()
                ?: continue
            val entries = if (info.isPlaylist && info.playlistEntries.isNotEmpty()) {
                info.playlistEntries
            } else {
                continue
            }

            val latestUrl = entries.first().url
            val unseen = ArrayList<com.mediaarchiver.engine.PlaylistEntry>()
            for (entry in entries.take(10)) {
                if (sub.lastItemUrl.isNotBlank() && entry.url == sub.lastItemUrl) break
                unseen.add(entry)
                if (sub.lastItemUrl.isBlank() && unseen.size >= 3) break
            }

            orgDao.markSubscriptionChecked(
                id = sub.id,
                checkedAt = System.currentTimeMillis(),
                lastUrl = latestUrl
            )

            val filtered = unseen.filter { matchesKeywordRules(it.title, sub.keywordFilter) }
            if (filtered.isEmpty()) continue

            if (sub.autoDownload) {
                val now = System.currentTimeMillis()
                val tasks = filtered.mapIndexed { idx, entry ->
                    val isAudio = sub.audioOnly
                    DownloadTaskEntity(
                        url = entry.url,
                        title = entry.title,
                        channelName = info.uploader.ifBlank { sub.title },
                        playlistTitle = sub.title,
                        platform = info.platform.ifBlank { sub.platform },
                        thumbnailUrl = entry.thumbnailUrl.ifBlank { info.thumbnailUrl },
                        durationSec = entry.durationSec,
                        mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
                        targetFormat = if (isAudio) prefs.defaultAudioFormat.ext else prefs.defaultVideoContainer.ext,
                        maxHeight = if (isAudio) 0 else sub.maxHeight,
                        preferredClient = info.bestClient,
                        preferredCookies = info.bestUsedCookies,
                        hasPreferred = true,
                        status = TaskStatus.QUEUED,
                        priorityOrder = now + idx,
                        audioBitrateKbps = prefs.defaultAudioBitrateKbps,
                        embedArtwork = prefs.embedArtwork,
                        filenameTemplate = prefs.filenameTemplate,
                        speedLimitKbps = prefs.globalSpeedLimitKbps,
                        requireCharging = prefs.scheduleChargingOnly
                    )
                }
                taskDao.insertAll(tasks)
                anyQueued = true
            } else {
                notifyNewItems(
                    subId = sub.id.toInt(),
                    subTitle = sub.title,
                    count = filtered.size
                )
            }
        }

        if (anyQueued) {
            DownloadService.wakeQueue(applicationContext)
        }
        return Result.success()
    }

    private fun notifyNewItems(subId: Int, subTitle: String, count: Int) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SUBSCRIPTIONS,
                applicationContext.getString(R.string.notif_channel_subscriptions),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val openIntent = PendingIntent.getActivity(
            applicationContext,
            subId,
            Intent(applicationContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_SUBSCRIPTIONS)
            .setSmallIcon(R.drawable.ic_notif_download)
            .setContentTitle(subTitle)
            .setContentText(applicationContext.getString(R.string.sub_notif_new_items_fmt, count))
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()
        nm.notify(NOTIF_BASE_ID + subId, notification)
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "velo_subscriptions_periodic"
        private const val ONETIME_WORK_NAME = "velo_subscriptions_manual"
        private const val CHANNEL_SUBSCRIPTIONS = "velo_subscriptions"
        private const val NOTIF_BASE_ID = 4000

        fun matchesKeywordRules(title: String, rawRule: String): Boolean {
            if (rawRule.isBlank()) return true
            val tokens = rawRule.split(",", ";")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
            if (tokens.isEmpty()) return true

            val excludes = tokens.filter { it.startsWith("-") || it.startsWith("!") }
                .map { it.drop(1).trim() }
                .filter { it.isNotEmpty() }
            val includes = tokens.filterNot { it.startsWith("-") || it.startsWith("!") }

            if (excludes.any { title.contains(it, ignoreCase = true) }) {
                return false
            }
            if (includes.isNotEmpty() && includes.none { title.contains(it, ignoreCase = true) }) {
                return false
            }
            return true
        }

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<SubscriptionWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun runNow(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<SubscriptionWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
