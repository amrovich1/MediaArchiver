package com.mediaarchiver.transfer

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.mediaarchiver.DownloadService

/**
 * Coordinates Android 14+ User-Initiated Data Transfer (UIDT) jobs when available, falling back
 * cleanly to the foreground DownloadService on API 29-33 or if JobScheduler rejects scheduling.
 */
object TransferCoordinator {

    private const val UIDT_JOB_ID = 4201

    fun scheduleOrWakeQueue(
        context: Context,
        estimatedBytes: Long = 0L,
        wifiOnly: Boolean = false
    ) {
        val appCtx = context.applicationContext
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val scheduled = runCatching {
                val js = appCtx.getSystemService(JobScheduler::class.java) ?: return@runCatching false
                val reqBuilder = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                if (wifiOnly) {
                    reqBuilder.addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                }
                val bytes = if (estimatedBytes > 0L) estimatedBytes else 25L * 1024L * 1024L
                val job = JobInfo.Builder(
                    UIDT_JOB_ID,
                    ComponentName(appCtx, TransferUidtJobService::class.java)
                )
                    .setUserInitiated(true)
                    .setRequiredNetwork(reqBuilder.build())
                    .setEstimatedNetworkBytes(bytes, 128L * 1024L)
                    .build()
                js.schedule(job) == JobScheduler.RESULT_SUCCESS
            }.getOrDefault(false)
            if (scheduled) return
        }
        DownloadService.wakeQueue(appCtx)
    }

    fun cancelUidtJob(context: Context) {
        runCatching {
            context.applicationContext.getSystemService(JobScheduler::class.java)?.cancel(UIDT_JOB_ID)
        }
    }
}
