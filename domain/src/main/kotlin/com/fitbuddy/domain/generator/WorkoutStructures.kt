package com.fitbuddy.domain.generator

import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MovementPattern.ANTI_ROTATION
import com.fitbuddy.domain.model.MovementPattern.CARRY
import com.fitbuddy.domain.model.MovementPattern.HINGE
import com.fitbuddy.domain.model.MovementPattern.LUNGE
import com.fitbuddy.domain.model.MovementPattern.PULL
import com.fitbuddy.domain.model.MovementPattern.PUSH
import com.fitbuddy.domain.model.MovementPattern.ROTATION
import com.fitbuddy.domain.model.MovementPattern.SQUAT
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.MuscleGroup.BACK
import com.fitbuddy.domain.model.MuscleGroup.BICEPS
import com.fitbuddy.domain.model.MuscleGroup.CALVES
import com.fitbuddy.domain.model.MuscleGroup.CHEST
import com.fitbuddy.domain.model.MuscleGroup.CORE
import com.fitbuddy.domain.model.MuscleGroup.GLUTES
import com.fitbuddy.domain.model.MuscleGroup.HAMSTRINGS
import com.fitbuddy.domain.model.MuscleGroup.QUADRICEPS
import com.fitbuddy.domain.model.MuscleGroup.SHOULDERS
import com.fitbuddy.domain.model.MuscleGroup.TRICEPS
import com.fitbuddy.domain.model.SplitType
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY

internal enum class SlotRole { WARM_UP, MAIN, ACCESSORY, FINISHER }

/** What a slot asks for; a null [muscle] matches any exercise with one of the [patterns]. */
internal data class SlotTarget(val muscle: MuscleGroup?, val patterns: Set<MovementPattern>) {
    fun matches(exercise: Exercise) =
        (muscle == null || muscle in exercise.primaryMuscles) && exercise.movementPattern in patterns
}

/** [targets] are tried in order; the first one with a usable exercise wins. */
internal data class Slot(val role: SlotRole, val targets: List<SlotTarget>) {
    val muscle: MuscleGroup? get() = targets.first().muscle
}

internal data class DayTemplate(val name: String, val slots: List<Slot>) {
    val muscles: Set<MuscleGroup> get() = slots.mapNotNullTo(mutableSetOf()) { it.muscle }

    /** Muscles this day may work; legs count as one region because leg exercises share them. */
    val region: Set<MuscleGroup>
        get() = if (muscles.any { it in LEGS }) muscles + LEGS else muscles

    private companion object {
        val LEGS = setOf(MuscleGroup.QUADRICEPS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES)
    }
}

/** The split, its day templates, and which template each weekly session uses. */
internal data class WorkoutStructure(
    val split: SplitType,
    val templates: List<DayTemplate>,
    val sessionTemplates: List<Int>,
)

internal object WorkoutStructures {

    val STRENGTH_PATTERNS: Set<MovementPattern> = MovementPattern.entries.toSet() - MovementPattern.CARDIO - MovementPattern.MOBILITY

    private fun target(muscle: MuscleGroup, vararg patterns: MovementPattern) = SlotTarget(muscle, patterns.toSet())
    private fun main(vararg targets: SlotTarget) = Slot(SlotRole.MAIN, targets.toList())
    private fun accessory(vararg targets: SlotTarget) = Slot(SlotRole.ACCESSORY, targets.toList())

    private val squat = target(QUADRICEPS, SQUAT)
    private val lunge = target(QUADRICEPS, LUNGE)
    private val hinge = arrayOf(target(HAMSTRINGS, HINGE), target(GLUTES, HINGE))
    private val chest = target(CHEST, PUSH)
    private val back = target(BACK, PULL)
    private val shoulders = target(SHOULDERS, PUSH)
    private val triceps = target(TRICEPS, PUSH)
    private val biceps = target(BICEPS, PULL)
    private val calves = target(CALVES, SQUAT)
    private val core = target(CORE, ANTI_ROTATION, ROTATION, CARRY)

    // Slots are in priority order: when time is short, accessories go first, from the end.
    private val fullBody = DayTemplate(
        "Full body",
        listOf(main(squat), main(chest), main(back), accessory(*hinge), accessory(shoulders), accessory(core)),
    )
    private val fullBodyA = DayTemplate(
        "Full body A",
        listOf(main(squat), main(chest), main(back), accessory(shoulders), accessory(biceps), accessory(core)),
    )
    private val fullBodyB = DayTemplate(
        "Full body B",
        listOf(main(*hinge), main(back), main(shoulders), accessory(lunge), accessory(chest), accessory(core)),
    )
    private val push = DayTemplate(
        "Push",
        listOf(main(chest), main(shoulders), accessory(chest), accessory(triceps), accessory(shoulders)),
    )

    // No rear-delt work on pull days: shoulders would then be trained on consecutive days after push.
    private val pull = DayTemplate(
        "Pull",
        listOf(main(back), main(back), accessory(back), accessory(biceps), accessory(core)),
    )
    private val legs = DayTemplate(
        "Legs",
        listOf(main(squat), main(*hinge), accessory(lunge), accessory(calves), accessory(core)),
    )
    private val upper = DayTemplate(
        "Upper",
        listOf(main(chest), main(back), accessory(shoulders), accessory(back), accessory(triceps), accessory(biceps)),
    )
    private val lower = DayTemplate(
        "Lower",
        listOf(main(squat), main(*hinge), accessory(lunge), accessory(calves), accessory(core)),
    )

    /** [sessions] must already be capped to 1..6. */
    fun forSessions(sessions: Int, experience: ExperienceLevel): WorkoutStructure = when (sessions) {
        1 -> WorkoutStructure(SplitType.FULL_BODY, listOf(fullBody), listOf(0))
        2 -> WorkoutStructure(SplitType.AB_SPLIT, listOf(fullBodyA, fullBodyB), listOf(0, 1))
        3 -> if (experience == ExperienceLevel.BEGINNER) {
            WorkoutStructure(SplitType.AB_SPLIT, listOf(fullBodyA, fullBodyB), listOf(0, 1, 0))
        } else {
            WorkoutStructure(SplitType.PUSH_PULL_LEGS, listOf(push, pull, legs), listOf(0, 1, 2))
        }
        4 -> WorkoutStructure(SplitType.UPPER_LOWER, listOf(upper, lower), listOf(0, 1, 0, 1))
        else -> WorkoutStructure(SplitType.PUSH_PULL_LEGS, listOf(push, pull, legs), List(sessions) { it % 3 })
    }

    /** Training weekdays spread out so the same template never lands on consecutive days. */
    fun weekdays(sessions: Int): List<DayOfWeek> = when (sessions) {
        1 -> listOf(MONDAY)
        2 -> listOf(MONDAY, THURSDAY)
        3 -> listOf(MONDAY, WEDNESDAY, FRIDAY)
        4 -> listOf(MONDAY, TUESDAY, THURSDAY, FRIDAY)
        5 -> listOf(MONDAY, TUESDAY, WEDNESDAY, FRIDAY, SATURDAY)
        else -> listOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY)
    }
}
