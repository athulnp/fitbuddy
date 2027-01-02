package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitbuddy.data.repository.RoomHistoryRepository
import com.fitbuddy.data.repository.RoomMeasurementRepository
import com.fitbuddy.data.repository.RoomWorkoutSessionRepository
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.progress.RecordType
import com.fitbuddy.domain.progress.TrainedExercise
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProgressRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
    private val seeder = ExerciseSeeder(database, CatalogSeeder(database)) {
        context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() }
    }
    private var now = 1_000_000L
    private val sessions = RoomWorkoutSessionRepository(database, seeder) { now }
    private val history = RoomHistoryRepository(database.progressDao())
    private val measurements = RoomMeasurementRepository(database.progressDao())

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FitBuddyDatabase::class.java)

    @After
    fun tearDown() = database.close()

    /** A finished bench press workout with the given sets (reps to kg), lasting ten minutes. */
    private suspend fun benchWorkout(vararg sets: Pair<Int, Double>, finish: Boolean = true): Long {
        val id = sessions.startEmpty()
        val exerciseId = sessions.addExercise(id, "EX004")
        val existing = sessions.observeSession(id).first()!!.exercises.single().sets
        repeat(sets.size - existing.size) { sessions.addSet(exerciseId) }
        sessions.observeSession(id).first()!!.exercises.single().sets.zip(sets).forEach { (set, values) ->
            sessions.completeSet(set.id, values.first, values.second, null)
        }
        sessions.observeSession(id).first()!!.exercises.single().sets.drop(sets.size).forEach { sessions.removeSet(it.id) }
        now += 600_000
        if (finish) sessions.finish(id) else sessions.cancel(id)
        now += 86_400_000
        return id
    }

    @Test
    fun theFirstWorkoutIsABaselineAndBeatingItRecordsNewBests() = runTest {
        val first = benchWorkout(10 to 60.0, 8 to 65.0, 8 to 65.0)
        assertTrue(history.observeSessionRecords(first).first().isEmpty())

        benchWorkout(5 to 100.0, finish = false) // Cancelled: never counts.
        val second = benchWorkout(8 to 67.5, 10 to 60.0, 6 to 70.0)
        val records = history.observeSessionRecords(second).first()
        assertEquals(setOf(RecordType.HEAVIEST_WEIGHT), records.map { it.type }.toSet())
        assertEquals(70.0, records.single().value, 0.0)
        assertEquals("Barbell bench press", records.single().exerciseName)

        val third = benchWorkout(10 to 70.0)
        assertEquals(setOf(RecordType.BEST_SET_VOLUME), history.observeSessionRecords(third).first().map { it.type }.toSet())
        assertEquals(2, history.observeRecords().first().size)
    }

    @Test
    fun completedWorkoutsAreSummarisedInSql() = runTest {
        val id = benchWorkout(10 to 60.0, 8 to 65.0)
        benchWorkout(5 to 100.0, finish = false)
        val stats = history.observeCompletedSessions().first()
        assertEquals(listOf(id), stats.map { it.sessionId })
        val only = stats.single()
        assertEquals(2, only.completedSets)
        assertEquals(1, only.exercises)
        assertEquals(10 * 60.0 + 8 * 65.0, only.volumeKg, 0.001)
        assertEquals(600_000L, only.durationMillis)
        assertEquals(null, only.title)
    }

    @Test
    fun exerciseHistoryListsEachFinishedWorkoutNewestFirst() = runTest {
        val older = benchWorkout(10 to 60.0)
        val newer = benchWorkout(8 to 62.5, 8 to 62.5)
        val sessionsForBench = history.observeExerciseHistory("EX004").first()
        assertEquals(listOf(newer, older), sessionsForBench.map { it.sessionId })
        assertEquals(listOf(8, 8), sessionsForBench.first().sets.map { it.amount })
        assertTrue(history.observeExerciseHistory("EX001").first().isEmpty())
    }

    @Test
    fun trainedExercisesCountCompletedSetsOfFinishedWorkoutsSinceATime() = runTest {
        benchWorkout(10 to 60.0)
        val since = now
        benchWorkout(5 to 100.0, finish = false)
        val started = now
        benchWorkout(8 to 62.5, 8 to 62.5)
        assertEquals(listOf(TrainedExercise("EX004", started, 2)), history.observeTrainedExercises(since).first())
    }

    @Test
    fun measurementsAreValidatedAndTheLatestOfEachTypeIsKept() = runTest {
        measurements.add(MeasurementType.BODY_WEIGHT, 80.0, measuredAt = 1)
        val latest = measurements.add(MeasurementType.BODY_WEIGHT, 79.2, measuredAt = 2)
        measurements.add(MeasurementType.WAIST, 85.0, measuredAt = 1)
        try {
            measurements.add(MeasurementType.BODY_FAT, 95.0, measuredAt = 3)
            fail("implausible values are rejected")
        } catch (expected: IllegalArgumentException) {
        }
        assertEquals(listOf(80.0, 79.2), measurements.observe(MeasurementType.BODY_WEIGHT).first().map { it.value })
        assertEquals(79.2, measurements.observeLatest().first().getValue(MeasurementType.BODY_WEIGHT).value, 0.0)

        measurements.delete(latest)
        assertEquals(80.0, measurements.observeLatest().first().getValue(MeasurementType.BODY_WEIGHT).value, 0.0)
    }

    @Test
    fun migratingFromVersion5AddsRecordAndMeasurementTables() {
        val name = "progress-migration-test.db"
        migrationHelper.createDatabase(name, 5).close()
        migrationHelper.runMigrationsAndValidate(name, 6, true).use { db ->
            db.query("SELECT COUNT(*) FROM personal_record").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
            db.query("SELECT COUNT(*) FROM progress_measurement").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
        }
    }
}
