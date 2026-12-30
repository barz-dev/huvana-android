package com.huvana.app.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.ListenableWorker
import java.util.concurrent.TimeUnit

/**
 * Alarm imsak & berbuka — HANYA aktif selama bulan Ramadan.
 *
 * Gating Ramadan dilakukan dua lapis supaya bug "alarm imsak nyala di luar
 * bulan puasa" tidak bisa terulang:
 *  1. Saat penjadwalan: bila hari ini bukan Ramadan, alarm dibatalkan total.
 *  2. Saat alarm meledak: penerima memeriksa ulang tanggal Hijriah sebelum
 *     membunyikan apa pun, lalu merapikan jadwal berikutnya.
 *
 * Imsak = Subuh dikurangi 10 menit (kebiasaan di Indonesia). Berbuka = Magrib.
 */
object RamadanAlarmScheduler {

    const val ACTION_RAMADAN_ALARM = "com.huvana.app.action.RAMADAN_ALARM"
    const val KIND_IMSAK = "imsak"
    const val KIND_IFTAR = "iftar"

    private const val REQUEST_CODE = 46_201
    private const val EXTRA_KIND = "kind"

    private fun prefs(context: Context) = AppPreferences(context.applicationContext)

    fun isRamadanNow(context: Context): Boolean =
        IslamicCalendar.today(prefs(context).hijriAdjustment).month == 9

    /** Hari menuju 1 Ramadan berikutnya (0 bila hari ini awal Ramadan). */
    fun daysToRamadan(context: Context): Long? =
        IslamicCalendar.upcoming(prefs(context).hijriAdjustment, 20)
            .firstOrNull { it.event.id == "ramadan" }
            ?.let { up ->
                TimeUnit.MILLISECONDS.toDays(
                    (up.targetMillis - System.currentTimeMillis()).coerceAtLeast(0L)
                )
            }

    data class Candidate(
        val kind: String,
        val triggerAt: Long,
        val label: String
    )

    fun reschedule(context: Context) {
        val appContext = context.applicationContext
        val prefs = prefs(appContext)
        cancel(appContext)

        // Lapis pertama: bukan Ramadan -> tidak ada alarm sama sekali.
        if (!isRamadanNow(appContext)) return
        if (!prefs.ramadanImsakEnabled && !prefs.ramadanIftarEnabled) return

        val city = PrayerCities.byId(prefs.prayerCityId)
        val method = runCatching { PrayerMethod.valueOf(prefs.prayerMethod) }
            .getOrDefault(PrayerMethod.KEMENAG)
        val now = System.currentTimeMillis()
        val imsakMs = TimeUnit.MINUTES.toMillis(10)

        val candidates = ArrayList<Candidate>()
        for (dayOffset in 0..2) {
            val schedule = PrayerTimes.schedule(
                city = city,
                method = method,
                asrHanafi = prefs.prayerAsrHanafi,
                now = now + TimeUnit.DAYS.toMillis(dayOffset.toLong())
            )
            if (prefs.ramadanImsakEnabled) {
                schedule.times.firstOrNull { it.prayer == Prayer.FAJR }?.let { fajr ->
                    val trigger = fajr.millis - imsakMs
                    if (trigger > now + 10_000L) {
                        candidates += Candidate(
                            KIND_IMSAK,
                            trigger,
                            PrayerTimes.formatClock(trigger, city.timeZoneId)
                        )
                    }
                }
            }
            if (prefs.ramadanIftarEnabled) {
                schedule.times.firstOrNull { it.prayer == Prayer.MAGHRIB }?.let { maghrib ->
                    if (maghrib.millis > now + 10_000L) {
                        candidates += Candidate(
                            KIND_IFTAR,
                            maghrib.millis,
                            PrayerTimes.formatClock(maghrib.millis, city.timeZoneId)
                        )
                    }
                }
            }
        }

        val next = candidates.minByOrNull { it.triggerAt } ?: return
        val pending = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, RamadanAlarmReceiver::class.java).apply {
                action = ACTION_RAMADAN_ALARM
                putExtra(EXTRA_KIND, next.kind)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, next.triggerAt, pending
                )
            } else {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, next.triggerAt, pending
                )
            }
        }
    }

    fun cancel(context: Context) {
        val appContext = context.applicationContext
        val pending = PendingIntent.getBroadcast(
            appContext,
            REQUEST_CODE,
            Intent(appContext, RamadanAlarmReceiver::class.java).apply { action = ACTION_RAMADAN_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        alarmManager.cancel(pending)
        pending.cancel()
    }

    /** Cek harian hitung mundur Ramadan (dipanggil saat aplikasi dibuka + chain worker). */
    fun scheduleCountdownCheck(context: Context) {
        val appContext = context.applicationContext
        val now = java.util.Calendar.getInstance()
        val target = (now.clone() as java.util.Calendar).apply {
            add(java.util.Calendar.DAY_OF_YEAR, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 8)
            set(java.util.Calendar.MINUTE, 30)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        androidx.work.WorkManager.getInstance(appContext).enqueueUniqueWork(
            "huvana_ramadan_countdown",
            androidx.work.ExistingWorkPolicy.REPLACE,
            androidx.work.OneTimeWorkRequestBuilder<RamadanCountdownWorker>()
                .setInitialDelay(
                    (target.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L),
                    TimeUnit.MILLISECONDS
                )
                .build()
        )
    }

    fun checkCountdownNow(context: Context) {
        val appContext = context.applicationContext
        androidx.work.WorkManager.getInstance(appContext).enqueueUniqueWork(
            "huvana_ramadan_countdown_now",
            androidx.work.ExistingWorkPolicy.KEEP,
            androidx.work.OneTimeWorkRequestBuilder<RamadanCountdownWorker>().build()
        )
    }
}

class RamadanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RamadanAlarmScheduler.ACTION_RAMADAN_ALARM) return
        val prefs = AppPreferences(context.applicationContext)

        // Lapis kedua: alarm meledak, tapi hari ini bukan Ramadan -> abaikan.
        val hijri = IslamicCalendar.today(prefs.hijriAdjustment)
        if (hijri.month != 9) {
            RamadanAlarmScheduler.reschedule(context)
            return
        }

        val kind = intent.getStringExtra("kind") ?: RamadanAlarmScheduler.KIND_IMSAK
        val city = PrayerCities.byId(prefs.prayerCityId)
        val cityName = "${city.name}, ${city.province}"

        if (kind == RamadanAlarmScheduler.KIND_IFTAR && prefs.ramadanIftarEnabled) {
            // Berbuka: bel hangat + notifikasi doa berbuka.
            NotificationCenter.notifyRamadanAlarm(
                context = context,
                kind = RamadanAlarmScheduler.KIND_IFTAR,
                title = "Waktunya berbuka",
                text = "$cityName · Maghrib telah masuk. Makan dan minumlah sampai puas — jangan tergesa-gesa.",
                startAlarm = prefs.ramadanAlarmScreenEnabled
            )
        } else if (kind == RamadanAlarmScheduler.KIND_IMSAK && prefs.ramadanImsakEnabled) {
            NotificationCenter.notifyRamadanAlarm(
                context = context,
                kind = RamadanAlarmScheduler.KIND_IMSAK,
                title = "Waktunya imsak",
                text = "$cityName · 10 menit sebelum Subuh. Selesaikan makan, lalu niatkan puasa.",
                startAlarm = prefs.ramadanAlarmScreenEnabled
            )
        }

        if (prefs.ramadanImsakEnabled || prefs.ramadanIftarEnabled) {
            RamadanAlarmScheduler.reschedule(context)
        }
    }
}

class RamadanCountdownWorker(
    context: Context,
    params: androidx.work.WorkerParameters
) : androidx.work.CoroutineWorker(context, params) {
    override suspend fun doWork(): ListenableWorker.Result {
        val appContext = applicationContext
        val prefs = AppPreferences(appContext)
        if (prefs.ramadanCountdownEnabled) {
            val sent = appContext.getSharedPreferences("huvana_ramadan_sent", Context.MODE_PRIVATE)
            val days = RamadanAlarmScheduler.daysToRamadan(appContext)
            if (days != null && days in 0..30 && !RamadanAlarmScheduler.isRamadanNow(appContext)) {
                val key = "countdown_$days"
                if (!sent.getBoolean(key, false)) {
                    val text = when (days) {
                        0L -> "Bulan puasa mulai hari ini. Tahun baru Hijriah Ramadan — selamat menunaikan ibadah!"
                        1L -> "Bulan puasa mulai BESOK. Siapkan hati, jadwal salat, dan tujuan-tujuan Ramadan."
                        else -> "Ramadan tinggal $days hari lagi. Mulai kumpulkan amalan: salat, tilawah, sedekah, dan puasa sunah."
                    }
                    if (NotificationCenter.notifyIslamicEvent(
                            appContext, "Awal Ramadan", text, 45_100
                        )
                    ) sent.edit().putBoolean(key, true).apply()
                }
            }
        }
        RamadanAlarmScheduler.scheduleCountdownCheck(appContext)
        return ListenableWorker.Result.success()
    }
}
