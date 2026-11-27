package com.example

import android.app.Application
import com.example.notifications.NotificationChannelHelper

class AqarPlusApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { NotificationChannelHelper.ensureChannels(this) }
    }
}
