package com.miopet.app.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object MioColors {
    val Green = Color(0xFF1E9E55)
    val GreenDark = Color(0xFF0F7A3E)
    val Mint = Color(0xFFEAF7EF)
    val MintCard = Color(0xFFDDF3E6)
    val Page = Color(0xFFF5FBF7)
    val Yellow = Color(0xFFFFF4D6)
    val YellowDark = Color(0xFFF2B01E)
    val Blue = Color(0xFFE6F2FF)
    val BlueDark = Color(0xFF2F80ED)
    val Pink = Color(0xFFFDECEC)
    val PinkDark = Color(0xFFE5484D)
    val Purple = Color(0xFFF1EAFE)
    val Ink = Color(0xFF1F2937)
    val Muted = Color(0xFF6B7280)
    val Line = Color(0xFFE5E7EB)
    val Warn = Color(0xFFFFF1E0)
    val WarnDark = Color(0xFFD97706)
}

private val scheme = lightColorScheme(
    primary = MioColors.Green,
    onPrimary = Color.White,
    primaryContainer = MioColors.MintCard,
    onPrimaryContainer = MioColors.GreenDark,
    secondary = MioColors.GreenDark,
    background = MioColors.Page,
    onBackground = MioColors.Ink,
    surface = Color.White,
    onSurface = MioColors.Ink,
    surfaceVariant = MioColors.Mint,
    onSurfaceVariant = MioColors.Muted,
    outline = MioColors.Line,
    error = MioColors.PinkDark
)

private val typography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, lineHeight = 32.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp)
)

private val shapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp)
)

@Composable
fun MioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}
