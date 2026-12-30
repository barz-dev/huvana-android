package com.huvana.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Black-and-white liquid glass surface inspired by the Aceternity component.
 *
 * Android cannot sample the window behind a composable, so the refraction is
 * approximated with layered gradients, a bevelled rim, specular highlights and
 * chromatic edge fringing. It is deliberately static: no per-frame shader or
 * backdrop blur, which keeps scrolling smooth on low-end devices.
 */
data class LiquidGlassProps(
    val radius: Dp = 28.dp,
    val bevelDepth: Dp = 14.dp,
    val scale: Float = 48f,
    val aberration: Float = 4f,
    val frost: Float = 0.4f,
    val tint: Float = 0.12f
)

@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    radius: Dp = 28.dp,
    bevelDepth: Dp = 14.dp,
    scale: Float = 48f,
    aberration: Float = 4f,
    frost: Float = 0.4f,
    tint: Float = 0.12f,
    onClick: (() -> Unit)? = null,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.4f
    val fl = com.huvana.app.ui.theme.LocalUiFlavor.current
    val effRadius = androidx.compose.ui.unit.Dp(radius.value * fl.radiusScale)
    val shape = if (fl.sharp && radius < 999.dp) {
        androidx.compose.foundation.shape.CutCornerShape(effRadius)
    } else {
        RoundedCornerShape(effRadius)
    }
    val interaction = interactionSource ?: remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glassPress"
    )
    val intensity = (scale / 48f).coerceIn(0.45f, 1.6f)
    val white = Color.White
    val base = if (dark) {
        Color(0xFF161616).copy(alpha = (0.15f + frost * 0.08f + tint * 0.25f).coerceIn(0.14f, 0.38f))
    } else {
        white.copy(alpha = (0.24f + frost * 0.08f + tint * 0.18f).coerceIn(0.22f, 0.52f))
    }
    val rim = if (dark) white.copy(alpha = 0.13f) else white.copy(alpha = 0.42f)
    val rimSoft = if (dark) white.copy(alpha = 0.035f) else white.copy(alpha = 0.08f)
    val sheen = if (dark) white.copy(alpha = 0.045f * intensity) else white.copy(alpha = 0.12f * intensity)
    val clickable = if (onClick == null) {
        Modifier
    } else {
        Modifier.clickable(
            interactionSource = interaction,
            indication = null,
            onClick = onClick
        )
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = if (dark) 6.dp else 10.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (dark) 0.22f else 0.08f),
                spotColor = Color.Black.copy(alpha = if (dark) 0.28f else 0.12f)
            )
            .clip(shape)
            .background(base)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val corner = CornerRadius(radius.toPx())
                val rimStroke = Stroke(width = 1.dp.toPx())
                val bevel = bevelDepth.toPx().coerceAtMost(h * 0.42f)

                onDrawBehind {
                    // One quiet wash plus one highlight: the backdrop remains visible.
                    drawRect(
                        Brush.verticalGradient(
                            colors = listOf(
                                white.copy(alpha = if (dark) 0.045f else 0.12f),
                                Color.Transparent,
                                Color.Transparent
                            )
                        )
                    )

                    // A restrained top-left reflection, not a full-card sheen.
                    drawRect(
                        Brush.linearGradient(
                            colors = listOf(
                                Color.Transparent,
                                sheen,
                                Color.Transparent
                            ),
                            start = Offset.Zero,
                            end = Offset(w * 0.72f, h * 0.34f)
                        )
                    )

                    // Bevelled top edge, the "thick glass" cue.
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                white.copy(alpha = if (dark) 0.12f else 0.34f),
                                Color.Transparent
                            ),
                            startY = 0f,
                            endY = bevel
                        )
                    )

                    // Outer rim.
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                rim,
                                rimSoft,
                                white.copy(alpha = if (dark) 0.12f else 0.55f),
                                rimSoft
                            ),
                            start = Offset.Zero,
                            end = Offset(w, h)
                        ),
                        cornerRadius = corner,
                        style = rimStroke
                    )

                }
            }
            .then(clickable)
    ) {
        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    radius: Dp = 28.dp,
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick ?: {},
        enabled = onClick != null,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(radius),
        color = colors.surfaceVariant.copy(alpha = 0.32f),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.outlineVariant.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    iconSize: Dp = 20.dp
) {
    LiquidGlass(
        modifier = modifier.size(46.dp),
        radius = 999.dp,
        tint = 0.035f,
        frost = 0.15f,
        onClick = onClick
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(icon),
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
fun GlassPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = modifier,
        radius = 999.dp,
        tint = if (selected) 0.38f else 0.08f,
        onClick = onClick
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) colors.onBackground else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        radius = 26.dp,
        tint = 0.10f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                GlassIconButton(
                    icon = com.huvana.app.R.drawable.ic_back,
                    contentDescription = "Kembali",
                    onClick = onBack,
                    modifier = Modifier.size(42.dp),
                    iconSize = 18.dp
                )
                Spacer(Modifier.width(11.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            trailing()
        }
    }
}

data class GlassDockItem(
    @DrawableRes val icon: Int,
    val label: String,
    val selected: Boolean = false,
    val onClick: () -> Unit
)

@Composable
fun GlassBottomDock(
    items: List<GlassDockItem>,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = modifier.fillMaxWidth(),
        radius = 30.dp,
        tint = 0.10f,
        frost = 0.18f
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val background = if (item.selected) colors.onBackground.copy(alpha = 0.14f) else Color.Transparent
                val foreground = if (item.selected) colors.background else colors.onSurfaceVariant
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = item.onClick)
                        .background(background)
                        .padding(vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        painter = painterResource(item.icon),
                        contentDescription = item.label,
                        tint = foreground,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = foreground,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun HuvanaBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.4f
    val light = if (dark) Color.White else Color.Black
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(light.copy(alpha = if (dark) 0.10f else 0.55f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.06f),
                    radius = size.width * 0.85f
                ),
                radius = size.width * 0.85f,
                center = Offset(size.width * 0.88f, size.height * 0.06f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(light.copy(alpha = if (dark) 0.05f else 0.30f), Color.Transparent),
                    center = Offset(size.width * 0.08f, size.height * 0.92f),
                    radius = size.width * 0.75f
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.08f, size.height * 0.92f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(light.copy(alpha = if (dark) 0.07f else 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.10f),
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.88f, size.height * 0.10f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(light.copy(alpha = if (dark) 0.035f else 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.82f),
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.12f, size.height * 0.82f)
            )
        }
        content()
    }
}

private fun Color.luminance(): Float =
    (0.2126f * red) + (0.7152f * green) + (0.0722f * blue)
