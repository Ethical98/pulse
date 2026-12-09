package com.devansh.pulse

import android.app.Application
import android.content.Context
import com.devansh.pulse.data.HealthConnectManager
import com.devansh.pulse.data.HealthRepository
import com.devansh.pulse.data.JournalStore
import com.devansh.pulse.data.MetricsStore
import com.devansh.pulse.data.ProfileStore
import com.devansh.pulse.work.Notifier
import com.devansh.pulse.work.SyncWorker

class AppContainer(context: Context) {
    val hc = HealthConnectManager(context)
    val metrics = MetricsStore(context)
    val journal = JournalStore(context)
    val profiles = ProfileStore(context)
    val repo = HealthRepository(hc, metrics, profiles)
}

class PulseApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Notifier.ensureChannel(this)
        SyncWorker.schedule(this)
    }
}
