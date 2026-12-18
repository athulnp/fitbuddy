package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitbuddy.data.repository.RoomWorkoutPlanRepository
import com.fitbuddy.data.repository.RoomWorkoutSessionRepository
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.ExerciseDraft
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.Measure
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.SessionState
import com.fitbuddy.domain.model.SetStatus
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.WorkoutSession
import com.fitbuddy.domain.session.SessionClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutSessionRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
    private val seeder = ExerciseSeeder(database, CatalogSeeder(database)) {
        context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() }
    }
    private var now = 1_000_000L
    private val plans = RoomWorkoutPlanRepository(database, seeder) { now }
    private val sessions = RoomWorkoutSessionRepository(database, seeder) { now }

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FitBuddyDatabase::class.java)

    @After
    fun tearDown() = database.close()

    private val bench = ExerciseTargets(2, 8, 12, targetWeightKg = 40.0, restSeconds = 90)
    private val plank = ExerciseTargets(2, 20, 40, targetWeightKg = null, restSeconds = 60, measure = Measure.SECONDS)

    /** Plan "Strength" with one day: barbell bench press (EX004) then plank (EX051). */
    private suspend fun startWorkout(): Long {
        val planId = plans.savePlan(
            PlanDraft("Strength", SplitType.CUSTOM, null, listOf(DayDraft("Push", listOf(ExerciseDraft("EX004", bench), ExerciseDraft("EX051", plank))))),
        )
        return sessions.startFromDay(plans.observePlans().first().single { it.id == planId }.days.single().id)
    }

    private suspend fun session(id: Long): WorkoutSession = sessions.observeSession(id).first()!!

    private inline fun assertRejected(block: () -> Unit) {
        try {
            block()
            fail("expected the repository to reject this")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun startingCopiesThePlanAndLaterPlanChangesDoNotRewriteIt() = runTest {
        val id = startWorkout()
        assertEquals(id, sessions.startEmpty())
        assertEquals(id, sessions.activeSessionId())

        val started = session(id)
        assertEquals("Strength", started.planName)
        assertEquals("Push", started.dayName)
        assertEquals(listOf("Barbell bench press", "Plank"), started.exercises.map { it.exerciseName })
        assertEquals(bench, started.exercises[0].targets)
        assertEquals(Measure.SECONDS, started.exercises[1].targets.measure)
        assertEquals(listOf(1, 2), started.exercises[0].sets.map { it.setNumber })

        val plan = plans.observePlans().first().single()
        plans.updateTargets(plan.days.single().exercises.first().id, bench.copy(sets = 5))
        plans.deletePlan(plan.id)
        val after = session(id)
        assertNull(after.sourceDayId)
        assertEquals(bench, after.exercises[0].targets)
        assertEquals(2, after.exercises[0].sets.size)
    }

    @Test
    fun completingASetPersistsItAndStartsRestFromAStoredDeadline() = runTest {
        val id = startWorkout()
        val first = session(id).exercises[0].sets[0]
        sessions.completeSet(first.id, amount = 10, weightKg = 40.0, rpe = 8)

        val afterFirst = session(id)
        val saved = afterFirst.exercises[0].sets[0]
        assertEquals(SetStatus.COMPLETED, saved.status)
        assertEquals(10, saved.actualReps)
        assertEquals(8, saved.rpe)
        assertEquals(now, saved.completedAt)
        assertEquals(now + 90_000, afterFirst.restEndsAt)

        // Correcting a set later keeps its time and does not restart the rest.
        now += 200_000
        sessions.skipRest(id)
        sessions.completeSet(first.id, amount = 9, weightKg = 42.5, rpe = null)
        val corrected = session(id)
        assertEquals(9, corrected.exercises[0].sets[0].actualReps)
        assertEquals(1_000_000L, corrected.exercises[0].sets[0].completedAt)
        assertNull(corrected.restEndsAt)

        assertRejected { sessions.completeSet(corrected.exercises[1].sets[0].id, amount = 900, weightKg = null, rpe = null) }
    }

    @Test
    fun theLastSetDoesNotStartARest() = runTest {
        val id = startWorkout()
        session(id).exercises.flatMap { it.sets }.forEach { set -> sessions.completeSet(set.id, 30, null, null) }
        assertNull(session(id).restEndsAt)
    }

    @Test
    fun pauseFreezesTheClockAndRestAndBlocksNewSets() = runTest {
        val id = startWorkout()
        sessions.completeSet(session(id).exercises[0].sets[0].id, 10, 40.0, null)
        now += 30_000
        sessions.pause(id)
        now += 600_000

        val paused = session(id)
        assertEquals(SessionState.PAUSED, paused.state)
        assertEquals(30_000, SessionClock.elapsedMillis(paused, now))
        assertEquals(60_000, SessionClock.restRemainingMillis(paused, now))
        assertRejected { sessions.completeSet(paused.exercises[0].sets[1].id, 10, 40.0, null) }

        sessions.resume(id)
        val resumed = session(id)
        assertEquals(60_000, SessionClock.restRemainingMillis(resumed, now))
        assertEquals(30_000, SessionClock.elapsedMillis(resumed, now))
    }

    @Test
    fun replacingKeepsCompletedSetsWithTheOriginalExercise() = runTest {
        val id = startWorkout()
        val benchEntry = session(id).exercises[0]
        sessions.completeSet(benchEntry.sets[0].id, 10, 40.0, null)
        sessions.replaceExercise(benchEntry.id, "EX003")

        val split = session(id).exercises
        assertEquals(listOf("EX004", "EX003", "EX051"), split.map { it.exerciseId })
        assertEquals(listOf(SetStatus.COMPLETED), split[0].sets.map { it.status })
        assertEquals(listOf(1), split[1].sets.map { it.setNumber })
        assertEquals("EX004", split[1].plannedExerciseId)

        // No sets done yet: replaced in place; switching to a timed exercise resets the amounts.
        sessions.replaceExercise(split[1].id, "EX049")
        val timed = session(id).exercises[1]
        assertEquals("EX049", timed.exerciseId)
        assertEquals(Measure.SECONDS, timed.targets.measure)
        assertEquals(20, timed.targets.repsMin)
    }

    @Test
    fun onlyIncompleteSetsCanBeRemovedAndNumbersStayInOrder() = runTest {
        val id = startWorkout()
        val entry = session(id).exercises[0]
        sessions.completeSet(entry.sets[0].id, 10, 40.0, null)
        val third = sessions.addSet(entry.id)
        sessions.removeSet(entry.sets[1].id)
        val sets = session(id).exercises[0].sets
        assertEquals(listOf(1, 2), sets.map { it.setNumber })
        assertEquals(third, sets[1].id)
        assertRejected { sessions.removeSet(entry.sets[0].id) }
    }

    @Test
    fun finishingEndsTheWorkoutAndFeedsLastPerformanceButCancellingDoesNot() = runTest {
        val first = startWorkout()
        sessions.completeSet(session(first).exercises[0].sets[0].id, 10, 40.0, null)
        sessions.setNotes(first, "Felt strong")
        now += 1_800_000
        sessions.finish(first)
        val done = session(first)
        assertEquals(SessionState.COMPLETED, done.state)
        assertEquals("Felt strong", done.notes)
        assertNull(sessions.activeSessionId())
        assertRejected { sessions.resume(first) }

        val cancelled = sessions.startEmpty()
        sessions.addExercise(cancelled, "EX004")
        sessions.completeSet(session(cancelled).exercises[0].sets[0].id, 3, 100.0, null)
        sessions.cancel(cancelled)

        val last = sessions.lastPerformance("EX004", excludingSessionId = -1)!!
        assertEquals(done.startedAt, last.startedAt)
        assertEquals(listOf(10), last.sets.map { it.actualReps })
        assertNull(sessions.lastPerformance("EX051", excludingSessionId = -1))
    }

    @Test
    fun migratingFromVersion4AddsSessionTablesAndDefaultsToReps() {
        val dbName = "session-migration-test.db"
        migrationHelper.createDatabase(dbName, 4).use { db ->
            db.execSQL(
                "INSERT INTO exercise (id, name, description, movement_pattern, difficulty, instructions, common_mistakes, safety_notes) " +
                    "VALUES ('EX051', 'Plank', '', 'ANTI_ROTATION', 'BEGINNER', 'Hold', '', '')",
            )
            db.execSQL("INSERT INTO workout_plan (id, name, split_type, created_at, updated_at) VALUES (1, 'Plan', 'CUSTOM', 1, 1)")
            db.execSQL("INSERT INTO workout_day (id, plan_id, name, position) VALUES (1, 1, 'Day', 0)")
            db.execSQL(
                "INSERT INTO workout_exercise (day_id, exercise_id, position, sets, reps_min, reps_max, rest_seconds) VALUES (1, 'EX051', 0, 3, 8, 12, 60)",
            )
        }
        migrationHelper.runMigrationsAndValidate(dbName, 5, true).use { db ->
            db.query("SELECT measure FROM workout_exercise").use { assertTrue(it.moveToFirst()); assertEquals("REPS", it.getString(0)) }
            db.query("SELECT measure FROM exercise").use { assertTrue(it.moveToFirst()); assertEquals("REPS", it.getString(0)) }
            db.query("SELECT COUNT(*) FROM workout_session").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
        }
    }
}
