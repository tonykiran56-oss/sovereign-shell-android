package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SovereignDarkColorScheme = darkColorScheme(
    primary = CyanElectric,
    onPrimary = ObsidianBg,
    primaryContainer = CyanTealDark,
    onPrimaryContainer = CyanElectric,
    secondary = GoldAmber,
    onSecondary = ObsidianBg,
    secondaryContainer = ColorTokens.AmberContainer,
    onSecondaryContainer = GoldAmber,
    tertiary = EmeraldOk,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianCardBorder,
    outlineVariant = TextMuted,
    error = CoralError,
    onError = ObsidianBg
)

private object ColorTokens {
    val AmberContainer = androidx.compose.ui.graphics.Color(0xFF2B220B)
}

@Composable
fun SovereignShellTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SovereignDarkColorScheme,
        typography = SovereignTypography,
        content = content
    )
}
