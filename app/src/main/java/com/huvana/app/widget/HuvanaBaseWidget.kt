package com.huvana.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.huvana.app.MainActivity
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
