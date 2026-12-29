package com.huvana.app.data

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.net.Uri
import androidx.annotation.RawRes
import com.huvana.app.R

/**
 * Pemutar suara klik tasbih berbasis SoundPool — latensi sangat rendah supaya
 * bunyi muncul persis saat jari menyentuh counter.
 *
 * Ada 6 template bawaan (bebas lisensi, disintesis khusus untuk Huvana) plus
 * opsi suara sendiri: pengguna memilih file audio lewat sistem pemilih file
 * (SAF); file disalin ke penyimpanan internal lalu dimuat ke SoundPool.
 */
object TasbihSoundPlayer {

    data class SoundOption(val key: String, val label: String, @RawRes val res: Int?)

    /** Template suara yang tersedia. res == null berarti "suara sendiri". */
    val options: List<SoundOption> = listOf(
        SoundOption("kling", "Kling", R.raw.tasbih_kling),
        SoundOption("click", "Klik", R.raw.tasbih_click),
        SoundOption("tak", "Tak kayu", R.raw.tasbih_tak),
        SoundOption("ding", "Ding", R.raw.tasbih_ding),
        SoundOption("beep", "Bip", R.raw.tasbih_beep),
        SoundOption("water", "Tetes air", R.raw.tasbih_water),
        SoundOption("custom", "Suara sendiri", null),
        SoundOption("off", "Tanpa suara", null)
    )

    fun labelOf(key: String): String = options.firstOrNull { it.key == key }?.label ?: key

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private var pool: SoundPool? = null
    private val ids = HashMap<Int, Int>()
    private var customId = 0
    private var loaded = HashSet<Int>()
    private var customContext: Context? = null

    private fun ensurePool(context: Context): SoundPool {
        pool?.let { return it }
        val p = SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(attrs)
            .build()
        p.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) loaded += sampleId
        }
        pool = p
        options.forEach { option ->
            option.res?.let { res ->
                ids[res] = p.load(context, res, 1)
            }
        }
        return p
    }

    /**
     * Ganti suara kustom. [uri] dikosongkan untuk kembali ke template.
     * File disalin ke penyimpanan internal supaya akses tetap sah setelah
     * izin sementara SAF kedaluwarsa.
     */
    fun setCustomSound(context: Context, uri: Uri?) {
        val appContext = context.applicationContext
        customContext = appContext
        val p = ensurePool(appContext)
        val file = java.io.File(appContext.filesDir, "tasbih_custom_sound")
        if (uri == null) {
            if (customId != 0) runCatching { p.unload(customId) }
            customId = 0
            file.delete()
            return
        }
        runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                java.io.FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            if (customId != 0) runCatching { p.unload(customId) }
            customId = p.load(file.absolutePath, 1)
        }
    }

    fun hasCustomSound(context: Context): Boolean =
        java.io.File(context.applicationContext.filesDir, "tasbih_custom_sound").exists()

    /** Mainkan satu klik. [key] adalah kunci template ("kling", "custom", "off", dst). */
    fun play(context: Context, key: String, volume: Float = 0.9f) {
        if (key == "off") return
        val appContext = context.applicationContext
        val p = ensurePool(appContext)
        val sample = if (key == "custom") {
            if (customId == 0 && hasCustomSound(appContext)) {
                setCustomSound(appContext, null)
                val file = java.io.File(appContext.filesDir, "tasbih_custom_sound")
                customId = p.load(file.absolutePath, 1)
            }
            customId
        } else {
            val option = options.firstOrNull { it.key == key } ?: return
            option.res?.let { ids[it] } ?: return
        }
        if (sample == 0 || sample !in loaded) return
        runCatching {
            p.play(sample, volume, volume, 1, 0, 1f)
        }
    }

    fun release() {
        pool?.release()
        pool = null
        ids.clear()
        loaded.clear()
        customId = 0
    }
}
