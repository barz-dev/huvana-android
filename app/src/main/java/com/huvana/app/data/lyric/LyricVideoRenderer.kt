package com.huvana.app.data.lyric

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.huvana.app.R
import com.huvana.app.data.AyahAudio
import com.huvana.app.data.QuranApi
import com.huvana.app.data.QuranRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class LyricVideoRenderException(message: String) : Exception(message)

data class LyricVideoOutcome(
    val durationMs: Long,
    val sizeBytes: Long,
    val fps: Int,
    val bitrate: Int
)

/**
 * Mesin pembuat video lirik murottal (1080x1920, H.264 + AAC).
 *
 * Alur: pastikan audio tiap ayat tersedia -> DEKODE tiap ayat ke PCM 44,1 kHz
 * stereo (durasi timeline dihitung dari jumlah sampel NYATA hasil dekode, bukan
 * metadata MP3 yang sering salah pada berkas VBR — inilah penyebab video/audio
 * "berhenti di tengah" sebelumnya) -> susun timeline -> render tiap frame ->
 * feed encoder video & audio -> MediaMuxer menulis MP4.
 *
 * Watermark wajib: tulisan "Huvana" kecil di sudut kanan atas dan teks
 * "barz-developer" kecil transparan di sudut kiri atas — tidak menutupi lirik.
 *
 * Jaminan anti-terpotong: EOS kedua track WAJIB tercetak ke muxer sebelum
 * render dianggap selesai; kalau tidak, render GAGAL secara terlihat (bukan
 * diam-diam menyimpan MP4 yang pendek).
 */
object LyricVideoRenderer {

    const val WIDTH = 1080
    const val HEIGHT = 1920

    private const val COLOR_BG_TOP = 0xFF0E0C09.toInt()
    private const val COLOR_BG_BOTTOM = 0xFF1A160F.toInt()
    private const val COLOR_AMBER = 0xFFE3A455.toInt()
    private const val COLOR_IVORY = 0xFFF2E9DC.toInt()

    private const val VERSE_GAP_US = 500_000L
    private const val INTRO_US = 2_400_000L
    private const val OUTRO_US = 2_800_000L
    private const val WATERMARK_TEXT = "barz-developer"
    private const val BRAND_TEXT = "Huvana"
    private const val SAMPLE_RATE = 44_100
    private const val CHANNELS = 2

    /** Batas cache PCM di disk (~512 MB ≈ 48 menit audio); di atas itu dekode langsung. */
    private const val PCM_BUDGET_BYTES = 512L * 1024 * 1024

    private class VerseSpan(
        val ayah: Int,
        val arabic: String,
        val translation: String,
        val startUs: Long,
        val audioUs: Long
    ) {
        val endUs: Long get() = startUs + audioUs
    }

    private class VerseArt(
        val ayah: Int,
        val arabic: Bitmap,
        val translation: Bitmap
    )

    suspend fun render(
        context: Context,
        spec: LyricVideoSpec,
        output: File,
        onProgress: (Float, String) -> Unit,
        isCanceled: () -> Boolean
    ): LyricVideoOutcome = withContext(Dispatchers.Default) {
        val appContext = context.applicationContext
        output.parentFile?.mkdirs()

        // 1. Teks ayat (bundel offline).
        val detail = QuranRepository.getSurah(appContext, spec.surah)
        val ayahRange = spec.ayahFrom.coerceAtLeast(1)..spec.ayahTo.coerceAtMost(detail.meta.ayahCount)
        if (ayahRange.isEmpty()) throw LyricVideoRenderException("Rentang ayat tidak valid.")

        // 2. Pastikan audio tiap ayat tersedia.
        onProgress(0.02f, "Mengambil daftar audio…")
        val useLocalOnly = com.huvana.app.data.SurahAudioPlayer.isSurahDownloaded(
            appContext, spec.surah, spec.reciterId, detail.meta.ayahCount
        )
        val remoteUrls = HashMap<Int, String>()
        if (!useLocalOnly) {
            val audioList = try {
                QuranApi.ayahAudioList(spec.reciterId, spec.surah)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Throwable) {
                emptyList<AyahAudio>()
            }
            if (audioList.isEmpty()) {
                throw LyricVideoRenderException(
                    "Daftar audio tidak tersedia. Periksa koneksi internet, atau unduh audio surah ini di menu Audio Offline."
                )
            }
            audioList.forEach { remoteUrls[it.ayahNumber] = it.url }
        }

        val audioDir = File(appContext.filesDir, "lyric/audio/${spec.reciterId}_${spec.surah}").apply { mkdirs() }
        val files = ArrayList<File>(ayahRange.count())
        ayahRange.forEachIndexed { index, ayah ->
            ensureNotCanceled(isCanceled)
            val local = File(audioDir, "${spec.surah}_${ayah}.mp3")
            if (!(local.exists() && local.length() > 1024L)) {
                val url = remoteUrls[ayah]
                    ?: throw LyricVideoRenderException("Audio ayat $ayah tidak tersedia.")
                onProgress(0.03f + 0.25f * index / ayahRange.count(), "Mengunduh audio ayat $ayah…")
                downloadToFile(url, local)
            }
            files += local
        }

        // 3. DEKODE tiap ayat ke PCM (44,1 kHz stereo) dan susun timeline dari
        //    durasi NYATA hasil dekode. Metadata MP3 (MediaMetadataRetriever)
        //    sering melaporkan durasi yang salah pada berkas VBR sehingga slot
        //    ayat lebih pendek dari bacaan sungguhan — bacaan terpotong di
        //    tengah kata dan video "berhenti di tengah". Dekode nyata meniadakan
        //    masalah ini.
        onProgress(0.30f, "Menganalisis audio…")
        val pcmRoot = File(appContext.filesDir, "lyric/pcm")
        runCatching { pcmRoot.deleteRecursively() } // bersihkan cache render lama.
        val pcmDir = File(pcmRoot, "${spec.reciterId}_${spec.surah}_${System.currentTimeMillis()}")
        val spans = ArrayList<VerseSpan>(files.size)
        val sources = ArrayList<PcmSource>(files.size)
        var cachedBytes = 0L
        var cursorUs = INTRO_US // adegan pembuka sebelum ayat pertama.
        try {
            pcmDir.mkdirs()
            files.forEachIndexed { index, file ->
                ensureNotCanceled(isCanceled)
                val ayah = ayahRange.first + index
                val ayahData = detail.ayahs.getOrNull(ayah - 1)
                onProgress(
                    0.30f + 0.10f * index / files.size,
                    "Menganalisis audio ayat $ayah…"
                )
                val decoded = decodeToPcm(
                    source = file,
                    target = File(pcmDir, "ayat_$ayah.pcm"),
                    budgetBytes = PCM_BUDGET_BYTES - cachedBytes
                )
                val metadataUs = measureDurationUs(file)
                val audioUs = if (decoded.frames > 0) {
                    decoded.frames * 1_000_000L / SAMPLE_RATE
                } else {
                    metadataUs // dekoder gagal: jatuh ke metadata + keheningan slot.
                }
                if (decoded.cached) cachedBytes += decoded.frames * 2 * CHANNELS
                sources += PcmSource(
                    pcmFile = if (decoded.cached) decoded.target else null,
                    sourceFile = file,
                    frames = decoded.frames,
                    audioUs = audioUs
                )
                spans += VerseSpan(
                    ayah = ayah,
                    arabic = ayahData?.arabic.orEmpty(),
                    translation = ayahData?.translation.orEmpty(),
                    startUs = cursorUs,
                    audioUs = audioUs
                )
                cursorUs += audioUs + VERSE_GAP_US
            }
            if (spans.isEmpty()) throw LyricVideoRenderException("Tidak ada ayat untuk diproses.")
            val totalUs = spans.last().endUs + OUTRO_US
            val totalSeconds = totalUs / 1_000_000.0

            // 4. Parameter keluaran adaptif.
            val fps = when {
                totalSeconds <= 90 -> 30
                totalSeconds <= 600 -> 24
                totalSeconds <= 1_800 -> 15
                else -> 10
            }
            val bitrate = when {
                totalSeconds <= 60 -> 12_000_000
                totalSeconds <= 300 -> 8_000_000
                totalSeconds <= 900 -> 6_000_000
                else -> 3_500_000
            }

            // 5. Encode.
            onProgress(0.42f, "Menyiapkan encoder…")
            encode(
                context = appContext,
                spec = spec,
                spans = spans,
                sources = sources,
                output = output,
                fps = fps,
                bitrate = bitrate,
                totalUs = totalUs,
                onProgress = onProgress,
                isCanceled = isCanceled
            )
            LyricVideoOutcome(
                durationMs = totalUs / 1_000,
                sizeBytes = output.length(),
                fps = fps,
                bitrate = bitrate
            )
        } finally {
            // Cache PCM tidak lagi dibutuhkan setelah render (sukses/gagal).
            runCatching { pcmDir.deleteRecursively() }
        }
    }

    private fun ensureNotCanceled(isCanceled: () -> Boolean) {
        if (isCanceled()) throw kotlinx.coroutines.CancellationException("Video dibatalkan")
    }

    private fun downloadToFile(url: String, target: File) {
        val part = File(target.absolutePath + ".part")
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Huvana/4.0 (Android)")
        }
        try {
            if (connection.responseCode !in 200..299) {
                throw LyricVideoRenderException("Unduhan audio gagal (kode ${connection.responseCode}).")
            }
            connection.inputStream.use { input ->
                FileOutputStream(part).use { out -> input.copyTo(out, 64 * 1024) }
            }
            if (part.length() < 1024L) throw LyricVideoRenderException("File audio ayat kosong/rusak.")
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
        } catch (e: LyricVideoRenderException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            throw LyricVideoRenderException("Unduhan audio gagal: ${e.message ?: "kesalahan jaringan"}")
        } finally {
            connection.disconnect()
            runCatching { if (part.exists() && !target.exists()) part.delete() }
        }
    }

    private fun measureDurationUs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            if (ms <= 0L) 4_000_000L else ms * 1000L
        } catch (_: Throwable) {
            4_000_000L
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Sumber audio satu ayat untuk pemberi pakan encoder. */
    private class PcmSource(
        /** Berkas PCM cache (44,1 kHz stereo, 16-bit); null = dekode langsung saat render. */
        val pcmFile: File?,
        val sourceFile: File,
        /** Jumlah frame PCM nyata hasil dekode (per kanal). */
        val frames: Long,
        /** Durasi slot ayat (dari frame nyata, atau metadata bila dekode gagal). */
        val audioUs: Long
    )

    private class PcmDecodeResult(
        val target: File,
        val frames: Long,
        /** true bila PCM tertulis di disk (budget cukup); false = hanya hitung frame. */
        val cached: Boolean
    )

    /**
     * Dekode audio ayat ke PCM 44,1 kHz stereo 16-bit.
     *
     * Jumlah frame hasil dekode inilah sumber kebenaran durasi ayat — bukan
     * metadata. Ketika budget disk tersisa cukup, PCM ditulis ke [target] agar
     * fase render cukup membaca berkas (tanpa dekoder, tanpa risiko macet).
     * Ketika budget habis, PCM dibuang tetapi frame tetap dihitung.
     */
    private fun decodeToPcm(source: File, target: File, budgetBytes: Long): PcmDecodeResult {
        val cache = budgetBytes > 4L * 1024 * 1024
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        var output: FileOutputStream? = null
        var normalizer: PcmNormalizer? = null
        var frames = 0L
        var wroteBytes = 0L
        try {
            extractor.setDataSource(source.absolutePath)
            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                    trackIndex = i
                    trackFormat = f
                    break
                }
            }
            val format = trackFormat
            if (trackIndex < 0 || format == null) {
                return PcmDecodeResult(target, 0L, false)
            }
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/mpeg"
            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()
            decoder = codec
            normalizer = PcmNormalizer(
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            )
            if (cache) output = FileOutputStream(target)

            val info = MediaCodec.BufferInfo()
            var eos = false
            var idleCycles = 0
            while (!eos) {
                // Isi input dari extractor.
                var fed = false
                val inputIndex = codec.dequeueInputBuffer(0)
                if (inputIndex >= 0) {
                    val inputBuffer = codec.getInputBuffer(inputIndex)!!
                    val sampleSize = extractor.readSampleData(inputBuffer, 0)
                    if (sampleSize < 0) {
                        codec.queueInputBuffer(
                            inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                        )
                    } else {
                        codec.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                    fed = true
                    idleCycles = 0
                }
                // Tuang output PCM.
                while (true) {
                    val outputIndex = codec.dequeueOutputBuffer(info, 10_000)
                    when {
                        outputIndex >= 0 -> {
                            idleCycles = 0
                            var chunk: ByteArray? = null
                            if (info.size > 0) {
                                val buffer = codec.getOutputBuffer(outputIndex)
                                if (buffer != null) {
                                    val data = ByteArray(info.size)
                                    buffer.position(info.offset)
                                    buffer.get(data)
                                    chunk = data
                                }
                            }
                            codec.releaseOutputBuffer(outputIndex, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                                eos = true
                            }
                            if (chunk != null) {
                                val pcm = normalizer!!.normalize(chunk)
                                if (pcm.isNotEmpty()) {
                                    frames += pcm.size / (2 * CHANNELS)
                                    if (output != null) {
                                        output.write(pcm)
                                        wroteBytes += pcm.size
                                        // Budget habis di tengah jalan: buang cache
                                        // parsial, lanjut hitung frame saja.
                                        if (wroteBytes > budgetBytes) {
                                            runCatching { output.close() }
                                            output = null
                                            runCatching { target.delete() }
                                        }
                                    }
                                }
                            }
                        }
                        outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val nf = codec.outputFormat
                            normalizer = PcmNormalizer(
                                nf.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                                nf.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            )
                        }
                        else -> break // TRY_AGAIN — kembali mengisi input.
                    }
                }
                if (!fed && !eos) {
                    if (++idleCycles > 5_000) break // penjaga anti-macet.
                }
            }
            val tail = normalizer?.flush() ?: ByteArray(0)
            if (tail.isNotEmpty()) {
                frames += tail.size / (2 * CHANNELS)
                output?.write(tail)
            }
            if (frames <= 0L) return PcmDecodeResult(target, 0L, false)
            val cached = output != null
            if (!cached) runCatching { target.delete() }
            return PcmDecodeResult(target, frames, cached)
        } catch (_: Throwable) {
            return PcmDecodeResult(target, 0L, false)
        } finally {
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { extractor.release() }
            runCatching { output?.close() }
            // Dekode gagal/kosong: jangan tinggalkan berkas parsial.
            if (frames <= 0L) runCatching { target.delete() }
        }
    }

    // ---------------------------------------------------------------------
    // Encoding
    // ---------------------------------------------------------------------

    private fun encode(
        context: Context,
        spec: LyricVideoSpec,
        spans: List<VerseSpan>,
        sources: List<PcmSource>,
        output: File,
        fps: Int,
        bitrate: Int,
        totalUs: Long,
        onProgress: (Float, String) -> Unit,
        isCanceled: () -> Boolean
    ) {
        val videoFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, WIDTH, HEIGHT).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 3)
            // Catatan: tanpa KEY_COLOR_FORMAT. Dengan input Surface, warna ditangani
            // sistem otomatis (jalur paling andal di semua perangkat).
        }
        val codecName = MediaCodecList(MediaCodecList.REGULAR_CODECS).findEncoderForFormat(videoFormat)
        val videoEncoder = try {
            if (codecName != null) MediaCodec.createByCodecName(codecName)
            else MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        } catch (_: Exception) {
            throw LyricVideoRenderException("Encoder video tidak tersedia di perangkat ini.")
        }
        val audioEncoder = try {
            MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        } catch (_: Exception) {
            runCatching { videoEncoder.release() }
            throw LyricVideoRenderException("Encoder audio tidak tersedia di perangkat ini.")
        }

        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var videoTrack = -1
        var audioTrack = -1
        var bitmap: Bitmap? = null
        var frameDrawer: FrameDrawer? = null
        var audioFeeder: AudioFeeder? = null
        var glCanvas: GlFrameCanvas? = null
        var inputSurface: Surface? = null
        val info = MediaCodec.BufferInfo()
        var completedClean = false

        try {
            // Jalur input Surface (standar industri untuk MediaCodec encoder):
            // setiap frame digambar via OpenGL ke surface encoder sehingga isi dan
            // warna frame selalu tepat. Jalur lama (buffer byte + konversi YUV)
            // mengirim frame tanpa data (size 0) di sebagian perangkat sehingga
            // video jadi tampil hitam padahal audio normal.
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            audioFeeder = AudioFeeder(sources, spans, totalUs).also { it.start(audioEncoder) }
            val audioOutputFormat = audioFeeder.awaitFormatChanged()

            bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            frameDrawer = FrameDrawer(context, spec, spans, totalUs)
            glCanvas = GlFrameCanvas(inputSurface!!)

            val frameDurationUs = 1_000_000L / fps
            val frameCount = max(2L, totalUs / frameDurationUs)
            val leadUs = 2_500_000L

            // Frame pertama digambar lebih dulu: encoder baru melaporkan format
            // output final setelah menerima input pertama — tanpa ini ada risiko
            // kebuntuan menunggu format yang tidak pernah datang.
            frameDrawer!!.draw(0L, bitmap!!, canvasOf(bitmap!!))
            glCanvas!!.drawFrame(bitmap!!, 0L)

            var videoOutputFormat: MediaFormat? = null
            var waitCycles = 0
            while (videoOutputFormat == null) {
                val index = videoEncoder.dequeueOutputBuffer(info, 10_000)
                when {
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> videoOutputFormat = videoEncoder.outputFormat
                    index >= 0 -> videoEncoder.releaseOutputBuffer(index, false)
                    else -> if (++waitCycles > 300) {
                        throw LyricVideoRenderException("Encoder video tidak merespons.")
                    }
                }
            }

            muxer = MediaMuxer(output.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            videoTrack = muxer.addTrack(videoOutputFormat)
            audioTrack = muxer.addTrack(audioOutputFormat)
            muxer.start()
            muxerStarted = true
            audioFeeder.attachMuxer(muxer, audioTrack)

            var frameIndex = 1L
            while (frameIndex < frameCount) {
                ensureNotCanceled(isCanceled)
                val tUs = frameIndex * frameDurationUs

                // Suara: jaga ±2,5 detik di depan video agar muxer tidak menumpuk.
                audioFeeder.step(tUs + leadUs)

                frameDrawer!!.draw(tUs, bitmap!!, canvasOf(bitmap!!))
                glCanvas!!.drawFrame(bitmap!!, tUs)
                drainEncoder(videoEncoder, muxer, videoTrack, info, expectEos = false)
                audioFeeder.drain(muxer, audioTrack, info)

                if (frameIndex % 8 == 0L) {
                    val fraction = 0.44f + 0.52f * (frameIndex.toFloat() / frameCount)
                    val remaining = (frameCount - frameIndex) * frameDurationUs
                    onProgress(fraction.coerceAtMost(0.96f), "Membuat video… ${formatClock(remaining)} tersisa")
                }
                frameIndex++
            }

            // ---------------- PENUTUP WAJIB EOS ----------------
            // Video/audio hanya dianggap selesai bila EOS KEDUA track benar-benar
            // tercetak ke muxer. Jika encoder menolak menyelesaikan aliran, lempar
            // gagal secara terlihat — JANGAN diam-diam menyimpan MP4 yang pendek
            // (inilah penyebab "video berhenti di tengah" sebelumnya).
            onProgress(0.97f, "Menyelesaikan video…")
            val audioEos = audioFeeder.finishAndDrain(muxer, audioTrack, info)
            if (!audioEos) {
                throw LyricVideoRenderException("Aliran audio tidak selesai di-encode (EOS tidak tercetak).")
            }
            videoEncoder.signalEndOfInputStream()
            val videoEos = drainUntilEos(videoEncoder, muxer, videoTrack, info, budgetMs = 20_000L)
            if (!videoEos) {
                throw LyricVideoRenderException("Aliran video tidak selesai di-encode (EOS tidak tercetak).")
            }
            completedClean = true
        } finally {
            runCatching { glCanvas?.release() }
            runCatching { audioFeeder?.release() }
            runCatching { videoEncoder.stop(); videoEncoder.release() }
            runCatching { audioEncoder.stop(); audioEncoder.release() }
            runCatching { inputSurface?.release() }
            if (muxerStarted) {
                if (completedClean) {
                    // muxer.stop() menulis moov atom; kalau ini gagal, MP4 tidak
                    // layak diputar — laporkan sebagai gagal, bukan "selesai".
                    try {
                        muxer?.stop()
                    } catch (e: Throwable) {
                        throw LyricVideoRenderException(
                            "Gagal menutup berkas video: ${e.message ?: e.javaClass.simpleName}"
                        )
                    }
                }
            }
            runCatching { muxer?.release() }
        }
    }

    private fun canvasOf(bitmap: Bitmap): Canvas = Canvas(bitmap)

    /** @return true bila aliran video sudah selesai (EOS tercetak ke muxer). */
    private fun drainEncoder(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        track: Int,
        info: MediaCodec.BufferInfo,
        expectEos: Boolean
    ): Boolean {
        while (true) {
            val index = encoder.dequeueOutputBuffer(info, if (expectEos) 10_000 else 0)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> return false
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                index >= 0 -> {
                    if (info.size > 0 && track >= 0) {
                        val buffer = encoder.getOutputBuffer(index)
                        if (buffer != null) muxer.writeSampleData(track, buffer, info)
                    }
                    encoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
                else -> return false
            }
        }
    }

    /**
     * Tuang sisa output encoder video sampai EOS terlihat, dengan anggaran waktu
     * longgar (bukan hitungan percobaan yang mudah habis di perangkat lambat).
     */
    private fun drainUntilEos(
        encoder: MediaCodec,
        muxer: MediaMuxer,
        track: Int,
        info: MediaCodec.BufferInfo,
        budgetMs: Long
    ): Boolean {
        val deadline = System.nanoTime() + budgetMs * 1_000_000L
        while (System.nanoTime() < deadline) {
            val index = encoder.dequeueOutputBuffer(info, 10_000)
            when {
                index == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                index >= 0 -> {
                    if (info.size > 0 && track >= 0) {
                        val buffer = encoder.getOutputBuffer(index)
                        if (buffer != null) muxer.writeSampleData(track, buffer, info)
                    }
                    encoder.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
                }
                else -> return false
            }
        }
        return false
    }

    // ---------------------------------------------------------------------
    // Kanva OpenGL untuk input Surface encoder
    // ---------------------------------------------------------------------

    /**
     * Menyalurkan frame ARGB dari bitmap ke input Surface encoder lewat OpenGL
     * ES 2. Ini jalur paling andal di seluruh perangkat: warna ditangani GPU,
     * tidak ada konversi YUV manual di CPU — penyebab video lirik tampil hitam
     * di sebagian perangkat sebelumnya.
     */
    private class GlFrameCanvas(surface: Surface) {
        private val eglDisplay: EGLDisplay
        private val eglContext: EGLContext
        private val eglSurface: EGLSurface
        private val program: Int
        private val textureId: Int
        private val positionHandle: Int
        private val texCoordHandle: Int
        private val positionBuffer: java.nio.FloatBuffer
        private val texCoordBuffer: java.nio.FloatBuffer

        init {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            check(eglDisplay != EGL14.EGL_NO_DISPLAY) { "EGL tidak tersedia di perangkat ini." }
            val version = IntArray(2)
            check(EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) { "EGL gagal diinisialisasi." }
            val attribList = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            check(
                EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, configs.size, numConfigs, 0) &&
                    numConfigs[0] > 0 && configs[0] != null
            ) { "Tidak ada konfigurasi EGL yang cocok untuk encoder." }
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            check(eglContext != EGL14.EGL_NO_CONTEXT) { "Konteks EGL gagal dibuat." }
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(eglSurface != EGL14.EGL_NO_SURFACE) { "Permukaan EGL untuk encoder gagal dibuat." }
            check(EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) { "EGL gagal aktif." }

            program = buildProgram()
            positionHandle = GLES20.glGetAttribLocation(program, "aPosition")
            texCoordHandle = GLES20.glGetAttribLocation(program, "aTexCoord")
            val samplerHandle = GLES20.glGetUniformLocation(program, "uTexture")

            val textures = IntArray(1)
            GLES20.glGenTextures(1, textures, 0)
            textureId = textures[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)

            GLES20.glUseProgram(program)
            GLES20.glUniform1i(samplerHandle, 0)
            GLES20.glViewport(0, 0, WIDTH, HEIGHT)

            // Quad layar penuh. Koordinat tekstur dibalik vertikal karena asal
            // OpenGL ada di kiri bawah, sedangkan baris pertama bitmap = atas video.
            positionBuffer = floatBufferOf(
                -1f, -1f,
                 1f, -1f,
                -1f,  1f,
                 1f,  1f
            )
            texCoordBuffer = floatBufferOf(
                0f, 1f,
                1f, 1f,
                0f, 0f,
                1f, 0f
            )
        }

        /** Unggah bitmap jadi tekstur lalu tampilkan ke encoder dengan stempel waktu. */
        fun drawFrame(bitmap: Bitmap, tUs: Long) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            GLES20.glUseProgram(program)
            GLES20.glVertexAttribPointer(positionHandle, 2, GLES20.GL_FLOAT, false, 0, positionBuffer)
            GLES20.glEnableVertexAttribArray(positionHandle)
            GLES20.glVertexAttribPointer(texCoordHandle, 2, GLES20.GL_FLOAT, false, 0, texCoordBuffer)
            GLES20.glEnableVertexAttribArray(texCoordHandle)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            // Stempel waktu frame = pts video — kunci sinkronisasi dengan audio.
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, tUs)
            EGL14.eglSwapBuffers(eglDisplay, eglSurface)
        }

        fun release() {
            runCatching {
                GLES20.glDeleteProgram(program)
                GLES20.glDeleteTextures(1, intArrayOf(textureId), 0)
            }
            runCatching {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            }
            runCatching { EGL14.eglDestroySurface(eglDisplay, eglSurface) }
            runCatching { EGL14.eglDestroyContext(eglDisplay, eglContext) }
        }

        private fun buildProgram(): Int {
            val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
            val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
            val program = GLES20.glCreateProgram()
            GLES20.glAttachShader(program, vertexShader)
            GLES20.glAttachShader(program, fragmentShader)
            GLES20.glLinkProgram(program)
            val status = IntArray(1)
            GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(program)
                GLES20.glDeleteProgram(program)
                throw LyricVideoRenderException("Program OpenGL gagal: $log")
            }
            return program
        }

        private fun compileShader(type: Int, source: String): Int {
            val shader = GLES20.glCreateShader(type)
            GLES20.glShaderSource(shader, source)
            GLES20.glCompileShader(shader)
            val status = IntArray(1)
            GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, status, 0)
            if (status[0] == 0) {
                val log = GLES20.glGetShaderInfoLog(shader)
                GLES20.glDeleteShader(shader)
                throw LyricVideoRenderException("Shader OpenGL gagal: $log")
            }
            return shader
        }

        private fun floatBufferOf(vararg values: Float): java.nio.FloatBuffer =
            java.nio.ByteBuffer.allocateDirect(values.size * 4)
                .order(java.nio.ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(values)
                .apply { position(0) }

        companion object {
            private const val EGL_RECORDABLE_ANDROID = 0x3142
            private const val VERTEX_SHADER = """
                attribute vec2 aPosition;
                attribute vec2 aTexCoord;
                varying vec2 vTexCoord;
                void main() {
                    gl_Position = vec4(aPosition, 0.0, 1.0);
                    vTexCoord = aTexCoord;
                }
            """
            private const val FRAGMENT_SHADER = """
                precision mediump float;
                varying vec2 vTexCoord;
                uniform sampler2D uTexture;
                void main() {
                    gl_FragColor = texture2D(uTexture, vTexCoord);
                }
            """
        }
    }

    private fun formatClock(ms: Long): String {
        val totalSeconds = ms / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        val hours = minutes / 60
        return if (hours > 0) "%d:%02d:%02d".format(Locale.US, hours, minutes % 60, seconds)
        else "%d:%02d".format(Locale.US, minutes, seconds)
    }
    // ---------------------------------------------------------------------
    // Audio: pemberi pakan PCM ke AAC encoder.
    //
    // Sumber kebenaran: PCM 44,1 kHz stereo yang SUDAH didekode di fase
    // ukur (decodeToPcm). Slot tiap ayat = jumlah frame nyata, sehingga
    // bacaan TIDAK PERNAH terpotong di tengah kata (penyebab "berhenti di
    // tengah" sebelumnya: slot dipatok metadata MP3 yang salah). Ayat yang
    // tidak masuk cache disk didekode langsung saat render; ayat yang
    // dekodenya gagal diisi keheningan agar video tetap selesai utuh.
    // ---------------------------------------------------------------------

    private class AudioFeeder(
        private val sources: List<PcmSource>,
        private val spans: List<VerseSpan>,
        private val totalUs: Long
    ) {
        private var encoder: MediaCodec? = null
        private var muxer: MediaMuxer? = null
        private var audioTrack: Int = -1
        private val writeInfo = MediaCodec.BufferInfo()

        private var formatChanged: MediaFormat? = null
        private var started = false
        private var finished = false
        private var eosQueued = false
        private var eosSeen = false
        private var samplesFed = 0L
        private var tailSilenceFed = 0L

        private var verseIndex = 0
        private var verseSamplesFed = 0L
        private var pendingPcm: ByteArray = ByteArray(0)
        private var pendingOffset = 0

        // Jalur baca berkas PCM cache.
        private var pcmStream: java.io.FileInputStream? = null
        private var pcmVerse = -1

        // Jalur dekode langsung (ayat di luar cache disk).
        private var decoder: MediaCodec? = null
        private var extractor: MediaExtractor? = null
        private var decoderEosSeen = false
        private var normalizer: PcmNormalizer? = null
        private var nullCycles = 0

        fun start(audioEncoder: MediaCodec) {
            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNELS).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65_536)
            }
            audioEncoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            audioEncoder.start()
            encoder = audioEncoder
            started = true
        }

        fun attachMuxer(muxer: MediaMuxer, track: Int) {
            this.muxer = muxer
            this.audioTrack = track
        }

        /** Menunggu format output AAC final; gagal berbatas waktu (bukan loop abadi). */
        fun awaitFormatChanged(): MediaFormat {
            formatChanged?.let { return it }
            val encoder = encoder ?: error("Encoder audio belum siap")
            val deadline = System.nanoTime() + 30_000_000_000L
            while (System.nanoTime() < deadline) {
                val index = encoder.dequeueOutputBuffer(writeInfo, 10_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    formatChanged = encoder.outputFormat
                    return formatChanged!!
                } else if (index >= 0) {
                    encoder.releaseOutputBuffer(index, false)
                }
            }
            throw LyricVideoRenderException("Encoder audio tidak merespons.")
        }

        private fun currentPtsUs(): Long = samplesFed * 1_000_000L / SAMPLE_RATE

        /** Encode audio hingga mencapai pts target. */
        fun step(targetPtsUs: Long) {
            if (!started || finished) return
            while (!finished && currentPtsUs() < targetPtsUs) {
                if (!feedNextChunk()) {
                    // Antrean input penuh: tuang dulu outputnya agar input bebas,
                    // lalu lanjutkan di siklus frame berikutnya.
                    drain()
                    return
                }
                drain()
            }
        }

        /** @return true bila satu buffer berhasil dimasukkan ke encoder. */
        private fun feedNextChunk(): Boolean {
            if (pendingOffset >= pendingPcm.size) {
                if (!fillNextPcm()) {
                    finished = true
                    return false
                }
            }
            val encoder = encoder ?: return false
            val inputIndex = encoder.dequeueInputBuffer(0)
            if (inputIndex < 0) return false // antrean penuh; coba lagi nanti.
            val inputBuffer = encoder.getInputBuffer(inputIndex) ?: return false
            val capacity = inputBuffer.capacity()
            val available = pendingPcm.size - pendingOffset
            val size = min(available, capacity)
            inputBuffer.clear()
            inputBuffer.put(pendingPcm, pendingOffset, size)
            pendingOffset += size
            val ptsUs = samplesFed * 1_000_000L / SAMPLE_RATE
            samplesFed += size / (2 * CHANNELS)
            encoder.queueInputBuffer(inputIndex, 0, size, ptsUs, 0)
            return true
        }

        private fun advanceVerse() {
            closePcm()
            closeDecoder()
            decoderEosSeen = false
            nullCycles = 0
            verseIndex++
            verseSamplesFed = 0L
        }

        /** Siapkan potongan PCM berikutnya; false bila seluruh audio habis. */
        private fun fillNextPcm(): Boolean {
            while (true) {
                // Ekor video: keheningan hingga totalUs agar durasi audio pas.
                if (verseIndex >= sources.size) {
                    val totalSamples = totalUs * SAMPLE_RATE / 1_000_000L
                    val remaining = totalSamples - samplesFed - tailSilenceFed
                    if (remaining <= 0) return false
                    val fill = min(remaining, 4_400L)
                    tailSilenceFed += fill
                    pendingPcm = ByteArray((fill * 2 * CHANNELS).toInt())
                    pendingOffset = 0
                    return true
                }

                // Pembuka & jeda antar ayat: keheningan hingga awal slot ayat
                // berikutnya, sehingga audio selalu sejajar dengan visual.
                val startSamples = spans[verseIndex].startUs * SAMPLE_RATE / 1_000_000L
                if (samplesFed < startSamples) {
                    val fill = min(startSamples - samplesFed, 4_400L)
                    pendingPcm = ByteArray((fill * 2 * CHANNELS).toInt())
                    pendingOffset = 0
                    return true
                }

                val src = sources[verseIndex]
                val target = src.audioUs * SAMPLE_RATE / 1_000_000L
                val slotRemaining = target - verseSamplesFed
                if (slotRemaining <= 0) {
                    advanceVerse()
                    continue
                }

                // 1) Jalur tercepat & paling andal: baca PCM cache dari disk.
                if (src.pcmFile != null) {
                    if (pcmVerse != verseIndex || pcmStream == null) {
                        closePcm()
                        pcmStream = java.io.FileInputStream(src.pcmFile)
                        pcmVerse = verseIndex
                    }
                    val want = min(slotRemaining, 4_400L).toInt() * 2 * CHANNELS
                    val buf = ByteArray(want)
                    var read = 0
                    val stream = pcmStream!!
                    while (read < want) {
                        val r = stream.read(buf, read, want - read)
                        if (r < 0) break
                        read += r
                    }
                    if (read > 0) {
                        verseSamplesFed += read / (2 * CHANNELS)
                        pendingPcm = if (read == want) buf else buf.copyOf(read)
                        pendingOffset = 0
                        return true
                    }
                    // Berkas lebih pendek dari catatan frame (harusnya tidak terjadi):
                    // tutup slot, lanjut ayat berikutnya.
                    closePcm()
                    verseSamplesFed = target
                    advanceVerse()
                    continue
                }

                // 2) Ayat di luar cache disk: dekode langsung dari MP3.
                if (src.frames > 0) {
                    if (decoder == null && !decoderEosSeen) openVerse(verseIndex)
                    if (decoder == null && decoderEosSeen) {
                        advanceVerse()
                        continue
                    }
                    val chunk = decodeChunk()
                    if (chunk == null) {
                        // Penjaga anti-macet: bila decoder tidak menghasilkan apa pun
                        // setelah banyak siklus, lewati ayat ini dan isi keheningan.
                        nullCycles++
                        if (nullCycles > 2_000) {
                            closeDecoder()
                            decoderEosSeen = true
                            nullCycles = 0
                        }
                        continue
                    }
                    nullCycles = 0
                    if (chunk.isEmpty()) continue
                    val samples = chunk.size / (2 * CHANNELS)
                    val remaining = target - verseSamplesFed
                    if (remaining <= 0) {
                        advanceVerse()
                        continue
                    }
                    val clamped = if (samples > remaining) {
                        chunk.copyOf((remaining * 2 * CHANNELS).toInt())
                    } else chunk
                    verseSamplesFed += clamped.size / (2 * CHANNELS)
                    pendingPcm = clamped
                    pendingOffset = 0
                    return true
                }

                // 3) Dekode gagal sejak fase ukur: isi slot dengan keheningan.
                val fill = min(slotRemaining, 4_400L)
                verseSamplesFed += fill
                pendingPcm = ByteArray((fill * 2 * CHANNELS).toInt())
                pendingOffset = 0
                return true
            }
        }

        private fun openVerse(index: Int) {
            verseSamplesFed = 0L
            try {
                val ex = MediaExtractor()
                ex.setDataSource(sources[index].sourceFile.absolutePath)
                var trackIndex = -1
                for (i in 0 until ex.trackCount) {
                    val format = ex.getTrackFormat(i)
                    if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        trackIndex = i
                        break
                    }
                }
                if (trackIndex < 0) {
                    ex.release()
                    decoderEosSeen = true
                    return
                }
                ex.selectTrack(trackIndex)
                val format = ex.getTrackFormat(trackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/mpeg"
                val dec = MediaCodec.createDecoderByType(mime)
                dec.configure(format, null, null, 0)
                dec.start()
                extractor = ex
                decoder = dec
                normalizer = PcmNormalizer(
                    format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                    format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                )
            } catch (_: Throwable) {
                closeDecoder()
                decoderEosSeen = true
            }
        }

        /** @return potongan PCM ternormalisasi (44,1 kHz stereo) atau null bila belum ada. */
        private fun decodeChunk(): ByteArray? {
            val decoder = decoder ?: return null
            val extractor = extractor ?: return null
            val normalizer = normalizer ?: return null
            var feedAttempts = 0
            while (true) {
                if (feedAttempts < 4) {
                    val inputIndex = decoder.dequeueInputBuffer(0)
                    if (inputIndex >= 0) {
                        val inputBuffer = decoder.getInputBuffer(inputIndex)!!
                        val sampleSize = extractor.readSampleData(inputBuffer, 0)
                        if (sampleSize < 0) {
                            decoder.queueInputBuffer(
                                inputIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        } else {
                            decoder.queueInputBuffer(inputIndex, 0, sampleSize, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                    feedAttempts++
                }
                val outputIndex = decoder.dequeueOutputBuffer(writeInfo, 0)
                if (outputIndex >= 0) {
                    val buffer = decoder.getOutputBuffer(outputIndex)
                    var data: ByteArray? = null
                    if (buffer != null && writeInfo.size > 0) {
                        data = ByteArray(writeInfo.size)
                        buffer.position(writeInfo.offset)
                        buffer.get(data)
                    }
                    decoder.releaseOutputBuffer(outputIndex, false)
                    if (writeInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        val tail = normalizer.flush()
                        closeDecoder()
                        decoderEosSeen = true
                        return data ?: tail
                    }
                    if (data != null && data.isNotEmpty()) return data
                } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val newFormat = decoder.outputFormat
                    normalizer.reconfigure(
                        newFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                        newFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    )
                } else if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    return null
                }
            }
        }

        private fun closePcm() {
            runCatching { pcmStream?.close() }
            pcmStream = null
            pcmVerse = -1
        }

        private fun closeDecoder() {
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { extractor?.release() }
            decoder = null
            extractor = null
        }

        /** Tuang output audio dan tulis sampelnya ke muxer. */
        fun drain(muxer: MediaMuxer? = this.muxer, track: Int = audioTrack, info: MediaCodec.BufferInfo = writeInfo) {
            val encoder = encoder ?: return
            while (true) {
                val index = encoder.dequeueOutputBuffer(info, 0)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> return
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    index >= 0 -> {
                        if (info.size > 0 && track >= 0 && muxer != null) {
                            val buffer = encoder.getOutputBuffer(index)
                            if (buffer != null) muxer.writeSampleData(track, buffer, info)
                        }
                        encoder.releaseOutputBuffer(index, false)
                    }
                    else -> return
                }
            }
        }

        /**
         * Penutup jalur audio: habiskan sisa pakan, antrekan EOS sampai benar-benar
         * masuk, lalu tuang output sampai EOS tercetak ke muxer.
         *
         * @return true bila EOS audio tercetak ke muxer (syarat video dianggap utuh).
         */
        fun finishAndDrain(muxer: MediaMuxer, track: Int, info: MediaCodec.BufferInfo): Boolean {
            val deadline = System.nanoTime() + 40_000_000_000L

            // 1) Masukkan sisa seluruh audio ke encoder (drain menopang antrean).
            while (!finished && System.nanoTime() < deadline) {
                feedNextChunk()
                drain(muxer, track, info)
            }

            // 2) Antrekan EOS input — ulang dengan drain di antaranya sampai masuk.
            while (!eosQueued && System.nanoTime() < deadline) {
                val encoder = encoder ?: break
                val inputIndex = encoder.dequeueInputBuffer(25_000)
                if (inputIndex >= 0) {
                    encoder.queueInputBuffer(
                        inputIndex, 0, 0, samplesFed * 1_000_000L / SAMPLE_RATE,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                    )
                    eosQueued = true
                } else {
                    drain(muxer, track, info)
                }
            }
            if (!eosQueued) return eosSeen

            // 3) Tuang semua sisa output sampai flag EOS muncul.
            while (System.nanoTime() < deadline) {
                val encoder = encoder ?: return eosSeen
                val index = encoder.dequeueOutputBuffer(info, 10_000)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    index >= 0 -> {
                        if (info.size > 0 && track >= 0) {
                            val buffer = encoder.getOutputBuffer(index)
                            if (buffer != null) muxer.writeSampleData(track, buffer, info)
                        }
                        encoder.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                            eosSeen = true
                            return true
                        }
                    }
                    else -> return eosSeen
                }
            }
            return eosSeen
        }

        fun release() {
            closePcm()
            closeDecoder()
        }
    }


    /**
     * Resampler linier + penyesuaian channel. Menyimpan status antar potongan
     * agar hasil kontinu antar frame audio.
     */
    private class PcmNormalizer(private var sourceRate: Int, private var sourceChannels: Int) {
        private var ratio = 1.0
        private var carryBytes: ByteArray = ByteArray(0)
        private var position = 0.0

        init {
            updateRatio()
        }

        fun reconfigure(rate: Int, channels: Int) {
            sourceRate = rate
            sourceChannels = channels
            updateRatio()
            carryBytes = ByteArray(0)
            position = 0.0
        }

        private fun updateRatio() {
            ratio = SAMPLE_RATE.toDouble() / max(1, sourceRate)
        }

        private fun frameSize(): Int = 2 * max(1, sourceChannels)

        fun normalize(data: ByteArray): ByteArray {
            val input = if (carryBytes.isEmpty()) data else carryBytes + data
            val frameBytes = frameSize()
            val frames = input.size / frameBytes
            if (frames < 2) {
                carryBytes = input
                return ByteArray(0)
            }
            val usableFrames = frames - 1
            val outputFrames = (usableFrames / ratio).toInt().coerceAtLeast(0)
            if (outputFrames <= 0) {
                carryBytes = input
                return ByteArray(0)
            }
            val out = ByteArray(outputFrames * 2 * CHANNELS)
            var oi = 0
            var produced = 0
            while (produced < outputFrames) {
                val srcPos = position
                val idx = srcPos.toInt()
                if (idx >= usableFrames) break
                val frac = srcPos - idx
                val base = idx * frameBytes
                val next = base + frameBytes
                for (ch in 0 until CHANNELS) {
                    val srcCh = if (sourceChannels == 1) 0 else min(1, ch)
                    val a = readShort(input, base + srcCh * 2)
                    val b = readShort(input, next + srcCh * 2)
                    val s = (a + (b - a) * frac).roundToInt().coerceIn(-32768, 32767)
                    out[oi++] = (s and 0xFF).toByte()
                    out[oi++] = ((s shr 8) and 0xFF).toByte()
                }
                position += ratio
                produced++
            }
            if (produced == 0) {
                carryBytes = input
                return ByteArray(0)
            }
            val consumed = position.toInt() * frameBytes
            carryBytes = if (consumed < input.size) input.copyOfRange(consumed, input.size) else ByteArray(0)
            position -= position.toInt()
            return out
        }

        fun flush(): ByteArray {
            val out = carryBytes
            carryBytes = ByteArray(0)
            return out
        }

        private fun readShort(data: ByteArray, offset: Int): Int {
            if (offset + 1 >= data.size) return 0
            return ((data[offset].toInt() and 0xFF) or (data[offset + 1].toInt() shl 8)).toShort().toInt()
        }
    }

    // ---------------------------------------------------------------------
    // Menggambar frame
    // ---------------------------------------------------------------------

    /**
     * Penggambar frame video lirik versi sinematik.
     *
     * Struktur adegan: INTRO (judul surah berornamen) -> AYAT (satu per satu
     * dengan animasi masuk, Ken Burns, dan keluar) -> OUTRO (segel brand).
     *
     * Latar berlapis agar tidak ada frame yang polos: gradien yang bergerak
     * halus, mock tampilan aplikasi Huvana ber-scroll parallax, pola geometri
     * islami yang drift, sinar cahaya berputar pelan, partikel debu emas yang
     * berkelip, glow yang "bernapas", dan vignette sinematik. Watermark
     * "barz-developer" kecil transparan di sudut kiri atas (tidak menutupi lirik).
     */
    private class FrameDrawer(
        context: Context,
        private val spec: LyricVideoSpec,
        private val spans: List<VerseSpan>,
        private val totalUs: Long
    ) {
        private val amiri: Typeface = ResourcesCompat.getFont(context, R.font.amiri) ?: Typeface.DEFAULT
        private val sans: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        private val contentWidth = WIDTH - 2 * 108

        // Rect & path dideklarasikan lebih dulu: dipakai saat membangun lapisan
        // yang di-cache di bawah (urutan inisialisasi properti Kotlin).
        private val rect = RectF()
        private val path = android.graphics.Path()

        // ------------------------------------------------------------------
        // Lapisan yang dirender sekali lalu dipakai ulang tiap frame
        // ------------------------------------------------------------------

        /** Mock tampilan aplikasi Huvana sebagai latar parallax. */
        private val appMock: Bitmap = buildAppMock()

        /** Ubin pola bintang segi delapan, digambar seamless. */
        private val patternTile: Bitmap = buildPatternTile()

        private val patternShader = BitmapShader(patternTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        private val patternMatrix = Matrix()
        private val patternPaint = Paint().apply { shader = patternShader }

        private val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, -140f, 0f, HEIGHT * 1.14f,
                COLOR_BG_TOP, COLOR_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
        private val bgMatrix = Matrix()

        /** Glow hangat di tengah yang bernapas (alpha dianimasikan). */
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.5f, HEIGHT * 0.42f, WIDTH * 0.9f,
                (COLOR_AMBER and 0x00FFFFFF) or 0x3A000000,
                (COLOR_AMBER and 0x00FFFFFF) or 0x00000000,
                Shader.TileMode.CLAMP
            )
        }

        /** Gelap lembut di belakang teks ayat supaya selalu terbaca. */
        private val stagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.5f, HEIGHT * 0.46f, WIDTH * 0.86f,
                intArrayOf(0xB30E0C09.toInt(), 0x6E0E0C09.toInt(), 0x000E0C09),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        /** Vignette sinematik di tepi frame. */
        private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.5f, HEIGHT * 0.47f, WIDTH * 1.06f,
                intArrayOf(0x000E0C09, 0x000E0C09, 0x8C0E0C09.toInt(), 0xD90E0C09.toInt()),
                floatArrayOf(0f, 0.55f, 0.84f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        /** Sinar cahaya dari atas (god rays). */
        private val rayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT * 0.92f,
                intArrayOf(0x3BE3A455.toInt(), 0x14E3A455.toInt(), 0x00E3A455),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        /** Kilau berjalan pada bar progres. */
        private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 150f, 0f,
                intArrayOf(0x00F2E9DC, 0x96F2E9DC.toInt(), 0x00F2E9DC),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        private val shimmerMatrix = Matrix()

        private val scrimPaint = Paint().apply { color = 0x7D0E0C09.toInt() }

        // ------------------------------------------------------------------
        // Kuas teks & bentuk
        // ------------------------------------------------------------------

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 235
            textSize = 34f
            typeface = sans
            letterSpacing = 0.08f
            textAlign = Paint.Align.RIGHT
        }
        private val brandDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }

        /** Watermark sudut: teks kecil transparan, elegan, tidak menutupi konten. */
        private val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 120
            textSize = 30f
            typeface = sans
            letterSpacing = 0.10f
            textAlign = Paint.Align.LEFT
        }

        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (COLOR_AMBER and 0x00FFFFFF) or 0x32000000
        }
        private val pillStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (COLOR_AMBER and 0x00FFFFFF) or 0x46000000
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            textSize = 36f
            typeface = sans
            textAlign = Paint.Align.CENTER
        }
        private val surahPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 178
            textSize = 30f
            typeface = sans
            letterSpacing = 0.06f
            textAlign = Paint.Align.CENTER
        }
        private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 215
            textSize = 31f
            typeface = sans
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.05f
        }
        private val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 152
            textSize = 27f
            typeface = sans
            textAlign = Paint.Align.CENTER
        }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 42
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
        private val glowHeadPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        private val ornamentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 200
            strokeWidth = 3f
        }
        private val ornamentFaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 70
            strokeWidth = 3f
        }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 56
            strokeWidth = 3f
        }

        // Kuas adegan intro
        private val introLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            textSize = 34f
            typeface = sans
            letterSpacing = 0.52f
            textAlign = Paint.Align.CENTER
        }
        private val introTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            textSize = 44f
            typeface = sans
            letterSpacing = 0.14f
            textAlign = Paint.Align.CENTER
        }
        private val introArabicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 240
            textSize = 148f
            typeface = amiri
            textAlign = Paint.Align.CENTER
        }
        private val introSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 178
            textSize = 31f
            typeface = sans
            letterSpacing = 0.08f
            textAlign = Paint.Align.CENTER
        }

        // Kuas adegan outro
        private val outroRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 130
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        private val outroRingFaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 56
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
        }
        private val outroWordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            textSize = 96f
            typeface = sans
            letterSpacing = 0.06f
            textAlign = Paint.Align.CENTER
        }
        private val outroSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 220
            textSize = 36f
            typeface = sans
            letterSpacing = 0.24f
            textAlign = Paint.Align.CENTER
        }
        private val outroMutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 150
            textSize = 30f
            typeface = sans
            letterSpacing = 0.08f
            textAlign = Paint.Align.CENTER
        }

        /** Partikel debu emas dengan parameter deterministik (hasil render stabil). */
        private class Particle(
            val rx: Float,
            val ry: Float,
            val radius: Float,
            val speed: Float,
            val sway: Float,
            val swayFreq: Float,
            val phase: Float,
            val twinkle: Float,
            val amber: Boolean
        )

        private val particles: List<Particle> = buildParticles()
        private val particleAmberPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
        private val particleIvoryPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_IVORY }

        private var art: VerseArt? = null

        // ------------------------------------------------------------------
        // Gambar satu frame
        // ------------------------------------------------------------------

        fun draw(tUs: Long, bitmap: Bitmap, canvas: Canvas) {
            val tSec = tUs / 1_000_000f

            // L0: gradien dasar dengan drift halus.
            bgMatrix.setTranslate(0f, kotlin.math.sin(tSec * 0.21f) * 46f)
            (bgPaint.shader as LinearGradient).setLocalMatrix(bgMatrix)
            canvas.drawColor(COLOR_BG_TOP)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)

            // L1: mock aplikasi ber-scroll parallax + scrim gelap.
            val mockH = appMock.height.toFloat()
            val scroll = tSec * 26f
            var mockY = -mod(scroll, mockH)
            bitmapPaint.alpha = 255
            while (mockY < HEIGHT) {
                canvas.drawBitmap(appMock, 0f, mockY, bitmapPaint)
                mockY += mockH
            }
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), scrimPaint)

            // L2: pola geometri islami drift.
            patternMatrix.setTranslate(
                mod(tSec * 9f, patternTile.width.toFloat()),
                -mod(tSec * 6f, patternTile.height.toFloat())
            )
            patternShader.setLocalMatrix(patternMatrix)
            patternPaint.alpha = 30
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), patternPaint)

            // L3: sinar cahaya berputar pelan.
            drawRays(canvas, tSec)

            // L4: glow hangat yang bernapas.
            val breathe = 0.5f + 0.5f * kotlin.math.sin(tSec * 0.55f)
            glowPaint.alpha = (52 + 40 * breathe).toInt().coerceIn(40, 96)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), glowPaint)

            // L5: partikel debu emas.
            drawParticles(canvas, tSec)

            // L6: adegan (intro / ayat / outro) — watermark dipindah ke chrome
            // agar tetap jelas di atas lapisan panggung.
            val outroStartUs = spans.last().endUs
            when {
                tUs < INTRO_US -> drawIntro(canvas, tUs)
                tUs >= outroStartUs -> drawOutro(canvas, (tUs - outroStartUs).coerceAtLeast(0L))
                else -> drawVerse(canvas, tUs)
            }

            // L8: chrome — brand, progres, jam, kredit.
            drawChrome(canvas, tUs)

            // L9: vignette + ornamen sudut.
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), vignettePaint)
            drawCornerOrnaments(canvas)
        }

        // ------------------------------------------------------------------
        // Adegan
        // ------------------------------------------------------------------

        private fun drawIntro(canvas: Canvas, tUs: Long) {
            val fadeIn = easeOutCubic((tUs / 650_000f).coerceIn(0f, 1f))
            val fadeOut = 1f - easeInCubic(((tUs - (INTRO_US - 480_000L)) / 480_000f).coerceIn(0f, 1f))
            val alpha = (fadeIn * fadeOut * 255f).toInt().coerceIn(0, 255)
            if (alpha <= 0) return
            val pop = easeOutBack((tUs / 950_000f).coerceIn(0f, 1f))

            canvas.save()
            canvas.translate(WIDTH * 0.5f, HEIGHT * 0.42f)
            canvas.scale(0.94f + 0.06f * pop, 0.94f + 0.06f * pop)
            canvas.translate(-WIDTH * 0.5f, -HEIGHT * 0.42f)

            // Label brand kecil di atas.
            introLabelPaint.alpha = (alpha * 0.9f).toInt().coerceAtMost(255)
            canvas.drawText("HUVANA", WIDTH * 0.5f, HEIGHT * 0.265f, introLabelPaint)

            // Ornamen atas: garis membuka + wajik.
            drawOrnament(canvas, WIDTH * 0.5f, HEIGHT * 0.305f, easeOutCubic((tUs / 900_000f).coerceIn(0f, 1f)), alpha)

            // Nama surah Arab (skala pop halus).
            introArabicPaint.alpha = alpha
            canvas.drawText(spec.surahArabic, WIDTH * 0.5f, HEIGHT * 0.435f, introArabicPaint)

            // Nama latin + nomor.
            introTitlePaint.alpha = alpha
            canvas.drawText(
                "${spec.surahName}  ·  QS ${spec.surah}",
                WIDTH * 0.5f, HEIGHT * 0.505f, introTitlePaint
            )

            // Subjudul: murottal + qari.
            introSubPaint.alpha = (alpha * 0.85f).toInt().coerceAtMost(255)
            canvas.drawText(
                "Murottal  ·  ${spec.reciterName}",
                WIDTH * 0.5f, HEIGHT * 0.555f, introSubPaint
            )

            // Ornamen bawah.
            drawOrnament(canvas, WIDTH * 0.5f, HEIGHT * 0.60f, easeOutCubic(((tUs - 250_000L) / 900_000f).coerceIn(0f, 1f)), alpha)
            canvas.restore()
        }

        private fun drawVerse(canvas: Canvas, tUs: Long) {
            var index = 0
            for (i in spans.indices) {
                if (tUs < spans[i].endUs + VERSE_GAP_US || i == spans.lastIndex) {
                    index = i
                    break
                }
            }
            val span = spans[index]
            val windowStart = span.startUs
            val windowEnd = if (index == spans.lastIndex) span.endUs else spans[index + 1].startUs
            val windowDur = (windowEnd - windowStart).coerceAtLeast(1L)
            val p = ((tUs - windowStart).toFloat() / windowDur).coerceIn(0f, 1f)

            val entrance = easeOutCubic(((tUs - windowStart) / 560_000f).coerceIn(0f, 1f))
            val exit = easeInCubic(((tUs - (windowEnd - 520_000L)) / 520_000f).coerceIn(0f, 1f))
            val alpha = (entrance * (1f - exit) * 255f).toInt().coerceIn(0, 255)
            if (alpha <= 2) return

            // Panggung gelap di belakang teks agar kontras.
            stagePaint.alpha = (alpha * 0.72f).toInt().coerceIn(0, 190)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), stagePaint)

            val verseArt = ensureArt(span)

            // Susun blok: Arab di atas, terjemahan di bawah, di tengah zona aman.
            val zoneTop = HEIGHT * 0.315f
            val zoneBottom = HEIGHT * 0.775f
            val gapY = 56f
            val blockH = verseArt.arabic.height + gapY + verseArt.translation.height
            val blockTop = zoneTop + ((zoneBottom - zoneTop - blockH) / 2f).coerceAtLeast(0f)
            val arabicCenterY = blockTop + verseArt.arabic.height / 2f

            // Ken Burns: zoom 1.0 -> 1.045 + geser halus, arah bergantian per ayat.
            val kenScale = 1f + 0.045f * easeInOutSine(p)
            val entranceScale = 0.94f + 0.06f * entrance
            val exitScale = 1f + 0.05f * exit
            val scale = entranceScale * kenScale * exitScale
            val panDir = if (index % 2 == 0) -1f else 1f
            val panX = panDir * 34f * easeInOutSine(p)
            val panY = -26f * p

            canvas.save()
            canvas.translate(WIDTH * 0.5f + panX, arabicCenterY + panY)
            canvas.scale(scale, scale)
            canvas.translate(-WIDTH * 0.5f, -arabicCenterY)

            // Jejak gerak (pseudo motion blur) saat masuk.
            if (entrance < 0.85f) {
                val ghost = (alpha * 0.14f).toInt().coerceIn(0, 255)
                bitmapPaint.alpha = ghost
                canvas.drawBitmap(verseArt.arabic, (WIDTH - verseArt.arabic.width) / 2f, blockTop + 18f, bitmapPaint)
                bitmapPaint.alpha = (ghost / 2).coerceAtMost(255)
                canvas.drawBitmap(verseArt.arabic, (WIDTH - verseArt.arabic.width) / 2f, blockTop + 36f, bitmapPaint)
            }

            bitmapPaint.alpha = alpha
            canvas.drawBitmap(verseArt.arabic, (WIDTH - verseArt.arabic.width) / 2f, blockTop, bitmapPaint)

            val translationY = blockTop + verseArt.arabic.height + gapY
            bitmapPaint.alpha = (alpha * 0.9f).toInt().coerceAtMost(255)
            canvas.drawBitmap(verseArt.translation, (WIDTH - verseArt.translation.width) / 2f, translationY, bitmapPaint)
            canvas.restore()

            // Chip nomor ayat: masuk dengan efek pegas.
            val pillScale = easeOutBack(((tUs - windowStart) / 430_000f).coerceIn(0f, 1f))
            val pillAlpha = (entrance * 255f).toInt().coerceIn(0, 255)
            drawAyahPill(canvas, index, pillScale, pillAlpha)
        }

        private fun drawAyahPill(canvas: Canvas, index: Int, pillScale: Float, alpha: Int) {
            val span = spans[index]
            val ayahLabel = "${span.ayah} / ${spans.last().ayah}"
            val labelWidth = pillTextPaint.measureText(ayahLabel)
            val pillWidth = labelWidth + 104f
            val pillTop = 168f
            val cx = WIDTH * 0.5f
            val cy = pillTop + 34f

            canvas.save()
            canvas.translate(cx, cy)
            val s = pillScale.coerceAtLeast(0.0001f)
            canvas.scale(s, s)
            canvas.translate(-cx, -cy)

            pillPaint.alpha = (alpha * 0.82f).toInt().coerceIn(0, 255)
            pillStroke.alpha = (alpha * 0.9f).toInt().coerceIn(0, 255)
            rect.set(cx - pillWidth / 2f, pillTop, cx + pillWidth / 2f, pillTop + 68f)
            canvas.drawRoundRect(rect, 34f, 34f, pillPaint)
            canvas.drawRoundRect(rect, 34f, 34f, pillStroke)
            pillTextPaint.alpha = alpha
            canvas.drawText(ayahLabel, cx, pillTop + 46f, pillTextPaint)
            canvas.restore()

            surahPaint.alpha = (alpha * 0.7f).toInt().coerceIn(0, 255)
            canvas.drawText(
                "${spec.surahName} · ${spec.reciterName}",
                WIDTH * 0.5f, pillTop + 116f, surahPaint
            )
        }

        private fun drawOutro(canvas: Canvas, elapsedUs: Long) {
            val fadeIn = easeOutCubic((elapsedUs / 750_000f).coerceIn(0f, 1f))
            val p = (elapsedUs.toFloat() / OUTRO_US).coerceIn(0f, 1f)
            val alpha = (fadeIn * 255f).toInt().coerceIn(0, 255)
            if (alpha <= 0) return
            val scale = 1f + 0.045f * easeInOutSine(p)

            canvas.save()
            canvas.translate(WIDTH * 0.5f, HEIGHT * 0.44f)
            canvas.scale(scale, scale)
            canvas.translate(-WIDTH * 0.5f, -HEIGHT * 0.44f)
            val cy = HEIGHT * 0.44f

            // Segel: cincin ganda + kata brand.
            outroRingFaint.alpha = (alpha * 0.5f).toInt().coerceIn(0, 255)
            canvas.drawCircle(WIDTH * 0.5f, cy, 205f, outroRingFaint)
            outroRingPaint.alpha = (alpha * 0.62f).toInt().coerceIn(0, 255)
            canvas.drawCircle(WIDTH * 0.5f, cy, 168f, outroRingPaint)

            outroWordPaint.alpha = alpha
            canvas.drawText("Huvana", WIDTH * 0.5f, cy + 14f, outroWordPaint)

            outroSubPaint.alpha = (alpha * 0.95f).toInt().coerceAtMost(255)
            canvas.drawText("BARZ-DEVELOPER", WIDTH * 0.5f, cy + 268f, outroSubPaint)

            outroMutedPaint.alpha = (alpha * 0.8f).toInt().coerceIn(0, 255)
            canvas.drawText(
                "Dibuat dengan Huvana  ·  Video Lirik Murottal",
                WIDTH * 0.5f, cy + 326f, outroMutedPaint
            )

            drawOrnament(canvas, WIDTH * 0.5f, cy - 238f, easeOutCubic((elapsedUs / 1_100_000f).coerceIn(0f, 1f)), alpha)
            canvas.restore()
        }

        // ------------------------------------------------------------------
        // Chrome: brand, progres, jam, kredit
        // ------------------------------------------------------------------

        private fun drawChrome(canvas: Canvas, tUs: Long) {
            // Watermark kecil sudut kiri atas + brand kecil sudut kanan atas.
            drawWatermark(canvas, tUs / 1_000_000f)
            canvas.drawText(BRAND_TEXT, WIDTH - 46f, 110f, brandPaint)
            canvas.drawCircle(
                WIDTH - 46f - brandPaint.measureText(BRAND_TEXT) - 26f, 99f, 9f, brandDotPaint
            )

            // Progres + jam + kredit.
            val progress = if (totalUs > 0) (tUs.toDouble() / totalUs).coerceIn(0.0, 1.0) else 0.0
            val barLeft = 84f
            val barRight = WIDTH - 84f
            val barY = HEIGHT - 170f
            rect.set(barLeft, barY, barRight, barY + 10f)
            canvas.drawRoundRect(rect, 5f, 5f, trackPaint)
            val filledW = (barRight - barLeft) * progress.toFloat()
            if (filledW > 4f) {
                rect.set(barLeft, barY, barLeft + filledW, barY + 10f)
                canvas.drawRoundRect(rect, 5f, 5f, progressPaint)

                // Kilau berjalan di atas bagian terisi.
                val tSec = tUs / 1_000_000f
                val sx = barLeft + mod(tSec * 210f, filledW + 160f) - 80f
                shimmerMatrix.setTranslate(sx, 0f)
                (shimmerPaint.shader as LinearGradient).setLocalMatrix(shimmerMatrix)
                canvas.save()
                canvas.clipRect(barLeft, barY - 1f, barLeft + filledW, barY + 11f)
                canvas.drawRect(barLeft, barY, barRight, barY + 10f, shimmerPaint)
                canvas.restore()

                // Kepala bar yang menyala dan berdenyut.
                val pulse = 0.5f + 0.5f * kotlin.math.sin(tSec * 2.6f)
                glowHeadPaint.alpha = (150 + 80 * pulse).toInt().coerceIn(0, 255)
                val head = barLeft + filledW
                canvas.drawBitmap(glowHead(), head - 52f, barY - 46f, glowHeadPaint)
            }
            canvas.drawText(
                "${formatClock(tUs / 1000)}  /  ${formatClock(totalUs / 1000)}",
                WIDTH * 0.5f, barY - 44f, timePaint
            )
            canvas.drawText(
                "Dibuat dengan $BRAND_TEXT · Video Lirik Murottal",
                WIDTH * 0.5f, barY + 64f, creditPaint
            )
        }

        // ------------------------------------------------------------------
        // Elemen latar
        // ------------------------------------------------------------------

        private fun drawRays(canvas: Canvas, tSec: Float) {
            val w = WIDTH * 0.24f
            val h = HEIGHT * 1.05f
            for (i in 0..1) {
                val cx = if (i == 0) WIDTH * 0.30f else WIDTH * 0.74f
                val ang = -16f + i * 34f + kotlin.math.sin(tSec * 0.13f + i * 2.1f) * 5f
                canvas.save()
                canvas.translate(cx, -90f)
                canvas.rotate(ang)
                rayPaint.alpha = (16 + 9 * kotlin.math.sin(tSec * 0.36f + i * 1.7f)).toInt().coerceIn(8, 28)
                canvas.drawRect(-w / 2f, 0f, w / 2f, h, rayPaint)
                canvas.restore()
            }
        }

        private fun drawParticles(canvas: Canvas, tSec: Float) {
            val loop = 1.12f
            for (pt in particles) {
                val rawY = pt.ry * loop - tSec * pt.speed
                val y = mod(rawY, loop) / loop * (HEIGHT + 120f) - 60f
                val x = pt.rx * WIDTH + kotlin.math.sin(tSec * pt.swayFreq + pt.phase) * pt.sway
                val tw = 0.5f + 0.5f * kotlin.math.sin(tSec * pt.twinkle + pt.phase)
                val coreAlpha = (46f + 150f * tw).toInt().coerceIn(0, 255)
                val haloAlpha = (coreAlpha * 0.32f).toInt().coerceIn(0, 255)
                val paint = if (pt.amber) particleAmberPaint else particleIvoryPaint
                // halo lembut
                paint.alpha = haloAlpha
                canvas.drawCircle(x, y, pt.radius * 2.6f, paint)
                // inti
                paint.alpha = coreAlpha
                canvas.drawCircle(x, y, pt.radius, paint)
            }
        }

        private fun drawWatermark(canvas: Canvas, tSec: Float) {
            // Watermark kecil & elegan di sudut kiri atas — satu baris dengan brand
            // "Huvana" di sudut kanan atas. Tidak menutupi lirik atau konten.
            watermarkPaint.alpha = (112 + 16 * kotlin.math.sin(tSec * 0.5f)).toInt().coerceIn(96, 140)
            canvas.drawText(WATERMARK_TEXT, 46f, 110f, watermarkPaint)
        }

        private fun drawCornerOrnaments(canvas: Canvas) {
            val inset = 36f
            val arm = 64f
            val top = 118f
            val bottom = HEIGHT - 118f
            // Kiri atas
            canvas.drawLine(inset, top, inset, top + arm, cornerPaint)
            canvas.drawLine(inset, top, inset + arm, top, cornerPaint)
            // Kanan atas
            canvas.drawLine(WIDTH - inset, top, WIDTH - inset, top + arm, cornerPaint)
            canvas.drawLine(WIDTH - inset, top, WIDTH - inset - arm, top, cornerPaint)
            // Kiri bawah
            canvas.drawLine(inset, bottom, inset, bottom - arm, cornerPaint)
            canvas.drawLine(inset, bottom, inset + arm, bottom, cornerPaint)
            // Kanan bawah
            canvas.drawLine(WIDTH - inset, bottom, WIDTH - inset, bottom - arm, cornerPaint)
            canvas.drawLine(WIDTH - inset, bottom, WIDTH - inset - arm, bottom, cornerPaint)
        }

        /** Garis ornamen dengan wajik di tengah, lebar tumbuh sesuai progress. */
        private fun drawOrnament(canvas: Canvas, cx: Float, cy: Float, progress: Float, alpha: Int) {
            val halfMax = 190f
            val half = halfMax * progress.coerceIn(0f, 1f)
            ornamentPaint.alpha = (alpha * 0.85f).toInt().coerceIn(0, 255)
            ornamentFaint.alpha = (alpha * 0.4f).toInt().coerceIn(0, 255)
            canvas.drawLine(cx - half, cy, cx - 26f, cy, ornamentFaint)
            canvas.drawLine(cx + 26f, cy, cx + half, cy, ornamentFaint)
            // Wajik tengah.
            path.reset()
            path.moveTo(cx, cy - 13f)
            path.lineTo(cx + 13f, cy)
            path.lineTo(cx, cy + 13f)
            path.lineTo(cx - 13f, cy)
            path.close()
            canvas.drawPath(path, ornamentPaint)
            // Titik ujung.
            canvas.drawCircle(cx - half, cy, 5f, ornamentPaint)
            canvas.drawCircle(cx + half, cy, 5f, ornamentPaint)
        }

        // ------------------------------------------------------------------
        // Prerender lapisan latar
        // ------------------------------------------------------------------

        /** Mock tampilan beranda Huvana — digambar sekali, jadi latar parallax. */
        private fun buildAppMock(): Bitmap {
            val w = WIDTH
            val h = 2560
            val bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val panel = 0xFF171310.toInt()
            c.drawColor(panel)

            val cardBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF211B14.toInt() }
            val cardStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (COLOR_AMBER and 0x00FFFFFF) or 0x2E000000
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }
            val amberFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
            val amberFaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (COLOR_AMBER and 0x00FFFFFF) or 0x40000000
            }
            val trackFaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (COLOR_IVORY and 0x00FFFFFF) or 0x26000000
            }
            fun label(size: Float, alpha: Int, align: Paint.Align = Paint.Align.LEFT) =
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_IVORY
                    this.alpha = alpha
                    textSize = size
                    typeface = sans
                    this.textAlign = align
                }
            val title44 = label(44f, 232)
            val name34 = label(34f, 214)
            val sub24 = label(24f, 140)
            val section26 = label(26f, 150).apply { letterSpacing = 0.28f }
            val arabicName = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_IVORY
                alpha = 216
                textSize = 48f
                typeface = amiri
                textAlign = Paint.Align.RIGHT
            }
            val arabicHero = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_AMBER
                alpha = 210
                textSize = 66f
                typeface = amiri
                textAlign = Paint.Align.RIGHT
            }

            // Header: logo + nama aplikasi.
            c.drawCircle(98f, 122f, 46f, amberFaint)
            c.drawCircle(98f, 122f, 46f, cardStroke)
            c.drawCircle(98f, 122f, 23f, amberFill)
            c.drawCircle(108f, 114f, 21f, Paint().apply { color = panel })
            c.drawText("Huvana", 174f, 116f, title44)
            c.drawText("Al-Qur'an Digital", 174f, 156f, sub24)

            // Kartu lanjutkan membaca.
            rect.set(84f, 226f, w - 84f, 452f)
            c.drawRoundRect(rect, 30f, 30f, cardBg)
            c.drawRoundRect(rect, 30f, 30f, cardStroke)
            c.drawText("LANJUTKAN MEMBACA", 132f, 292f, section26)
            c.drawText("Al-Baqarah", 132f, 352f, label(46f, 232))
            c.drawText("Ayat 123 dari 286", 132f, 400f, sub24)
            rect.set(132f, 418f, w - 280f, 430f)
            c.drawRoundRect(rect, 6f, 6f, trackFaint)
            rect.set(132f, 418f, 132f + (w - 280f - 132f) * 0.43f, 430f)
            c.drawRoundRect(rect, 6f, 6f, amberFill)
            c.drawText("البقرة", w - 132f, 372f, arabicHero)

            // Pill pencarian.
            rect.set(84f, 492f, w - 84f, 572f)
            c.drawRoundRect(rect, 40f, 40f, cardBg)
            c.drawRoundRect(rect, 40f, 40f, cardStroke)
            c.drawCircle(136f, 532f, 14f, cardStroke)
            c.drawLine(146f, 542f, 158f, 554f, cardStroke)
            c.drawText("Cari surah, tema, juz…", 186f, 542f, sub24)

            // Label daftar.
            c.drawText("DAFTAR SURAH", 84f, 648f, section26)

            // Lima kartu surah.
            val samples = arrayOf(
                Triple("الفاتحة", "Al-Fatihah", "Pembuka · 7 ayat"),
                Triple("البقرة", "Al-Baqarah", "Sapi · 286 ayat"),
                Triple("آل عمران", "Ali 'Imran", "Keluarga Imran · 200 ayat"),
                Triple("النساء", "An-Nisa", "Wanita · 176 ayat"),
                Triple("الاخلاص", "Al-Ikhlas", "Ikhlas · 4 ayat")
            )
            var y = 690f
            samples.forEachIndexed { i, item ->
                rect.set(84f, y, w - 84f, y + 156f)
                c.drawRoundRect(rect, 26f, 26f, cardBg)
                c.drawRoundRect(rect, 26f, 26f, cardStroke)
                c.drawCircle(172f, y + 78f, 40f, cardStroke)
                c.drawText((i + 1).toString(), 172f, y + 92f, label(34f, 200, Paint.Align.CENTER))
                c.drawText(item.second, 246f, y + 74f, name34)
                c.drawText(item.third, 246f, y + 116f, sub24)
                c.drawText(item.first, w - 136f, y + 92f, arabicName)
                y += 156f + 24f
            }

            // Bar navigasi bawah.
            val navTop = h - 196f
            rect.set(84f, navTop, w - 84f, h - 84f)
            c.drawRoundRect(rect, 56f, 56f, cardBg)
            c.drawRoundRect(rect, 56f, 56f, cardStroke)
            val items = arrayOf("Baca", "Audio", "Doa", "Lain")
            val step = (w - 168f) / items.size
            items.forEachIndexed { i, name ->
                val cx = 84f + step * i + step / 2f
                c.drawCircle(cx, navTop + 52f, if (i == 0) 16f else 12f, if (i == 0) amberFill else trackFaint)
                c.drawText(name, cx, navTop + 92f, label(23f, if (i == 0) 200 else 120, Paint.Align.CENTER))
            }
            return bm
        }

        /** Ubin pola bintang segi delapan yang seamless. */
        private fun buildPatternTile(): Bitmap {
            val s = 360
            val bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (COLOR_AMBER and 0x00FFFFFF) or 0x5E000000
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
            }
            val faint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = (COLOR_AMBER and 0x00FFFFFF) or 0x2A000000
                style = Paint.Style.STROKE
                strokeWidth = 2f
            }

            fun square(cx: Float, cy: Float, radius: Float, angleDeg: Float, paint: Paint) {
                val rot = Math.toRadians(angleDeg.toDouble())
                val cos = kotlin.math.cos(rot).toFloat()
                val sin = kotlin.math.sin(rot).toFloat()
                val p = android.graphics.Path()
                for (i in 0..3) {
                    val a = Math.toRadians((45.0 + 90.0 * i))
                    val px = kotlin.math.cos(a).toFloat() * radius
                    val py = kotlin.math.sin(a).toFloat() * radius
                    val rx = px * cos - py * sin + cx
                    val ry = px * sin + py * cos + cy
                    if (i == 0) p.moveTo(rx, ry) else p.lineTo(rx, ry)
                }
                p.close()
                c.drawPath(p, paint)
            }

            // Bintang pusat.
            square(s * 0.5f, s * 0.5f, 108f, 0f, line)
            square(s * 0.5f, s * 0.5f, 108f, 45f, line)
            // Wajik di tepi agar ubin menyambung mulus.
            square(0f, 0f, 42f, 0f, faint)
            square(s.toFloat(), 0f, 42f, 0f, faint)
            square(0f, s.toFloat(), 42f, 0f, faint)
            square(s.toFloat(), s.toFloat(), 42f, 0f, faint)
            square(s * 0.5f, 0f, 24f, 45f, faint)
            square(s * 0.5f, s.toFloat(), 24f, 45f, faint)
            square(0f, s * 0.5f, 24f, 45f, faint)
            square(s.toFloat(), s * 0.5f, 24f, 45f, faint)
            return bm
        }

        private val glowHeadCache: Bitmap by lazy { buildGlowHead() }
        private fun glowHead(): Bitmap = glowHeadCache

        private fun buildGlowHead(): Bitmap {
            val s = 104
            val bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    s * 0.5f, s * 0.5f, s * 0.5f,
                    intArrayOf(0xE6E3A455.toInt(), 0x55E3A455.toInt(), 0x00E3A455),
                    floatArrayOf(0f, 0.35f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            c.drawCircle(s * 0.5f, s * 0.5f, s * 0.5f, paint)
            return bm
        }

        private fun buildParticles(): List<Particle> {
            val rng = java.util.Random(20261216L)
            return List(38) {
                Particle(
                    rx = rng.nextFloat(),
                    ry = rng.nextFloat(),
                    radius = 2.2f + rng.nextFloat() * 5f,
                    speed = 0.012f + rng.nextFloat() * 0.024f,
                    sway = 14f + rng.nextFloat() * 32f,
                    swayFreq = 0.22f + rng.nextFloat() * 0.5f,
                    phase = rng.nextFloat() * 6.283f,
                    twinkle = 0.6f + rng.nextFloat() * 1.5f,
                    amber = rng.nextFloat() < 0.62f
                )
            }
        }

        // ------------------------------------------------------------------
        // Render teks ayat (bitmap cache per ayat)
        // ------------------------------------------------------------------

        private fun ensureArt(span: VerseSpan): VerseArt {
            art?.takeIf { it.ayah == span.ayah }?.let { return it }
            val newArt = VerseArt(
                ayah = span.ayah,
                arabic = renderArabic(span.arabic),
                translation = renderTranslation(span.translation)
            )
            art = newArt
            return newArt
        }

        /**
         * Render teks Arab ke bitmap. Ukuran huruf dipilih agar SEMUA baris muat
         * di dalam lebar konten (mencegah teks terpotong di tepi) dan tinggi
         * bitmap tidak melebihi zona konten.
         */
        private fun renderArabic(text: String): Bitmap {
            val maxHeight = (HEIGHT * 0.30f).toInt()
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = COLOR_IVORY
                typeface = amiri
            }
            var layout: StaticLayout? = null
            var widest = 0
            for (size in intArrayOf(118, 108, 98, 88, 78, 68, 60, 52, 44, 38, 34)) {
                paint.textSize = size.toFloat()
                val candidate = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.30f)
                    .setIncludePad(false)
                    .build()
                var w = 0f
                for (i in 0 until candidate.lineCount) {
                    w = maxOf(w, candidate.getLineMax(i))
                }
                if ((w <= contentWidth && candidate.height <= maxHeight) || size == 34) {
                    layout = candidate
                    widest = kotlin.math.ceil(w.toDouble()).toInt().coerceAtLeast(1)
                    break
                }
            }
            val l = layout!!
            val padX = 56
            val padY = 44
            val bm = Bitmap.createBitmap(
                (widest + padX * 2).coerceAtMost(WIDTH),
                (l.height + padY * 2).coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            val c = Canvas(bm)
            c.translate(padX.toFloat(), padY.toFloat())
            l.draw(c)
            return bm
        }

        private fun renderTranslation(text: String): Bitmap {
            val maxHeight = (HEIGHT * 0.24f).toInt()
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_IVORY
                alpha = 214
                typeface = sans
            }
            var layout: StaticLayout? = null
            var widest = 0
            for (size in intArrayOf(46, 42, 38, 34)) {
                paint.textSize = size.toFloat()
                val candidate = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.36f)
                    .setIncludePad(false)
                    .build()
                var w = 0f
                for (i in 0 until candidate.lineCount) {
                    w = maxOf(w, candidate.getLineMax(i))
                }
                if ((w <= contentWidth && candidate.height <= maxHeight) || size == 34) {
                    layout = candidate
                    widest = kotlin.math.ceil(w.toDouble()).toInt().coerceAtLeast(1)
                    break
                }
            }
            val l = layout!!
            val padX = 32
            val padY = 20
            val bm = Bitmap.createBitmap(
                (widest + padX * 2).coerceAtMost(WIDTH),
                (l.height + padY * 2).coerceAtLeast(1),
                Bitmap.Config.ARGB_8888
            )
            val c = Canvas(bm)
            c.translate(padX.toFloat(), padY.toFloat())
            l.draw(c)
            return bm
        }

        // ------------------------------------------------------------------
        // Util
        // ------------------------------------------------------------------

        /** Modulo selalu positif — dipakai untuk loop/partikel. */
        private fun mod(value: Float, m: Float): Float {
            val r = value % m
            return if (r < 0f) r + m else r
        }

        private fun easeOutCubic(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            val inv = 1f - t
            return 1f - inv * inv * inv
        }

        private fun easeInCubic(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return t * t * t
        }

        private fun easeInOutSine(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            return 0.5f - 0.5f * kotlin.math.cos(Math.PI * t).toFloat()
        }

        private fun easeOutBack(x: Float): Float {
            val t = x.coerceIn(0f, 1f)
            val c1 = 1.70158f
            val c3 = c1 + 1f
            val inv = t - 1f
            return 1f + c3 * inv * inv * inv + c1 * inv * inv
        }
    }
}
