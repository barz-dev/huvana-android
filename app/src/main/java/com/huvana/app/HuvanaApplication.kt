package com.huvana.app

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * Tracks whether the app UI is visible. Handy for widgets and analytics-style
 * checks that need to know if the reader is on screen.
 */
class HuvanaApplication : Application() {

    private var startedCount = 0

    val isForeground: Boolean get() = startedCount > 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        // Rekam jejak error sebelum proses mati — bisa dibagikan dari Pengaturan.
        com.huvana.app.data.CrashGuard.install(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedCount++
            }

            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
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
    }
}
