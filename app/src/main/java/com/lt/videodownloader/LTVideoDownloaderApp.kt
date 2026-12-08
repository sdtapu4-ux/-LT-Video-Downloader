package com.lt.videodownloader

import android.app.Application
import com.lt.videodownloader.core.AppContainer

class LTVideoDownloaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
