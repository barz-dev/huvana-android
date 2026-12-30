package com.huvana.app.ui

import android.app.Activity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.data.AppUpdateInfo
import com.huvana.app.data.SurahAudioPlayer
import com.huvana.app.data.UpdateCheckResult
import com.huvana.app.data.UpdateRepository
import com.huvana.app.ui.screens.BookmarksScreen
import com.huvana.app.ui.screens.HomeScreen
import com.huvana.app.ui.screens.JuzScreen
import com.huvana.app.ui.screens.NotesScreen
import com.huvana.app.ui.screens.PageDetailScreen
import com.huvana.app.ui.screens.PagesScreen
import com.huvana.app.ui.screens.ProgressScreen
import com.huvana.app.ui.screens.ReaderScreen
import com.huvana.app.ui.screens.SearchScreen
import com.huvana.app.ui.screens.MemorizationScreen
import com.huvana.app.ui.screens.IslamicContentScreen
import com.huvana.app.ui.screens.LearnScreen
import com.huvana.app.ui.screens.DocsScreen
import com.huvana.app.ui.screens.FaqScreen
import com.huvana.app.ui.screens.LabSheet
import com.huvana.app.ui.screens.QuranNavigationScreen
import com.huvana.app.ui.screens.TajweedGuideScreen
import com.huvana.app.ui.screens.AudioDownloadsScreen
import com.huvana.app.ui.screens.TutorialGuideScreen
import com.huvana.app.ui.screens.FeatureCatalogScreen
import com.huvana.app.ui.screens.HuvanaMenuActions
import com.huvana.app.ui.screens.HuvanaMenuSheet
import com.huvana.app.ui.screens.IbadahScreen
import com.huvana.app.ui.screens.TasbihScreen
import com.huvana.app.ui.screens.IslamicCalendarScreen
import com.huvana.app.ui.screens.LyricVideoScreen
import com.huvana.app.ui.screens.FridayScreen
import com.huvana.app.ui.screens.KhatamScreen
import com.huvana.app.ui.screens.PrayerScreen
import com.huvana.app.ui.StylePickerScreen
import com.huvana.app.ui.components.HuvanaBackdrop
import com.huvana.app.ui.components.HuvanaDock
import com.huvana.app.ui.components.HuvanaDockItem
import com.huvana.app.ui.components.HuvanaDockStyle
import com.huvana.app.ui.theme.HuvanaStyleOf
import com.huvana.app.ui.theme.HuvanaTheme

@Composable
fun HuvanaApp(prefs: AppPreferences, updateRequestKey: Int = 0, navRequestKey: Int = 0) {
    val context = LocalContext.current
    var pendingUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
    LaunchedEffect(updateRequestKey) {
        when (val result = UpdateRepository.checkForUpdate(context)) {
            is UpdateCheckResult.Available -> {
                prefs.markUpdateChecked()
                if (result.info.tagName != prefs.dismissedUpdateTag) {
                    pendingUpdate = result.info
                }
            }
            is UpdateCheckResult.UpToDate -> prefs.markUpdateChecked()
            is UpdateCheckResult.Error -> Unit
        }
    }
    val audioPlayer = remember { SurahAudioPlayer(context) }
    DisposableEffect(audioPlayer, prefs) {
        audioPlayer.onAyahPlayed = { _, _ -> prefs.recordPlayActivity(1) }
        onDispose {
            audioPlayer.onAyahPlayed = null
            audioPlayer.release()
        }
    }
    LaunchedEffect(
        audioPlayer.isPlaying,
        audioPlayer.activeSurahNumber,
        audioPlayer.activeAyahNumber,
        audioPlayer.activeReciterId
    ) {
        while (audioPlayer.isPlaying &&
            audioPlayer.activeSurahNumber in 1..114 &&
            audioPlayer.activeReciterId > 0
        ) {
            audioPlayer.syncPosition()
            prefs.saveLastAudio(
                audioPlayer.activeSurahNumber,
                audioPlayer.activeAyahNumber.coerceAtLeast(1),
                audioPlayer.activeReciterId,
                audioPlayer.positionMs
            )
            kotlinx.coroutines.delay(3_000)
        }
        if (audioPlayer.activeSurahNumber in 1..114 && audioPlayer.activeReciterId > 0) {
            audioPlayer.syncPosition()
            prefs.saveLastAudio(
                audioPlayer.activeSurahNumber,
                audioPlayer.activeAyahNumber.coerceAtLeast(1),
                audioPlayer.activeReciterId,
                audioPlayer.positionMs
            )
        }
    }
    val darkTheme = when (prefs.themeMode) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
            view.keepScreenOn = prefs.keepScreenOn
        }
    }

    HuvanaTheme(
        style = HuvanaStyleOf(prefs.themeStyle),
        darkTheme = darkTheme,
        highContrast = prefs.highContrast,
        largeText = prefs.largeControls
    ) {
      CompositionLocalProvider(LocalReduceMotion provides prefs.reduceMotion) {
        var showStylePicker by rememberSaveable { mutableStateOf(!prefs.stylePickerDone) }
        var showOnboarding by rememberSaveable { mutableStateOf(!prefs.onboardingDone) }
        if (showStylePicker) {
            StylePickerScreen(
                prefs = prefs,
                onDone = { showStylePicker = false }
            )
        } else if (showOnboarding) {
            HuvanaOnboarding(onFinish = {
                prefs.setOnboardingDone()
                showOnboarding = false
            })
        } else if (!prefs.permissionsDone) {
            com.huvana.app.ui.PermissionsScreen(onFinish = {
                prefs.setPermissionsDone()
            })
        } else {
        var showSettings by rememberSaveable { mutableStateOf(false) }
        var menuOpen by rememberSaveable { mutableStateOf(false) }
        var labOpen by rememberSaveable { mutableStateOf(false) }
        val navController = rememberNavController()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = navBackStackEntry?.destination?.route

        val navigateTab: (String) -> Unit = { route ->
            if (currentRoute != route) {
                navController.navigate(route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        val menuActions = HuvanaMenuActions(
            openSearch = { navController.navigate("search") { launchSingleTop = true } },
            openCatalog = { navController.navigate("feature-catalog") { launchSingleTop = true } },
            openJuz = { navController.navigate("juz") { launchSingleTop = true } },
            openPages = { navController.navigate("pages") { launchSingleTop = true } },
            openNavigation = { navController.navigate("quran-navigation") { launchSingleTop = true } },
            openIbadah = { navController.navigate("ibadah") { launchSingleTop = true } },
            openPrayer = { navController.navigate("prayer") { launchSingleTop = true } },
            openTasbih = { navController.navigate("tasbih") { launchSingleTop = true } },
            openKhatam = { navController.navigate("khatam") { launchSingleTop = true } },
            openMemorization = { navController.navigate("memorization") { launchSingleTop = true } },
            openContent = { navController.navigate("islamic-content") { launchSingleTop = true } },
            openCalendar = { navController.navigate("islamic-calendar") { launchSingleTop = true } },
            openFriday = { navController.navigate("friday") { launchSingleTop = true } },
            openLyricVideo = { navController.navigate("lyric-video") { launchSingleTop = true } },
            openAudioDownloads = { navController.navigate("audio-downloads") { launchSingleTop = true } },
            openTajweed = { navController.navigate("tajweed-guide") { launchSingleTop = true } },
            openLearn = { navController.navigate("learn") { launchSingleTop = true } },
            openLab = { labOpen = true },
            openDocs = { navController.navigate("docs") { launchSingleTop = true } },
            openFaq = { navController.navigate("faq") { launchSingleTop = true } },
            openBookmarks = { navController.navigate("bookmarks") { launchSingleTop = true } },
            openNotes = { navController.navigate("notes") { launchSingleTop = true } },
            openProgress = { navController.navigate("progress") { launchSingleTop = true } },
            openSettings = { showSettings = true }
        )

        // Widget meminta membuka rute tertentu (mis. lanjut baca / jadwal salat).
        LaunchedEffect(navRequestKey) {
            val route = com.huvana.app.MainActivity.pendingNavRoute
            if (!route.isNullOrBlank()) {
                com.huvana.app.MainActivity.pendingNavRoute = null
                runCatching {
                    navController.navigate(route) { launchSingleTop = true }
                }
            }
        }

        val enter: EnterTransition = if (prefs.reduceMotion) EnterTransition.None else fadeIn(tween(200, easing = FastOutSlowInEasing)) +
            slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { it / 12 }
        val exit: ExitTransition = if (prefs.reduceMotion) ExitTransition.None else fadeOut(tween(140, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 22 }
        val popEnter: EnterTransition = if (prefs.reduceMotion) EnterTransition.None else fadeIn(tween(190, easing = FastOutSlowInEasing)) +
            slideInHorizontally(animationSpec = tween(240, easing = FastOutSlowInEasing)) { -it / 12 }
        val popExit: ExitTransition = if (prefs.reduceMotion) ExitTransition.None else fadeOut(tween(150, easing = FastOutSlowInEasing)) +
            slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { it / 22 }

        // Dock otomatis menyembunyikan diri saat konten digulir ke bawah
        // (opsional; ala "hide on scroll" di aplikasi bacaan).
        var dockHidden by remember { mutableStateOf(false) }
        val dockHideConnection = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (available.y < -8f && !dockHidden) dockHidden = true
                    else if (available.y > 8f && dockHidden) dockHidden = false
                    return Offset.Zero
                }
            }
        }
        val dockOffset by animateDpAsState(
            targetValue = if (dockHidden && prefs.navHideOnScroll) 140.dp else 0.dp,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = 300f),
            label = "dockOffset"
        )

        HuvanaBackdrop {
            Box(modifier = Modifier.fillMaxSize().nestedScroll(dockHideConnection)) {
            NavHost(
                navController = navController,
                startDestination = "home",
                enterTransition = { enter },
                exitTransition = { exit },
                popEnterTransition = { popEnter },
                popExitTransition = { popExit }
            ) {
                composable("home") {
                    HomeScreen(
                        prefs = prefs,
                        onOpenSurah = { number, ayah ->
                            navController.navigate("reader/$number?ayah=$ayah")
                        },
                        onOpenSearch = { navController.navigate("search") },
                        onOpenBookmarks = { navController.navigate("bookmarks") },
                        onOpenJuz = { navController.navigate("juz") },
                        onOpenProgress = { navController.navigate("progress") },
                        onOpenNotes = { navController.navigate("notes") },
                        onOpenPages = { navController.navigate("pages") },
                        onOpenMemorization = { navController.navigate("memorization") },
                        onOpenContent = { navController.navigate("islamic-content") },
                        onOpenNavigation = { navController.navigate("quran-navigation") },
                        onOpenTajweed = { navController.navigate("tajweed-guide") },
                        onOpenAudioDownloads = { navController.navigate("audio-downloads") },
                        onOpenLyricVideo = { navController.navigate("lyric-video") },
                        onOpenCalendar = { navController.navigate("islamic-calendar") },
                        onOpenFriday = { navController.navigate("friday") },
                        onOpenPrayer = { navController.navigate("prayer") },
                        onOpenKhatam = { navController.navigate("khatam") },
                        onOpenSettings = { showSettings = true },
                        onOpenCatalog = { navController.navigate("feature-catalog") }
                    )
                }
                composable("ibadah") {
                    IbadahScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenPrayer = { navController.navigate("prayer") { launchSingleTop = true } },
                        onOpenTasbih = { navController.navigate("tasbih") { launchSingleTop = true } },
                        onOpenKhatam = { navController.navigate("khatam") { launchSingleTop = true } },
                        onOpenMemorization = { navController.navigate("memorization") { launchSingleTop = true } },
                        onOpenCalendar = { navController.navigate("islamic-calendar") { launchSingleTop = true } },
                        onOpenContent = { navController.navigate("islamic-content") { launchSingleTop = true } },
                        onOpenFriday = { navController.navigate("friday") { launchSingleTop = true } },
                        onOpenTajweed = { navController.navigate("tajweed-guide") { launchSingleTop = true } }
                    )
                }
                composable("tasbih") { TasbihScreen(prefs) { navController.popBackStack() } }
                composable("feature-catalog") { FeatureCatalogScreen { navController.popBackStack() } }
                composable("search") {
                    SearchScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAyah = { surah, ayah ->
                            navController.navigate("reader/$surah?ayah=$ayah")
                        }
                    )
                }
                composable("bookmarks") {
                    BookmarksScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenAyah = { surah, ayah ->
                            navController.navigate("reader/$surah?ayah=$ayah")
                        }
                    )
                }
                composable("juz") {
                    JuzScreen(
                        onBack = { navController.popBackStack() },
                        onOpenAyah = { surah, ayah ->
                            navController.navigate("reader/$surah?ayah=$ayah")
                        }
                    )
                }
                composable("progress") {
                    ProgressScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable("notes") {
                    NotesScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenAyah = { surah, ayah ->
                            navController.navigate("reader/$surah?ayah=$ayah")
                        }
                    )
                }
                composable("pages") {
                    PagesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPage = { page -> navController.navigate("page/$page") }
                    )
                }
                composable("memorization") { MemorizationScreen(prefs, audioPlayer) { navController.popBackStack() } }
                composable(
                    route = "islamic-content?tab={tab}",
                    arguments = listOf(navArgument("tab") {
                        type = NavType.StringType
                        defaultValue = "dua"
                    })
                ) { entry ->
                    IslamicContentScreen(
                        prefs = prefs,
                        initialTab = entry.arguments?.getString("tab") ?: "dua"
                    ) { navController.popBackStack() }
                }
                composable("docs") { DocsScreen { navController.popBackStack() } }
                composable("faq") { FaqScreen { navController.popBackStack() } }
                composable("learn") {
                    LearnScreen(
                        onBack = { navController.popBackStack() },
                        onOpenHadith = { navController.navigate("islamic-content?tab=hadith") { launchSingleTop = true } },
                        onOpenTajweed = { navController.navigate("tajweed-guide") { launchSingleTop = true } },
                        onOpenTutorial = { id -> navController.navigate("tutorial/$id") { launchSingleTop = true } }
                    )
                }
                composable(
                    route = "tutorial/{id}",
                    arguments = listOf(navArgument("id") { type = NavType.StringType })
                ) { entry ->
                    TutorialGuideScreen(
                        guideId = entry.arguments?.getString("id") ?: "wudhu",
                        onBack = { navController.popBackStack() }
                    )
                }
                composable("quran-navigation") { QuranNavigationScreen(
                    onBack = { navController.popBackStack() },
                    onOpenAyah = { s, a -> navController.navigate("reader/$s?ayah=$a") },
                    onOpenPages = { navController.navigate("pages") }
                ) }
                composable("tajweed-guide") { TajweedGuideScreen { navController.popBackStack() } }
                composable("audio-downloads") { AudioDownloadsScreen(prefs) { navController.popBackStack() } }
                composable(
                    route = "lyric-video?surah={surah}",
                    arguments = listOf(
                        navArgument("surah") {
                            type = NavType.IntType
                            defaultValue = -1
                        }
                    )
                ) { entry ->
                    LyricVideoScreen(
                        initialSurah = entry.arguments?.getInt("surah") ?: -1,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable("islamic-calendar") { IslamicCalendarScreen(prefs) { navController.popBackStack() } }
                composable("friday") { FridayScreen(prefs, { navController.popBackStack() }, { navController.navigate("reader/18?ayah=1") }) }
                composable("prayer") { PrayerScreen(prefs) { navController.popBackStack() } }
                composable("khatam") {
                    KhatamScreen(
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenReading = { surah, ayah ->
                            navController.navigate("reader/$surah?ayah=$ayah")
                        }
                    )
                }
                composable(
                    route = "page/{page}",
                    arguments = listOf(navArgument("page") { type = NavType.IntType })
                ) { entry ->
                    val page = entry.arguments?.getInt("page") ?: 1
                    PageDetailScreen(
                        page = page,
                        prefs = prefs,
                        onBack = { navController.popBackStack() },
                        onOpenAyah = { surah, ayah -> navController.navigate("reader/$surah?ayah=$ayah") }
                    )
                }
                composable(
                    route = "reader/{number}?ayah={ayah}",
                    arguments = listOf(
                        navArgument("number") { type = NavType.IntType },
                        navArgument("ayah") {
                            type = NavType.IntType
                            defaultValue = 1
                        }
                    )
                ) { entry ->
                    val number = entry.arguments?.getInt("number") ?: 1
                    val ayah = entry.arguments?.getInt("ayah") ?: 1
                    ReaderScreen(
                        surahNumber = number,
                        initialAyah = ayah,
                        prefs = prefs,
                        audioPlayer = audioPlayer,
                        onBack = { navController.popBackStack() },
                        onOpenSettings = { showSettings = true },
                        onOpenLyricVideo = { navController.navigate("lyric-video/$number") }
                    )
                }
            }

            // Dock navigasi global — mengambang di atas konten pada rute utama.
            val dockRoutes = setOf("home", "search", "learn", "ibadah", "tasbih", "feature-catalog")
            if (currentRoute in dockRoutes) {
                val remainingWorship = (9 - prefs.worshipCount()).coerceIn(0, 9)
                HuvanaDock(
                    style = HuvanaDockStyle.of(prefs.navStyle),
                    items = listOf(
                        HuvanaDockItem(R.drawable.ic_home, "Beranda", selected = currentRoute == "home") { navigateTab("home") },
                        HuvanaDockItem(R.drawable.ic_search, "Cari", selected = currentRoute == "search") { navigateTab("search") },
                        HuvanaDockItem(R.drawable.ic_book_open, "Belajar", selected = currentRoute == "learn") { navigateTab("learn") },
                        HuvanaDockItem(R.drawable.ic_video, "Studio", selected = currentRoute?.startsWith("lyric-video") == true) { navigateTab("lyric-video") },
                        HuvanaDockItem(R.drawable.ic_moon, "Ibadah", selected = currentRoute == "ibadah", badge = remainingWorship) { navigateTab("ibadah") },
                        HuvanaDockItem(R.drawable.ic_menu, "Menu", selected = false) { menuOpen = true }
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .offset(y = dockOffset)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                )
            }
            }
        }

        if (menuOpen) {
            HuvanaMenuSheet(actions = menuActions, onDismiss = { menuOpen = false })
        }

        if (labOpen) {
            LabSheet(prefs = prefs, onDismiss = { labOpen = false })
        }

        if (showSettings) {
            SettingsSheet(
                prefs = prefs,
                onUpdateFound = { info ->
                    pendingUpdate = info
                    showSettings = false
                },
                onOpenDocs = { navController.navigate("docs") { launchSingleTop = true } },
                onOpenFaq = { navController.navigate("faq") { launchSingleTop = true } },
                onOpenLab = {
                    showSettings = false
                    labOpen = true
                },
                onDismiss = { showSettings = false }
            )
        }

        val update = pendingUpdate
        if (update != null) {
            UpdateAvailableDialog(
                info = update,
                currentVersion = UpdateRepository.currentVersionName(context),
                onDismiss = { pendingUpdate = null },
                onSkipVersion = {
                    prefs.dismissUpdateTag(update.tagName)
                    pendingUpdate = null
                },
                onOpenRelease = { UpdateRepository.openUrl(context, update.htmlUrl) }
            )
        }
        }
      }
    }
}
