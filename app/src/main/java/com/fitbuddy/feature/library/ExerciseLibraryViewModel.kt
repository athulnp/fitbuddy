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
    /** Only exercises shown by a real person. On at first, so demonstrations look alike; has its own chip, so not counted. */
    val videoOnly: Boolean = true,
) {
    val activeCount: Int
        get() = listOf(muscles.isNotEmpty(), equipmentIds.isNotEmpty(), difficulties.isNotEmpty(), locationId != null)
            .count { it }
}

data class ExerciseLibraryUiState(
    val isLoading: Boolean = true,
    val filters: LibraryFilters = LibraryFilters(),
    /** With video first, then the rest, each in catalogue order. */
    val results: List<Exercise> = emptyList(),
    /** How many more exercises match when those without a video are shown too. */
    val hiddenWithoutVideo: Int = 0,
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
) : ViewModel() {

    // Compose state, not a flow round trip, so the text field never lags or jumps.
    var query by mutableStateOf("")
        private set

    private val filters = MutableStateFlow(LibraryFilters(locationId = initialLocationId))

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
            ExerciseFilter(query, filters.muscles, filters.equipmentIds, filters.difficulties, location),
        )
        val (video, other) = matching.partition { it.id in withVideo }
        ExerciseLibraryUiState(
            isLoading = false,
            filters = filters.copy(locationId = location?.id),
            results = if (filters.videoOnly) video else video + other,
            hiddenWithoutVideo = if (filters.videoOnly) other.size else 0,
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

    fun toggleVideoOnly() = filters.update { it.copy(videoOnly = !it.videoOnly) }

    /** Shows the whole catalogue, exercises without a video included. */
    fun clearFilters() {
        filters.value = LibraryFilters(videoOnly = false)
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
        ) = viewModelFactory { initializer { ExerciseLibraryViewModel(exerciseRepository, locationRepository, videoIds, initialLocationId) } }
    }
}
