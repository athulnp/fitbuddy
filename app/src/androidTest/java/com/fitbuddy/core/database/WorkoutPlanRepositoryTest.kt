package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitbuddy.data.repository.RoomLocationRepository
import com.fitbuddy.data.repository.RoomWorkoutPlanRepository
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.domain.model.DayDraft
import com.fitbuddy.domain.model.ExerciseDraft
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.PlanDraft
import com.fitbuddy.domain.model.SplitType
import com.fitbuddy.domain.planner.WorkoutRules
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkoutPlanRepositoryTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
    private val exerciseSeeder = ExerciseSeeder(database, CatalogSeeder(database)) {
        context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() }
    }
    private val repository = RoomWorkoutPlanRepository(database, exerciseSeeder)

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FitBuddyDatabase::class.java)

    @After
    fun tearDown() = database.close()

    private suspend fun plan(id: Long) = repository.observePlans().first().single { it.id == id }

    @Test
    fun createdPlanHasTheSplitsDaysAndKeepsExerciseOrderAndTargets() = runTest {
        val id = repository.createPlan("  PPL  ", SplitType.PUSH_PULL_LEGS, locationId = null)
        val push = plan(id).days.first()
        repository.addExercise(push.id, "EX004", WorkoutRules.defaultTargets)
        repository.addExercise(push.id, "EX011", WorkoutRules.defaultTargets.copy(sets = 4, targetWeightKg = 20.0))

        val saved = plan(id)
        assertEquals("PPL", saved.name)
        assertEquals(listOf("Push", "Pull", "Legs"), saved.days.map { it.name })
        assertEquals(listOf("EX004", "EX011"), saved.days.first().exercises.map { it.exerciseId })
        assertEquals(20.0, saved.days.first().exercises.last().targets.targetWeightKg!!, 0.0)
    }

    @Test
    fun reorderingDaysAndExercisesPersists() = runTest {
        val id = repository.createPlan("Plan", SplitType.UPPER_LOWER, null)
        val (upper, lower) = plan(id).days
        val a = repository.addExercise(upper.id, "EX001", WorkoutRules.defaultTargets)
        val b = repository.addExercise(upper.id, "EX018", WorkoutRules.defaultTargets)

        repository.reorderDays(id, listOf(lower.id, upper.id))
        repository.reorderExercises(upper.id, listOf(b, a))

        val saved = plan(id)
        assertEquals(listOf("Lower", "Upper"), saved.days.map { it.name })
        assertEquals(listOf("EX018", "EX001"), saved.days.last().exercises.map { it.exerciseId })
    }

    @Test
    fun duplicatingAPlanCopiesEverythingAndStaysIndependent() = runTest {
        val id = repository.createPlan("Original", SplitType.FULL_BODY, null)
        val day = plan(id).days.single()
        repository.addExercise(day.id, "EX034", WorkoutRules.defaultTargets)

        val copyId = repository.duplicatePlan(id, "Copy")
        val copy = plan(copyId)
        assertEquals("Copy", copy.name)
        assertEquals(listOf("EX034"), copy.days.single().exercises.map { it.exerciseId })
        assertNotEquals(day.id, copy.days.single().id)

        repository.removeExercise(copy.days.single().exercises.single().id)
        assertEquals(1, plan(id).days.single().exercises.size)
    }

    @Test
    fun deletingCascadesToDaysExercisesAndSchedule() = runTest {
        val id = repository.createPlan("Plan", SplitType.AB_SPLIT, null)
        val dayA = plan(id).days.first()
        repository.addExercise(dayA.id, "EX001", WorkoutRules.defaultTargets)
        repository.setScheduledDay(DayOfWeek.MONDAY, dayA.id)
        assertEquals(mapOf(DayOfWeek.MONDAY to dayA.id), repository.observeSchedule().first())

        repository.deleteDay(dayA.id)
        assertTrue(repository.observeSchedule().first().isEmpty())

        repository.deletePlan(id)
        assertTrue(repository.observePlans().first().isEmpty())
        assertEquals(0, database.workoutPlanDao().observeExercises().first().size)
    }

    @Test
    fun deletingTheLocationKeepsThePlanWithoutALocation() = runTest {
        val locations = RoomLocationRepository(database.locationDao(), database.catalogDao(), CatalogSeeder(database))
        val locationId = locations.addLocation(NewLocation(LocationType.HOME, "Home", emptySet()))
        val id = repository.createPlan("Home plan", SplitType.FULL_BODY, locationId)

        locations.deleteLocation(locationId)
        assertNull(plan(id).locationId)
    }

    @Test
    fun savingADraftStoresEverythingInOrderAndReplacesTheScheduleOnlyWhenAsked() = runTest {
        val existing = repository.createPlan("Old", SplitType.FULL_BODY, null)
        repository.setScheduledDay(DayOfWeek.SUNDAY, plan(existing).days.single().id)

        val draft = PlanDraft(
            name = "Generated",
            splitType = SplitType.UPPER_LOWER,
            locationId = null,
            days = listOf(
                DayDraft("Upper", listOf(ExerciseDraft("EX004", WorkoutRules.defaultTargets), ExerciseDraft("EX018", WorkoutRules.defaultTargets))),
                DayDraft("Lower", listOf(ExerciseDraft("EX034", WorkoutRules.defaultTargets.copy(sets = 2)))),
            ),
        )
        val kept = repository.savePlan(draft, schedule = null)
        assertEquals(setOf(DayOfWeek.SUNDAY), repository.observeSchedule().first().keys)

        val id = repository.savePlan(draft, schedule = mapOf(DayOfWeek.MONDAY to 0, DayOfWeek.THURSDAY to 1))
        val saved = plan(id)
        assertEquals(listOf("Upper", "Lower"), saved.days.map { it.name })
        assertEquals(listOf("EX004", "EX018"), saved.days.first().exercises.map { it.exerciseId })
        assertEquals(2, saved.days.last().exercises.single().targets.sets)
        assertEquals(mapOf(DayOfWeek.MONDAY to saved.days[0].id, DayOfWeek.THURSDAY to saved.days[1].id), repository.observeSchedule().first())
        assertEquals(3, repository.observePlans().first().size)
        assertNotEquals(kept, id)
    }

    @Test
    fun migratingFromVersion2AddsThePlannerTablesAndKeepsExercises() {
        migrationHelper.createDatabase(TEST_DB, 2).use { db ->
            db.execSQL(
                "INSERT INTO exercise (id, name, description, primary_muscles, secondary_muscles, movement_pattern, " +
                    "difficulty, equipment_ids, instructions, common_mistakes, safety_notes, alternative_ids) " +
                    "VALUES ('EX001', 'Push-up', '', 'CHEST', '', 'PUSH', 'BEGINNER', '', 'Go', '', '', '')",
            )
        }
        migrationHelper.runMigrationsAndValidate(TEST_DB, 3, true).use { db ->
            db.query("SELECT COUNT(*) FROM exercise").use { assertTrue(it.moveToFirst()); assertEquals(1, it.getInt(0)) }
            db.query("SELECT COUNT(*) FROM workout_plan").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
        }
    }

    private companion object {
        const val TEST_DB = "planner-migration-test.db"
    }
}
