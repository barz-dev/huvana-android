package com.huvana.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.R
import com.huvana.app.ui.components.GlassIconButton
import com.huvana.app.ui.components.LiquidGlass

class HuvanaMenuActions(
    val openSearch: () -> Unit,
    val openCatalog: () -> Unit,
    val openJuz: () -> Unit,
    val openPages: () -> Unit,
    val openNavigation: () -> Unit,
    val openIbadah: () -> Unit,
    val openPrayer: () -> Unit,
    val openTasbih: () -> Unit,
    val openKhatam: () -> Unit,
    val openMemorization: () -> Unit,
    val openContent: () -> Unit,
    val openCalendar: () -> Unit,
    val openFriday: () -> Unit,
    val openLyricVideo: () -> Unit,
    val openAudioDownloads: () -> Unit,
    val openTajweed: () -> Unit,
    val openLearn: () -> Unit,
    val openLab: () -> Unit,
    val openDocs: () -> Unit,
    val openFaq: () -> Unit,
    val openBookmarks: () -> Unit,
    val openNotes: () -> Unit,
    val openProgress: () -> Unit,
    val openSettings: () -> Unit
)

private class MenuEntry(
    val title: String,
    val subtitle: String,
    val icon: Int,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HuvanaMenuSheet(
    actions: HuvanaMenuActions,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme

    val groups = listOf(
        "Jelajah" to listOf(
            MenuEntry("Jelajah Fitur", "378 fitur dalam satu peta", R.drawable.ic_grid, actions.openCatalog),
            MenuEntry("Juz", "30 juz Al-Qur'an", R.drawable.ic_layers, actions.openJuz),
            MenuEntry("Halaman mushaf", "604 halaman", R.drawable.ic_book_open, actions.openPages),
            MenuEntry("Navigasi", "Hizb, rub, manzil", R.drawable.ic_navigation, actions.openNavigation)
        ),
        "Ibadah" to listOf(
            MenuEntry("Ibadah Harian", "Pusat rutinitas harian", R.drawable.ic_moon, actions.openIbadah),
            MenuEntry("Salat & kiblat", "Jadwal offline dan arah", R.drawable.ic_mosque, actions.openPrayer),
            MenuEntry("Tasbih Digital", "Penghitung dzikir dengan getar", R.drawable.ic_tasbih, actions.openTasbih),
            MenuEntry("Khatam", "Target dan proyeksi", R.drawable.ic_chart, actions.openKhatam),
            MenuEntry("Hafalan", "Murajaah dan audio", R.drawable.ic_book_open, actions.openMemorization),
            MenuEntry("Koleksi Islami", "Doa, dzikir, hadis", R.drawable.ic_bookmark, actions.openContent),
            MenuEntry("Kalender", "Peristiwa hijriah", R.drawable.ic_schedule, actions.openCalendar),
            MenuEntry("Hari Jumat", "Al-Kahf dan amalan", R.drawable.ic_notification, actions.openFriday)
        ),
        "Belajar & studio" to listOf(
            MenuEntry("Belajar", "Fiqih, Iqra, hadis, kisah nabi", R.drawable.ic_book_open, actions.openLearn),
            MenuEntry("Dokumentasi", "Sumber data, lisensi, panduan", R.drawable.ic_doc, actions.openDocs),
            MenuEntry("FAQ", "Pertanyaan yang sering diajukan", R.drawable.ic_flask, actions.openFaq),
            MenuEntry("Lab Uji Coba", "Diagnostik & tes fitur", R.drawable.ic_tune, actions.openLab),
            MenuEntry("Verse Studio", "Bikin video ayat + terjemahan", R.drawable.ic_video, actions.openLyricVideo),
            MenuEntry("Audio offline", "Unduh surah atau juz", R.drawable.ic_headphones, actions.openAudioDownloads),
            MenuEntry("Panduan tajwid", "Warna dan latihan", R.drawable.ic_tune, actions.openTajweed)
        ),
        "Simpanan" to listOf(
            MenuEntry("Bookmark", "Folder dan tag", R.drawable.ic_bookmark, actions.openBookmarks),
            MenuEntry("Catatan", "Refleksi per ayat", R.drawable.ic_copy, actions.openNotes),
            MenuEntry("Aktivitas", "Streak dan ritme", R.drawable.ic_chart, actions.openProgress)
        ),
        "Aplikasi" to listOf(
            MenuEntry("Pengaturan", "Tampilan dan pengingat", R.drawable.ic_tune, actions.openSettings)
        )
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 680.dp)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Menu Huvana",
                        style = MaterialTheme.typography.headlineSmall,
                        color = colors.onBackground
                    )
                    Text(
                        text = "Semua fitur dalam satu lembar kaca.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                GlassIconButton(
                    icon = R.drawable.ic_close,
                    contentDescription = "Tutup menu",
                    onClick = onDismiss,
                    modifier = Modifier.size(42.dp),
                    iconSize = 17.dp
                )
            }

            Spacer(Modifier.height(16.dp))
            LiquidGlass(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp),
                radius = 24.dp,
                tint = 0.24f,
                onClick = {
                    onDismiss()
                    actions.openSearch()
                }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(shape = CircleShape, color = colors.onBackground) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            tint = colors.background,
                            modifier = Modifier
                                .padding(9.dp)
                                .size(17.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Cari ayat",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onBackground
                        )
                        Text(
                            text = "6.236 ayat, pencarian offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                        tint = colors.onBackground,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            groups.forEach { (title, entries) ->
                Spacer(Modifier.height(18.dp))
                Text(
                    text = title.uppercase(java.util.Locale.forLanguageTag("id-ID")),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.padding(horizontal = 18.dp)) {
                    entries.chunked(2).forEach { rowEntries ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            rowEntries.forEach { entry ->
                                MenuTile(
                                    entry = entry,
                                    modifier = Modifier.weight(1f),
                                    onClose = onDismiss
                                )
                            }
                            if (rowEntries.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MenuTile(
    entry: MenuEntry,
    modifier: Modifier = Modifier,
    onClose: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = modifier.height(116.dp),
        radius = 22.dp,
        tint = 0.08f,
        onClick = {
            onClose()
            entry.onClick()
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(13.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(34.dp),
                    shape = RoundedCornerShape(11.dp),
                    color = colors.surfaceVariant
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(entry.icon),
                            contentDescription = null,
                            tint = colors.onBackground,
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
