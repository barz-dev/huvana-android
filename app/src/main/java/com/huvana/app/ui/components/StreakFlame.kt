package com.huvana.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.huvana.app.ui.LocalReduceMotion

/**
 * Api Semangat 3D yang menyala terus (flicker halus). Komponen bersama
 * untuk Home, Aktivitas (murojaah), dan widget — warna mengikuti hari diam:
 * aktif amber, 1 hari jingga, 2+ hari merah, 7+ hari abu.
 */
@Composable
fun StreakFlame(
    daysIdle: Int,
    flameSize: Dp = 20.dp,
    pressed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val flameColor = when {
        daysIdle >= 7 -> Color(0xFF8C8577)
        daysIdle >= 2 -> Color(0xFFD9483B)
        daysIdle == 1 -> Color(0xFFD97B3F)
        else -> Color(0xFFE3A455)
    }
    val innerColor = when {
        daysIdle >= 7 -> Color(0xFFB5AEA1)
        daysIdle >= 2 -> Color(0xFFF2907F)
        else -> Color(0xFFF7D9A8)
    }
    val phase = if (reduceMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "api_semangat")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(650, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "api_semangat"
        ).value
    }
    val flare by animateFloatAsState(
        targetValue = if (!reduceMotion && pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "api_flare"
    )
    Canvas(modifier = modifier.size(flameSize)) {
        val w = size.width
        val h = size.height
        val cx = size.width / 2f
        val bottom = size.height * 0.94f
        val top = size.height * 0.06f
        val wobble = (phase - 0.5f) * w * 0.22f
        val glowRadius = w * (0.72f + 0.08f * phase) * (1f + 0.55f * flare)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    flameColor.copy(alpha = (0.22f + 0.10f * phase + 0.22f * flare).coerceAtMost(0.62f)),
                    flameColor.copy(alpha = 0.10f),
                    Color.Transparent
                ),
                center = Offset(cx, h * 0.52f),
                radius = glowRadius
            ),
            radius = glowRadius,
            center = Offset(cx, h * 0.52f)
        )

        scale(1f + 0.30f * flare, 1f + 0.30f * flare, pivot = Offset(cx, bottom)) {
            val body = Path().apply {
                moveTo(cx, bottom)
                cubicTo(
                    cx - w * 0.62f, bottom - h * 0.28f,
                    cx - w * 0.5f + wobble * 0.6f, top + h * 0.40f,
                    cx + wobble, top
                )
                cubicTo(
                    cx + w * 0.5f + wobble * 0.6f, top + h * 0.40f,
                    cx + w * 0.62f, bottom - h * 0.28f,
                    cx, bottom
                )
                close()
            }
            drawPath(
                body,
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0f to flameColor.copy(alpha = 0.88f),
                        0.45f to flameColor,
                        1f to innerColor
                    ),
                    startY = top,
                    endY = bottom
                )
            )

            val innerTop = top + h * 0.34f
            val inner = Path().apply {
                moveTo(cx, bottom - h * 0.06f)
                cubicTo(
                    cx - w * 0.34f, bottom - h * 0.24f,
                    cx - w * 0.3f + wobble * 0.4f, innerTop + h * 0.10f,
                    cx + wobble * 0.55f, innerTop
                )
                cubicTo(
                    cx + w * 0.3f + wobble * 0.4f, innerTop + h * 0.10f,
                    cx + w * 0.34f, bottom - h * 0.24f,
                    cx, bottom - h * 0.06f
                )
                close()
            }
            drawPath(
                inner,
                Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.42f + 0.30f * flare),
                        innerColor,
                        flameColor.copy(alpha = 0.45f)
                    ),
                    center = Offset(cx + wobble * 0.4f, bottom - h * 0.30f),
                    radius = w * 0.60f
                )
            )

            drawCircle(
                color = Color.White.copy(alpha = (0.55f + 0.25f * flare).coerceAtMost(0.85f)),
                radius = w * 0.10f,
                center = Offset(cx - w * 0.10f + wobble * 0.3f, bottom - h * 0.36f)
            )

            drawCircle(
                color = innerColor,
                radius = w * 0.12f,
                center = Offset(cx, bottom - h * 0.02f)
            )
        }
    }
}
