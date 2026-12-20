package com.mediaarchiver

import android.app.Application
import android.util.Log
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.engine.Downloader
import com.mediaarchiver.ui.designsystem.ReadexFontLoader
import com.mediaarchiver.worker.EngineUpdateWorker
import com.mediaarchiver.worker.GoogleDriveBackupWorker
import com.mediaarchiver.worker.SubscriptionWorker
import com.mediaarchiver.worker.TrashPurgeWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

class VeloApplication : Application() {

    lateinit var container: VeloAppContainer
        private set

    override fun onCreate() {
        super.onCreate()

        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val sw = StringWriter()
                throwable.printStackTrace(PrintWriter(sw))
                val stackTraceString = sw.toString()
                val crashFile = File(filesDir, "crash.txt")
                crashFile.writeText(stackTraceString)
            } catch (_: Throwable) {
                // ignore
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            container = VeloAppContainer(this)
        } catch (t: Throwable) {
            Log.e("VeloApplication", "Failed to initialize VeloAppContainer", t)
        }

        // Pre-warm fonts, preferences & engines off the main thread immediately
        CoroutineScope(Dispatchers.IO).launch {
            ReadexFontLoader.init(applicationContext)
            runCatching { container.settingsStore.preload() }
            runCatching { GoogleDriveBackupWorker.syncScheduleFromPrefs(this@VeloApplication) }
                .onFailure { Log.e("VeloApplication", "Failed to schedule GoogleDriveBackupWorker", it) }
            Downloader.initEngineAsync(applicationContext)
        }

        try {
            SubscriptionWorker.schedulePeriodic(this)
        } catch (t: Throwable) {
            Log.e("VeloApplication", "Failed to schedule SubscriptionWorker", t)
        }

        if (BuildConfig.ENABLE_YTDLP) {
            try {
                EngineUpdateWorker.schedulePeriodic(this)
            } catch (t: Throwable) {
                Log.e("VeloApplication", "Failed to schedule EngineUpdateWorker", t)
            }
        }

        try {
            TrashPurgeWorker.schedulePeriodic(this)
        } catch (t: Throwable) {
            Log.e("VeloApplication", "Failed to schedule TrashPurgeWorker", t)
        }
    }
}
