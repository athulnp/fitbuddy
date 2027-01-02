package com.fitbuddy.core.designsystem.theme

import androidx.compose.ui.graphics.Color

// Near-black canvas, cards stepping up in lightness, one vivid green accent for actions and progress.
internal object FitBuddyColors {
    val Background = Color(0xFF0D0F12)
    val Surface = Color(0xFF171A1F)
    val SurfaceRaised = Color(0xFF23282F)
    val SurfaceHighest = Color(0xFF2E343D)

    /** Edges that must be seen, such as text fields: at least 3:1 against the background. */
    val Outline = Color(0xFF6A7280)

    /** Hairlines between rows and around cards: decoration only. */
    val OutlineSoft = Color(0xFF2A2F37)

    val TextPrimary = Color(0xFFF2F4F7)
    val TextSecondary = Color(0xFFABB2BD)

    val Accent = Color(0xFF6EE787)
    val OnAccent = Color(0xFF06210E)
    val AccentContainer = Color(0xFF173A22)
    val OnAccentContainer = Color(0xFFB9F6C6)

    val Error = Color(0xFFFF8F84)
    val OnError = Color(0xFF3A0B06)
}

/**
 * Data marks in charts. The accent is too light for marks on the dark surface; this
 * green passes the dataviz checks there (OKLCH lightness 0.48–0.67, contrast >= 3:1).
 */
val ChartMark = Color(0xFF3FA35A)

/** Personal records only, so a gold mark always means the same thing. */
val RecordGold = Color(0xFFF5C451)

/** The body map: the figure, a muscle at rest, and a muscle that helps. Main muscles use the accent. */
object BodyMapColors {
    val figure = Color(0xFF282D35)
    val resting = Color(0xFF424A56)
    val helping = Color(0xFF2F7D4A)
}
