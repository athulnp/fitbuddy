package com.fitbuddy.domain.model

enum class SplitType { FULL_BODY, PUSH_PULL_LEGS, UPPER_LOWER, BRO_SPLIT, AB_SPLIT, CUSTOM }

/** Intended training. Sessions (M6) copy what they need, so editing a plan never rewrites history. */
data class WorkoutPlan(
    val id: Long,
    val name: String,
    val splitType: SplitType,
    /** Where the plan is meant to be done; null when the location was deleted or never set. */
    val locationId: Long?,
    val days: List<WorkoutDay>,
)

data class WorkoutDay(
    val id: Long,
    val planId: Long,
    val name: String,
    val exercises: List<PlannedExercise>,
)

data class PlannedExercise(
    val id: Long,
    val exerciseId: String,
    val targets: ExerciseTargets,
)

/**
 * Weight is stored in kg; null means "no target weight" (bodyweight or not decided).
 * With [Measure.SECONDS], [repsMin] and [repsMax] are seconds per set.
 */
data class ExerciseTargets(
    val sets: Int,
    val repsMin: Int,
    val repsMax: Int,
    val targetWeightKg: Double?,
    val restSeconds: Int,
    val measure: Measure = Measure.REPS,
)

/** A complete plan that is not saved yet, such as a generated one. */
data class PlanDraft(
    val name: String,
    val splitType: SplitType,
    val locationId: Long?,
    val days: List<DayDraft>,
)

data class DayDraft(
    val name: String,
    val exercises: List<ExerciseDraft>,
)

data class ExerciseDraft(
    val exerciseId: String,
    val targets: ExerciseTargets,
)
