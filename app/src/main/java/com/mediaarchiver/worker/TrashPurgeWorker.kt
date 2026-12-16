package com.mediaarchiver.worker

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.di.VeloAppContainer
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.concurrent.TimeUnit

class TrashPurgeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = VeloDatabase.getInstance(applicationContext)
        val dao = db.downloadTaskDao()
        val prefs = VeloAppContainer.from(applicationContext).settingsStore.preferences.first()
        val retentionDays = prefs.trashRetentionDays.coerceIn(1, 365)
        val cutoffMs = System.currentTimeMillis() - retentionDays * 24L * 3600L * 1000L

        val expired = dao.getExpiredTrashTasks(cutoffMs)
        for (task in expired) {
            val rawUri = task.outputUri ?: continue
            runCatching {
                val uri = Uri.parse(rawUri)
                when (uri.scheme?.lowercase()) {
                    "content" -> applicationContext.contentResolver.delete(uri, null, null)
                    "file", null -> uri.path?.let { File(it).delete() }
                }
            }
        }
        dao.purgeExpiredTrash(cutoffMs)
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "velo_trash_purge_daily"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<TrashPurgeWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
