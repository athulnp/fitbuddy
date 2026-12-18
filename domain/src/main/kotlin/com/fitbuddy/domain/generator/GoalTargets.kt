package com.fitbuddy.domain.generator

import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MovementPattern

/**
 * Starting targets per goal. Deliberately conservative: beginners never get more
 * than three sets, no target weight is ever set, and every rest value is one of
 * the planner's rest options so the targets dialog can show it.
 */
internal object GoalTargets {

    private fun targets(sets: Int, repsMin: Int, repsMax: Int, restSeconds: Int) =
        ExerciseTargets(sets, repsMin, repsMax, targetWeightKg = null, restSeconds = restSeconds)

    private val mobility = targets(2, 8, 10, 30)
    private val mobilityTimed = targets(2, 20, 40, 30).copy(measure = Measure.SECONDS)

    fun main(goal: FitnessGoal, experience: ExperienceLevel): ExerciseTargets {
        val beginner = experience == ExperienceLevel.BEGINNER
        return when (goal) {
            FitnessGoal.GET_STRONGER -> if (beginner) targets(3, 6, 8, 120) else targets(4, 4, 6, 180)
            FitnessGoal.BUILD_MUSCLE -> if (beginner) targets(3, 8, 12, 90) else targets(4, 6, 10, 120)
            FitnessGoal.LOSE_FAT -> targets(3, 10, 15, 60)
            FitnessGoal.IMPROVE_ENDURANCE -> if (beginner) targets(2, 12, 15, 45) else targets(3, 15, 20, 45)
            FitnessGoal.GENERAL_FITNESS -> targets(3, 8, 12, 90)
            FitnessGoal.MOBILITY -> targets(2, 10, 12, 60)
        }
    }

    fun accessory(goal: FitnessGoal): ExerciseTargets = when (goal) {
        FitnessGoal.GET_STRONGER -> targets(3, 8, 10, 90)
        FitnessGoal.BUILD_MUSCLE -> targets(3, 10, 12, 60)
        FitnessGoal.LOSE_FAT -> targets(3, 12, 15, 45)
        FitnessGoal.IMPROVE_ENDURANCE -> targets(2, 15, 20, 45)
        FitnessGoal.GENERAL_FITNESS -> targets(3, 10, 12, 60)
        FitnessGoal.MOBILITY -> targets(2, 10, 12, 60)
    }

    private fun conditioning(experience: ExperienceLevel) =
        targets(if (experience == ExperienceLevel.BEGINNER) 2 else 3, 15, 20, 45)

    /** Holds and cardio machines are timed: the set count and rest follow the goal, the amount is seconds. */
    private fun timed(base: ExerciseTargets, seconds: IntRange) =
        base.copy(repsMin = seconds.first, repsMax = seconds.last, measure = Measure.SECONDS)

    fun forSlot(role: SlotRole, exercise: Exercise, goal: FitnessGoal, experience: ExperienceLevel): ExerciseTargets {
        val isTimed = exercise.measure == Measure.SECONDS
        return when {
            exercise.movementPattern == MovementPattern.MOBILITY -> if (isTimed) mobilityTimed else mobility
            exercise.movementPattern == MovementPattern.CARDIO ->
                if (isTimed) timed(conditioning(experience), 30..60) else conditioning(experience)
            role == SlotRole.MAIN -> main(goal, experience).let { if (isTimed) timed(it, 20..40) else it }
            else -> accessory(goal).let { if (isTimed) timed(it, 20..40) else it }
        }
    }
}
