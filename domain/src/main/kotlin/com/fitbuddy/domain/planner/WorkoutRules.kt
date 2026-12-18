package com.fitbuddy.domain.planner

import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SplitType

enum class TargetError { SETS, REPS, REP_RANGE, WEIGHT, REST }

object WorkoutRules {
    const val MAX_PLAN_NAME = 40
    const val MAX_DAY_NAME = 30
    const val MAX_DAYS_PER_PLAN = 7
    const val MAX_EXERCISES_PER_DAY = 20

    val SETS = 1..10
    val REPS = 1..100
    val SECONDS = 5..600
    val WEIGHT_KG = 0.0..500.0
    val REST_SECONDS = 0..600
    val REST_OPTIONS = listOf(30, 45, 60, 90, 120, 180, 240)

    val defaultTargets = ExerciseTargets(sets = 3, repsMin = 8, repsMax = 12, targetWeightKg = null, restSeconds = 90)
    val defaultTimedTargets = ExerciseTargets(3, 20, 40, targetWeightKg = null, restSeconds = 60, measure = Measure.SECONDS)

    fun defaultTargetsFor(measure: Measure): ExerciseTargets = when (measure) {
        Measure.REPS -> defaultTargets
        Measure.SECONDS -> defaultTimedTargets
    }

    fun amountRange(measure: Measure): IntRange = when (measure) {
        Measure.REPS -> REPS
        Measure.SECONDS -> SECONDS
    }

    fun validate(targets: ExerciseTargets): Set<TargetError> = buildSet {
        if (targets.sets !in SETS) add(TargetError.SETS)
        val amount = amountRange(targets.measure)
        if (targets.repsMin !in amount || targets.repsMax !in amount) add(TargetError.REPS)
        if (targets.repsMin > targets.repsMax) add(TargetError.REP_RANGE)
        if (targets.targetWeightKg != null && targets.targetWeightKg !in WEIGHT_KG) add(TargetError.WEIGHT)
        if (targets.restSeconds !in REST_SECONDS) add(TargetError.REST)
    }

    /** Starting days for a new plan; the user renames, adds or removes them freely. */
    fun defaultDayNames(split: SplitType): List<String> = when (split) {
        SplitType.FULL_BODY -> listOf("Full body")
        SplitType.PUSH_PULL_LEGS -> listOf("Push", "Pull", "Legs")
        SplitType.UPPER_LOWER -> listOf("Upper", "Lower")
        SplitType.BRO_SPLIT -> listOf("Chest", "Back", "Shoulders", "Arms", "Legs")
        SplitType.AB_SPLIT -> listOf("Workout A", "Workout B")
        SplitType.CUSTOM -> listOf("Day 1")
    }
}
