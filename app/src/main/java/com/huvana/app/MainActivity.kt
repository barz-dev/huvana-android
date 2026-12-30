package com.huvana.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.AppUpdateWorker
import com.huvana.app.data.InactivityReminder
import com.huvana.app.data.NotificationCenter
import com.huvana.app.data.PrayerReminderScheduler
import com.huvana.app.data.QuranOfflineManager
import com.huvana.app.data.RamadanAlarmScheduler
import com.huvana.app.data.ReminderScheduler
import com.huvana.app.data.IslamicReminderScheduler
import com.huvana.app.ui.HuvanaApp
import com.huvana.app.widget.HuvanaWidgets

class MainActivity : ComponentActivity() {
    private val updateRequestKey = mutableIntStateOf(0)
    private val navRequestKey = mutableIntStateOf(0)
    private var firstStart = true
    private var stoppedAtElapsed = 0L
    private lateinit var preferences: AppPreferences
    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) AppUpdateWorker.runNow(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        consumeExtras(intent)
        preferences = AppPreferences(applicationContext)
        preferences.markOpenNow()
        InactivityReminder.ensureScheduled(this)
        NotificationCenter.createChannels(this)
        PrayerReminderScheduler.reschedule(this)
        // Alarm imsak & berbuka: otomatis hanya aktif di bulan Ramadan
        // (di luar Ramadan tidak ada alarm yang dijadwalkan sama sekali).
        RamadanAlarmScheduler.reschedule(this)
        RamadanAlarmScheduler.scheduleCountdownCheck(this)
        RamadanAlarmScheduler.checkCountdownNow(this)
        // Unduhan offline Al-Qur'an "invis": berjalan di latar belakang,
        // tanpa suara, tanpa notifikasi berisik — audio siap sebelum dibutuhkan.
        QuranOfflineManager.startAutoDownload(this)
        AppUpdateWorker.schedule(this)
        // Pengingat harian selalu aktif (bawaan aplikasi): jadwal dipasang
        // tanpa memandang flag lama.
        ReminderScheduler.ensureScheduled(
            this,
            preferences.reminderHour,
            preferences.reminderMinute
        )
        if (preferences.fridayReminderEnabled) IslamicReminderScheduler.scheduleFriday(this, preferences.fridayReminderHour, preferences.fridayReminderMinute)
        if (preferences.thursdayNightReminder) IslamicReminderScheduler.scheduleThursdayNight(this)
        if (preferences.islamicEventNotifications) {
            IslamicReminderScheduler.scheduleEvents(this)
            IslamicReminderScheduler.checkEventsNow(this)
        }
        enableEdgeToEdge()
        setContent {
            HuvanaApp(preferences, updateRequestKey.intValue, navRequestKey.intValue)
        }
    }

    override fun onStart() {
        super.onStart()
        preferences.markOpenNow()
        AppUpdateWorker.runNow(this)
        HuvanaWidgets.updateAll(this)
        requestNotificationPermissionOnce()
        if (firstStart) {
            firstStart = false
        } else if (stoppedAtElapsed > 0L &&
            SystemClock.elapsedRealtime() - stoppedAtElapsed >= UPDATE_REFRESH_AFTER_BACKGROUND_MS
        ) {
            updateRequestKey.intValue++
        }
    }

    override fun onStop() {
        stoppedAtElapsed = SystemClock.elapsedRealtime()
        HuvanaWidgets.updateAll(this)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeExtras(intent)
    }

    private fun consumeExtras(intent: Intent) {
        if (intent.getBooleanExtra(EXTRA_CHECK_UPDATE, false)) {
            updateRequestKey.intValue++
            intent.removeExtra(EXTRA_CHECK_UPDATE)
        }
        val route = intent.getStringExtra(EXTRA_NAV_ROUTE)
        if (!route.isNullOrBlank()) {
            pendingNavRoute = route
            navRequestKey.intValue++
            intent.removeExtra(EXTRA_NAV_ROUTE)
        }
    }

    private fun requestNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !preferences.notificationPermissionAsked &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            preferences.markNotificationPermissionAsked()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    companion object {
        const val EXTRA_CHECK_UPDATE = "check_update"
        const val EXTRA_NAV_ROUTE = "nav_route"
        /** Route navigasi yang dikirim widget (dibaca HuvanaApp). */
        var pendingNavRoute: String? = null
        private const val UPDATE_REFRESH_AFTER_BACKGROUND_MS = 5 * 60 * 1000L
    }
}
