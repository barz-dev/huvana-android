package com.huvana.app.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.huvana.app.R

private enum class PermStatus { ACTIVE, NEEDS }

/**
 * Layar izin sekali-jalan: saat aplikasi pertama dibuka, Huvana meminta semua
 * akses yang dibutuhkan notifikasi, alarm adzan, dan alarm imsak/berbuka —
 * dalam SATU layar yang rapi, tanpa mengganggu (bisa dilewati kapan saja).
 * Tidak ada data yang dikirim ke mana pun; izin hanya untuk fitur lokal.
 */
@Composable
fun PermissionsScreen(onFinish: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme

    var notifStatus by remember { mutableStateOf(PermStatus.NEEDS) }
    var alarmStatus by remember { mutableStateOf(PermStatus.NEEDS) }
    var fullscreenStatus by remember { mutableStateOf(PermStatus.NEEDS) }
    var dndStatus by remember { mutableStateOf(PermStatus.NEEDS) }
    var batteryStatus by remember { mutableStateOf(PermStatus.NEEDS) }

    fun recheck() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val am = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        notifStatus =
            if (androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled())
                PermStatus.ACTIVE else PermStatus.NEEDS
        alarmStatus =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms())
                PermStatus.ACTIVE else PermStatus.NEEDS
        fullscreenStatus =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE ||
                runCatching { nm.canUseFullScreenIntent() }.getOrDefault(false)
            ) PermStatus.ACTIVE else PermStatus.NEEDS
        dndStatus =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                nm.isNotificationPolicyAccessGranted
            ) PermStatus.ACTIVE else PermStatus.NEEDS
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        batteryStatus =
            if (pm.isIgnoringBatteryOptimizations(context.packageName))
                PermStatus.ACTIVE else PermStatus.NEEDS
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) recheck()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { recheck() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { recheck() }

    fun open(intent: Intent) {
        runCatching {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
        ) {
            Spacer(Modifier.height(18.dp))
            Text(
                "AKTIFKAN HUVANA",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.5.sp,
                color = colors.primary
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Sekali ini saja, lalu alarm adzan & imsak bekerja seperti alarm jam.",
                style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "Semua izin dipakai di perangkatmu saja. Tidak ada data yang dikirim ke mana pun.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(18.dp))

            PermissionRow(
                iconRes = R.drawable.ic_notification,
                title = "Notifikasi",
                desc = "Pengingat salat, bacaan, dan kabar penting.",
                status = notifStatus,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        open(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                .setData(android.net.Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
            )
            PermissionRow(
                iconRes = R.drawable.ic_schedule,
                title = "Alarm tepat waktu",
                desc = "Adzan, imsak, dan berbuka bunyi tepat di jamnya.",
                status = alarmStatus,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        open(
                            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                .setData(android.net.Uri.parse("package:${context.packageName}"))
                        )
                    } else recheck()
                }
            )
            PermissionRow(
                iconRes = R.drawable.ic_navigation,
                title = "Layar penuh alarm",
                desc = "Alarm adzan muncul di atas layar kunci.",
                status = fullscreenStatus,
                onAction = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        open(
                            Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                                .setData(android.net.Uri.parse("package:${context.packageName}"))
                        )
                    } else recheck()
                }
            )
            PermissionRow(
                iconRes = R.drawable.ic_moon,
                title = "Bunyi saat mode Jangan Ganggu",
                desc = "Alarm adzan & imsak tetap berbunyi walau DND aktif.",
                status = dndStatus,
                onAction = {
                    open(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                }
            )
            PermissionRow(
                iconRes = R.drawable.ic_flask,
                title = "Bebas penghematan baterai",
                desc = "Alarm tetap berbunyi walau layar mati lama.",
                status = batteryStatus,
                onAction = {
                    runCatching {
                        open(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                .setData(android.net.Uri.parse("package:${context.packageName}"))
                        )
                    }
                }
            )

            Spacer(Modifier.height(22.dp))
            Surface(
                onClick = onFinish,
                shape = RoundedCornerShape(20.dp),
                color = colors.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        "Lanjut ke Huvana",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimary
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            TextButton(
                onClick = onFinish,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text(
                    "Lewati dulu — bisa diaktifkan lewat Menu > Pengaturan",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun PermissionRow(
    iconRes: Int,
    title: String,
    desc: String,
    status: PermStatus,
    onAction: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (status == PermStatus.ACTIVE) colors.primary.copy(alpha = 0.45f) else colors.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(10.dp))
            when (status) {
                PermStatus.ACTIVE -> {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = "Aktif",
                        tint = colors.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                PermStatus.NEEDS -> {
                    Surface(
                        onClick = onAction,
                        shape = RoundedCornerShape(12.dp),
                        color = colors.primary.copy(alpha = 0.16f)
                    ) {
                        Text(
                            "Izinkan",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}
