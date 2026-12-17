package com.fitbuddy.feature.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.library.ExerciseFilter
import com.fitbuddy.domain.library.ExerciseSearch
import com.fitbuddy.domain.model.Difficulty
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.model.MuscleGroup
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Filter selections other than the search text. The location is kept by ID so equipment edits apply live. */
data class LibraryFilters(
    val muscles: Set<MuscleGroup> = emptySet(),
    val equipmentIds: Set<String> = emptySet(),
    val difficulties: Set<Difficulty> = emptySet(),
    val locationId: Long? = null,
) {
    val activeCount: Int
        get() = listOf(muscles.isNotEmpty(), equipmentIds.isNotEmpty(), difficulties.isNotEmpty(), locationId != null)
            .count { it }
}

data class ExerciseLibraryUiState(
    val isLoading: Boolean = true,
    val filters: LibraryFilters = LibraryFilters(),
    val results: List<Exercise> = emptyList(),
    val locations: List<WorkoutLocation> = emptyList(),
    /** Only equipment that some exercise actually uses, in catalogue order. */
    val equipmentOptions: List<Equipment> = emptyList(),
    val equipmentNames: Map<String, String> = emptyMap(),
)

class ExerciseLibraryViewModel(
    exerciseRepository: ExerciseRepository,
    locationRepository: LocationRepository,
    initialLocationId: Long? = null,
) : ViewModel() {

    // Compose state, not a flow round trip, so the text field never lags or jumps.
    var query by mutableStateOf("")
        private set

    private val filters = MutableStateFlow(LibraryFilters(locationId = initialLocationId))

    val uiState: StateFlow<ExerciseLibraryUiState> = combine(
        exerciseRepository.observeExercises(),
        locationRepository.observeLocations(),
        locationRepository.observeEquipmentCatalog(),
        filters,
        snapshotFlow { query },
    ) { exercises, locations, catalog, filters, query ->
        // A deleted location simply stops filtering.
        val location = locations.find { it.id == filters.locationId }
        val used = exercises.flatMapTo(mutableSetOf()) { it.equipmentOrBodyweight }
        ExerciseLibraryUiState(
            isLoading = false,
            filters = filters.copy(locationId = location?.id),
            results = ExerciseSearch.filter(
                exercises,
                ExerciseFilter(query, filters.muscles, filters.equipmentIds, filters.difficulties, location),
            ),
            locations = locations,
            equipmentOptions = catalog.filter { it.id in used },
            equipmentNames = catalog.associate { it.id to it.name },
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseLibraryUiState())

    fun onQueryChange(value: String) {
        query = value.take(MAX_QUERY)
    }

    fun toggleMuscle(muscle: MuscleGroup) = filters.update { it.copy(muscles = it.muscles.toggle(muscle)) }

    fun toggleEquipment(id: String) = filters.update { it.copy(equipmentIds = it.equipmentIds.toggle(id)) }

    fun toggleDifficulty(difficulty: Difficulty) =
        filters.update { it.copy(difficulties = it.difficulties.toggle(difficulty)) }

    /** Tapping the selected location again clears it. */
    fun toggleLocation(id: Long) =
        filters.update { it.copy(locationId = if (it.locationId == id) null else id) }

    fun clearFilters() {
        filters.value = LibraryFilters()
        query = ""
    }

    private fun <T> Set<T>.toggle(item: T): Set<T> = if (item in this) this - item else this + item

    companion object {
        const val MAX_QUERY = 50

        fun factory(
            exerciseRepository: ExerciseRepository,
            locationRepository: LocationRepository,
            initialLocationId: Long? = null,
        ) = viewModelFactory { initializer { ExerciseLibraryViewModel(exerciseRepository, locationRepository, initialLocationId) } }
    }
}
