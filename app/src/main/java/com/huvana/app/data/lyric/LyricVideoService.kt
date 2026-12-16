package com.huvana.app.data.lyric

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.huvana.app.MainActivity
import com.huvana.app.data.NotificationCenter
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LyricVideoUiState(
    val jobId: String? = null,
    val state: LyricVideoState? = null,
    val progress: Int = 0,
    val stage: String = "",
    val error: String? = null,
    val surahName: String = "",
    val reciterName: String = ""
) {
    val active: Boolean
        get() = state == LyricVideoState.QUEUED ||
            state == LyricVideoState.PREPARING ||
            state == LyricVideoState.RENDERING
}

/**
 * Layanan foreground pembuatan video lirik.
 *
 * Foreground service + wake lock menjaga proses tetap jalan meski aplikasi
 * ditutup atau layar mati, sehingga render tidak dibatalkan sistem.
 * Notifikasi progres tampil dengan tombol batalkan; ketika selesai, notifikasi
 * hasil dengan suara muncul di channel [NotificationCenter.RESULT_CHANNEL_ID].
 */
class LyricVideoService : android.app.Service() {

    private val jobActive = AtomicBoolean(false)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        NotificationCenter.createChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelRequested.set(true)
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (jobActive.get()) return START_NOT_STICKY
                val spec = LyricVideoSpec(
                    surah = intent.getIntExtra(EXTRA_SURAH, 1),
                    surahName = intent.getStringExtra(EXTRA_SURAH_NAME) ?: "Surah",
                    surahArabic = intent.getStringExtra(EXTRA_SURAH_ARABIC) ?: "",
                    ayahFrom = intent.getIntExtra(EXTRA_FROM, 1),
                    ayahTo = intent.getIntExtra(EXTRA_TO, 1),
                    reciterId = intent.getIntExtra(EXTRA_RECITER_ID, 7),
                    reciterName = intent.getStringExtra(EXTRA_RECITER_NAME) ?: ""
                )
                startForegroundSafely(spec)
                runJob(spec)
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundSafely(spec: LyricVideoSpec) {
        val notification = progressNotification(spec, "Menyiapkan…", 0)
        // Rantai fallback tipe foreground service. Jika startForeground melempar
        // (ForegroundServiceStartNotAllowedException / tipe tidak valid — biasanya
        // saat dialog sistem seperti izin baterai menutupi aplikasi), kita coba
        // tipe lain lalu tipe 0; bila semuanya gagal, layanan berhenti dengan
        // rapi. TANPA try/catch di sini aplikasi bisa langsung FC begitu tombol
        // "Buat Video Lirik" ditekan.
        val requestedType = if (Build.VERSION.SDK_INT >= 35) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        } else {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        }
        val types = if (Build.VERSION.SDK_INT >= 29) {
            listOf(requestedType, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC, 0)
        } else {
            listOf(0)
        }
        var started = false
        for (type in types) {
            try {
                if (type == 0) {
                    if (Build.VERSION.SDK_INT >= 29) {
                        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, 0)
                    } else {
                        @Suppress("DEPRECATION")
                        startForeground(NOTIFICATION_ID, notification)
                    }
                } else {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
                }
                started = true
                break
            } catch (t: Throwable) {
                android.util.Log.w("LyricVideoService", "startForeground tipe $type gagal: ${t.message}")
            }
        }
        if (!started) {
            // Jangan biarkan aplikasi mati; tandai gagal dengan aman.
            serviceScope.launch {
                LyricVideoHistory.markAllStaleAsFailed(
                    this@LyricVideoService,
                    reason = "Sistem menolak proses latar belakang. Coba lagi dari dalam aplikasi."
                )
                _uiState.value = LyricVideoUiState(
                    state = LyricVideoState.FAILED,
                    stage = "Gagal",
                    error = "Proses tidak diizinkan sistem. Buka aplikasi lalu tekan Buat Video lagi.",
                    surahName = spec.surahName,
                    reciterName = spec.reciterName
                )
                runCatching { ServiceCompat.stopForeground(this@LyricVideoService, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
        }
    }

    private fun progressNotification(spec: LyricVideoSpec, stage: String, progress: Int): Notification {
        val cancelIntent = PendingIntent.getService(
            this,
            CANCEL_REQUEST_CODE,
            Intent(this, LyricVideoService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCenter.notifyVideoProgress(
            context = this,
            title = "Video Lirik · ${spec.surahName}",
            stage = stage,
            progress = progress,
            cancelPendingIntent = cancelIntent
        )
    }

    private fun runJob(spec: LyricVideoSpec) {
        jobActive.set(true)
        cancelRequested.set(false)
        val job = LyricVideoJob(
            id = "v${System.currentTimeMillis()}",
            surah = spec.surah,
            surahName = spec.surahName,
            surahArabic = spec.surahArabic,
            ayahFrom = spec.ayahFrom,
            ayahTo = spec.ayahTo,
            reciterId = spec.reciterId,
            reciterName = spec.reciterName,
            state = LyricVideoState.QUEUED,
            progress = 0,
            stage = "Menunggu",
            error = null,
            filePath = null,
            fileSizeBytes = 0,
            durationMs = 0,
            createdAtMs = System.currentTimeMillis()
        )
        LyricVideoHistory.add(this, job)
        publish(job, "")

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "huvana:lyric_video")
        wakeLock.setReferenceCounted(false)
        runCatching { wakeLock.acquire(6 * 60 * 60 * 1000L) }

        serviceScope.launch {
            val output = File(
                LyricVideoDirs.outputDir(applicationContext),
                "Huvana-VideoLirik_${spec.surahName.replace(Regex("[^A-Za-z0-9]"), "")}_${spec.reciterId}_${job.id}.mp4"
            )
            var lastNotifyAt = 0L
            try {
                LyricVideoHistory.update(applicationContext, job.id) {
                    it.state = LyricVideoState.PREPARING
                }
                val outcome = withContext(Dispatchers.Default) {
                    LyricVideoRenderer.render(
                        context = applicationContext,
                        spec = spec,
                        output = output,
                        onProgress = { fraction, stage ->
                            val percent = (fraction * 100).toInt().coerceIn(0, 100)
                            val now = System.currentTimeMillis()
                            LyricVideoHistory.update(applicationContext, job.id) {
                                it.state = LyricVideoState.RENDERING
                                it.progress = percent
                                it.stage = stage
                            }
                            _uiState.value = LyricVideoUiState(
                                jobId = job.id,
                                state = LyricVideoState.RENDERING,
                                progress = percent,
                                stage = stage,
                                surahName = spec.surahName,
                                reciterName = spec.reciterName
                            )
                            if (now - lastNotifyAt > 1_500) {
                                lastNotifyAt = now
                                runCatching {
                                    val n = progressNotification(spec, stage, percent)
                                    val nm = androidx.core.app.NotificationManagerCompat.from(applicationContext)
                                    nm.notify(NOTIFICATION_ID, n)
                                }
                            }
                        },
                        isCanceled = { cancelRequested.get() }
                    )
                }
                LyricVideoHistory.update(applicationContext, job.id) {
                    it.state = LyricVideoState.DONE
                    it.progress = 100
                    it.stage = "Selesai"
                    it.filePath = output.absolutePath
                    it.fileSizeBytes = outcome.sizeBytes
                    it.durationMs = outcome.durationMs
                }
                _uiState.value = LyricVideoUiState(
                    jobId = job.id,
                    state = LyricVideoState.DONE,
                    progress = 100,
                    stage = "Selesai",
                    surahName = spec.surahName,
                    reciterName = spec.reciterName
                )
                NotificationCenter.notifyResult(
                    context = applicationContext,
                    title = "Video lirik selesai",
                    text = "${spec.surahName} · ${spec.reciterName} siap diputar atau dibagikan.",
                    openRoute = "lyric-video"
                )
            } catch (e: CancellationException) {
                runCatching { output.delete() }
                LyricVideoHistory.update(applicationContext, job.id) {
                    it.state = LyricVideoState.CANCELED
                    it.progress = 0
                    it.stage = "Dibatalkan"
                }
                _uiState.value = LyricVideoUiState(
                    jobId = job.id,
                    state = LyricVideoState.CANCELED,
                    stage = "Dibatalkan",
                    surahName = spec.surahName,
                    reciterName = spec.reciterName
                )
            } catch (e: Throwable) {
                runCatching { output.delete() }
                val message = if (e is LyricVideoRenderException) {
                    e.message ?: "Gagal membuat video."
                } else {
                    "Gagal membuat video: ${e.message ?: e.javaClass.simpleName}"
                }
                LyricVideoHistory.update(applicationContext, job.id) {
                    it.state = LyricVideoState.FAILED
                    it.progress = 0
                    it.stage = "Gagal"
                    it.error = message
                }
                _uiState.value = LyricVideoUiState(
                    jobId = job.id,
                    state = LyricVideoState.FAILED,
                    stage = "Gagal",
                    error = message,
                    surahName = spec.surahName,
                    reciterName = spec.reciterName
                )
                NotificationCenter.notifyResult(
                    context = applicationContext,
                    title = "Video lirik gagal dibuat",
                    text = message,
                    openRoute = "lyric-video"
                )
            } finally {
                runCatching { wakeLock.release() }
                jobActive.set(false)
                cancelRequested.set(false)
                runCatching { ServiceCompat.stopForeground(this@LyricVideoService, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
            }
        }
    }

    private fun publish(job: LyricVideoJob, stage: String) {
        _uiState.value = LyricVideoUiState(
            jobId = job.id,
            state = job.state,
            progress = job.progress,
            stage = stage.ifBlank { job.stage },
            surahName = job.surahName,
            reciterName = job.reciterName
        )
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    companion object {
        private const val NOTIFICATION_ID = 43_002
        private const val CANCEL_REQUEST_CODE = 43_003
        const val ACTION_START = "com.huvana.app.action.LYRIC_START"
        const val ACTION_CANCEL = "com.huvana.app.action.LYRIC_CANCEL"
        const val EXTRA_SURAH = "lyric_surah"
        const val EXTRA_SURAH_NAME = "lyric_surah_name"
        const val EXTRA_SURAH_ARABIC = "lyric_surah_arabic"
        const val EXTRA_FROM = "lyric_from"
        const val EXTRA_TO = "lyric_to"
        const val EXTRA_RECITER_ID = "lyric_reciter_id"
        const val EXTRA_RECITER_NAME = "lyric_reciter_name"

        private val cancelRequested = AtomicBoolean(false)
        private val _uiState = MutableStateFlow(LyricVideoUiState())
        val uiState: StateFlow<LyricVideoUiState> = _uiState

        fun start(context: Context, spec: LyricVideoSpec) {
            val intent = Intent(context, LyricVideoService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_SURAH, spec.surah)
                .putExtra(EXTRA_SURAH_NAME, spec.surahName)
                .putExtra(EXTRA_SURAH_ARABIC, spec.surahArabic)
                .putExtra(EXTRA_FROM, spec.ayahFrom)
                .putExtra(EXTRA_TO, spec.ayahTo)
                .putExtra(EXTRA_RECITER_ID, spec.reciterId)
                .putExtra(EXTRA_RECITER_NAME, spec.reciterName)
            ContextCompat.startForegroundService(context, intent)
        }

        fun cancel(context: Context) {
            cancelRequested.set(true)
            val intent = Intent(context, LyricVideoService::class.java).setAction(ACTION_CANCEL)
            runCatching { context.startService(intent) }
        }

        fun requestCancel() {
            cancelRequested.set(true)
        }
    }
}
