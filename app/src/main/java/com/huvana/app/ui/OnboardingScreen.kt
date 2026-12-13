package com.huvana.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val title: String,
    val body: String,
    val glyph: String
)

@Composable
fun HuvanaOnboarding(onFinish: () -> Unit) {
    val pages = listOf(
        OnboardingPage(
            "Selamat datang di Huvana",
            "Aplikasi Al-Qur'an untuk membaca dengan tenang, mendengarkan murottal, dan menjaga ritme mengaji kamu.",
            "١"
        ),
        OnboardingPage(
            "Baca Al-Qur'an",
            "114 surah dan 30 juz dengan terjemahan Indonesia, tajwid berwarna, bookmark, serta lanjutkan bacaan dari posisi terakhir.",
            "٢"
        ),
        OnboardingPage(
            "Dengarkan murottal",
            "Pilih qari favorit, putar murottal dengan kontrol lengkap, dan biarkan audio tetap berjalan saat layar mati atau berpindah aplikasi.",
            "٣"
        ),
        OnboardingPage(
            "Baca sambil mendengarkan",
            "Sorotan ayat mengikuti audio yang sedang diputar, sehingga mudah menyimak, mengulang, dan berpindah ke ayat tertentu.",
            "٤"
        ),
        OnboardingPage(
            "Timer Ngaji",
            "Atur durasi mengaji atau aktifkan timer agar audio berhenti otomatis setelah waktu yang kamu tentukan, bahkan saat layar terkunci.",
            "٥"
        ),
        OnboardingPage(
            "Mulai",
            "Semua fitur utama dapat dipakai tanpa perlu membuat akun. Pengenalan ini bisa dibuka lagi lewat menu Panduan Huvana di Pengaturan.",
            "٦"
        )
    )

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme

    Surface(modifier = Modifier.fillMaxSize(), color = colors.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
                val page = pages[index]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = page.glyph,
                        style = MaterialTheme.typography.displayLarge,
                        color = colors.primary
                    )
                    Spacer(Modifier.height(28.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(pages.size) { i ->
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .background(
                                color = if (i == pagerState.currentPage) colors.primary else colors.outlineVariant,
                                shape = CircleShape
                            )
                    )
                }
            }

            Spacer(Modifier.height(28.dp))
            Button(
                onClick = {
                    if (pagerState.currentPage < pages.lastIndex) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onFinish()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.primary,
                    contentColor = colors.onPrimary
                )
            ) {
                Text(
                    if (pagerState.currentPage < pages.lastIndex) "Lanjut" else "Mulai menggunakan Huvana",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(10.dp))
            if (pagerState.currentPage < pages.lastIndex) {
                TextButton(onClick = onFinish) {
                    Text("Lewati", color = colors.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
