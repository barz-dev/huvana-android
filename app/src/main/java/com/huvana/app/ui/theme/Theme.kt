package com.huvana.app.ui.theme

import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.huvana.app.R

val ArabicFontFamily = FontFamily(Font(R.font.amiri, FontWeight.Normal))

val HuvanaTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 52.sp,
        lineHeight = 54.sp,
        letterSpacing = (-1.5).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = 42.sp,
        lineHeight = 46.sp,
        letterSpacing = (-1).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp
    ),
    bodyMedium = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 0.4.sp
    )
)



/**
 * UiFlavor — identitas BENTUK tiap gaya (bukan sekadar warna):
 * skala sudut, sudut potong (cut corner), dekorasi latar, dan gaya dock bawaan.
 */
data class UiFlavor(
    val radiusScale: Float = 1f,
    val sharp: Boolean = false,
    val dockDefault: String = "SLIDING",
    val decor: Int = 0, // 0=halo 1=grain 2=dots 3=waves 4=grid
    val outlinedChips: Boolean = false
)

val LocalUiFlavor = staticCompositionLocalOf { UiFlavor() }

/** Bentuk skala-flavor: sudut membulat atau terpotong sesuai gaya. */
fun flavorShape(flavor: UiFlavor, base: Dp): Shape {
    val scaled = Dp(base.value * flavor.radiusScale)
    return if (flavor.sharp) CutCornerShape(scaled) else RoundedCornerShape(scaled)
}

/** Sepuluh gaya visual Huvana. Semua gaya punya varian terang dan gelap. */
data class HuvanaStyle(
    val key: String,
    val label: String,
    val description: String,
    val light: ColorScheme,
    val dark: ColorScheme,
    val shapes: Shapes = HuvanaShapes,
    val flavor: UiFlavor = UiFlavor()
)

fun shapesForFlavor(flavor: UiFlavor): Shapes {
    fun f(n: Int): androidx.compose.foundation.shape.CornerBasedShape {
        val d = Dp(n * flavor.radiusScale)
        return if (flavor.sharp) CutCornerShape(d) else RoundedCornerShape(d)
    }
    return Shapes(f(10), f(14), f(20), f(28), f(36))
}

val HuvanaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

private val BrutalShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(12.dp)
)

private val GlassShapes = Shapes(
    extraSmall = RoundedCornerShape(14.dp),
    small = RoundedCornerShape(20.dp),
    medium = RoundedCornerShape(26.dp),
    large = RoundedCornerShape(32.dp),
    extraLarge = RoundedCornerShape(44.dp)
)

private val HuvanaNightDark = darkColorScheme(
    primary = Color(0xFFE3A455),
    onPrimary = Color(0xFF1F150A),
    primaryContainer = Color(0xFF3A2E1D),
    onPrimaryContainer = Color(0xFFF6E7CF),
    secondary = Color(0xFFC9BBA4),
    onSecondary = Color(0xFF221D14),
    secondaryContainer = Color(0xFF2A251C),
    onSecondaryContainer = Color(0xFFEFE6D6),
    tertiary = Color(0xFF8A8578),
    onTertiary = Color(0xFF191713),
    background = Color(0xFF0E0C09),
    onBackground = Color(0xFFF2E9DC),
    surface = Color(0xFF17140F),
    onSurface = Color(0xFFF2E9DC),
    surfaceVariant = Color(0xFF221E17),
    onSurfaceVariant = Color(0xFFB8AE9C),
    outline = Color(0xFF4A4335),
    outlineVariant = Color(0xFF2E2920),
    inverseSurface = Color(0xFFF2E9DC),
    inverseOnSurface = Color(0xFF14110C),
    error = Color(0xFFE06D5A),
    onError = Color(0xFF2B120C)
)

private val HuvanaNightLight = lightColorScheme(
    primary = Color(0xFFA96E2C),
    onPrimary = Color(0xFFFFF8EC),
    primaryContainer = Color(0xFFF0DFC3),
    onPrimaryContainer = Color(0xFF3D2E14),
    secondary = Color(0xFF6B6252),
    onSecondary = Color(0xFFFFF8EC),
    secondaryContainer = Color(0xFFE9E0CE),
    onSecondaryContainer = Color(0xFF2A2419),
    tertiary = Color(0xFF7B7567),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF7F3EA),
    onBackground = Color(0xFF1C1812),
    surface = Color(0xFFFDFBF5),
    onSurface = Color(0xFF1C1812),
    surfaceVariant = Color(0xFFEFE9DB),
    onSurfaceVariant = Color(0xFF57503F),
    outline = Color(0xFF847B66),
    outlineVariant = Color(0xFFCFC7B4),
    inverseSurface = Color(0xFF1C1812),
    inverseOnSurface = Color(0xFFF7F3EA),
    error = Color(0xFFB3553F),
    onError = Color(0xFFFFF4F0)
)

private val IvoryDawnLight = lightColorScheme(
    primary = Color(0xFFC27E33),
    onPrimary = Color(0xFFFFF9F0),
    primaryContainer = Color(0xFFF6E3C4),
    onPrimaryContainer = Color(0xFF40301A),
    secondary = Color(0xFF75694F),
    onSecondary = Color(0xFFFFF9F0),
    secondaryContainer = Color(0xFFEDE3C9),
    onSecondaryContainer = Color(0xFF2B2518),
    tertiary = Color(0xFF8A7B62),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFBF6EC),
    onBackground = Color(0xFF1F1A11),
    surface = Color(0xFFFFFCF4),
    onSurface = Color(0xFF1F1A11),
    surfaceVariant = Color(0xFFF2ECDC),
    onSurfaceVariant = Color(0xFF5D543E),
    outline = Color(0xFF90855E),
    outlineVariant = Color(0xFFD6CCB4),
    inverseSurface = Color(0xFF1F1A11),
    inverseOnSurface = Color(0xFFFBF6EC),
    error = Color(0xFFBA5340),
    onError = Color(0xFFFFF4F0)
)

private val IvoryDawnDark = darkColorScheme(
    primary = Color(0xFFE8B06A),
    onPrimary = Color(0xFF241A0C),
    primaryContainer = Color(0xFF43341E),
    onPrimaryContainer = Color(0xFFF8EBD4),
    secondary = Color(0xFFCFC2A8),
    onSecondary = Color(0xFF262013),
    secondaryContainer = Color(0xFF322B1D),
    onSecondaryContainer = Color(0xFFF1E9D9),
    tertiary = Color(0xFF948B79),
    onTertiary = Color(0xFF1C1A15),
    background = Color(0xFF191512),
    onBackground = Color(0xFFF4ECDD),
    surface = Color(0xFF221D18),
    onSurface = Color(0xFFF4ECDD),
    surfaceVariant = Color(0xFF2C261E),
    onSurfaceVariant = Color(0xFFBEB49E),
    outline = Color(0xFF544B39),
    outlineVariant = Color(0xFF342E23),
    inverseSurface = Color(0xFFF4ECDD),
    inverseOnSurface = Color(0xFF171310),
    error = Color(0xFFE37A66),
    onError = Color(0xFF2E130C)
)

private val BrutalLight = lightColorScheme(
    primary = Color(0xFFFFC531),
    onPrimary = Color(0xFF14100A),
    primaryContainer = Color(0xFFFFE28A),
    onPrimaryContainer = Color(0xFF14100A),
    secondary = Color(0xFFFF6B9D),
    onSecondary = Color(0xFF14100A),
    secondaryContainer = Color(0xFFFFC7D9),
    onSecondaryContainer = Color(0xFF14100A),
    tertiary = Color(0xFF2AA198),
    onTertiary = Color(0xFFF4FFFD),
    background = Color(0xFFFFF3D6),
    onBackground = Color(0xFF14100A),
    surface = Color(0xFFFFFDF4),
    onSurface = Color(0xFF14100A),
    surfaceVariant = Color(0xFFFFE9B8),
    onSurfaceVariant = Color(0xFF4A3A15),
    outline = Color(0xFF14100A),
    outlineVariant = Color(0xFFD9C08A),
    inverseSurface = Color(0xFF14100A),
    inverseOnSurface = Color(0xFFFFF3D6),
    error = Color(0xFFE23D28),
    onError = Color(0xFFFFF6F3)
)

private val BrutalDark = darkColorScheme(
    primary = Color(0xFFFFC531),
    onPrimary = Color(0xFF14100A),
    primaryContainer = Color(0xFF3A2F10),
    onPrimaryContainer = Color(0xFFFFE9B0),
    secondary = Color(0xFFFF8FB4),
    onSecondary = Color(0xFF14100A),
    secondaryContainer = Color(0xFF3E1B29),
    onSecondaryContainer = Color(0xFFFFD3E2),
    tertiary = Color(0xFF3EC6B6),
    onTertiary = Color(0xFF0A1614),
    background = Color(0xFF171208),
    onBackground = Color(0xFFFFF3D6),
    surface = Color(0xFF20180A),
    onSurface = Color(0xFFFFF3D6),
    surfaceVariant = Color(0xFF2C2210),
    onSurfaceVariant = Color(0xFFF3E5C2),
    outline = Color(0xFF3D3317),
    outlineVariant = Color(0xFF2C2412),
    inverseSurface = Color(0xFFFFF3D6),
    inverseOnSurface = Color(0xFF171208),
    error = Color(0xFFFF6B54),
    onError = Color(0xFF2B0D06)
)

private val GlassLight = lightColorScheme(
    primary = Color(0xFF2F7FD1),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD3E7FA),
    onPrimaryContainer = Color(0xFF0B2B4C),
    secondary = Color(0xFF4E5A66),
    onSecondary = Color(0xFFF8FBFE),
    secondaryContainer = Color(0xFFE2EAF1),
    onSecondaryContainer = Color(0xFF1B2731),
    tertiary = Color(0xFF6C7A87),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFEAF1F7),
    onBackground = Color(0xFF101920),
    surface = Color(0xFFF8FBFE),
    onSurface = Color(0xFF101920),
    surfaceVariant = Color(0xFFDFE9F2),
    onSurfaceVariant = Color(0xFF3E4C59),
    outline = Color(0xFF8FA3B5),
    outlineVariant = Color(0xFFC3D2DF),
    inverseSurface = Color(0xFF101920),
    inverseOnSurface = Color(0xFFEAF1F7),
    error = Color(0xFFB3493E),
    onError = Color(0xFFFFF4F2)
)

private val GlassDark = darkColorScheme(
    primary = Color(0xFF79C0FF),
    onPrimary = Color(0xFF04121F),
    primaryContainer = Color(0xFF153450),
    onPrimaryContainer = Color(0xFFD6EAFF),
    secondary = Color(0xFF9FB1C1),
    onSecondary = Color(0xFF0B1218),
    secondaryContainer = Color(0xFF1D2935),
    onSecondaryContainer = Color(0xFFE2EBF3),
    tertiary = Color(0xFF7D8E9D),
    onTertiary = Color(0xFF0A1015),
    background = Color(0xFF0A0F14),
    onBackground = Color(0xFFE6EEF5),
    surface = Color(0xFF111820),
    onSurface = Color(0xFFE6EEF5),
    surfaceVariant = Color(0xFF17212C),
    onSurfaceVariant = Color(0xFFAEBECB),
    outline = Color(0xFF2A3A4A),
    outlineVariant = Color(0xFF1B2836),
    inverseSurface = Color(0xFFE6EEF5),
    inverseOnSurface = Color(0xFF0A0F14),
    error = Color(0xFFE0766A),
    onError = Color(0xFF2B110C)
)

private val MidnightDark = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF04231A),
    primaryContainer = Color(0xFF0E3D2E),
    onPrimaryContainer = Color(0xFFCFF4E4),
    secondary = Color(0xFF9CC7B1),
    onSecondary = Color(0xFF06231A),
    secondaryContainer = Color(0xFF14342A),
    onSecondaryContainer = Color(0xFFDFF0E8),
    tertiary = Color(0xFF7BA391),
    onTertiary = Color(0xFF0A1611),
    background = Color(0xFF07100B),
    onBackground = Color(0xFFE7F3EC),
    surface = Color(0xFF0C1810),
    onSurface = Color(0xFFE7F3EC),
    surfaceVariant = Color(0xFF11261B),
    onSurfaceVariant = Color(0xFFB6D4C3),
    outline = Color(0xFF23473A),
    outlineVariant = Color(0xFF143024),
    inverseSurface = Color(0xFFE7F3EC),
    inverseOnSurface = Color(0xFF07100B),
    error = Color(0xFFE07A6A),
    onError = Color(0xFF2B110C)
)

private val MidnightLight = lightColorScheme(
    primary = Color(0xFF0E9F6E),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFC8EEDD),
    onPrimaryContainer = Color(0xFF062B1D),
    secondary = Color(0xFF4E6A5C),
    onSecondary = Color(0xFFFAFDFA),
    secondaryContainer = Color(0xFFDCEEE3),
    onSecondaryContainer = Color(0xFF16291F),
    tertiary = Color(0xFF6F8A7D),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF1F7F2),
    onBackground = Color(0xFF0E1A13),
    surface = Color(0xFFFAFDFA),
    onSurface = Color(0xFF0E1A13),
    surfaceVariant = Color(0xFFDFF0E5),
    onSurfaceVariant = Color(0xFF2E4A3C),
    outline = Color(0xFF7FA893),
    outlineVariant = Color(0xFFC3DED0),
    inverseSurface = Color(0xFF0E1A13),
    inverseOnSurface = Color(0xFFF1F7F2),
    error = Color(0xFFB0523F),
    onError = Color(0xFFFFF4F0)
)

private val SakuraLight = lightColorScheme(
    primary = Color(0xFFE5657E),
    onPrimary = Color(0xFFFFF7F9),
    primaryContainer = Color(0xFFFFD6DF),
    onPrimaryContainer = Color(0xFF3B1220),
    secondary = Color(0xFF9D7E88),
    onSecondary = Color(0xFFFFF7F9),
    secondaryContainer = Color(0xFFEFDBE2),
    onSecondaryContainer = Color(0xFF2E1B24),
    tertiary = Color(0xFF8A7580),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFF3F5),
    onBackground = Color(0xFF33171E),
    surface = Color(0xFFFFFAFB),
    onSurface = Color(0xFF33171E),
    surfaceVariant = Color(0xFFFFE4EA),
    onSurfaceVariant = Color(0xFF5C3340),
    outline = Color(0xFFC9A3AD),
    outlineVariant = Color(0xFFF2D4DB),
    inverseSurface = Color(0xFF33171E),
    inverseOnSurface = Color(0xFFFFF3F5),
    error = Color(0xFFB3475A),
    onError = Color(0xFFFFF3F5)
)

private val SakuraDark = darkColorScheme(
    primary = Color(0xFFF08CA2),
    onPrimary = Color(0xFF2B0A12),
    primaryContainer = Color(0xFF4A1E2C),
    onPrimaryContainer = Color(0xFFFFDBE4),
    secondary = Color(0xFFC1A3AC),
    onSecondary = Color(0xFF231218),
    secondaryContainer = Color(0xFF342028),
    onSecondaryContainer = Color(0xFFEBD6DD),
    tertiary = Color(0xFF9A848E),
    onTertiary = Color(0xFF1D1216),
    background = Color(0xFF1A0F13),
    onBackground = Color(0xFFF4E3E8),
    surface = Color(0xFF24161B),
    onSurface = Color(0xFFF4E3E8),
    surfaceVariant = Color(0xFF321F26),
    onSurfaceVariant = Color(0xFFE3C3CB),
    outline = Color(0xFF543640),
    outlineVariant = Color(0xFF3B242C),
    inverseSurface = Color(0xFFF4E3E8),
    inverseOnSurface = Color(0xFF1A0F13),
    error = Color(0xFFE0798C),
    onError = Color(0xFF2E0D14)
)

private val PaperLight = lightColorScheme(
    primary = Color(0xFFC0392B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFF2C9C3),
    onPrimaryContainer = Color(0xFF3B0E08),
    secondary = Color(0xFF55524B),
    onSecondary = Color(0xFFFAF9F4),
    secondaryContainer = Color(0xFFE4E1D7),
    onSecondaryContainer = Color(0xFF1C1A15),
    tertiary = Color(0xFF7D7A70),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF9F4),
    onBackground = Color(0xFF111110),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111110),
    surfaceVariant = Color(0xFFF0EEE6),
    onSurfaceVariant = Color(0xFF3E3B33),
    outline = Color(0xFF9B978B),
    outlineVariant = Color(0xFFDCD9CF),
    inverseSurface = Color(0xFF111110),
    inverseOnSurface = Color(0xFFFAF9F4),
    error = Color(0xFFB03A2E),
    onError = Color(0xFFFFF4F2)
)

private val PaperDark = darkColorScheme(
    primary = Color(0xFFE07B6F),
    onPrimary = Color(0xFF21100C),
    primaryContainer = Color(0xFF4A1F19),
    onPrimaryContainer = Color(0xFFF6D2CB),
    secondary = Color(0xFFB5B2A8),
    onSecondary = Color(0xFF161613),
    secondaryContainer = Color(0xFF26261F),
    onSecondaryContainer = Color(0xFFE2E0D6),
    tertiary = Color(0xFF96938A),
    onTertiary = Color(0xFF131210),
    background = Color(0xFF131311),
    onBackground = Color(0xFFECEAE2),
    surface = Color(0xFF1B1B18),
    onSurface = Color(0xFFECEAE2),
    surfaceVariant = Color(0xFF26261F),
    onSurfaceVariant = Color(0xFFC9C6B9),
    outline = Color(0xFF45423A),
    outlineVariant = Color(0xFF2E2C25),
    inverseSurface = Color(0xFFECEAE2),
    inverseOnSurface = Color(0xFF131311),
    error = Color(0xFFE07B6F),
    onError = Color(0xFF21100C)
)

private val VaporLight = lightColorScheme(
    primary = Color(0xFF7C5CFF),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6DEFF),
    onPrimaryContainer = Color(0xFF241A5C),
    secondary = Color(0xFF00B8D9),
    onSecondary = Color(0xFF00232B),
    secondaryContainer = Color(0xFFC9F2FA),
    onSecondaryContainer = Color(0xFF0A2A32),
    tertiary = Color(0xFF6E6E8C),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F1FB),
    onBackground = Color(0xFF16132B),
    surface = Color(0xFFFCFAFF),
    onSurface = Color(0xFF16132B),
    surfaceVariant = Color(0xFFE9E5F6),
    onSurfaceVariant = Color(0xFF454061),
    outline = Color(0xFF8D86B0),
    outlineVariant = Color(0xFFCEC8E4),
    inverseSurface = Color(0xFF16132B),
    inverseOnSurface = Color(0xFFF3F1FB),
    error = Color(0xFFB3493E),
    onError = Color(0xFFFFF4F2)
)

private val VaporDark = darkColorScheme(
    primary = Color(0xFF9F86FF),
    onPrimary = Color(0xFF1A1040),
    primaryContainer = Color(0xFF332A63),
    onPrimaryContainer = Color(0xFFE4DCFF),
    secondary = Color(0xFF40D9F5),
    onSecondary = Color(0xFF03222A),
    secondaryContainer = Color(0xFF0E3641),
    onSecondaryContainer = Color(0xFFC7F0FA),
    tertiary = Color(0xFF8E8EAE),
    onTertiary = Color(0xFF131225),
    background = Color(0xFF0E0B1E),
    onBackground = Color(0xFFEAE6F8),
    surface = Color(0xFF161227),
    onSurface = Color(0xFFEAE6F8),
    surfaceVariant = Color(0xFF201B38),
    onSurfaceVariant = Color(0xFFB7B0D6),
    outline = Color(0xFF453F66),
    outlineVariant = Color(0xFF2B2545),
    inverseSurface = Color(0xFFEAE6F8),
    inverseOnSurface = Color(0xFF0E0B1E),
    error = Color(0xFFE07A6A),
    onError = Color(0xFF2B110C)
)

private val InkLight = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFAFAFA),
    primaryContainer = Color(0xFFE8E8E8),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF3D3D3D),
    onSecondary = Color(0xFFF5F5F5),
    secondaryContainer = Color(0xFFE4E4E4),
    onSecondaryContainer = Color(0xFF141414),
    tertiary = Color(0xFF6B6B6B),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFCFCFC),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFEFEFEF),
    onSurfaceVariant = Color(0xFF444444),
    outline = Color(0xFF9C9C9C),
    outlineVariant = Color(0xFFDEDEDE),
    inverseSurface = Color(0xFF111111),
    inverseOnSurface = Color(0xFFFCFCFC),
    error = Color(0xFF111111),
    onError = Color(0xFFFAFAFA)
)

private val InkDark = darkColorScheme(
    primary = Color(0xFFF5F5F5),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF2B2B2B),
    onPrimaryContainer = Color(0xFFEDEDED),
    secondary = Color(0xFFC4C4C4),
    onSecondary = Color(0xFF161616),
    secondaryContainer = Color(0xFF262626),
    onSecondaryContainer = Color(0xFFE4E4E4),
    tertiary = Color(0xFF8F8F8F),
    onTertiary = Color(0xFF141414),
    background = Color(0xFF0A0A0A),
    onBackground = Color(0xFFF2F2F2),
    surface = Color(0xFF141414),
    onSurface = Color(0xFFF2F2F2),
    surfaceVariant = Color(0xFF1F1F1F),
    onSurfaceVariant = Color(0xFFADADAD),
    outline = Color(0xFF474747),
    outlineVariant = Color(0xFF2C2C2C),
    inverseSurface = Color(0xFFF2F2F2),
    inverseOnSurface = Color(0xFF0A0A0A),
    error = Color(0xFFF2F2F2),
    onError = Color(0xFF0A0A0A)
)

private val TerraLight = lightColorScheme(
    primary = Color(0xFFB4552D),
    onPrimary = Color(0xFFFFF6EE),
    primaryContainer = Color(0xFFF6D4C2),
    onPrimaryContainer = Color(0xFF3D1405),
    secondary = Color(0xFF7A6A55),
    onSecondary = Color(0xFFFFF8F0),
    secondaryContainer = Color(0xFFEFE0CC),
    onSecondaryContainer = Color(0xFF2A2114),
    tertiary = Color(0xFF947F60),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF3E9),
    onBackground = Color(0xFF241B12),
    surface = Color(0xFFFFFBF5),
    onSurface = Color(0xFF241B12),
    surfaceVariant = Color(0xFFF2E7D6),
    onSurfaceVariant = Color(0xFF554833),
    outline = Color(0xFF8F7E64),
    outlineVariant = Color(0xFFDCCBB2),
    inverseSurface = Color(0xFF241B12),
    inverseOnSurface = Color(0xFFFAF3E9),
    error = Color(0xFFB3493E),
    onError = Color(0xFFFFF4F2)
)

private val TerraDark = darkColorScheme(
    primary = Color(0xFFE8845B),
    onPrimary = Color(0xFF2E1002),
    primaryContainer = Color(0xFF4A2414),
    onPrimaryContainer = Color(0xFFF9DAC6),
    secondary = Color(0xFFD5BFA2),
    onSecondary = Color(0xFF231A0E),
    secondaryContainer = Color(0xFF382C1D),
    onSecondaryContainer = Color(0xFFF0E2CB),
    tertiary = Color(0xFFA08B6C),
    onTertiary = Color(0xFF1B150C),
    background = Color(0xFF161009),
    onBackground = Color(0xFFF2E6D6),
    surface = Color(0xFF1F1710),
    onSurface = Color(0xFFF2E6D6),
    surfaceVariant = Color(0xFF2A2016),
    onSurfaceVariant = Color(0xFFC3B39A),
    outline = Color(0xFF514431),
    outlineVariant = Color(0xFF33291B),
    inverseSurface = Color(0xFFF2E6D6),
    inverseOnSurface = Color(0xFF161009),
    error = Color(0xFFE07A6A),
    onError = Color(0xFF2B110C)
)

val HuvanaStyles = listOf(
    HuvanaStyle(
        "HUVANA_NIGHT", "Huvana Night",
        "Identitas utama: near-black, ivory, amber",
        HuvanaNightLight, HuvanaNightDark,
        flavor = UiFlavor(radiusScale = 1f, dockDefault = "SLIDING", decor = 0)
    ),
    HuvanaStyle(
        "IVORY_DAWN", "Ivory Dawn",
        "Terang hangat, senja warna gading",
        IvoryDawnLight, IvoryDawnDark,
        flavor = UiFlavor(radiusScale = 1.12f, dockDefault = "DOT", decor = 1)
    ),
    HuvanaStyle(
        "NEO_BRUTALISM", "Neo Brutalism",
        "Tebal, kotak, kontras keras warna kuning-pink",
        BrutalLight, BrutalDark, shapesForFlavor(UiFlavor(0.42f, true, "EXPANDING", 2, true)),
        flavor = UiFlavor(0.42f, true, "EXPANDING", 2, true)
    ),
    HuvanaStyle(
        "LIQUID_GLASS", "Liquid Glass",
        "Kaca dingin kebiruan, sudut sangat bulat",
        GlassLight, GlassDark, shapesForFlavor(UiFlavor(1.35f, false, "FLOATING", 3)),
        flavor = UiFlavor(1.35f, false, "FLOATING", 3)
    ),
    HuvanaStyle(
        "MIDNIGHT_GREEN", "Masjid Malam",
        "Hijau gelap dengan aksen emerald",
        MidnightLight, MidnightDark,
        flavor = UiFlavor(0.85f, false, "NOTCH", 3)
    ),
    HuvanaStyle(
        "SAKURA", "Sakura",
        "Pink pastel yang lembut",
        SakuraLight, SakuraDark,
        flavor = UiFlavor(1.22f, false, "SLIDING", 2)
    ),
    HuvanaStyle(
        "PAPER", "Mushaf Paper",
        "Kertas putih, tinta gelap, aksen merah",
        PaperLight, PaperDark,
        flavor = UiFlavor(0.5f, true, "EXPANDING", 1, true)
    ),
    HuvanaStyle(
        "OCEAN_VAPOR", "Ocean Vapor",
        "Senja digital: ungu pudar dan tosca",
        VaporLight, VaporDark, shapesForFlavor(UiFlavor(1.3f, false, "FLOATING", 3)),
        flavor = UiFlavor(1.3f, false, "FLOATING", 3)
    ),
    HuvanaStyle(
        "MONO_INK", "Mono Ink",
        "Hitam-putih murni, dua warna, fokus maksimal",
        InkLight, InkDark,
        flavor = UiFlavor(0.15f, true, "DOT", 4, true)
    ),
    HuvanaStyle(
        "TERRACOTTA", "Terracotta",
        "Tanah liat gurun, hangat dan tenang",
        TerraLight, TerraDark,
        flavor = UiFlavor(0.7f, false, "SLIDING", 1)
    )
)

fun HuvanaStyleOf(key: String): HuvanaStyle =
    HuvanaStyles.firstOrNull { it.key == key } ?: HuvanaStyles.first()

@Composable
fun HuvanaTheme(
    style: HuvanaStyle,
    darkTheme: Boolean,
    highContrast: Boolean = false,
    largeText: Boolean = false,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) style.dark else style.light
    val colors = if (!highContrast) base else if (darkTheme) base.copy(
        onSurfaceVariant = Color.White, outline = Color(0xFF737373), outlineVariant = Color(0xFF525252)
    ) else base.copy(
        onSurfaceVariant = Color.Black, outline = Color(0xFF525252), outlineVariant = Color(0xFF737373)
    )
    val typography = if (!largeText) HuvanaTypography else HuvanaTypography.copy(
        bodyLarge = HuvanaTypography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 27.sp),
        bodyMedium = HuvanaTypography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodySmall = HuvanaTypography.bodySmall.copy(fontSize = 14.sp, lineHeight = 21.sp),
        labelLarge = HuvanaTypography.labelLarge.copy(fontSize = 16.sp),
        labelMedium = HuvanaTypography.labelMedium.copy(fontSize = 14.sp),
        labelSmall = HuvanaTypography.labelSmall.copy(fontSize = 13.sp)
    )
    androidx.compose.runtime.CompositionLocalProvider(
        LocalUiFlavor provides style.flavor
    ) {
        MaterialTheme(
            colorScheme = colors,
            typography = typography,
            shapes = style.shapes,
            content = content
        )
    }
}
