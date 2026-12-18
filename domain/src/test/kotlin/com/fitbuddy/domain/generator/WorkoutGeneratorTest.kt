package com.fitbuddy.domain.generator

import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MovementPattern.ANTI_ROTATION
import com.fitbuddy.domain.model.MovementPattern.CARDIO
import com.fitbuddy.domain.model.MovementPattern.HINGE
import com.fitbuddy.domain.model.MovementPattern.LUNGE
import com.fitbuddy.domain.model.MovementPattern.MOBILITY
import com.fitbuddy.domain.model.MovementPattern.PULL
import com.fitbuddy.domain.model.MovementPattern.PUSH
import com.fitbuddy.domain.model.MovementPattern.SQUAT
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.MuscleGroup.BACK
import com.fitbuddy.domain.model.MuscleGroup.BICEPS
import com.fitbuddy.domain.model.MuscleGroup.CALVES
import com.fitbuddy.domain.model.MuscleGroup.CHEST
import com.fitbuddy.domain.model.MuscleGroup.CORE
import com.fitbuddy.domain.model.MuscleGroup.FULL_BODY
import com.fitbuddy.domain.model.MuscleGroup.HAMSTRINGS
import com.fitbuddy.domain.model.MuscleGroup.QUADRICEPS
import com.fitbuddy.domain.model.MuscleGroup.SHOULDERS
import com.fitbuddy.domain.model.MuscleGroup.TRICEPS
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.planner.WorkoutDuration
import com.fitbuddy.domain.planner.WorkoutRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutGeneratorTest {

    private fun exercise(
        id: String,
        muscle: MuscleGroup,
        pattern: MovementPattern,
        difficulty: Difficulty = Difficulty.BEGINNER,
        equipment: Set<String> = emptySet(),
    ) = Exercise(
        id, id, "", setOf(muscle), emptySet(), pattern, difficulty, equipment,
        listOf("Step"), emptyList(), emptyList(), emptyList(),
    )

    private val slotsCovered = listOf(
        QUADRICEPS to SQUAT, QUADRICEPS to LUNGE, HAMSTRINGS to HINGE, CHEST to PUSH, BACK to PULL,
        SHOULDERS to PUSH, TRICEPS to PUSH, BICEPS to PULL, CALVES to SQUAT, CORE to ANTI_ROTATION,
    )

    /** Per slot: one bodyweight beginner, one dumbbell beginner and one barbell intermediate exercise. */
    private val catalogue: List<Exercise> = slotsCovered.flatMapIndexed { index, (muscle, pattern) ->
        listOf(
            exercise("BW%02d".format(index), muscle, pattern),
            exercise("DB%02d".format(index), muscle, pattern, equipment = setOf("dumbbells")),
            exercise("BB%02d".format(index), muscle, pattern, Difficulty.INTERMEDIATE, setOf("barbell")),
        )
    } + listOf(
        exercise("CA01", FULL_BODY, CARDIO),
        exercise("MO01", FULL_BODY, MOBILITY),
    )

    private val gym = WorkoutLocation(1, LocationType.GYM, "Gym", setOf("dumbbells", "barbell"))
    private val generator = WorkoutGenerator()

    private fun input(
        goal: FitnessGoal = FitnessGoal.BUILD_MUSCLE,
        experience: ExperienceLevel = ExperienceLevel.INTERMEDIATE,
        location: WorkoutLocation? = gym,
        sessions: Int = 3,
        minutes: Int = 60,
    ) = GeneratorInput(goal, experience, location, sessions, minutes)

    private fun plan(input: GeneratorInput, exercises: List<Exercise> = catalogue): GeneratedPlan {
        val result = generator.generate(input, exercises)
        assertTrue("expected a plan, got $result", result is GenerationResult.Success)
        return (result as GenerationResult.Success).plan
    }

    private val byId = catalogue.associateBy { it.id }
    private fun GeneratedPlan.exercises() = days.flatMap { day -> day.exercises.map { byId.getValue(it.exerciseId) } }

    @Test
    fun `bodyweight only never includes equipment and avoided movements are left out`() {
        val plan = plan(input(location = null).copy(avoidedMovements = setOf(LUNGE), excludedExerciseIds = setOf("BW00")))
        val used = plan.exercises()
        assertTrue(used.all { it.isBodyweight })
        assertTrue(used.none { it.movementPattern == LUNGE || it.id == "BW00" })
        assertTrue(plan.notes.contains(GenerationNote.AvoidedMovements(setOf(LUNGE))))
        assertTrue(plan.notes.contains(GenerationNote.ExcludedExercises(1)))
    }

    @Test
    fun `same input gives the same plan whatever the catalogue order, and variation changes it`() {
        val first = plan(input())
        assertEquals(first, plan(input(), catalogue.reversed()))
        assertEquals(first, plan(input(), catalogue.shuffled(java.util.Random(7))))
        assertNotEquals(first.days, plan(input().copy(variation = 1)).days)
    }

    @Test
    fun `structure follows weekly frequency and beginners are capped at four sessions`() {
        assertEquals(SplitType.FULL_BODY, plan(input(sessions = 1)).splitType)
        assertEquals(SplitType.AB_SPLIT, plan(input(sessions = 3, experience = ExperienceLevel.BEGINNER)).splitType)
        assertEquals(SplitType.PUSH_PULL_LEGS, plan(input(sessions = 3)).splitType)
        assertEquals(SplitType.UPPER_LOWER, plan(input(sessions = 4)).splitType)

        val beginner = plan(input(sessions = 6, experience = ExperienceLevel.BEGINNER))
        assertEquals(4, beginner.schedule.size)
        assertTrue(beginner.notes.contains(GenerationNote.SessionsCapped(6, 4, beginnerLimit = true)))

        val everyDay = plan(input(sessions = 7))
        assertEquals(6, everyDay.schedule.size)
        assertTrue(everyDay.notes.contains(GenerationNote.SessionsCapped(7, 6, beginnerLimit = false)))
    }

    @Test
    fun `no session is scheduled for the same large muscles on consecutive days`() {
        for (sessions in 1..7) for (experience in ExperienceLevel.entries) {
            val plan = plan(input(sessions = sessions, experience = experience))
            assertTrue("$sessions/$experience: ${plan.warnings}", plan.warnings.none { it is GenerationWarning.Schedule })
            assertTrue(plan.schedule.values.all { it in plan.days.indices })
        }
    }

    @Test
    fun `short sessions are trimmed to fit and long ones keep the full template`() {
        val short = plan(input(minutes = 20))
        short.days.forEach { day ->
            assertTrue(day.exercises.size >= 2)
            assertTrue(WorkoutDuration.estimateMinutes(day.exercises.map { it.targets }) <= 20)
        }
        assertTrue(short.notes.contains(GenerationNote.TrimmedForTime(20)))

        val long = plan(input(minutes = 180))
        assertEquals(listOf(5, 5, 5), long.days.map { it.exercises.size })
        assertTrue(long.notes.none { it is GenerationNote.TrimmedForTime })
    }

    @Test
    fun `targets are valid, conservative and never include a weight`() {
        for (goal in FitnessGoal.entries) for (experience in ExperienceLevel.entries) {
            val targets = plan(input(goal = goal, experience = experience, minutes = 180)).days.flatMap { it.exercises }.map { it.targets }
            assertTrue(targets.all { WorkoutRules.validate(it).isEmpty() })
            assertTrue(targets.all { it.targetWeightKg == null })
            assertTrue(targets.all { it.restSeconds in WorkoutRules.REST_OPTIONS })
            if (experience == ExperienceLevel.BEGINNER) assertTrue(targets.all { it.sets <= 3 })
        }
    }

    @Test
    fun `beginners get beginner exercises and strength goals prefer loaded ones`() {
        val beginner = plan(input(experience = ExperienceLevel.BEGINNER))
        assertTrue(beginner.exercises().all { it.difficulty == Difficulty.BEGINNER })
        assertTrue(beginner.exercises().none { it.isBodyweight })
        assertTrue(beginner.notes.contains(GenerationNote.BeginnerFriendly))

        val intermediate = plan(input())
        assertEquals("BB03", intermediate.days.first().exercises.first().exerciseId)
    }

    @Test
    fun `fat loss adds a cardio finisher and mobility adds mobility work`() {
        assertEquals("CA01", plan(input(goal = FitnessGoal.LOSE_FAT, minutes = 180)).days.first().exercises.last().exerciseId)
        val mobility = plan(input(goal = FitnessGoal.MOBILITY, minutes = 180)).days.first().exercises
        assertEquals("MO01", mobility.first().exerciseId)
    }

    @Test
    fun `recent training moves recovering muscles later in the week`() {
        val rested = plan(input())
        assertEquals("Push", rested.days.first().name)

        val afterChestDay = plan(input().copy(recentTraining = listOf(RecentTraining(daysAgo = 1, muscles = setOf(CHEST, TRICEPS)))))
        assertEquals("Pull", afterChestDay.days.first().name)
        assertTrue(afterChestDay.notes.contains(GenerationNote.RecoveryOrder("Pull", setOf(CHEST, TRICEPS))))

        val longAgo = plan(input().copy(recentTraining = listOf(RecentTraining(daysAgo = 5, muscles = setOf(CHEST)))))
        assertEquals("Push", longAgo.days.first().name)
    }

    @Test
    fun `gaps and too few exercises are reported instead of producing a broken plan`() {
        val noBiceps = catalogue.filterNot { BICEPS in it.primaryMuscles }
        val plan = plan(input(sessions = 2), noBiceps)
        assertTrue(plan.warnings.contains(GenerationWarning.MissingMuscles(setOf(BICEPS))))

        val tiny = catalogue.take(3)
        assertEquals(GenerationResult.TooFewExercises(3, 4), generator.generate(input(), tiny))
    }

    @Test
    fun `missing profile answers fall back to conservative defaults`() {
        val defaults = GeneratorInput.fromProfile(profile = null, location = null)
        assertEquals(ExperienceLevel.BEGINNER, defaults.experience)
        assertEquals(FitnessGoal.GENERAL_FITNESS, defaults.goal)
        assertEquals(3, defaults.sessionsPerWeek)

        val profile = UserProfile(goals = setOf(FitnessGoal.LOSE_FAT, FitnessGoal.GET_STRONGER), createdAtEpochMillis = 0, updatedAtEpochMillis = 0)
        assertEquals(FitnessGoal.GET_STRONGER, GeneratorInput.fromProfile(profile, gym).goal)
    }

    @Test
    fun `generating from a large catalogue stays well inside the interaction budget`() {
        val large = List(2_000) { i ->
            val (muscle, pattern) = slotsCovered[i % slotsCovered.size]
            exercise("X%04d".format(i), muscle, pattern, Difficulty.entries[i % 3], if (i % 2 == 0) emptySet() else setOf("dumbbells"))
        }
        generator.generate(input(sessions = 6), large) // Warm up the JIT.
        val start = System.nanoTime()
        generator.generate(input(sessions = 6), large)
        val millis = (System.nanoTime() - start) / 1_000_000
        assertTrue("took $millis ms", millis < 200)
    }
}
