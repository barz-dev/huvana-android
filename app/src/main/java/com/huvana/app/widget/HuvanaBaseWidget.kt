package com.huvana.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.huvana.app.MainActivity
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import java.util.concurrent.Executors

/**
 * Kerangka umum semua widget Huvana: satu aksi refresh, satu cara membuka
 * aplikasi (boleh langsung ke rute tertentu), dan pembaruan massal.
 *
 * Aksi [ACTION_REFRESH] dikirim dengan komponen eksplisit ke setiap widget,
 * jadi alarm satu widget tidak memicu widget lain.
 */
abstract class HuvanaBaseWidget : AppWidgetProvider() {

    abstract fun buildViews(context: Context): RemoteViews

    /** Terapkan palet gaya visual aplikasi ke widget ini. */
    protected fun applyPalette(context: Context, views: RemoteViews, rootId: Int, textIds: IntArray, mutedIds: IntArray, accentIds: IntArray = IntArray(0), pillIds: IntArray = IntArray(0)) {
        WidgetPalette.apply(context, views, rootId, textIds, mutedIds, accentIds, pillIds)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetManager.updateAppWidget(appWidgetIds, buildViews(context))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_REFRESH,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED -> refreshSelf(context)
        }
    }

    private fun refreshSelf(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, this::class.java))
        if (ids.isNotEmpty()) {
            runCatching { manager.updateAppWidget(ids, buildViews(context)) }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.huvana.app.action.WIDGET_REFRESH"

        fun openAppPendingIntent(
            context: Context,
            route: String? = null,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!route.isNullOrBlank()) putExtra(MainActivity.EXTRA_NAV_ROUTE, route)
            }
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}

/**
 * Palet warna widget yang mengikuti gaya visual aplikasi: sepuluh gaya,
 * varian terang & gelap, sama persis dengan Theme.kt. Di Android 12+
 * latar widget di-tint langsung memakai warna gaya; di bawah itu memakai
 * varian terang/gelap netral. Teks selalu mengikuti warna gaya.
 */
object WidgetPalette {

    data class Palette(
        val text: Int,
        val muted: Int,
        val accent: Int,
        val surface: Int,
        val dark: Boolean
    ) {
        val onAccent: Int
            get() {
                val lum = 0.299f * android.graphics.Color.red(accent) / 255f +
                    0.587f * android.graphics.Color.green(accent) / 255f +
                    0.114f * android.graphics.Color.blue(accent) / 255f
                return if (lum > 0.62f) android.graphics.Color.parseColor("#FF14100A")
                else android.graphics.Color.parseColor("#FFFDFBF5")
            }
        val divider: Int
            get() {
                val alpha = if (dark) 0x33 else 0x26
                return (muted and 0x00FFFFFF) or (alpha shl 24)
            }
        val bgRes: Int
            get() = if (dark) R.drawable.huvana_widget_bg_dark else R.drawable.huvana_widget_bg
    }

    private fun c(hex: String) = android.graphics.Color.parseColor(hex)

    // (text, muted, accent, surface) — terang dan gelap untuk tiap gaya
    private val styles = mapOf(
        "HUVANA_NIGHT" to (
            Palette(c("#FF1C1812"), c("#FF57503F"), c("#FFA96E2C"), c("#FFFDFBF5"), false) to
                Palette(c("#FFF2E9DC"), c("#FFB8AE9C"), c("#FFE3A455"), c("#FF17140F"), true)),
        "IVORY_DAWN" to (
            Palette(c("#FF1F1A11"), c("#FF5D543E"), c("#FFC27E33"), c("#FFFFFCF4"), false) to
                Palette(c("#FFF4ECDD"), c("#FFBEB49E"), c("#FFE8B06A"), c("#FF221D18"), true)),
        "NEO_BRUTALISM" to (
            Palette(c("#FF14100A"), c("#FF4A3A15"), c("#FFFFC531"), c("#FFFFFDF4"), false) to
                Palette(c("#FFFFF3D6"), c("#FFF3E5C2"), c("#FFFFC531"), c("#FF20180A"), true)),
        "LIQUID_GLASS" to (
            Palette(c("#FF101920"), c("#FF3E4C59"), c("#FF2F7FD1"), c("#FFF8FBFE"), false) to
                Palette(c("#FFE6EEF5"), c("#FFAEBECB"), c("#FF79C0FF"), c("#FF111820"), true)),
        "MIDNIGHT_GREEN" to (
            Palette(c("#FF0E1A13"), c("#FF2E4A3C"), c("#FF0E9F6E"), c("#FFFAFDFA"), false) to
                Palette(c("#FFE7F3EC"), c("#FFB6D4C3"), c("#FF34D399"), c("#FF0C1810"), true)),
        "SAKURA" to (
            Palette(c("#FF33171E"), c("#FF5C3340"), c("#FFE5657E"), c("#FFFFFAFB"), false) to
                Palette(c("#FFF4E3E8"), c("#FFE3C3CB"), c("#FFF08CA2"), c("#FF24161B"), true)),
        "PAPER" to (
            Palette(c("#FF111110"), c("#FF3E3B33"), c("#FFC0392B"), c("#FFFFFFFF"), false) to
                Palette(c("#FFECEAE2"), c("#FFC9C6B9"), c("#FFE07B6F"), c("#FF1B1B18"), true)),
        "OCEAN_VAPOR" to (
            Palette(c("#FF16132B"), c("#FF454061"), c("#FF7C5CFF"), c("#FFFCFAFF"), false) to
                Palette(c("#FFEAE6F8"), c("#FFB7B0D6"), c("#FF9F86FF"), c("#FF161227"), true)),
        "MONO_INK" to (
            Palette(c("#FF111111"), c("#FF444444"), c("#FF111111"), c("#FFFFFFFF"), false) to
                Palette(c("#FFF2F2F2"), c("#FFADADAD"), c("#FFF5F5F5"), c("#FF141414"), true)),
        "TERRACOTTA" to (
            Palette(c("#FF241B12"), c("#FF554833"), c("#FFB4552D"), c("#FFFFFBF5"), false) to
                Palette(c("#FFF2E6D6"), c("#FFC3B39A"), c("#FFE8845B"), c("#FF1F1710"), true))
    )

    fun paletteFor(context: Context): Palette {
        val prefs = AppPreferences(context)
        val dark = when (prefs.themeMode) {
            "dark" -> true
            "light" -> false
            else -> {
                val mask = context.resources.configuration.uiMode and
                    android.content.res.Configuration.UI_MODE_NIGHT_MASK
                mask == android.content.res.Configuration.UI_MODE_NIGHT_YES
            }
        }
        val pair = styles[prefs.themeStyle] ?: styles.values.first()
        return if (dark) pair.second else pair.first
    }

    /**
     * Terapkan warna: teks utama, teks redup, aksen, plus latar.
     * Di Android 12+ latar di-tint warna gaya; versi lebih lama memakai
     * drawable terang/gelap netral.
     */
    fun apply(context: Context, views: RemoteViews, rootId: Int, textIds: IntArray, mutedIds: IntArray, accentIds: IntArray = IntArray(0), pillIds: IntArray = IntArray(0)) {
        val p = paletteFor(context)
        textIds.forEach { views.setTextColor(it, p.text) }
        mutedIds.forEach { views.setTextColor(it, p.muted) }
        accentIds.forEach { views.setTextColor(it, p.accent) }
        views.setInt(rootId, "setBackgroundResource", p.bgRes)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            views.setColorStateList(
                rootId,
                "setBackgroundTintList",
                android.content.res.ColorStateList.valueOf(p.surface)
            )
            pillIds.forEach { id ->
                views.setColorStateList(
                    id,
                    "setBackgroundTintList",
                    android.content.res.ColorStateList.valueOf(p.accent)
                )
            }
        }
        if (pillIds.isNotEmpty()) {
            // warna teks pill = kontras aksen
            pillIds.forEach { views.setTextColor(it, p.onAccent) }
        }
    }
}

/**
 * Pintu masuk tunggal untuk memperbarui seluruh widget Huvana. Build
 * RemoteViews dijalankan di thread latar supaya widget yang membaca data
 * besar (ayat hari ini, progres khatam) tidak membebani UI thread.
 */
object HuvanaWidgets {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "huvana-widget-update").apply { isDaemon = true }
    }

    private val providers: List<HuvanaBaseWidget> = listOf(
        WidgetWaktuSholat(),
        WidgetHijriah(),
        WidgetLanjutBaca(),
        WidgetAyatHariIni(),
        WidgetKhatam(),
        WidgetApiStreak(),
        WidgetPintasan()
    )

    fun updateAll(context: Context) {
        val appContext = context.applicationContext
        executor.execute {
            val manager = AppWidgetManager.getInstance(appContext) ?: return@execute
            // Widget lama (jam lengkap) ikut diperbarui.
            runCatching { HuvanaWidgetProvider.updateAll(appContext) }
            providers.forEach { provider ->
                runCatching {
                    val ids = manager.getAppWidgetIds(
                        ComponentName(appContext, provider::class.java)
                    )
                    if (ids.isNotEmpty()) {
                        manager.updateAppWidget(ids, provider.buildViews(appContext))
                    }
                }
            }
        }
    }
}
