package com.fitbuddy.feature.library

import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import com.fitbuddy.R
import com.fitbuddy.domain.model.MovementPattern

/** Bundled vector per movement pattern: list thumbnail, detail picture and the offline fallback. */
@DrawableRes
fun MovementPattern.illustrationRes(): Int = when (this) {
    MovementPattern.PUSH -> R.drawable.ill_push
    MovementPattern.PULL -> R.drawable.ill_pull
    MovementPattern.SQUAT -> R.drawable.ill_squat
    MovementPattern.HINGE -> R.drawable.ill_hinge
    MovementPattern.LUNGE -> R.drawable.ill_lunge
    MovementPattern.CARRY -> R.drawable.ill_carry
    MovementPattern.ROTATION -> R.drawable.ill_rotation
    MovementPattern.ANTI_ROTATION -> R.drawable.ill_anti_rotation
    MovementPattern.CARDIO -> R.drawable.ill_cardio
    MovementPattern.MOBILITY -> R.drawable.ill_mobility
}

/** Decorative by default: the exercise name next to it already describes it. */
@Composable
fun ExerciseIllustration(
    pattern: MovementPattern,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Icon(painterResource(pattern.illustrationRes()), contentDescription = contentDescription, tint = tint, modifier = modifier)
}
