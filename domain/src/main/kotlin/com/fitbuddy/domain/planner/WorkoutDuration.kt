package com.fitbuddy.domain.planner

import com.fitbuddy.domain.model.ExerciseTargets
import kotlin.math.ceil

/**
 * Rough session length: time under tension per set, the planned rest between
 * sets, and a changeover between exercises. Good enough to compare with the
 * user's available time; the generator (M5) uses the same estimate.
 */
object WorkoutDuration {
    const val SECONDS_PER_REP = 3
    const val SECONDS_BETWEEN_EXERCISES = 60

    fun estimateSeconds(exercises: List<ExerciseTargets>): Int = exercises.sumOf { targets ->
        val averageReps = (targets.repsMin + targets.repsMax) / 2.0
        val work = targets.sets * averageReps * SECONDS_PER_REP
        val rest = (targets.sets - 1).coerceAtLeast(0) * targets.restSeconds
        (work + rest).toInt()
    } + (exercises.size - 1).coerceAtLeast(0) * SECONDS_BETWEEN_EXERCISES

    fun estimateMinutes(exercises: List<ExerciseTargets>): Int = ceil(estimateSeconds(exercises) / 60.0).toInt()
}
