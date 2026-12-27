package com.huvana.app.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.huvana.app.R
import com.huvana.app.data.QuranRepository
import com.huvana.app.data.Reciter
import com.huvana.app.data.Reciters
import com.huvana.app.model.SurahMeta
import com.huvana.app.data.formatDuration
import com.huvana.app.data.lyric.LyricVideoHistory
import com.huvana.app.data.lyric.LyricVideoJob
import com.huvana.app.data.lyric.LyricVideoService
import com.huvana.app.data.lyric.LyricVideoSpec
import com.huvana.app.data.lyric.LyricVideoState
import com.huvana.app.data.lyric.label
import com.huvana.app.ui.components.LiquidGlass
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricVideoScreen(
    initialSurah: Int,
    onBack: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current

    var step by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var surahs by remember { mutableStateOf<List<SurahMeta>>(emptyList()) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var selectedSurah by remember { mutableStateOf<SurahMeta?>(null) }
    var selectedReciter by remember { mutableStateOf<Reciter?>(null) }
    var fullRange by rememberSaveable { mutableStateOf(true) }
    var rangeFrom by rememberSaveable { mutableIntStateOf(1) }
    var rangeTo by rememberSaveable { mutableIntStateOf(1) }

    val uiState by LyricVideoService.uiState.collectAsStateWithLifecycle()
    var history by remember { mutableStateOf(LyricVideoHistory.all(context)) }
    var pendingDelete by remember { mutableStateOf<LyricVideoJob?>(null) }
    var pendingSaveJob by remember { mutableStateOf<LyricVideoJob?>(null) }
    var saveStatus by remember { mutableStateOf<String?>(null) }
    var showBatteryDialog by remember { mutableStateOf(false) }
    // Jangan mulai render saat dialog sistem (izin baterai) masih menutupi
    // aplikasi — sistem bisa menganggap Huvana berada di latar belakang dan
    // menolak foreground service (itu penyebab FC saat menekan Buat Video).
    // Tandai saja, lalu mulai begitu pengguna kembali ke layar.
    var pendingStartAfterResume by rememberSaveable { mutableStateOf(false) }

    val legacyWriteLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val job = pendingSaveJob
        pendingSaveJob = null
        saveStatus = if (granted && job != null) {
            saveVideoToPublicStorage(context, job)
        } else {
            "Izin penyimpanan ditolak. Gunakan Bagikan untuk menyimpan video."
        }
    }

    fun refresh() {
        history = LyricVideoHistory.all(context)
    }

    fun startNow() {
        val surah = selectedSurah ?: return
        val reciter = selectedReciter ?: return
        val spec = LyricVideoSpec(
            surah = surah.number,
            surahName = surah.latinName,
            surahArabic = surah.nameArabic,
            ayahFrom = if (fullRange) 1 else rangeFrom.coerceAtLeast(1),
            ayahTo = if (fullRange) surah.ayahCount else rangeTo.coerceAtMost(surah.ayahCount),
            reciterId = reciter.id,
            reciterName = reciter.name
        )
        runCatching { LyricVideoService.start(context, spec) }
        refresh()
        step = 2
    }

    fun resumePendingStart() {
        if (!pendingStartAfterResume) return
        pendingStartAfterResume = false
        val powerManager = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
        val exempt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else true
        if (exempt) startNow() else showBatteryDialog = true
    }

    fun requestBackgroundThenStart() {
        val powerManager = context.getSystemService(android.content.Context.POWER_SERVICE) as? PowerManager
        val exempt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
        } else true
        if (exempt) startNow() else showBatteryDialog = true
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> requestBackgroundThenStart() }

    fun beginCreation() {
        val granted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else true
        if (granted) requestBackgroundThenStart() else notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    fun trySaveVideo(job: LyricVideoJob): String {
        val file = job.filePath?.let { File(it) }?.takeIf { it.exists() }
        if (file == null) return "File video tidak ditemukan."
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveVideoViaMediaStore(context, file)
        } else if (
            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            saveVideoToPublicStorage(context, job)
        } else {
            pendingSaveJob = job
            legacyWriteLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            "Menunggu izin penyimpanan…"
        }
    }

    LaunchedEffect(Unit) {
        // Riwayat yang tertahan "Menyiapkan/Membuat video" dari sesi sebelumnya
        // (mis. aplikasi dimatikan sistem saat render) ditandai gagal agar
        // pengguna bisa menekan Coba lagi — bukan melihat progres maya selamanya.
        // Dilewati bila service sedang benar-benar menjalankan pekerjaan.
        if (!LyricVideoService.uiState.value.active) {
            LyricVideoHistory.markAllStaleAsFailed(context)
        }
        try {
            surahs = QuranRepository.getSurahs(context)
            if (initialSurah in 1..114) {
                selectedSurah = surahs.firstOrNull { it.number == initialSurah }
                if (selectedSurah != null) step = 1
            }
        } catch (_: Throwable) {
            loadError = "Data surah tidak dapat dibuka."
        }
    }
    LaunchedEffect(Unit) {
        LyricVideoService.uiState.collect { refresh() }
    }

    // Mulai render hanya saat pengguna sudah kembali di layar (setelah dialog
    // izin baterai tertutup). Di sinilah aman memulai foreground service.
    val lifecycleOwner = LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumePendingStart()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val filtered = remember(surahs, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) surahs else surahs.filter {
            it.latinName.lowercase(Locale.ROOT).contains(q) ||
                it.translation.lowercase(Locale.ROOT).contains(q) ||
                it.nameArabic.contains(query.trim()) ||
                it.number.toString() == q
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentPadding = PaddingValues(bottom = 40.dp)
        ) {
            item(key = "topbar") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Kembali",
                            tint = colors.onBackground
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(
                            "Verse Studio",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.onBackground
                        )
                        Text(
                            "Video lirik murottal + teks ayat siap dibagikan",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            item(key = "steps") { StepIndicator(step) }

            if (uiState.active) {
                item(key = "active") {
                    ActiveJobCard(
                        state = uiState,
                        onCancel = { LyricVideoService.cancel(context) }
                    )
                }
            }

            when (step) {
                0 -> {
                    item(key = "intro") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                "Mau surat apa?",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onBackground
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Semua ayat surah pilihanmu diputar dengan suara qari, dipadukan teks Arab dan terjemahannya.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                placeholder = { Text("Cari surah (mis. Al-Ikhlas atau 112)") },
                                singleLine = true
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    if (loadError != null) {
                        item(key = "err") {
                            Text(
                                loadError.orEmpty(),
                                color = colors.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                        }
                    }
                    items(filtered, key = { it.number }) { surah ->
                        SurahRow(
                            surah = surah,
                            selected = selectedSurah?.number == surah.number,
                            onClick = {
                                selectedSurah = surah
                                fullRange = true
                                rangeFrom = 1
                                rangeTo = surah.ayahCount
                                step = 1
                            }
                        )
                    }
                }

                1 -> {
                    item(key = "qari_title") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                "Mau suara siapa?",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onBackground
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Qari untuk video: ${selectedSurah?.latinName.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                    items(Reciters.all, key = { it.id }) { reciter ->
                        ReciterRow(
                            reciter = reciter,
                            selected = selectedReciter?.id == reciter.id,
                            onClick = { selectedReciter = reciter }
                        )
                    }
                    item(key = "qari_actions") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Spacer(Modifier.height(14.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { step = 0 },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape
                                ) { Text("Kembali") }
                                Button(
                                    onClick = { step = 2 },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape,
                                    enabled = selectedReciter != null
                                ) { Text("Lanjut") }
                            }
                        }
                    }
                }

                else -> {
                    item(key = "compose_title") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                "Siap dibuat",
                                style = MaterialTheme.typography.headlineSmall,
                                color = colors.onBackground
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Cek pilihanmu, lalu tekan Buat Video. Proses berjalan di latar belakang — kamu bebas keluar dari aplikasi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                            Spacer(Modifier.height(14.dp))
                            LiquidGlass(radius = 18.dp, tint = 0.05f, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(16.dp)) {
                                    SummaryRow(
                                        "Surah",
                                        "${selectedSurah?.latinName.orEmpty()} (${selectedSurah?.ayahCount ?: 0} ayat)"
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    SummaryRow("Qari", selectedReciter?.name.orEmpty())
                                    Spacer(Modifier.height(6.dp))
                                    SummaryRow(
                                        "Rentang",
                                        if (fullRange) "Seluruh surah" else "Ayat $rangeFrom–$rangeTo"
                                    )
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                    item(key = "range") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = fullRange,
                                    onClick = { fullRange = true },
                                    label = { Text("Seluruh surah") }
                                )
                                FilterChip(
                                    selected = !fullRange,
                                    onClick = {
                                        fullRange = false
                                        rangeFrom = 1
                                        rangeTo = selectedSurah?.ayahCount ?: 1
                                    },
                                    label = { Text("Pilih rentang") }
                                )
                            }
                            if (!fullRange && selectedSurah != null) {
                                val count = selectedSurah!!.ayahCount
                                Text(
                                    "Dari ayat $rangeFrom",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onBackground,
                                    modifier = Modifier.padding(top = 10.dp)
                                )
                                Slider(
                                    value = rangeFrom.toFloat(),
                                    onValueChange = { value ->
                                        val newFrom = value.toInt().coerceIn(1, count)
                                        rangeFrom = newFrom
                                        if (rangeTo < newFrom) rangeTo = newFrom
                                    },
                                    valueRange = 1f..count.toFloat(),
                                    steps = (count - 1).coerceAtLeast(0),
                                    colors = sliderColors()
                                )
                                Text(
                                    "Sampai ayat $rangeTo",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.onBackground
                                )
                                Slider(
                                    value = rangeTo.toFloat(),
                                    onValueChange = { value ->
                                        val newTo = value.toInt().coerceIn(1, count)
                                        rangeTo = newTo
                                        if (newTo < rangeFrom) rangeFrom = newTo
                                    },
                                    valueRange = 1f..count.toFloat(),
                                    steps = (count - 1).coerceAtLeast(0),
                                    colors = sliderColors()
                                )
                            }
                            val plannedAyah = if (fullRange) selectedSurah?.ayahCount ?: 0 else (rangeTo - rangeFrom + 1)
                            val note = when {
                                plannedAyah >= 60 -> "Surah panjang: proses bisa mencapai belasan menit dan file besar. Huvana tetap mengerjakan di latar belakang."
                                plannedAyah >= 20 -> "Proses ±beberapa menit tergantung qari dan perangkat."
                                else -> "Video pendek, proses cepat."
                            }
                            Text(
                                note,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    item(key = "create") {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Button(
                                onClick = { beginCreation() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp),
                                shape = RoundedCornerShape(26.dp),
                                enabled = selectedSurah != null && selectedReciter != null
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_video),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Buat Video Lirik")
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { step = 1 },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape
                                ) { Text("Ganti qari") }
                                OutlinedButton(
                                    onClick = { step = 0 },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape
                                ) { Text("Ganti surah") }
                            }
                            saveStatus?.let {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    it,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Setiap video diberi tanda kecil \"Huvana\" di sudut kanan atas dan teks \"barz-developer\" transparan di sudut kiri atas sebagai penanda pembuat aplikasi — keduanya kecil dan tidak menutupi lirik.",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item(key = "history_title") {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(24.dp))
                    Text("Riwayat video", style = MaterialTheme.typography.titleMedium, color = colors.onBackground)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Putar, unduh ke galeri, atau bagikan video yang sudah jadi.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                }
            }
            if (history.isEmpty()) {
                item(key = "history_empty") {
                    Text(
                        "Belum ada video. Video yang selesai dibuat otomatis muncul di sini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            } else {
                items(history, key = { it.id }) { job ->
                    HistoryCard(
                        job = job,
                        onPlay = { playVideo(context, job) },
                        onShare = { shareVideo(context, job) },
                        onSave = { saveStatus = trySaveVideo(job) },
                        onDelete = { pendingDelete = job },
                        onRetry = if (job.state == LyricVideoState.FAILED) {
                            {
                                runCatching { LyricVideoService.start(context, job.toSpec()) }
                                refresh()
                            }
                        } else null
                    )
                }
            }
        }

        pendingDelete?.let { job ->
            AlertDialog(
                onDismissRequest = { pendingDelete = null },
                title = { Text("Hapus video?") },
                text = { Text("Video ${job.surahName} (${job.reciterName}) akan dihapus dari perangkat.") },
                confirmButton = {
                    Button(onClick = {
                        LyricVideoHistory.remove(context, job.id)
                        pendingDelete = null
                        refresh()
                    }) { Text("Hapus") }
                },
                dismissButton = {
                    OutlinedButton(onClick = { pendingDelete = null }) { Text("Batal") }
                }
            )
        }

        if (showBatteryDialog) {
            AlertDialog(
                onDismissRequest = {
                    showBatteryDialog = false
                    startNow()
                },
                title = { Text("Izinkan latar belakang") },
                text = {
                    Text(
                        "Agar pembuatan video tidak berhenti saat layar mati atau aplikasi berada di latar belakang, izinkan Huvana berjalan tanpa pembatasan baterai. Pengingat notifikasi harian juga jadi lebih andal dengan izin ini."
                    )
                },
                confirmButton = {
                    Button(onClick = {
                        showBatteryDialog = false
                        runCatching {
                            context.startActivity(
                                Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                                    .setData(Uri.parse("package:${context.packageName}"))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                        // JANGAN langsung startNow() di sini: dialog sistem masih
                        // menutupi aplikasi sehingga foreground service bisa
                        // ditolak (FC). Mulai setelah pengguna kembali ke layar.
                        pendingStartAfterResume = true
                    }) { Text("Izinkan & Buat") }
                },
                dismissButton = {
                    OutlinedButton(onClick = {
                        showBatteryDialog = false
                        startNow()
                    }) { Text("Buat saja") }
                }
            )
        }
    }
}

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = MaterialTheme.colorScheme.onBackground,
    activeTrackColor = MaterialTheme.colorScheme.onBackground,
    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
)

@Composable
private fun StepIndicator(step: Int) {
    val colors = MaterialTheme.colorScheme
    val labels = listOf("Surah", "Qari", "Buat")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == step
            val done = index < step
            Surface(
                shape = CircleShape,
                color = when {
                    active -> colors.onBackground
                    done -> colors.primaryContainer
                    else -> colors.surfaceVariant
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    "${index + 1}. $label",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) colors.background else colors.onBackground,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SurahRow(surah: SurahMeta, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                surah.number.toString(),
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant,
                modifier = Modifier.width(34.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "${surah.latinName} · ${surah.translation}",
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${surah.ayahCount} ayat · ${surah.place}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                surah.nameArabic,
                style = MaterialTheme.typography.titleMedium,
                color = colors.onBackground
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReciterRow(reciter: Reciter, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 4.dp),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) colors.primaryContainer else colors.surfaceVariant.copy(alpha = 0.6f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_headphones),
                contentDescription = null,
                tint = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(reciter.name, style = MaterialTheme.typography.titleSmall, color = colors.onBackground)
                Text(reciter.style, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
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
}

@Composable
private fun SummaryRow(label: String, value: String) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = colors.onSurfaceVariant,
            modifier = Modifier.width(84.dp)
        )
        Text(
            value,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActiveJobCard(state: com.huvana.app.data.lyric.LyricVideoUiState, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 20.dp)) {
        LiquidGlass(radius = 18.dp, tint = 0.08f, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${state.surahName} · ${state.reciterName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.onBackground,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedButton(
                        onClick = onCancel,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                    ) { Text("Batal") }
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { state.progress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = colors.primary,
                    trackColor = colors.outlineVariant
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "${state.stage} · ${state.progress}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
                Text(
                    "Proses berjalan di latar belakang. Aman untuk keluar dari aplikasi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryCard(
    job: LyricVideoJob,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onRetry: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val file = job.filePath?.let { File(it) }?.takeIf { it.exists() }
    val dateFormat = remember { SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault()) }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        LiquidGlass(radius = 18.dp, tint = 0.05f, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_video),
                        contentDescription = null,
                        tint = colors.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${job.surahName} · ${job.reciterName}",
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Ayat ${job.ayahFrom}–${job.ayahTo} · ${dateFormat.format(Date(job.createdAtMs))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (job.state == LyricVideoState.DONE) colors.primaryContainer else colors.surfaceVariant
                    ) {
                        Text(
                            job.state.label(),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (job.state == LyricVideoState.QUEUED ||
                    job.state == LyricVideoState.PREPARING ||
                    job.state == LyricVideoState.RENDERING
                ) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { job.progress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp),
                        color = colors.primary,
                        trackColor = colors.outlineVariant
                    )
                    Text(
                        "${job.stage} · ${job.progress}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                if (job.state == LyricVideoState.FAILED) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        job.error ?: "Gagal dibuat.",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.error
                    )
                    if (onRetry != null) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onRetry,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                        ) { Text("Coba lagi") }
                    }
                }
                if (job.state == LyricVideoState.DONE) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        listOfNotNull(
                            if (job.durationMs > 0) "Durasi ${formatDuration(job.durationMs)}" else null,
                            if (job.fileSizeBytes > 0) String.format(Locale.US, "%.1f MB", job.fileSizeBytes / 1_048_576.0) else null
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onPlay,
                            enabled = file != null,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_play),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Putar")
                        }
                        OutlinedButton(
                            onClick = onSave,
                            enabled = file != null,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) { Text("Unduh") }
                        OutlinedButton(
                            onClick = onShare,
                            enabled = file != null,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_share),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Bagikan")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    androidx.compose.material3.TextButton(onClick = onDelete) {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Hapus",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Penyimpanan & pembagian video
// ---------------------------------------------------------------------------

private fun saveVideoToPublicStorage(context: android.content.Context, job: LyricVideoJob): String {
    val file = job.filePath?.let { File(it) } ?: return "File video tidak ditemukan."
    if (!file.exists()) return "File video tidak ditemukan."
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        saveVideoViaMediaStore(context, file)
    } else {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES), "Huvana Video Lirik")
        if (!dir.exists() && !dir.mkdirs()) return "Gagal membuat folder tujuan."
        val target = File(dir, file.name)
        try {
            file.copyTo(target, overwrite = true)
            android.media.MediaScannerConnection.scanFile(
                context, arrayOf(target.absolutePath), arrayOf("video/mp4"), null
            )
            "Tersimpan di Movies/Huvana Video Lirik."
        } catch (e: Throwable) {
            "Gagal menyimpan: ${e.message ?: "tidak diketahui"}"
        }
    }
}

private fun saveVideoViaMediaStore(context: android.content.Context, file: File): String {
    return try {
        val resolver = context.contentResolver
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(android.provider.MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(android.provider.MediaStore.Video.Media.RELATIVE_PATH, "Movies/Huvana Video Lirik")
            put(android.provider.MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = android.provider.MediaStore.Video.Media
            .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = resolver.insert(collection, values) ?: return "Gagal menyimpan video."
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out, 64 * 1024) }
        } ?: return "Gagal menyimpan video."
        values.clear()
        values.put(android.provider.MediaStore.Video.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        "Tersimpan di Galeri · Movies/Huvana Video Lirik."
    } catch (e: Throwable) {
        "Gagal menyimpan: ${e.message ?: "tidak diketahui"}"
    }
}

private fun videoUri(context: android.content.Context, job: LyricVideoJob): Uri? {
    val file = job.filePath?.let { File(it) }?.takeIf { it.exists() } ?: return null
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}

private fun playVideo(context: android.content.Context, job: LyricVideoJob) {
    val uri = videoUri(context, job) ?: return
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "video/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private fun shareVideo(context: android.content.Context, job: LyricVideoJob) {
    val uri = videoUri(context, job) ?: return
    val intent = Intent(Intent.ACTION_SEND)
        .setType("video/mp4")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(
            Intent.EXTRA_TEXT,
            "${job.surahName} ${job.ayahFrom}-${job.ayahTo} · ${job.reciterName} · Video Lirik dari Huvana"
        )
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    intent.clipData = ClipData.newRawUri("video", uri)
    runCatching {
        context.startActivity(
            Intent.createChooser(intent, "Bagikan video lirik")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
