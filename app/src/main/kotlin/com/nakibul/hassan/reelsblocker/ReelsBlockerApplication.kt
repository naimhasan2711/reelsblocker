package com.nakibul.hassan.reelsblocker

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.nakibul.hassan.reelsblocker.blocker.service.alert.ProtectionWatchdogWorker
import com.nakibul.hassan.reelsblocker.work.RulesUpdateWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ReelsBlockerApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        val workManager = WorkManager.getInstance(this)
        ProtectionWatchdogWorker.schedule(workManager)
        RulesUpdateWorker.schedule(workManager)
    }
}
