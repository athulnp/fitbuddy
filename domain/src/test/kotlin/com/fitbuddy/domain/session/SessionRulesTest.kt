package com.fitbuddy.domain.session

import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.LastPerformance
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.SessionExercise
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.model.WorkoutSet
import com.fitbuddy.domain.planner.TargetError
import com.fitbuddy.domain.planner.WorkoutDuration
import com.fitbuddy.domain.planner.WorkoutRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRulesTest {

    private val reps = ExerciseTargets(3, 8, 12, targetWeightKg = 20.0, restSeconds = 90)
    private val timed = ExerciseTargets(3, 20, 40, targetWeightKg = null, restSeconds = 60, measure = Measure.SECONDS)

    private fun set(number: Int, reps: Int? = null, weight: Double? = null) = WorkoutSet(
        id = number.toLong(), setNumber = number,
        status = if (reps == null) SetStatus.PLANNED else SetStatus.COMPLETED,
        actualReps = reps, actualWeightKg = weight, rpe = null, completedAt = reps?.let { 1L },
    )

    private fun exercise(id: Long, targets: ExerciseTargets, sets: List<WorkoutSet>, skipped: Boolean = false) =
        SessionExercise(id, id.toInt(), "EX$id", "EX$id", "Exercise $id", targets, skipped, sets)

    private fun session(vararg exercises: SessionExercise, state: SessionState = SessionState.IN_PROGRESS) = WorkoutSession(
        id = 1, state = state, planName = "Plan", dayName = "Day", sourceDayId = 1, locationId = null,
        startedAt = 0, endedAt = null, pausedAt = null, pausedMillis = 0, restEndsAt = null, restTotalSeconds = null,
        notes = "", exercises = exercises.toList(),
    )

    @Test
    fun `state machine only allows sensible transitions`() {
        assertTrue(SessionStateMachine.allows(SessionState.IN_PROGRESS, SessionAction.PAUSE))
        assertFalse(SessionStateMachine.allows(SessionState.IN_PROGRESS, SessionAction.RESUME))
        assertFalse(SessionStateMachine.allows(SessionState.PAUSED, SessionAction.RECORD_SET))
        assertTrue(SessionStateMachine.allows(SessionState.PAUSED, SessionAction.EDIT))
        SessionAction.entries.forEach { action ->
            assertFalse(SessionStateMachine.allows(SessionState.COMPLETED, action))
            assertFalse(SessionStateMachine.allows(SessionState.CANCELLED, action))
        }
    }

    @Test
    fun `pauses are excluded from elapsed time and freeze the rest timer`() {
        val running = session().copy(restEndsAt = 70_000, restTotalSeconds = 90)
        assertEquals(60_000, SessionClock.elapsedMillis(running, now = 60_000))
        assertEquals(10_000, SessionClock.restRemainingMillis(running, now = 60_000))

        val paused = SessionStateMachine.pause(running, now = 60_000)
        assertEquals(60_000, SessionClock.elapsedMillis(paused, now = 200_000))
        assertEquals(10_000, SessionClock.restRemainingMillis(paused, now = 200_000))

        val resumed = SessionStateMachine.resume(paused, now = 200_000)
        assertEquals(140_000, resumed.pausedMillis)
        assertEquals(210_000L, resumed.restEndsAt)
        assertEquals(65_000, SessionClock.elapsedMillis(resumed, now = 205_000))
        assertEquals(5_000, SessionClock.restRemainingMillis(resumed, now = 205_000))
    }

    @Test
    fun `rest remaining is recomputed from the deadline, so a long background gap ends it`() {
        val resting = session().copy(restEndsAt = 90_000)
        assertEquals(0, SessionClock.restRemainingMillis(resting, now = 600_000))
        assertEquals(0, SessionClock.restRemainingMillis(session(), now = 1))
    }

    @Test
    fun `finishing while paused does not count the pause and clears the rest timer`() {
        val paused = SessionStateMachine.pause(session().copy(restEndsAt = 50_000), now = 40_000)
        val done = SessionStateMachine.finish(paused, now = 100_000)
        assertEquals(SessionState.COMPLETED, done.state)
        assertEquals(40_000, SessionClock.elapsedMillis(done, now = 999_999))
        assertNull(done.restEndsAt)
        assertEquals(SessionState.CANCELLED, SessionStateMachine.cancel(session(), now = 5).state)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a finished session cannot be resumed`() {
        SessionStateMachine.resume(session(state = SessionState.COMPLETED), now = 1)
    }

    @Test
    fun `progress, current exercise and summary count only what was done`() {
        val bench = exercise(1, reps, listOf(set(1, 10, 20.0), set(2, 8, 22.5), set(3)))
        val plank = exercise(2, timed, listOf(set(1, 30), set(2)))
        val skipped = exercise(3, reps, listOf(set(1), set(2)), skipped = true)
        val pushUps = exercise(4, reps, listOf(set(1, 15)))
        val workout = session(bench, plank, skipped, pushUps)

        assertEquals(SessionProgress(completedSets = 4, totalSets = 6), SessionMath.progress(workout))
        assertEquals(0, SessionMath.currentExerciseIndex(workout))

        val summary = SessionMath.summarize(workout, now = 1_800_000)
        assertEquals(1_800_000, summary.durationMillis)
        assertEquals(3, summary.completedExercises)
        assertEquals(4, summary.completedSets)
        assertEquals(33, summary.totalReps)
        assertEquals(30, summary.totalSeconds)
        assertEquals(10 * 20.0 + 8 * 22.5, summary.volumeKg, 0.001)
    }

    @Test
    fun `entry defaults to the previous set, then last time, then the plan`() {
        val fresh = exercise(1, reps, listOf(set(1), set(2)))
        assertEquals(SetEntry(12, 20.0), SessionMath.defaultEntry(fresh, fresh.sets[0], lastTime = null))

        val last = LastPerformance(0, Measure.REPS, listOf(set(1, 9, 25.0), set(2, 7, 25.0)))
        assertEquals(SetEntry(7, 25.0), SessionMath.defaultEntry(fresh, fresh.sets[1], last))

        val started = exercise(1, reps, listOf(set(1, 10, 30.0), set(2)))
        assertEquals(SetEntry(10, 30.0), SessionMath.defaultEntry(started, started.sets[1], last))
        assertEquals(SetEntry(10, 30.0), SessionMath.defaultEntry(started, started.sets[0], last))

        // History measured differently (reps logged before the exercise became timed) is ignored.
        val plank = exercise(2, timed, listOf(set(1)))
        assertEquals(SetEntry(40, null), SessionMath.defaultEntry(plank, plank.sets[0], last))
    }

    @Test
    fun `timed targets use seconds for validation and duration`() {
        assertTrue(WorkoutRules.validate(timed).isEmpty())
        assertEquals(setOf(TargetError.REPS), WorkoutRules.validate(timed.copy(repsMax = 900)))
        assertEquals(setOf(TargetError.REPS), WorkoutRules.validate(reps.copy(repsMax = 200)))
        // 3 sets x 30 s, plus 2 rests x 60 s.
        assertEquals(90 + 120, WorkoutDuration.estimateSeconds(listOf(timed)))
        assertEquals(timed.copy(repsMin = 20), WorkoutRules.defaultTargetsFor(Measure.SECONDS).copy(restSeconds = 60))
    }
}
