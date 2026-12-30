package com.huvana.app.ui.screens

import android.content.Context
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkInfo
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.NotificationCenter

/** Lab Uji Coba — diagnostik & pengujian fitur, dipisah dari Pengaturan. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabSheet(prefs: AppPreferences, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var status by remember { mutableStateOf("") }

    fun run(label: String, block: (Context) -> String) {
        runCatching { status = "$label: " + block(context) }
            .onFailure { status = "$label: gagal — ${it.message}" }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 40.dp)
        ) {
            Text(
                "LAB UJI COBA",
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.4.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary
            )
            Text(
                "Diagnostik & pengujian — terpisah dari Pengaturan.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))

            LabCard("Tes Notifikasi", "Kirim notifikasi uji ke panel sistem", R.drawable.ic_notification) {
                run("notifikasi") { c ->
                    NotificationCenter.notifyDaily(c, test = true)
                    "terkirim"
                }
            }
            LabCard("Tes Alarm Adzan", "Buka layar alarm adzan layar penuh (uji visual)", R.drawable.ic_mosque) {
                run("alarm") { c ->
                    com.huvana.app.data.AdhanAlarmActivity.start(c, "Tes Alarm", "Lab Uji Coba", "00:00", true)
                    "dibuka"
                }
            }
            LabCard("Tes Suara Tasbih", "Putar suara \"kling\" satu kali", R.drawable.ic_tasbih) {
                run("suara") { c ->
                    com.huvana.app.data.TasbihSoundPlayer.play(c, "kling")
                    "diputar"
                }
            }
            LabCard("Tes Getar", "Getar pendek 300 ms", R.drawable.ic_tune) {
                run("getar") { c ->
                    val v = c.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
                    } else {
                        @Suppress("DEPRECATION") v.vibrate(300)
                    }
                    "bergetar"
                }
            }
            LabCard("Info Perangkat & Jaringan", "Android, model, status koneksi", R.drawable.ic_chart) {
                run("info") { c ->
                    val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                    @Suppress("DEPRECATION")
                    val ni: NetworkInfo? = cm.activeNetworkInfo
                    val net = if (ni != null && ni.isConnected) "online (${ni.typeName})" else "offline"
                    "Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL} · $net"
                }
            }
            LabCard("Versi Aplikasi", "Nomor versi yang sedang berjalan", R.drawable.ic_schedule) {
                run("versi") { c ->
                    com.huvana.app.data.UpdateRepository.currentVersionName(c)
                }
            }

            Spacer(Modifier.height(12.dp))
            if (status.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        status,
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onBackground
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = {
                    prefs.resetOnboarding()
                    prefs.resetStylePicker()
                    status = "onboarding & pemilih gaya direset — buka ulang aplikasi"
                },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape
            ) {
                Text("Reset onboarding & pemilih gaya", color = colors.onBackground)
            }
        }
    }
}

@Composable
private fun LabCard(title: String, desc: String, icon: Int, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(colors.primary.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(17.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
