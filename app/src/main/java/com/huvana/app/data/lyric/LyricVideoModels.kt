package com.huvana.app.data.lyric

import android.content.Context
import android.os.Environment
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Spesifikasi video lirik yang diminta pengguna. */
data class LyricVideoSpec(
    val surah: Int,
    val surahName: String,
    val surahArabic: String,
    val ayahFrom: Int,
    val ayahTo: Int,
    val reciterId: Int,
    val reciterName: String
) {
    val ayahCount: Int get() = (ayahTo - ayahFrom + 1).coerceAtLeast(1)
}

enum class LyricVideoState { QUEUED, PREPARING, RENDERING, DONE, FAILED, CANCELED }

fun LyricVideoState.label(): String = when (this) {
    LyricVideoState.QUEUED -> "Menunggu"
    LyricVideoState.PREPARING -> "Menyiapkan audio"
    LyricVideoState.RENDERING -> "Membuat video"
    LyricVideoState.DONE -> "Selesai"
    LyricVideoState.FAILED -> "Gagal"
    LyricVideoState.CANCELED -> "Dibatalkan"
}

/** Satu entri video lirik di riwayat. */
data class LyricVideoJob(
    val id: String,
    val surah: Int,
    val surahName: String,
    val surahArabic: String,
    val ayahFrom: Int,
    val ayahTo: Int,
    val reciterId: Int,
    val reciterName: String,
    var state: LyricVideoState,
    var progress: Int,
    var stage: String,
    var error: String?,
    var filePath: String?,
    var fileSizeBytes: Long,
    var durationMs: Long,
    val createdAtMs: Long
) {
    fun toSpec() = LyricVideoSpec(
        surah = surah,
        surahName = surahName,
        surahArabic = surahArabic,
        ayahFrom = ayahFrom,
        ayahTo = ayahTo,
        reciterId = reciterId,
        reciterName = reciterName
    )
}

/**
 * Penyimpanan riwayat video lirik berbasis file JSON. Ringan, tanpa
 * dependensi tambahan, dan konsisten dengan gaya penyimpanan Huvana.
 */
object LyricVideoHistory {

    private const val FILE_NAME = "history.json"

    @Volatile
    private var cache: MutableList<LyricVideoJob>? = null

    private fun storeFile(context: Context): File =
        File(context.applicationContext.filesDir, "lyric").apply { mkdirs() }

    private fun store(context: Context): MutableList<LyricVideoJob> {
        cache?.let { return it }
        synchronized(this) {
            cache?.let { return it }
            val file = File(storeFile(context), FILE_NAME)
            val list = mutableListOf<LyricVideoJob>()
            if (file.exists()) {
                runCatching {
                    val root = JSONArray(file.readText())
                    for (i in 0 until root.length()) {
                        val o = root.getJSONObject(i)
                        list += LyricVideoJob(
                            id = o.getString("id"),
                            surah = o.getInt("surah"),
                            surahName = o.optString("surahName"),
                            surahArabic = o.optString("surahArabic"),
                            ayahFrom = o.getInt("ayahFrom"),
                            ayahTo = o.getInt("ayahTo"),
                            reciterId = o.getInt("reciterId"),
                            reciterName = o.optString("reciterName"),
                            state = runCatching {
                                LyricVideoState.valueOf(o.optString("state"))
                            }.getOrDefault(LyricVideoState.FAILED),
                            progress = o.optInt("progress"),
                            stage = o.optString("stage"),
                            error = o.optString("error").takeIf { it.isNotBlank() },
                            filePath = o.optString("filePath").takeIf { it.isNotBlank() },
                            fileSizeBytes = o.optLong("fileSizeBytes"),
                            durationMs = o.optLong("durationMs"),
                            createdAtMs = o.optLong("createdAtMs")
                        )
                    }
                }
            }
            cache = list
            return list
        }
    }

    private fun persist(context: Context) {
        val list = synchronized(this) { cache ?: return }
        val root = JSONArray()
        synchronized(this) {
            list.forEach { job ->
                root.put(
                    JSONObject()
                        .put("id", job.id)
                        .put("surah", job.surah)
                        .put("surahName", job.surahName)
                        .put("surahArabic", job.surahArabic)
                        .put("ayahFrom", job.ayahFrom)
                        .put("ayahTo", job.ayahTo)
                        .put("reciterId", job.reciterId)
                        .put("reciterName", job.reciterName)
                        .put("state", job.state.name)
                        .put("progress", job.progress)
                        .put("stage", job.stage)
                        .put("error", job.error.orEmpty())
                        .put("filePath", job.filePath.orEmpty())
                        .put("fileSizeBytes", job.fileSizeBytes)
                        .put("durationMs", job.durationMs)
                        .put("createdAtMs", job.createdAtMs)
                )
            }
        }
        runCatching {
            val file = File(storeFile(context), FILE_NAME)
            val tmp = File(file.absolutePath + ".tmp")
            tmp.writeText(root.toString(2))
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun add(context: Context, job: LyricVideoJob) {
        synchronized(this) { store(context).add(0, job) }
        persist(context)
    }

    fun update(context: Context, jobId: String, mutate: (LyricVideoJob) -> Unit) {
        synchronized(this) {
            store(context).firstOrNull { it.id == jobId }?.let(mutate)
        }
        persist(context)
    }

    fun remove(context: Context, jobId: String): LyricVideoJob? {
        val removed = synchronized(this) {
            val iterator = store(context).iterator()
            var found: LyricVideoJob? = null
            while (iterator.hasNext()) {
                val job = iterator.next()
                if (job.id == jobId) {
                    found = job
                    iterator.remove()
                    break
                }
            }
            found
        }
        if (removed != null) {
            runCatching { removed.filePath?.let { File(it).delete() } }
            persist(context)
        }
        return removed
    }

    fun all(context: Context): List<LyricVideoJob> =
        synchronized(this) { store(context).toList() }

    fun byId(context: Context, jobId: String): LyricVideoJob? =
        synchronized(this) { store(context).firstOrNull { it.id == jobId } }

    /**
     * Tandai pekerjaan lama yang masih "aktif" (QUEUED/PREPARING/RENDERING)
     * sebagai gagal. Dipakai saat aplikasi dibuka kembali: kalau proses render
     * tiba-tiba mati karena sistem/FC, riwayat tidak boleh tergantung selamanya
     * di status "Menyiapkan".
     */
    fun markAllStaleAsFailed(context: Context, olderThanMs: Long = 30 * 60 * 1000L, reason: String? = null): Int {
        val now = System.currentTimeMillis()
        var changed = 0
        synchronized(this) {
            store(context).forEach { job ->
                if (job.state == LyricVideoState.QUEUED ||
                    job.state == LyricVideoState.PREPARING ||
                    job.state == LyricVideoState.RENDERING
                ) {
                    if (now - job.createdAtMs >= olderThanMs || reason != null) {
                        job.state = LyricVideoState.FAILED
                        job.progress = 0
                        job.stage = "Gagal"
                        job.error = reason ?: "Proses berhenti sebelum selesai. Tekan Coba lagi."
                        changed++
                    }
                }
            }
        }
        if (changed > 0) persist(context)
        return changed
    }
}

/** Direktori keluaran video lirik. */
object LyricVideoDirs {
    const val SHARE_DIR_NAME = "Huvana-Video-Lirik"

    fun outputDir(context: Context): File {
        val external = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
        val dir = File(external ?: File(context.filesDir, "lyric"), SHARE_DIR_NAME)
        dir.mkdirs()
        return dir
    }
}
