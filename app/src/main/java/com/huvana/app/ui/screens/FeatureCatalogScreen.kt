package com.huvana.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.R
import com.huvana.app.ui.components.GlassCard
import com.huvana.app.ui.components.GlassPill

private data class CatalogCategory(
    val title: String,
    val icon: Int,
    val features: List<String>
)

private val coreIdentity = listOf(
    "Quran Reader", "Quran Audio", "Qari Library", "SyncVerse",
    "Hifz & Murojaah", "Tajwid & Tahsin", "Daily Worship", "Khatam Planner",
    "Verse Studio", "Islamic Library", "Tilawah Analytics"
)

private val catalogCategories = listOf(
    CatalogCategory(
        "Al-Qur'an", R.drawable.ic_book_open,
        listOf(
            "114 Surah", "30 Juz", "604 Halaman Mushaf", "Daftar Ayat", "Ayat Arab",
            "Terjemahan Indonesia", "Transliterasi Latin", "Terjemahan per Kata (Word by Word)",
            "Tafsir Ayat", "Asbabun Nuzul", "Makkiyah & Madaniyah", "Nomor Halaman", "Nomor Juz",
            "Hizb", "Rub", "Manzil", "Pencarian Surah", "Pencarian Ayat", "Pencarian Arti",
            "Pencarian Nomor Ayat", "Last Read", "Auto Scroll", "Auto Page", "Mode Mushaf",
            "Mode Reading", "Fullscreen Reader", "Focus Reading", "Multi Translation", "Copy Ayat",
            "Share Ayat", "Ayat Favorit"
        )
    ),
    CatalogCategory(
        "Qari & Audio", R.drawable.ic_headphones,
        listOf(
            "Koleksi Qari", "Mishary Rashid Alafasy", "Abdul Basit", "Maher Al-Muaiqly",
            "Abdurrahman As-Sudais", "Mahmoud Khalil Al-Husary", "Saad Al-Ghamdi", "Hani Ar-Rifai",
            "Yasser Al-Dosari", "Nasser Al-Qatami", "Muhammad Ayyub", "Minshawi",
            "Pilihan Qari per Surah", "Audio per Ayat", "Audio per Surah", "Audio per Juz",
            "Playlist Murottal", "Audio Queue", "Repeat Ayat", "Repeat Rentang Ayat", "Repeat Surah",
            "Repeat Juz", "Auto Next Ayat", "Auto Next Surah", "Playback Speed", "Sleep Timer",
            "Background Playback", "Lock Screen Controls", "Notification Media Controls",
            "Floating Mini Player", "Waveform Animation", "Audio Progress", "Audio History",
            "Favorite Qari", "Download Audio", "Audio Offline", "Download Manager",
            "Audio Quality Selection", "Continue Listening"
        )
    ),
    CatalogCategory(
        "SyncVerse & Sinkronisasi Audio", R.drawable.ic_stat_huvana,
        listOf(
            "SyncVerse", "Live Ayat Highlight", "Auto Scroll mengikuti Audio",
            "Sinkronisasi Timestamp Ayat", "Auto Next Ayat", "Klik Ayat untuk Memutar Audio",
            "Repeat Ayat Otomatis", "Pengaturan Jeda Antar Ayat", "Terjemahan Mengikuti Audio",
            "Transliterasi Mengikuti Audio", "Mode Membaca Sambil Mendengarkan",
            "Sinkronisasi Audio dan Mushaf"
        )
    ),
    CatalogCategory(
        "Bookmark & Catatan", R.drawable.ic_bookmark,
        listOf(
            "Bookmark Ayat", "Bookmark Surah", "Folder Bookmark", "Kategori Bookmark", "Tag Bookmark",
            "Catatan Pribadi", "Catatan per Ayat", "Highlight Ayat", "Koleksi Ayat Pribadi",
            "Favorit Surah", "Favorit Ayat", "Riwayat Bacaan", "Riwayat Pencarian",
            "Riwayat Bookmark", "Share Ayat", "Copy Ayat", "Export Catatan"
        )
    ),
    CatalogCategory(
        "Hafalan & Murojaah", R.drawable.ic_heart,
        listOf(
            "Hifz Mode", "Hide Ayat Mode", "Tebak Ayat", "Lanjutkan Ayat", "Latihan Hafalan",
            "Hafalan per Surah", "Hafalan per Juz", "Target Hafalan Harian", "Target Hafalan Mingguan",
            "Jadwal Murojaah", "Pengingat Murojaah", "Repeat Hafalan", "Audio Hafalan",
            "Tandai Sudah Hafal", "Tingkat Kelancaran", "Statistik Hafalan", "Riwayat Hafalan",
            "Ujian Hafalan", "Mode Audio Only", "Mode Tanpa Terjemahan", "Review Ayat",
            "Recitation Practice", "Evaluasi Pelafalan"
        )
    ),
    CatalogCategory(
        "Tajwid & Tahsin", R.drawable.ic_tune,
        listOf(
            "Panduan Tajwid", "Hukum Nun Sukun", "Hukum Mim Sukun", "Mad", "Qalqalah", "Ghunnah",
            "Idgham", "Ikhfa", "Iqlab", "Izhar", "Makharijul Huruf", "Sifat Huruf", "Warna Tajwid",
            "Audio Contoh Pelafalan", "Latihan Tajwid", "Materi Tahsin", "Latihan Membaca",
            "Evaluasi Bacaan", "Panduan Pelafalan Huruf Arab"
        )
    ),
    CatalogCategory(
        "Ibadah Harian", R.drawable.ic_moon,
        listOf(
            "Jadwal Salat", "Countdown Salat", "Notifikasi Adzan", "Pilihan Suara Adzan",
            "Kalender Hijriah", "Arah Kiblat", "Dzikir Pagi", "Dzikir Petang", "Dzikir Setelah Salat",
            "Dzikir Harian", "Tasbih Digital", "Penghitung Dzikir", "Target Dzikir", "Kumpulan Doa",
            "Doa Harian", "Doa Audio", "Amalan Harian", "Checklist Ibadah", "Pengingat Ibadah",
            "Ramadan Mode", "Jadwal Imsak", "Jadwal Berbuka", "Puasa Sunnah",
            "Widget Jadwal Salat", "Widget Kiblat"
        )
    ),
    CatalogCategory(
        "Khatam Al-Qur'an", R.drawable.ic_chart,
        listOf(
            "Target Khatam", "Khatam 30 Hari", "Khatam 60 Hari", "Khatam 90 Hari",
            "Custom Target Khatam", "Target Harian", "Target Halaman", "Target Ayat",
            "Progress Khatam", "Sisa Ayat", "Estimasi Waktu Khatam", "Multiple Khatam Plans",
            "Pengingat Target", "Riwayat Khatam", "Statistik Khatam", "Kalender Khatam"
        )
    ),
    CatalogCategory(
        "Ayat Harian", R.drawable.ic_notification,
        listOf(
            "Ayat of the Day", "Ayat Pilihan", "Terjemahan Ayat", "Tafsir Ayat", "Renungan Harian",
            "Bagikan Ayat", "Simpan Ayat", "Riwayat Ayat Harian", "Notifikasi Ayat Harian",
            "Widget Ayat Harian", "Koleksi Ayat Tematik"
        )
    ),
    CatalogCategory(
        "Aktivitas & Statistik", R.drawable.ic_play,
        listOf(
            "Streak Tilawah", "Ritme Tilawah", "Statistik Harian", "Statistik Mingguan",
            "Statistik Bulanan", "Total Ayat Dibaca", "Total Halaman Dibaca", "Total Surah Dibaca",
            "Total Waktu Membaca", "Total Waktu Mendengarkan", "Surah Paling Sering Dibaca",
            "Aktivitas Ibadah", "Progress Hafalan", "Progress Khatam", "Kalender Aktivitas",
            "Grafik Perkembangan", "Reading History", "Listening History", "Daily Goals", "Weekly Goals"
        )
    ),
    CatalogCategory(
        "Verse Studio", R.drawable.ic_video,
        listOf(
            "Pembuat Video Ayat", "Pembuat Video Murottal", "Video Ayat dan Terjemahan",
            "Sinkronisasi Lirik dengan Audio", "Background Video", "Background Gambar",
            "Template Video", "Font Arab", "Font Terjemahan", "Animasi Teks", "Audio Qari",
            "Pengaturan Durasi", "Format 9:16", "Format 16:9", "Format 1:1", "Export MP4",
            "Share TikTok", "Share Instagram", "Share WhatsApp", "Custom Background",
            "Custom Typography", "Animated Verse", "Video Preview"
        )
    ),
    CatalogCategory(
        "Koleksi Islami", R.drawable.ic_bookmark_filled,
        listOf(
            "Kumpulan Doa", "Hadis", "Kumpulan Dzikir", "Asmaul Husna", "99 Nama Allah",
            "Kisah Nabi", "Kisah Rasul", "Sejarah Islam", "Peristiwa Hijriah", "Panduan Ramadan",
            "Amalan Sunnah", "Doa Para Nabi", "Panduan Salat", "Panduan Wudu", "Panduan Tayamum",
            "Panduan Puasa", "Panduan Zakat", "Panduan Haji dan Umrah", "Panduan Fiqih Lengkap",
            "Belajar Iqra", "28 Huruf Hijaiyah", "Harakat & Tanda Baca", "Hadis Arbain Nawawi 42",
            "Kisah 25 Nabi"
        )
    ),
    CatalogCategory(
        "Personalisasi", R.drawable.ic_menu,
        listOf(
            "Dark Mode", "Light Mode", "Tema Mushaf", "Pilihan Font Arab", "Ukuran Font Arab",
            "Ukuran Terjemahan", "Pilihan Bahasa", "Pengaturan Notifikasi", "Pengaturan Audio",
            "Pengaturan Tampilan", "Custom Dashboard", "Custom Widget", "Mode Minimalis",
            "Mode Fokus Membaca", "Haptic Feedback", "Custom Accent Color", "Custom Player Theme",
            "Reading Preferences", "7 Gaya Visual Bawaan"
        )
    ),
    CatalogCategory(
        "Offline & Storage", R.drawable.ic_check,
        listOf(
            "Offline Quran", "Offline Translation", "Offline Tafsir", "Offline Audio",
            "Download per Surah", "Download per Juz", "Download Semua Audio", "Manajemen Storage",
            "Download Manager", "Cloud Backup", "Cloud Restore", "Sinkronisasi Bookmark",
            "Sinkronisasi Catatan", "Sinkronisasi Progress", "Backup Pengaturan",
            "Automatic Backup", "Kode Backup Huvana"
        )
    ),
    CatalogCategory(
        "Widget & Integrasi Android", R.drawable.ic_home,
        listOf(
            "Widget Ayat Harian", "Widget Jadwal Salat", "Widget Progress Khatam", "Widget Last Read",
            "Widget Audio Player", "Notification Audio Player", "Lock Screen Player",
            "Background Service", "Quick Settings Tile", "Android Share Sheet", "Deep Link Ayat",
            "Deep Link Surah", "App Shortcuts", "Picture-in-Picture"
        )
    ),
    CatalogCategory(
        "Kalender Islami", R.drawable.ic_schedule,
        listOf(
            "Kalender Hijriah", "Kalender Masehi", "Konversi Hijriah ke Masehi",
            "Pengingat Tanggal Islam", "Awal Ramadan", "Idulfitri", "Iduladha", "Tahun Baru Islam",
            "Hari Arafah", "Asyura", "Ayyamul Bidh", "Jadwal Puasa Sunnah", "Agenda Islam"
        )
    ),
    CatalogCategory(
        "Pencarian & Eksplorasi", R.drawable.ic_search,
        listOf(
            "Global Search", "Cari Surah", "Cari Ayat", "Cari Terjemahan", "Cari Kata Arab",
            "Cari Kata Latin", "Cari Tafsir", "Cari Doa", "Cari Hadis", "Filter Makkiyah",
            "Filter Madaniyah", "Filter Juz", "Filter Topik", "Search History", "Recent Searches"
        )
    ),
    CatalogCategory(
        "AI & Smart Assistance", R.drawable.ic_navigation,
        listOf(
            "AI Quran Search", "Pencarian Ayat berdasarkan Topik", "Pencarian berdasarkan Kata Kunci",
            "Penjelasan Istilah Islam", "Bantuan Memahami Terjemahan", "Rekomendasi Ayat per Topik",
            "Pencarian Doa berdasarkan Kebutuhan", "Ringkasan Materi dengan Referensi",
            "AI Study Assistant", "AI Reading Companion"
        )
    ),
    CatalogCategory(
        "Profil & Pengaturan", R.drawable.ic_layers,
        listOf(
            "Profil Pengguna", "Bahasa Aplikasi", "Tema Aplikasi", "Pengaturan Audio",
            "Pengaturan Mushaf", "Pengaturan Terjemahan", "Pengaturan Notifikasi",
            "Pengaturan Penyimpanan", "Backup & Restore", "Tentang Huvana", "Sumber Data Al-Qur'an",
            "Lisensi Audio", "Kebijakan Privasi", "Versi Aplikasi", "Feedback", "Laporkan Masalah",
            "FAQ", "Kontak Developer", "Open Source Licenses"
        )
    ),
    CatalogCategory(
        "Fitur Tambahan", R.drawable.ic_arrow_forward,
        listOf(
            "Floating Action Button", "Mini Player Persistent", "Smooth Page Transition",
            "Gesture Navigation", "Swipe Antar Halaman Mushaf", "Pull to Refresh", "Skeleton Loading",
            "Offline Indicator", "Network Status", "Audio Error Recovery", "Automatic Resume Playback",
            "Crash Recovery", "Data Integrity Check", "Local Database", "Auto Save Progress",
            "Import Backup", "Export Backup"
        )
    )
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeatureCatalogScreen(
    onBack: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var query by rememberSaveable { mutableStateOf("") }
    var expandedKey by rememberSaveable { mutableStateOf<String?>(null) }

    val q = query.trim()
    val focusManager = LocalFocusManager.current
    val visible: Map<CatalogCategory, List<String>> = remember(q) {
        if (q.isEmpty()) {
            catalogCategories.associateWith { it.features }
        } else {
            catalogCategories.mapNotNull { cat ->
                val feats = cat.features.filter {
                    it.contains(q, ignoreCase = true)
                }
                if (feats.isNotEmpty() || cat.title.contains(q, ignoreCase = true)) {
                    cat to feats.ifEmpty { cat.features }
                } else null
            }.toMap()
        }
    }
    val totalFeatures = catalogCategories.sumOf { it.features.size }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 130.dp)
    ) {
        item(key = "topbar") {
            FeatureTopBar("Jelajah Fitur", "$totalFeatures fitur dalam satu peta", onBack)
        }

        item(key = "search") {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                placeholder = {
                    Text("Cari fitur — misal: khatam, adzan, video")
                },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                        tint = colors.onSurfaceVariant
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(20.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceVariant,
                    unfocusedContainerColor = colors.surfaceVariant,
                    focusedBorderColor = colors.outline,
                    unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    cursorColor = colors.onSurface
                )
            )
        }

        item(key = "identity") {
            GlassCard(
                modifier = Modifier.padding(top = 12.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "HUVANA CORE IDENTITY",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    color = colors.primary
                )
                Spacer(Modifier.height(9.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    coreIdentity.forEach { item ->
                        GlassPill(text = item, selected = false)
                    }
                }
            }
        }

        if (q.isEmpty()) {
            items(catalogCategories, key = { it.title }) { cat ->
                CatalogCategoryCard(
                    category = cat,
                    expanded = expandedKey == cat.title,
                    onToggle = { expandedKey = if (expandedKey == cat.title) null else cat.title }
                )
            }
        } else {
            visible.forEach { (cat, feats) ->
                item(key = "q_${cat.title}") {
                    CatalogCategoryCard(category = cat, expanded = true, onToggle = {}, forced = feats)
                }
            }
        }

        item(key = "note") {
            GlassCard(
                modifier = Modifier.padding(top = 12.dp),
                contentPadding = PaddingValues(16.dp)
            ) {
                Text(
                    text = "PETA FITUR HUVANA",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.3.sp,
                    color = colors.onSurfaceVariant
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    text = "Sebagian besar fitur di atas sudah hadir di versi ini — sisanya terus dikembangkan bertahap. Semua konten keagamaan (ayat, hadis, tafsir) selalu menampilkan sumber yang dapat diverifikasi; Huvana tidak pernah membuat ayat atau hadis baru.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogCategoryCard(
    category: CatalogCategory,
    expanded: Boolean,
    onToggle: () -> Unit,
    forced: List<String>? = null
) {
    val colors = MaterialTheme.colorScheme
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .animateContentSize(),
        onClick = onToggle,
        contentPadding = PaddingValues(15.dp),
        radius = 24.dp
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter = painterResource(category.icon),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.size(10.dp))
            Text(
                text = category.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${category.features.size}",
                style = MaterialTheme.typography.labelMedium,
                color = colors.onSurfaceVariant
            )
        }
        AnimatedVisibility(
            visible = expanded || forced != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column {
                Spacer(Modifier.height(11.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    (forced ?: category.features).forEach { feat ->
                        GlassPill(text = feat, selected = forced != null)
                    }
                }
            }
        }
    }
}
