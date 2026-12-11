package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val StandardOledColorScheme = darkColorScheme(
    primary = AssistantBlueAccent,
    onPrimary = TrueBlack,
    secondary = AssistantCyanAccent,
    onSecondary = TrueBlack,
    background = TrueBlack,
    onBackground = TextPrimaryDark,
    surface = SurfaceDark,
    onSurface = TextPrimaryDark,
    surfaceVariant = SurfaceCardDark,
    onSurfaceVariant = TextSecondaryDark,
    outline = Color.Transparent,
    outlineVariant = Color.Transparent
)

@Composable
fun EyeAssistantTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = StandardOledColorScheme,
        typography = EyeAssistantTypography,
        content = content
    )
}
