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

    /** Lebar jendela RMS: 2205 sampel @ 44,1 kHz = 50 ms (untuk visualizer). */
    private const val RMS_WINDOW = 2205L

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
            frameDrawer = FrameDrawer(context, spec, spans, totalUs) { t -> audioFeeder.levelAt(t) }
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
            // WAJIB nanodetik: eglPresentationTimeANDROID bersatuan ns. Bug lama
            // mengirim microdetik sehingga seluruh ribuan frame termuat dalam
            // ~60 ms — video tampak BEKU di frame terakhir padahal audio jalan
            // normal penuh ("video diem cuma suara").
            EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, tUs * 1000L)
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

        // Intensitas audio (RMS per 50 ms) untuk visualizer sinkron audio.
        private val rmsWindows = java.util.ArrayList<Float>()
        private var rmsFilled = 0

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
            absorbRms(pendingPcm, pendingOffset, size, samplesFed)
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

        /**
         * Rekam RMS audio per jendela 50 ms (2205 sampel) supaya visualizer
         * bisa mengikuti intensitas bacaan NYATA — bukan animasi acak.
         * Dipanggil pada PCM yang benar-benar dimasukkan ke encoder.
         */
        private fun absorbRms(pcm: ByteArray, offset: Int, size: Int, startSample: Long) {
            val samples = size / (2 * CHANNELS)
            if (samples <= 0) return
            var w = (startSample / RMS_WINDOW).toInt()
            var s = 0
            while (s < samples) {
                val windowEndSample = (w + 1).toLong() * RMS_WINDOW
                val end = min(samples, (windowEndSample - startSample).toInt().coerceAtLeast(s + 1))
                var acc = 0.0
                var n = 0
                var i = offset + s * 2 * CHANNELS
                val stop = offset + end * 2 * CHANNELS
                while (i + 3 < offset + size && i < stop) {
                    val l = ((pcm[i].toInt() and 0xFF) or (pcm[i + 1].toInt() shl 8)).toShort().toInt()
                    val r = ((pcm[i + 2].toInt() and 0xFF) or (pcm[i + 3].toInt() shl 8)).toShort().toInt()
                    val v = ((l + r) / 2f) / 32768f
                    acc += v * v
                    n++
                    i += 2 * CHANNELS
                }
                val rms = if (n > 0) kotlin.math.sqrt(acc / n).toFloat() else 0f
                while (rmsWindows.size <= w) rmsWindows.add(0f)
                rmsWindows[w] = rms
                if (w + 1 > rmsFilled) rmsFilled = w + 1
                s = end
                w++
            }
        }

        /**
         * Intensitas audio (0..1) pada waktu tUs — dipakai FrameDrawer untuk
         * visualizer. Data belum terpakan (belum diberi pakan) dianggap 0.
         */
        fun levelAt(tUs: Long): Float {
            if (rmsFilled <= 0) return 0f
            val samplePos = tUs * SAMPLE_RATE / 1_000_000L
            val w = (samplePos / RMS_WINDOW).toInt()
            if (w > rmsFilled) return 0f
            val a = rmsWindows[w.coerceIn(0, rmsFilled - 1)]
            val b = rmsWindows[(w + 1).coerceIn(0, rmsFilled - 1)]
            val v = (a * 0.7f + b * 0.3f).coerceIn(0f, 1f)
            return kotlin.math.sqrt(v.toDouble()).toFloat() // persepsi terang.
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
     * Penggambar frame video lirik versi "rekaman layar Mode Lirik".
     *
     * Tampilan video MENIRU 1:1 fitur lirik di aplikasi (permintaan pengguna):
     * header judul surah + qari, daftar ayat yang bergulir otomatis ayat demi
     * ayat mengikuti audio (ayat aktif besar & terang, lainnya redup, terjemahan
     * + label ayat di bawah ayat aktif), lalu panel pemutar bawah: visualizer
     * yang mengikuti intensitas audio nyata (RMS dari PCM), slider progres,
     * waktu, dan tombol putar/jeda/prev/next.
     *
     * Latar tetap hidup agar tidak ada frame yang polos: gradien bergerak,
     * pola geometri islami drift, sinar pelan, partikel debu emas, glow yang
     * "bernapas", dan vignette. Watermark "barz-developer" kecil transparan
     * di sudut kiri atas (tidak menutupi lirik).
     */
    private class FrameDrawer(
        context: Context,
        private val spec: LyricVideoSpec,
        private val spans: List<VerseSpan>,
        private val totalUs: Long,
        private val levelProvider: (Long) -> Float
    ) {
        private val amiri: Typeface = ResourcesCompat.getFont(context, R.font.amiri) ?: Typeface.DEFAULT
        private val sans: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        private val contentWidth = WIDTH - 168

        // Rect & path dideklarasikan lebih dulu: dipakai saat membangun lapisan
        // yang di-cache di bawah (urutan inisialisasi properti Kotlin).
        private val rect = RectF()
        private val path = android.graphics.Path()

        // ------------------------------------------------------------------
        // Lapisan yang dirender sekali lalu dipakai ulang tiap frame
        // ------------------------------------------------------------------

        /** Ubin pola bintang segi delapan, digambar seamless. */
        private val patternTile: Bitmap = buildPatternTile()

        // ------------------------------------------------------------------
        // Daftar lirik ala "Mode Lirik" aplikasi — video terlihat seperti
        // rekaman layar: ayat aktif besar & terang, lainnya redup, gulir
        // otomatis halus mengikuti waktu audio.
        // ------------------------------------------------------------------

        private val lyricTop = 330f
        private val lyricBottom = HEIGHT - 700f

        private val LIST_TOP_PADDING = 40
        private val LIST_GAP = 76

        private val lyricItems: List<LyricItem> = buildLyricItems()

        /** Posisi gulir daftar (px) — di-ease halus menuju ayat aktif. */
        private var scrollY = 0f
        private var lastTUs = -1L
        private var visLevel = 0f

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

        // ------------------------------------------------------------------
        // Kuas teks & bentuk
        // ------------------------------------------------------------------

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        /** Label "Ayat N" amber di bawah ayat aktif. */
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            textSize = 38f
            typeface = sans
            letterSpacing = 0.04f
        }

        /** Header judul surah (latin) + nama Arab. */
        private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            textSize = 54f
            typeface = sans
        }
        private val titleSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 150
            textSize = 28f
            typeface = sans
            letterSpacing = 0.06f
        }
        private val titleArabicPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            alpha = 235
            textSize = 58f
            typeface = amiri
            textAlign = Paint.Align.RIGHT
        }

        /** Visualizer bar. */
        private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }

        /** Lingkar tombol putar (amber) + ikon gelap di dalamnya. */
        private val playCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
        private val glyphDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_BG_TOP }

        /** Ikon prev/next (gading, tanpa lingkar). */
        private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 235
        }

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

            // L1: pola geometri islami drift (latar hidup, tidak mengganggu lirik).
            patternMatrix.setTranslate(
                mod(tSec * 9f, patternTile.width.toFloat()),
                -mod(tSec * 6f, patternTile.height.toFloat())
            )
            patternShader.setLocalMatrix(patternMatrix)
            patternPaint.alpha = 34
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), patternPaint)

            // L3: sinar cahaya berputar pelan.
            drawRays(canvas, tSec)

            // L4: glow hangat yang bernapas.
            val breathe = 0.5f + 0.5f * kotlin.math.sin(tSec * 0.55f)
            glowPaint.alpha = (52 + 40 * breathe).toInt().coerceIn(40, 96)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), glowPaint)

            // L5: partikel debu emas.
            drawParticles(canvas, tSec)

            // L6: adegan (intro / lirik bergulir / outro) — watermark dipindah ke
            // chrome agar tetap jelas di atas lapisan panggung.
            val outroStartUs = spans.last().endUs
            when {
                tUs < INTRO_US -> drawIntro(canvas, tUs)
                tUs >= outroStartUs -> drawOutro(canvas, (tUs - outroStartUs).coerceAtLeast(0L))
                else -> drawLyrics(canvas, tUs)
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

        // ------------------------------------------------------------------
        // Adegan lirik: replika Mode Lirik aplikasi (gulir ayat per ayat
        // mengikuti audio — seperti rekaman layar fitur lirik)
        // ------------------------------------------------------------------

        /** Satu baris lirik di daftar: layout Arab kecil/redup + besar/terang. */
        private class LyricItem(
            val span: VerseSpan,
            /** Ayat versi redup kecil — dipakai saat bukan ayat aktif. */
            val small: StaticLayout,
            /** Ayat versi besar & terang — dipakai saat ayat aktif. */
            val big: StaticLayout,
            val translation: StaticLayout?,
            val slotTop: Int,
            val slotHeight: Int
        )

        private fun buildLyricItems(): List<LyricItem> {
            val items = ArrayList<LyricItem>(spans.size)
            var y = LIST_TOP_PADDING
            for (span in spans) {
                val big = buildBigArabic(span.arabic)
                val small = buildSmallArabic(span.arabic)
                val trans = if (span.translation.isNotBlank()) buildTranslationLayout(span.translation) else null
                val labelH = 58
                val h = big.height + labelH + (trans?.height ?: 0)
                items += LyricItem(span, small, big, trans, y, h)
                y += h + LIST_GAP
            }
            return items
        }

        private fun activeSpanIndex(tUs: Long): Int {
            for (i in spans.indices) {
                if (tUs < spans[i].endUs + VERSE_GAP_US || i == spans.lastIndex) return i
            }
            return spans.lastIndex
        }

        private fun maxScroll(): Float =
            (lyricItems.last().slotTop + lyricItems.last().slotHeight - (lyricBottom - lyricTop))
                .coerceAtLeast(0f)

        /** Geser gulir halus (exponential smoothing) menuju ayat aktif. */
        private fun updateScroll(activeIdx: Int, tUs: Long) {
            val dtUs = if (lastTUs < 0L) 0L else (tUs - lastTUs).coerceAtLeast(0L)
            lastTUs = tUs
            val item = lyricItems[activeIdx]
            val focusY = lyricTop + (lyricBottom - lyricTop) * 0.40f
            val target = (item.slotTop + item.big.height * 0.5f - focusY).coerceIn(0f, maxScroll())
            if (dtUs == 0L || tUs < INTRO_US) {
                scrollY = target
                return
            }
            val dtSec = dtUs / 1_000_000f
            val k = 1f - Math.exp((-dtSec / 0.42).toDouble()).toFloat()
            scrollY += (target - scrollY) * k
        }

        private fun drawLyrics(canvas: Canvas, tUs: Long) {
            val activeIdx = activeSpanIndex(tUs)
            updateScroll(activeIdx, tUs)

            canvas.save()
            canvas.clipRect(0f, lyricTop, WIDTH.toFloat(), lyricBottom)
            canvas.translate(0f, -scrollY)
            val x = (WIDTH - contentWidth) / 2f
            val cullTop = scrollY - 500f
            val cullBottom = scrollY + (lyricBottom - lyricTop) + 500f
            for (i in lyricItems.indices) {
                val item = lyricItems[i]
                if (item.slotTop + item.slotHeight < cullTop) continue
                if (item.slotTop > cullBottom) break
                if (i == activeIdx) {
                    // Ayat aktif: pop masuk lembut + label ayat + terjemahan.
                    val entrance = easeOutCubic(((tUs - item.span.startUs) / 480_000f).coerceIn(0f, 1f))
                    val pop = 0.96f + 0.04f * entrance
                    val blockCenterY = item.slotTop + item.big.height / 2f
                    canvas.save()
                    canvas.translate(WIDTH * 0.5f, blockCenterY)
                    canvas.scale(pop, pop)
                    canvas.translate(-WIDTH * 0.5f, -blockCenterY)
                    item.big.drawAt(canvas, x, item.slotTop.toFloat())
                    labelPaint.alpha = (entrance * 255f).toInt().coerceIn(0, 255)
                    canvas.drawText(
                        "Ayat ${item.span.ayah}",
                        x + 6f, (item.slotTop + item.big.height + 44).toFloat(), labelPaint
                    )
                    item.translation?.drawAt(canvas, x, (item.slotTop + item.big.height + 58).toFloat())
                    canvas.restore()
                } else {
                    item.small.drawAt(canvas, x, item.slotTop.toFloat())
                }
            }
            canvas.restore()
        }

        /** Gambar layout pada posisi (x, y). */
        private fun StaticLayout.drawAt(c: Canvas, x: Float, y: Float) {
            c.save()
            c.translate(x, y)
            draw(c)
            c.restore()
        }

        /** Ayat versi redup kecil (46 px, alpha 84) — seperti baris non-aktif di aplikasi. */
        private fun buildSmallArabic(text: String): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = COLOR_IVORY
                alpha = 84
                textSize = 46f
                typeface = amiri
            }
            return StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.42f)
                .setIncludePad(false)
                .build()
        }

        /** Ayat aktif: besar & terang; ukuran turun otomatis agar tak terpotong. */
        private fun buildBigArabic(text: String): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = COLOR_IVORY
                typeface = amiri
            }
            var layout: StaticLayout? = null
            for (size in intArrayOf(98, 90, 82, 74, 66, 58, 50, 44)) {
                paint.textSize = size.toFloat()
                val candidate = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.34f)
                    .setIncludePad(false)
                    .build()
                layout = candidate
                var widest = 0f
                for (i in 0 until candidate.lineCount) widest = maxOf(widest, candidate.getLineMax(i))
                if (widest <= contentWidth && candidate.height <= HEIGHT * 0.24f) break
            }
            return layout!!
        }

        /** Terjemahan ayat aktif — seperti aplikasi saat ayat aktif. */
        private fun buildTranslationLayout(text: String): StaticLayout {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = COLOR_IVORY
                alpha = 196
                typeface = sans
            }
            var layout: StaticLayout? = null
            for (size in intArrayOf(42, 36, 30)) {
                paint.textSize = size.toFloat()
                val candidate = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.32f)
                    .setIncludePad(false)
                    .build()
                layout = candidate
                var widest = 0f
                for (i in 0 until candidate.lineCount) widest = maxOf(widest, candidate.getLineMax(i))
                if (widest <= contentWidth && candidate.height <= HEIGHT * 0.13f) break
            }
            return layout!!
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

            // ---- Panel pemutar ala Mode Lirik: judul, visualizer, slider, waktu, kontrol ----
            val tSec = tUs / 1_000_000f
            val progress = if (totalUs > 0) (tUs.toFloat() / totalUs).coerceIn(0f, 1f) else 0f

            // Judul surah (kiri) + nama Arab (kanan) — seperti header aplikasi.
            canvas.drawText(spec.surahName, 84f, 218f, titlePaint)
            canvas.drawText("Murottal · ${spec.reciterName}", 84f, 264f, titleSubPaint)
            canvas.drawText(spec.surahArabic, WIDTH - 84f, 226f, titleArabicPaint)
            rect.set(84f, 300f, WIDTH - 84f, 302f)
            canvas.drawRoundRect(rect, 1f, 1f, trackPaint)

            // Visualizer: bar mengikuti intensitas audio NYATA (RMS dari PCM).
            val rawLevel = levelProvider(tUs)
            visLevel = max(rawLevel, visLevel * 0.90f)
            val level = visLevel.coerceIn(0f, 1f)
            val barCount = 42
            val barW = 13f
            val barGap = 8f
            val totalW = barCount * (barW + barGap) - barGap
            val startX = (WIDTH - totalW) / 2f
            val baseline = HEIGHT - 535f
            for (i in 0 until barCount) {
                val organic = 0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(tSec * 2.6f + i * 0.83f))
                val h = 6f + 145f * level * organic
                val cx = startX + i * (barW + barGap) + barW / 2f
                barPaint.alpha = (110 + 120 * (h / 151f)).toInt().coerceIn(90, 230)
                rect.set(cx - barW / 2f, baseline - h, cx + barW / 2f, baseline)
                canvas.drawRoundRect(rect, 6f, 6f, barPaint)
            }

            // Slider progres + waktu kiri/kanan (persis seperti aplikasi).
            val barLeft = 84f
            val barRight = WIDTH - 84f
            val barY = HEIGHT - 470f
            rect.set(barLeft, barY, barRight, barY + 10f)
            canvas.drawRoundRect(rect, 5f, 5f, trackPaint)
            val filledW = (barRight - barLeft) * progress
            if (filledW > 4f) {
                rect.set(barLeft, barY, barLeft + filledW, barY + 10f)
                canvas.drawRoundRect(rect, 5f, 5f, progressPaint)
            }
            val head = barLeft + filledW
            glowHeadPaint.alpha = 255
            canvas.drawBitmap(glowHead(), head - 52f, barY - 46f, glowHeadPaint)
            rect.set(head - 12f, barY - 7f, head + 12f, barY + 17f)
            canvas.drawRoundRect(rect, 12f, 12f, progressPaint)

            timePaint.textAlign = Paint.Align.LEFT
            canvas.drawText(formatClock(tUs / 1000), barLeft, barY - 36f, timePaint)
            timePaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(formatClock(totalUs / 1000), barRight, barY - 36f, timePaint)

            // Kontrol transport: prev / putar / next.
            val cy = HEIGHT - 320f
            val playCx = WIDTH * 0.5f
            canvas.drawCircle(playCx, cy, 84f, playCirclePaint)
            rect.set(playCx - 34f, cy - 38f, playCx - 12f, cy + 38f)
            canvas.drawRoundRect(rect, 8f, 8f, glyphDarkPaint)
            rect.set(playCx + 12f, cy - 38f, playCx + 34f, cy + 38f)
            canvas.drawRoundRect(rect, 8f, 8f, glyphDarkPaint)
            drawSkipIcon(canvas, playCx - 250f, cy, forward = false)
            drawSkipIcon(canvas, playCx + 250f, cy, forward = true)

            canvas.drawText(
                "Dibuat dengan $BRAND_TEXT · Video Lirik Murottal",
                WIDTH * 0.5f, HEIGHT - 150f, creditPaint
            )
        }

        /** Ikon lompat ayat (prev/next): segitiga + garis, seperti pemutar musik. */
        private fun drawSkipIcon(canvas: Canvas, cx: Float, cy: Float, forward: Boolean) {
            val dir = if (forward) 1f else -1f
            path.reset()
            path.moveTo(cx + dir * 30f, cy)
            path.lineTo(cx - dir * 22f, cy - 30f)
            path.lineTo(cx - dir * 22f, cy + 30f)
            path.close()
            canvas.drawPath(path, glyphPaint)
            if (forward) {
                rect.set(cx + 24f, cy - 30f, cx + 30f, cy + 30f)
            } else {
                rect.set(cx - 30f, cy - 30f, cx - 24f, cy + 30f)
            }
            canvas.drawRoundRect(rect, 3f, 3f, glyphPaint)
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
