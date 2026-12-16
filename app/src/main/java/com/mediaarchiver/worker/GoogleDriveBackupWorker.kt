package com.mediaarchiver.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mediaarchiver.data.prefs.GoogleDriveBackupSchedule
import com.mediaarchiver.data.remote.DriveActionOutcome
import com.mediaarchiver.di.VeloAppContainer
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class GoogleDriveBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = VeloAppContainer.from(applicationContext)
        val prefs = container.settingsStore.preferences.first()
        if (!prefs.driveAutoBackupEnabled || prefs.driveAccountEmail.isBlank()) {
            return Result.success()
        }
        val mgr = container.googleDriveBackupManager
        if (!mgr.isPlayServicesAvailable() || !mgr.isConfigured()) {
            return Result.success()
        }
        val tokenOutcome = mgr.authorizeDriveScope(applicationContext)
        if (tokenOutcome !is DriveActionOutcome.Success) {
            return Result.success()
        }
        val uploadOutcome = mgr.uploadBackupNow(
            accessToken = tokenOutcome.data,
            includeCookies = false,
            cookiePassphrase = ""
        )
        return when (uploadOutcome) {
            is DriveActionOutcome.Success -> Result.success()
            is DriveActionOutcome.Error -> if (uploadOutcome.code == com.mediaarchiver.data.remote.DriveErrorCode.NETWORK_OR_API) {
                Result.retry()
            } else {
                Result.success()
            }
            is DriveActionOutcome.NeedsResolution -> Result.success()
        }
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "velo_google_drive_backup"
        private const val ONETIME_WORK_NAME = "velo_google_drive_backup_once"

        suspend fun syncScheduleFromPrefs(context: Context) {
            val prefs = VeloAppContainer.from(context).settingsStore.preferences.first()
            schedule(
                context = context,
                enabled = prefs.driveAutoBackupEnabled && prefs.driveAccountEmail.isNotBlank(),
                schedule = prefs.driveBackupSchedule,
                wifiOnly = prefs.driveWifiOnly
            )
        }

        fun schedule(
            context: Context,
            enabled: Boolean,
            schedule: GoogleDriveBackupSchedule,
            wifiOnly: Boolean
        ) {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(PERIODIC_WORK_NAME)
                return
            }
            val repeatHours = when (schedule) {
                GoogleDriveBackupSchedule.DAILY -> 24L
                GoogleDriveBackupSchedule.WEEKLY -> 24L * 7L
                GoogleDriveBackupSchedule.ON_CHANGE -> 12L
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val req = PeriodicWorkRequestBuilder<GoogleDriveBackupWorker>(repeatHours, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        fun triggerDebouncedOnChange(context: Context, wifiOnly: Boolean) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<GoogleDriveBackupWorker>()
                .setConstraints(constraints)
                .setInitialDelay(10, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                androidx.work.ExistingWorkPolicy.REPLACE,
                req
            )
        }
    }
}
