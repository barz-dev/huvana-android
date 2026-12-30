package com.huvana.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.huvana.app.MainActivity
import com.huvana.app.R

enum class NotificationAccess {
    GRANTED,
    PERMISSION_MISSING,
    APP_BLOCKED,
    CHANNEL_BLOCKED
}

/**
 * Centralized notification channels, access diagnostics, and local tests.
 *
 * Semua channel pengingat memakai ID v2 dengan suara notifikasi default yang
 * diset eksplisit, sehingga tidak ada notifikasi Huvana yang keluar senyap.
 * Channel lama (v1) dihapus agar pengaturan suara baru benar-benar berlaku.
 */
object NotificationCenter {

    // Kanal v3: suara notifikasi khusus Huvana (chime sendiri, bukan bawaan
    // sistem) + pengaturan kanal baru. ID dinaikkan karena Android mengunci
    // pengaturan kanal setelah dibuat.
    const val REMINDER_CHANNEL_ID = "huvana_daily_reminder_v3"
    const val UPDATE_CHANNEL_ID = "huvana_app_updates_v3"
    const val FRIDAY_CHANNEL_ID = "huvana_friday_v3"
    const val EVENT_CHANNEL_ID = "huvana_islamic_events_v3"
    const val DOWNLOAD_CHANNEL_ID = "huvana_audio_downloads"
    const val PRAYER_CHANNEL_ID = "huvana_prayer_adhan_v2"
    const val ADHAN_ALARM_CHANNEL_ID = "huvana_adhan_alarm_v2"
    const val PRAYER_REMINDER_CHANNEL_ID = "huvana_prayer_reminders_v3"
    const val MISS_YOU_CHANNEL_ID = "huvana_miss_you_v3"
    const val RESULT_CHANNEL_ID = "huvana_results_v2"
    const val VIDEO_CHANNEL_ID = "huvana_video_render_v1"

    private val legacyChannelIds = listOf(
        "huvana_daily_reminder",
        "huvana_app_updates",
        "huvana_friday",
        "huvana_islamic_events",
        "huvana_prayer_reminders_v1",
        "huvana_miss_you",
        "huvana_daily_reminder_v2",
        "huvana_app_updates_v2",
        "huvana_friday_v2",
        "huvana_islamic_events_v2",
        "huvana_prayer_reminders_v2",
        "huvana_miss_you_v2",
        "huvana_results_v1",
        "huvana_prayer_adhan_v1",
        "huvana_adhan_alarm_v1"
    )

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        legacyChannelIds.forEach { runCatching { manager.deleteNotificationChannel(it) } }
        val defaultSound = defaultNotificationSound(context)
        val soundAttributes = notificationSoundAttributes()
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    "Pengingat Baca Al-Qur'an",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Pengingat harian untuk membaca Al-Qur'an"
                    setSound(defaultSound, soundAttributes)
                    enableVibration(true)
                },
                NotificationChannel(
                    UPDATE_CHANNEL_ID,
                    "Pembaruan Huvana",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Pemberitahuan saat versi Huvana terbaru tersedia"
                    setSound(defaultSound, soundAttributes)
                    enableVibration(true)
                },
                NotificationChannel(FRIDAY_CHANNEL_ID, "Hari Jumat", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "Pengingat khusus amalan hari Jumat"
                        setSound(defaultSound, soundAttributes)
                        enableVibration(true)
                    },
                NotificationChannel(EVENT_CHANNEL_ID, "Peristiwa Islam", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "Countdown dan pengingat peristiwa Islam"
                        setSound(defaultSound, soundAttributes)
                        enableVibration(true)
                    },
                NotificationChannel(DOWNLOAD_CHANNEL_ID, "Unduhan Audio", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Progres unduhan audio offline" },
                // Kanal adzan saat notifikasi biasa: suara adzan penuh lewat
                // STREAM ALARM (USAGE_ALARM) — ikut volume alarm, terdengar
                // besar, bukan dicampur volume notifikasi yang pelan.
                NotificationChannel(PRAYER_CHANNEL_ID, "Adzan Salat", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "Suara adzan saat waktu salat masuk"
                        setSound(adhanSound(context), adhanAudioAttributes())
                        enableVibration(true)
                        setBypassDnd(true)
                    },
                // Kanal alarm layar penuh: SENYAP karena suara diputar oleh
                // AdhanAlarmActivity lewat stream alarm.
                NotificationChannel(ADHAN_ALARM_CHANNEL_ID, "Alarm Adzan & Imsak Layar Penuh", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "Alarm adzan/imsak tampil penuh di layar kunci — matikan lewat notifikasi atau geser ke atas"
                        setSound(null, null)
                        enableVibration(true)
                        enableLights(true)
                        setBypassDnd(true)
                        lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    },
                NotificationChannel(
                    PRAYER_REMINDER_CHANNEL_ID,
                    "Pengingat Salat",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Pengingat sebelum waktu salat masuk"
                    setSound(defaultSound, soundAttributes)
                    enableVibration(true)
                },
                NotificationChannel(
                    MISS_YOU_CHANNEL_ID,
                    "Pengingat Kangen",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Pesan hangat saat Huvana lama tidak dibuka"
                    setSound(defaultSound, soundAttributes)
                    enableVibration(true)
                },
                NotificationChannel(
                    RESULT_CHANNEL_ID,
                    "Hasil & Penyelesaian",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Kabar hasil proses: video lirik selesai, backup tersimpan, dan lainnya"
                    setSound(defaultSound, soundAttributes)
                    enableVibration(true)
                },
                NotificationChannel(
                    VIDEO_CHANNEL_ID,
                    "Proses Video Lirik",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Progres pembuatan video lirik murottal"
                }
            )
        )
    }

    /** Suara khusus Huvana — chime lembut yang dibundel di aplikasi. */
    private fun defaultNotificationSound(context: Context): Uri =
        runCatching {
            Uri.parse("android.resource://${context.packageName}/${R.raw.huvana_chime}")
        }.getOrDefault(Settings.System.DEFAULT_NOTIFICATION_URI)

    private fun notificationSoundAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

    fun access(context: Context, channelId: String = REMINDER_CHANNEL_ID): NotificationAccess {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return NotificationAccess.PERMISSION_MISSING
        }
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            return NotificationAccess.APP_BLOCKED
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (manager.getNotificationChannel(channelId)?.importance == NotificationManager.IMPORTANCE_NONE) {
                return NotificationAccess.CHANNEL_BLOCKED
            }
        }
        return NotificationAccess.GRANTED
    }

    fun openSettings(context: Context, channelId: String = REMINDER_CHANNEL_ID) {
        val appDetails = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            android.net.Uri.parse("package:${context.packageName}")
        )
        val currentAccess = access(context, channelId)
        val preferred = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            currentAccess == NotificationAccess.CHANNEL_BLOCKED
        ) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, channelId)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        } else {
            appDetails
        }
        val opened = runCatching {
            context.startActivity(preferred.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!opened) {
            runCatching { context.startActivity(appDetails.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun openAppPendingIntent(context: Context, requestCode: Int, route: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!route.isNullOrBlank()) putExtra(MainActivity.EXTRA_NAV_ROUTE, route)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun notifyDaily(context: Context, test: Boolean = false): Boolean {
        createChannels(context)
        if (access(context, REMINDER_CHANNEL_ID) != NotificationAccess.GRANTED) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val body = if (test) {
            "Notifikasi Huvana berfungsi. Pengingat harian siap digunakan."
        } else {
            "Luangkan waktu sejenak untuk tilawah hari ini. Sedikit demi sedikit, istiqamah lebih baik."
        }
        val notification = NotificationCompat.Builder(context, REMINDER_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(if (test) "Uji notifikasi Huvana" else "Waktunya membaca Al-Qur'an")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openAppPendingIntent(context, if (test) TEST_NOTIFICATION_ID else REMINDER_NOTIFICATION_ID))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()
        return runCatching {
            manager.notify(if (test) TEST_NOTIFICATION_ID else REMINDER_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun notifyUpdate(context: Context, tag: String, title: String): Boolean {
        createChannels(context)
        if (access(context, UPDATE_CHANNEL_ID) != NotificationAccess.GRANTED) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val intent = Intent(context, MainActivity::class.java).apply {
            putExtra(MainActivity.EXTRA_CHECK_UPDATE, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openApp = PendingIntent.getActivity(
            context,
            tag.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, UPDATE_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle("Pembaruan $tag tersedia")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText(title))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return runCatching {
            manager.notify(UPDATE_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }

    fun notifyFriday(context: Context): Boolean = notifySimple(
        context, FRIDAY_CHANNEL_ID, 41_010, "Hari Jumat",
        "Jangan lupa membaca Surah Al-Kahf, memperbanyak selawat, doa, dan istigfar."
    )

    fun notifyIslamicEvent(context: Context, title: String, text: String, id: Int): Boolean =
        notifySimple(context, EVENT_CHANNEL_ID, 42_000 + (id and 0x7ff), title, text)

    fun notifyPrayer(
        context: Context,
        prayer: Prayer,
        timeLabel: String,
        cityName: String,
        minutesBefore: Int
    ): Boolean {
        createChannels(context)
        val prefs = AppPreferences(context.applicationContext)
        if (minutesBefore == 0 && (!prefs.adhanEnabled ||
            (prayer == Prayer.FAJR && !prefs.fajrAdhanEnabled))) return false
        if (minutesBefore == 0 && prefs.adhanAlarmEnabled && canUseFullScreenIntent(context)) {
            return notifyAdhanAlarm(context, prayer, timeLabel, cityName)
        }
        val channelId = if (minutesBefore > 0) PRAYER_REMINDER_CHANNEL_ID else PRAYER_CHANNEL_ID
        if (access(context, channelId) != NotificationAccess.GRANTED) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val title = if (minutesBefore > 0) {
            "${prayer.label} ${minutesBefore} menit lagi"
        } else {
            "Waktu ${prayer.label} telah masuk"
        }
        val text = if (minutesBefore > 0) {
            "$cityName · ${prayer.label} pukul $timeLabel. Siapkan waktu untuk salat."
        } else {
            "$cityName · ${prayer.label} pukul $timeLabel. Semoga salat kita diterima."
        }
        val pending = openAppPendingIntent(context, 44_000 + prayer.ordinal)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && minutesBefore == 0) {
                    setSound(adhanSound(context))
                }
            }
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(44_000 + prayer.ordinal, notification)
            true
        }.getOrDefault(false)
    }

    /** Apakah aplikasi boleh menembakkan full-screen intent (Android 14+). */
    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        return runCatching { manager.canUseFullScreenIntent() }.getOrDefault(false)
    }

    fun openFullScreenIntentSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(android.net.Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    /**
     * Alarm adzan layar penuh: notifikasi membawa full-screen intent yang
     * langsung membuka AdhanAlarmActivity di atas layar kunci. Saat layar
     * terbuka dan tidak terkunci, muncul sebagai heads-up biasa. Dapat
     * dimatikan langsung dari tombol "Matikan" di notifikasi.
     */
    private fun notifyAdhanAlarm(
        context: Context,
        prayer: Prayer,
        timeLabel: String,
        cityName: String
    ): Boolean {
        val alarmIntent = Intent(context, AdhanAlarmActivity::class.java).apply {
            putExtra(AdhanAlarmActivity.EXTRA_PRAYER_LABEL, prayer.label)
            putExtra(AdhanAlarmActivity.EXTRA_CITY, cityName)
            putExtra(AdhanAlarmActivity.EXTRA_TIME_LABEL, timeLabel)
            putExtra(AdhanAlarmActivity.EXTRA_KIND, "adhan")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val fullScreen = PendingIntent.getActivity(
            context,
            44_500 + prayer.ordinal,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return alarmNotification(
            context = context,
            title = "Waktu ${prayer.label} telah masuk",
            text = "$cityName · ${prayer.label} pukul $timeLabel. Alarm adzan berbunyi — matikan dari notifikasi ini.",
            fullScreen = fullScreen,
            notificationId = 44_500 + prayer.ordinal
        )
    }

    /**
     * Notifikasi alarm Ramadan (imsak / berbuka) dengan layar alarm penuh +
     * tombol Matikan di notifikasi — perilaku persis alarm jam weker.
     */
    fun notifyRamadanAlarm(
        context: Context,
        kind: String,
        title: String,
        text: String,
        startAlarm: Boolean
    ): Boolean {
        createChannels(context)
        val alarmIntent = Intent(context, AdhanAlarmActivity::class.java).apply {
            putExtra(AdhanAlarmActivity.EXTRA_PRAYER_LABEL, if (kind == "imsak") "Imsak" else "Berbuka")
            putExtra(AdhanAlarmActivity.EXTRA_CITY, "")
            putExtra(AdhanAlarmActivity.EXTRA_TIME_LABEL, "")
            putExtra(AdhanAlarmActivity.EXTRA_KIND, kind)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val fullScreen = PendingIntent.getActivity(
            context,
            46_500 + if (kind == "imsak") 1 else 2,
            alarmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return alarmNotification(
            context = context,
            title = title,
            text = text,
            fullScreen = fullScreen,
            notificationId = 46_500 + if (kind == "imsak") 1 else 2
        )
    }

    /** Notifikasi alarm dengan aksi MATIKAN + full-screen intent. */
    private fun alarmNotification(
        context: Context,
        title: String,
        text: String,
        fullScreen: PendingIntent,
        notificationId: Int
    ): Boolean {
        if (access(context, ADHAN_ALARM_CHANNEL_ID) != NotificationAccess.GRANTED) return false
        val stop = PendingIntent.getBroadcast(
            context,
            notificationId,
            Intent(context, StopAlarmReceiver::class.java)
                .apply { action = AdhanAlarmActivity.ACTION_STOP_ALARM },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, ADHAN_ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(fullScreen, true)
            .setContentIntent(fullScreen)
            .setOngoing(true)
            .addAction(R.drawable.ic_close, "Matikan", stop)
            .setDeleteIntent(stop)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    /** Batalkan semua notifikasi alarm yang mungkin masih tertampil. */
    fun cancelAlarmNotifications(context: Context) {
        val nm = NotificationManagerCompat.from(context)
        (0..5).forEach { nm.cancel(44_500 + it) }
        nm.cancel(46_501)
        nm.cancel(46_502)
    }

    private fun adhanSound(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.adhan}")

    /** Adzan lewat stream ALARM — volume alarm, terdengar besar seperti alarm. */
    private fun adhanAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

    fun notifyDownload(context: Context, title: String, progress: Int, done: Boolean = false): Boolean {
        createChannels(context)
        if (access(context, DOWNLOAD_CHANNEL_ID) != NotificationAccess.GRANTED) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val notification = NotificationCompat.Builder(context, DOWNLOAD_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_huvana).setContentTitle(title)
            .setContentText(if (done) "Tersedia untuk didengar offline" else "Mengunduh… $progress%")
            .setOnlyAlertOnce(true).setOngoing(!done).setAutoCancel(done)
            .setProgress(100, progress.coerceIn(0, 100), false).build()
        return runCatching { NotificationManagerCompat.from(context).notify(43_001, notification); true }.getOrDefault(false)
    }

    /**
     * Kabar hasil proses (video lirik selesai, backup selesai, dll).
     * Selalu berbunyi lewat channel [RESULT_CHANNEL_ID].
     */
    fun notifyResult(
        context: Context,
        title: String,
        text: String,
        openRoute: String? = null,
        requestCode: Int = RESULT_NOTIFICATION_ID
    ): Boolean {
        createChannels(context)
        if (access(context, RESULT_CHANNEL_ID) != NotificationAccess.GRANTED) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val notification = NotificationCompat.Builder(context, RESULT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent(context, requestCode, openRoute))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
            true
        }.getOrDefault(false)
    }

    /** Notifikasi progres pembuatan video lirik (dipakai sebagai notifikasi foreground). */
    fun notifyVideoProgress(
        context: Context,
        title: String,
        stage: String,
        progress: Int,
        cancelPendingIntent: PendingIntent
    ): android.app.Notification {
        createChannels(context)
        return NotificationCompat.Builder(context, VIDEO_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(title)
            .setContentText(stage)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progress.coerceIn(0, 100), progress < 0)
            .addAction(R.drawable.ic_close, "Batalkan", cancelPendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun notifySimple(context: Context, channel: String, id: Int, title: String, text: String): Boolean {
        createChannels(context)
        if (access(context, channel) != NotificationAccess.GRANTED) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val n = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openAppPendingIntent(context, id))
            .setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL).build()
        return runCatching { NotificationManagerCompat.from(context).notify(id, n); true }.getOrDefault(false)
    }

    private const val REMINDER_NOTIFICATION_ID = 41_001
    private const val TEST_NOTIFICATION_ID = 41_002
    private const val UPDATE_NOTIFICATION_ID = 41_003
    private const val RESULT_NOTIFICATION_ID = 41_005
}
