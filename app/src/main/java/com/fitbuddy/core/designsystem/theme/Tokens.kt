package com.fitbuddy.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Horizontal gutter for every screen. */
    val screenGutter = lg
}

object TouchTarget {
    val minimum = 48.dp

    /** Main and secondary buttons. */
    val button = 52.dp

    /** Primary controls during an active workout are larger for sweaty, one-handed use. */
    val workoutControl = 64.dp
}

object Elevation {
    val none = 0.dp
    val raised = 2.dp
}

internal val FitBuddyShapes = Shapes(
    // Text fields use extraSmall, so it is rounder than its name.
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)
