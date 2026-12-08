package com.example.hrmonitor.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val BgBlack = Color(0xFF000000)
val Orange = Color(0xFFFF6A00)
val OrangeLight = Color(0xFFFFA040)
val OrangeDeep = Color(0xFFE64A19)
val OrangeDim = Color(0xFF7A3A10)
val TextSecondary = Color(0xFFB0B0B0)
val DangerRed = Color(0xFFFF1744)

private val Scheme = darkColorScheme(
    primary = Orange,
    onPrimary = Color.Black,
    primaryContainer = OrangeDim,
    onPrimaryContainer = Color.White,
    secondary = OrangeLight,
    onSecondary = Color.Black,
    background = BgBlack,
    onBackground = Color.White,
    surface = Color(0xFF121212),
    onSurface = Color.White,
    onSurfaceVariant = TextSecondary,
    outline = OrangeDim,
    error = DangerRed
)

@Composable
fun HeartRateTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, content = content)
}
