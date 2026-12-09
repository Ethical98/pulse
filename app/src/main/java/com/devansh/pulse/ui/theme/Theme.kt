package com.devansh.pulse.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object PulseColors {
    val Bg = Color(0xFF0B0F14)
    val Surface = Color(0xFF151B23)
    val SurfaceHi = Color(0xFF1E2630)
    val Line = Color(0xFF2A3440)
    val Text = Color(0xFFF2F5F8)
    val Muted = Color(0xFF8D99A6)

    val Green = Color(0xFF16EC8E)
    val Yellow = Color(0xFFFFD43B)
    val Red = Color(0xFFFF3B5C)
    val Strain = Color(0xFF2E9BFF)
    val Sleep = Color(0xFF9D8CFF)
    val Calories = Color(0xFFFF8A3D)
    val Steps = Color(0xFF3DDCFF)
    val Stress = Color(0xFFFF6FB1)

    val Deep = Color(0xFF5B4BDB)
    val Rem = Color(0xFF39B8FF)
    val Light = Color(0xFFA7B6FF)
    val Awake = Color(0xFFFF9F6B)

    val Zones = listOf(Color(0xFF7FB3D5), Color(0xFF16EC8E), Color(0xFFFFD43B), Color(0xFFFF8A3D), Color(0xFFFF3B5C))

    fun recovery(score: Int?): Color = when {
        score == null -> Muted
        score >= 67 -> Green
        score >= 34 -> Yellow
        else -> Red
    }
}

private val scheme = darkColorScheme(
    primary = PulseColors.Green,
    onPrimary = Color.Black,
    secondary = PulseColors.Strain,
    background = PulseColors.Bg,
    onBackground = PulseColors.Text,
    surface = PulseColors.Surface,
    onSurface = PulseColors.Text,
    surfaceVariant = PulseColors.SurfaceHi,
    onSurfaceVariant = PulseColors.Muted,
    outline = PulseColors.Line,
    surfaceContainer = PulseColors.Surface,
    surfaceContainerHigh = PulseColors.SurfaceHi,
)

private val type = Typography(
    displaySmall = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp),
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp),
)

@Composable
fun PulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
