package com.huvana.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.huvana.app.R
import com.huvana.app.data.AppPreferences
import com.huvana.app.ui.theme.HuvanaStyle
import com.huvana.app.ui.theme.HuvanaStyles

/**
 * Layar pemilih gaya visual — tampil SEBELUM onboarding pada pembukaan
 * pertama aplikasi. Sepuluh gaya, pratinjau mini tiap kartu, ketuk untuk
 * terapkan langsung (tema berubah seketika), lalu lanjut.
 */
@Composable
fun StylePickerScreen(
    prefs: AppPreferences,
    onDone: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.4f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(44.dp))
        Text(
            "Pilih gaya Huvana-mu",
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
            color = colors.onBackground
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Sepuluh gaya visual, semua bisa diganti kapan aja di Pengaturan. Ini cuma titik awal.",
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(26.dp))

        HuvanaStyles.chunked(2).forEach { rowStyles ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowStyles.forEach { style ->
                    StyleCard(
                        style = style,
                        dark = dark,
                        selected = prefs.themeStyle == style.key,
                        modifier = Modifier.weight(1f),
                        onClick = { prefs.updateThemeStyle(style.key) }
                    )
                }
                if (rowStyles.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }

        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                prefs.updateNavStyle(com.huvana.app.ui.theme.HuvanaStyleOf(prefs.themeStyle).flavor.dockDefault)
                prefs.markStylePickerDone()
                onDone()
            },
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primary,
                contentColor = colors.onPrimary
            )
        ) {
            Text("Pakai gaya ini", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.height(10.dp))
        TextButton(onClick = {
            prefs.markStylePickerDone()
            onDone()
        }) {
            Text(
                "Pakai bawaan (Huvana Night)",
                color = colors.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StyleCard(
    style: HuvanaStyle,
    dark: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scheme = if (dark) style.dark else style.light
    val currentColors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) currentColors.primaryContainer else currentColors.surface,
        border = BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected) currentColors.primary else currentColors.outlineVariant
        )
    ) {
        Column(Modifier.padding(12.dp)) {
            // Pratinjau mini: latar gaya + dua "kartu" + titik aksen
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
            ) {
                val w = size.width
                val h = size.height
                drawRoundRect(
                    color = scheme.background,
                    cornerRadius = CornerRadius(14.dp.toPx()),
                    size = Size(w, h)
                )
                // strip header
                drawRoundRect(
                    color = scheme.primaryContainer,
                    cornerRadius = CornerRadius(8.dp.toPx()),
                    topLeft = Offset(8.dp.toPx(), 10.dp.toPx()),
                    size = Size(34.dp.toPx(), 12.dp.toPx())
                )
                // baris teks palsu
                drawRoundRect(
                    color = scheme.onBackground.copy(alpha = 0.55f),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    topLeft = Offset(8.dp.toPx(), 30.dp.toPx()),
                    size = Size(w * 0.62f, 5.dp.toPx())
                )
                drawRoundRect(
                    color = scheme.onBackground.copy(alpha = 0.28f),
                    cornerRadius = CornerRadius(3.dp.toPx()),
                    topLeft = Offset(8.dp.toPx(), 41.dp.toPx()),
                    size = Size(w * 0.42f, 5.dp.toPx())
                )
                // tombol aksen
                drawRoundRect(
                    color = scheme.primary,
                    cornerRadius = CornerRadius(9.dp.toPx()),
                    topLeft = Offset(w - 46.dp.toPx(), h - 30.dp.toPx()),
                    size = Size(38.dp.toPx(), 20.dp.toPx())
                )
                // titik aksen
                drawCircle(
                    color = scheme.secondary,
                    radius = 5.dp.toPx(),
                    center = Offset(16.dp.toPx(), h - 20.dp.toPx())
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                style.label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = currentColors.onBackground,
                maxLines = 1
            )
            Text(
                style.description,
                style = MaterialTheme.typography.labelSmall,
                color = currentColors.onSurfaceVariant,
                maxLines = 2,
                modifier = Modifier.height(28.dp)
            )
            if (selected) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(18.dp)
                            .background(currentColors.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = "Dipilih",
                            tint = currentColors.onPrimary,
                            modifier = Modifier.size(11.dp)
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Gaya aktif",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = currentColors.primary
                    )
                }
            }
        }
    }
}
