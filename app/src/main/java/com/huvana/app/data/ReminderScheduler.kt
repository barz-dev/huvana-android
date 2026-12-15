package com.huvana.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Pengingat harian yang selalu aktif.
 *
 * Keandalan dijaga dua lapis:
 *  1. AlarmManager presisi (`setExactAndAllowWhileIdle`) — bunyi tepat waktu
 *     bahkan saat perangkat masuk Doze.
 *  2. WorkManager satu kali — cadangan kalau alarm dibatalkan OEM.
 *
 * Kedua jalur memakai kunci tanggal yang sama sehingga tidak ada notifikasi
 * ganda. Setelah berbunyi, jadwal besok otomatis dipasang lagi.
 */
object ReminderScheduler {

    fun schedule(context: Context, hour: Int, minute: Int) {
        enqueue(context, hour, minute, ExistingWorkPolicy.REPLACE)
    }

    fun ensureScheduled(context: Context, hour: Int, minute: Int) {
        enqueue(context, hour, minute, ExistingWorkPolicy.KEEP)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        val appContext = context.applicationContext
        val pending = alarmPendingIntent(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pending)
        pending.cancel()
    }

    /** Memasang alarm besok pada jam yang sama dan WorkManager cadangan. */
    private fun enqueue(context: Context, hour: Int, minute: Int, policy: ExistingWorkPolicy) {
        val appContext = context.applicationContext
        val now = System.currentTimeMillis()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
            set(Calendar.MINUTE, minute.coerceIn(0, 59))
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

        val pending = alarmPendingIntent(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pending)
            }
        }

        // Cadangan WorkManager: kalau alarm dimatikan OEM, jalur ini tetap jalan.
        val request = OneTimeWorkRequestBuilder<DailyReminderWorker>()
            .setInitialDelay((target - now).coerceAtLeast(1_000L), TimeUnit.MILLISECONDS)
            .addTag(WORK_NAME)
            .build()
        WorkManager.getInstance(appContext).enqueueUniqueWork(WORK_NAME, policy, request)
    }

    private fun alarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyReminderReceiver::class.java).apply {
            action = ACTION_DAILY_REMINDER
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private const val WORK_NAME = "huvana_daily_reminder"
    private const val ACTION_DAILY_REMINDER = "com.huvana.app.action.DAILY_REMINDER"
    private const val REQUEST_CODE = 45_101
}

/** Penerima alarm harian: beri notifikasi lalu pasang jadwal esok. */
class DailyReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        ReminderScheduler.ensureScheduled(appContext, prefs.reminderHour, prefs.reminderMinute)
        DailyReminderNotifier.notifyIfDue(appContext)
    }
}

/** Deduplikasi notifikasi harian: cukup satu per tanggal, dari jalur mana pun. */
object DailyReminderNotifier {
    private const val KEY_LAST_NOTIFIED_DATE = "daily_reminder_last_date"

    fun notifyIfDue(context: Context): Boolean {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date())
        val sharedPrefs = appContext.getSharedPreferences("huvana_prefs", Context.MODE_PRIVATE)
        if (sharedPrefs.getString(KEY_LAST_NOTIFIED_DATE, "") == today) return false
        val notified = NotificationCenter.notifyDaily(appContext)
        if (notified) {
            sharedPrefs.edit().putString(KEY_LAST_NOTIFIED_DATE, today).commit()
        }
        return notified
    }
}

class DailyReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val appContext = applicationContext
        val prefs = AppPreferences(appContext)
        // Pengingat harian selalu aktif: pasang ulang jadwal besok lalu beri
        // notifikasi bila tanggal hari ini belum diberi notifikasi.
        ReminderScheduler.ensureScheduled(appContext, prefs.reminderHour, prefs.reminderMinute)
        runCatching { DailyReminderNotifier.notifyIfDue(appContext) }
        return Result.success()
    }
}
