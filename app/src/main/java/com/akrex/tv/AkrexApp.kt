package com.akrex.tv

import android.app.Application
import com.akrex.tv.data.AppPrefs
import com.akrex.tv.data.ChannelRepository
import com.akrex.tv.data.NetworkMonitor

class AkrexApp : Application() {
    lateinit var prefs: AppPrefs
        private set
    lateinit var repository: ChannelRepository
        private set
    lateinit var network: NetworkMonitor
        private set
    lateinit var catchup: com.akrex.tv.data.CatchupRepository
        private set

    override fun onCreate() {
        super.onCreate()
        prefs = AppPrefs(this)
        repository = ChannelRepository(this, prefs)
        network = NetworkMonitor(this)
        catchup = com.akrex.tv.data.CatchupRepository(this)
    }
}
