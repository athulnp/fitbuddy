package com.fitbuddy.feature.planner

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.fitbuddy.R
import com.fitbuddy.core.designsystem.component.labelRes
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WeightConversion
import com.fitbuddy.domain.model.WeightUnit
import java.util.Locale
import kotlin.math.roundToInt

/** Shows whole numbers without decimals and everything else to one decimal place. */
fun formatWeightNumber(value: Double): String {
    val rounded = (value * 10).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else String.format(Locale.getDefault(), "%.1f", rounded)
}

@Composable
fun unitLabel(unit: WeightUnit): String = stringResource(
    when (unit) {
        WeightUnit.KG -> R.string.unit_kg_short
        WeightUnit.LB -> R.string.unit_lb_short
    },
)

@Composable
fun weightText(kg: Double, unit: WeightUnit): String =
    "${formatWeightNumber(WeightConversion.fromKg(kg, unit))} ${unitLabel(unit)}"

@Composable
fun restText(seconds: Int): String = when {
    seconds < 60 -> stringResource(R.string.targets_seconds, seconds)
    seconds % 60 == 0 -> stringResource(R.string.targets_minutes, seconds / 60)
    else -> stringResource(R.string.targets_minutes_seconds, seconds / 60, seconds % 60)
}

fun repsText(targets: ExerciseTargets): String =
    if (targets.repsMin == targets.repsMax) "${targets.repsMin}" else "${targets.repsMin}–${targets.repsMax}"

/** Reps as "8–12", seconds as "20–40 s". */
@Composable
fun amountText(targets: ExerciseTargets): String =
    if (targets.measure == Measure.SECONDS) stringResource(R.string.targets_seconds_range, repsText(targets)) else repsText(targets)

@Composable
fun targetsText(targets: ExerciseTargets, unit: WeightUnit): String {
    val weight = targets.targetWeightKg
    return if (weight == null) {
        stringResource(R.string.targets_summary, targets.sets, amountText(targets), restText(targets.restSeconds))
    } else {
        stringResource(R.string.targets_summary_weight, targets.sets, amountText(targets), weightText(weight, unit), restText(targets.restSeconds))
    }
}

@Composable
fun muscleList(muscles: Set<MuscleGroup>): String =
    MuscleGroup.entries.filter { it in muscles }.map { stringResource(it.labelRes()) }.joinToString(", ")
