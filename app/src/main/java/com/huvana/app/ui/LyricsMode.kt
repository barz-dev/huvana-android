package com.huvana.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.widget.Toast
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.QuranRepository
import com.huvana.app.data.RepeatMode
import com.huvana.app.data.SurahAudioPlayer
import com.huvana.app.data.formatDuration
import com.huvana.app.model.SurahDetail
import com.huvana.app.ui.theme.ArabicFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Mode Lirik: tampilan pemutar ala lirik musik. Ayat yang sedang diputar
 * tampil besar dan terang, ayat lain diredupkan, gulir otomatis mengikuti
 * audio. Ketuk ayat mana pun untuk lompat ke sana.
 *
 * Aksi cepat di header: salin ayat aktif ke papan klip, dan buat Video
 * Lirik dari surah yang sedang diputar (langsung ke layar video lirik).
 */
@Composable
fun LyricsModeDialog(
    prefs: AppPreferences,
    player: SurahAudioPlayer,
    onDismiss: () -> Unit,
    onOpenLyricVideo: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    val surahNumber = player.activeSurahNumber
    var detail by remember { mutableStateOf<SurahDetail?>(null) }
    var loadFailed by remember { mutableStateOf(false) }

    LaunchedEffect(surahNumber) {
        detail = null
        loadFailed = false
        if (surahNumber in 1..114) {
            detail = runCatching {
                withContext(Dispatchers.IO) { QuranRepository.getSurah(context, surahNumber) }
            }.getOrNull()
            loadFailed = detail == null
        } else {
            loadFailed = true
        }
    }

    // Gulir otomatis mengikuti ayat yang sedang diputar.
    LaunchedEffect(player.activeAyahNumber, detail, player.isPlaying) {
        val data = detail ?: return@LaunchedEffect
        val ayah = player.activeAyahNumber
        if (prefs.autoScrollAudio && ayah in 1..data.ayahs.size) {
            val target = (ayah - 1).coerceIn(0, data.ayahs.size - 1)
            runCatching { listState.animateScrollToItem(target) }
        }
    }

    // Sinkron posisi agar slider berjalan halus.
    LaunchedEffect(player.isPlaying) {
        while (player.isPlaying) {
            player.syncPosition()
            delay(400)
        }
        player.syncPosition()
    }

    var progressFraction by remember { mutableStateOf(0f) }
    LaunchedEffect(player.positionMs, player.durationMs) {
        progressFraction = if (player.durationMs > 0) {
            (player.positionMs.toFloat() / player.durationMs.toFloat()).coerceIn(0f, 1f)
        } else 0f
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = colors.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            detail?.meta?.latinName ?: player.activeSurahName ?: "Huvana",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onBackground
                        )
                        Text(
                            player.currentTitle?.substringAfterLast("·")?.trim()
                                ?: "Pemutar murottal",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = {
                            val d = detail
                            val ayah = player.activeAyahNumber
                            if (d != null && ayah in 1..d.ayahs.size) {
                                val a = d.ayahs[ayah - 1]
                                val text = buildString {
                                    append(a.arabic)
                                    append("\n\n")
                                    append(a.translation)
                                    append("\n\n")
                                    append("${d.meta.latinName} : ${a.numberInSurah} — via Huvana")
                                }
                                clipboard.setText(AnnotatedString(text))
                                Toast.makeText(context, "Ayat $ayah disalin", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = detail != null && player.activeAyahNumber > 0
                    ) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(com.huvana.app.R.drawable.ic_copy),
                            contentDescription = "Salin ayat aktif",
                            tint = colors.onBackground
                        )
                    }
                    if (onOpenLyricVideo != null) {
                        IconButton(onClick = onOpenLyricVideo) {
                            Icon(
                                painter = androidx.compose.ui.res.painterResource(com.huvana.app.R.drawable.ic_video),
                                contentDescription = "Buat video lirik",
                                tint = colors.onBackground
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(com.huvana.app.R.drawable.ic_close),
                            contentDescription = "Tutup mode lirik",
                            tint = colors.onBackground
                        )
                    }
                }

                val ayahs = detail?.ayahs
                if (ayahs == null) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(
                            if (loadFailed) "Tidak ada data surah untuk audio yang diputar.\nCoba mulai pemutaran dari layar baca."
                            else "Menyiapkan lirik...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    val activeAyah = player.activeAyahNumber
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        item { Spacer(Modifier.height(12.dp)) }
                        itemsIndexed(ayahs) { _, ayah ->
                            val active = ayah.numberInSurah == activeAyah && activeAyah > 0
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize()
                                    .clickable { player.seekToAyah(ayah.numberInSurah) }
                            ) {
                                androidx.compose.runtime.CompositionLocalProvider(
                                    androidx.compose.ui.platform.LocalLayoutDirection provides LayoutDirection.Rtl
                                ) {
                                    Text(
                                        text = ayah.arabic,
                                        fontFamily = ArabicFontFamily,
                                        fontSize = if (active) 34.sp else 21.sp,
                                        lineHeight = if (active) 54.sp else 36.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = colors.onBackground,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .alpha(if (active) 1f else 0.32f)
                                    )
                                }
                                if (active) {
                                    if (prefs.showTranslation) {
                                        Spacer(Modifier.height(8.dp))
                                        Text(
                                            ayah.translation,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colors.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        "Ayat ${ayah.numberInSurah}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        item { Spacer(Modifier.height(12.dp)) }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    Slider(
                        value = progressFraction,
                        onValueChange = { player.seekToFraction(it) },
                        colors = androidx.compose.material3.SliderDefaults.colors(
                            thumbColor = colors.primary,
                            activeTrackColor = colors.primary,
                            inactiveTrackColor = colors.surfaceVariant
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            formatDuration(player.positionMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            formatDuration(player.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = player::previous) {
                            Icon(
                                painter = androidx.compose.ui.res.painterResource(com.huvana.app.R.drawable.ic_back),
                                contentDescription = "Ayat sebelumnya",
                                tint = colors.onBackground
                            )
                        }
                        Spacer(Modifier.width(20.dp))
                        Surface(
                            onClick = player::toggle,
                            shape = MaterialTheme.shapes.extraLarge,
                            color = colors.primary,
                            modifier = Modifier.size(62.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (player.isBuffering) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(24.dp),
                                        strokeWidth = 2.dp,
                                        color = colors.onPrimary
                                    )
                                } else {
                                    Icon(
                                        painter = androidx.compose.ui.res.painterResource(
                                            if (player.isPlaying) com.huvana.app.R.drawable.ic_pause
                                            else com.huvana.app.R.drawable.ic_play
                                        ),
                                        contentDescription = if (player.isPlaying) "Jeda" else "Putar",
                                        tint = colors.onPrimary,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.width(20.dp))
                        IconButton(onClick = player::next) {
                            Icon(
                                painter = androidx.compose.ui.res.painterResource(com.huvana.app.R.drawable.ic_arrow_forward),
                                contentDescription = "Ayat berikutnya",
                                tint = colors.onBackground
                            )
                        }
                    }
                }
            }
        }
    }
}
