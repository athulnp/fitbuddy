package com.fitbuddy.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val FitBuddyDarkColorScheme = darkColorScheme(
    primary = FitBuddyColors.Accent,
    onPrimary = FitBuddyColors.OnAccent,
    primaryContainer = FitBuddyColors.AccentContainer,
    onPrimaryContainer = FitBuddyColors.OnAccentContainer,
    secondary = FitBuddyColors.Accent,
    onSecondary = FitBuddyColors.OnAccent,
    secondaryContainer = FitBuddyColors.AccentContainer,
    onSecondaryContainer = FitBuddyColors.OnAccentContainer,
    background = FitBuddyColors.Background,
    onBackground = FitBuddyColors.TextPrimary,
    surface = FitBuddyColors.Surface,
    onSurface = FitBuddyColors.TextPrimary,
    surfaceVariant = FitBuddyColors.SurfaceRaised,
    onSurfaceVariant = FitBuddyColors.TextSecondary,
    surfaceContainer = FitBuddyColors.Surface,
    surfaceContainerLowest = FitBuddyColors.Background,
    surfaceContainerLow = FitBuddyColors.Surface,
    surfaceContainerHigh = FitBuddyColors.SurfaceRaised,
    surfaceContainerHighest = FitBuddyColors.SurfaceHighest,
    outline = FitBuddyColors.Outline,
    outlineVariant = FitBuddyColors.OutlineSoft,
    error = FitBuddyColors.Error,
    onError = FitBuddyColors.OnError,
)

/** Dark-only by design; dynamic colour is off so the brand stays consistent across devices. */
@Composable
fun FitBuddyTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FitBuddyDarkColorScheme,
        typography = FitBuddyTypography,
        shapes = FitBuddyShapes,
        content = content,
    )
}
