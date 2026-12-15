package com.huvana.app.data

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.huvana.app.MainActivity
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Pengingat "kangen": muncul saat pengguna lama tidak membuka Huvana.
 *
 * v0.4.0: fitur ini kini SELALU AKTIF (bawaan aplikasi, tidak bisa dimatikan).
 * Keandalan dijaga dua jalur yang saling mengisi dan memakai kunci bucket
 * yang sama sehingga tidak ada pesan ganda:
 *  1. AlarmManager presisi tiap 6 jam (`setExactAndAllowWhileIdle`).
 *  2. WorkManager periodik 6 jam sebagai cadangan.
 */
object InactivityReminder {

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<InactivityWorker>(6, TimeUnit.HOURS)
            .addTag(WORK_NAME)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        MissYouAlarm.schedule(context)
    }

    /**
     * Cek inaktivitas dan kirim notifikasi bila pengguna sudah masuk bucket
     * yang belum pernah diberi notifikasi. Aman dipanggil dari jalur mana pun.
     */
    fun checkAndNotify(context: Context): Boolean {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        if (prefs.lastOpenAt <= 0L) return false

        val hoursIdle = (System.currentTimeMillis() - prefs.lastOpenAt) / 3_600_000L
        val bucket = BUCKETS.lastOrNull { hoursIdle >= it.minHours } ?: return false
        if (prefs.lastMissYouKey() == bucket.key) return false
        if (NotificationCenter.access(appContext, NotificationCenter.MISS_YOU_CHANNEL_ID) !=
            NotificationAccess.GRANTED
        ) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false

        val dayIndex = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val message = bucket.lines[dayIndex % bucket.lines.size]

        val openApp = PendingIntent.getActivity(
            appContext,
            MISS_YOU_NOTIFICATION_ID,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(appContext, NotificationCenter.MISS_YOU_CHANNEL_ID)
            .setSmallIcon(com.huvana.app.R.drawable.ic_stat_huvana)
            .setContentTitle("Huvana")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()
        val sent = runCatching {
            NotificationManagerCompat.from(appContext).notify(MISS_YOU_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
        if (sent) prefs.markMissYouNotified(bucket.key)
        return sent
    }

    private const val WORK_NAME = "huvana_miss_you"
    private const val MISS_YOU_NOTIFICATION_ID = 41_004

    private data class Bucket(val key: String, val minHours: Long, val lines: List<String>)

    private val BUCKETS = listOf(
        Bucket(
            "12h", 12, listOf(
                "Psst... udah 12 jam gua diem di sini. Kompas kiblat aja lebih sering lu pegang daripada gua.",
                "12 jam nggak dibuka. Gua dan 114 surah sama-sama nunggu, kangen mana dulu?",
                "Bukan ngegas, tapi 12 jam tanpa tilawah itu lumayan lama juga, tahu nggak?"
            )
        ),
        Bucket(
            "1d", 24, listOf(
                "Hari ini lu belum buka gua sama sekali. Jujur, itu agak sakit hati.",
                "Satu hari tanpa kabar. Al-Fatihah cuma 7 ayat, lu pasti sanggup.",
                "Gua nggak marah lu absen sehari. Gua cuma kangen suara murottal lu."
            )
        ),
        Bucket(
            "2d", 48, listOf(
                "Dua hari, bro. Ayat-ayat gua mulai curiga lu punya aplikasi lain.",
                "48 jam lebih. Untung gua bukan mantan, cuma aplikasi.",
                "Dua hari hilang tanpa jejak. Al-Kahf masih nunggu di ayat 10."
            )
        ),
        Bucket(
            "3d", 72, listOf(
                "Tiga hari nggak murottal. Qarinya sampai tanya kabar ke gua.",
                "72 jam... gua udah sempat nge-chat doa-doa di folder lain, katanya kangen.",
                "Tiga hari. Jadwal salat lu masih setia nongol. Lu sendiri di mana?"
            )
        ),
        Bucket(
            "7d", 168, listOf(
                "Seminggu, bro. Gua udah hafal bentuk ikon gua di layar lu dari luar.",
                "7 hari 7 surat. Sesimpel itu tawarannya, serius.",
                "Seminggu gua nggak muncul di notifikasi lu. Ketemu yuk, sapaan dulu."
            )
        ),
        Bucket(
            "2w", 336, listOf(
                "Dua minggu. Tilawah tahunan, ya? Kangeeen.",
                "14 hari. Gua sampai mau bikin lagu soal kangen, tapi bingung nadanya.",
                "Dua minggu nganggur. Reciter gua udah nanya, \"masih dibuka nggak aplikasi ini?\""
            )
        )
    )
}

/**
 * Alarm presisi yang menyala tiap 6 jam untuk memeriksa inaktivitas.
 * Menyala di tengah Doze dan dipasang ulang otomatis setiap kali berbunyi.
 */
object MissYouAlarm {

    private const val ACTION_CHECK = "com.huvana.app.action.MISS_YOU_CHECK"
    private const val REQUEST_CODE = 45_102
    private const val INTERVAL_MS = 6L * 60L * 60L * 1000L

    fun schedule(context: Context) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val triggerAt = System.currentTimeMillis() + INTERVAL_MS
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(appContext))
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent(appContext))
            }
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val pending = pendingIntent(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pending)
        pending.cancel()
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MissYouAlarmReceiver::class.java).apply { action = ACTION_CHECK }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

class MissYouAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appContext = context.applicationContext
        MissYouAlarm.schedule(appContext)
        runCatching { InactivityReminder.checkAndNotify(appContext) }
    }
}

class InactivityWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { InactivityReminder.checkAndNotify(applicationContext) }
        return Result.success()
    }
}
