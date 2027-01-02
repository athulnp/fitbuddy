package com.fitbuddy.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Digits of equal width, so timers and counters do not jitter as they change. */
private const val TABULAR = "tnum"

private fun TextStyle.strong(weight: FontWeight, tracking: Double = 0.0) = copy(fontWeight = weight, letterSpacing = tracking.em)

// System font only: no bundled or downloaded font files, which keeps size and startup down.
// Hierarchy comes from weight: bold titles set tight, regular body text.
internal val FitBuddyTypography = Typography().run {
    copy(
        displaySmall = displaySmall.strong(FontWeight.Bold, -0.02).copy(fontFeatureSettings = TABULAR),
        headlineMedium = headlineMedium.strong(FontWeight.Bold, -0.02),
        headlineSmall = headlineSmall.strong(FontWeight.Bold, -0.015).copy(fontFeatureSettings = TABULAR),
        titleLarge = titleLarge.strong(FontWeight.Bold, -0.01),
        titleMedium = titleMedium.strong(FontWeight.SemiBold),
        titleSmall = titleSmall.strong(FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        bodySmall = bodySmall.copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.strong(FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontWeight = FontWeight.Medium, letterSpacing = 0.01.em),
    )
}
