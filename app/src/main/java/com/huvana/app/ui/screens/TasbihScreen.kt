package com.huvana.app.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.data.AppPreferences
import com.huvana.app.R
import com.huvana.app.data.TasbihSoundPlayer
import com.huvana.app.ui.components.GlassCard
import com.huvana.app.ui.components.GlassPill
import com.huvana.app.ui.components.LiquidGlass
import com.huvana.app.ui.theme.ArabicFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class TasbihDhikr(
    val id: String,
    val arabic: String,
    val latin: String,
    val meaning: String
)

// Dzikir lazim yang diajarkan dalam sunah — lafaz baku, bukan buatan AI.
private val tasbihDhikrs = listOf(
    TasbihDhikr("subhanallah", "سُبْحَانَ اللّٰهِ", "Subhanallah", "Mahasuci Allah"),
    TasbihDhikr("alhamdulillah", "اَلْحَمْدُ لِلّٰهِ", "Alhamdulillah", "Segala puji bagi Allah"),
    TasbihDhikr("allahuakbar", "اَللّٰهُ أَكْبَرُ", "Allahu Akbar", "Allah Mahabesar"),
    TasbihDhikr("astaghfirullah", "أَسْتَغْفِرُ اللّٰهَ", "Astaghfirullah", "Aku memohon ampun kepada Allah"),
    TasbihDhikr("lailahaillallah", "لَا إِلٰهَ إِلَّا اللّٰهُ", "Laa ilaaha illallah", "Tiada tuhan selain Allah")
)

@Composable
fun TasbihScreen(
    prefs: AppPreferences,
    onBack: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val dhikr = tasbihDhikrs.firstOrNull { it.id == prefs.tasbihDhikrId } ?: tasbihDhikrs.first()
    val count = prefs.tasbihCount
    val target = prefs.tasbihTarget
    val progress = if (target > 0) (count.toFloat() / target.toFloat()).coerceIn(0f, 1f) else 0f
    var pulse by remember { mutableStateOf(false) }
    val ringScale by animateFloatAsState(
        targetValue = if (pulse) 1.05f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = 900f),
        label = "tasbihPulse"
    )

    val pickSound = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            TasbihSoundPlayer.setCustomSound(context, uri)
            prefs.updateTasbihSound("custom")
            TasbihSoundPlayer.play(context, "custom")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 130.dp)
    ) {
        item(key = "topbar") {
            FeatureTopBar("Tasbih Digital", "Hitung dzikirmu dengan tenang", onBack)
        }

        item(key = "dhikr_selector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                tasbihDhikrs.forEach { item ->
                    LiquidGlass(
                        modifier = Modifier.width(150.dp),
                        radius = 20.dp,
                        tint = if (item.id == dhikr.id) 0.34f else 0.08f,
                        onClick = { prefs.updateTasbihDhikr(item.id) }
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = item.arabic,
                                fontSize = 21.sp,
                                fontFamily = ArabicFontFamily,
                                textAlign = TextAlign.Center,
                                color = if (item.id == dhikr.id) colors.primary else colors.onBackground
                            )
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = item.latin,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onBackground
                            )
                            Text(
                                text = item.meaning,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        item(key = "counter") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 22.dp, bottom = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(250.dp)
                        .scale(ringScale),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = Stroke(width = 15.dp.toPx(), cap = StrokeCap.Round)
                        drawArc(
                            color = colors.outlineVariant.copy(alpha = 0.55f),
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            style = stroke
                        )
                        if (progress > 0f) {
                            drawArc(
                                color = colors.primary,
                                startAngle = -90f,
                                sweepAngle = 360f * progress,
                                useCenter = false,
                                style = stroke
                            )
                        }
                    }
                    LiquidGlass(
                        modifier = Modifier.size(208.dp),
                        radius = 104.dp,
                        tint = 0.16f,
                        onClick = {
                            if (prefs.tasbihVibrate) {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            TasbihSoundPlayer.play(context, prefs.tasbihSound)
                            prefs.bumpTasbih()
                            pulse = true
                            scope.launch {
                                delay(110)
                                pulse = false
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(colors.onBackground.copy(alpha = 0.05f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = count.toString(),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = colors.onBackground
                                )
                                Text(
                                    text = "dari $target",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.onSurfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "KETUK UNTUK MENGHITUNG",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.4.sp,
                                    color = colors.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "dhikr_label") {
            Box(Modifier.fillMaxWidth().padding(top = 2.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = dhikr.arabic,
                        fontSize = 34.sp,
                        fontFamily = ArabicFontFamily,
                        color = colors.onBackground
                    )
                    Text(
                        text = "${dhikr.latin} — ${dhikr.meaning}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "target") {
            GlassCard(modifier = Modifier.padding(top = 18.dp), contentPadding = PaddingValues(16.dp)) {
                Text(
                    text = "TARGET SATU PUTARAN",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = colors.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(33, 99, 100, 1000).forEach { t ->
                        GlassPill(
                            text = t.toString(),
                            selected = t == target,
                            onClick = { prefs.updateTasbihTarget(t) }
                        )
                    }
                }
            }
        }

        item(key = "sound") {
            GlassCard(modifier = Modifier.padding(top = 12.dp), contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "SUARA & GETARAN SAAT MENGHITUNG",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = TasbihSoundPlayer.labelOf(prefs.tasbihSound),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.primary
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TasbihSoundPlayer.options.forEach { option ->
                        val selected = prefs.tasbihSound == option.key
                        val enabled = option.key != "custom" ||
                            TasbihSoundPlayer.hasCustomSound(context)
                        LiquidGlass(
                            modifier = Modifier
                                .width(96.dp)
                                .padding(0.dp),
                            radius = 16.dp,
                            tint = if (selected) 0.34f else 0.08f,
                            onClick = {
                                if (option.key == "custom") {
                                    pickSound.launch(arrayOf("audio/*"))
                                } else {
                                    prefs.updateTasbihSound(option.key)
                                    TasbihSoundPlayer.play(context, option.key)
                                }
                            }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 11.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        !enabled -> colors.onSurfaceVariant.copy(alpha = 0.45f)
                                        selected -> colors.primary
                                        else -> colors.onBackground
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                selected -> colors.primary
                                                else -> colors.outlineVariant
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (prefs.tasbihSound == "custom")
                            "Suara sendiri aktif — ketuk \"Suara sendiri\" untuk ganti file"
                        else "Ketuk suara untuk dengar contohnya",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = { prefs.updateTasbihVibrate(!prefs.tasbihVibrate) }) {
                        Icon(
                            painterResource(if (prefs.tasbihVibrate) R.drawable.ic_check else R.drawable.ic_close),
                            if (prefs.tasbihVibrate) "Getar aktif" else "Getar mati",
                            Modifier.size(15.dp),
                            tint = if (prefs.tasbihVibrate) colors.primary else colors.onSurfaceVariant
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Getar",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (prefs.tasbihVibrate) colors.primary else colors.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "stats") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = "TOTAL DZIKIR",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = prefs.tasbihTotal.toString(),
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground
                    )
                    Text(
                        text = "sepanjang waktu",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                GlassCard(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = "SEDANG BERJALAN",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.1.sp,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "$count / $target",
                        style = MaterialTheme.typography.headlineLarge,
                        color = colors.onBackground
                    )
                    Text(
                        text = "tercapai otomatis diulang",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }

        item(key = "reset") {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                TextButton(onClick = { prefs.resetTasbih() }) {
                    Text(
                        text = "Ulang dari nol",
                        color = colors.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
