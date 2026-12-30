package com.huvana.app.ui

import androidx.compose.foundation.Image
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.huvana.app.R
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val title: String,
    val body: String
)

private val OnboardingPages = listOf(
    OnboardingPage(
        "Halo, gua Huvana",
        "Al-Qur'an, murottal, pengingat, panduan fiqih, Iqra, hadis, dan kisah nabi — semua lengkap dalam satu aplikasi. Buka, baca, kelar."
    ),
    OnboardingPage(
        "Baca sambil dengerin",
        "Terjemahan Indonesia, tajwid berwarna, murottal per ayat. Berhenti di ayat 47 malam ini? Besok lanjut dari situ lagi."
    ),
    OnboardingPage(
        "Yang penting konsisten",
        "Pengingat di sini santai, bukan menghakimi. Semua notifikasi bisa dimatikan kapan aja dari Pengaturan. Sampai jumpa tiap hari."
    )
)

@Composable
fun HuvanaOnboarding(onFinish: () -> Unit) {
    val pagerState = rememberPagerState(pageCount = { OnboardingPages.size })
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
                val page = OnboardingPages[index]
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.logo_onboarding),
                        contentDescription = null,
                        modifier = Modifier.size(190.dp)
                    )
                    Spacer(Modifier.height(26.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center,
                        color = colors.onBackground
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = page.body,
                        style = MaterialTheme.typography.bodyLarge,
                        textAlign = TextAlign.Center,
                        color = colors.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(OnboardingPages.size) { i ->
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
                    if (pagerState.currentPage < OnboardingPages.lastIndex) {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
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
                    if (pagerState.currentPage < OnboardingPages.lastIndex) "Lanjut" else "Mulai pakai Huvana",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Spacer(Modifier.height(10.dp))
            TextButton(onClick = onFinish) {
                Text(
                    if (pagerState.currentPage < OnboardingPages.lastIndex) "Lewati, gua udah paham" else "Tutup",
                    color = colors.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
