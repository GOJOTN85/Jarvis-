package com.gojo.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val GojoBlue = Color(0xFF4F7BFF)
val GojoViolet = Color(0xFF8B5CF6)
val GojoCyan = Color(0xFF67E8F9)
val GojoBg = Color(0xFF05060D)
val GojoSurface = Color(0xFF0D1020)
val GojoText = Color(0xFFE8F0FF)
val GojoMuted = Color(0xFF8FA3C8)
val GojoDanger = Color(0xFFFF6B8A)
val GojoOk = Color(0xFF7CF7C4)

private val GojoColors = darkColorScheme(
    primary = GojoBlue,
    onPrimary = Color.White,
    secondary = GojoViolet,
    onSecondary = Color.White,
    tertiary = GojoCyan,
    background = GojoBg,
    onBackground = GojoText,
    surface = GojoSurface,
    onSurface = GojoText,
    surfaceVariant = Color(0xFF161A2E),
    onSurfaceVariant = GojoMuted,
    error = GojoDanger,
)

@Composable
fun GojoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GojoColors, typography = Typography(), content = content)
}
