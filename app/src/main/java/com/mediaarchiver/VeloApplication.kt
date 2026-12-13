package com.mediaarchiver

import android.app.Application
import com.mediaarchiver.di.VeloAppContainer
import com.mediaarchiver.worker.SubscriptionWorker

class VeloApplication : Application() {

    lateinit var container: VeloAppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = VeloAppContainer(this)
        SubscriptionWorker.schedulePeriodic(this)
    }
}
