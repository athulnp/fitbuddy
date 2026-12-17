package com.fitbuddy.feature.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.model.Exercise
import com.fitbuddy.domain.repository.ExerciseRepository
import com.fitbuddy.domain.repository.LocationRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn

data class ExerciseDetailUiState(
    val isLoading: Boolean = true,
    val exercise: Exercise? = null,
    val equipmentNames: List<String> = emptyList(),
    /** Names of the user's locations that have everything this exercise needs. */
    val availableAt: List<String> = emptyList(),
    val alternatives: List<Exercise> = emptyList(),
)

class ExerciseDetailViewModel(
    exerciseId: String,
    exerciseRepository: ExerciseRepository,
    locationRepository: LocationRepository,
) : ViewModel() {

    val uiState: StateFlow<ExerciseDetailUiState> = combine(
        exerciseRepository.observeExercises(),
        locationRepository.observeLocations(),
        locationRepository.observeEquipmentCatalog(),
    ) { exercises, locations, catalog ->
        val byId = exercises.associateBy { it.id }
        val exercise = byId[exerciseId]
        ExerciseDetailUiState(
            isLoading = false,
            exercise = exercise,
            equipmentNames = exercise?.let { ex -> catalog.filter { it.id in ex.equipmentIds }.map { it.name } }.orEmpty(),
            availableAt = exercise?.let { ex -> locations.filter { ex.canBeDoneAt(it) }.map { it.name } }.orEmpty(),
            alternatives = exercise?.alternativeIds?.mapNotNull { byId[it] }.orEmpty(),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseDetailUiState())

    companion object {
        fun factory(exerciseId: String, exerciseRepository: ExerciseRepository, locationRepository: LocationRepository) =
            viewModelFactory { initializer { ExerciseDetailViewModel(exerciseId, exerciseRepository, locationRepository) } }
    }
}
