package com.fitbuddy.core.database

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.data.backup.BackupCodec
import com.fitbuddy.data.backup.BackupFile
import com.fitbuddy.data.backup.BackupManager
import com.fitbuddy.data.backup.BackupWorkoutExercise
import com.fitbuddy.data.backup.Decoded
import com.fitbuddy.data.backup.DocumentFiles
import com.fitbuddy.data.backup.FileTooLargeException
import com.fitbuddy.data.backup.RestoreMode
import com.fitbuddy.data.backup.RestoreOutcome
import com.fitbuddy.data.backup.RestoreResult
import com.fitbuddy.data.backup.WorkoutSharing
import com.fitbuddy.data.repository.RoomHistoryRepository
import com.fitbuddy.data.repository.RoomMeasurementRepository
import com.fitbuddy.data.repository.RoomSetupRepository
import com.fitbuddy.data.repository.RoomWorkoutPlanRepository
import com.fitbuddy.data.repository.RoomWorkoutSessionRepository
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.ExerciseDraft
import com.fitbuddy.domain.model.ExerciseTargets
import com.fitbuddy.domain.model.ExperienceLevel
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.progress.MeasurementType
import com.fitbuddy.domain.repository.UserPreferencesRepository
import java.io.File
import java.time.DayOfWeek
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    private class FakePreferences : UserPreferencesRepository {
        val state = MutableStateFlow(UserPreferences(weightUnit = WeightUnit.KG, onboardingCompleted = true))
        override val preferences = state
        override suspend fun setWeightUnit(unit: WeightUnit) = state.update { it.copy(weightUnit = unit) }
        override suspend fun setOnboardingCompleted(completed: Boolean) = state.update { it.copy(onboardingCompleted = completed) }
    }

    /** One complete app data stack on its own in-memory database. */
    private inner class Phone {
        val database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
        val catalog = CatalogSeeder(database)
        val seeder = ExerciseSeeder(database, catalog) { context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() } }
        val preferences = FakePreferences()
        var now = 1_700_000_000_000L
        val plans = RoomWorkoutPlanRepository(database, seeder) { now }
        val sessions = RoomWorkoutSessionRepository(database, seeder) { now }
        val history = RoomHistoryRepository(database.progressDao())
        val measurements = RoomMeasurementRepository(database.progressDao())
        val backup = BackupManager(database, catalog, seeder, preferences, "test") { now }
        val sharing = WorkoutSharing(database, seeder, plans)

        suspend fun setUp() {
            RoomSetupRepository(database, catalog, preferences).completeSetup(
                UserProfile(displayName = "Sam", experience = ExperienceLevel.INTERMEDIATE, goals = setOf(FitnessGoal.entries.first()), createdAtEpochMillis = 1, updatedAtEpochMillis = 2),
                listOf(NewLocation(LocationType.GYM, "Gym", setOf("barbell", "dumbbells")), NewLocation(LocationType.HOME, "Home", emptySet())),
            )
            preferences.setWeightUnit(WeightUnit.LB)
        }

        suspend fun savePlan(): Long = plans.savePlan(
            PlanDraft(
                name = "Strength",
                splitType = SplitType.UPPER_LOWER,
                locationId = null,
                days = listOf(
                    DayDraft("Upper", listOf(ExerciseDraft("EX004", ExerciseTargets(3, 6, 8, 60.0, 120)))),
                    DayDraft("Lower", listOf(ExerciseDraft("EX001", ExerciseTargets(3, 5, 5, 100.0, 180)))),
                ),
            ),
            schedule = mapOf(DayOfWeek.MONDAY to 0, DayOfWeek.THURSDAY to 1),
        )

        /** A finished workout of the plan's first day, with every set done at [kg]. */
        suspend fun workout(planId: Long, kg: Double): Long {
            val dayId = plans.observePlans().first().single { it.id == planId }.days.first().id
            val id = sessions.startFromDay(dayId)
            sessions.observeSession(id).first()!!.exercises.single().sets.forEach { sessions.completeSet(it.id, 8, kg, null) }
            now += 600_000
            sessions.finish(id)
            now += 86_400_000
            return id
        }

        fun close() = database.close()
    }

    private val phones = mutableListOf<Phone>()

    private fun phone() = Phone().also { phones += it }

    @After
    fun tearDown() = phones.forEach { it.close() }

    private suspend fun Phone.read(json: String): BackupFile = (backup.readBackup(json) as Decoded.Ok).value

    private suspend fun Phone.fullHistory(): Phone {
        setUp()
        val planId = savePlan()
        workout(planId, 60.0)
        workout(planId, 65.0) // Sets two records over the first workout.
        measurements.add(MeasurementType.BODY_WEIGHT, 80.5, now)
        measurements.add(MeasurementType.WAIST, 84.0, now)
        return this
    }

    @Test
    fun aBackupRestoredOnANewPhoneRecreatesTheSameData() = runTest {
        val old = phone().fullHistory()
        val json = old.backup.createBackup()
        val original = old.read(json)
        assertEquals(2, original.workouts.size)
        assertEquals(2, original.personalRecords.size)

        val new = phone()
        val outcome = new.backup.restore(new.read(json), RestoreMode.REPLACE)
        assertEquals(RestoreOutcome.Done(RestoreResult(true, 2, 1, 0, 2, 0, 2, 0)), outcome)
        assertEquals(WeightUnit.LB, new.preferences.state.value.weightUnit)

        // Exporting again gives the same file, apart from the export time.
        val again = new.read(new.backup.createBackup())
        assertEquals(original.copy(exportedAt = 0), again.copy(exportedAt = 0))
        assertEquals(2, new.history.observeCompletedSessions().first().size)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), new.plans.observeSchedule().first().keys)
    }

    @Test
    fun mergingSkipsWhatIsAlreadyThereAndKeepsTheCurrentData() = runTest {
        val phone = phone().fullHistory()
        val backup = phone.read(phone.backup.createBackup())

        // A measurement added after the backup must survive a merge.
        phone.measurements.add(MeasurementType.BODY_WEIGHT, 79.0, phone.now + 1)
        val outcome = phone.backup.restore(backup, RestoreMode.MERGE) as RestoreOutcome.Done
        assertEquals(RestoreResult(false, 0, 0, 1, 0, 2, 0, 2), outcome.result)
        assertEquals(1, phone.plans.observePlans().first().size)
        assertEquals(2, phone.history.observeCompletedSessions().first().size)
        assertEquals(2, phone.measurements.observe(MeasurementType.BODY_WEIGHT).first().size)
    }

    @Test
    fun mergingIntoAnotherPhoneAddsOnlyTheMissingItems() = runTest {
        val old = phone().fullHistory()
        val backup = old.read(old.backup.createBackup())

        val other = phone()
        other.setUp() // Same "Gym" and "Home" locations, no plans or history.
        other.preferences.setWeightUnit(WeightUnit.KG)
        val result = (other.backup.restore(backup, RestoreMode.MERGE) as RestoreOutcome.Done).result
        assertEquals(RestoreResult(false, 0, 1, 0, 2, 0, 2, 0), result)
        assertEquals("Merge keeps this phone's units", WeightUnit.KG, other.preferences.state.value.weightUnit)
        assertEquals(2, other.history.observeRecords().first().size)
    }

    @Test
    fun replaceWaitsUntilTheWorkoutInProgressIsFinished() = runTest {
        val phone = phone().fullHistory()
        val backup = phone.read(phone.backup.createBackup())
        val active = phone.sessions.startEmpty()

        assertEquals(RestoreOutcome.WorkoutInProgress, phone.backup.restore(backup, RestoreMode.REPLACE))
        assertEquals(active, phone.sessions.activeSessionId())
    }

    @Test
    fun aRestoreThatFailsHalfwayChangesNothing() = runTest {
        val phone = phone().fullHistory()
        val good = phone.read(phone.backup.createBackup())
        // Bypasses validation: the last workout references an exercise the catalogue lacks,
        // so its insert fails on the foreign key after everything else was deleted and re-added.
        val broken = good.copy(
            workouts = good.workouts.mapIndexed { index, workout ->
                if (index < good.workouts.lastIndex) workout else workout.copy(exercises = workout.exercises.map<BackupWorkoutExercise, BackupWorkoutExercise> { it.copy(exerciseId = "EX999") })
            },
        )
        try {
            phone.backup.restore(broken, RestoreMode.REPLACE)
            fail("Expected the insert to fail")
        } catch (_: Exception) {
            // Expected.
        }
        assertEquals(good.copy(exportedAt = 0), phone.read(phone.backup.createBackup()).copy(exportedAt = 0))
    }

    @Test
    fun aSharedWorkoutKeepsThePlanButNotTheWeights() = runTest {
        val sender = phone()
        val planId = sender.savePlan()
        val file = sender.sharing.export(planId)!!
        assertEquals("strength-fitbuddy.json", file.fileName)

        val friend = phone()
        val import = (friend.sharing.read(file.json) as Decoded.Ok).value
        val newId = friend.sharing.save(import)
        val plan = friend.plans.observePlans().first().single { it.id == newId }
        assertEquals("Strength", plan.name)
        assertEquals(listOf("Upper", "Lower"), plan.days.map { it.name })
        assertEquals(listOf("EX004", "EX001"), plan.days.flatMap { day -> day.exercises.map { it.exerciseId } })
        assertTrue(plan.days.flatMap { it.exercises }.all { it.targets.targetWeightKg == null })
        assertNull(plan.locationId)
        assertEquals("The friend's schedule is untouched", emptyMap<DayOfWeek, Long>(), friend.plans.observeSchedule().first())
    }

    @Test
    fun documentsAreWrittenAndReadThroughTheContentResolver() = runTest {
        val files = DocumentFiles(context.contentResolver)
        val target = File(context.cacheDir, "backup-test.json").apply { writeText("old content that is longer than the new one") }
        val uri = Uri.fromFile(target)

        files.writeText(uri, "{}")
        assertEquals("Overwriting truncates the old file", "{}", files.readText(uri, 100))
        try {
            files.readText(uri, maxBytes = 1)
            fail("Expected the size limit to apply")
        } catch (_: FileTooLargeException) {
            // Expected.
        }
        assertTrue(BackupCodec.MAX_BACKUP_BYTES > 10_000_000)
        target.delete()
    }
}
