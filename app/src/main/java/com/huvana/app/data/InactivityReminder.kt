package com.huvana.app.data

import android.Manifest
import android.app.PendingIntent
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
 * Pesannya bergantung pada berapa lama aplikasi tidak dibuka (12 jam, 1 hari,
 * 2 hari, dst) dan berputar setiap hari supaya tidak berulang terus.
 */
object InactivityReminder {

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<InactivityWorker>(12, TimeUnit.HOURS)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private const val WORK_NAME = "huvana_miss_you"
}

class InactivityWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val prefs = AppPreferences(context)
        if (!prefs.missYouEnabled) return Result.success()
        if (prefs.lastOpenAt <= 0L) return Result.success()

        val hoursIdle = (System.currentTimeMillis() - prefs.lastOpenAt) / 3_600_000L
        val bucket = BUCKETS.lastOrNull { hoursIdle >= it.minHours } ?: return Result.success()
        if (prefs.lastMissYouKey() == bucket.key) return Result.success()
        if (NotificationCenter.access(context, NotificationCenter.MISS_YOU_CHANNEL_ID) !=
            NotificationAccess.GRANTED
        ) return Result.success()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val dayIndex = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        val message = bucket.lines[dayIndex % bucket.lines.size]

        val openApp = PendingIntent.getActivity(
            context,
            MISS_YOU_NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, NotificationCenter.MISS_YOU_CHANNEL_ID)
            .setSmallIcon(com.huvana.app.R.drawable.ic_stat_huvana)
            .setContentTitle("Huvana")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val sent = runCatching {
            NotificationManagerCompat.from(context).notify(MISS_YOU_NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
        if (sent) prefs.markMissYouNotified(bucket.key)
        return Result.success()
    }

    private data class Bucket(val key: String, val minHours: Long, val lines: List<String>)

    private companion object {
        const val MISS_YOU_NOTIFICATION_ID = 41_004

        val BUCKETS = listOf(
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
}
