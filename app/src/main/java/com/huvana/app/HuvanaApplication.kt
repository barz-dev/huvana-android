package com.huvana.app

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Tracks whether the app UI is visible. The playback service uses this to
 * decide when the floating island overlay should appear (only while the app
 * is in the background).
 */
class HuvanaApplication : Application() {

    private var startedCount = 0

    val isForeground: Boolean get() = startedCount > 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedCount++
                onForegroundChanged?.invoke(true)
            }

            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
                if (startedCount == 0) onForegroundChanged?.invoke(false)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    companion object {
        private lateinit var instance: HuvanaApplication

        val isForeground: Boolean
            get() = this::instance.isInitialized && instance.isForeground

        /** Dipanggil saat aplikasi masuk/keluar dari layar (dipakai service). */
        var onForegroundChanged: ((Boolean) -> Unit)? = null
    }
}
