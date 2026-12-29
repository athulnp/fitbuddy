package com.fitbuddy.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitbuddy.data.backup.BackupManager
import com.fitbuddy.data.backup.Decoded
import com.fitbuddy.data.seed.ExerciseSeed
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Release check: a database from the very first release, with user data in it, upgrades
 * through every migration to the current schema and opens in the real app database.
 */
@RunWith(AndroidJUnit4::class)
class MigrationChainTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-chain-test.db"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FitBuddyDatabase::class.java)

    @After
    fun tearDown() {
        context.deleteDatabase(name)
    }

    @Test
    fun version1DataSurvivesEveryMigrationAndOpensInTheCurrentApp() {
        helper.createDatabase(name, 1).use { db ->
            db.execSQL(
                """INSERT INTO user_profile (id, display_name, birth_year, height_cm, experience, days_per_week, session_minutes,
                   avoided_movements, preferred_muscles, limitations_note, created_at, updated_at)
                   VALUES (1, 'Sam', 1990, 180, 'INTERMEDIATE', 3, 45, 'LUNGE', 'BACK,CHEST', 'Knee', 10, 20)""",
            )
            db.execSQL("INSERT INTO fitness_goal (id, sort_order) VALUES ('${com.fitbuddy.domain.model.FitnessGoal.entries.first().name}', 0)")
            db.execSQL("INSERT INTO user_fitness_goal (profile_id, goal_id) VALUES (1, '${com.fitbuddy.domain.model.FitnessGoal.entries.first().name}')")
            db.execSQL("INSERT INTO equipment (id, name, category, sort_order) VALUES ('barbell', 'Barbell', 'FREE_WEIGHTS', 0)")
            db.execSQL("INSERT INTO workout_location (id, type, name, created_at) VALUES (5, 'GYM', 'Gym', 30)")
            db.execSQL("INSERT INTO user_equipment (location_id, equipment_id) VALUES (5, 'barbell')")
        }

        // Validates the schema after each step against the exported schema files.
        helper.runMigrationsAndValidate(name, 6, true).close()

        // The real database class (identity hash, type converters, DAOs) reads the upgraded file.
        val database = Room.databaseBuilder(context, FitBuddyDatabase::class.java, name).build()
        try {
            val catalog = CatalogSeeder(database)
            val seeder = ExerciseSeeder(database, catalog) { context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() } }
            val preferences = object : UserPreferencesRepository {
                override val preferences = MutableStateFlow(UserPreferences(WeightUnit.KG, true))
                override suspend fun setWeightUnit(unit: WeightUnit) = Unit
                override suspend fun setOnboardingCompleted(completed: Boolean) = Unit
            }
            runBlocking {
                // Seeding after the upgrade must not disturb user rows.
                val backup = BackupManager(database, catalog, seeder, preferences, "test")
                val file = (backup.readBackup(backup.createBackup()) as Decoded.Ok).value
                val profile = file.profile!!
                assertEquals("Sam", profile.displayName)
                assertEquals(listOf(com.fitbuddy.domain.model.MovementPattern.LUNGE), profile.avoidedMovements)
                assertEquals(1, profile.goals.size)
                assertEquals(listOf("Gym"), file.locations.map { it.name })
                assertEquals(listOf("barbell"), file.locations.single().equipmentIds)
                val catalogueSize = ExerciseSeed.parse(context.assets.open(ExerciseSeed.ASSET).bufferedReader().use { it.readText() }).exercises.size
                assertEquals(catalogueSize, database.exerciseDao().observeAll().first().size)
            }
        } finally {
            database.close()
        }
    }
}
