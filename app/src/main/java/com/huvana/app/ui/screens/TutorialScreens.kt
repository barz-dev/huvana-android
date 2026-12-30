package com.huvana.app.ui.screens

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.huvana.app.ui.theme.ArabicFontFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// ------------------------------------------------------------ MODEL + LOAD --

private data class TutorialSubStep(
    val title: String,
    val arabic: String?,
    val latin: String?,
    val text: String?,
    val audio: String?
)

private data class TutorialStep(
    val n: Int,
    val title: String,
    val arabic: String?,
    val latin: String?,
    val text: String?,
    val image: String?,
    val tip: String?,
    val subs: List<TutorialSubStep>
)

private data class TutorialGuide(
    val id: String,
    val title: String,
    val subtitle: String,
    val hero: String?,
    val intro: String,
    val source: String,
    val note: String,
    val steps: List<TutorialStep>
)

private fun parseGuide(context: android.content.Context, id: String): TutorialGuide? =
    runCatching {
        val json = context.assets.open("content/tutorial_$id.json")
            .bufferedReader().use { it.readText() }
        val o = JSONObject(json)
        fun step(js: JSONObject): TutorialStep = TutorialStep(
            n = js.optInt("n", 0),
            title = js.getString("title"),
            arabic = js.optString("arabic", null),
            latin = js.optString("latin", null),
            text = js.optString("text", null),
            image = js.optString("image", null),
            tip = js.optString("tip", null),
            subs = js.optJSONArray("steps")?.let { arr ->
                (0 until arr.length()).map { i ->
                    val s = arr.getJSONObject(i)
                    TutorialSubStep(
                        title = s.optString("title", ""),
                        arabic = s.optString("arabic", null),
                        latin = s.optString("latin", null),
                        text = s.optString("text", null),
                        audio = s.optString("audio", null)
                    )
                }
            } ?: emptyList()
        )
        TutorialGuide(
            id = o.getString("id"),
            title = o.getString("title"),
            subtitle = o.optString("subtitle", ""),
            hero = o.optString("hero", null),
            intro = o.optString("intro", ""),
            source = o.optString("source", ""),
            note = o.optString("note", ""),
            steps = o.getJSONArray("steps").let { arr ->
                (0 until arr.length()).map { i -> step(arr.getJSONObject(i)) }
            }
        )
    }.getOrNull()

// ---------------------------------------------------------------- SCREEN --

/** Panduan bergambar (wudhu / shalat): foto bisa di-zoom, bacaan bisa didengar. */
@Composable
fun TutorialGuideScreen(guideId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val guide = remember(guideId) { parseGuide(context, guideId) }
    var zoomImage by remember { mutableStateOf<String?>(null) }
    var playingAudio by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopAudio() {
        player?.runCatching { if (isPlaying) stop(); release() }
        player = null
        playingAudio = null
    }

    fun playAudio(name: String) {
        if (playingAudio == name) {
            stopAudio()
            return
        }
        stopAudio()
        runCatching {
            val resId = context.resources.getIdentifier(name, "raw", context.packageName)
            if (resId != 0) {
                val mp = MediaPlayer.create(context, resId)
                if (mp != null) {
                    player = mp
                    playingAudio = name
                    mp.setOnCompletionListener {
                        it.release()
                        player = null
                        playingAudio = null
                    }
                    mp.start()
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            player?.runCatching { if (isPlaying) stop(); release() }
            player = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FeatureTopBar(
            title = guide?.title ?: "Panduan",
            subtitle = guide?.subtitle ?: "",
            onBack = {
                stopAudio()
                onBack()
            }
        )

        if (guide == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    "Materi belum tersedia.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = colors.onSurfaceVariant
                )
            }
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp, 12.dp, 16.dp, 132.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            guide.hero?.let { hero ->
                item {
                    TutorialImage(
                        assetPath = hero,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { zoomImage = hero },
                        contentScale = ContentScale.Crop
                    )
                }
            }
            item {
                Text(
                    guide.intro,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant
                )
            }
            items(guide.steps.size) { idx ->
                val step = guide.steps[idx]
                TutorialStepCard(
                    step = step,
                    playingAudio = playingAudio,
                    onPlay = ::playAudio,
                    onZoom = { zoomImage = it }
                )
            }
            if (guide.note.isNotBlank()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceVariant.copy(alpha = 0.5f)
                    ) {
                        Text(
                            guide.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
        }
    }

    zoomImage?.let { path ->
        ZoomableImageDialog(path = path, onClose = { zoomImage = null })
    }
}

@Composable
private fun TutorialStepCard(
    step: TutorialStep,
    playingAudio: String?,
    onPlay: (String) -> Unit,
    onZoom: (String) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .background(colors.primary.copy(alpha = 0.16f), CircleShape)
                ) {
                    Text(
                        "${step.n}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    step.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
            }

            step.text?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurface)
            }

            step.image?.let { img ->
                Spacer(Modifier.height(10.dp))
                TutorialImage(
                    assetPath = img,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onZoom(img) }
                )
                Text(
                    "Ketuk gambar untuk memperbesar",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    textAlign = TextAlign.Center
                )
            }

            step.arabic?.let {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.primary.copy(alpha = 0.07f)
                ) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            it,
                            fontSize = 26.sp,
                            fontFamily = ArabicFontFamily,
                            lineHeight = 44.sp,
                            color = colors.onSurface,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth()
                        )
                        step.latin?.let { lat ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                lat,
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                color = colors.primary
                            )
                        }
                    }
                }
            }

            if (step.subs.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                step.subs.forEach { sub ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    sub.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                sub.audio?.let { name ->
                                    Surface(
                                        onClick = { onPlay(name) },
                                        shape = RoundedCornerShape(11.dp),
                                        color = colors.primary.copy(
                                            alpha = if (playingAudio == name) 0.35f else 0.16f
                                        )
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                painter = androidx.compose.ui.res.painterResource(
                                                    if (playingAudio == name) com.huvana.app.R.drawable.ic_close
                                                    else com.huvana.app.R.drawable.ic_play
                                                ),
                                                contentDescription = if (playingAudio == name) "Berhenti" else "Dengarkan",
                                                tint = colors.primary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                            Spacer(Modifier.width(5.dp))
                                            Text(
                                                if (playingAudio == name) "Stop" else "Dengar",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.primary
                                            )
                                        }
                                    }
                                }
                            }
                            sub.arabic?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    it,
                                    fontSize = 24.sp,
                                    fontFamily = ArabicFontFamily,
                                    lineHeight = 40.sp,
                                    color = colors.onSurface,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            sub.latin?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                                    color = colors.primary
                                )
                            }
                            sub.text?.let {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            step.tip?.let {
                Spacer(Modifier.height(8.dp))
                Text(
                    "• $it",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.primary
                )
            }
        }
    }
}

// ------------------------------------------------------------ IMAGE TOOLS --

@Composable
private fun TutorialImage(
    assetPath: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.FillWidth
) {
    val context = LocalContext.current
    var bitmap by remember(assetPath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(assetPath) {
        val bmp = runCatching {
            context.assets.open(assetPath).use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
        bitmap = bmp
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                "Memuat gambar…",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Penampil layar penuh: cubit untuk memperbesar sampai 6x, geser untuk pindah. */
@Composable
private fun ZoomableImageDialog(path: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var bitmap by remember(path) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(path) {
        bitmap = runCatching {
            context.assets.open(path).use { BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }

    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xF010140F))
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1.2f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                    }, onTap = { onClose() })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                }
        ) {
            val bmp = bitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer(
                            scaleX = scale,
                            scaleY = scale,
                            translationX = offset.x,
                            translationY = offset.y
                        )
                )
            } else {
                Text(
                    "Memuat gambar…",
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            Surface(
                onClick = onClose,
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 40.dp, end = 18.dp)
            ) {
                Icon(
                    painter = androidx.compose.ui.res.painterResource(com.huvana.app.R.drawable.ic_close),
                    contentDescription = "Tutup",
                    tint = Color.White,
                    modifier = Modifier.padding(12.dp).size(22.dp)
                )
            }
            Text(
                "Cubit untuk memperbesar · ketuk untuk menutup",
                color = Color.White.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 34.dp)
            )
        }
    }
}
