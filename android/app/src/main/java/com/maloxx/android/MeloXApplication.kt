package com.maloxx.android

import android.app.Application
import androidx.media3.common.util.UnstableApi

@UnstableApi
class MeloXApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
