package com.maloxx.android

import android.app.Application
import androidx.media3.common.util.UnstableApi
import com.maloxx.android.data.LibraryStore
import com.maloxx.android.data.netease.NeteaseAPI
import com.maloxx.android.data.netease.NeteaseDirectClient
import com.maloxx.android.data.settings.AppSettings
import com.maloxx.android.playback.PlayerStore
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Manual dependency container. Mirrors the wiring done in MeloXApp.swift.
 * Holds app-wide singletons so the Activity / ViewModels can reach them.
 */
@UnstableApi
class AppContainer(private val app: Application) {

    val settings: AppSettings by lazy { AppSettings(app) }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val directClient: NeteaseDirectClient by lazy {
        NeteaseDirectClient(
            cookieProvider = { settings.cookie },
            client = httpClient
        )
    }

    val api: NeteaseAPI by lazy { NeteaseAPI(settings, directClient) }

    val library: LibraryStore by lazy { LibraryStore(api, settings) }

    val player: PlayerStore by lazy { PlayerStore(app, api, settings) }

    fun refreshLibraryOnCookieChange() {
        settings.cookieChanges
    }
}
