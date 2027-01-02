package com.fitbuddy.domain.progress

import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.MovementPattern
import com.fitbuddy.domain.model.MuscleGroup
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgressTest {

    private val utc = ZoneOffset.UTC
    private fun reps(amount: Int, kg: Double? = null) = SetPerformance(amount, kg, Measure.REPS)
    private fun hold(seconds: Int) = SetPerformance(seconds, null, Measure.SECONDS)
    private fun at(date: String, hour: Int = 18) = LocalDate.parse(date).atTime(hour, 0).toInstant(utc).toEpochMilli()

    private fun session(id: Long, date: String, sets: Int = 10, minutes: Long = 45, volume: Double = 1_000.0) =
        SessionStats(id, at(date), minutes * 60_000, "Push", sets, 4, volume)

    @Test
    fun `records compare against everything before and the first time is only a baseline`() {
        val before = listOf(reps(10, 60.0), reps(8, 70.0), reps(15))
        val today = listOf(reps(6, 72.5), reps(10, 65.0), reps(14))
        assertEquals(
            listOf(RecordType.HEAVIEST_WEIGHT to 72.5, RecordType.BEST_SET_VOLUME to 650.0),
            PersonalRecords.newRecords(before, today),
        )
        assertTrue(PersonalRecords.newRecords(emptyList(), today).isEmpty())
        assertTrue("equal is not a record", PersonalRecords.newRecords(before, listOf(reps(8, 70.0))).isEmpty())
    }

    @Test
    fun `bodyweight reps and timed holds have their own records`() {
        assertEquals(listOf(RecordType.MOST_REPS to 20.0), PersonalRecords.newRecords(listOf(reps(15)), listOf(reps(20))))
        assertEquals(listOf(RecordType.LONGEST_HOLD to 75.0), PersonalRecords.newRecords(listOf(hold(60)), listOf(hold(45), hold(75))))
        assertNull(PersonalRecords.best(RecordType.HEAVIEST_WEIGHT, listOf(reps(12), hold(30))))
        assertNull("a weight with zero reps is not a lift", PersonalRecords.best(RecordType.HEAVIEST_WEIGHT, listOf(reps(0, 100.0))))
    }

    @Test
    fun `weeks start on Monday and summaries count only their period`() {
        val sessions = listOf(
            session(1, "2026-12-14"), // Monday
            session(2, "2026-12-16", sets = 12, volume = 500.0),
            session(3, "2026-12-13"), // Sunday of the week before
            session(4, "2026-11-30"),
        )
        val today = LocalDate.parse("2026-12-18")
        assertEquals(LocalDate.parse("2026-12-14"), ProgressMath.weekStart(today))
        assertEquals(PeriodSummary(2, 22, 90 * 60_000, 1_500.0), ProgressMath.week(sessions, today, utc))
        assertEquals(1, ProgressMath.week(sessions, today, utc, weeksAgo = 1).workouts)
        assertEquals(3, ProgressMath.month(sessions, YearMonth.of(2026, 12), utc).workouts)
    }

    private fun exercise(id: String, main: Set<MuscleGroup>, helping: Set<MuscleGroup> = emptySet()) = Exercise(
        id, id, "", main, helping, MovementPattern.entries.first(), Difficulty.entries.first(),
        emptySet(), emptyList(), emptyList(), emptyList(), emptyList(),
    )

    @Test
    fun `the muscle week adds up sets per main muscle and lists what is missing`() {
        val catalog = listOf(
            exercise("bench", setOf(MuscleGroup.CHEST), setOf(MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS)),
            exercise("fly", setOf(MuscleGroup.CHEST)),
            exercise("dip", setOf(MuscleGroup.TRICEPS), setOf(MuscleGroup.CHEST)),
            exercise("burpee", setOf(MuscleGroup.FULL_BODY)),
            exercise("squat", setOf(MuscleGroup.QUADRICEPS)),
        )
        val today = LocalDate.parse("2026-12-18")
        val trained = listOf(
            TrainedExercise("bench", at("2026-12-14"), 3),
            TrainedExercise("fly", at("2026-12-16"), 2),
            TrainedExercise("dip", at("2026-12-16"), 4),
            TrainedExercise("gone", at("2026-12-16"), 5), // No longer in the catalogue.
            TrainedExercise("squat", at("2026-12-13"), 5), // The week before.
        )
        val week = ProgressMath.muscleWeek(trained, catalog, today, utc)
        assertEquals(mapOf(MuscleGroup.CHEST to 5, MuscleGroup.TRICEPS to 4), week.sets)
        assertEquals("a main muscle is not listed as helping too", setOf(MuscleGroup.SHOULDERS), week.helping)
        assertTrue(MuscleGroup.QUADRICEPS in week.missing)
        assertFalse(MuscleGroup.SHOULDERS in week.missing || MuscleGroup.FULL_BODY in week.missing)

        val fullBody = ProgressMath.muscleWeek(listOf(TrainedExercise("burpee", at("2026-12-15"), 3)), catalog, today, utc)
        assertTrue(fullBody.missing.isEmpty())
        assertTrue(ProgressMath.muscleWeek(emptyList(), catalog, today, utc).isEmpty)
    }

    @Test
    fun `weekly counts include empty weeks, oldest first`() {
        val sessions = listOf(session(1, "2026-12-14"), session(2, "2026-12-15"), session(3, "2026-11-30"))
        val counts = ProgressMath.weeklyCounts(sessions, LocalDate.parse("2026-12-18"), utc, weeks = 4)
        assertEquals(listOf("2026-11-23", "2026-11-30", "2026-12-07", "2026-12-14").map(LocalDate::parse), counts.map { it.weekStart })
        assertEquals(listOf(0, 1, 0, 2), counts.map { it.workouts })
    }

    @Test
    fun `calendar days use the local date of the workout`() {
        val lateNight = SessionStats(1, at("2026-12-01", hour = 23), 0, null, 1, 1, 0.0)
        assertEquals(setOf(LocalDate.parse("2026-12-01")), ProgressMath.workoutDays(listOf(lateNight), YearMonth.of(2026, 12), utc))
        // Two hours ahead, the same moment is already the next day.
        assertEquals(setOf(LocalDate.parse("2026-12-02")), ProgressMath.workoutDays(listOf(lateNight), YearMonth.of(2026, 12), ZoneOffset.ofHours(2)))
    }

    @Test
    fun `exercise series pick the right measure and report the change since last time`() {
        val weighted = listOf(
            ExerciseSession(2, at("2026-12-10"), "Bench", listOf(reps(8, 60.0), reps(6, 62.5))),
            ExerciseSession(1, at("2026-12-03"), "Bench", listOf(reps(10, 57.5))),
        )
        val series = ProgressMath.series(weighted, utc)
        assertEquals(SeriesKind.WEIGHT_KG, series.kind)
        assertEquals(listOf(57.5, 62.5), series.points.map { it.value })
        assertEquals(5.0, ProgressMath.changeSinceLast(series)!!, 0.0)

        val timed = ProgressMath.series(listOf(ExerciseSession(1, at("2026-12-03"), "Plank", listOf(hold(40), hold(55)))), utc)
        assertEquals(SeriesKind.SECONDS, timed.kind)
        assertEquals(listOf(55.0), timed.points.map { it.value })
        assertNull(ProgressMath.changeSinceLast(timed))
    }

    @Test
    fun `measurements must be plausible for their type`() {
        assertTrue(MeasurementRules.isValid(MeasurementType.BODY_WEIGHT, 72.4))
        assertFalse(MeasurementRules.isValid(MeasurementType.BODY_WEIGHT, 4.0))
        assertFalse(MeasurementRules.isValid(MeasurementType.BODY_FAT, 90.0))
        assertTrue(MeasurementRules.isValid(MeasurementType.WAIST, 81.0))
    }
}
