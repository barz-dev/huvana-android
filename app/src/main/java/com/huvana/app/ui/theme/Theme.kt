package com.huvana.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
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

val HuvanaShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

private val LightColors = lightColorScheme(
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

private val DarkColors = darkColorScheme(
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

@Composable
fun HuvanaTheme(
    darkTheme: Boolean,
    highContrast: Boolean = false,
    largeText: Boolean = false,
    content: @Composable () -> Unit
) {
    val base = if (darkTheme) DarkColors else LightColors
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
    MaterialTheme(
        colorScheme = colors,
        typography = typography,
        shapes = HuvanaShapes,
        content = content
    )
}
