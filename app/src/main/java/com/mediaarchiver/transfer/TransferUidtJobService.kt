package com.mediaarchiver.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.mediaarchiver.DownloadService
import com.mediaarchiver.MainActivity
import com.mediaarchiver.QueueRuntimeState
import com.mediaarchiver.R
import com.mediaarchiver.data.db.VeloDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Android 14+ User-Initiated Data Transfer (UIDT) JobService bridge.
 * Presents the required transfer notification and delegates execution to DownloadService queue
 * while monitoring queue activity until completion or job cancellation.
 */
class TransferUidtJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ensureChannel()
            val notif = buildUidtNotification()
            runCatching {
                setNotification(
                    params,
                    NOTIF_ID,
                    notif,
                    JOB_END_NOTIFICATION_POLICY_DETACH
                )
            }
        }
        DownloadService.wakeQueue(applicationContext)
        monitorJob?.cancel()
        monitorJob = serviceScope.launch {
            val dao = VeloDatabase.getInstance(applicationContext).downloadTaskDao()
            // Wait briefly for queue dispatch to pick up active tasks, then monitor until drained
            delay(1_500L)
            while (isActive) {
                val active = runCatching { dao.getAllActiveQueueTasks() }.getOrDefault(emptyList())
                val running = QueueRuntimeState.activeRunningCount.value
                if (active.isEmpty() && running == 0) {
                    break
                }
                delay(2_000L)
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        monitorJob?.cancel()
        return true
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val existing = nm.getNotificationChannel(CHANNEL_UIDT)
        if (existing == null) {
            val ch = NotificationChannel(
                CHANNEL_UIDT,
                getString(R.string.notif_channel_progress),
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildUidtNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_UIDT)
            .setSmallIcon(R.drawable.ic_notif_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.notif_preparing))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_UIDT = "velo_uidt_transfers"
        private const val NOTIF_ID = 1099
    }
}
