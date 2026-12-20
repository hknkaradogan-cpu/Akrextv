package com.akrex.tv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object AkrexColors {
    val Black = Color(0xFF02050E)
    val Navy = Color(0xFF07122B)
    val NavyLight = Color(0xFF0C1C3F)
    val Card = Color(0xFF0B1633)
    val CardBorder = Color(0xFF1C3566)
    val Electric = Color(0xFF1E90FF)
    val ElectricLight = Color(0xFF4FC3FF)
    val Cyan = Color(0xFF00D4FF)
    val Live = Color(0xFFE53935)
    val TextPrimary = Color(0xFFF2F6FF)
    val TextSecondary = Color(0xFF9DB0D6)
    val Gold = Color(0xFFFFC94D)

    val BackgroundBrush = Brush.verticalGradient(listOf(Navy, Black, Color(0xFF030915)))
    val CardBrush = Brush.verticalGradient(listOf(Color(0xFF0F2148), Color(0xFF09142E)))
    val ElectricBrush = Brush.horizontalGradient(listOf(Color(0xFF0A6CFF), Cyan))
    val ChromeBrush = Brush.verticalGradient(listOf(Color.White, Color(0xFFC9D3E6), Color(0xFF8E9BB5)))
}

private val scheme = darkColorScheme(
    primary = AkrexColors.Electric,
    onPrimary = Color.White,
    secondary = AkrexColors.Cyan,
    background = AkrexColors.Black,
    onBackground = AkrexColors.TextPrimary,
    surface = AkrexColors.Navy,
    onSurface = AkrexColors.TextPrimary,
    surfaceVariant = AkrexColors.Card,
    onSurfaceVariant = AkrexColors.TextSecondary,
    surfaceContainer = AkrexColors.Navy,
    surfaceContainerHigh = AkrexColors.NavyLight,
    outline = AkrexColors.CardBorder,
    error = AkrexColors.Live,
)

private val typography = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, letterSpacing = 0.5.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 21.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 13.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 11.sp, fontFamily = FontFamily.SansSerif),
)

@Composable
fun AkrexTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
