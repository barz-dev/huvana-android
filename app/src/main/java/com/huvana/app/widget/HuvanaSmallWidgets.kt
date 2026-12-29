package com.huvana.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.DailyContent
import com.huvana.app.data.IslamicCalendar
import com.huvana.app.data.KhatamPlanner
import com.huvana.app.data.PrayerCities
import com.huvana.app.data.PrayerMethod
import com.huvana.app.data.PrayerTimes
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Tujuh widget kecil Huvana. Semua memakai layout generik
 * (label - judul - subjudul - progres - timer - footer) kecuali widget
 * pintasan yang punya layout tombol sendiri.
 */
private fun trimForWidget(text: String, max: Int): String {
    val t = text.trim()
    if (t.length <= max) return t
    val cut = t.take(max)
    val lastSpace = cut.lastIndexOf(' ')
    return (if (lastSpace > max / 2) cut.take(lastSpace) else cut) + "..."
}

/**
 * Terapkan palet gaya visual ke layout generik (dipakai 6 widget kecil).
 */
private fun applyGenericPalette(context: Context, views: RemoteViews) {
    val palette = WidgetPalette.paletteFor(context)
    views.setInt(R.id.widget_generic_root, "setBackgroundResource", palette.bgRes)
    views.setTextColor(R.id.widget_generic_title, palette.text)
    views.setTextColor(R.id.widget_generic_chronometer, palette.text)
    views.setTextColor(R.id.widget_generic_label, palette.muted)
    views.setTextColor(R.id.widget_generic_subtitle, palette.muted)
    views.setTextColor(R.id.widget_generic_footer, palette.muted)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
        views.setColorStateList(
            R.id.widget_generic_root,
            "setBackgroundTintList",
            android.content.res.ColorStateList.valueOf(palette.surface)
        )
        runCatching {
            views.setColorStateList(
                R.id.widget_generic_progress,
                "setProgressTintList",
                android.content.res.ColorStateList.valueOf(palette.accent)
            )
            views.setColorStateList(
                R.id.widget_generic_progress,
                "setProgressBackgroundTintList",
                android.content.res.ColorStateList.valueOf(palette.divider)
            )
        }
    }
}

/** 1. Waktu salat berikutnya + hitung mundur hidup. */
class WidgetWaktuSholat : HuvanaBaseWidget() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        manager.updateAppWidget(appWidgetIds, buildViews(context))
        schedulePrayerRefresh(context)
    }

    override fun onEnabled(context: Context) = schedulePrayerRefresh(context)
    override fun onDisabled(context: Context) = cancelPrayerRefresh(context)

    override fun buildViews(context: Context): RemoteViews {
        val prefs = AppPreferences(context)
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_generic)
        applyGenericPalette(context, views)
        val now = System.currentTimeMillis()
        val city = PrayerCities.byId(prefs.prayerCityId)
        val method = runCatching { PrayerMethod.valueOf(prefs.prayerMethod) }
            .getOrDefault(PrayerMethod.KEMENAG)
        val schedule = PrayerTimes.schedule(city, method, prefs.prayerAsrHanafi, now)
        val next = schedule.next(now)

        views.setTextViewText(R.id.widget_generic_label, context.getString(R.string.widget_sholat_label))
        if (next != null) {
            val remaining = (next.millis - now).coerceAtLeast(0L)
            views.setTextViewText(R.id.widget_generic_title, next.prayer.label)
            views.setTextViewText(
                R.id.widget_generic_subtitle,
                PrayerTimes.formatClock(next.millis, city.timeZoneId)
            )
            views.setViewVisibility(
                R.id.widget_generic_chronometer,
                if (remaining > 0L) View.VISIBLE else View.GONE
            )
            if (remaining > 0L) {
                views.setChronometer(
                    R.id.widget_generic_chronometer,
                    SystemClock.elapsedRealtime() + remaining,
                    null,
                    true
                )
                views.setChronometerCountDown(R.id.widget_generic_chronometer, true)
            }
            views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
            views.setTextViewText(R.id.widget_generic_footer, city.name)
        } else {
            views.setTextViewText(R.id.widget_generic_title, context.getString(R.string.widget_unavailable))
            views.setTextViewText(R.id.widget_generic_subtitle, "")
            views.setViewVisibility(R.id.widget_generic_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_generic_footer, View.GONE)
        }
        views.setOnClickPendingIntent(
            R.id.widget_generic_root,
            openAppPendingIntent(context, "prayer", REQUEST_CODE_OPEN)
        )
        return views
    }

    private fun schedulePrayerRefresh(context: Context) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val city = PrayerCities.byId(prefs.prayerCityId)
        val method = runCatching { PrayerMethod.valueOf(prefs.prayerMethod) }
            .getOrDefault(PrayerMethod.KEMENAG)
        val now = System.currentTimeMillis()
        val nextPrayer = PrayerTimes.schedule(city, method, prefs.prayerAsrHanafi, now)
            .next(now)?.millis ?: Long.MAX_VALUE
        val triggerAt = minOf(nextPrayer, nextLocalMidnight(now)) + 2_000L
        val alarm = appContext.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            appContext,
            ALARM_REQUEST_CODE,
            Intent(appContext, WidgetWaktuSholat::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarm.canScheduleExactAlarms()
        runCatching {
            if (canExact) {
                alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    private fun cancelPrayerRefresh(context: Context) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = PendingIntent.getBroadcast(
            context,
            ALARM_REQUEST_CODE,
            Intent(context, WidgetWaktuSholat::class.java).setAction(ACTION_REFRESH),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        runCatching { alarm.cancel(pending) }
    }

    private fun nextLocalMidnight(now: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 2)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    companion object {
        private const val ALARM_REQUEST_CODE = 46_200
        private const val REQUEST_CODE_OPEN = 46_201
    }
}

/** 2. Tanggal Hijriah hari ini. */
class WidgetHijriah : HuvanaBaseWidget() {
    override fun buildViews(context: Context): RemoteViews {
        val prefs = AppPreferences(context)
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_generic)
        applyGenericPalette(context, views)
        val locale = Locale.forLanguageTag("id-ID")
        val gregorian = java.text.SimpleDateFormat("EEEE, d MMMM yyyy", locale)
            .format(java.util.Date())
        views.setTextViewText(R.id.widget_generic_label, context.getString(R.string.widget_hijriah_label))
        views.setTextViewText(
            R.id.widget_generic_title,
            IslamicCalendar.hijriLabel(IslamicCalendar.today(prefs.hijriAdjustment))
        )
        views.setTextViewText(R.id.widget_generic_subtitle, gregorian)
        views.setViewVisibility(R.id.widget_generic_chronometer, View.GONE)
        views.setViewVisibility(R.id.widget_generic_progress, View.GONE)
        views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
        views.setTextViewText(R.id.widget_generic_footer, "Ketuk untuk buka kalender")
        views.setOnClickPendingIntent(
            R.id.widget_generic_root,
            openAppPendingIntent(context, "islamic-calendar", REQUEST_CODE_OPEN)
        )
        return views
    }

    companion object {
        private const val REQUEST_CODE_OPEN = 46_210
    }
}

/** 3. Lanjut baca: posisi tilawah terakhir. */
class WidgetLanjutBaca : HuvanaBaseWidget() {
    override fun buildViews(context: Context): RemoteViews {
        val prefs = AppPreferences(context)
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_generic)
        applyGenericPalette(context, views)
        val last = prefs.lastRead
        views.setTextViewText(R.id.widget_generic_label, context.getString(R.string.widget_lanjut_label))
        if (last != null) {
            views.setTextViewText(R.id.widget_generic_title, "${last.surahName} ${last.ayah}/${last.totalAyah}")
            views.setTextViewText(
                R.id.widget_generic_subtitle,
                "${(last.ayah * 100f / last.totalAyah.coerceAtLeast(1)).roundToInt()}% surah selesai"
            )
            views.setViewVisibility(R.id.widget_generic_progress, View.VISIBLE)
            views.setProgressBar(
                R.id.widget_generic_progress,
                100,
                (last.ayah * 100f / last.totalAyah.coerceAtLeast(1)).roundToInt(),
                false
            )
            views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
            views.setTextViewText(R.id.widget_generic_footer, "Ketuk untuk lanjut tilawah")
        } else {
            views.setTextViewText(
                R.id.widget_generic_title,
                context.getString(R.string.widget_start_reading)
            )
            views.setTextViewText(
                R.id.widget_generic_subtitle,
                context.getString(R.string.widget_start_reading_sub)
            )
            views.setViewVisibility(R.id.widget_generic_progress, View.GONE)
            views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
            views.setTextViewText(R.id.widget_generic_footer, "Al-Fatihah menanti")
        }
        val route = last?.let { "reader/${it.surahNumber}?ayah=${it.ayah}" } ?: "home"
        views.setOnClickPendingIntent(
            R.id.widget_generic_root,
            openAppPendingIntent(context, route, REQUEST_CODE_OPEN)
        )
        return views
    }

    companion object {
        private const val REQUEST_CODE_OPEN = 46_220
    }
}

/** 4. Ayat hari ini: potongan Arab + terjemahan singkat. */
class WidgetAyatHariIni : HuvanaBaseWidget() {
    override fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_generic)
        applyGenericPalette(context, views)
        val ayah = runCatching { DailyContent.ayahOfTheDay(context) }.getOrNull()
        views.setTextViewText(R.id.widget_generic_label, context.getString(R.string.widget_ayat_label))
        if (ayah != null) {
            views.setTextViewText(
                R.id.widget_generic_title,
                trimForWidget(ayah.arabic, 150)
            )
            views.setTextViewText(
                R.id.widget_generic_subtitle,
                "QS. ${ayah.surahName} ${ayah.surahNumber}:${ayah.ayahNumber}"
            )
            views.setViewVisibility(R.id.widget_generic_progress, View.GONE)
            views.setViewVisibility(R.id.widget_generic_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_generic_footer,
                trimForWidget(ayah.translation, 130)
            )
            views.setOnClickPendingIntent(
                R.id.widget_generic_root,
                openAppPendingIntent(
                    context,
                    "reader/${ayah.surahNumber}?ayah=${ayah.ayahNumber}",
                    REQUEST_CODE_OPEN
                )
            )
        } else {
            views.setTextViewText(R.id.widget_generic_title, "Buka Huvana untuk ayat hari ini")
            views.setTextViewText(R.id.widget_generic_subtitle, "")
            views.setViewVisibility(R.id.widget_generic_progress, View.GONE)
            views.setViewVisibility(R.id.widget_generic_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_generic_footer, View.GONE)
            views.setOnClickPendingIntent(
                R.id.widget_generic_root,
                openAppPendingIntent(context, "home", REQUEST_CODE_OPEN)
            )
        }
        return views
    }

    companion object {
        private const val REQUEST_CODE_OPEN = 46_230
    }
}

/** 5. Progres khatam. */
class WidgetKhatam : HuvanaBaseWidget() {
    override fun buildViews(context: Context): RemoteViews {
        val prefs = AppPreferences(context)
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_generic)
        applyGenericPalette(context, views)
        val stats = runCatching { KhatamPlanner.compute(context, prefs) }.getOrNull()
        views.setTextViewText(R.id.widget_generic_label, context.getString(R.string.widget_khatam_label))
        if (stats != null && prefs.khatamStartDate.isNotBlank()) {
            val pct = (stats.percent * 100f).roundToInt()
            views.setTextViewText(R.id.widget_generic_title, "$pct% khatam")
            views.setTextViewText(
                R.id.widget_generic_subtitle,
                "${stats.readVerses} ayat terbaca · sisa ${stats.remainingVerses} ayat"
            )
            views.setViewVisibility(R.id.widget_generic_progress, View.VISIBLE)
            views.setProgressBar(R.id.widget_generic_progress, 100, pct, false)
            views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
            views.setTextViewText(
                R.id.widget_generic_footer,
                "Target ${stats.targetDays} hari · sisa ${stats.remainingDays} hari"
            )
        } else {
            views.setTextViewText(R.id.widget_generic_title, "Belum dimulai")
            views.setTextViewText(
                R.id.widget_generic_subtitle,
                "Rencanakan khatam dalam target hari yang kamu pilih"
            )
            views.setViewVisibility(R.id.widget_generic_progress, View.GONE)
            views.setViewVisibility(R.id.widget_generic_chronometer, View.GONE)
            views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
            views.setTextViewText(R.id.widget_generic_footer, "Ketuk untuk mulai rencana khatam")
        }
        views.setOnClickPendingIntent(
            R.id.widget_generic_root,
            openAppPendingIntent(context, "khatam", REQUEST_CODE_OPEN)
        )
        return views
    }

    companion object {
        private const val REQUEST_CODE_OPEN = 46_240
    }
}

/** 6. Api semangat: merah kalau 2 hari tidak dibuka. */
class WidgetApiStreak : HuvanaBaseWidget() {
    override fun buildViews(context: Context): RemoteViews {
        val prefs = AppPreferences(context)
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_generic)
        applyGenericPalette(context, views)
        val lastOpen = prefs.lastOpenAt
        val days = if (lastOpen <= 0L) -1 else {
            TimeUnit.MILLISECONDS.toDays(System.currentTimeMillis() - lastOpen).toInt()
        }
        views.setTextViewText(R.id.widget_generic_label, context.getString(R.string.widget_api_label))
        val title: String
        val subtitle: String
        val footer: String
        val hot: Boolean
        when {
            days < 0 -> {
                title = "Ayo mulai!"
                subtitle = "Buka Huvana hari ini"
                footer = "Api semangat menyala sejak buka pertama"
                hot = false
            }
            days <= 0 -> {
                title = "Masih menyala"
                subtitle = "Alhamdulillah, hari ini sudah buka"
                footer = "Jaga terus semangatnya"
                hot = false
            }
            days == 1 -> {
                title = "1 hari"
                subtitle = "Terakhir buka kemarin"
                footer = "Satu ayat saja pagi ini"
                hot = false
            }
            else -> {
                title = "$days hari"
                subtitle = "Terakhir buka $days hari lalu"
                footer = "Baca sedikit saja pun jadi, ayo balik"
                hot = true
            }
        }
        views.setTextViewText(R.id.widget_generic_title, title)
        views.setTextViewText(R.id.widget_generic_subtitle, subtitle)
        views.setViewVisibility(R.id.widget_generic_progress, View.GONE)
        views.setViewVisibility(R.id.widget_generic_chronometer, View.GONE)
        views.setViewVisibility(R.id.widget_generic_footer, View.VISIBLE)
        views.setTextViewText(R.id.widget_generic_footer, footer)
        views.setInt(
            R.id.widget_generic_root,
            "setBackgroundResource",
            if (hot) R.drawable.huvana_widget_bg_hot else R.drawable.huvana_widget_bg
        )
        views.setTextColor(
            R.id.widget_generic_title,
            if (hot) ContextCompat.getColor(context, R.color.widget_hot)
            else ContextCompat.getColor(context, R.color.widget_text)
        )
        views.setOnClickPendingIntent(
            R.id.widget_generic_root,
            openAppPendingIntent(context, "home", REQUEST_CODE_OPEN)
        )
        return views
    }

    companion object {
        private const val REQUEST_CODE_OPEN = 46_250
    }
}

/** 7. Pintasan cepat: baca, jadwal salat, doa, statistik. */
class WidgetPintasan : HuvanaBaseWidget() {
    override fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.huvana_widget_shortcuts)
        applyPalette(
            context, views, R.id.widget_shortcuts_root,
            textIds = intArrayOf(
                R.id.widget_shortcut_baca, R.id.widget_shortcut_jadwal,
                R.id.widget_shortcut_doa, R.id.widget_shortcut_statistik
            ),
            mutedIds = intArrayOf(R.id.widget_shortcuts_label),
            pillIds = intArrayOf(
                R.id.widget_shortcut_baca, R.id.widget_shortcut_jadwal,
                R.id.widget_shortcut_doa, R.id.widget_shortcut_statistik
            )
        )
        val prefs = AppPreferences(context)
        val last = prefs.lastRead
        val readRoute = last?.let { "reader/${it.surahNumber}?ayah=${it.ayah}" } ?: "home"
        views.setOnClickPendingIntent(
            R.id.widget_shortcut_baca,
            openAppPendingIntent(context, readRoute, REQUEST_BACA)
        )
        views.setOnClickPendingIntent(
            R.id.widget_shortcut_jadwal,
            openAppPendingIntent(context, "prayer", REQUEST_JADWAL)
        )
        views.setOnClickPendingIntent(
            R.id.widget_shortcut_doa,
            openAppPendingIntent(context, "islamic-content", REQUEST_DOA)
        )
        views.setOnClickPendingIntent(
            R.id.widget_shortcut_statistik,
            openAppPendingIntent(context, "progress", REQUEST_STATISTIK)
        )
        views.setOnClickPendingIntent(
            R.id.widget_shortcuts_root,
            openAppPendingIntent(context, "home", REQUEST_BACA)
        )
        return views
    }

    companion object {
        private const val REQUEST_BACA = 46_261
        private const val REQUEST_JADWAL = 46_262
        private const val REQUEST_DOA = 46_263
        private const val REQUEST_STATISTIK = 46_264
    }
}
