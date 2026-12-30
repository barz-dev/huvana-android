package com.huvana.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class DocSection(val title: String, val lines: List<String>)

private val DocSections = listOf(
    DocSection(
        "Tentang Huvana",
        listOf(
            "Huvana adalah aplikasi Al-Qur'an digital untuk membaca dengan tenang, mendengarkan murottal, dan menjaga ritme mengaji — tanpa akun, tanpa iklan.",
            "Dikembangkan dari basis kode Quriva (MIT) dengan identitas baru: logo masjid & bulan sabit, 10 gaya visual, hub Belajar, dan Verse Studio.",
            "Pengembang: Barz (barz-dev). Kontak ada di Pengaturan → Tentang Aplikasi."
        )
    ),
    DocSection(
        "Sumber Data",
        listOf(
            "Teks Al-Qur'an (Utsmani) & terjemahan Indonesia: bundle offline di dalam aplikasi.",
            "Tafsir, transliterasi, dan audio per ayat: quran.com API v4 / quran.audio (online).",
            "Jadwal salat & arah kiblat: perhitungan astronomi lokal (tanpa server).",
            "Kalender Hijriah: perhitungan sains hijriah lokal dengan koreksi -1/0/+1 hari.",
            "42 Hadis Arbain Nawawi, doa & dzikir, Asmaul Husna: bundle offline (kitab standar)."
        )
    ),
    DocSection(
        "Lisensi & Atribusi",
        listOf(
            "Font Arab Amiri — SIL Open Font License 1.1.",
            "Basis kode Quriva — lisensi MIT (file LICENSE).",
            "Kumpulan doa & dzikir — dataset terbuka (atribusi di folder licenses/).",
            "Suara tasbih: sintesis orisinal, bebas lisensi. Adzan: sumber terbuka."
        )
    ),
    DocSection(
        "Panduan Singkat",
        listOf(
            "Belajar (tab dock): panduan fiqih langkah demi langkah, Iqra, hadis Arbain, kisah 25 nabi.",
            "Gaya visual: 10 gaya dengan bentuk & dekorasi berbeda — ganti di Pengaturan atau saat pertama buka.",
            "Navigasi: 5 gaya dock (pil geser, ikon melebar, titik, tombol tengah, mengapung) — bisa disembunyikan saat gulir.",
            "Alarm adzan: layar penuh di atas layar kunci, geser ke atas untuk matikan. Uji di Lab Uji Coba.",
            "Verse Studio: bikin video ayat + terjemahan untuk dibagikan."
        )
    ),
    DocSection(
        "Cara Update",
        listOf(
            "Aplikasi mengecek rilis terbaru di github.com/barz-dev/Huvana/releases.",
            "Bila ada versi baru, notifikasi pembaruan muncul saat aplikasi dibuka — unduh APK langsung dari sana.",
            "APK ditandatangani kunci rilis yang sama; memasang versi baru tidak menghapus data."
        )
    ),
    DocSection(
        "Privasi",
        listOf(
            "Semua data (bacaan, bookmark, catatan, ibadah) tersimpan lokal di perangkat.",
            "Tidak ada akun, tidak ada pelacakan, tidak ada iklan.",
            "Backup dibuat manual olehmu — kode backup atau file JSON/PDF."
        )
    )
)

@Composable
fun DocsScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FeatureTopBar(
                title = "Dokumentasi",
                subtitle = "Sumber data · lisensi · panduan",
                onBack = onBack
            )
        }
        DocSections.forEach { section ->
            item(key = section.title) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            section.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.primary
                        )
                        Spacer(Modifier.height(8.dp))
                        section.lines.forEach { line ->
                            Row(Modifier.padding(vertical = 4.dp)) {
                                Text("•", color = colors.primary, fontSize = 14.sp, modifier = Modifier.width(14.dp))
                                Text(line, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        item {
            Text(
                "Halaman ini offline dan bagian dari aplikasi v0.10.0.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

private data class Faq(val q: String, val a: String)

private val Faqs = listOf(
    Faq(
        "Apakah Huvana gratis?",
        "Ya, sepenuhnya gratis dan tanpa iklan. Tidak ada akun dan tidak ada pembayaran."
    ),
    Faq(
        "Bisa dipakai tanpa internet?",
        "Bisa. Teks Al-Qur'an, terjemahan, doa, dzikir, hadis Arbain, Iqra, kisah nabi, jadwal salat, dan kiblat berjalan offline. Tafsir dan audio murottal butuh internet."
    ),
    Faq(
        "Mengapa notifikasi update tidak muncul?",
        "Pembaruan terbit di github.com/barz-dev/Huvana/releases. Bila versi terbaru di sana lebih tinggi dari aplikasimu, notifikasi muncul saat aplikasi dibuka. Pastikan notifikasi aplikasi diizinkan."
    ),
    Faq(
        "Bagaimana memindahkan data ke ponsel baru?",
        "Buka Pengaturan → Backup & Data → Backup lengkap, simpan kode/file backup, lalu Pulihkan di ponsel baru."
    ),
    Faq(
        "Jadwal salat tidak akuat, kenapa?",
        "Aktifkan lokasi di Pengaturan → Salat & Kiblat, atau pilih kota manual. Perhitungan memakai metode standar (Kemenag untuk Indonesia)."
    ),
    Faq(
        "Gimana cara mengganti gaya tampilan?",
        "Pengaturan → Tampilan & Gaya. Ada 10 gaya dengan bentuk, dekorasi, dan dock berbeda — bukan sekadar warna."
    ),
    Faq(
        "Alarm adzan tidak muncul di layar kunci?",
        "Izinkan \"Tampilan penuh/adzan\" di Pengaturan → Salat → Izin layar penuh, lalu tes dari Lab Uji Coba."
    ),
    Faq(
        "Apakah Huvana membuat ayat atau hadis sendiri?",
        "Tidak. Semua konten keagamaan bersumber dari kitab/API yang dapat diverifikasi dan selalu mencantumkan sumber."
    ),
    Faq(
        "Suara klik tasbih bisa diganti?",
        "Bisa. Ada 6 template + suara sendiri dari file audio + getar opsional. Atur di layar Tasbih atau Pengaturan."
    ),
    Faq(
        "Ditulis dengan teknologi apa?",
        "Kotlin + Jetpack Compose (Material 3), Media3 untuk murottal, WorkManager untuk pengingat. Source: github.com/barz-dev/huvana-android."
    )
)

@Composable
fun FaqScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(colors.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            FeatureTopBar(
                title = "FAQ",
                subtitle = "Pertanyaan yang sering diajukan",
                onBack = onBack
            )
        }
        Faqs.forEach { item ->
            item(key = item.q) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "T: " + item.q,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.onBackground
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            item.a,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
