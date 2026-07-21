package com.maloxx.android.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.maloxx.android.AppContainer

/**
 * Provides the app-wide [AppContainer] to the composition tree so screens can
 * reach the shared stores without per-screen ViewModel factories.
 */
val LocalAppContainer = staticCompositionLocalOf<AppContainer> {
    error("AppContainer not provided")
}
