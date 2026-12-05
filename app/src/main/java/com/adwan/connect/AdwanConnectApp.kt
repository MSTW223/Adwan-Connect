package com.adwan.connect

import android.app.Application
import com.adwan.connect.service.BackgroundSyncWorker
import com.adwan.connect.service.CallForegroundService
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class AdwanConnectApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CallForegroundService.createChannels(this)
        BackgroundSyncWorker.schedule(this)
    }
}
