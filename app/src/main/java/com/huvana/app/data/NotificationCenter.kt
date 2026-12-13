package com.huvana.app.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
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

/** Centralized notification channels, access diagnostics, and local tests. */
object NotificationCenter {

    const val REMINDER_CHANNEL_ID = "huvana_daily_reminder"
    const val UPDATE_CHANNEL_ID = "huvana_app_updates"
    const val FRIDAY_CHANNEL_ID = "huvana_friday"
    const val EVENT_CHANNEL_ID = "huvana_islamic_events"
    const val DOWNLOAD_CHANNEL_ID = "huvana_audio_downloads"
    const val PRAYER_CHANNEL_ID = "huvana_prayer_adhan_v1"
    const val PRAYER_REMINDER_CHANNEL_ID = "huvana_prayer_reminders_v1"
    const val MISS_YOU_CHANNEL_ID = "huvana_miss_you"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    REMINDER_CHANNEL_ID,
                    "Pengingat Baca Al-Qur'an",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Pengingat harian untuk membaca Al-Qur'an" },
                NotificationChannel(
                    UPDATE_CHANNEL_ID,
                    "Pembaruan Huvana",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Pemberitahuan saat versi Huvana terbaru tersedia" },
                NotificationChannel(FRIDAY_CHANNEL_ID, "Hari Jumat", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Pengingat khusus amalan hari Jumat" },
                NotificationChannel(EVENT_CHANNEL_ID, "Peristiwa Islam", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Countdown dan pengingat peristiwa Islam" },
                NotificationChannel(DOWNLOAD_CHANNEL_ID, "Unduhan Audio", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Progres unduhan audio offline" },
                NotificationChannel(PRAYER_CHANNEL_ID, "Adzan Salat", NotificationManager.IMPORTANCE_HIGH)
                    .apply {
                        description = "Suara adzan saat waktu salat masuk"
                        setSound(adhanSound(context), adhanAudioAttributes())
                    },
                NotificationChannel(
                    PRAYER_REMINDER_CHANNEL_ID,
                    "Pengingat Salat",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Pengingat sebelum waktu salat masuk" },
                NotificationChannel(
                    MISS_YOU_CHANNEL_ID,
                    "Pengingat Kangen",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Pesan hangat saat Huvana lama tidak dibuka" }
            )
        )
    }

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

    fun notifyDaily(context: Context, test: Boolean = false): Boolean {
        createChannels(context)
        if (access(context, REMINDER_CHANNEL_ID) != NotificationAccess.GRANTED) return false
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val openApp = PendingIntent.getActivity(
            context,
            if (test) TEST_NOTIFICATION_ID else REMINDER_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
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
        val openApp = PendingIntent.getActivity(
            context,
            tag.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                putExtra(MainActivity.EXTRA_CHECK_UPDATE, true)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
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
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            44_000 + prayer.ordinal,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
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

    private fun adhanSound(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.adhan}")

    private fun adhanAudioAttributes(): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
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

    private fun notifySimple(context: Context, channel: String, id: Int, title: String, text: String): Boolean {
        createChannels(context)
        if (access(context, channel) != NotificationAccess.GRANTED) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val pi = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, channel).setSmallIcon(R.drawable.ic_stat_huvana)
            .setContentTitle(title).setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi).setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_DEFAULT).build()
        return runCatching { NotificationManagerCompat.from(context).notify(id, n); true }.getOrDefault(false)
    }

    private const val REMINDER_NOTIFICATION_ID = 41_001
    private const val TEST_NOTIFICATION_ID = 41_002
    private const val UPDATE_NOTIFICATION_ID = 41_003
}
