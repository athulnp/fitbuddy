package com.fitbuddy.testing

import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.SetupRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakePreferencesRepository : UserPreferencesRepository {
    private val state = MutableStateFlow(UserPreferences())
    override val preferences: StateFlow<UserPreferences> = state
    override suspend fun setWeightUnit(unit: WeightUnit) = state.update { it.copy(weightUnit = unit) }
    override suspend fun setOnboardingCompleted(completed: Boolean) =
        state.update { it.copy(onboardingCompleted = completed) }
}

class FakeProfileRepository(initial: UserProfile? = null) : UserProfileRepository {
    val profile = MutableStateFlow(initial)
    var failSave = false
    override fun observeProfile(): Flow<UserProfile?> = profile
    override suspend fun saveProfile(profile: UserProfile) {
        check(!failSave) { "save failed" }
        this.profile.value = profile
    }
}

class FakeLocationRepository : LocationRepository {
    val locations = MutableStateFlow<List<WorkoutLocation>>(emptyList())
    private var nextId = 1L

    override fun observeEquipmentCatalog(): Flow<List<Equipment>> = flowOf(EquipmentCatalog.all)
    override fun observeLocations(): Flow<List<WorkoutLocation>> = locations
    override fun observeLocation(id: Long): Flow<WorkoutLocation?> = locations.map { list -> list.find { it.id == id } }

    override suspend fun addLocation(location: NewLocation): Long {
        val id = nextId++
        locations.update { it + WorkoutLocation(id, location.type, location.name, location.equipmentIds) }
        return id
    }

    override suspend fun renameLocation(id: Long, name: String) =
        locations.update { list -> list.map { if (it.id == id) it.copy(name = name) else it } }

    override suspend fun setEquipmentAvailable(id: Long, equipmentId: String, available: Boolean) =
        locations.update { list ->
            list.map {
                if (it.id != id) it
                else it.copy(equipmentIds = if (available) it.equipmentIds + equipmentId else it.equipmentIds - equipmentId)
            }
        }

    override suspend fun deleteLocation(id: Long) = locations.update { list -> list.filterNot { it.id == id } }
}

class FakeSetupRepository : SetupRepository {
    var savedProfile: UserProfile? = null
    var savedLocations: List<NewLocation>? = null
    var failSave = false

    override suspend fun completeSetup(profile: UserProfile, locations: List<NewLocation>) {
        check(!failSave) { "save failed" }
        savedProfile = profile
        savedLocations = locations
    }
}

class FakeExerciseRepository(initial: List<Exercise> = emptyList()) : ExerciseRepository {
    val exercises = MutableStateFlow(initial)
    override fun observeExercises(): Flow<List<Exercise>> = exercises
}
