package com.pocketfl.daw.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object FlColors {
    val BgCanvas = Color(0xFF171B21)
    val BgSurface = Color(0xFF212730)
    val BgElevated = Color(0xFF2B3340)
    val BgPanelHeader = Color(0xFF1C222B)
    val Border = Color(0xFF394454)
    val BorderSubtle = Color(0xFF2E3745)

    val Orange = Color(0xFFFF7A1A)
    val OrangeGlow = Color(0xFFFF9B4A)
    val GreenLed = Color(0xFF3DDC84)
    val Cyan = Color(0xFF38BDF8)
    val Purple = Color(0xFFA855F7)
    val Yellow = Color(0xFFFACC15)
    val Red = Color(0xFFEF4444)

    val StepGroupA = Color(0xFF37414E)
    val StepGroupB = Color(0xFF563B42)
    val StepActiveA = Color(0xFFD7E2EC)
    val StepActiveB = Color(0xFFFFB284)

    val TextPrimary = Color(0xFFEDF2F7)
    val TextSecondary = Color(0xFF9AA7B8)
    val TextMuted = Color(0xFF6B7788)
}

private val FlDarkScheme = darkColorScheme(
    primary = FlColors.Orange,
    onPrimary = Color(0xFF121417),
    secondary = FlColors.GreenLed,
    onSecondary = Color(0xFF121417),
    tertiary = FlColors.Cyan,
    background = FlColors.BgCanvas,
    onBackground = FlColors.TextPrimary,
    surface = FlColors.BgSurface,
    onSurface = FlColors.TextPrimary,
    surfaceVariant = FlColors.BgElevated,
    onSurfaceVariant = FlColors.TextSecondary,
    outline = FlColors.Border,
    error = FlColors.Red
)

@Composable
fun PocketFlTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FlDarkScheme,
        content = content
    )
}
