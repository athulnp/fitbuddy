package com.fitbuddy.domain.generator

import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.planner.ScheduleWarning
import java.time.DayOfWeek

/**
 * Conservative, tunable limits. Kept as data rather than constants inside the
 * engine so the rules are visible in one place and tests can vary them.
 */
data class GeneratorRules(
    val defaultSessionsPerWeek: Int = 3,
    val defaultSessionMinutes: Int = 45,
    /** Beginners recover better with fewer sessions; extra requested days become rest days. */
    val maxSessionsBeginner: Int = 4,
    /** Always leaves at least one rest day. */
    val maxSessions: Int = 6,
    val minExercisesPerDay: Int = 2,
    /** Below this many usable exercises a plan would be mostly gaps, so generation stops. */
    val minCompatibleExercises: Int = 4,
    /** Large muscles trained within this many days are treated as still recovering. */
    val recoveryDays: Int = 2,
    /** "Try another variation" rotates among this many best candidates per slot. */
    val variationPool: Int = 3,
    val minSetsWhenShortOnTime: Int = 2,
)

/** One recent session's main muscles. History arrives in M6; until then the list is empty. */
data class RecentTraining(val daysAgo: Int, val muscles: Set<MuscleGroup>)

data class GeneratorInput(
    val goal: FitnessGoal,
    val experience: ExperienceLevel,
    /** Null means bodyweight only. */
    val location: WorkoutLocation?,
    val sessionsPerWeek: Int,
    val sessionMinutes: Int,
    val avoidedMovements: Set<MovementPattern> = emptySet(),
    val excludedExerciseIds: Set<String> = emptySet(),
    val focusMuscles: Set<MuscleGroup> = emptySet(),
    val recentTraining: List<RecentTraining> = emptyList(),
    /** 0 gives the best match; each increment picks the next-best candidates. */
    val variation: Int = 0,
) {
    companion object {
        /** When several goals are chosen, the most demanding one sets the targets. */
        val GOAL_PRIORITY = listOf(
            FitnessGoal.GET_STRONGER,
            FitnessGoal.BUILD_MUSCLE,
            FitnessGoal.LOSE_FAT,
            FitnessGoal.IMPROVE_ENDURANCE,
            FitnessGoal.MOBILITY,
            FitnessGoal.GENERAL_FITNESS,
        )

        /** Fills unanswered profile questions with conservative defaults (a missing experience level means beginner). */
        fun fromProfile(profile: UserProfile?, location: WorkoutLocation?, rules: GeneratorRules = GeneratorRules()) = GeneratorInput(
            goal = GOAL_PRIORITY.firstOrNull { it in profile?.goals.orEmpty() } ?: FitnessGoal.GENERAL_FITNESS,
            experience = profile?.experience ?: ExperienceLevel.BEGINNER,
            location = location,
            sessionsPerWeek = profile?.daysPerWeek ?: rules.defaultSessionsPerWeek,
            sessionMinutes = profile?.sessionMinutes ?: rules.defaultSessionMinutes,
            avoidedMovements = profile?.avoidedMovements.orEmpty(),
            focusMuscles = profile?.preferredMuscles.orEmpty(),
        )
    }
}

sealed interface GenerationResult {
    data class Success(val plan: GeneratedPlan) : GenerationResult

    /** Too little matches the equipment and limits to build a useful plan. */
    data class TooFewExercises(val compatible: Int, val required: Int) : GenerationResult
}

data class GeneratedPlan(
    val splitType: SplitType,
    val days: List<DayDraft>,
    /** Suggested weekday for each session, as an index into [days]. */
    val schedule: Map<DayOfWeek, Int>,
    val notes: List<GenerationNote>,
    val warnings: List<GenerationWarning>,
) {
    fun toDraft(name: String, locationId: Long?) = PlanDraft(name, splitType, locationId, days)
}

/** Why the plan looks the way it does. Structured so the app can word and translate it. */
sealed interface GenerationNote {
    data class Structure(val split: SplitType, val sessionsPerWeek: Int) : GenerationNote

    /** [beginnerLimit] false means the cap keeps one rest day. */
    data class SessionsCapped(val requested: Int, val used: Int, val beginnerLimit: Boolean) : GenerationNote

    data class EquipmentMatch(val compatible: Int, val total: Int) : GenerationNote
    data class AvoidedMovements(val patterns: Set<MovementPattern>) : GenerationNote
    data class ExcludedExercises(val count: Int) : GenerationNote
    data object BeginnerFriendly : GenerationNote
    data class FocusMuscles(val muscles: Set<MuscleGroup>) : GenerationNote
    data class Targets(val goal: FitnessGoal, val main: ExerciseTargets, val accessory: ExerciseTargets) : GenerationNote
    data class TrimmedForTime(val sessionMinutes: Int) : GenerationNote

    /** The week starts with [firstDay] because [recovering] were trained recently. */
    data class RecoveryOrder(val firstDay: String, val recovering: Set<MuscleGroup>) : GenerationNote

    /** Weights are left for the user to choose; the generator never prescribes loads. */
    data object NoTargetWeights : GenerationNote
}

sealed interface GenerationWarning {
    /** No usable exercise was found for these muscles; more equipment would fill the gap. */
    data class MissingMuscles(val muscles: Set<MuscleGroup>) : GenerationWarning
    data class ShortDay(val dayName: String, val exercises: Int) : GenerationWarning
    data class OverTime(val dayName: String, val minutes: Int, val available: Int) : GenerationWarning

    /** Every structure overlaps with muscles that are still recovering. */
    data class StillRecovering(val muscles: Set<MuscleGroup>) : GenerationWarning
    data class Schedule(val warning: ScheduleWarning) : GenerationWarning
}
