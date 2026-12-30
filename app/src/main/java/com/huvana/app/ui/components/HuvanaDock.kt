package com.huvana.app.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.luminance
import com.huvana.app.ui.theme.LocalUiFlavor
import com.huvana.app.ui.theme.flavorShape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement

/**
 * Dock navigasi global Huvana dengan lima gaya visual terinspirasi tren
 * desain tab bar modern: pil geser (sliding), ikon melebar (expanding),
 * titik (dot), tombol tengah (notch), dan dok mengapung (floating).
 */

data class HuvanaDockItem(
    val icon: Int,
    val label: String,
    val selected: Boolean = false,
    val badge: Int = 0,
    val onClick: () -> Unit
)

enum class HuvanaDockStyle(val key: String, val label: String, val hint: String) {
    SLIDING("SLIDING", "Pil geser", "Kapsul bergeser mulus ke tab aktif"),
    EXPANDING("EXPANDING", "Ikon melebar", "Tab aktif melebar dengan label"),
    DOT("DOT", "Titik", "Tenang: ikon plus titik kecil"),
    NOTCH("NOTCH", "Tombol tengah", "Aksi utama naik ke tombol tengah"),
    FLOATING("FLOATING", "Dok mengapung", "Kapsul lepas di tengah layar");

    companion object {
        fun of(key: String): HuvanaDockStyle = entries.firstOrNull { it.key == key } ?: SLIDING
    }
}

@Composable
fun HuvanaDock(
    style: HuvanaDockStyle,
    items: List<HuvanaDockItem>,
    modifier: Modifier = Modifier
) {
    when (style) {
        HuvanaDockStyle.SLIDING -> SlidingDock(items, modifier, floating = false)
        HuvanaDockStyle.EXPANDING -> ExpandingDock(items, modifier)
        HuvanaDockStyle.DOT -> DotDock(items, modifier)
        HuvanaDockStyle.NOTCH -> NotchDock(items, modifier)
        HuvanaDockStyle.FLOATING -> SlidingDock(items, modifier, floating = true)
    }
}

// ---------------------------------------------------------------- SLIDING --

@Composable
private fun SlidingDock(items: List<HuvanaDockItem>, modifier: Modifier, floating: Boolean) {
    val colors = MaterialTheme.colorScheme
    val selectedIndex = items.indexOfFirst { it.selected }.coerceAtLeast(0)
    LiquidGlass(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (floating) 34.dp else 0.dp),
        radius = 30.dp,
        tint = 0.10f,
        frost = 0.18f
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
            val slot = maxWidth / items.size
            val pillOffset by animateDpAsState(
                targetValue = slot * selectedIndex,
                animationSpec = spring(dampingRatio = 0.78f, stiffness = 380f),
                label = "dockPill"
            )
            Box(
                Modifier
                    .offset(x = pillOffset)
                    .width(slot)
                    .height(52.dp)
                    .clip(flavorShape(LocalUiFlavor.current, 20.dp))
                    .background(colors.onBackground.copy(alpha = 0.14f))
            )
            Row(Modifier.fillMaxWidth()) {
                items.forEach { item ->
                    DockSlot(item, Modifier.weight(1f), showLabel = true)
                }
            }
        }
    }
}

// -------------------------------------------------------------- EXPANDING --

@Composable
private fun ExpandingDock(items: List<HuvanaDockItem>, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = modifier.fillMaxWidth(),
        radius = 30.dp,
        tint = 0.10f,
        frost = 0.18f
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 400f)),
            horizontalArrangement = Arrangement.Center
        ) {
            items.forEach { item ->
                val bg = if (item.selected) colors.onBackground.copy(alpha = 0.14f) else Color.Transparent
                val fg = if (item.selected) colors.background else colors.onSurfaceVariant
                Row(
                    Modifier
                        .weight(if (item.selected) 1.7f else 1f)
                        .padding(horizontal = 2.dp)
                        .clip(flavorShape(LocalUiFlavor.current, 20.dp))
                        .clickable(onClick = item.onClick)
                        .background(bg)
                        .padding(vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(item.icon),
                        contentDescription = item.label,
                        tint = fg,
                        modifier = Modifier.size(20.dp)
                    )
                    if (item.selected) {
                        Spacer(Modifier.width(7.dp))
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = fg,
                            maxLines = 1
                        )
                    }
                    if (item.badge > 0) {
                        Spacer(Modifier.width(5.dp))
                        BadgeBubble(item.badge, colors.primary, colors.onPrimary)
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------- DOT --

@Composable
private fun DotDock(items: List<HuvanaDockItem>, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    LiquidGlass(
        modifier = modifier.fillMaxWidth(),
        radius = 30.dp,
        tint = 0.10f,
        frost = 0.18f
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center
        ) {
            items.forEach { item ->
                Column(
                    Modifier
                        .weight(1f)
                        .clip(flavorShape(LocalUiFlavor.current, 16.dp))
                        .clickable(onClick = item.onClick)
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box {
                        Icon(
                            painter = painterResource(item.icon),
                            contentDescription = item.label,
                            tint = if (item.selected) colors.background else colors.onSurfaceVariant,
                            modifier = Modifier.size(21.dp)
                        )
                        if (item.badge > 0) {
                            Box(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 6.dp, y = (-4).dp)
                                    .size(14.dp)
                                    .background(colors.primary, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    item.badge.coerceAtMost(9).toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.onPrimary
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .size(5.dp)
                            .background(
                                if (item.selected) colors.background else Color.Transparent,
                                CircleShape
                            )
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------- NOTCH --

@Composable
private fun NotchDock(items: List<HuvanaDockItem>, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.4f
    val panelColor = if (dark) colors.surface.copy(alpha = 0.96f) else colors.surface.copy(alpha = 0.98f)
    val sideItems = items.filterIndexed { i, _ -> i != 2 }
    val centerItem = items.getOrNull(2)

    Box(modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        // Panel dengan takik lingkaran di tengah (digambar manual).
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .align(Alignment.BottomCenter)
        ) {
            Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                val w = size.width
                val h = size.height
                val r = 27.dp.toPx()
                val cx = w / 2f
                val cy = h
                val corner = 26.dp.toPx()
                val panel = Path().apply {
                    addRoundRect(
                        RoundRect(0f, 0f, w, h, CornerRadius(corner, corner))
                    )
                }
                clipPath(panel) {
                    drawPath(panel, panelColor)
                    // "takik": lingkaran besar menembus tepi atas panel
                    drawCircle(
                        color = Color.Transparent,
                        radius = r + 3.dp.toPx(),
                        center = Offset(cx, cy - 8.dp.toPx()),
                        blendMode = androidx.compose.ui.graphics.BlendMode.Clear
                    )
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(horizontal = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                sideItems.take(2).forEach { item ->
                    NotchSlot(item, colors)
                }
                Spacer(Modifier.width(64.dp))
                sideItems.drop(2).forEach { item ->
                    NotchSlot(item, colors)
                }
            }
        }
        // Tombol tengah terangkat
        if (centerItem != null) {
            Surface(
                onClick = centerItem.onClick,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp)
                    .size(56.dp)
                    .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.35f)),
                shape = CircleShape,
                color = colors.primary,
                contentColor = colors.onPrimary
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        painter = painterResource(centerItem.icon),
                        contentDescription = centerItem.label,
                        modifier = Modifier.size(23.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NotchSlot(item: HuvanaDockItem, colors: androidx.compose.material3.ColorScheme) {
    val fg = if (item.selected) colors.background else colors.onSurfaceVariant
    Column(
        Modifier
            .clip(flavorShape(LocalUiFlavor.current, 14.dp))
            .clickable(onClick = item.onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Icon(
                painter = painterResource(item.icon),
                contentDescription = item.label,
                tint = fg,
                modifier = Modifier.size(21.dp)
            )
            if (item.badge > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 5.dp, y = (-4).dp)
                        .size(13.dp)
                        .background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        item.badge.coerceAtMost(9).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 7.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimary
                    )
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            item.label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1
        )
    }
}

// -------------------------------------------------------------- shared ---

@Composable
private fun DockSlot(item: HuvanaDockItem, modifier: Modifier, showLabel: Boolean) {
    val colors = MaterialTheme.colorScheme
    val fg = if (item.selected) colors.background else colors.onSurfaceVariant
    Column(
        modifier
            .height(52.dp)
            .clickable(onClick = item.onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box {
            Icon(
                painter = painterResource(item.icon),
                contentDescription = item.label,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            if (item.badge > 0) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 6.dp, y = (-4).dp)
                        .size(14.dp)
                        .background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        item.badge.coerceAtMost(9).toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.onPrimary
                    )
                }
            }
        }
        if (showLabel) {
            Spacer(Modifier.height(3.dp))
            Text(
                item.label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun BadgeBubble(count: Int, bg: Color, fg: Color) {
    Box(
        Modifier
            .size(16.dp)
            .background(bg, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            count.coerceAtMost(9).toString(),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = fg
        )
    }
}
