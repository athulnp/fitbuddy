package com.fitbuddy.domain.generator

import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExerciseDraft
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.planner.ScheduleValidation
import com.fitbuddy.domain.planner.ScheduleWarning
import com.fitbuddy.domain.planner.WorkoutDuration
import com.fitbuddy.domain.validation.ProfileRules

/**
 * Rules-based plan generator. No randomness and no external services: the same
 * input, catalogue and history always give the same plan, and [GeneratorInput.variation]
 * is the only way to ask for a different one. Pure Kotlin, so callers run it off
 * the main thread and tests run it on the JVM.
 */
class WorkoutGenerator(private val rules: GeneratorRules = GeneratorRules()) {

    private data class Picked(val role: SlotRole, val exercise: Exercise, val targets: ExerciseTargets)

    fun generate(input: GeneratorInput, catalogue: List<Exercise>): GenerationResult {
        // 1. Validate: out-of-range values are clamped rather than rejected.
        val requested = input.sessionsPerWeek.coerceIn(ProfileRules.DAYS_PER_WEEK)
        val minutes = input.sessionMinutes.coerceIn(ProfileRules.SESSION_MINUTES)
        val beginner = input.experience == ExperienceLevel.BEGINNER
        val cap = minOf(if (beginner) rules.maxSessionsBeginner else rules.maxSessions, rules.maxSessions)
        val sessions = minOf(requested, cap)

        // 2–4. Location, its equipment, and the exercises that fit. Sorting by ID makes
        // the result independent of the order the catalogue arrives in.
        val available = input.location?.availableEquipmentIds ?: setOf(EquipmentCatalog.BODYWEIGHT)
        val equipped = catalogue.filter { available.containsAll(it.equipmentIds) }
        val compatible = equipped
            .filter { it.movementPattern !in input.avoidedMovements && it.id !in input.excludedExerciseIds }
            .filter { difficultyPenalty(it.difficulty, input.experience) != null }
            .sortedBy { it.id }
        if (compatible.size < rules.minCompatibleExercises) {
            return GenerationResult.TooFewExercises(compatible.size, rules.minCompatibleExercises)
        }

        // 5. Structure, and (part of 11) which day starts the week given recent training.
        val structure = WorkoutStructures.forSessions(sessions, input.experience)
        val recovering = input.recentTraining
            .filter { it.daysAgo < rules.recoveryDays }
            .flatMapTo(sortedSetOf()) { it.muscles.large() }
        val rotation = bestRotation(structure.templates, recovering)
        val templates = structure.templates.drop(rotation) + structure.templates.take(rotation)

        // 6. Target muscles, including the user's focus muscles.
        val focus = (input.focusMuscles - MuscleGroup.FULL_BODY).toSortedSet()
        val trainedAnywhere = templates.flatMapTo(mutableSetOf()) { it.muscles }
        val missing = sortedSetOf<MuscleGroup>()
        val usedInPlan = mutableSetOf<String>()
        var trimmed = false

        // 7–10. Balanced selection per day, goal-based targets, then fit to the time available.
        val days = templates.map { template ->
            val extras = focus.filter { it in template.muscles || it !in trainedAnywhere }.take(MAX_FOCUS_SLOTS_PER_DAY)
            val slots = withGoalSlots(withFocusSlots(template.slots, extras), input.goal)
            val picked = mutableListOf<Picked>()
            val region = template.region
            slots.forEachIndexed { index, slot ->
                val exercise = pick(slot, index, region, compatible, picked.mapTo(mutableSetOf()) { it.exercise.id }, usedInPlan, input)
                if (exercise == null) {
                    slot.muscle?.takeIf { muscle -> compatible.none { it.trains(muscle) } }?.let(missing::add)
                } else {
                    usedInPlan += exercise.id
                    picked += Picked(slot.role, exercise, GoalTargets.forSlot(slot.role, exercise, input.goal, input.experience))
                }
            }
            val (fitted, wasTrimmed) = fitToTime(picked, minutes)
            trimmed = trimmed || wasTrimmed
            template.name to fitted
        }
        if (days.any { (_, exercises) -> exercises.isEmpty() }) {
            return GenerationResult.TooFewExercises(compatible.size, rules.minCompatibleExercises)
        }

        // 11–12. Spread sessions over the week, check recovery, and describe the result.
        val schedule = WorkoutStructures.weekdays(sessions).zip(structure.sessionTemplates).toMap()
        // Mobility and cardio work is light enough not to count against recovery.
        val musclesByDay = schedule.mapValues { (_, dayIndex) ->
            days[dayIndex].second
                .filter { it.exercise.movementPattern in WorkoutStructures.STRENGTH_PATTERNS }
                .flatMapTo(mutableSetOf()) { it.exercise.primaryMuscles }
        }
        val firstDayOverlap = templates.first().muscles.large() intersect recovering

        val warnings = buildList {
            if (missing.isNotEmpty()) add(GenerationWarning.MissingMuscles(missing))
            days.forEach { (name, exercises) ->
                if (exercises.size < rules.minExercisesPerDay) add(GenerationWarning.ShortDay(name, exercises.size))
                val estimate = WorkoutDuration.estimateMinutes(exercises.map { it.targets })
                if (estimate > minutes) add(GenerationWarning.OverTime(name, estimate, minutes))
            }
            if (firstDayOverlap.isNotEmpty()) add(GenerationWarning.StillRecovering(firstDayOverlap))
            ScheduleValidation.validate(musclesByDay, availableDays = null)
                .filterIsInstance<ScheduleWarning.SameMusclesBackToBack>()
                .forEach { add(GenerationWarning.Schedule(it)) }
        }
        val notes = buildList {
            add(GenerationNote.Structure(structure.split, sessions))
            if (sessions < requested) {
                add(GenerationNote.SessionsCapped(requested, sessions, beginnerLimit = beginner && cap < rules.maxSessions))
            }
            add(GenerationNote.EquipmentMatch(equipped.size, catalogue.size))
            if (input.avoidedMovements.isNotEmpty()) add(GenerationNote.AvoidedMovements(input.avoidedMovements))
            val excluded = catalogue.count { it.id in input.excludedExerciseIds }
            if (excluded > 0) add(GenerationNote.ExcludedExercises(excluded))
            if (beginner) add(GenerationNote.BeginnerFriendly)
            if (focus.isNotEmpty()) add(GenerationNote.FocusMuscles(focus))
            add(GenerationNote.Targets(input.goal, GoalTargets.main(input.goal, input.experience), GoalTargets.accessory(input.goal)))
            if (trimmed) add(GenerationNote.TrimmedForTime(minutes))
            if (rotation != 0) add(GenerationNote.RecoveryOrder(templates.first().name, recovering))
            add(GenerationNote.NoTargetWeights)
        }

        return GenerationResult.Success(
            GeneratedPlan(
                splitType = structure.split,
                days = days.map { (name, exercises) -> DayDraft(name, exercises.map { ExerciseDraft(it.exercise.id, it.targets) }) },
                schedule = schedule,
                notes = notes,
                warnings = warnings,
            ),
        )
    }

    /** Picks the template to start with that overlaps least with recovering muscles; ties keep the usual order. */
    private fun bestRotation(templates: List<DayTemplate>, recovering: Set<MuscleGroup>): Int {
        if (recovering.isEmpty()) return 0
        return templates.indices.minBy { (templates[it].muscles.large() intersect recovering).size }
    }

    /** Focus muscles get an extra accessory slot straight after the main lifts, so time trimming keeps them longest. */
    private fun withFocusSlots(slots: List<Slot>, focus: List<MuscleGroup>): List<Slot> {
        if (focus.isEmpty()) return slots
        val insertAt = slots.indexOfLast { it.role == SlotRole.MAIN } + 1
        val extra = focus.map { Slot(SlotRole.ACCESSORY, listOf(SlotTarget(it, WorkoutStructures.STRENGTH_PATTERNS))) }
        return slots.take(insertAt) + extra + slots.drop(insertAt)
    }

    private fun withGoalSlots(slots: List<Slot>, goal: FitnessGoal): List<Slot> {
        fun any(role: SlotRole, pattern: MovementPattern) = Slot(role, listOf(SlotTarget(null, setOf(pattern))))
        return when (goal) {
            FitnessGoal.LOSE_FAT, FitnessGoal.IMPROVE_ENDURANCE -> slots + any(SlotRole.FINISHER, MovementPattern.CARDIO)
            FitnessGoal.MOBILITY ->
                listOf(any(SlotRole.WARM_UP, MovementPattern.MOBILITY)) + slots + any(SlotRole.FINISHER, MovementPattern.MOBILITY)
            else -> slots
        }
    }

    /**
     * Candidates come from the slot's targets in order; if none fit, any strength
     * exercise for the slot's muscle will do. They are ranked by staying inside the
     * day's muscle [region] (so a lower-body day does not also load the back trained
     * the day before), suitable difficulty, loadable exercises for strength and
     * muscle goals, variety across the plan, and finally ID for a stable order.
     */
    private fun pick(
        slot: Slot,
        slotIndex: Int,
        region: Set<MuscleGroup>,
        compatible: List<Exercise>,
        usedToday: Set<String>,
        usedInPlan: Set<String>,
        input: GeneratorInput,
    ): Exercise? {
        val unused = compatible.filter { it.id !in usedToday }
        val candidates = slot.targets.firstNotNullOfOrNull { target -> unused.filter(target::matches).ifEmpty { null } }
            ?: slot.muscle?.let { muscle -> unused.filter { it.trains(muscle) } }.orEmpty()
        if (candidates.isEmpty()) return null
        val prefersLoad = input.goal == FitnessGoal.BUILD_MUSCLE || input.goal == FitnessGoal.GET_STRONGER
        val ranked = candidates.sortedWith(
            compareBy<Exercise>(
                { if ((it.primaryMuscles.large() - region).isEmpty()) 0 else 1 },
                { difficultyPenalty(it.difficulty, input.experience) },
                { if (prefersLoad && it.isBodyweight) 1 else 0 },
                { if (it.id in usedInPlan) 1 else 0 },
                { it.id },
            ),
        )
        val pool = ranked.take(rules.variationPool)
        // Offsetting by the slot keeps a variation from shifting every slot the same way.
        return if (input.variation == 0) pool.first() else pool[(input.variation + slotIndex).mod(pool.size)]
    }

    /** Drops the lowest-priority exercises, then sets, until the estimate fits; never below the minimums. */
    private fun fitToTime(picked: List<Picked>, minutes: Int): Pair<List<Picked>, Boolean> {
        val result = picked.toMutableList()
        var changed = false
        fun over() = WorkoutDuration.estimateMinutes(result.map { it.targets }) > minutes
        while (over() && result.size > rules.minExercisesPerDay) {
            val role = REMOVAL_ORDER.first { role -> result.any { it.role == role } }
            result.removeAt(result.indexOfLast { it.role == role })
            changed = true
        }
        while (over() && result.any { it.targets.sets > rules.minSetsWhenShortOnTime }) {
            result.replaceAll { item ->
                if (item.targets.sets > rules.minSetsWhenShortOnTime) item.copy(targets = item.targets.copy(sets = item.targets.sets - 1)) else item
            }
            changed = true
        }
        return result to changed
    }

    private fun Exercise.trains(muscle: MuscleGroup) =
        muscle in primaryMuscles && movementPattern in WorkoutStructures.STRENGTH_PATTERNS

    private fun Set<MuscleGroup>.large(): Set<MuscleGroup> =
        if (MuscleGroup.FULL_BODY in this) ScheduleValidation.largeMuscles else this intersect ScheduleValidation.largeMuscles

    private companion object {
        const val MAX_FOCUS_SLOTS_PER_DAY = 2
        val REMOVAL_ORDER = listOf(SlotRole.ACCESSORY, SlotRole.FINISHER, SlotRole.WARM_UP, SlotRole.MAIN)

        /** Lower is a better fit; null means not offered at this level. */
        fun difficultyPenalty(difficulty: Difficulty, experience: ExperienceLevel): Int? = when (experience) {
            // Beginners get familiar exercises first; intermediate ones only fill gaps.
            ExperienceLevel.BEGINNER -> when (difficulty) {
                Difficulty.BEGINNER -> 0
                Difficulty.INTERMEDIATE -> 2
                Difficulty.ADVANCED -> null
            }
            ExperienceLevel.INTERMEDIATE -> when (difficulty) {
                Difficulty.INTERMEDIATE -> 0
                Difficulty.BEGINNER -> 1
                Difficulty.ADVANCED -> 2
            }
            ExperienceLevel.ADVANCED -> when (difficulty) {
                Difficulty.ADVANCED, Difficulty.INTERMEDIATE -> 0
                Difficulty.BEGINNER -> 1
            }
        }
    }
}
