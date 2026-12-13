package com.huvana.app.ui.screens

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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.R
import com.huvana.app.data.PageAyah
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.QuranApi
import com.huvana.app.data.QuranNavigationRepository
import com.huvana.app.data.QuranRepository
import com.huvana.app.ui.components.LiquidGlass
import com.huvana.app.ui.AnimatedListItem
import com.huvana.app.ui.interactiveClickable
import com.huvana.app.ui.theme.ArabicFontFamily
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

@Composable
fun PageDetailScreen(
    page: Int,
    prefs: AppPreferences,
    onBack: () -> Unit,
    onOpenAyah: (surah: Int, ayah: Int) -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var verses by remember { mutableStateOf<List<PageAyah>>(emptyList()) }
    var reloadKey by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(page, reloadKey) {
        loading = true
        error = null
        try {
            val points = QuranNavigationRepository.page(context, page)
            verses = points.map { p ->
                val ayah = QuranRepository.getSurah(context, p.surah).ayahs.first { it.numberInSurah == p.ayah }
                PageAyah(p.surah, p.ayah, "${p.surah}:${p.ayah}", ayah.arabic, p.page, p.juz, p.hizb, p.rub, p.manzil)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            error = QuranApi.friendlyNetworkError(t)
        } finally {
            loading = false
        }
    }

    LaunchedEffect(verses) {
        if (verses.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val visible = listState.layoutInfo.visibleItemsInfo
                .mapNotNull { item -> verses.getOrNull(item.index) }
                .map { it.verseKey }
                .distinct()
            listState.isScrollInProgress to visible
        }
            .filter { (scrolling, visible) -> !scrolling && visible.isNotEmpty() }
            .map { it.second }
            .distinctUntilChanged()
            .collect { keys ->
                keys.mapNotNull { key ->
                    val surah = key.substringBefore(':').toIntOrNull()
                    val ayah = key.substringAfter(':').toIntOrNull()
                    if (surah != null && ayah != null) surah to ayah else null
                }
                    .groupBy({ it.first }, { it.second })
                    .forEach { (surah, ayahs) ->
                        prefs.recordReadingProgress(surah, ayahs)
                    }
            }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background.copy(alpha = 0f)) {
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val pageMeta = verses.firstOrNull()
            FeatureTopBar(
                title = "Halaman $page",
                subtitle = if (pageMeta != null) "Juz ${pageMeta.juz} · Hizb ${pageMeta.hizb} · Manzil ${pageMeta.manzil}" else "Mushaf Madinah",
                onBack = onBack
            )

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = colors.onBackground, strokeWidth = 2.dp)
                        Spacer(Modifier.height(12.dp))
                        Text("Memuat halaman...", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
                error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                        Text("Gagal memuat halaman", style = MaterialTheme.typography.titleLarge, color = colors.onBackground)
                        Spacer(Modifier.height(8.dp))
                        Text(error ?: "", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { reloadKey++ },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.onBackground,
                                contentColor = colors.background
                            )
                        ) { Text("Muat ulang") }
                    }
                }
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item(key = "page-meta") {
                        LiquidGlass(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(top = 8.dp, bottom = 10.dp),
                            radius = 22.dp,
                            tint = 0.12f
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "HALAMAN $page",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.3.sp,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                if (pageMeta != null) {
                                    Text(
                                        "Juz ${pageMeta.juz} · Hizb ${pageMeta.hizb}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onBackground
                                    )
                                }
                            }
                        }
                    }
                    itemsIndexed(verses, key = { _, v -> v.verseKey }) { index, v ->
                        AnimatedListItem(index = index) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .interactiveClickable { onOpenAyah(v.surah, v.ayah) }
                                    .padding(horizontal = 24.dp, vertical = 14.dp)
                            ) {
                                Text("${v.verseKey} · Juz ${v.juz}", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                                Spacer(Modifier.height(8.dp))
                                Text(v.text, fontFamily = ArabicFontFamily, fontSize = 24.sp, lineHeight = 42.sp, color = colors.onBackground, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 24.dp), color = colors.outlineVariant)
                        }
                    }
                    if (verses.isEmpty()) {
                        item { Text("Tidak ada ayat pada halaman ini.", modifier = Modifier.padding(24.dp), color = colors.onSurfaceVariant) }
                    }
                }
            }
        }
    }
}
