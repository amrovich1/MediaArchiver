package com.mediaarchiver.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mediaarchiver.DownloadService
import com.mediaarchiver.data.db.TaskStatus
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.worker.EngineUpdateWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class VeloBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (com.mediaarchiver.BuildConfig.ENABLE_YTDLP) {
                    EngineUpdateWorker.schedulePeriodic(appContext)
                }
                val dao = VeloDatabase.getInstance(appContext).downloadTaskDao()
                dao.recoverInterruptedDownloads()
                val activeTasks = dao.getAllActiveQueueTasks()
                if (activeTasks.any { it.status == TaskStatus.QUEUED }) {
                    DownloadService.wakeQueue(appContext)
                }
            } catch (_: Throwable) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
