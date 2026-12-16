package com.huvana.app.data.lyric

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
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
 * Alur: pastikan audio tiap ayat tersedia -> ukur durasi tiap ayat -> susun
 * timeline -> render tiap frame (teks Arab + terjemahan + watermark) -> feed
 * encoder video & audio -> MediaMuxer menulis MP4.
 *
 * Watermark wajib: tulisan "Huvana" kecil di sudut atas kanan dan teks
 * transparan "barz-developer" di tengah layar.
 */
object LyricVideoRenderer {

    const val WIDTH = 1080
    const val HEIGHT = 1920

    private const val COLOR_BG_TOP = 0xFF0E0C09.toInt()
    private const val COLOR_BG_BOTTOM = 0xFF1A160F.toInt()
    private const val COLOR_AMBER = 0xFFE3A455.toInt()
    private const val COLOR_IVORY = 0xFFF2E9DC.toInt()

    private const val VERSE_GAP_US = 350_000L
    private const val WATERMARK_TEXT = "barz-developer"
    private const val BRAND_TEXT = "Huvana"
    private const val SAMPLE_RATE = 44_100
    private const val CHANNELS = 2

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

        // 3. Ukur durasi tiap ayat dan susun timeline.
        onProgress(0.30f, "Mengukur durasi ayat…")
        val spans = ArrayList<VerseSpan>(files.size)
        var cursorUs = 500_000L // lead-in singkat sebelum ayat pertama.
        files.forEachIndexed { index, file ->
            ensureNotCanceled(isCanceled)
            val durUs = measureDurationUs(file)
            val ayah = ayahRange.first + index
            val ayahData = detail.ayahs.getOrNull(ayah - 1)
            spans += VerseSpan(
                ayah = ayah,
                arabic = ayahData?.arabic.orEmpty(),
                translation = ayahData?.translation.orEmpty(),
                startUs = cursorUs,
                audioUs = durUs
            )
            cursorUs += durUs + VERSE_GAP_US
        }
        if (spans.isEmpty()) throw LyricVideoRenderException("Tidak ada ayat untuk diproses.")
        val totalUs = spans.last().endUs + 1_200_000L
        val totalSeconds = totalUs / 1_000_000.0

        // 4. Parameter keluaran adaptif.
        val fps = when {
            totalSeconds <= 90 -> 30
            totalSeconds <= 600 -> 24
            totalSeconds <= 1_800 -> 15
            else -> 10
        }
        val bitrate = when {
            totalSeconds <= 60 -> 8_000_000
            totalSeconds <= 300 -> 5_000_000
            totalSeconds <= 900 -> 3_500_000
            else -> 2_500_000
        }

        // 5. Encode.
        onProgress(0.36f, "Menyiapkan encoder…")
        encode(
            context = appContext,
            spec = spec,
            spans = spans,
            files = files,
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

    // ---------------------------------------------------------------------
    // Encoding
    // ---------------------------------------------------------------------

    private fun encode(
        context: Context,
        spec: LyricVideoSpec,
        spans: List<VerseSpan>,
        files: List<File>,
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

        try {
            // Jalur input Surface (standar industri untuk MediaCodec encoder):
            // setiap frame digambar via OpenGL ke surface encoder sehingga isi dan
            // warna frame selalu tepat. Jalur lama (buffer byte + konversi YUV)
            // mengirim frame tanpa data (size 0) di sebagian perangkat sehingga
            // video jadi tampil hitam padahal audio normal.
            videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            inputSurface = videoEncoder.createInputSurface()
            videoEncoder.start()

            audioFeeder = AudioFeeder(files, spans, totalUs).also { it.start(audioEncoder) }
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
                    val fraction = 0.38f + 0.58f * (frameIndex.toFloat() / frameCount)
                    val remaining = (frameCount - frameIndex) * frameDurationUs
                    onProgress(fraction.coerceAtMost(0.96f), "Membuat video… ${formatClock(remaining)} tersisa")
                }
                frameIndex++
            }

            onProgress(0.97f, "Menyelesaikan video…")
            audioFeeder.finishAndDrain(muxer, audioTrack, info)
            // Dengan input Surface, EOS dilaporkan lewat stream, bukan antrean buffer.
            videoEncoder.signalEndOfInputStream()
            var attempts = 0
            while (attempts++ < 400) {
                if (drainEncoder(videoEncoder, muxer, videoTrack, info, expectEos = true)) break
            }
        } finally {
            runCatching { glCanvas?.release() }
            runCatching { audioFeeder?.release() }
            runCatching { videoEncoder.stop(); videoEncoder.release() }
            runCatching { audioEncoder.stop(); audioEncoder.release() }
            runCatching { inputSurface?.release() }
            runCatching { if (muxerStarted) muxer?.stop() }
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
    // Audio: decode mp3 per ayat -> resample 44,1 kHz stereo -> AAC encoder
    // ---------------------------------------------------------------------

    private class AudioFeeder(
        private val files: List<File>,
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
        private var samplesFed = 0L
        private var tailSilenceFed = 0L

        private var extractor: MediaExtractor? = null
        private var decoder: MediaCodec? = null
        private var decoderEosSeen = false
        private var verseIndex = 0
        private var verseSamplesTarget = 0L
        private var verseSamplesFed = 0L
        private var pendingPcm: ByteArray = ByteArray(0)
        private var pendingOffset = 0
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

        fun awaitFormatChanged(): MediaFormat {
            formatChanged?.let { return it }
            val encoder = encoder ?: error("Encoder audio belum siap")
            while (true) {
                val index = encoder.dequeueOutputBuffer(writeInfo, 10_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    formatChanged = encoder.outputFormat
                    return formatChanged!!
                } else if (index >= 0) {
                    encoder.releaseOutputBuffer(index, false)
                }
            }
        }

        private fun currentPtsUs(): Long = samplesFed * 1_000_000L / SAMPLE_RATE

        /** Encode audio hingga mencapai pts target. */
        fun step(targetPtsUs: Long) {
            if (!started || finished) return
            while (currentPtsUs() < targetPtsUs) {
                if (!feedNextChunk()) return
                drain()
            }
        }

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
            closeDecoder()
            decoderEosSeen = false
            verseIndex++
            verseSamplesTarget = 0L
            verseSamplesFed = 0L
        }

        /** Siapkan potongan PCM berikutnya; false bila seluruh audio habis. */
        private fun fillNextPcm(): Boolean {
            while (true) {
                // Ekor video: keheningan hingga totalUs agar durasi audio pas.
                if (verseIndex >= spans.size) {
                    val totalSamples = totalUs * SAMPLE_RATE / 1_000_000L
                    val remaining = totalSamples - samplesFed - tailSilenceFed
                    if (remaining <= 0) return false
                    val fill = min(remaining, 4_400L)
                    tailSilenceFed += fill
                    pendingPcm = ByteArray((fill * 2 * CHANNELS).toInt())
                    pendingOffset = 0
                    return true
                }

                if (decoder == null && !decoderEosSeen) {
                    openVerse(verseIndex)
                }

                // Kekurangan slot diisi keheningan, lalu lanjut ayat berikutnya.
                if (decoder == null && verseSamplesFed < verseSamplesTarget) {
                    val fill = min(verseSamplesTarget - verseSamplesFed, 4_400L)
                    verseSamplesFed += fill
                    pendingPcm = ByteArray((fill * 2 * CHANNELS).toInt())
                    pendingOffset = 0
                    return true
                }
                if (decoder == null && verseSamplesFed >= verseSamplesTarget) {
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
                if (chunk.isEmpty()) {
                    continue
                }
                val samples = chunk.size / (2 * CHANNELS)
                val remaining = verseSamplesTarget - verseSamplesFed
                if (remaining <= 0) {
                    // Audio lebih panjang dari slot: potong sisa ayat ini.
                    closeDecoder()
                    decoderEosSeen = true
                    verseSamplesFed = verseSamplesTarget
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
        }

        private fun openVerse(index: Int) {
            val span = spans[index]
            verseSamplesTarget = span.audioUs * SAMPLE_RATE / 1_000_000L
            verseSamplesFed = 0L
            try {
                val extractor = MediaExtractor()
                extractor.setDataSource(files[index].absolutePath)
                var trackIndex = -1
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                        trackIndex = i
                        break
                    }
                }
                if (trackIndex < 0) {
                    extractor.release()
                    decoderEosSeen = true
                    return
                }
                extractor.selectTrack(trackIndex)
                val format = extractor.getTrackFormat(trackIndex)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: "audio/mpeg"
                val decoder = MediaCodec.createDecoderByType(mime)
                decoder.configure(format, null, null, 0)
                decoder.start()
                this.extractor = extractor
                this.decoder = decoder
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

        private fun closeDecoder() {
            runCatching { decoder?.stop(); decoder?.release() }
            runCatching { extractor?.release() }
            decoder = null
            extractor = null
        }

        private fun queueEos() {
            if (eosQueued) return
            val encoder = encoder ?: return
            var attempts = 0
            while (attempts++ < 100) {
                val inputIndex = encoder.dequeueInputBuffer(10_000)
                if (inputIndex >= 0) {
                    encoder.queueInputBuffer(
                        inputIndex, 0, 0, samplesFed * 1_000_000L / SAMPLE_RATE,
                        MediaCodec.BUFFER_FLAG_END_OF_STREAM
                    )
                    eosQueued = true
                    return
                }
            }
        }

        /** Drain output audio dan tulis sampelnya ke muxer. */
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

        fun finishAndDrain(muxer: MediaMuxer, track: Int, info: MediaCodec.BufferInfo) {
            while (!finished) {
                if (!feedNextChunk()) break
            }
            queueEos()
            var attempts = 0
            while (attempts++ < 600) {
                val index = encoder?.dequeueOutputBuffer(info, 10_000) ?: return
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> Unit
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> Unit
                    index >= 0 -> {
                        if (info.size > 0 && track >= 0) {
                            val buffer = encoder?.getOutputBuffer(index)
                            if (buffer != null) muxer.writeSampleData(track, buffer, info)
                        }
                        encoder?.releaseOutputBuffer(index, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                    else -> return
                }
            }
        }

        fun release() {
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

    private class FrameDrawer(
        context: Context,
        private val spec: LyricVideoSpec,
        private val spans: List<VerseSpan>,
        private val totalUs: Long
    ) {
        private val amiri: Typeface = ResourcesCompat.getFont(context, R.font.amiri) ?: Typeface.DEFAULT
        private val sans: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)

        private val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, HEIGHT.toFloat(),
                COLOR_BG_TOP, COLOR_BG_BOTTOM,
                Shader.TileMode.CLAMP
            )
        }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                WIDTH * 0.5f, HEIGHT * 0.44f, WIDTH * 0.8f,
                (COLOR_AMBER and 0x00FFFFFF) or 0x26000000,
                (COLOR_AMBER and 0x00FFFFFF) or 0x00000000,
                Shader.TileMode.CLAMP
            )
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
        private val watermarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 46
            textSize = 48f
            typeface = sans
            letterSpacing = 0.24f
            textAlign = Paint.Align.CENTER
        }
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (COLOR_AMBER and 0x00FFFFFF) or 0x32000000
        }
        private val pillTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_AMBER
            textSize = 34f
            typeface = sans
            textAlign = Paint.Align.CENTER
        }
        private val surahPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 175
            textSize = 30f
            typeface = sans
            textAlign = Paint.Align.CENTER
        }
        private val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 215
            textSize = 30f
            typeface = sans
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.05f
        }
        private val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 150
            textSize = 27f
            typeface = sans
            textAlign = Paint.Align.CENTER
        }
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_IVORY
            alpha = 42
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_AMBER }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val rect = RectF()

        private var art: VerseArt? = null
        private val contentWidth = WIDTH - 2 * 72

        fun draw(tUs: Long, bitmap: Bitmap, canvas: Canvas) {
            canvas.drawColor(COLOR_BG_TOP)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bgPaint)
            canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), glowPaint)

            // Watermark tengah: digambar lebih dulu supaya teks ayat di atasnya.
            canvas.drawText(WATERMARK_TEXT, WIDTH / 2f, HEIGHT * 0.5f, watermarkPaint)

            // Brand kecil di sudut atas kanan.
            canvas.drawText(BRAND_TEXT, WIDTH - 46f, 110f, brandPaint)
            canvas.drawCircle(
                WIDTH - 46f - brandPaint.measureText(BRAND_TEXT) - 26f, 99f, 9f, brandDotPaint
            )

            val span = spanAt(tUs)
            val localUs = (tUs - span.startUs).coerceAtLeast(0L)
            val fadeIn = (localUs / 450_000.0).coerceIn(0.0, 1.0)
            val alpha = (fadeIn * 255).toInt()

            // Chip nomor ayat di tengah atas.
            val ayahLabel = "${span.ayah} / ${spans.last().ayah}"
            val labelWidth = pillTextPaint.measureText(ayahLabel)
            val pillWidth = labelWidth + 96f
            val pillTop = 152f
            rect.set(
                (WIDTH - pillWidth) / 2f, pillTop,
                (WIDTH + pillWidth) / 2f, pillTop + 64f
            )
            canvas.drawRoundRect(rect, 32f, 32f, pillPaint)
            canvas.drawText(ayahLabel, WIDTH / 2f, pillTop + 45f, pillTextPaint)
            canvas.drawText(
                "${spec.surahName} · ${spec.reciterName}",
                WIDTH / 2f, pillTop + 104f, surahPaint
            )

            val verseArt = ensureArt(span)
            val arabicX = (WIDTH - verseArt.arabic.width) / 2f
            val arabicCenterY = HEIGHT * 0.40f
            val arabicY = arabicCenterY - verseArt.arabic.height / 2f
            bitmapPaint.alpha = alpha
            canvas.drawBitmap(verseArt.arabic, arabicX, arabicY, bitmapPaint)

            val translationY = (arabicY + verseArt.arabic.height + 58f)
                .coerceAtMost(HEIGHT * 0.84f - verseArt.translation.height)
            bitmapPaint.alpha = (alpha * 0.9).toInt().coerceAtMost(255)
            canvas.drawBitmap(verseArt.translation, (WIDTH - verseArt.translation.width) / 2f, translationY, bitmapPaint)

            // Progres di bagian bawah.
            val progress = if (totalUs > 0) (tUs.toDouble() / totalUs).coerceIn(0.0, 1.0) else 0.0
            val barLeft = 84f
            val barRight = WIDTH - 84f
            val barY = HEIGHT - 152f
            rect.set(barLeft, barY, barRight, barY + 10f)
            canvas.drawRoundRect(rect, 5f, 5f, trackPaint)
            rect.set(barLeft, barY, barLeft + (barRight - barLeft) * progress.toFloat(), barY + 10f)
            canvas.drawRoundRect(rect, 5f, 5f, progressPaint)
            canvas.drawText(
                "${formatClock(tUs / 1000)}  /  ${formatClock(totalUs / 1000)}",
                WIDTH / 2f, barY - 42f, timePaint
            )
            canvas.drawText(
                "Dibuat dengan $BRAND_TEXT · Video Lirik Murottal",
                WIDTH / 2f, barY + 66f, creditPaint
            )
        }

        private fun spanAt(tUs: Long): VerseSpan {
            if (tUs <= spans.first().startUs) return spans.first()
            for (i in spans.indices) {
                if (tUs < spans[i].endUs + VERSE_GAP_US) return spans[i]
            }
            return spans.last()
        }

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

        private fun renderArabic(text: String): Bitmap {
            val maxHeight = (HEIGHT * 0.34f).toInt()
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
                color = COLOR_IVORY
                typeface = amiri
                textAlign = Paint.Align.CENTER
            }
            var chosen: StaticLayout? = null
            for (size in intArrayOf(124, 112, 100, 90, 80, 70, 60, 52, 44)) {
                paint.textSize = size.toFloat()
                val candidate = StaticLayout.Builder
                    .obtain(text, 0, text.length, paint, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setLineSpacing(0f, 1.32f)
                    .setIncludePad(false)
                    .build()
                if (candidate.height <= maxHeight || size == 34) {
                    chosen = candidate
                    break
                }
            }
            val layout = chosen!!
            val bm = Bitmap.createBitmap(contentWidth, layout.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            val c = Canvas(bm)
            c.translate(0f, 0f)
            layout.draw(c)
            return bm
        }

        private fun renderTranslation(text: String): Bitmap {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_IVORY
                typeface = sans
                textAlign = Paint.Align.CENTER
                textSize = 46f
            }
            val layout = StaticLayout.Builder
                .obtain(text, 0, text.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.34f)
                .setIncludePad(false)
                .build()
            val height = layout.height.coerceAtLeast(1)
            val bm = Bitmap.createBitmap(contentWidth, height, Bitmap.Config.ARGB_8888)
            layout.draw(Canvas(bm))
            return bm
        }
    }
}
