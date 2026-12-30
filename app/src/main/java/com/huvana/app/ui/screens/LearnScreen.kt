package com.huvana.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.data.FiqhCategory
import com.huvana.app.data.LearnRepository
import com.huvana.app.data.ProphetStory
import com.huvana.app.ui.theme.ArabicFontFamily

private enum class LearnTab(val label: String) {
    FIQIH("Fiqih"),
    IQRA("Iqra"),
    HADIS("Hadis"),
    KISAH("Kisah Nabi")
}

/** Hub Belajar: panduan fiqih, belajar Iqra, hadis Arbain, dan kisah para nabi. */
@Composable
fun LearnScreen(
    onBack: () -> Unit,
    onOpenHadith: () -> Unit,
    onOpenTajweed: () -> Unit,
    onOpenTutorial: (String) -> Unit
) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    var tab by rememberSaveable { mutableStateOf(LearnTab.FIQIH) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        FeatureTopBar(
            title = "Belajar",
            subtitle = "Fiqih · Iqra · Hadis · Kisah Nabi",
            onBack = onBack
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LearnTab.entries.forEach { item ->
                FilterChip(
                    selected = tab == item,
                    onClick = { tab = item },
                    label = { Text(item.label, style = MaterialTheme.typography.labelLarge) },
                    shape = RoundedCornerShape(50)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        when (tab) {
            LearnTab.FIQIH -> FiqihSection(onOpenTutorial)
            LearnTab.IQRA -> IqraTab(onOpenTajweed)
            LearnTab.HADIS -> HadisTab(onOpenHadith)
            LearnTab.KISAH -> StoriesTab()
        }
    }
}

// ------------------------------------------------------------------ FIKIH --

@Composable
private fun FiqihSection(onOpenTutorial: (String) -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val categories = remember { LearnRepository.fiqh(context) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 132.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text(
                "Panduan ibadah langkah demi langkah — wudu, shalat, puasa, zakat, haji, hingga jenazah.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            TutorialEntryCard(
                title = "Panduan Wudhu Bergambar",
                desc = "9 langkah bersuci — foto bisa diperbesar",
                emojiPath = "tutorials/wudhu_hero.webp",
                onClick = { onOpenTutorial("wudhu") }
            )
        }
        item {
            TutorialEntryCard(
                title = "Panduan Shalat Bergambar",
                desc = "Gerakan + bacaan yang bisa didengar",
                emojiPath = "tutorials/shalat_langkah.webp",
                onClick = { onOpenTutorial("shalat") }
            )
        }
        items(categories, key = { it.id }) { category ->
            FiqhCategoryCard(category)
        }
        item {
            Text(
                "Materi fiqih ringkas untuk pembelajaran awal (madzhab Syafi'i). Untuk keputusan praktik, konsultasikan dengan ulama atau kyai setempat.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun FiqhCategoryCard(category: FiqhCategory) {
    val colors = MaterialTheme.colorScheme
    var expanded by rememberSaveable(category.id) { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(),
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        category.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onBackground
                    )
                    Text(
                        category.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Text(
                    if (expanded) "−" else "+",
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.primary,
                    fontWeight = FontWeight.Bold
                )
            }
            if (expanded) {
                Spacer(Modifier.height(12.dp))
                category.topics.forEach { topic ->
                    FiqhTopicCard(topic)
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun FiqhTopicCard(topic: com.huvana.app.data.FiqhTopic) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable(topic.title) { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { open = !open },
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceVariant.copy(alpha = 0.55f)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                topic.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = colors.onBackground
            )
            if (open) {
                Spacer(Modifier.height(8.dp))
                Text(
                    topic.intro,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onBackground
                )
                Spacer(Modifier.height(8.dp))
                topic.steps.forEachIndexed { index, step ->
                    Row(Modifier.padding(vertical = 5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .background(colors.primary.copy(alpha = 0.22f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                step.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onBackground
                            )
                            Text(
                                step.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
                if (topic.note.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Catatan: ${topic.note}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                Text(
                    topic.intro,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

// ------------------------------------------------------------------- IQRA --

@Composable
private fun IqraTab(onOpenTajweed: () -> Unit) {
    val context = LocalContext.current
    val lessons = remember { LearnRepository.iqra(context) }
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 132.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { SectionLabel("28 Huruf Hijaiyah") }
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Column(Modifier.padding(12.dp)) {
                    lessons.letters.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { letter ->
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        letter.arabic,
                                        fontFamily = ArabicFontFamily,
                                        fontSize = 34.sp,
                                        color = colors.onBackground
                                    )
                                    Text(
                                        letter.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.primary
                                    )
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        item { SectionLabel("Harakat & Tanda Baca") }
        items(lessons.harakat, key = { it.name }) { h ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        h.arabic,
                        fontFamily = ArabicFontFamily,
                        fontSize = 30.sp,
                        color = colors.onBackground,
                        modifier = Modifier.width(56.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${h.name} — dibaca \"${h.latin}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onBackground
                        )
                        Text(
                            h.desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item { SectionLabel("Tahapan Belajar Iqra") }
        items(lessons.stages, key = { it.title }) { stage ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant.copy(alpha = 0.55f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stage.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.primary,
                    modifier = Modifier.width(78.dp)
                )
                Text(
                    stage.desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onBackground
                )
            }
        }
        item { SectionLabel("Kata Latihan") }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                lessons.words.take(3).forEach { w ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(w.arabic, fontFamily = ArabicFontFamily, fontSize = 24.sp, color = colors.onBackground)
                            Text(w.latin, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            Text(w.meaning, style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                lessons.words.drop(3).forEach { w ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surface,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(w.arabic, fontFamily = ArabicFontFamily, fontSize = 24.sp, color = colors.onBackground)
                            Text(w.latin, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                            Text(w.meaning, style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        item {
            Button(
                onClick = onOpenTajweed,
                modifier = Modifier.fillMaxWidth(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                )
            ) {
                Text("Lanjut: Panduan Tajwid")
            }
        }
    }
}

// ------------------------------------------------------------------ HADIS --

@Composable
private fun HadisTab(onOpenHadith: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 132.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = colors.surface,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        "42 Hadis Arbain Nawawi",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Kumpulan lengkap 42 hadis pilihan Imam Nawawi dengan teks Arab, terjemah, dan sumber riwayat — lengkap dengan pencarian dan fitur favorit.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = onOpenHadith,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.primary,
                            contentColor = colors.onPrimary
                        )
                    ) {
                        Text("Buka Kumpulan Hadis")
                    }
                }
            }
        }
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surfaceVariant.copy(alpha = 0.55f)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text(
                        "Doa, Dzikir & Asmaul Husna",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onBackground
                    )
                    Text(
                        "97 doa & dzikir harian serta 99 Asmaul Husna ada di menu Koleksi Islami, satu pintu dengan hadis Arbain.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
        item {
            Text(
                "AI tidak membuat atau mengarang ayat, hadis, tafsir, dan hukum agama. Semua rujukan dalam aplikasi bersumber dari kitab yang dapat diverifikasi.",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

// ----------------------------------------------------------------- KISAH --

@Composable
private fun StoriesTab() {
    val context = LocalContext.current
    val stories = remember { LearnRepository.stories(context) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 12.dp, 16.dp, 132.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Kisah 25 nabi dan rasul — diambil dari riwayat Al-Qur'an dan hadis.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(stories, key = { it.name }) { story ->
            StoryCard(story)
        }
    }
}

@Composable
private fun StoryCard(story: ProphetStory) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable(story.name) { mutableStateOf(false) }
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize()
            .clickable { open = !open },
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(story.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.onBackground)
            Text(story.title, style = MaterialTheme.typography.labelMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
            if (open) {
                Spacer(Modifier.height(8.dp))
                Text(story.story, style = MaterialTheme.typography.bodyMedium, color = colors.onBackground, lineHeight = MaterialTheme.typography.bodyLarge.lineHeight)
                Spacer(Modifier.height(8.dp))
                Text("Hikmah: ${story.lesson}", style = MaterialTheme.typography.bodyMedium, color = colors.primary, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------------------------------------------------------- shared --

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

// -------------------------------------------------------- PANDUAN BERGAMBAR --

/** Kartu pintu masuk Panduan Bergambar (wudhu/shalat) dengan thumbnail aset. */
@Composable
private fun TutorialEntryCard(
    title: String,
    desc: String,
    emojiPath: String,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    var thumb by remember(emojiPath) { mutableStateOf<android.graphics.Bitmap?>(null) }
    androidx.compose.runtime.LaunchedEffect(emojiPath) {
        thumb = runCatching {
            context.assets.open(emojiPath).use { android.graphics.BitmapFactory.decodeStream(it) }
        }.getOrNull()
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = colors.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.primary.copy(alpha = 0.35f))
    ) {
        Row(
            Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val bmp = thumb
            if (bmp != null) {
                androidx.compose.foundation.Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 92.dp, height = 64.dp)
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurface
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            Icon(
                painter = androidx.compose.ui.res.painterResource(
                    com.huvana.app.R.drawable.ic_arrow_forward
                ),
                contentDescription = null,
                tint = colors.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
