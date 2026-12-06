package com.campushangout.android

import android.app.Application
import com.campushangout.android.di.AppContainer
import com.campushangout.android.push.PushNotifications

class CampusHangoutApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        PushNotifications.createChannels(this)
        container.sessionManager.start()
    }
}
