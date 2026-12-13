package com.mediaarchiver

import android.app.Application
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.ffmpeg.FFmpeg
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.worker.SubscriptionWorker

class VeloApplication : Application() {

    lateinit var container: VeloAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("VeloApplication", "Uncaught exception on thread ${thread.name}", throwable)
            defaultHandler?.uncaughtException(thread, throwable)
        }

        try {
            container = VeloAppContainer(this)
        } catch (e: Exception) {
            Log.e("VeloApplication", "Failed to initialize VeloAppContainer", e)
        }

        try {
            YoutubeDL.getInstance().init(this)
        } catch (e: Exception) {
            Log.e("VeloApplication", "Failed to initialize YoutubeDL", e)
        }

        try {
            FFmpeg.getInstance().init(this)
        } catch (e: Exception) {
            Log.e("VeloApplication", "Failed to initialize FFmpeg", e)
        }

        try {
            SubscriptionWorker.schedulePeriodic(this)
        } catch (e: Exception) {
            Log.e("VeloApplication", "Failed to schedule SubscriptionWorker", e)
        }
    }
}
