package com.huvana.app.ui

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.AppUpdateInfo
import com.huvana.app.data.AppUpdateWorker
import com.huvana.app.data.BackupCode
import com.huvana.app.data.BackupRepository
import com.huvana.app.data.CrashGuard
import com.huvana.app.data.NotificationAccess
import com.huvana.app.data.NotificationCenter
import com.huvana.app.data.ReminderScheduler
import com.huvana.app.data.Translations
import com.huvana.app.data.UpdateCheckResult
import com.huvana.app.data.UpdateRepository
import com.huvana.app.ui.components.LiquidGlass
import com.huvana.app.ui.theme.ArabicFontFamily
import com.huvana.app.ui.components.HuvanaDockStyle
import com.huvana.app.ui.theme.HuvanaStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private const val PREVIEW_BISMILLAH = "بِسْمِ ٱللَّهِ ٱلرَّحْمَـٰنِ ٱلرَّحِيمِ"

private enum class NotificationPermissionAction { SEND_TEST }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    prefs: AppPreferences,
    onUpdateFound: (AppUpdateInfo) -> Unit,
    onOpenDocs: () -> Unit = {},
    onOpenFaq: () -> Unit = {},
    onOpenLab: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var checkingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var notificationStatus by remember { mutableStateOf<String?>(null) }
    var backupStatus by remember { mutableStateOf<String?>(null) }
    var showBackupCode by remember { mutableStateOf(false) }
    var backupCode by remember { mutableStateOf<String?>(null) }
    var generatingCode by remember { mutableStateOf(false) }
    var showRestoreCode by remember { mutableStateOf(false) }
    var restoreCodeInput by remember { mutableStateOf("") }
    var restoreBusy by remember { mutableStateOf(false) }
    var notificationAccess by remember { mutableStateOf(NotificationCenter.access(context)) }
    var updateNotificationAccess by remember {
        mutableStateOf(NotificationCenter.access(context, NotificationCenter.UPDATE_CHANNEL_ID))
    }
    var permissionAction by remember { mutableStateOf<NotificationPermissionAction?>(null) }
    var exactAllowed by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                runCatching {
                    context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
                }.getOrDefault(false)
        )
    }
    val currentVersion = remember { UpdateRepository.currentVersionName(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val exportJson = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        backupStatus = if (uri != null && runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(prefs.exportUserData().toByteArray()) } }.isSuccess) "Backup JSON tersimpan." else "Backup gagal disimpan."
    }
    val exportComplete = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        backupStatus = if (uri != null && runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(prefs.exportCompleteBackup().toByteArray()) }
        }.isSuccess) "Backup lengkap tersimpan." else "Backup gagal disimpan."
    }
    val exportPdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        backupStatus = if (uri != null && runCatching { context.contentResolver.openOutputStream(uri)?.use { BackupRepository.writePdf(it, prefs) } }.isSuccess) "PDF tersimpan." else "PDF gagal dibuat."
    }
    val importJson = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        backupStatus = if (uri != null && runCatching { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { prefs.importUserData(it.readText()) } ?: false }.getOrDefault(false)) "Backup berhasil dipulihkan." else "Berkas backup tidak valid."
    }
    val importComplete = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val restored = uri != null && runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { prefs.importCompleteBackup(it.readText()) } ?: false
        }.getOrDefault(false)
        backupStatus = if (restored) "Backup lengkap dipulihkan. Aplikasi dimuat ulang." else "Backup lengkap tidak valid."
        if (restored) (context as? Activity)?.recreate()
    }

    LaunchedEffect(Unit) {
        NotificationCenter.createChannels(context)
        notificationAccess = NotificationCenter.access(context)
        updateNotificationAccess = NotificationCenter.access(
            context,
            NotificationCenter.UPDATE_CHANNEL_ID
        )
        exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            runCatching {
                context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
            }.getOrDefault(false)
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notificationAccess = NotificationCenter.access(context)
                updateNotificationAccess = NotificationCenter.access(
                    context,
                    NotificationCenter.UPDATE_CHANNEL_ID
                )
                exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                    runCatching {
                        context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
                    }.getOrDefault(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = permissionAction
        permissionAction = null
        notificationAccess = NotificationCenter.access(context)
        updateNotificationAccess = NotificationCenter.access(
            context,
            NotificationCenter.UPDATE_CHANNEL_ID
        )
        if (granted) {
            AppUpdateWorker.runNow(context)
            if (action == NotificationPermissionAction.SEND_TEST) {
                notificationStatus = if (NotificationCenter.notifyDaily(context, test = true)) {
                    "Notifikasi uji dikirim. Jika tidak terlihat, periksa mode Jangan Ganggu atau pembatasan baterai."
                } else {
                    "Notifikasi masih diblokir oleh sistem."
                }
            }
        } else {
            notificationStatus = "Izin notifikasi ditolak. Buka pengaturan Android untuk mengaktifkannya."
        }
    }

    fun generateBackupCode() {
        if (generatingCode) return
        generatingCode = true
        scope.launch {
            val code = withContext(Dispatchers.IO) {
                runCatching { BackupCode.buildCode(prefs) }.getOrNull()
            }
            generatingCode = false
            if (code != null) {
                backupCode = code
                showBackupCode = true
            } else {
                backupStatus = "Kode backup gagal dibuat. Coba lagi."
            }
        }
    }

    fun copyBackupCode(code: String) {
        val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        runCatching { manager.setPrimaryClip(ClipData.newPlainText("Huvana backup", code)) }
        backupStatus = "Kode backup disalin ke papan klip."
    }

    fun restoreFromCode(code: String) {
        if (restoreBusy) return
        restoreBusy = true
        scope.launch {
            val restored = withContext(Dispatchers.IO) {
                runCatching {
                    val json = BackupCode.parseCode(code)
                    prefs.importCompleteBackup(json)
                }.getOrDefault(false)
            }
            restoreBusy = false
            if (restored) {
                showRestoreCode = false
                restoreCodeInput = ""
                backupStatus = "Kode backup berhasil dipulihkan. Aplikasi dimuat ulang."
                (context as? Activity)?.recreate()
            } else {
                backupStatus = "Kode backup tidak valid atau rusak."
            }
        }
    }

    fun sendTestNotification() {
        notificationAccess = NotificationCenter.access(context)
        when (notificationAccess) {
            NotificationAccess.GRANTED -> {
                notificationStatus = if (NotificationCenter.notifyDaily(context, test = true)) {
                    "Notifikasi uji dikirim. Jika tidak terlihat, periksa mode Jangan Ganggu atau pembatasan baterai."
                } else {
                    "Notifikasi uji gagal dikirim."
                }
            }
            NotificationAccess.PERMISSION_MISSING -> {
                permissionAction = NotificationPermissionAction.SEND_TEST
                prefs.markNotificationPermissionAsked()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }
            NotificationAccess.APP_BLOCKED,
            NotificationAccess.CHANNEL_BLOCKED -> {
                notificationStatus = "Notifikasi diblokir. Periksa pengaturan Android."
                NotificationCenter.openSettings(context)
            }
        }
    }

    fun pickReminderTime() {
        TimePickerDialog(
            context,
            { _, hour, minute ->
                prefs.updateReminder(true, hour, minute)
                ReminderScheduler.schedule(context, hour, minute)
                notificationStatus = "Pengingat harian dijadwalkan setiap pukul %02d:%02d.".format(hour, minute)
            },
            prefs.reminderHour,
            prefs.reminderMinute,
            true
        ).show()
    }

    fun checkUpdateNow() {
        if (checkingUpdate) return
        checkingUpdate = true
        updateStatus = null
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                UpdateRepository.checkForUpdate(context, force = true)
            }
            prefs.markUpdateChecked()
            checkingUpdate = false
            when (result) {
                is UpdateCheckResult.UpToDate -> {
                    updateStatus = "Kamu sudah menggunakan versi terbaru (v$currentVersion)."
                }
                is UpdateCheckResult.Available -> {
                    updateStatus = "Pembaruan ${result.info.tagName} tersedia."
                    onUpdateFound(result.info)
                }
                is UpdateCheckResult.Error -> {
                    updateStatus = result.message
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pengaturan",
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.onBackground,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        painter = painterResource(R.drawable.ic_close),
                        contentDescription = "Tutup",
                        tint = colors.onBackground
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            Text(
                text = "Tema",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeOption(label = "Sistem", selected = prefs.themeMode == "system", onClick = { prefs.updateThemeMode("system") })
                ThemeOption(label = "Terang", selected = prefs.themeMode == "light", onClick = { prefs.updateThemeMode("light") })
                ThemeOption(label = "Gelap", selected = prefs.themeMode == "dark", onClick = { prefs.updateThemeMode("dark") })
            }

            Spacer(Modifier.height(14.dp))
            SettingsSectionHeader("TAMPILAN & GAYA", "10 gaya dengan bentuk berbeda — bukan sekadar warna")
            Text("Gaya visual", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(8.dp))
            HuvanaStyles.forEach { style ->
                val selected = prefs.themeStyle == style.key
                Surface(
                    onClick = { prefs.updateThemeStyle(style.key) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) colors.primaryContainer else colors.surface,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant)
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                style.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onBackground
                            )
                            Text(
                                style.description,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = "Dipilih",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }

            Spacer(Modifier.height(14.dp))
            SettingsSectionHeader("NAVIGASI", "5 gaya dock + sembunyi saat gulir")
            Text("Gaya navigasi", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(8.dp))
            Text(
                "Bentuk dock bawah — sama seperti yang lagi tren di video-video desain UI. Bebas diganti kapan aja.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            HuvanaDockStyle.entries.forEach { dockStyle ->
                val selected = prefs.navStyle == dockStyle.key
                Surface(
                    onClick = { prefs.updateNavStyle(dockStyle.key) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) colors.primaryContainer else colors.surface,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) colors.primary else colors.outlineVariant)
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                dockStyle.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onBackground
                            )
                            Text(
                                dockStyle.hint,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = "Dipilih",
                                tint = colors.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
            SettingToggle(
                "Sembunyi saat gulir",
                "Dock turun saat kamu membaca, muncul lagi saat digulir balik",
                prefs.navHideOnScroll
            ) { prefs.updateNavHideOnScroll(it) }
            Spacer(Modifier.height(6.dp))
            TextButton(onClick = { prefs.resetStylePicker() }) {
                Text("Buka lagi pemilih gaya saat mulai", color = colors.onSurfaceVariant)
            }

            Spacer(Modifier.height(28.dp))
            SettingLabel(title = "Ukuran teks Arab", value = "${prefs.arabicSize.roundToInt()} sp")
            Slider(value = prefs.arabicSize, onValueChange = { prefs.updateArabicSize(it) }, valueRange = 20f..44f, colors = sliderColors())

            Spacer(Modifier.height(14.dp))
            SettingLabel(title = "Ukuran terjemahan", value = "${prefs.translationSize.roundToInt()} sp")
            Slider(value = prefs.translationSize, onValueChange = { prefs.updateTranslationSize(it) }, valueRange = 12f..24f, colors = sliderColors())

            Spacer(Modifier.height(22.dp))
            SettingsSectionHeader("AKSESIBILITAS & BACAAN", "Kenaman, ukuran teks, kontras")
            Text("Aksesibilitas", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(8.dp))
            SettingToggle("Kontras tinggi", "Pertegas perbedaan teks, garis, dan permukaan", prefs.highContrast) { prefs.updateAccessibility(highContrast = it) }
            Spacer(Modifier.height(8.dp))
            SettingToggle("Kontrol besar", "Area sentuh dan tombol lebih mudah digunakan", prefs.largeControls) { prefs.updateAccessibility(largeControls = it) }
            Spacer(Modifier.height(8.dp))
            SettingToggle("Kurangi animasi", "Nonaktifkan transisi dan efek gerak utama", prefs.reduceMotion) { prefs.updateAccessibility(reduceMotion = it) }
            Spacer(Modifier.height(8.dp))
            SettingToggle("Layar tetap menyala", "Cocok untuk membaca dan dzikir", prefs.keepScreenOn) { prefs.updateAccessibility(keepScreenOn = it) }
            Spacer(Modifier.height(10.dp))
            SettingLabel("Jarak baris teks Arab", "${"%.1f".format(prefs.arabicLineSpacing)}×")
            Slider(value = prefs.arabicLineSpacing, onValueChange = { prefs.updateAccessibility(lineSpacing = it) }, valueRange = 1.5f..2.5f, steps = 4, colors = sliderColors())

            Spacer(Modifier.height(20.dp))
            Text("Terjemahan", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Translations.all.forEach { option ->
                    FilterChip(
                        selected = prefs.translationId == option.id,
                        onClick = { prefs.updateTranslation(option.id) },
                        label = { Text(option.name) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (prefs.translationId == 33) "Terjemahan Kemenag RI tersedia offline."
                else "Terjemahan tambahan diambil online saat membaca. Kemenag RI tetap menjadi cadangan offline.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            SettingToggle("Tampilkan terjemahan", "Sembunyikan untuk mode fokus teks Arab", prefs.showTranslation) { prefs.updateShowTranslation(it) }
            Spacer(Modifier.height(10.dp))
            SettingToggle("Tajwid berwarna", "Warna hukum tajwid pada teks Arab", prefs.showTajweed) { prefs.updateShowTajweed(it) }
            Spacer(Modifier.height(10.dp))
            SettingToggle("Kata per kata", "Terjemahan tiap kata di bawah ayat", prefs.showWordByWord) { prefs.updateShowWordByWord(it) }
            Spacer(Modifier.height(10.dp))
            SettingToggle("Transliterasi Latin", "Tampilkan transliterasi per kata", prefs.showTransliteration) { prefs.updateShowTransliteration(it) }
            Spacer(Modifier.height(10.dp))
            SettingToggle("Audio per ayat", "Putar per ayat untuk sorot & lompat ayat", prefs.ayahAudioMode) { prefs.updateAyahAudioMode(it) }
            Spacer(Modifier.height(10.dp))
            SettingToggle("Ikuti ayat diputar", "Gulir otomatis ke ayat yang sedang dibaca", prefs.autoScrollAudio) { prefs.updateAutoScrollAudio(it) }

            Spacer(Modifier.height(10.dp))
            OfflineQuranCard(prefs = prefs)

            Spacer(Modifier.height(20.dp))
            SettingsSectionHeader("ADZAN & PENGINGAT", "Alarm layar penuh, izin, jam pengingat")
            Text("Izin & Pengingat", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Izin notifikasi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Dibutuhkan untuk pengingat harian, jadwal salat, dan kabar pembaruan. Kalau sudah aktif, ketuk untuk kirim notifikasi uji.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            permissionAction = NotificationPermissionAction.SEND_TEST
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            if (notificationAccess == NotificationAccess.GRANTED) {
                                "Sudah aktif - kirim uji notifikasi"
                            } else {
                                "Aktifkan izin notifikasi"
                            }
                        )
                    }
                    notificationStatus?.let {
                        Spacer(Modifier.height(8.dp))
                        Text(it, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Alarm presisi",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Supaya notifikasi jadwal salat muncul tepat di menitnya, bukan telat beberapa menit.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                                            .setData(Uri.parse("package:${context.packageName}"))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (exactAllowed) "Sudah diizinkan" else "Izinkan alarm presisi")
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(14.dp)) {
                    val fsiAllowed = NotificationCenter.canUseFullScreenIntent(context)
                    Text(
                        "Alarm layar penuh (adzan)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "Saat adzan berkumandang, layar menyala dan tampil penuh di atas layar kunci — geser ke atas untuk mematikan, seperti aplikasi jam alarm.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !fsiAllowed) {
                            Button(
                                onClick = { NotificationCenter.openFullScreenIntentSettings(context) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Izinkan tampil penuh")
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                val city = com.huvana.app.data.PrayerCities.byId(prefs.prayerCityId)
                                com.huvana.app.data.AdhanAlarmActivity.start(
                                    context = context,
                                    prayerLabel = "Subuh",
                                    city = "${city.name}, ${city.province}",
                                    timeLabel = "04:38",
                                    test = true
                                )
                            },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Uji alarm adzan")
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LiquidGlass(
                radius = 14.dp,
                tint = 0.06f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_notification),
                        contentDescription = null,
                        tint = colors.onBackground,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pengingat kangen", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                        Text(
                            "Selalu aktif. Muncul dengan suara setelah 12 jam tanpa membuka Huvana, lalu 1 hari, 2 hari, dan seterusnya.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.primaryContainer
                    ) {
                        Text(
                            "Bawaan",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("Pengingat harian", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(6.dp))
            LiquidGlass(
                radius = 14.dp,
                tint = 0.06f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_stat_huvana),
                        contentDescription = null,
                        tint = colors.onBackground,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Notifikasi baca harian", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                        Text(
                            "Selalu aktif, tidak bisa dimatikan. Dijadwalkan presisi dengan suara setiap pukul %02d:%02d.".format(
                                prefs.reminderHour,
                                prefs.reminderMinute
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = colors.primaryContainer
                    ) {
                        Text(
                            "Bawaan",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            LiquidGlass(
                onClick = { pickReminderTime() },
                radius = 14.dp,
                tint = 0.06f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_schedule),
                        contentDescription = null,
                        tint = colors.onBackground,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Waktu pengingat", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                        Text("Ketuk untuk mengubah jam", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                    }
                    Text(
                        "%02d:%02d".format(prefs.reminderHour, prefs.reminderMinute),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                }
            }
            if (prefs.reminderEnabled) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Jadwal disimpan oleh sistem dan dipulihkan otomatis setelah perangkat dinyalakan ulang.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            if (notificationAccess != NotificationAccess.GRANTED) {
                Spacer(Modifier.height(8.dp))
                LiquidGlass(
                    radius = 14.dp,
                    tint = 0.10f,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            when (notificationAccess) {
                                NotificationAccess.PERMISSION_MISSING -> "Izin notifikasi belum diberikan."
                                NotificationAccess.APP_BLOCKED -> "Semua notifikasi Huvana diblokir oleh Android."
                                NotificationAccess.CHANNEL_BLOCKED -> "Channel pengingat Huvana dinonaktifkan."
                                NotificationAccess.GRANTED -> ""
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onBackground
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = { NotificationCenter.openSettings(context) },
                            shape = CircleShape
                        ) { Text("Buka pengaturan notifikasi") }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { sendTestNotification() },
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                border = BorderStroke(1.dp, colors.outline)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_stat_huvana),
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Kirim notifikasi uji", color = colors.onBackground)
            }
            AnimatedVisibility(visible = !notificationStatus.isNullOrBlank()) {
                Text(
                    notificationStatus.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }

            Spacer(Modifier.height(22.dp))
            SettingsSectionHeader("BACKUP & DATA", "Semua data tersimpan lokal di perangkat")
            Text("Backup & Ekspor", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { generateBackupCode() }, modifier = Modifier.weight(1f), shape = CircleShape, enabled = !generatingCode) {
                    if (generatingCode) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Membuat…")
                    } else {
                        Text("Kode Backup")
                    }
                }
                OutlinedButton(onClick = { showRestoreCode = true }, modifier = Modifier.weight(1f), shape = CircleShape) { Text("Pulihkan Kode") }
            }
            Text(
                "Kode backup berisi seluruh progres dan pengaturan TERKINI saat dibuat: bacaan, streak, khatam, bookmark, catatan, hafalan, favorit, hingga tema. Tampilkan kode, salin atau unduh filenya, lalu simpan di tempat aman.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { exportJson.launch("Huvana-backup.json") }, modifier = Modifier.weight(1f), shape = CircleShape) { Text("Backup JSON") }
                OutlinedButton(onClick = { exportPdf.launch("Huvana-catatan.pdf") }, modifier = Modifier.weight(1f), shape = CircleShape) { Text("Ekspor PDF") }
            }
            OutlinedButton(onClick = { importJson.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.fillMaxWidth(), shape = CircleShape) { Text("Pulihkan backup") }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { exportComplete.launch("Huvana-backup-lengkap.json") }, modifier = Modifier.weight(1f), shape = CircleShape) { Text("Backup lengkap") }
                OutlinedButton(onClick = { importComplete.launch(arrayOf("application/json", "text/plain")) }, modifier = Modifier.weight(1f), shape = CircleShape) { Text("Pulihkan lengkap") }
            }
            Text("Backup lengkap mencakup seluruh pengaturan dan progres. Audio/cache tidak ikut disalin.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            AnimatedVisibility(!backupStatus.isNullOrBlank()) { Text(backupStatus.orEmpty(), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }

            Spacer(Modifier.height(22.dp))
            PreviewCard(prefs)

            Spacer(Modifier.height(24.dp))
            LiquidGlass(
                radius = 18.dp,
                tint = 0.06f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp).animateContentSize()) {
                    Text("TENTANG & DUKUNGAN", style = MaterialTheme.typography.labelSmall, letterSpacing = 1.4.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(10.dp))
                    AboutRow("Nama aplikasi", "Huvana")
                    Spacer(Modifier.height(6.dp))
                    AboutRow("Versi", currentVersion)
                    Spacer(Modifier.height(6.dp))
                    AboutRow("Pembuat", "Barz")
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "HUBUNGI DEVELOPER",
                        style = MaterialTheme.typography.labelSmall,
                        letterSpacing = 1.4.sp,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    BrandContactRow("WhatsApp", "+62 858-8704-7505", R.drawable.ic_wa, 0xFF25D366) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/6285887047505")))
                    }
                    BrandContactRow("Telegram", "@top1boysss", R.drawable.ic_tg, 0xFF229ED9) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/top1boysss")))
                    }
                    BrandContactRow("TikTok", "@barzwlee", R.drawable.ic_tiktok, 0xFF111111) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.tiktok.com/@barzwlee")))
                    }
                    BrandContactRow("GitHub", "barz-dev/huvana-android", R.drawable.ic_github, 0xFF2B3137) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/barz-dev/huvana-android")))
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://barz.web.id/huvana"))) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Icon(painterResource(R.drawable.ic_web), null, tint = colors.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Website & Dokumentasi Online", color = colors.onBackground)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenDocs,
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Icon(painterResource(R.drawable.ic_doc), null, tint = colors.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Dokumentasi (offline)", color = colors.onBackground)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenLab,
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Icon(painterResource(R.drawable.ic_flask), null, tint = colors.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Lab Uji Coba (diagnostik)", color = colors.onBackground)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onOpenFaq,
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Icon(painterResource(R.drawable.ic_flask), null, tint = colors.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("FAQ", color = colors.onBackground)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Aplikasi Al-Qur'an untuk membaca dengan tenang, mendengarkan murottal, dan menjaga ritme mengaji dengan Timer Ngaji.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = {
                            prefs.resetOnboarding()
                            onDismiss()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.outline)
                    ) {
                        Text("Panduan Huvana", color = colors.onBackground)
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(
                        onClick = { checkUpdateNow() },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, colors.outline),
                        enabled = !checkingUpdate
                    ) {
                        if (checkingUpdate) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onBackground)
                            Spacer(Modifier.width(8.dp))
                            Text("Memeriksa…", color = colors.onBackground)
                        } else {
                            Icon(painter = painterResource(R.drawable.ic_arrow_forward), contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.onBackground)
                            Spacer(Modifier.width(8.dp))
                            Text("Periksa pembaruan", color = colors.onBackground)
                        }
                    }
                    AnimatedVisibility(visible = !updateStatus.isNullOrBlank()) {
                        Text(
                            text = updateStatus.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(top = 10.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Pembaruan diperiksa otomatis saat aplikasi dibuka. APK terbaru dapat diunduh dan dipasang langsung dari aplikasi, tanpa perlu membuka GitHub.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant.copy(alpha = 0.8f)
                    )
                    if (updateNotificationAccess != NotificationAccess.GRANTED) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Notifikasi pembaruan sedang diblokir oleh Android.",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onBackground
                        )
                        TextButton(
                            onClick = {
                                NotificationCenter.openSettings(
                                    context,
                                    NotificationCenter.UPDATE_CHANNEL_ID
                                )
                            }
                        ) {
                            Text("Periksa channel pembaruan", color = colors.onBackground)
                        }
                    }

                    // ---- Laporan masalah (crash otomatis) ----
                    Spacer(Modifier.height(16.dp))
                    var crashReport by remember { mutableStateOf<String?>(null) }
                    var crashVisible by remember { mutableStateOf(CrashGuard.hasCrash(context)) }
                    Text(
                        "Laporkan masalah",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (crashVisible) {
                            "Huvana tercatat pernah keluar mendadak. Detail teknisnya siap dibagikan supaya cepat diperbaiki."
                        } else {
                            "Tidak ada catatan error. Kalau aplikasi tiba-tiba keluar, buka bagian ini lagi lalu bagikan laporannya."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    if (crashVisible) {
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val report = crashReport ?: CrashGuard.report(context).orEmpty()
                                    crashReport = report
                                    runCatching {
                                        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                                            .setPrimaryClip(ClipData.newPlainText("Huvana laporan", report))
                                    }
                                    updateStatus = "Laporan error disalin. Tempel ke chat developer."
                                },
                                modifier = Modifier.weight(1f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.outline)
                            ) { Text("Salin", color = colors.onBackground) }
                            OutlinedButton(
                                onClick = {
                                    val report = crashReport ?: CrashGuard.report(context).orEmpty()
                                    crashReport = report
                                    runCatching {
                                        context.startActivity(
                                            Intent.createChooser(
                                                Intent(Intent.ACTION_SEND)
                                                    .setType("text/plain")
                                                    .putExtra(Intent.EXTRA_SUBJECT, "Laporan masalah Huvana")
                                                    .putExtra(Intent.EXTRA_TEXT, report),
                                                "Bagikan laporan"
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = CircleShape,
                                border = BorderStroke(1.dp, colors.outline)
                            ) { Text("Bagikan", color = colors.onBackground) }
                            TextButton(
                                onClick = {
                                    CrashGuard.clear(context)
                                    crashVisible = false
                                    crashReport = null
                                }
                            ) { Text("Hapus", color = colors.onSurfaceVariant) }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = colors.onBackground, contentColor = colors.background)
            ) {
                Text("Selesai", modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }

    if (showBackupCode) {
        val code = backupCode.orEmpty()
        AlertDialog(
            onDismissRequest = { showBackupCode = false },
            title = { Text("Kode Backup") },
            text = {
                Column {
                    Text(
                        "Kode ini berisi SEMUA progres dan pengaturan terkini. Salin, atau unduh sebagai file, lalu simpan di tempat aman.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        color = colors.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        SelectionContainer {
                            Text(
                                code,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                color = colors.onBackground,
                                modifier = Modifier
                                    .padding(12.dp)
                                    .heightIn(max = 240.dp)
                                    .verticalScroll(rememberScrollState())
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { copyBackupCode(code) }, shape = CircleShape) { Text("Salin Kode") }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = { exportComplete.launch("Huvana-backup-lengkap.json") }) { Text("Unduh File") }
                    TextButton(onClick = { showBackupCode = false }) { Text("Tutup") }
                }
            }
        )
    }

    if (showRestoreCode) {
        AlertDialog(
            onDismissRequest = { if (!restoreBusy) showRestoreCode = false },
            title = { Text("Pulihkan dari Kode") },
            text = {
                Column {
                    Text(
                        "Tempel kode backup yang pernah kamu salin. Seluruh pengaturan dan progres akan diganti dengan isi kode.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = restoreCodeInput,
                        onValueChange = { restoreCodeInput = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp),
                        enabled = !restoreBusy,
                        placeholder = { Text("HV1.AAAA-BBBB-…") },
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { restoreFromCode(restoreCodeInput) },
                    shape = CircleShape,
                    enabled = !restoreBusy && restoreCodeInput.isNotBlank()
                ) {
                    if (restoreBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = colors.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Memulihkan…")
                    } else {
                        Text("Pulihkan")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!restoreBusy) showRestoreCode = false }) { Text("Batal") }
            }
        )
    }

}

@Composable
private fun ContactRow(label: String, value: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = colors.primary, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
    }
}



/** Kartu unduhan offline Al-Qur'an: progres "invis", pindai Wi-Fi, lanjut/batal. */
@Composable
private fun OfflineQuranCard(prefs: com.huvana.app.data.AppPreferences) {
    val colors = MaterialTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    var downloaded by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(0)
    }
    var storage by androidx.compose.runtime.remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            downloaded = com.huvana.app.data.QuranOfflineManager.downloadedSurahCount(context)
            storage = com.huvana.app.data.QuranOfflineManager.storageBytes(context)
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceVariant,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                "Audio Al-Qur'an offline",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "Unduh otomatis di latar belakang tanpa suara & tanpa notifikasi \u2014 saat surah dibuka, murottal langsung siap offline. Berjalan pelan supaya tidak mengganggu.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "$downloaded/114 surah tersimpan \u00b7 " +
                    com.huvana.app.data.QuranOfflineManager.usageLabel(storage),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.primary
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingToggle(
                    "Unduh otomatis",
                    "Lanjutkan mengunduh sisa surah",
                    prefs.quranOfflineAuto
                ) {
                    prefs.updateQuranOffline(auto = it)
                    if (it) com.huvana.app.data.QuranOfflineManager.startAutoDownload(context)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SettingToggle(
                    "Hanya Wi-Fi",
                    "Lewati unduhan saat pakai kuota seluler",
                    prefs.quranOfflineWifiOnly
                ) {
                    prefs.updateQuranOffline(wifiOnly = it)
                    if (prefs.quranOfflineAuto) com.huvana.app.data.QuranOfflineManager.startAutoDownload(context)
                }
            }
            if (prefs.quranOfflineAuto && downloaded < 114) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Antrean berjalan di latar belakang (sekitar 1 GB untuk semua surah).",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(top = 22.dp, bottom = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelSmall,
            letterSpacing = 1.6.sp,
            fontWeight = FontWeight.Bold,
            color = colors.primary
        )
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BrandContactRow(label: String, value: String, iconRes: Int, brand: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(androidx.compose.ui.graphics.Color(brand), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = label,
                tint = androidx.compose.ui.graphics.Color.White,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodySmall, color = colors.primary, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = colors.onBackground)
    }
}

@Composable
private fun SettingToggle(title: String, subtitle: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
            Spacer(Modifier.height(2.dp))
            Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = { onCheckedChange(it) },
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.background,
                checkedTrackColor = colors.onBackground,
                checkedBorderColor = colors.onBackground,
                uncheckedThumbColor = colors.onSurfaceVariant,
                uncheckedTrackColor = colors.surfaceVariant,
                uncheckedBorderColor = colors.outline
            )
        )
    }
}

@Composable
private fun ThemeOption(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) colors.onBackground else Color.Transparent,
        contentColor = if (selected) colors.background else colors.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, colors.outline)
    ) {
        Text(text = label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SettingLabel(title: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text = title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        Text(text = value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.onBackground,
    activeTrackColor = MaterialTheme.colorScheme.onBackground,
    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
)

@Composable
private fun PreviewCard(prefs: AppPreferences) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        radius = 20.dp,
        tint = 0.10f
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text(
                    text = PREVIEW_BISMILLAH,
                    fontFamily = ArabicFontFamily,
                    fontSize = prefs.arabicSize.sp,
                    lineHeight = (prefs.arabicSize * 1.9f).sp,
                    color = colors.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (prefs.showTranslation) {
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Dengan nama Allah Yang Maha Pengasih, Maha Penyayang.",
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = prefs.translationSize.sp, lineHeight = (prefs.translationSize * 1.6f).sp),
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
