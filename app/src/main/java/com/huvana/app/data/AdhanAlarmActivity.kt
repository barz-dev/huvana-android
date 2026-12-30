package com.huvana.app.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.huvana.app.R
import com.huvana.app.ui.theme.HuvanaStyleOf
import com.huvana.app.ui.theme.HuvanaTheme

/**
 * Alarm adzan layar penuh — tampil DI ATAS layar kunci seperti aplikasi jam
 * alarm: layar menyala, nama salat besar, adzan diputar penuh lewat stream
 * alarm, dan untuk mematikannya cukup GESER KE ATAS (atau ketuk tombol).
 *
 * Dipanggil lewat full-screen intent notification dari PrayerAlarmReceiver,
 * atau langsung saat diuji dari Pengaturan.
 */
class AdhanAlarmActivity : ComponentActivity() {

    private var player: MediaPlayer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Tampil di atas layar kunci + nyalakan layar — inti pengalaman alarm.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val prayerLabel = intent.getStringExtra(EXTRA_PRAYER_LABEL) ?: "Salat"
        val city = intent.getStringExtra(EXTRA_CITY) ?: ""
        val timeLabel = intent.getStringExtra(EXTRA_TIME_LABEL) ?: ""
        val test = intent.getBooleanExtra(EXTRA_TEST, false)
        val kind = intent.getStringExtra(EXTRA_KIND) ?: KIND_ADHAN
        val prefs = AppPreferences(applicationContext)

        if (intent.action == ACTION_STOP_ALARM) {
            stopAdhan()
            finishAndRemoveTask()
            return
        }

        if (!test) {
            playAlarmSound(kind)
        }

        setContent {
            val style = HuvanaStyleOf(prefs.themeStyle)
            HuvanaTheme(style = style, darkTheme = true) {
                AdhanAlarmScreen(
                    prayerLabel = prayerLabel,
                    city = city,
                    timeLabel = timeLabel,
                    test = test,
                    kind = kind,
                    onDismiss = { dismissAlarm() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == ACTION_STOP_ALARM) {
            stopAdhan()
            finishAndRemoveTask()
        }
    }

    private fun playAlarmSound(kind: String) {
        stopAdhan()
        player = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            val soundRes = when (kind) {
                KIND_IMSAK -> R.raw.imsak_alarm
                KIND_IFTAR -> R.raw.iftar_ding
                else -> R.raw.adhan
            }
            val soundUri = android.net.Uri.parse("android.resource://${applicationContext.packageName}/$soundRes")
            setDataSource(applicationContext, soundUri)
            isLooping = kind == KIND_IMSAK // kring-kring berulang sampai dimatikan
            runCatching {
                prepare()
                start()
            }
        }
    }

    private fun stopAdhan() {
        player?.runCatching {
            if (isPlaying) stop()
            release()
        }
        player = null
    }

    private fun dismissAlarm() {
        stopAdhan()
        finishAndRemoveTask()
    }

    override fun onDestroy() {
        stopAdhan()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PRAYER_LABEL = "prayer_label"
        const val EXTRA_CITY = "city"
        const val EXTRA_TIME_LABEL = "time_label"
        const val EXTRA_TEST = "test"
        const val EXTRA_KIND = "alarm_kind"
        const val KIND_ADHAN = "adhan"
        const val KIND_IMSAK = "imsak"
        const val KIND_IFTAR = "iftar"
        const val ACTION_STOP_ALARM = "com.huvana.app.action.STOP_ALARM"

        fun start(context: Context, prayerLabel: String, city: String, timeLabel: String, test: Boolean) {
            val intent = Intent(context, AdhanAlarmActivity::class.java).apply {
                putExtra(EXTRA_PRAYER_LABEL, prayerLabel)
                putExtra(EXTRA_CITY, city)
                putExtra(EXTRA_TIME_LABEL, timeLabel)
                putExtra(EXTRA_TEST, test)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            runCatching { context.startActivity(intent) }
        }
    }
}

/**
 * Penerima tombol "Matikan" di notifikasi alarm: mematikan suara, menutup
 * layar alarm, dan membersihkan notifikasi — bisa dipanggil kapan pun,
 * bahkan saat layar alarm belum aktif.
 */
class StopAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        NotificationCenter.cancelAlarmNotifications(context)
        val stop = Intent(context, AdhanAlarmActivity::class.java).apply {
            action = AdhanAlarmActivity.ACTION_STOP_ALARM
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        runCatching { context.startActivity(stop) }
    }
}

@Composable
private fun AdhanAlarmScreen(
    prayerLabel: String,
    city: String,
    timeLabel: String,
    test: Boolean,
    kind: String,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var dragY by remember { mutableFloatStateOf(0f) }
    var passed by remember { mutableStateOf(false) }

    // denyut lembut lingkaran masjid — bikin layar hidup tanpa mengganggu
    val pulse by rememberInfiniteTransition(label = "adhanPulse").animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween<Float>(1600), RepeatMode.Reverse),
        label = "adhanPulseScale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (passed) onDismiss()
                        // tidak lolos ambang: pegas balik
                        dragY = 0f
                        passed = false
                    },
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        // hanya geser ke atas yang dihitung (dragY membesar saat jari naik)
                        dragY = (dragY - dragAmount).coerceAtLeast(0f)
                        passed = dragY > with(density) { 150.dp.toPx() }
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(52.dp))
            val kicker = when (kind) {
                AdhanAlarmActivity.KIND_IMSAK -> "WAKTU IMSAK"
                AdhanAlarmActivity.KIND_IFTAR -> "WAKTU BERBUKA"
                else -> if (test) "UJI ALARM ADZAN" else "WAKTU SALAT MASUK"
            }
            Text(
                kicker,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.5.sp,
                color = colors.primary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(30.dp))
            Box(contentAlignment = Alignment.Center) {
                val ringScale by animateFloatAsState(pulse, label = "ring")
                Canvas(
                    modifier = Modifier
                        .size(190.dp)
                        .graphicsLayer { scaleX = ringScale; scaleY = ringScale }
                ) {
                    drawCircle(
                        color = colors.primary.copy(alpha = 0.30f),
                        radius = size.minDimension / 2f,
                        style = Stroke(width = 7f)
                    )
                    drawCircle(
                        color = colors.primary.copy(alpha = 0.14f),
                        radius = size.minDimension / 2f * 0.82f,
                        style = Stroke(width = 4f)
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_mosque),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(74.dp)
                )
            }
            Spacer(Modifier.height(28.dp))
            Text(
                prayerLabel,
                style = MaterialTheme.typography.displayLarge,
                color = colors.onBackground,
                textAlign = TextAlign.Center
            )
            if (timeLabel.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    timeLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            if (city.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    city,
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(14.dp))
            val arabicLine = when (kind) {
                AdhanAlarmActivity.KIND_IMSAK -> "أَتِمُّوا الصِّيَامَ إِلَى اللَّيْلِ"
                AdhanAlarmActivity.KIND_IFTAR -> "أَفْطَرَ الْصَّائِمُ عِنْدَ الْفِطْرِ"
                else -> "أَقِمِ الصَّلَاةَ"
            }
            val hintLine = when (kind) {
                AdhanAlarmActivity.KIND_IMSAK -> "Selesaikan makan, lalu niatkan puasa."
                AdhanAlarmActivity.KIND_IFTAR -> "Berbukalah sebelum salat Magrib — rizki orang berpuasa."
                else -> "Adzan sedang diputar penuh"
            }
            Text(
                arabicLine,
                fontSize = 30.sp,
                fontFamily = com.huvana.app.ui.theme.ArabicFontFamily,
                color = colors.onBackground,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.weight(1f))

            if (test) {
                Text(
                    "Beginilah tampilannya saat alarm muncul di layar kunci.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    hintLine,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(26.dp))

            // Handle geser-ke-atas: mengikuti jari, penuh = matikan
            val progress = (dragY / with(density) { 240.dp.toPx() }).coerceIn(0f, 1f)
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = colors.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        translationY = -dragY * 0.85f
                        alpha = (1f - progress * 0.75f).coerceAtLeast(0.15f)
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier
                            .size(width = 56.dp, height = 5.dp)
                            .background(
                                if (passed) colors.primary else colors.outline,
                                RoundedCornerShape(3.dp)
                            )
                    )
                    Spacer(Modifier.height(9.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                        tint = if (passed) colors.primary else colors.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .graphicsLayer { rotationZ = -90f }
                    )
                    Spacer(Modifier.height(7.dp))
                    Text(
                        if (passed) "Lepaskan untuk mematikan" else "GESER KE ATAS UNTUK MEMATIKAN",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                        color = if (passed) colors.primary else colors.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onDismiss) {
                Text(
                    "Matikan sekarang",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}
