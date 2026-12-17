package com.fitbuddy.domain.planner

import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.SplitType
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutDurationTest {

    @Test
    fun `no exercises take no time`() {
        assertEquals(0, WorkoutDuration.estimateSeconds(emptyList()))
    }

    @Test
    fun `one exercise counts work and rest between sets but not after the last`() {
        // 3 sets x 10 reps x 3 s = 90 s work, 2 rests x 60 s = 120 s.
        val targets = ExerciseTargets(sets = 3, repsMin = 8, repsMax = 12, targetWeightKg = null, restSeconds = 60)
        assertEquals(210, WorkoutDuration.estimateSeconds(listOf(targets)))
        assertEquals(4, WorkoutDuration.estimateMinutes(listOf(targets)))
    }

    @Test
    fun `changeover is added between exercises`() {
        val targets = ExerciseTargets(sets = 1, repsMin = 10, repsMax = 10, targetWeightKg = null, restSeconds = 90)
        assertEquals(30 + 60 + 30, WorkoutDuration.estimateSeconds(listOf(targets, targets)))
    }

    @Test
    fun `default targets for six exercises fit a typical hour`() {
        val minutes = WorkoutDuration.estimateMinutes(List(6) { WorkoutRules.defaultTargets })
        assertTrue("estimated $minutes min", minutes in 25..60)
    }
}

class WorkoutRulesTest {

    @Test
    fun `defaults are valid`() {
        assertEquals(emptySet<TargetError>(), WorkoutRules.validate(WorkoutRules.defaultTargets))
    }

    @Test
    fun `out of range values are reported`() {
        val bad = ExerciseTargets(sets = 0, repsMin = 12, repsMax = 8, targetWeightKg = 600.0, restSeconds = 900)
        assertEquals(
            setOf(TargetError.SETS, TargetError.REP_RANGE, TargetError.WEIGHT, TargetError.REST),
            WorkoutRules.validate(bad),
        )
        assertEquals(setOf(TargetError.REPS), WorkoutRules.validate(WorkoutRules.defaultTargets.copy(repsMin = 0)))
    }

    @Test
    fun `every split starts with at least one day and stays within the limit`() {
        SplitType.entries.forEach { split ->
            val days = WorkoutRules.defaultDayNames(split)
            assertTrue(split.name, days.size in 1..WorkoutRules.MAX_DAYS_PER_PLAN)
        }
        assertEquals(listOf("Push", "Pull", "Legs"), WorkoutRules.defaultDayNames(SplitType.PUSH_PULL_LEGS))
    }
}

class ScheduleValidationTest {

    private val push = setOf(MuscleGroup.CHEST, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS)
    private val pull = setOf(MuscleGroup.BACK, MuscleGroup.BICEPS)
    private val legs = setOf(MuscleGroup.QUADRICEPS, MuscleGroup.GLUTES, MuscleGroup.CALVES)

    @Test
    fun `a sensible push pull legs week has no warnings`() {
        val week = mapOf(MONDAY to push, TUESDAY to pull, WEDNESDAY to legs, FRIDAY to push)
        assertEquals(emptyList<ScheduleWarning>(), ScheduleValidation.validate(week, availableDays = 4))
    }

    @Test
    fun `same large muscles on consecutive days are flagged, including Sunday to Monday`() {
        val week = mapOf(SUNDAY to push, MONDAY to push + MuscleGroup.ABS)
        assertEquals(
            listOf(ScheduleWarning.SameMusclesBackToBack(SUNDAY, MONDAY, push)),
            ScheduleValidation.validate(week, availableDays = null),
        )
    }

    @Test
    fun `small muscles alone do not count as overlap`() {
        val week = mapOf(MONDAY to setOf(MuscleGroup.ABS, MuscleGroup.CALVES), TUESDAY to setOf(MuscleGroup.ABS, MuscleGroup.CALVES))
        assertEquals(emptyList<ScheduleWarning>(), ScheduleValidation.validate(week, availableDays = null))
    }

    @Test
    fun `full body counts as every large muscle`() {
        val warnings = ScheduleValidation.validate(mapOf(MONDAY to setOf(MuscleGroup.FULL_BODY), TUESDAY to pull), null)
        assertEquals(listOf(ScheduleWarning.SameMusclesBackToBack(MONDAY, TUESDAY, pull)), warnings)
    }

    @Test
    fun `more days than the profile allows and no rest day are flagged`() {
        val everyDay = DayOfWeek.entries.associateWith { emptySet<MuscleGroup>() }
        val warnings = ScheduleValidation.validate(everyDay, availableDays = 3)
        assertTrue(ScheduleWarning.MoreDaysThanAvailable(7, 3) in warnings)
        assertTrue(ScheduleWarning.NoRestDay in warnings)
    }
}
