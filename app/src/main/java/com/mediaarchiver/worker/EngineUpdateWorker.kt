package com.mediaarchiver.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.engine.Downloader
import java.util.concurrent.TimeUnit

class EngineUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!com.mediaarchiver.BuildConfig.ENABLE_YTDLP) {
            return Result.success()
        }
        return try {
            val summary = Downloader.updateEngine(applicationContext)
            val version = Downloader.getEngineVersion(applicationContext)
            if (!version.isNullOrBlank()) {
                SettingsDataStore(applicationContext).setEngineVersion(version)
            }
            Log.i("EngineUpdateWorker", "Background yt-dlp update completed: $summary")
            Result.success()
        } catch (t: Throwable) {
            Log.w("EngineUpdateWorker", "Background yt-dlp update deferred: ${t.message}", t)
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "velo_ytdlp_auto_update_24h"

        fun schedulePeriodic(context: Context) {
            if (!com.mediaarchiver.BuildConfig.ENABLE_YTDLP) return
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .build()
            val request = PeriodicWorkRequestBuilder<EngineUpdateWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
