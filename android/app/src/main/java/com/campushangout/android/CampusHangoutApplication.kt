package com.campushangout.android

import android.app.Application
import com.campushangout.android.di.AppContainer

class CampusHangoutApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.sessionManager.start()
    }
}
