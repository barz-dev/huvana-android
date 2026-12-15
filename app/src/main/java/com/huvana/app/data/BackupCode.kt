package com.huvana.app.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Kode backup Huvana: seluruh pengaturan + progres dienkapsulasi menjadi
 * teks pendek yang bisa disalin, dibagikan, atau disimpan sebagai file.
 *
 * Format: `HV1.<base64url(gzip(json))>` lalu dipotong per 8 karakter dengan
 * tanda hubung agar nyaman dibaca dan disalin manual.
 *
 * Isi kode selalu dibaca langsung dari state TERKINI saat tombol buat
 * ditekan (bukan snapshot lama), sehingga progres baca, bookmark, catatan,
 * hafalan, streak, dan semua preferensi yang baru saja berubah ikut semua.
 */
object BackupCode {

    private const val PREFIX = "HV1."
    private const val CHUNK = 8

    /** Bangun kode backup dari state terkini aplikasi. */
    fun buildCode(prefs: AppPreferences): String {
        val json = prefs.exportCompleteBackup()
        return encode(json)
    }

    /** Ubah kode menjadi JSON backup. Melempar IllegalArgumentException bila rusak. */
    fun parseCode(code: String): String {
        val cleaned = code.trim()
            .replace("\n", "")
            .replace("\r", "")
            .replace(" ", "")
            .replace("-", "")
        val body = if (cleaned.startsWith(PREFIX, ignoreCase = true)) cleaned.substring(PREFIX.length) else cleaned
        require(body.isNotBlank()) { "Kode backup kosong" }
        val decoded = try {
            Base64.getUrlDecoder().decode(body)
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Karakter kode tidak dikenal", e)
        }
        val json = try {
            gunzip(decoded)
        } catch (e: Exception) {
            throw IllegalArgumentException("Kode backup tidak dapat dibaca", e)
        }
        require(json.contains("\"app\"") && json.contains("Huvana")) { "Bukan kode backup Huvana" }
        return json
    }

    private fun encode(json: String): String {
        val compressed = gzip(json)
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(compressed)
        val chunks = encoded.chunked(CHUNK)
        return PREFIX + chunks.joinToString("-")
    }

    private fun gzip(text: String): ByteArray {
        val buffer = ByteArrayOutputStream(text.length / 2 + 64)
        GZIPOutputStream(buffer).use { stream -> stream.write(text.toByteArray(Charsets.UTF_8)) }
        return buffer.toByteArray()
    }

    private fun gunzip(data: ByteArray): String =
        GZIPInputStream(ByteArrayInputStream(data)).use { stream -> stream.readBytes().toString(Charsets.UTF_8) }
}
