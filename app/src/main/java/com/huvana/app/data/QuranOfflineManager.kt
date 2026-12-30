package com.huvana.app.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.huvana.app.model.SurahMeta
import java.io.File

/**
 * "Invisible" unduhan offline Al-Qur'an.
 *
 * Saat aplikasi dibuka (dan juga lewat jadwal harian), antrian lengkap 114
 * surah audio diayat-ayat masuk ke WorkManager sebagai rantai panjang yang
 * bekerja di latar belakang: tanpa suara, tanpa notifikasi berisik, dan
 * terus berlanjut walau aplikasi ditutup. Audio yang sudah tersimpan tidak
 * diunduh ulang, jadi ketika pengguna membuka surah mana pun nanti, murottal
 * langsung siap offline.
 *
 * Default: hanya lewat Wi-Fi (hemat kuota) — bisa dimatikan dari Pengaturan.
 */
object QuranOfflineManager {

    const val WORK_NAME = "huvana_quran_offline_full"
    private const val DEFAULT_RECITER = 1 // Al-Afasy per ayat (verses.quran.com)

    /** Daftar 114 surah dari aset lokal (tidak perlu internet). */
    fun allSurahs(context: Context): List<SurahMeta> =
        runCatching {
            val json = context.assets.open("surahs.json").bufferedReader().use { it.readText() }
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SurahMeta(
                    number = o.getInt("number"),
                    nameArabic = o.getString("name"),
                    latinName = o.getString("latin"),
                    translation = o.optString("translation", ""),
                    place = o.optString("place", ""),
                    ayahCount = o.getInt("ayahCount"),
                    bismillah = o.optBoolean("bismillah", false),
                    pageStart = o.optInt("pageStart", 1),
                    pageEnd = o.optInt("pageEnd", 1)
                )
            }
        }.getOrDefault(emptyList())

    /** Mulai (atau lanjut) antrean unduhan lengkap. Aman dipanggil berulang. */
    fun startAutoDownload(context: Context) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        if (!prefs.quranOfflineAuto) return
        val surahs = allSurahs(appContext)
        if (surahs.isEmpty()) return
        val remaining = surahs.filter {
            !SurahAudioPlayer.isSurahDownloaded(appContext, it.number, DEFAULT_RECITER, it.ayahCount)
        }
        if (remaining.isEmpty()) {
            prefs.quranOfflineProgress = 100
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(
                if (prefs.quranOfflineWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            )
            .build()
        val workManager = WorkManager.getInstance(appContext)
        // Satu antrian unik: sudah berjalan -> jangan dobel; selesai/di-batal -> mulai lagi.
        val existing = workManager.getWorkInfosForUniqueWork(WORK_NAME).get()
        if (existing.any { !it.state.isFinished }) return

        val requests = remaining.sortedBy { it.number }.map { s ->
            OneTimeWorkRequestBuilder<AudioDownloadWorker>()
                .setConstraints(constraints)
                .setInputData(
                    workDataOf(
                        AudioDownloadWorker.KEY_SURAH to s.number,
                        AudioDownloadWorker.KEY_NAME to s.latinName,
                        AudioDownloadWorker.KEY_COUNT to s.ayahCount,
                        AudioDownloadWorker.KEY_RECITER to DEFAULT_RECITER,
                        AudioDownloadWorker.KEY_SILENT to true
                    )
                )
                .build()
        }
        workManager.beginUniqueWork(
            WORK_NAME, ExistingWorkPolicy.KEEP, requests
        ).enqueue()
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
    }

    fun retryNow(context: Context) {
        val appContext = context.applicationContext
        WorkManager.getInstance(appContext).cancelUniqueWork(WORK_NAME)
        startAutoDownload(appContext)
    }

    /** Jumlah surah yang lengkap tersimpan offline (marker lengkap di disk). */
    fun downloadedSurahCount(context: Context, reciter: Int = DEFAULT_RECITER): Int {
        val dir = SurahAudioPlayer.audioDir(context)
        var count = 0
        allSurahs(context).forEach { s ->
            if (SurahAudioPlayer.isSurahDownloaded(context, s.number, reciter, s.ayahCount)) count++
        }
        return count
    }

    fun progressPercent(context: Context): Int {
        val count = downloadedSurahCount(context)
        return (count * 100 / 114)
    }

    fun storageBytes(context: Context): Long {
        val dir = SurahAudioPlayer.audioDir(context)
        var bytes = 0L
        dir.listFiles()?.forEach { if (it.isFile) bytes += it.length() }
        return bytes
    }

    fun clearAll(context: Context) {
        val appContext = context.applicationContext
        cancelAll(appContext)
        val dir = SurahAudioPlayer.audioDir(appContext)
        dir.listFiles()?.forEach { it.delete() }
    }

    fun usageLabel(bytes: Long): String = when {
        bytes >= 1 shl 30 -> "%.1f GB".format(bytes / 1073741824.0)
        bytes >= 1 shl 20 -> "%.0f MB".format(bytes / 1048576.0)
        bytes >= 1 shl 10 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}
