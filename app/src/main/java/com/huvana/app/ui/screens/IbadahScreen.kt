package com.huvana.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.IslamicCalendar
import com.huvana.app.ui.components.GlassCard
import com.huvana.app.ui.components.GlassPill

private data class IbadahEntry(
    val title: String,
    val subtitle: String,
    val icon: Int,
    val badge: String? = null
)

@Composable
fun IbadahScreen(
    prefs: AppPreferences,
    onBack: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenTasbih: () -> Unit,
    onOpenKhatam: () -> Unit,
    onOpenMemorization: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenContent: () -> Unit,
    onOpenFriday: () -> Unit,
    onOpenTajweed: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val hijriLabel = remember(prefs.hijriAdjustment) {
        IslamicCalendar.hijriLabel(IslamicCalendar.today(prefs.hijriAdjustment))
    }

    val rows = listOf(
        listOf(
            IbadahEntry("Salat & Kiblat", "Jadwal 29 kota, adzan, kompas kiblat", R.drawable.ic_mosque) to onOpenPrayer,
            IbadahEntry("Tasbih Digital", "Penghitung dzikir dengan getar", R.drawable.ic_tasbih, badge = "BARU") to onOpenTasbih
        ),
        listOf(
            IbadahEntry("Khatam", "Target, proyeksi, progres harian", R.drawable.ic_chart) to onOpenKhatam,
            IbadahEntry("Hafalan & Murojaah", "Latihan, jadwal review, audio", R.drawable.ic_book_open) to onOpenMemorization
        ),
        listOf(
            IbadahEntry("Kalender Islam", "Hijriah, peristiwa, puasa sunnah", R.drawable.ic_schedule) to onOpenCalendar,
            IbadahEntry("Koleksi Islami", "Doa, dzikir, Asmaul Husna, hadis", R.drawable.ic_bookmark) to onOpenContent
        ),
        listOf(
            IbadahEntry("Hari Jumat", "Al-Kahf, keutamaan, amalan", R.drawable.ic_notification) to onOpenFriday,
            IbadahEntry("Panduan Tajwid", "Hukum, warna bacaan, latihan", R.drawable.ic_tune) to onOpenTajweed
        )
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 120.dp)
    ) {
        item(key = "topbar") {
            FeatureTopBar("Ibadah Harian", "Rutinitas harian dalam satu tempat", onBack)
        }

        item(key = "date_pill") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GlassPill(hijriLabel)
                Spacer(Modifier.weight(1f))
                Text(
                    text = "SELESAIKAN AMALAN HARI INI",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colors.onSurfaceVariant
                )
            }
        }

        item(key = "worship_tracker") {
            WorshipTrackerCard(prefs = prefs, modifier = Modifier.fillMaxWidth())
        }

        rows.forEach { row ->
            item(key = row.first().first.title) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val (leftEntry, leftAction) = row[0]
                    val (rightEntry, rightAction) = row[1]
                    IbadahTile(entry = leftEntry, modifier = Modifier.weight(1f), onClick = leftAction)
                    IbadahTile(entry = rightEntry, modifier = Modifier.weight(1f), onClick = rightAction)
                }
            }
        }

        item(key = "dua_footer") {
            GlassCard(
                modifier = Modifier.padding(top = 14.dp),
                contentPadding = PaddingValues(18.dp)
            ) {
                Text(
                    text = "DZIKIR PAGI & PETANG",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colors.onSurfaceVariant
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    text = "Buka Koleksi Islami untuk dzikir pagi, petang, dan setelah salat — lengkap dengan teks Arab, latin, dan artinya.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground
                )
            }
        }
    }
}

@Composable
private fun IbadahTile(
    entry: IbadahEntry,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    GlassCard(
        modifier = modifier.height(128.dp),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp),
        radius = 24.dp
    ) {
        Box {
            Icon(
                painter = painterResource(entry.icon),
                contentDescription = entry.title,
                tint = colors.primary,
                modifier = Modifier.size(22.dp)
            )
            entry.badge?.let { badge ->
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(bottom = 2.dp)
                        .background(
                            colors.primary.copy(alpha = 0.22f),
                            RoundedCornerShape(7.dp)
                        )
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        fontSize = 9.sp,
                        color = colors.primary
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = entry.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onBackground
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = entry.subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
    }
}
