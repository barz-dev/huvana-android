package com.huvana.app.data

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.huvana.app.model.Bookmark
import com.huvana.app.model.LastRead
import com.huvana.app.model.MemorizationEntry
import com.huvana.app.model.MemorizationStatus
import com.huvana.app.model.ReadingProgress
import com.huvana.app.model.VerseNote
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Stable
class AppPreferences(context: Context) {

    private val appContext = context.applicationContext

    private val prefs = context.getSharedPreferences("huvana_prefs", Context.MODE_PRIVATE)

    var themeMode by mutableStateOf(prefs.getString(KEY_THEME, "system") ?: "system")
        private set

    var themeStyle by mutableStateOf(prefs.getString(KEY_THEME_STYLE, "HUVANA_NIGHT") ?: "HUVANA_NIGHT")
        private set

    var missYouEnabled by mutableStateOf(prefs.getBoolean(KEY_MISS_YOU_ENABLED, true))
        private set

    var lastOpenAt by mutableLongStateOf(prefs.getLong(KEY_LAST_OPEN_AT, 0L))
        private set

    var onboardingDone by mutableStateOf(readOnboardingDone())
        private set

    var arabicSize by mutableFloatStateOf(prefs.getFloat(KEY_ARABIC_SIZE, 27f))
        private set

    var translationSize by mutableFloatStateOf(prefs.getFloat(KEY_TRANSLATION_SIZE, 15f))
        private set

    var showTranslation by mutableStateOf(prefs.getBoolean(KEY_SHOW_TRANSLATION, true))
        private set

    var showWordByWord by mutableStateOf(prefs.getBoolean(KEY_SHOW_WBW, false))
        private set

    var showTransliteration by mutableStateOf(prefs.getBoolean(KEY_SHOW_TRANSLIT, false))
        private set

    var showTajweed by mutableStateOf(prefs.getBoolean(KEY_SHOW_TAJWEED, false))
        private set

    var lastRead by mutableStateOf(readLastRead())
        private set

    var bookmarks by mutableStateOf(readBookmarks())
        private set

    var notes by mutableStateOf(readNotes())
        private set

    var reciterId by mutableIntStateOf(prefs.getInt(KEY_RECITER, 7))
        private set

    var tafsirId by mutableIntStateOf(prefs.getInt(KEY_TAFSIR, 169))
        private set

    var translationId by mutableIntStateOf(prefs.getInt(KEY_TRANSLATION, 33))
        private set

    var playbackSpeed by mutableFloatStateOf(prefs.getFloat(KEY_PLAYBACK_SPEED, 1.0f))
        private set

    var repeatMode by mutableStateOf(prefs.getString(KEY_REPEAT_MODE, "OFF") ?: "OFF")
        private set

    var sleepTimerMinutes by mutableIntStateOf(prefs.getInt(KEY_SLEEP_TIMER, 0))
        private set

    var autoScrollAudio by mutableStateOf(prefs.getBoolean(KEY_AUTO_SCROLL_AUDIO, true))
        private set

    var ayahAudioMode by mutableStateOf(prefs.getBoolean(KEY_AYAH_AUDIO_MODE, true))
        private set

    var searchHistory by mutableStateOf(readStringList(KEY_SEARCH_HISTORY))
        private set

    var readingProgress by mutableStateOf(readProgress())
        private set

    var khatamTargetDays by mutableIntStateOf(prefs.getInt(KEY_KHATAM_TARGET, 30))
        private set
    var khatamStartDate by mutableStateOf(prefs.getString(KEY_KHATAM_START_DATE, "") ?: "")
        private set
    var khatamStartVerse by mutableIntStateOf(prefs.getInt(KEY_KHATAM_START_VERSE, 0))
        private set

    var prayerCityId by mutableStateOf(prefs.getString(KEY_PRAYER_CITY, PrayerCities.default.id) ?: PrayerCities.default.id)
        private set
    var prayerMethod by mutableStateOf(prefs.getString(KEY_PRAYER_METHOD, PrayerMethod.KEMENAG.name) ?: PrayerMethod.KEMENAG.name)
        private set
    var prayerAsrHanafi by mutableStateOf(prefs.getBoolean(KEY_PRAYER_ASR_HANAFI, false))
        private set
    var prayerRemindersEnabled by mutableStateOf(prefs.getBoolean(KEY_PRAYER_REMINDERS, false))
        private set
    var prayerReminderMinutes by mutableIntStateOf(prefs.getInt(KEY_PRAYER_REMINDER_MINUTES, 0))
        private set
    var prayerEnabledIds by mutableStateOf(
        readStringSet(KEY_PRAYER_ENABLED).ifEmpty {
            setOf(Prayer.FAJR.id, Prayer.DHUHR.id, Prayer.ASR.id, Prayer.MAGHRIB.id, Prayer.ISHA.id)
        }
    )
        private set

    var adhanEnabled by mutableStateOf(prefs.getBoolean(KEY_ADHAN_ENABLED, true))
        private set

    var fajrAdhanEnabled by mutableStateOf(prefs.getBoolean(KEY_FAJR_ADHAN_ENABLED, true))
        private set

    /** Pengalaman alarm adzan layar penuh (di atas layar kunci). */
    var adhanAlarmEnabled by mutableStateOf(prefs.getBoolean(KEY_ADHAN_ALARM_ENABLED, true))
        private set

    /** Alarm imsak & berbuka Ramadan — hanya berbunyi selama bulan Ramadan. */
    var ramadanImsakEnabled by mutableStateOf(prefs.getBoolean(KEY_RAMADAN_IMSAK, true))
        private set
    var ramadanIftarEnabled by mutableStateOf(prefs.getBoolean(KEY_RAMADAN_IFTAR, true))
        private set
    var ramadanAlarmScreenEnabled by mutableStateOf(prefs.getBoolean(KEY_RAMADAN_ALARM_SCREEN, true))
        private set
    var ramadanCountdownEnabled by mutableStateOf(prefs.getBoolean(KEY_RAMADAN_COUNTDOWN, true))
        private set

    /** Unduhan offline "invis" seluruh Al-Qur'an di latar belakang. */
    var quranOfflineAuto by mutableStateOf(prefs.getBoolean(KEY_QURAN_OFFLINE_AUTO, true))
        private set
    var quranOfflineWifiOnly by mutableStateOf(prefs.getBoolean(KEY_QURAN_OFFLINE_WIFI, true))
        private set
    var quranOfflineProgress by mutableIntStateOf(prefs.getInt(KEY_QURAN_OFFLINE_PROGRESS, 0))

    var permissionsDone by mutableStateOf(prefs.getBoolean(KEY_PERMISSIONS_DONE, false))
        private set

    var worshipLog by mutableStateOf(readWorshipLog())
        private set

    var tasbihCount by mutableIntStateOf(prefs.getInt(KEY_TASBIH_COUNT, 0))
        private set

    var tasbihTotal by mutableIntStateOf(prefs.getInt(KEY_TASBIH_TOTAL, 0))
        private set

    var tasbihTarget by mutableIntStateOf(prefs.getInt(KEY_TASBIH_TARGET, 33))
        private set

    var tasbihDhikrId by mutableStateOf(prefs.getString(KEY_TASBIH_DHIKR, "subhanallah") ?: "subhanallah")
        private set

    var tasbihSound by mutableStateOf(prefs.getString(KEY_TASBIH_SOUND, "kling") ?: "kling")
        private set

    var tasbihVibrate by mutableStateOf(prefs.getBoolean(KEY_TASBIH_VIBRATE, true))
        private set

    /** Gaya navigasi bawah: SLIDING / EXPANDING / DOT / NOTCH / FLOATING */
    var navStyle by mutableStateOf(prefs.getString(KEY_NAV_STYLE, "SLIDING") ?: "SLIDING")
        private set

    var navHideOnScroll by mutableStateOf(prefs.getBoolean(KEY_NAV_HIDE_ON_SCROLL, false))
        private set

    /** Sudah memilih gaya visual saat pertama kali buka aplikasi. */
    var stylePickerDone by mutableStateOf(prefs.getBoolean(KEY_STYLE_PICKER_DONE, false))
        private set

    var reminderEnabled by mutableStateOf(prefs.getBoolean(KEY_REMINDER_ENABLED, false))
        private set

    var reminderHour by mutableIntStateOf(prefs.getInt(KEY_REMINDER_HOUR, 20))
        private set

    var reminderMinute by mutableIntStateOf(prefs.getInt(KEY_REMINDER_MINUTE, 0))
        private set

    var notificationPermissionAsked by mutableStateOf(
        prefs.getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false)
    )
        private set

    var lastAudioSurah by mutableIntStateOf(prefs.getInt(KEY_LAST_AUDIO_SURAH, 0))
        private set
    var lastAudioAyah by mutableIntStateOf(prefs.getInt(KEY_LAST_AUDIO_AYAH, 0))
        private set
    var lastAudioReciter by mutableIntStateOf(prefs.getInt(KEY_LAST_AUDIO_RECITER, 0))
        private set
    var lastAudioPositionMs by mutableLongStateOf(prefs.getLong(KEY_LAST_AUDIO_POS, 0L))
        private set

    var skipMessageDate by mutableStateOf(prefs.getString(KEY_SKIP_MSG_DATE, "") ?: "")
        private set
    var skipMessageText by mutableStateOf(prefs.getString(KEY_SKIP_MSG_TEXT, "") ?: "")
        private set

    var lastUpdateCheckMs by mutableLongStateOf(prefs.getLong(KEY_LAST_UPDATE_CHECK, 0L))
        private set
    var dismissedUpdateTag by mutableStateOf(prefs.getString(KEY_DISMISSED_UPDATE, "") ?: "")
        private set
    var updateNotifiedTag by mutableStateOf(prefs.getString(KEY_UPDATE_NOTIFIED, "") ?: "")
        private set

    var highContrast by mutableStateOf(prefs.getBoolean(KEY_HIGH_CONTRAST, false))
        private set
    var largeControls by mutableStateOf(prefs.getBoolean(KEY_LARGE_CONTROLS, false))
        private set
    var reduceMotion by mutableStateOf(prefs.getBoolean(KEY_REDUCE_MOTION, false))
        private set
    var keepScreenOn by mutableStateOf(prefs.getBoolean(KEY_KEEP_SCREEN_ON, false))
        private set
    var arabicLineSpacing by mutableFloatStateOf(prefs.getFloat(KEY_ARABIC_LINE_SPACING, 1.9f))
        private set
    var audioWifiOnly by mutableStateOf(prefs.getBoolean(KEY_AUDIO_WIFI_ONLY, false))
        private set
    var fridayReminderEnabled by mutableStateOf(prefs.getBoolean(KEY_FRIDAY_REMINDER, true))
        private set
    var fridayReminderHour by mutableIntStateOf(prefs.getInt(KEY_FRIDAY_HOUR, 6))
        private set
    var fridayReminderMinute by mutableIntStateOf(prefs.getInt(KEY_FRIDAY_MINUTE, 0))
        private set
    var thursdayNightReminder by mutableStateOf(prefs.getBoolean(KEY_THURSDAY_NIGHT, false))
        private set
    var islamicEventNotifications by mutableStateOf(prefs.getBoolean(KEY_EVENT_NOTIFICATIONS, true))
        private set
    var hijriAdjustment by mutableIntStateOf(prefs.getInt(KEY_HIJRI_ADJUSTMENT, 0))
        private set
    var memorizationEntries by mutableStateOf(readMemorizationEntries())
        private set
    var contentFavorites by mutableStateOf(readStringList(KEY_CONTENT_FAVORITES).toSet())
        private set
    var audioFavorites by mutableStateOf(readStringList(KEY_AUDIO_FAVORITES).toSet())
        private set

    fun updateThemeMode(mode: String) {
        themeMode = mode
        prefs.edit().putString(KEY_THEME, mode).apply()
    }

    fun updateThemeStyle(key: String) {
        themeStyle = key
        prefs.edit().putString(KEY_THEME_STYLE, key).apply()
    }

    fun updateMissYouEnabled(enabled: Boolean) {
        missYouEnabled = enabled
        prefs.edit().putBoolean(KEY_MISS_YOU_ENABLED, enabled).apply()
    }

    fun markOpenNow() {
        lastOpenAt = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_OPEN_AT, lastOpenAt).apply()
    }

    fun lastMissYouKey(): String = prefs.getString(KEY_LAST_MISS_YOU, "") ?: ""

    fun markMissYouNotified(key: String) {
        prefs.edit().putString(KEY_LAST_MISS_YOU, key).apply()
    }

    fun updateArabicSize(sp: Float) {
        arabicSize = sp.coerceIn(20f, 44f)
        prefs.edit().putFloat(KEY_ARABIC_SIZE, arabicSize).apply()
    }

    fun updateTranslationSize(sp: Float) {
        translationSize = sp.coerceIn(12f, 24f)
        prefs.edit().putFloat(KEY_TRANSLATION_SIZE, translationSize).apply()
    }

    fun updateShowTranslation(enabled: Boolean) {
        showTranslation = enabled
        prefs.edit().putBoolean(KEY_SHOW_TRANSLATION, enabled).apply()
    }

    fun updateShowWordByWord(enabled: Boolean) {
        showWordByWord = enabled
        prefs.edit().putBoolean(KEY_SHOW_WBW, enabled).apply()
    }

    fun updateShowTransliteration(enabled: Boolean) {
        showTransliteration = enabled
        prefs.edit().putBoolean(KEY_SHOW_TRANSLIT, enabled).apply()
    }

    fun updateShowTajweed(enabled: Boolean) {
        showTajweed = enabled
        prefs.edit().putBoolean(KEY_SHOW_TAJWEED, enabled).apply()
    }

    fun updateReciter(id: Int) {
        reciterId = id
        prefs.edit().putInt(KEY_RECITER, id).apply()
    }

    fun updateTafsir(id: Int) {
        tafsirId = id
        prefs.edit().putInt(KEY_TAFSIR, id).apply()
    }

    fun updateTranslation(id: Int) {
        translationId = id
        prefs.edit().putInt(KEY_TRANSLATION, id).apply()
    }

    fun updatePlaybackSpeed(speed: Float) {
        playbackSpeed = speed.coerceIn(0.5f, 2.0f)
        prefs.edit().putFloat(KEY_PLAYBACK_SPEED, playbackSpeed).apply()
    }

    fun updateRepeatMode(mode: String) {
        repeatMode = mode
        prefs.edit().putString(KEY_REPEAT_MODE, mode).apply()
    }

    fun updateSleepTimerMinutes(minutes: Int) {
        sleepTimerMinutes = minutes.coerceIn(0, 120)
        prefs.edit().putInt(KEY_SLEEP_TIMER, sleepTimerMinutes).apply()
    }

    fun updateAutoScrollAudio(enabled: Boolean) {
        autoScrollAudio = enabled
        prefs.edit().putBoolean(KEY_AUTO_SCROLL_AUDIO, enabled).apply()
    }

    fun updateAyahAudioMode(enabled: Boolean) {
        ayahAudioMode = enabled
        prefs.edit().putBoolean(KEY_AYAH_AUDIO_MODE, enabled).apply()
    }

    fun updateAccessibility(
        highContrast: Boolean = this.highContrast,
        largeControls: Boolean = this.largeControls,
        reduceMotion: Boolean = this.reduceMotion,
        keepScreenOn: Boolean = this.keepScreenOn,
        lineSpacing: Float = arabicLineSpacing
    ) {
        this.highContrast = highContrast
        this.largeControls = largeControls
        this.reduceMotion = reduceMotion
        this.keepScreenOn = keepScreenOn
        arabicLineSpacing = lineSpacing.coerceIn(1.5f, 2.5f)
        prefs.edit()
            .putBoolean(KEY_HIGH_CONTRAST, highContrast)
            .putBoolean(KEY_LARGE_CONTROLS, largeControls)
            .putBoolean(KEY_REDUCE_MOTION, reduceMotion)
            .putBoolean(KEY_KEEP_SCREEN_ON, keepScreenOn)
            .putFloat(KEY_ARABIC_LINE_SPACING, arabicLineSpacing)
            .apply()
    }

    fun updateAudioWifiOnly(enabled: Boolean) {
        audioWifiOnly = enabled
        prefs.edit().putBoolean(KEY_AUDIO_WIFI_ONLY, enabled).apply()
    }

    fun updateFridayReminder(enabled: Boolean, hour: Int = fridayReminderHour, minute: Int = fridayReminderMinute, thursdayNight: Boolean = thursdayNightReminder) {
        fridayReminderEnabled = enabled
        fridayReminderHour = hour.coerceIn(0, 23)
        fridayReminderMinute = minute.coerceIn(0, 59)
        thursdayNightReminder = thursdayNight
        prefs.edit().putBoolean(KEY_FRIDAY_REMINDER, enabled)
            .putInt(KEY_FRIDAY_HOUR, fridayReminderHour)
            .putInt(KEY_FRIDAY_MINUTE, fridayReminderMinute).putBoolean(KEY_THURSDAY_NIGHT, thursdayNight).apply()
    }

    fun updateIslamicEvents(enabled: Boolean, adjustment: Int = hijriAdjustment) {
        islamicEventNotifications = enabled
        hijriAdjustment = adjustment.coerceIn(-2, 2)
        prefs.edit().putBoolean(KEY_EVENT_NOTIFICATIONS, enabled)
            .putInt(KEY_HIJRI_ADJUSTMENT, hijriAdjustment).apply()
    }

    fun saveMemorization(entry: MemorizationEntry) {
        memorizationEntries = (memorizationEntries.filterNot { it.key == entry.key } + entry)
            .sortedWith(compareBy({ it.surah }, { it.startAyah }))
        persistMemorizationEntries()
    }

    fun removeMemorization(key: String) {
        memorizationEntries = memorizationEntries.filterNot { it.key == key }
        persistMemorizationEntries()
    }

    fun toggleContentFavorite(id: String): Boolean {
        val next = contentFavorites.toMutableSet()
        val added = if (id in next) { next.remove(id); false } else { next.add(id); true }
        contentFavorites = next
        saveStringList(KEY_CONTENT_FAVORITES, next.sorted())
        return added
    }

    fun isSurahAudioFavorite(surahNumber: Int): Boolean =
        surahNumber.toString() in audioFavorites

    fun toggleAudioFavorite(surahNumber: Int): Boolean {
        val key = surahNumber.toString()
        val next = audioFavorites.toMutableSet()
        val added = if (key in next) { next.remove(key); false } else { next.add(key); true }
        audioFavorites = next
        saveStringList(KEY_AUDIO_FAVORITES, next.sortedBy { it.toIntOrNull() ?: 999 })
        return added
    }

    fun updateKhatamTarget(days: Int) {
        khatamTargetDays = days.coerceIn(1, 365)
        prefs.edit().putInt(KEY_KHATAM_TARGET, khatamTargetDays).apply()
    }

    fun startKhatamPlan(days: Int, startVerse: Int) {
        khatamTargetDays = days.coerceIn(1, 365)
        khatamStartDate = todayKey()
        khatamStartVerse = startVerse.coerceIn(0, KHATAM_TOTAL_VERSES - 1)
        prefs.edit()
            .putInt(KEY_KHATAM_TARGET, khatamTargetDays)
            .putString(KEY_KHATAM_START_DATE, khatamStartDate)
            .putInt(KEY_KHATAM_START_VERSE, khatamStartVerse)
            .apply()
    }

    fun ensureKhatamPlan(startVerse: Int): Boolean {
        if (khatamStartDate.isNotBlank()) return false
        startKhatamPlan(khatamTargetDays, startVerse)
        return true
    }

    fun updatePrayerCity(id: String) {
        prayerCityId = PrayerCities.byId(id).id
        prefs.edit().putString(KEY_PRAYER_CITY, prayerCityId).apply()
    }

    fun updatePrayerMethod(method: PrayerMethod) {
        prayerMethod = method.name
        prefs.edit().putString(KEY_PRAYER_METHOD, prayerMethod).apply()
    }

    fun updatePrayerAsrHanafi(enabled: Boolean) {
        prayerAsrHanafi = enabled
        prefs.edit().putBoolean(KEY_PRAYER_ASR_HANAFI, enabled).apply()
    }

    fun updatePrayerReminders(
        enabled: Boolean,
        minutesBefore: Int = prayerReminderMinutes,
        enabledIds: Set<String> = prayerEnabledIds
    ) {
        prayerRemindersEnabled = enabled
        prayerReminderMinutes = minutesBefore.coerceIn(0, 30)
        prayerEnabledIds = enabledIds.ifEmpty { prayerEnabledIds }
        prefs.edit()
            .putBoolean(KEY_PRAYER_REMINDERS, enabled)
            .putInt(KEY_PRAYER_REMINDER_MINUTES, prayerReminderMinutes)
            .putString(KEY_PRAYER_ENABLED, JSONArray(prayerEnabledIds.toList()).toString())
            .apply()
    }

    fun updateAdhanSettings(enabled: Boolean = adhanEnabled, fajrEnabled: Boolean = fajrAdhanEnabled) {
        adhanEnabled = enabled
        fajrAdhanEnabled = fajrEnabled
        prefs.edit().putBoolean(KEY_ADHAN_ENABLED, enabled)
            .putBoolean(KEY_FAJR_ADHAN_ENABLED, fajrEnabled).apply()
    }

    fun updateAdhanAlarmEnabled(enabled: Boolean) {
        adhanAlarmEnabled = enabled
        prefs.edit().putBoolean(KEY_ADHAN_ALARM_ENABLED, enabled).apply()
    }

    fun updateRamadanAlarms(
        imsak: Boolean = ramadanImsakEnabled,
        iftar: Boolean = ramadanIftarEnabled,
        alarmScreen: Boolean = ramadanAlarmScreenEnabled
    ) {
        ramadanImsakEnabled = imsak
        ramadanIftarEnabled = iftar
        ramadanAlarmScreenEnabled = alarmScreen
        prefs.edit()
            .putBoolean(KEY_RAMADAN_IMSAK, imsak)
            .putBoolean(KEY_RAMADAN_IFTAR, iftar)
            .putBoolean(KEY_RAMADAN_ALARM_SCREEN, alarmScreen)
            .apply()
    }

    fun updateRamadanCountdown(enabled: Boolean) {
        ramadanCountdownEnabled = enabled
        prefs.edit().putBoolean(KEY_RAMADAN_COUNTDOWN, enabled).apply()
    }

    fun updateQuranOffline(auto: Boolean = quranOfflineAuto, wifiOnly: Boolean = quranOfflineWifiOnly) {
        quranOfflineAuto = auto
        quranOfflineWifiOnly = wifiOnly
        prefs.edit()
            .putBoolean(KEY_QURAN_OFFLINE_AUTO, auto)
            .putBoolean(KEY_QURAN_OFFLINE_WIFI, wifiOnly)
            .apply()
    }

    fun updateQuranOfflineProgress(percent: Int) {
        quranOfflineProgress = percent.coerceIn(0, 100)
        prefs.edit().putInt(KEY_QURAN_OFFLINE_PROGRESS, quranOfflineProgress).apply()
    }

    fun setPermissionsDone() {
        permissionsDone = true
        prefs.edit().putBoolean(KEY_PERMISSIONS_DONE, true).apply()
    }

    fun isWorshipDone(id: String, date: String = todayKey()): Boolean =
        worshipLog[date]?.contains(id) == true

    fun worshipCount(date: String = todayKey()): Int = worshipLog[date]?.size ?: 0

    fun toggleWorship(id: String) {
        val date = todayKey()
        val current = (worshipLog[date] ?: emptySet()).toMutableSet()
        if (!current.add(id)) current.remove(id)
        val updated = worshipLog.toMutableMap()
        if (current.isEmpty()) updated.remove(date) else updated[date] = current
        worshipLog = updated.entries
            .sortedByDescending { it.key }
            .take(120)
            .associate { it.key to it.value }
        persistWorship()
    }

    fun updateReminder(enabled: Boolean, hour: Int = reminderHour, minute: Int = reminderMinute) {
        reminderEnabled = enabled
        reminderHour = hour.coerceIn(0, 23)
        reminderMinute = minute.coerceIn(0, 59)
        prefs.edit()
            .putBoolean(KEY_REMINDER_ENABLED, enabled)
            .putInt(KEY_REMINDER_HOUR, reminderHour)
            .putInt(KEY_REMINDER_MINUTE, reminderMinute)
            .apply()
    }

    fun markNotificationPermissionAsked() {
        notificationPermissionAsked = true
        prefs.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, true).apply()
    }

    fun saveLastRead(
        surahNumber: Int,
        surahName: String,
        ayah: Int,
        total: Int,
        visibleAyahs: Collection<Int> = listOf(ayah)
    ) {
        if (ayah <= 0 || total <= 0) return
        lastRead = LastRead(surahNumber, surahName, ayah, total)
        prefs.edit()
            .putInt(KEY_LAST_SURAH, surahNumber)
            .putString(KEY_LAST_SURAH_NAME, surahName)
            .putInt(KEY_LAST_AYAH, ayah)
            .putInt(KEY_LAST_TOTAL, total)
            .apply()
        recordReadingProgress(surahNumber, visibleAyahs)
    }

    fun saveLastAudio(surah: Int, ayah: Int, reciter: Int, positionMs: Long) {
        lastAudioSurah = surah
        lastAudioAyah = ayah
        lastAudioReciter = reciter
        lastAudioPositionMs = positionMs
        prefs.edit()
            .putInt(KEY_LAST_AUDIO_SURAH, surah)
            .putInt(KEY_LAST_AUDIO_AYAH, ayah)
            .putInt(KEY_LAST_AUDIO_RECITER, reciter)
            .putLong(KEY_LAST_AUDIO_POS, positionMs)
            .apply()
    }

    fun addSearchHistory(query: String) {
        val q = query.trim()
        if (q.length < 2) return
        val updated = (listOf(q) + searchHistory.filterNot { it.equals(q, true) }).take(12)
        searchHistory = updated
        saveStringList(KEY_SEARCH_HISTORY, updated)
    }

    fun clearSearchHistory() {
        searchHistory = emptyList()
        saveStringList(KEY_SEARCH_HISTORY, emptyList())
    }

    fun isBookmarked(surahNumber: Int, ayahNumber: Int): Boolean =
        bookmarks.any { it.surahNumber == surahNumber && it.ayahNumber == ayahNumber }

    fun toggleBookmark(
        surahNumber: Int,
        surahName: String,
        ayahNumber: Int,
        arabic: String,
        translation: String,
        folder: String = "",
        tags: List<String> = emptyList()
    ): Boolean {
        val existing = bookmarks.firstOrNull {
            it.surahNumber == surahNumber && it.ayahNumber == ayahNumber
        }
        bookmarks = if (existing == null) {
            (listOf(
                Bookmark(
                    surahNumber = surahNumber,
                    surahName = surahName,
                    ayahNumber = ayahNumber,
                    arabic = arabic,
                    translation = translation,
                    createdAt = System.currentTimeMillis(),
                    folder = folder,
                    tags = tags
                )
            ) + bookmarks).take(MAX_BOOKMARKS)
        } else {
            bookmarks.filterNot {
                it.surahNumber == surahNumber && it.ayahNumber == ayahNumber
            }
        }
        persistBookmarks()
        return existing == null
    }

    fun updateBookmarkMeta(surahNumber: Int, ayahNumber: Int, folder: String, tags: List<String>) {
        bookmarks = bookmarks.map {
            if (it.surahNumber == surahNumber && it.ayahNumber == ayahNumber) {
                it.copy(folder = folder, tags = tags)
            } else it
        }
        persistBookmarks()
    }

    fun removeBookmark(surahNumber: Int, ayahNumber: Int) {
        bookmarks = bookmarks.filterNot {
            it.surahNumber == surahNumber && it.ayahNumber == ayahNumber
        }
        persistBookmarks()
    }

    fun clearBookmarks() {
        bookmarks = emptyList()
        persistBookmarks()
    }

    fun bookmarkFolders(): List<String> =
        bookmarks.map { it.folder.trim() }.filter { it.isNotBlank() }.distinct().sorted()

    fun noteFor(surahNumber: Int, ayahNumber: Int): String? =
        notes.firstOrNull { it.surahNumber == surahNumber && it.ayahNumber == ayahNumber }?.text

    fun saveNote(surahNumber: Int, ayahNumber: Int, surahName: String, text: String) {
        val clean = text.trim()
        val existing = notes.filterNot { it.surahNumber == surahNumber && it.ayahNumber == ayahNumber }
        notes = if (clean.isBlank()) existing else {
            (listOf(
                VerseNote(
                    surahNumber = surahNumber,
                    ayahNumber = ayahNumber,
                    surahName = surahName,
                    text = clean,
                    updatedAt = System.currentTimeMillis()
                )
            ) + existing).take(MAX_NOTES)
        }
        persistNotes()
    }

    fun removeNote(surahNumber: Int, ayahNumber: Int) {
        notes = notes.filterNot { it.surahNumber == surahNumber && it.ayahNumber == ayahNumber }
        persistNotes()
    }

    fun recordReadingProgress(surahNumber: Int, ayahNumber: Int) =
        recordReadingProgress(surahNumber, listOf(ayahNumber))

    fun recordReadingProgress(surahNumber: Int, ayahNumbers: Collection<Int>) {
        val validAyahs = ayahNumbers.asSequence().filter { it > 0 }.distinct().toList()
        if (validAyahs.isEmpty()) return
        val today = todayKey()
        val current = readingProgress
        val dayMap = current.daily.toMutableMap()
        val daySet = (dayMap[today] ?: emptySet()).toMutableSet()
        val before = daySet.size
        validAyahs.forEach { ayah -> daySet += "$surahNumber:$ayah" }
        val added = daySet.size - before
        if (added <= 0) return
        dayMap[today] = daySet
        val trimmed = trimDaily(dayMap)
        readingProgress = current.copy(
            daily = trimmed,
            lastDate = today,
            totalVersesRead = (current.totalVersesRead + added).coerceAtMost(500000)
        )
        persistProgress()
        clearSkipMessageIfActive()
    }

    fun recordPlayActivity(count: Int = 1) {
        if (count <= 0) return
        val today = todayKey()
        val current = readingProgress
        val play = current.playDaily.toMutableMap()
        play[today] = (play[today] ?: 0) + count
        val trimmedPlay = play.entries.sortedByDescending { it.key }.take(120).associate { it.key to it.value }
        readingProgress = current.copy(
            playDaily = trimmedPlay,
            lastDate = today,
            totalPlayedAyah = (current.totalPlayedAyah + count).coerceAtMost(500000)
        )
        persistProgress()
        clearSkipMessageIfActive()
    }

    fun hasActivityOn(date: String): Boolean {
        val d = readingProgress.daily[date]
        val p = readingProgress.playDaily[date] ?: 0
        return (d?.isNotEmpty() == true) || p > 0
    }

    fun evaluateSkipMessage() {
        val today = todayKey()
        val yesterday = dayOffset(-1)
        val beforeYesterday = dayOffset(-2)
        // show message today if yesterday had no activity (and it's a new day context)
        if (!hasActivityOn(yesterday) && (hasActivityOn(beforeYesterday) || readingProgress.lastDate.isNotBlank() || lastRead != null)) {
            val msg = "Kamu belum membaca Al-Qur'an selama 1 hari"
            if (skipMessageDate != today || skipMessageText != msg) {
                skipMessageDate = today
                skipMessageText = msg
                prefs.edit().putString(KEY_SKIP_MSG_DATE, today).putString(KEY_SKIP_MSG_TEXT, msg).apply()
            }
        } else if (skipMessageDate.isNotBlank() && skipMessageDate != today) {
            // clear old
            skipMessageDate = ""
            skipMessageText = ""
            prefs.edit().remove(KEY_SKIP_MSG_DATE).remove(KEY_SKIP_MSG_TEXT).apply()
        }
    }

    fun dismissSkipMessage() {
        skipMessageDate = ""
        skipMessageText = ""
        prefs.edit().remove(KEY_SKIP_MSG_DATE).remove(KEY_SKIP_MSG_TEXT).apply()
    }

    private fun clearSkipMessageIfActive() {
        if (skipMessageDate == todayKey() && skipMessageText.isNotBlank()) {
            dismissSkipMessage()
        }
    }

    fun markUpdateChecked() {
        lastUpdateCheckMs = System.currentTimeMillis()
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, lastUpdateCheckMs).apply()
    }

    fun dismissUpdateTag(tag: String) {
        dismissedUpdateTag = tag
        prefs.edit().putString(KEY_DISMISSED_UPDATE, tag).apply()
    }

    fun markUpdateNotified(tag: String) {
        updateNotifiedTag = tag
        prefs.edit().putString(KEY_UPDATE_NOTIFIED, tag).apply()
    }

    /**
     * Onboarding hanya tampil sekali. Penanda disimpan ganda: di
     * SharedPreferences dan di file biasa di filesDir. Kalau satu hilang
     * (misalnya data prefs terhapus), tinggal salin ulang dari yang lain.
     */
    private fun onboardingMarker(): File {
        val dir = File(appContext.filesDir, "huvana_state")
        runCatching { dir.mkdirs() }
        return File(dir, "onboarding_done")
    }

    private fun readOnboardingDone(): Boolean {
        val prefFlag = prefs.getBoolean(KEY_ONBOARDING_DONE, false)
        val marker = runCatching { onboardingMarker().isFile }.getOrDefault(false)
        if (!prefFlag && !marker) return false
        // Salin ulang ke penyimpanan yang hilang supaya tetap konsisten.
        if (!prefFlag) prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        if (!marker) runCatching { onboardingMarker().writeText("1") }
        return true
    }

    fun setOnboardingDone() {
        onboardingDone = true
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
        runCatching { onboardingMarker().writeText("1") }
    }

    fun resetOnboarding() {
        onboardingDone = false
        prefs.edit().putBoolean(KEY_ONBOARDING_DONE, false).apply()
        runCatching { onboardingMarker().delete() }
    }

    fun clearDismissedUpdate() {
        dismissedUpdateTag = ""
        prefs.edit().remove(KEY_DISMISSED_UPDATE).apply()
    }

    private fun trimDaily(dayMap: MutableMap<String, Set<String>>): Map<String, Set<String>> =
        dayMap.entries.sortedByDescending { it.key }.take(120).associate { it.key to it.value }

    private fun dayOffset(offset: Int): String {
        val cal = java.util.Calendar.getInstance()
        cal.add(java.util.Calendar.DAY_OF_YEAR, offset)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun resetReadingProgress() {
        readingProgress = ReadingProgress()
        persistProgress()
    }

    fun exportUserData(): String {
        val bookmarkArray = JSONArray().also { arr -> bookmarks.forEach { b -> arr.put(JSONObject()
            .put("surah", b.surahNumber).put("surahName", b.surahName).put("ayah", b.ayahNumber)
            .put("arabic", b.arabic).put("translation", b.translation).put("createdAt", b.createdAt)
            .put("folder", b.folder).put("tags", JSONArray(b.tags))) } }
        val noteArray = JSONArray().also { arr -> notes.forEach { n -> arr.put(JSONObject()
            .put("surah", n.surahNumber).put("ayah", n.ayahNumber).put("surahName", n.surahName)
            .put("text", n.text).put("updatedAt", n.updatedAt)) } }
        val memArray = JSONArray().also { arr -> memorizationEntries.forEach { e -> arr.put(JSONObject()
            .put("surah", e.surah).put("name", e.surahName).put("start", e.startAyah).put("end", e.endAyah)
            .put("status", e.status.name).put("reviewAt", e.reviewAt).put("updatedAt", e.updatedAt)) } }
        return JSONObject().put("app", "Huvana").put("format", 1).put("bookmarks", bookmarkArray)
            .put("notes", noteArray).put("memorization", memArray).toString(2)
    }

    /** Exports every preference; audio and cache files stay excluded. */
    fun exportCompleteBackup(): String {
        val values = JSONArray()
        prefs.all.toSortedMap().forEach { (key, value) ->
            val item = JSONObject().put("key", key)
            when (value) {
                is Boolean -> item.put("type", "boolean").put("value", value)
                is Int -> item.put("type", "int").put("value", value)
                is Long -> item.put("type", "long").put("value", value)
                is Float -> item.put("type", "float").put("value", value.toDouble())
                is String -> item.put("type", "string").put("value", value)
                is Set<*> -> item.put("type", "string_set").put("value", JSONArray(value.filterIsInstance<String>()))
                else -> return@forEach
            }
            values.put(item)
        }
        return JSONObject().put("app", "Huvana").put("format", 2)
            .put("createdAt", System.currentTimeMillis()).put("preferences", values).toString(2)
    }

    fun importCompleteBackup(raw: String): Boolean = try {
        val root = JSONObject(raw)
        require(root.optString("app") == "Huvana" && root.optInt("format") == 2)
        val values = root.getJSONArray("preferences")
        require(values.length() <= 500)
        val editor = prefs.edit().clear()
        for (i in 0 until values.length()) {
            val item = values.getJSONObject(i)
            val key = item.getString("key")
            require(key.length in 1..100 && key.all { it.isLetterOrDigit() || it == '_' })
            when (item.getString("type")) {
                "boolean" -> editor.putBoolean(key, item.getBoolean("value"))
                "int" -> editor.putInt(key, item.getInt("value"))
                "long" -> editor.putLong(key, item.getLong("value"))
                "float" -> editor.putFloat(key, item.getDouble("value").toFloat())
                "string" -> editor.putString(key, item.getString("value").takeIf { it.length <= 200_000 })
                "string_set" -> editor.putStringSet(key, buildSet {
                    val array = item.getJSONArray("value")
                    require(array.length() <= 2_000)
                    for (j in 0 until array.length()) add(array.getString(j).take(500))
                })
                else -> error("unsupported backup value")
            }
        }
        require(editor.commit())
        true
    } catch (_: Throwable) { false }

    fun importUserData(raw: String): Boolean = try {
        val root = JSONObject(raw)
        val bs = root.optJSONArray("bookmarks") ?: JSONArray()
        bookmarks = buildList(bs.length()) { for (i in 0 until bs.length()) { val o = bs.getJSONObject(i); add(Bookmark(
            o.getInt("surah"), o.optString("surahName"), o.getInt("ayah"), o.optString("arabic"),
            o.optString("translation"), o.optLong("createdAt", System.currentTimeMillis()), o.optString("folder"),
            o.optJSONArray("tags")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList())) } }
        val ns = root.optJSONArray("notes") ?: JSONArray()
        notes = buildList(ns.length()) { for (i in 0 until ns.length()) { val o = ns.getJSONObject(i); add(VerseNote(
            o.getInt("surah"), o.getInt("ayah"), o.optString("surahName"), o.optString("text"), o.optLong("updatedAt"))) } }
        val ms = root.optJSONArray("memorization") ?: JSONArray()
        memorizationEntries = buildList(ms.length()) { for (i in 0 until ms.length()) { val o = ms.getJSONObject(i); add(MemorizationEntry(
            o.getInt("surah"), o.optString("name"), o.getInt("start"), o.getInt("end"),
            runCatching { MemorizationStatus.valueOf(o.optString("status")) }.getOrDefault(MemorizationStatus.NEW),
            o.optLong("reviewAt"), o.optLong("updatedAt"))) } }
        persistBookmarks(); persistNotes(); persistMemorizationEntries(); true
    } catch (_: Throwable) { false }

    private fun persistWorship() {
        val obj = JSONObject()
        worshipLog.forEach { (date, ids) -> obj.put(date, JSONArray(ids.toList())) }
        prefs.edit().putString(KEY_WORSHIP_LOG, obj.toString()).apply()
    }

    fun bumpTasbih() {
        tasbihCount += 1
        tasbihTotal += 1
        prefs.edit()
            .putInt(KEY_TASBIH_COUNT, tasbihCount)
            .putInt(KEY_TASBIH_TOTAL, tasbihTotal)
            .apply()
        if (tasbihCount >= tasbihTarget) {
            tasbihCount = 0
            prefs.edit().putInt(KEY_TASBIH_COUNT, 0).apply()
        }
    }

    fun resetTasbih() {
        tasbihCount = 0
        prefs.edit().putInt(KEY_TASBIH_COUNT, 0).apply()
    }

    fun updateTasbihTarget(target: Int) {
        tasbihTarget = target.coerceIn(11, 10000)
        prefs.edit().putInt(KEY_TASBIH_TARGET, tasbihTarget).apply()
    }

    fun updateTasbihDhikr(id: String) {
        tasbihDhikrId = id
        prefs.edit().putString(KEY_TASBIH_DHIKR, id).apply()
    }

    fun updateTasbihSound(key: String) {
        tasbihSound = key
        prefs.edit().putString(KEY_TASBIH_SOUND, key).apply()
    }

    fun updateTasbihVibrate(enabled: Boolean) {
        tasbihVibrate = enabled
        prefs.edit().putBoolean(KEY_TASBIH_VIBRATE, enabled).apply()
    }

    fun updateNavStyle(style: String) {
        navStyle = style
        prefs.edit().putString(KEY_NAV_STYLE, style).apply()
    }

    fun updateNavHideOnScroll(hide: Boolean) {
        navHideOnScroll = hide
        prefs.edit().putBoolean(KEY_NAV_HIDE_ON_SCROLL, hide).apply()
    }

    fun markStylePickerDone() {
        stylePickerDone = true
        prefs.edit().putBoolean(KEY_STYLE_PICKER_DONE, true).apply()
    }

    fun resetStylePicker() {
        stylePickerDone = false
        prefs.edit().putBoolean(KEY_STYLE_PICKER_DONE, false).apply()
    }

    private fun readWorshipLog(): Map<String, Set<String>> {
        val raw = prefs.getString(KEY_WORSHIP_LOG, null) ?: return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { date ->
                    val arr = obj.optJSONArray(date) ?: return@forEach
                    val ids = buildSet {
                        for (i in 0 until arr.length()) {
                            val id = arr.optString(i)
                            if (id.isNotBlank()) add(id)
                        }
                    }
                    if (ids.isNotEmpty()) put(date, ids)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun readStringSet(key: String): Set<String> {
        val raw = prefs.getString(key, null) ?: return emptySet()
        return try {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun persistBookmarks() {
        val array = JSONArray()
        bookmarks.forEach { bookmark ->
            array.put(
                JSONObject()
                    .put("surah", bookmark.surahNumber)
                    .put("surahName", bookmark.surahName)
                    .put("ayah", bookmark.ayahNumber)
                    .put("arabic", bookmark.arabic)
                    .put("translation", bookmark.translation)
                    .put("createdAt", bookmark.createdAt)
                    .put("folder", bookmark.folder)
                    .put("tags", JSONArray(bookmark.tags))
            )
        }
        prefs.edit().putString(KEY_BOOKMARKS, array.toString()).apply()
    }

    private fun readBookmarks(): List<Bookmark> {
        val raw = prefs.getString(KEY_BOOKMARKS, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val surah = o.optInt("surah")
                    val ayah = o.optInt("ayah")
                    if (surah > 0 && ayah > 0) {
                        val tagsArr = o.optJSONArray("tags")
                        val tags = buildList {
                            if (tagsArr != null) for (j in 0 until tagsArr.length()) {
                                val t = tagsArr.optString(j).trim()
                                if (t.isNotBlank()) add(t)
                            }
                        }
                        add(
                            Bookmark(
                                surahNumber = surah,
                                surahName = o.optString("surahName", "Surah $surah"),
                                ayahNumber = ayah,
                                arabic = o.optString("arabic"),
                                translation = o.optString("translation"),
                                createdAt = o.optLong("createdAt"),
                                folder = o.optString("folder"),
                                tags = tags
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistNotes() {
        val array = JSONArray()
        notes.forEach { n ->
            array.put(
                JSONObject()
                    .put("surah", n.surahNumber)
                    .put("ayah", n.ayahNumber)
                    .put("surahName", n.surahName)
                    .put("text", n.text)
                    .put("updatedAt", n.updatedAt)
            )
        }
        prefs.edit().putString(KEY_NOTES, array.toString()).apply()
    }

    private fun readNotes(): List<VerseNote> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val o = array.getJSONObject(i)
                    val surah = o.optInt("surah")
                    val ayah = o.optInt("ayah")
                    val text = o.optString("text")
                    if (surah > 0 && ayah > 0 && text.isNotBlank()) {
                        add(
                            VerseNote(
                                surahNumber = surah,
                                ayahNumber = ayah,
                                surahName = o.optString("surahName", "Surah $surah"),
                                text = text,
                                updatedAt = o.optLong("updatedAt")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun persistProgress() {
        val obj = JSONObject()
            .put("lastDate", readingProgress.lastDate)
            .put("total", readingProgress.totalVersesRead)
            .put("totalPlayed", readingProgress.totalPlayedAyah)
        val daily = JSONObject()
        readingProgress.daily.forEach { (k, v) ->
            daily.put(k, JSONArray(v.toList()))
        }
        obj.put("daily", daily)
        val playDaily = JSONObject()
        readingProgress.playDaily.forEach { (k, v) -> playDaily.put(k, v) }
        obj.put("playDaily", playDaily)
        prefs.edit().putString(KEY_PROGRESS, obj.toString()).apply()
    }

    private fun readProgress(): ReadingProgress {
        val raw = prefs.getString(KEY_PROGRESS, null) ?: return ReadingProgress()
        return try {
            val obj = JSONObject(raw)
            val dailyObj = obj.optJSONObject("daily") ?: JSONObject()
            val daily = LinkedHashMap<String, Set<String>>()
            dailyObj.keys().forEach { k ->
                val arr = dailyObj.optJSONArray(k) ?: JSONArray()
                val set = buildSet {
                    for (i in 0 until arr.length()) add(arr.optString(i))
                }
                if (set.isNotEmpty()) daily[k] = set
            }
            val playObj = obj.optJSONObject("playDaily") ?: JSONObject()
            val playDaily = LinkedHashMap<String, Int>()
            playObj.keys().forEach { k ->
                val v = playObj.optInt(k, 0)
                if (v > 0) playDaily[k] = v
            }
            ReadingProgress(
                daily = daily,
                playDaily = playDaily,
                lastDate = obj.optString("lastDate"),
                totalVersesRead = obj.optInt("total", 0),
                totalPlayedAyah = obj.optInt("totalPlayed", 0)
            )
        } catch (_: Exception) {
            ReadingProgress()
        }
    }

    private fun readLastRead(): LastRead? {
        val surah = prefs.getInt(KEY_LAST_SURAH, 0)
        val ayah = prefs.getInt(KEY_LAST_AYAH, 0)
        val total = prefs.getInt(KEY_LAST_TOTAL, 0)
        if (surah <= 0 || ayah <= 0 || total <= 0) return null
        return LastRead(
            surahNumber = surah,
            surahName = prefs.getString(KEY_LAST_SURAH_NAME, "") ?: "Surah $surah",
            ayah = ayah,
            totalAyah = total
        )
    }

    private fun persistMemorizationEntries() {
        val arr = JSONArray()
        memorizationEntries.forEach { e ->
            arr.put(JSONObject().put("surah", e.surah).put("name", e.surahName)
                .put("start", e.startAyah).put("end", e.endAyah).put("status", e.status.name)
                .put("reviewAt", e.reviewAt).put("updatedAt", e.updatedAt))
        }
        prefs.edit().putString(KEY_MEMORIZATION, arr.toString()).apply()
    }

    private fun readMemorizationEntries(): List<MemorizationEntry> {
        val raw = prefs.getString(KEY_MEMORIZATION, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(MemorizationEntry(o.getInt("surah"), o.optString("name"), o.getInt("start"), o.getInt("end"),
                        runCatching { MemorizationStatus.valueOf(o.optString("status")) }.getOrDefault(MemorizationStatus.NEW),
                        o.optLong("reviewAt"), o.optLong("updatedAt")))
                }
            }
        } catch (_: Throwable) { emptyList() }
    }

    private fun saveStringList(key: String, values: List<String>) {
        prefs.edit().putString(key, JSONArray(values).toString()).apply()
    }

    private fun readStringList(key: String): List<String> {
        val raw = prefs.getString(key, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }.filter { it.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun todayKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_THEME_STYLE = "theme_style"
        const val KEY_MISS_YOU_ENABLED = "miss_you_enabled"
        const val KEY_LAST_OPEN_AT = "last_open_at"
        const val KEY_LAST_MISS_YOU = "last_miss_you_key"
        const val KEY_ONBOARDING_DONE = "onboarding_done"
        const val KEY_ARABIC_SIZE = "arabic_size"
        const val KEY_TRANSLATION_SIZE = "translation_size"
        const val KEY_SHOW_TRANSLATION = "show_translation"
        const val KEY_SHOW_WBW = "show_wbw"
        const val KEY_SHOW_TRANSLIT = "show_translit"
        const val KEY_SHOW_TAJWEED = "show_tajweed"
        const val KEY_LAST_SURAH = "last_surah"
        const val KEY_LAST_SURAH_NAME = "last_surah_name"
        const val KEY_LAST_AYAH = "last_ayah"
        const val KEY_LAST_TOTAL = "last_total"
        const val KEY_BOOKMARKS = "bookmarks"
        const val KEY_NOTES = "verse_notes"
        const val KEY_RECITER = "reciter_id"
        const val KEY_TAFSIR = "tafsir_id"
        const val KEY_TRANSLATION = "translation_id"
        const val KEY_PLAYBACK_SPEED = "playback_speed"
        const val KEY_REPEAT_MODE = "repeat_mode"
        const val KEY_SLEEP_TIMER = "sleep_timer"
        const val KEY_AUTO_SCROLL_AUDIO = "auto_scroll_audio"
        const val KEY_AYAH_AUDIO_MODE = "ayah_audio_mode"
        const val KEY_SEARCH_HISTORY = "search_history"
        const val KEY_PROGRESS = "reading_progress"
        const val KEY_KHATAM_TARGET = "khatam_target"
        const val KEY_KHATAM_START_DATE = "khatam_start_date"
        const val KEY_KHATAM_START_VERSE = "khatam_start_verse"
        const val KEY_PRAYER_CITY = "prayer_city"
        const val KEY_PRAYER_METHOD = "prayer_method"
        const val KEY_PRAYER_ASR_HANAFI = "prayer_asr_hanafi"
        const val KEY_PRAYER_REMINDERS = "prayer_reminders_enabled"
        const val KEY_PRAYER_REMINDER_MINUTES = "prayer_reminder_minutes"
        const val KEY_PRAYER_ENABLED = "prayer_enabled_ids"
        const val KEY_ADHAN_ENABLED = "adhan_enabled"
        const val KEY_FAJR_ADHAN_ENABLED = "fajr_adhan_enabled"
        const val KEY_ADHAN_ALARM_ENABLED = "adhan_alarm_enabled"
        const val KEY_RAMADAN_IMSAK = "ramadan_imsak_enabled"
        const val KEY_RAMADAN_IFTAR = "ramadan_iftar_enabled"
        const val KEY_RAMADAN_ALARM_SCREEN = "ramadan_alarm_screen"
        const val KEY_RAMADAN_COUNTDOWN = "ramadan_countdown_enabled"
        const val KEY_QURAN_OFFLINE_AUTO = "quran_offline_auto"
        const val KEY_QURAN_OFFLINE_WIFI = "quran_offline_wifi_only"
        const val KEY_QURAN_OFFLINE_PROGRESS = "quran_offline_progress"
        const val KEY_PERMISSIONS_DONE = "permissions_done"
        const val KEY_WORSHIP_LOG = "worship_log"
        const val KEY_TASBIH_COUNT = "tasbih_count"
        const val KEY_TASBIH_TOTAL = "tasbih_total"
        const val KEY_TASBIH_TARGET = "tasbih_target"
        const val KEY_TASBIH_DHIKR = "tasbih_dhikr"
        const val KEY_TASBIH_SOUND = "tasbih_sound"
        const val KEY_TASBIH_VIBRATE = "tasbih_vibrate"
        const val KEY_NAV_STYLE = "nav_style"
        const val KEY_NAV_HIDE_ON_SCROLL = "nav_hide_on_scroll"
        const val KEY_STYLE_PICKER_DONE = "style_picker_done"
        const val KHATAM_TOTAL_VERSES = 6236
        const val KEY_REMINDER_ENABLED = "reminder_enabled"
        const val KEY_REMINDER_HOUR = "reminder_hour"
        const val KEY_REMINDER_MINUTE = "reminder_minute"
        const val KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked"
        const val KEY_LAST_AUDIO_SURAH = "last_audio_surah"
        const val KEY_LAST_AUDIO_AYAH = "last_audio_ayah"
        const val KEY_LAST_AUDIO_RECITER = "last_audio_reciter"
        const val KEY_LAST_AUDIO_POS = "last_audio_pos"
        const val KEY_SKIP_MSG_DATE = "skip_msg_date"
        const val KEY_SKIP_MSG_TEXT = "skip_msg_text"
        const val KEY_LAST_UPDATE_CHECK = "last_update_check_ms"
        const val KEY_DISMISSED_UPDATE = "dismissed_update_tag"
        const val KEY_UPDATE_NOTIFIED = "update_notified_tag"
        const val KEY_HIGH_CONTRAST = "access_high_contrast"
        const val KEY_LARGE_CONTROLS = "access_large_controls"
        const val KEY_REDUCE_MOTION = "access_reduce_motion"
        const val KEY_KEEP_SCREEN_ON = "access_keep_screen_on"
        const val KEY_ARABIC_LINE_SPACING = "access_arabic_line_spacing"
        const val KEY_AUDIO_WIFI_ONLY = "audio_wifi_only"
        const val KEY_FRIDAY_REMINDER = "friday_reminder_enabled"
        const val KEY_FRIDAY_HOUR = "friday_reminder_hour"
        const val KEY_FRIDAY_MINUTE = "friday_reminder_minute"
        const val KEY_THURSDAY_NIGHT = "thursday_night_reminder"
        const val KEY_EVENT_NOTIFICATIONS = "islamic_event_notifications"
        const val KEY_HIJRI_ADJUSTMENT = "hijri_adjustment"
        const val KEY_MEMORIZATION = "memorization_entries"
        const val KEY_CONTENT_FAVORITES = "content_favorites"
        const val KEY_AUDIO_FAVORITES = "audio_favorites"
        const val MAX_BOOKMARKS = 1000
        const val MAX_NOTES = 1000
    }
}
