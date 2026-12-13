package com.mediaarchiver

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.ffmpeg.FFmpeg
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.worker.SubscriptionWorker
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
            } catch (t: Throwable) {
                // ignore
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            container = VeloAppContainer(this)
        } catch (t: Throwable) {
            Log.e("VeloApplication", "Failed to initialize VeloAppContainer", t)
        }

        CoroutineScope(Dispatchers.IO).launch {
            try {
                YoutubeDL.getInstance().init(applicationContext)
            } catch (t: Throwable) {
                Log.e("VeloApplication", "Failed to initialize YoutubeDL", t)
            }

            try {
                FFmpeg.getInstance().init(applicationContext)
            } catch (t: Throwable) {
                Log.e("VeloApplication", "Failed to initialize FFmpeg", t)
            }
        }

        try {
            SubscriptionWorker.schedulePeriodic(this)
        } catch (t: Throwable) {
            Log.e("VeloApplication", "Failed to schedule SubscriptionWorker", t)
        }
    }
}
