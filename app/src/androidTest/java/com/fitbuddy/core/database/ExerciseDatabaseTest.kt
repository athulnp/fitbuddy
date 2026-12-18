package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.data.repository.RoomExerciseRepository
import com.fitbuddy.data.seed.ExerciseSeed
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExerciseDatabaseTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
    private val readAsset: suspend () -> String = {
        context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() }
    }
    private val seed = ExerciseSeed.parse(
        context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() },
    )
    private val assetCount = seed.exercises.size

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FitBuddyDatabase::class.java)

    @After
    fun tearDown() = database.close()

    @Test
    fun seedImportsEveryExerciseOnceAndRecordsTheVersion() = runTest {
        ExerciseSeeder(database, CatalogSeeder(database), readAsset).ensureSeeded()
        ExerciseSeeder(database, CatalogSeeder(database), readAsset).ensureSeeded() // A fresh seeder, as after a restart.

        assertEquals(assetCount, database.exerciseDao().count())
        assertEquals(ExerciseSeed.VERSION, database.catalogDao().seedVersion("exercises"))
        assertLinkCountsMatchTheSeed()
    }

    @Test
    fun reseedingAfterAVersionBumpReplacesTheLinksWithoutDuplicates() = runTest {
        ExerciseSeeder(database, CatalogSeeder(database), readAsset).ensureSeeded()
        database.catalogDao().setSeedVersion(SeedMetadataEntity("exercises", ExerciseSeed.VERSION - 1))

        ExerciseSeeder(database, CatalogSeeder(database), readAsset).ensureSeeded()
        assertEquals(assetCount, database.exerciseDao().count())
        assertLinkCountsMatchTheSeed()
    }

    private fun count(table: String) = database.query("SELECT COUNT(*) FROM $table", null).use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun assertLinkCountsMatchTheSeed() {
        assertEquals(seed.exercises.sumOf { it.primaryMuscles.size + it.secondaryMuscles.size }, count("exercise_muscle"))
        assertEquals(seed.exercises.sumOf { it.equipment.size }, count("exercise_equipment"))
        assertEquals(seed.exercises.sumOf { it.alternatives.size }, count("exercise_alternative"))
    }

    @Test
    fun repositoryReturnsSortedExercisesWithTheirDetailsIntact() = runTest {
        val exercises = RoomExerciseRepository(database.exerciseDao(), ExerciseSeeder(database, CatalogSeeder(database), readAsset))
            .observeExercises().first()

        assertEquals(exercises.map { it.name.lowercase() }.sorted(), exercises.map { it.name.lowercase() })
        val bench = exercises.single { it.id == "EX004" }
        assertEquals(setOf("barbell", "weight_plates", "bench"), bench.equipmentIds)
        assertEquals(4, bench.instructions.size)
        assertTrue(bench.instructions.first().contains(","))
        assertEquals(listOf("EX003", "EX006"), bench.alternativeIds)
        assertEquals(seed.exercises.single { it.id == "EX004" }.primaryMuscles, bench.primaryMuscles)
        assertEquals(seed.exercises.single { it.id == "EX004" }.secondaryMuscles, bench.secondaryMuscles)
    }

    @Test
    fun migratingFromVersion1KeepsUserDataAndAddsTheExerciseTable() {
        migrationHelper.createDatabase(TEST_DB, 1).use { db ->
            db.execSQL("INSERT INTO workout_location (type, name, created_at) VALUES ('HOME', 'Flat', 1)")
        }
        migrationHelper.runMigrationsAndValidate(TEST_DB, 2, true).use { db ->
            db.query("SELECT name FROM workout_location").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Flat", cursor.getString(0))
            }
            db.query("SELECT COUNT(*) FROM exercise").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }

    @Test
    fun migratingFromVersion3MovesExerciseLinksIntoJoinTablesAndKeepsPlans() = runTest {
        migrationHelper.createDatabase(TEST_DB_V3, 3).use { db ->
            db.execSQL(
                "INSERT INTO exercise (id, name, description, primary_muscles, secondary_muscles, movement_pattern, " +
                    "difficulty, equipment_ids, instructions, common_mistakes, safety_notes, alternative_ids) " +
                    "VALUES ('EX004', 'Old name', '', 'CHEST', 'TRICEPS', 'PUSH', 'BEGINNER', 'barbell', 'Go', '', '', 'EX003')",
            )
            db.execSQL("INSERT INTO seed_metadata (`key`, version) VALUES ('exercises', 1)")
            db.execSQL("INSERT INTO workout_plan (id, name, split_type, created_at, updated_at) VALUES (1, 'Plan', 'FULL_BODY', 1, 1)")
            db.execSQL("INSERT INTO workout_day (id, plan_id, name, position) VALUES (1, 1, 'Full body', 0)")
            db.execSQL(
                "INSERT INTO workout_exercise (day_id, exercise_id, position, sets, reps_min, reps_max, rest_seconds) " +
                    "VALUES (1, 'EX004', 0, 3, 8, 12, 90)",
            )
        }
        migrationHelper.runMigrationsAndValidate(TEST_DB_V3, 4, true).use { db ->
            db.query("SELECT exercise_id FROM workout_exercise").use { assertTrue(it.moveToFirst()); assertEquals("EX004", it.getString(0)) }
            db.query("SELECT COUNT(*) FROM exercise_muscle").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
        }

        // The bumped seed version makes the first read refill the join tables.
        val upgraded = Room.databaseBuilder(context, FitBuddyDatabase::class.java, TEST_DB_V3).build()
        try {
            val exercises = RoomExerciseRepository(upgraded.exerciseDao(), ExerciseSeeder(upgraded, CatalogSeeder(upgraded), readAsset))
                .observeExercises().first()
            val bench = exercises.single { it.id == "EX004" }
            assertEquals(setOf("barbell", "weight_plates", "bench"), bench.equipmentIds)
            assertEquals(listOf("EX003", "EX006"), bench.alternativeIds)
            assertEquals(ExerciseSeed.VERSION, upgraded.catalogDao().seedVersion("exercises"))
            assertEquals(1, upgraded.workoutPlanDao().observeExercises().first().size)
        } finally {
            upgraded.close()
        }
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
        const val TEST_DB_V3 = "migration-v3-test.db"
    }
}
