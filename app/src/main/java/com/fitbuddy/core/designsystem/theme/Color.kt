package com.fitbuddy.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// Charcoal surfaces stepping up in lightness, one restrained green accent.
internal object FitBuddyColors {
    val Background = Color(0xFF121417)
    val Surface = Color(0xFF1B1E23)
    val SurfaceRaised = Color(0xFF252930)
    val Outline = Color(0xFF343943)

    val TextPrimary = Color(0xFFECEEF1)
    val TextSecondary = Color(0xFFA2A8B3)

    val Accent = Color(0xFF7BD88F)
    val OnAccent = Color(0xFF0B1F12)
    val AccentContainer = Color(0xFF1F3A27)
    val OnAccentContainer = Color(0xFFB8F0C4)

    val Error = Color(0xFFF2867B)
    val OnError = Color(0xFF3A0B06)
}

/**
 * Data marks in charts. The accent is too light for marks on the dark surface; this
 * green passes the dataviz checks there (OKLCH lightness 0.48–0.67, contrast >= 3:1).
 */
val ChartMark = Color(0xFF3FA35A)
