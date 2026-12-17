package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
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
    private val assetCount = ExerciseSeed.parse(
        context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() },
    ).exercises.size

    @get:Rule
    val migrationHelper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FitBuddyDatabase::class.java)

    @After
    fun tearDown() = database.close()

    @Test
    fun seedImportsEveryExerciseOnceAndRecordsTheVersion() = runTest {
        ExerciseSeeder(database, readAsset).ensureSeeded()
        ExerciseSeeder(database, readAsset).ensureSeeded() // A fresh seeder, as after a restart.

        assertEquals(assetCount, database.exerciseDao().count())
        assertEquals(ExerciseSeed.VERSION, database.catalogDao().seedVersion("exercises"))
    }

    @Test
    fun repositoryReturnsSortedExercisesWithTheirDetailsIntact() = runTest {
        val exercises = RoomExerciseRepository(database.exerciseDao(), ExerciseSeeder(database, readAsset))
            .observeExercises().first()

        assertEquals(exercises.map { it.name.lowercase() }.sorted(), exercises.map { it.name.lowercase() })
        val bench = exercises.single { it.id == "EX004" }
        assertEquals(setOf("barbell", "weight_plates", "bench"), bench.equipmentIds)
        assertEquals(4, bench.instructions.size)
        assertTrue(bench.instructions.first().contains(","))
        assertEquals(listOf("EX003", "EX006"), bench.alternativeIds)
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

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
