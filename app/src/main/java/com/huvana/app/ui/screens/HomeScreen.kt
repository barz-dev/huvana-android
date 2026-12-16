package com.huvana.app.ui.screens

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.DailyContent
import com.huvana.app.data.IslamicCalendar
import com.huvana.app.data.KhatamPlanner
import com.huvana.app.data.KhatamStats
import com.huvana.app.data.PrayerCities
import com.huvana.app.data.PrayerMethod
import com.huvana.app.data.PrayerTimes
import com.huvana.app.model.LastRead
import com.huvana.app.model.SearchResult
import com.huvana.app.model.SurahMeta
import com.huvana.app.ui.HomeUiState
import com.huvana.app.ui.HomeViewModel
import com.huvana.app.ui.HomeViewModelFactory
import com.huvana.app.ui.LocalReduceMotion
import com.huvana.app.ui.ProgressViewModel
import com.huvana.app.ui.StreakStats
import com.huvana.app.ui.components.GlassBottomDock
import com.huvana.app.ui.components.GlassCard
import com.huvana.app.ui.components.GlassDockItem
import com.huvana.app.ui.components.GlassIconButton
import com.huvana.app.ui.components.GlassPill
import com.huvana.app.ui.components.LiquidGlass
import com.huvana.app.ui.theme.ArabicFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

private enum class SurahFilter(val label: String) {
    ALL("Semua"),
    FAVORITE("Favorit"),
    MAKKIYAH("Makkiyah"),
    MADANIYAH("Madaniyah")
}

private class HomeActions(
    val openSearch: () -> Unit,
    val openBookmarks: () -> Unit,
    val openJuz: () -> Unit,
    val openProgress: () -> Unit,
    val openNotes: () -> Unit,
    val openPages: () -> Unit,
    val openMemorization: () -> Unit,
    val openContent: () -> Unit,
    val openNavigation: () -> Unit,
    val openTajweed: () -> Unit,
    val openAudioDownloads: () -> Unit,
    val openLyricVideo: () -> Unit,
    val openCalendar: () -> Unit,
    val openFriday: () -> Unit,
    val openPrayer: () -> Unit,
    val openKhatam: () -> Unit,
    val openSettings: () -> Unit
)

private class HomeMenuEntry(
    val title: String,
    val subtitle: String,
    val icon: Int,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    prefs: AppPreferences,
    onOpenSurah: (surah: Int, ayah: Int) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenJuz: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenPages: () -> Unit,
    onOpenMemorization: () -> Unit,
    onOpenContent: () -> Unit,
    onOpenNavigation: () -> Unit,
    onOpenTajweed: () -> Unit,
    onOpenAudioDownloads: () -> Unit,
    onOpenLyricVideo: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenFriday: () -> Unit,
    onOpenPrayer: () -> Unit,
    onOpenKhatam: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val application = context.applicationContext as Application
    val viewModel: HomeViewModel = viewModel(factory = HomeViewModelFactory(application))
    val state by viewModel.state.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var filterKey by rememberSaveable { mutableStateOf(SurahFilter.ALL.name) }
    val filter = SurahFilter.valueOf(filterKey)
    val listState = rememberLazyListState()

    val success = state as? HomeUiState.Success
    val allSurahs = success?.surahs.orEmpty()
    var ayahOfDay by remember { mutableStateOf<SearchResult?>(null) }

    val actions = HomeActions(
        openSearch = onOpenSearch,
        openBookmarks = onOpenBookmarks,
        openJuz = onOpenJuz,
        openProgress = onOpenProgress,
        openNotes = onOpenNotes,
        openPages = onOpenPages,
        openMemorization = onOpenMemorization,
        openContent = onOpenContent,
        openNavigation = onOpenNavigation,
        openTajweed = onOpenTajweed,
        openAudioDownloads = onOpenAudioDownloads,
        openLyricVideo = onOpenLyricVideo,
        openCalendar = onOpenCalendar,
        openFriday = onOpenFriday,
        openPrayer = onOpenPrayer,
        openKhatam = onOpenKhatam,
        openSettings = onOpenSettings
    )

    val hijriLabel = remember(prefs.hijriAdjustment) {
        IslamicCalendar.hijriLabel(IslamicCalendar.today(prefs.hijriAdjustment))
    }
    val greeting = remember {
        when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
            in 4..10 -> "Selamat pagi"
            in 11..14 -> "Selamat siang"
            in 15..17 -> "Selamat sore"
            else -> "Selamat malam"
        }
    }

    LaunchedEffect(Unit) {
        prefs.evaluateSkipMessage()
    }
    LaunchedEffect(success) {
        if (success != null) {
            ayahOfDay = try { DailyContent.ayahOfTheDay(application) } catch (_: Throwable) { null }
        }
    }

    val visibleSurahs = remember(allSurahs, query, filter, prefs.audioFavorites) {
        val q = query.trim()
        allSurahs.filter { surah ->
            val matchesFilter = when (filter) {
                SurahFilter.ALL -> true
                SurahFilter.FAVORITE -> prefs.isSurahAudioFavorite(surah.number)
                SurahFilter.MAKKIYAH -> surah.place == "Makkiyah"
                SurahFilter.MADANIYAH -> surah.place == "Madaniyah"
            }
            val matchesQuery = q.isEmpty() ||
                surah.latinName.contains(q, ignoreCase = true) ||
                surah.translation.contains(q, ignoreCase = true) ||
                surah.nameArabic.contains(q) ||
                surah.number.toString() == q
            matchesFilter && matchesQuery
        }
    }

    val streak = ProgressViewModel.compute(prefs)
    val daysSinceLastOpen = if (prefs.lastOpenAt <= 0L) 0 else {
        ((System.currentTimeMillis() - prefs.lastOpenAt) / 86_400_000L).toInt().coerceAtLeast(0)
    }
    val skipMessage = if (prefs.skipMessageDate.isNotBlank()) prefs.skipMessageText else ""
    val resumeSurah = prefs.lastRead?.surahNumber ?: 1
    val resumeArabicName = allSurahs.firstOrNull { it.number == resumeSurah }?.nameArabic.orEmpty()
    val dueReviews = prefs.memorizationEntries.count { it.reviewAt <= System.currentTimeMillis() }

    var menuOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            state = listState,
            contentPadding = PaddingValues(bottom = 92.dp)
        ) {
            item(key = "header") {
                HomeHeader(
                    greeting = greeting,
                    hijriLabel = hijriLabel,
                    hasDueReview = dueReviews > 0,
                    actions = actions
                )
            }

            item(key = "quick_actions") {
                HomeQuickActions(actions = actions)
            }

            item(key = "lyric_promo") {
                HomeLyricPromoCard(onOpen = onOpenLyricVideo)
            }

            item(key = "prayer") {
                NextPrayerCard(prefs = prefs, onOpen = onOpenPrayer)
            }

            item(key = "metrics") {
                HomeMetricsRow(
                    streak = streak,
                    prefs = prefs,
                    onOpenProgress = onOpenProgress,
                    onOpenKhatam = onOpenKhatam
                )
            }

            when (val uiState = state) {
                is HomeUiState.Loading -> {
                    item(key = "search_skeleton") { SearchSkeleton() }
                    items(count = 8, key = { "sk_$it" }) { SkeletonSurahRow() }
                }

                is HomeUiState.Error -> {
                    item(key = "error") {
                        ErrorState(
                            message = uiState.message,
                            onRetry = viewModel::load
                        )
                    }
                }

                is HomeUiState.Success -> {
                    item(key = "skip") {
                        AnimatedVisibility(
                            visible = skipMessage.isNotBlank(),
                            enter = fadeIn(tween(220)) + expandVertically(),
                            exit = fadeOut(tween(180)) + shrinkVertically()
                        ) {
                            SkipMessageCard(
                                message = skipMessage,
                                onDismiss = { prefs.dismissSkipMessage() }
                            )
                        }
                    }
                    item(key = "continue") {
                        ContinueReadingCard(
                            lastRead = prefs.lastRead,
                            arabicName = resumeArabicName,
                            onOpen = onOpenSurah
                        )
                    }
                    val ayat = ayahOfDay
                    if (ayat != null) {
                        item(key = "ayah_of_day") {
                            AyatOfDayCard(ayat, onOpen = { onOpenSurah(ayat.surahNumber, ayat.ayahNumber) })
                        }
                    }
                    item(key = "rhythm") {
                        TodayRhythmCard(stats = streak, daysIdle = daysSinceLastOpen, onOpen = onOpenProgress)
                    }
                    item(key = "worship") {
                        WorshipTrackerCard(
                            prefs = prefs,
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .padding(top = 14.dp)
                        )
                    }
                    item(key = "khatam") {
                        val khatamStats = remember(
                            prefs.lastRead,
                            prefs.khatamStartDate,
                            prefs.khatamStartVerse,
                            prefs.khatamTargetDays
                        ) {
                            KhatamPlanner.compute(context, prefs)
                        }
                        KhatamHomeCard(
                            stats = khatamStats,
                            onOpen = onOpenKhatam,
                            modifier = Modifier
                                .padding(horizontal = 20.dp)
                                .padding(top = 14.dp)
                        )
                    }
                    item(key = "search_filters") {
                        SearchAndFilters(
                            query = query,
                            onQueryChange = { query = it },
                            filter = filter,
                            onFilterChange = { filterKey = it.name }
                        )
                    }
                    item(key = "section_header") {
                        SectionHeader(count = visibleSurahs.size)
                    }
                    items(items = visibleSurahs, key = { it.number }, contentType = { "surah" }) { surah ->
                        Box(modifier = Modifier.animateItem()) {
                            SurahRow(surah = surah, onClick = { onOpenSurah(surah.number, 1) })
                        }
                    }
                    if (visibleSurahs.isEmpty()) {
                        item(key = "empty") { EmptyState(query) }
                    }
                }
            }
        }

        GlassBottomDock(
            items = listOf(
                GlassDockItem(R.drawable.ic_book_open, "Beranda", selected = true) {},
                GlassDockItem(R.drawable.ic_search, "Cari", onClick = onOpenSearch),
                GlassDockItem(R.drawable.ic_bookmark, "Simpan", onClick = onOpenBookmarks),
                GlassDockItem(R.drawable.ic_menu, "Menu", onClick = { menuOpen = true })
            ),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        )
    }

    if (menuOpen) {
        ModalBottomSheet(
            onDismissRequest = { menuOpen = false },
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
                HomeFeatureMenu(actions = actions, onClose = { menuOpen = false })
            }
        }
    }
}

@Composable
private fun HomeHeader(
    greeting: String,
    hijriLabel: String,
    hasDueReview: Boolean,
    actions: HomeActions
) {
    val colors = MaterialTheme.colorScheme

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LiquidGlass(
                modifier = Modifier.size(48.dp),
                radius = 16.dp,
                tint = 0.18f
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Image(
                        painter = painterResource(R.mipmap.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.size(31.dp)
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "HUVANA",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.4.sp,
                    color = colors.onBackground
                )
                Text(
                    text = "Al-Qur'an & ibadah harian",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            GlassIconButton(
                icon = R.drawable.ic_search,
                contentDescription = "Cari ayat",
                onClick = actions.openSearch,
                modifier = Modifier.size(44.dp),
                iconSize = 19.dp
            )
            Spacer(Modifier.width(7.dp))
            GlassIconButton(
                icon = R.drawable.ic_tune,
                contentDescription = "Pengaturan",
                onClick = actions.openSettings,
                modifier = Modifier.size(44.dp),
                iconSize = 19.dp
            )
        }

        Spacer(Modifier.height(26.dp))
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = greeting.uppercase(Locale.forLanguageTag("id-ID")),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.5.sp,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.weight(1f))
            GlassPill(hijriLabel)
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Baca dengan tenang.",
            style = MaterialTheme.typography.displaySmall,
            color = colors.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Satu ayat hari ini, satu langkah lebih dekat.",
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        HomeStatStrip(hasDueReview = hasDueReview)
    }
}

@Composable
private fun HomeStatStrip(hasDueReview: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
            HomeStatCell("114", "Surah", Modifier.weight(1f))
            HomeStatDivider()
            HomeStatCell("30", "Juz", Modifier.weight(1f))
            HomeStatDivider()
            HomeStatCell("604", "Halaman", Modifier.weight(1f))
            HomeStatDivider()
            HomeStatCell(
                value = if (hasDueReview) "!" else "0",
                label = "Review",
                modifier = Modifier.weight(1f),
                highlight = hasDueReview
            )
    }
}

@Composable
private fun HomeStatCell(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) colors.onBackground else colors.onBackground
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun HomeStatDivider() {
    Box(
        Modifier
            .width(1.dp)
            .height(28.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun HomeLyricPromoCard(onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    GlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp),
        onClick = onOpen,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_video),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "Video Lirik Murottal",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground
                )
                Text(
                    "Baru: bikin video ayat + terjemahan ala lirik, langsung unduh & bagikan",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
            Icon(
                painter = painterResource(R.drawable.ic_arrow_forward),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun HomeQuickActions(actions: HomeActions) {
    val colors = MaterialTheme.colorScheme
    val items = listOf(
        Triple(R.drawable.ic_search, "Cari", actions.openSearch),
        Triple(R.drawable.ic_bookmark, "Simpan", actions.openBookmarks),
        Triple(R.drawable.ic_layers, "Juz", actions.openJuz),
        Triple(R.drawable.ic_copy, "Catatan", actions.openNotes)
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items.forEach { (icon, label, onClick) ->
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                LiquidGlass(
                    modifier = Modifier.size(48.dp),
                    radius = 15.dp,
                    tint = 0.025f,
                    frost = 0.12f,
                    onClick = onClick
                ) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(
                            painter = painterResource(icon),
                            contentDescription = label,
                            tint = colors.onBackground,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeMetricsRow(
    streak: StreakStats,
    prefs: AppPreferences,
    onOpenProgress: () -> Unit,
    onOpenKhatam: () -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val khatam = remember(
        prefs.lastRead,
        prefs.khatamStartDate,
        prefs.khatamStartVerse,
        prefs.khatamTargetDays
    ) {
        KhatamPlanner.compute(context, prefs)
    }
    val percent = (khatam.percent * 100).roundToInt()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(
            modifier = Modifier.weight(1f),
            onClick = onOpenProgress,
            contentPadding = PaddingValues(15.dp)
        ) {
            Text(
                text = "STREAK",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = streak.streakDays.toString(),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground
            )
            Text(
                text = "hari berturut",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (streak.streakDays / 30f).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = colors.onBackground,
                trackColor = colors.outlineVariant
            )
        }
        GlassCard(
            modifier = Modifier.weight(1f),
            onClick = onOpenKhatam,
            contentPadding = PaddingValues(15.dp)
        ) {
            Text(
                text = "KHATAM",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.headlineLarge,
                color = colors.onBackground
            )
            Text(
                text = if (khatam.started) "perjalanan" else "mulai rencana",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { khatam.percent },
                modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = colors.onBackground,
                trackColor = colors.outlineVariant
            )
        }
    }
}

@Composable
private fun ColumnScope.HomeFeatureMenu(actions: HomeActions, onClose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val groups = listOf(
        "Baca" to listOf(
            HomeMenuEntry("Juz", "30 juz Al-Qur'an", R.drawable.ic_layers, actions.openJuz),
            HomeMenuEntry("Halaman mushaf", "604 halaman", R.drawable.ic_book_open, actions.openPages),
            HomeMenuEntry("Navigasi", "Hizb, rub, manzil", R.drawable.ic_navigation, actions.openNavigation)
        ),
        "Ibadah" to listOf(
            HomeMenuEntry("Salat & kiblat", "Jadwal offline dan arah", R.drawable.ic_schedule, actions.openPrayer),
            HomeMenuEntry("Khatam", "Target dan proyeksi", R.drawable.ic_chart, actions.openKhatam),
            HomeMenuEntry("Hafalan", "Murajaah dan audio", R.drawable.ic_book_open, actions.openMemorization),
            HomeMenuEntry("Koleksi Islami", "Doa, dzikir, hadis", R.drawable.ic_bookmark, actions.openContent),
            HomeMenuEntry("Kalender", "Peristiwa hijriah", R.drawable.ic_schedule, actions.openCalendar),
            HomeMenuEntry("Hari Jumat", "Al-Kahf dan amalan", R.drawable.ic_notification, actions.openFriday)
        ),
        "Belajar & audio" to listOf(
            HomeMenuEntry("Video lirik", "Bikin video ayat + terjemahan", R.drawable.ic_video, actions.openLyricVideo),
            HomeMenuEntry("Audio offline", "Unduh surah atau juz", R.drawable.ic_headphones, actions.openAudioDownloads),
            HomeMenuEntry("Panduan tajwid", "Warna dan latihan", R.drawable.ic_tune, actions.openTajweed)
        ),
        "Simpanan" to listOf(
            HomeMenuEntry("Bookmark", "Folder dan tag", R.drawable.ic_bookmark, actions.openBookmarks),
            HomeMenuEntry("Catatan", "Refleksi per ayat", R.drawable.ic_copy, actions.openNotes),
            HomeMenuEntry("Aktivitas", "Streak dan ritme", R.drawable.ic_chart, actions.openProgress)
        ),
        "Aplikasi" to listOf(
            HomeMenuEntry("Pengaturan", "Tampilan dan pengingat", R.drawable.ic_tune, actions.openSettings)
        )
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 20.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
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
                onClick = onClose,
                modifier = Modifier.size(42.dp),
                iconSize = 17.dp
            )
        }

        Spacer(Modifier.height(16.dp))
        LiquidGlass(
            modifier = Modifier.fillMaxWidth(),
            radius = 24.dp,
            tint = 0.24f,
            onClick = {
                onClose()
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
                        modifier = Modifier.padding(9.dp).size(17.dp)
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
                text = title.uppercase(Locale.forLanguageTag("id-ID")),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.4.sp,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            entries.chunked(2).forEach { rowEntries ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    rowEntries.forEach { entry ->
                        MenuGlassTile(
                            entry = entry,
                            modifier = Modifier.weight(1f),
                            onClose = onClose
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
}

@Composable
private fun MenuGlassTile(
    entry: HomeMenuEntry,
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

@Composable
private fun NextPrayerCard(prefs: AppPreferences, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var now by remember { androidx.compose.runtime.mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(30_000)
            now = System.currentTimeMillis()
        }
    }
    val city = remember(prefs.prayerCityId) { PrayerCities.byId(prefs.prayerCityId) }
    val method = remember(prefs.prayerMethod) {
        runCatching { PrayerMethod.valueOf(prefs.prayerMethod) }.getOrDefault(PrayerMethod.KEMENAG)
    }
    val dayKey = remember(now) {
        SimpleDateFormat("yyyyMMdd", Locale.US).format(java.util.Date(now))
    }
    val schedule = remember(city, method, prefs.prayerAsrHanafi, dayKey) {
        PrayerTimes.schedule(city, method, prefs.prayerAsrHanafi, now)
    }
    val next = schedule.next(now)
    val remaining = next?.millis?.minus(now) ?: 0L

    Surface(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceVariant.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.45f))
    ) {
        Row(
            Modifier.padding(start = 14.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .background(colors.background, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painterResource(R.drawable.ic_schedule),
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "SALAT BERIKUTNYA · ${city.name.uppercase(Locale.forLanguageTag("id-ID"))}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = .7.sp,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(1.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        next?.prayer?.label ?: "Jadwal salat",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (next != null) {
                        Text(
                            " · ${PrayerTimes.formatClock(next.millis, city.timeZoneId)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        if (next == null) "Atur kota"
                        else if (remaining < 60_000L) "sekarang"
                        else "${PrayerTimes.countdownLabel(remaining)} lagi",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                painterResource(R.drawable.ic_arrow_forward),
                contentDescription = "Buka jadwal salat",
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun KhatamHomeCard(
    stats: KhatamStats,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val percent = (stats.percent * 100).roundToInt()
    LiquidGlass(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth(),
        radius = 24.dp,
        tint = 0.08f
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .background(colors.surfaceVariant, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painterResource(R.drawable.ic_book_open),
                        contentDescription = null,
                        tint = colors.onBackground,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "RENCANA KHATAM",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = colors.onSurfaceVariant
                    )
                    Text(
                        if (stats.started) "$percent% perjalanan khatam" else "Mulai rencana khatam",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colors.onBackground,
                    contentColor = colors.background
                ) {
                    Text(
                        if (stats.started) "$percent%" else "Mulai",
                        Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            LinearProgressIndicator(
                progress = { stats.percent },
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color = colors.onBackground,
                trackColor = colors.outlineVariant
            )
            Spacer(Modifier.height(8.dp))
            Text(
                if (stats.started) {
                    "Sisa ${stats.remainingVerses} ayat · target ${KhatamPlanner.todayDailyTarget(stats)} per hari"
                } else {
                    "Pilih target 30–365 hari, progres dihitung dari posisi terakhir dibaca."
                },
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SkipMessageCard(message: String, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (!reduceMotion && pressed) 0.985f else 1f,
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "skipScale"
    )
    LiquidGlass(
        onClick = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 12.dp),
        radius = 18.dp,
        tint = 0.08f
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painter = painterResource(R.drawable.ic_book_open), contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(message, style = MaterialTheme.typography.bodySmall, color = colors.onBackground, modifier = Modifier.weight(1f))
            Icon(painter = painterResource(R.drawable.ic_close), contentDescription = "Tutup", tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ContinueReadingCard(
    lastRead: LastRead?,
    arabicName: String,
    onOpen: (Int, Int) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val surahNumber = lastRead?.surahNumber ?: 1
    val ayah = lastRead?.ayah ?: 1
    val name = lastRead?.surahName ?: "Al-Fatihah"
    val total = lastRead?.totalAyah ?: 7
    val targetProgress = (ayah.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val progress by animateFloatAsState(targetValue = targetProgress, animationSpec = tween(700), label = "continueProgress")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (!reduceMotion && pressed) 0.977f else 1f,
        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "continueScale"
    )

    Surface(
        onClick = { onOpen(surahNumber, ayah) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(26.dp),
        color = colors.surface.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .align(Alignment.BottomEnd)
                    .offset(x = 66.dp, y = 72.dp)
                    .background(
                        Brush.radialGradient(
                            listOf(colors.onBackground.copy(alpha = 0.12f), Color.Transparent)
                        ),
                        CircleShape
                    )
            )
            Column(modifier = Modifier.padding(23.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (lastRead == null) "MULAI MEMBACA" else "TERAKHIR DIBACA",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp,
                        color = colors.onBackground.copy(alpha = 0.58f)
                    )
                    Spacer(Modifier.weight(1f))
                    Surface(
                        shape = CircleShape,
                        color = colors.onBackground.copy(alpha = 0.1f)
                    ) {
                        Text(
                            text = "QS $surahNumber",
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onBackground.copy(alpha = 0.8f)
                        )
                    }
                }
                Spacer(Modifier.height(13.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (lastRead == null) "$total ayat · mulai dari awal" else "Ayat $ayah dari $total",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground.copy(alpha = 0.64f)
                )
                Spacer(Modifier.height(22.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = colors.onBackground,
                    trackColor = colors.onBackground.copy(alpha = 0.17f)
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (lastRead == null) "Bismillah, mulai" else "Lanjutkan tilawah",
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.width(9.dp))
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .background(colors.onBackground.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_forward),
                            contentDescription = null,
                            tint = colors.onBackground,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${(targetProgress * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onBackground.copy(alpha = 0.58f)
                    )
                }
            }
        }
    }
}

@Composable
private fun AyatOfDayCard(item: SearchResult, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (!reduceMotion && pressed) 0.985f else 1f,
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "ayahScale"
    )

    LiquidGlass(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp),
        radius = 26.dp,
        tint = 0.08f
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "”",
                fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                fontSize = 104.sp,
                lineHeight = 86.sp,
                color = colors.onBackground.copy(alpha = 0.06f),
                modifier = Modifier.align(Alignment.TopEnd).padding(end = 14.dp)
            )
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(colors.onBackground, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "AYAT HARI INI",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.35.sp,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "QS. ${item.surahName} : ${item.ayahNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = item.arabic,
                    fontFamily = ArabicFontFamily,
                    fontSize = 25.sp,
                    lineHeight = 47.sp,
                    color = colors.onBackground,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(13.dp))
                Text(
                    text = item.translation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(17.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Buka ayat", style = MaterialTheme.typography.labelLarge, color = colors.onBackground)
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_forward),
                        contentDescription = null,
                        tint = colors.onBackground,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "Renungan harian",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun TodayRhythmCard(stats: StreakStats, daysIdle: Int, onOpen: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        if (!reduceMotion && pressed) 0.985f else 1f,
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "rhythmScale"
    )
    var barsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { barsVisible = true }

    val week = remember(stats.days) { stats.days.takeLast(7) }
    val maxValue = remember(week) {
        week.maxOfOrNull { it.readCount + it.playCount }?.coerceAtLeast(1) ?: 1
    }
    val labels = remember(week) {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val formatter = SimpleDateFormat("EE", Locale.forLanguageTag("id-ID"))
        week.map { day ->
            runCatching { formatter.format(parser.parse(day.date)!!).replace(".", "") }
                .getOrDefault(day.date.takeLast(2))
        }
    }
    val todayTotal = stats.todayRead + stats.todayPlay

    LiquidGlass(
        onClick = onOpen,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp),
        radius = 26.dp,
        tint = 0.10f
    ) {
        Column(modifier = Modifier.padding(19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "RITME TILAWAH",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.35.sp,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (stats.streakDays > 0) "${stats.streakDays} hari berturut-turut" else "Mulai ritme hari ini",
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.onBackground
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = colors.onBackground
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StreakFlame(daysIdle = daysIdle, flameSize = 20.dp, pressed = pressed)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stats.streakDays.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.background
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                week.forEachIndexed { index, day ->
                    val total = day.readCount + day.playCount
                    val fraction = (total.toFloat() / maxValue.toFloat()).coerceIn(0f, 1f)
                    val target = if (barsVisible) 5f + 32f * fraction else 3f
                    val barHeight by animateFloatAsState(
                        targetValue = target,
                        animationSpec = tween(
                            durationMillis = if (reduceMotion) 1 else 520,
                            delayMillis = if (reduceMotion) 0 else index * 35
                        ),
                        label = "rhythmBar$index"
                    )
                    val isToday = index == week.lastIndex
                    val barColor = when {
                        total == 0 -> colors.outlineVariant
                        isToday -> colors.onBackground
                        else -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier.height(39.dp),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(18.dp)
                                    .height(barHeight.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(barColor)
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Text(
                            text = labels.getOrElse(index) { "" },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
                            color = if (isToday) colors.onBackground else colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(15.dp))
            HorizontalDivider(color = colors.outlineVariant)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (todayTotal == 0) "Belum ada aktivitas hari ini" else "Hari ini $todayTotal aktivitas",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                Spacer(Modifier.weight(1f))
                Text(
                    text = "Rata-rata ${stats.avgDaily7}/hari",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant
                )
                Spacer(Modifier.width(7.dp))
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_forward),
                    contentDescription = null,
                    tint = colors.onBackground,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun SearchAndFilters(
    query: String,
    onQueryChange: (String) -> Unit,
    filter: SurahFilter,
    onFilterChange: (SurahFilter) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current

    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 26.dp).animateContentSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Cari surah, arti, atau nomor", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) },
            leadingIcon = { Icon(painter = painterResource(R.drawable.ic_search), contentDescription = null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp)) },
            trailingIcon = {
                AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(painter = painterResource(R.drawable.ic_close), contentDescription = "Hapus pencarian", tint = colors.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceVariant,
                unfocusedContainerColor = colors.surfaceVariant,
                focusedBorderColor = colors.outline,
                unfocusedBorderColor = Color.Transparent,
                cursorColor = colors.onSurface
            )
        )

        Spacer(Modifier.height(13.dp))
        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SurahFilter.entries.forEach { item ->
                FilterPill(label = item.label, selected = filter == item, onClick = { onFilterChange(item) })
            }
        }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 0.95f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "pill"
    )
    Surface(
        onClick = onClick,
        interactionSource = interaction,
        modifier = Modifier.graphicsLayer { scaleX = scale; scaleY = scale },
        shape = CircleShape,
        color = if (selected) colors.onBackground else Color.Transparent,
        contentColor = if (selected) colors.background else colors.onSurfaceVariant,
        border = if (selected) null else BorderStroke(1.dp, colors.outline)
    ) {
        Text(text = label, modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun SectionHeader(count: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 28.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Text("Surah", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.weight(1f))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceVariant
        ) {
            Text(
                text = "$count / 114",
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SurahRow(surah: SurahMeta, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "row"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .animateContentSize()
    ) {
        Surface(
            onClick = onClick,
            interactionSource = interaction,
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(43.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = surah.number.toString(),
                        style = MaterialTheme.typography.labelLarge,
                        color = colors.onBackground
                    )
                }
                Spacer(Modifier.width(15.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = surah.latinName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "${surah.translation} · ${surah.ayahCount} ayat",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = surah.nameArabic,
                        fontFamily = ArabicFontFamily,
                        fontSize = 23.sp,
                        lineHeight = 31.sp,
                        color = colors.onBackground,
                        textAlign = TextAlign.End
                    )
                    Spacer(Modifier.height(1.dp))
                    Text(text = surah.place, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                }
            }
        }
        HorizontalDivider(modifier = Modifier.padding(start = 80.dp, end = 22.dp), color = colors.outlineVariant)
    }
}

@Composable
private fun SearchSkeleton() {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 28.dp, bottom = 34.dp).height(56.dp)
            .clip(RoundedCornerShape(20.dp)).background(colors.surfaceVariant)
    )
}

@Composable
private fun SkeletonSurahRow() {
    val colors = MaterialTheme.colorScheme
    val placeholder = colors.surfaceVariant.copy(alpha = 0.62f)
    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(placeholder))
        Spacer(Modifier.width(15.dp))
        Column(modifier = Modifier.weight(1f)) {
            Box(modifier = Modifier.width(150.dp).height(14.dp).clip(RoundedCornerShape(6.dp)).background(placeholder))
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.width(100.dp).height(10.dp).clip(RoundedCornerShape(5.dp)).background(placeholder.copy(alpha = 0.5f)))
        }
        Box(modifier = Modifier.width(64.dp).height(26.dp).clip(RoundedCornerShape(8.dp)).background(placeholder))
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 56.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.size(58.dp), contentAlignment = Alignment.Center) {
            Surface(modifier = Modifier.fillMaxSize(), shape = CircleShape, color = Color.Transparent, border = BorderStroke(1.dp, colors.outline)) {}
            Text(text = "!", style = MaterialTheme.typography.headlineSmall, color = colors.onBackground)
        }
        Spacer(Modifier.height(20.dp))
        Text(text = "Konten gagal dimuat", style = MaterialTheme.typography.titleLarge, color = colors.onBackground, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text = message, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(22.dp))
        Button(onClick = onRetry, shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = colors.onBackground, contentColor = colors.background)) {
            Text("Coba lagi", modifier = Modifier.padding(horizontal = 10.dp))
        }
    }
}

@Composable
private fun EmptyState(query: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = "Surah tidak ditemukan", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (query.isBlank()) "Coba ubah filter." else "Tidak ada hasil untuk \"$query\".",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Api semangat 3D yang menyala terus (flicker halus). Warna mengikuti
 * lamanya Huvana tidak dibuka: hari ini amber, kemarin oranye, 2 hari atau
 * lebih merah, seminggu lebih jadi abu. Hati-hati: tampil di widget Api
 * Semangat juga, pakai logika warna yang sama.
 *
 * Saat kartu Ritme Tilawah ditekan ([pressed] = true), api “menyala-naik”:
 * membesar dengan pegas, inti lebih terang, dan glow melebar — bukan lagi
 * tampilan flat saat disentuh (umpan balik 3D yang diminta pengguna).
 */
@Composable
private fun StreakFlame(
    daysIdle: Int,
    flameSize: androidx.compose.ui.unit.Dp = 20.dp,
    pressed: Boolean = false
) {
    val reduceMotion = LocalReduceMotion.current
    val flameColor = when {
        daysIdle >= 7 -> Color(0xFF8C8577)
        daysIdle >= 2 -> Color(0xFFD9483B)
        daysIdle == 1 -> Color(0xFFD97B3F)
        else -> Color(0xFFE3A455)
    }
    val innerColor = when {
        daysIdle >= 7 -> Color(0xFFB5AEA1)
        daysIdle >= 2 -> Color(0xFFF2907F)
        else -> Color(0xFFF7D9A8)
    }
    val phase = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "api_semangat")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(650, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "api_semangat"
        ).value
    }
    // Reaksi 3D saat ditekan: api membesar (pegas) + glow melebar.
    val flare by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "api_flare"
    )
    Canvas(modifier = Modifier.size(flameSize)) {
        val w = size.width
        val h = size.height
        val cx = size.width / 2f
        val bottom = size.height * 0.94f
        val top = size.height * 0.06f
        val wobble = (phase - 0.5f) * w * 0.22f
        val glowRadius = w * (0.72f + 0.08f * phase) * (1f + 0.55f * flare)

        // Halo ganda bergradien radial — kesan volume/3D, membesar saat flare.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    flameColor.copy(alpha = (0.22f + 0.10f * phase + 0.22f * flare).coerceAtMost(0.62f)),
                    flameColor.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, h * 0.52f),
                radius = glowRadius
            ),
            radius = glowRadius,
            center = Offset(cx, h * 0.52f)
        )

        scale(1f + 0.30f * flare, 1f + 0.30f * flare, pivot = Offset(cx, bottom)) {
            // badan api: gradien vertikal (bawah pekat, ujung terang) = 3D.
            val body = Path().apply {
                moveTo(cx, bottom)
                cubicTo(
                    cx - w * 0.62f, bottom - h * 0.28f,
                    cx - w * 0.5f + wobble * 0.6f, top + h * 0.40f,
                    cx + wobble, top
                )
                cubicTo(
                    cx + w * 0.5f + wobble * 0.6f, top + h * 0.40f,
                    cx + w * 0.62f, bottom - h * 0.28f,
                    cx, bottom
                )
                close()
            }
            drawPath(
                body,
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to flameColor.copy(alpha = 0.88f),
                        0.45f to flameColor,
                        1f to innerColor
                    ),
                    startY = top,
                    endY = bottom
                )
            )

            // api dalam: inti radial memancar dari tengah (volume).
            val innerTop = top + h * 0.34f
            val inner = Path().apply {
                moveTo(cx, bottom - h * 0.06f)
                cubicTo(
                    cx - w * 0.34f, bottom - h * 0.24f,
                    cx - w * 0.3f + wobble * 0.4f, innerTop + h * 0.10f,
                    cx + wobble * 0.55f, innerTop
                )
                cubicTo(
                    cx + w * 0.3f + wobble * 0.4f, innerTop + h * 0.10f,
                    cx + w * 0.34f, bottom - h * 0.24f,
                    cx, bottom - h * 0.06f
                )
                close()
            }
            drawPath(
                inner,
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f + 0.30f * flare),
                        innerColor,
                        flameColor.copy(alpha = 0.45f)
                    ),
                    center = Offset(cx + wobble * 0.4f, bottom - h * 0.30f),
                    radius = w * 0.60f
                )
            )

            // kilau specular kecil di sisi inti — highlight cahaya 3D.
            drawCircle(
                color = Color.White.copy(alpha = (0.55f + 0.25f * flare).coerceAtMost(0.85f)),
                radius = w * 0.10f,
                center = Offset(cx - w * 0.10f + wobble * 0.3f, bottom - h * 0.36f)
            )

            // dasar api (ember) biar terlihat solid.
            drawCircle(
                color = innerColor,
                radius = w * 0.12f,
                center = Offset(cx, bottom - h * 0.02f)
            )
        }
    }
}
