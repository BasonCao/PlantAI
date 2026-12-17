package com.basoncao.plantai.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E9E5B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDFF2E4),
    onPrimaryContainer = Color(0xFF173D2C),
    secondary = Color(0xFF5FA877),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE3F1E6),
    onSecondaryContainer = Color(0xFF24402F),
    background = Color(0xFFFCFEFC),
    onBackground = Color(0xFF1E2922),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1E2922),
    surfaceVariant = Color(0xFFEAF5EC),
    onSurfaceVariant = Color(0xFF7A8A7E),
    outline = Color(0xFFE2EDE4),
    outlineVariant = Color(0xFFE9F1EA),
    tertiary = Color(0xFF21665A),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCEFE6),
    onTertiaryContainer = Color(0xFF174A40),
    error = Color(0xFFC2453D)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF91C5A2),
    onPrimary = Color(0xFF10231A),
    primaryContainer = Color(0xFF24402F),
    onPrimaryContainer = Color(0xFFDCEBDD),
    secondary = Color(0xFF789B82),
    onSecondary = Color(0xFF10231A),
    secondaryContainer = Color(0xFF2A3D30),
    onSecondaryContainer = Color(0xFFDCEBDD),
    background = Color(0xFF111A15),
    onBackground = Color(0xFFF1F5F0),
    surface = Color(0xFF1B2820),
    onSurface = Color(0xFFF1F5F0),
    surfaceVariant = Color(0xFF24352B),
    onSurfaceVariant = Color(0xFFA5B2A8),
    outline = Color(0xFF2C3E33),
    outlineVariant = Color(0xFF2C3E33)
)

private val PlantTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 25.sp,
        lineHeight = 31.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        lineHeight = 23.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp
    )
)

/** Italic style for scientific (Latin) plant names. */
val ScientificNameStyle = TextStyle(
    fontFamily = FontFamily.SansSerif,
    fontStyle = FontStyle.Italic,
    fontSize = 14.sp,
    lineHeight = 20.sp
)

private val PlantShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun PlantAITheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = PlantTypography,
        shapes = PlantShapes,
        content = content
    )
}

/**
 * Pastel accents from the iOS-style reference design. The light pastel
 * containers keep dark tinted content, so the same pairs stay readable
 * on both the light and dark themes.
 */
object PlantPastel {
    val YellowContainer = Color(0xFFFDF6E3)
    val YellowTint = Color(0xFFB8860B)
    val GreenContainer = Color(0xFFEEF7E9)
    val GreenTint = Color(0xFF4E8F35)
    val PinkContainer = Color(0xFFFDEEEE)
    val PinkTint = Color(0xFFD96A5A)
    val BlueContainer = Color(0xFFE9F4FB)
    val BlueTint = Color(0xFF3D8BC2)
    val Mint = Color(0xFFEAF5EC)
    val Teal = Color(0xFF21665A)
    val ScanOrange = Color(0xFFEF8F3C)
    val Heart = Color(0xFFF26D6D)
}
