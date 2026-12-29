package com.fitbuddy.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitbuddy.core.database.entity.SeedMetadataEntity
import com.fitbuddy.core.database.entity.UserEquipmentEntity
import com.fitbuddy.data.repository.RoomLocationRepository
import com.fitbuddy.data.repository.RoomSetupRepository
import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocationAndSetupTest {

    private lateinit var database: FitBuddyDatabase
    private lateinit var seeder: CatalogSeeder
    private lateinit var locations: RoomLocationRepository
    private val preferences = InMemoryPreferences()

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, FitBuddyDatabase::class.java).build()
        seeder = CatalogSeeder(database)
        locations = RoomLocationRepository(database.locationDao(), database.catalogDao(), seeder)
    }

    @After
    fun tearDown() = database.close()

    @Test
    fun seedingIsIdempotent() = runTest {
        seeder.ensureSeeded()
        CatalogSeeder(database).ensureSeeded() // A fresh seeder, as after an app restart.

        assertEquals(EquipmentCatalog.all.size, database.catalogDao().equipmentCount())
        assertEquals(EquipmentCatalog.VERSION, database.catalogDao().seedVersion("equipment_and_goals"))
        assertEquals(EquipmentCatalog.all.map { it.id }, locations.observeEquipmentCatalog().first().map { it.id })
    }

    @Test
    fun updatingAddsNewEquipmentOnlyToGymsThatHadEverything() = runTest {
        val before = EquipmentCatalog.configurable.map { it.id }.toSet() - EquipmentCatalog.addedInVersion2
        val full = locations.addLocation(NewLocation(LocationType.GYM, "Full gym", before))
        val edited = locations.addLocation(NewLocation(LocationType.GYM, "Small gym", before - "smith_machine"))
        val home = locations.addLocation(NewLocation(LocationType.HOME, "Home", before))
        database.catalogDao().setSeedVersion(SeedMetadataEntity("equipment_and_goals", 1))

        CatalogSeeder(database).ensureSeeded()

        assertEquals(before + EquipmentCatalog.addedInVersion2, locations.observeLocation(full).first()!!.equipmentIds)
        assertEquals(before - "smith_machine", locations.observeLocation(edited).first()!!.equipmentIds)
        assertEquals(before, locations.observeLocation(home).first()!!.equipmentIds)
    }

    @Test
    fun equipmentIsConfiguredPerLocation() = runTest {
        val home = locations.addLocation(NewLocation(LocationType.HOME, "Home", setOf("dumbbells")))
        val gym = locations.addLocation(NewLocation(LocationType.GYM, "Gym", setOf("barbell")))

        locations.setEquipmentAvailable(home, "yoga_mat", available = true)
        locations.setEquipmentAvailable(home, "yoga_mat", available = true) // Duplicate is ignored.
        locations.setEquipmentAvailable(home, "dumbbells", available = false)

        assertEquals(setOf("yoga_mat"), locations.observeLocation(home).first()!!.equipmentIds)
        assertEquals(setOf("barbell"), locations.observeLocation(gym).first()!!.equipmentIds)
    }

    @Test
    fun deletingALocationRemovesItsEquipmentLinks() = runTest {
        val home = locations.addLocation(NewLocation(LocationType.HOME, "Home", setOf("dumbbells", "bench")))

        locations.deleteLocation(home)

        assertEquals(emptyList<UserEquipmentEntity>(), database.locationDao().observeAllEquipment().first())
    }

    @Test
    fun unknownEquipmentIsRejectedByTheForeignKey() = runTest {
        val home = locations.addLocation(NewLocation(LocationType.HOME, "Home", emptySet()))
        try {
            database.locationDao().insertEquipment(listOf(UserEquipmentEntity(home, "jetpack")))
            fail("Expected a foreign key violation")
        } catch (expected: SQLiteConstraintException) {
            // Foreign keys are enforced.
        }
    }

    @Test
    fun completingSetupTwiceReplacesLocationsAndMarksOnboardingDone() = runTest {
        val setup = RoomSetupRepository(database, seeder, preferences)
        val profile = UserProfile(displayName = "Sam", createdAtEpochMillis = 1, updatedAtEpochMillis = 1)

        setup.completeSetup(profile, listOf(NewLocation(LocationType.GYM, "Gym", setOf("barbell"))))
        setup.completeSetup(
            profile,
            listOf(
                NewLocation(LocationType.HOME, " Home ", emptySet()),
                NewLocation(LocationType.OUTDOOR, "Park", emptySet()),
            ),
        )

        assertEquals(listOf("Home", "Park"), locations.observeLocations().first().map { it.name })
        assertTrue(preferences.preferences.value.onboardingCompleted)
    }

    private class InMemoryPreferences : UserPreferencesRepository {
        override val preferences = MutableStateFlow(UserPreferences())
        override suspend fun setWeightUnit(unit: WeightUnit) = preferences.update { it.copy(weightUnit = unit) }
        override suspend fun setOnboardingCompleted(completed: Boolean) =
            preferences.update { it.copy(onboardingCompleted = completed) }
    }
}
