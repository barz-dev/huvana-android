package com.huvana.app.data

import android.content.Context
import android.os.Build
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Perekam galat (crash) di dalam aplikasi.
 *
 * Ketika aplikasi mati mendadak, jejak error ditulis ke penyimpanan internal
 * sebelum proses benar-benar berhenti. Pengguna bisa membuka Pengaturan →
 * "Laporkan masalah" untuk menyalin atau membagikan laporan ke developer,
 * sehingga FC seperti pada video lirik bisa didiagnosis tanpa logcat.
 */
object CrashGuard {

    private const val FILE_NAME = "last_crash.json"
    private const val MAX_TRACE_CHARS = 12_000

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching { record(appContext, thread, throwable) }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun record(context: Context, thread: Thread, throwable: Throwable) {
        val dir = File(context.filesDir, "crash").apply { mkdirs() }
        val file = File(dir, FILE_NAME)
        val trace = throwable.stackTraceToString().take(MAX_TRACE_CHARS)
        val payload = JSONObject()
            .put("timeMs", System.currentTimeMillis())
            .put("thread", thread.name)
            .put("appVersion", BuildInfo.versionName(context))
            .put("versionCode", BuildInfo.versionCode(context))
            .put("android", Build.VERSION.SDK_INT)
            .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
            .put("type", throwable.javaClass.name)
            .put("message", throwable.message.orEmpty())
            .put("trace", trace)
        val tmp = File(file.absolutePath + ".tmp")
        tmp.writeText(payload.toString(2))
        if (!tmp.renameTo(file)) {
            tmp.copyTo(file, overwrite = true)
            tmp.delete()
        }
    }

    fun hasCrash(context: Context): Boolean = crashFile(context).exists()

    fun report(context: Context): String? {
        val file = crashFile(context)
        if (!file.exists()) return null
        return runCatching {
            val o = JSONObject(file.readText())
            val time = SimpleDateFormat("d MMM yyyy HH:mm", Locale.getDefault())
                .format(Date(o.optLong("timeMs")))
            buildString {
                appendLine("Laporan masalah Huvana")
                appendLine("Waktu: $time")
                appendLine("Versi aplikasi: ${o.optString("appVersion")} (build ${o.optInt("versionCode")})")
                appendLine("Android: API ${o.optInt("android")}")
                appendLine("Perangkat: ${o.optString("device")}")
                appendLine("Thread: ${o.optString("thread")}")
                appendLine("Error: ${o.optString("type")}: ${o.optString("message")}")
                appendLine()
                append(o.optString("trace"))
            }
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { crashFile(context).delete() }
    }

    private fun crashFile(context: Context) = File(File(context.filesDir, "crash"), FILE_NAME)
}

/** Info versi aplikasi (dipakai juga untuk laporan masalah). */
object BuildInfo {
    fun versionName(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    } catch (_: Throwable) {
        ""
    }

    fun versionCode(context: Context): Long = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    } catch (_: Throwable) {
        0L
    }
}
