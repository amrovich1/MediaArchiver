package com.mediaarchiver.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediaarchiver.DownloadService
import java.util.concurrent.TimeUnit

class QueueScheduleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        DownloadService.wakeQueue(applicationContext)
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "velo_queue_schedule_wake"

        fun scheduleWakeUp(
            context: Context,
            delayMs: Long,
            requireCharging: Boolean,
            wifiOnly: Boolean
        ) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(requireCharging)
                .setRequiredNetworkType(
                    if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
                )
                .build()

            val request = OneTimeWorkRequestBuilder<QueueScheduleWorker>()
                .setConstraints(constraints)
                .apply {
                    if (delayMs > 0L) {
                        setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    }
                }
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
