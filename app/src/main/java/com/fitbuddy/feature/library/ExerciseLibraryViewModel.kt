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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** Filter selections other than the search text. The location is kept by ID so equipment edits apply live. */
data class LibraryFilters(
    val muscles: Set<MuscleGroup> = emptySet(),
    val equipmentIds: Set<String> = emptySet(),
    val difficulties: Set<Difficulty> = emptySet(),
    val locationId: Long? = null,
) {
    /** Choices made in the filter sheet. Muscles are not counted: their chips are always in view. */
    val activeCount: Int
        get() = equipmentIds.size + difficulties.size + (if (locationId != null) 1 else 0)
}

data class ExerciseLibraryUiState(
    val isLoading: Boolean = true,
    val filters: LibraryFilters = LibraryFilters(),
    /** With video first, then the rest, each in catalogue order. */
    val results: List<Exercise> = emptyList(),
    /** With muscles chosen: exercises that match everything else and train one of them as a helper. */
    val alsoWorks: List<Exercise> = emptyList(),
    val locations: List<WorkoutLocation> = emptyList(),
    /** Only equipment that some exercise actually uses, in catalogue order. */
    val equipmentOptions: List<Equipment> = emptyList(),
    val equipmentNames: Map<String, String> = emptyMap(),
)

class ExerciseLibraryViewModel(
    exerciseRepository: ExerciseRepository,
    locationRepository: LocationRepository,
    videoIds: suspend () -> Set<String>,
    initialLocationId: Long? = null,
    initialMuscle: MuscleGroup? = null,
) : ViewModel() {

    // Compose state, not a flow round trip, so the text field never lags or jumps.
    var query by mutableStateOf("")
        private set

    private val filters = MutableStateFlow(LibraryFilters(muscles = setOfNotNull(initialMuscle), locationId = initialLocationId))

    val uiState: StateFlow<ExerciseLibraryUiState> = combine(
        exerciseRepository.observeExercises().map { it to videoIds() },
        locationRepository.observeLocations(),
        locationRepository.observeEquipmentCatalog(),
        filters,
        snapshotFlow { query },
    ) { (exercises, withVideo), locations, catalog, filters, query ->
        // A deleted location simply stops filtering.
        val location = locations.find { it.id == filters.locationId }
        val used = exercises.flatMapTo(mutableSetOf()) { it.equipmentOrBodyweight }
        val matching = ExerciseSearch.filter(
            exercises,
            ExerciseFilter(query, emptySet(), filters.equipmentIds, filters.difficulties, location),
        ).let { found -> found.partition { it.id in withVideo } }.let { (video, other) -> video + other }
        val muscles = filters.muscles
        val (main, rest) = matching.partition { muscles.isEmpty() || it.primaryMuscles.any(muscles::contains) }
        ExerciseLibraryUiState(
            isLoading = false,
            filters = filters.copy(locationId = location?.id),
            results = main,
            alsoWorks = rest.filter { it.secondaryMuscles.any(muscles::contains) },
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

    fun clearMuscles() = filters.update { it.copy(muscles = emptySet()) }

    /** Clears the filter sheet only; the search and the muscles stay. */
    fun clearSheet() = filters.update { LibraryFilters(muscles = it.muscles) }

    /** Back to the whole catalogue. */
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
            videoIds: suspend () -> Set<String>,
            initialLocationId: Long? = null,
            initialMuscle: MuscleGroup? = null,
        ) = viewModelFactory {
            initializer { ExerciseLibraryViewModel(exerciseRepository, locationRepository, videoIds, initialLocationId, initialMuscle) }
        }
    }
}
