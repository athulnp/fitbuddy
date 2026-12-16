package com.fitbuddy.feature.equipment

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.Equipment
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.model.NewLocation
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.repository.LocationRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LocationsViewModel(private val repository: LocationRepository) : ViewModel() {

    /** null until the first load completes. */
    val locations: StateFlow<List<WorkoutLocation>?> = repository.observeLocations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Adds the location with suggested equipment, then hands back its id so the user can review it. */
    fun addLocation(type: LocationType, name: String, onAdded: (Long) -> Unit) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val id = repository.addLocation(NewLocation(type, name, EquipmentCatalog.defaultEquipmentFor(type)))
            onAdded(id)
        }
    }

    companion object {
        fun factory(repository: LocationRepository) = viewModelFactory {
            initializer { LocationsViewModel(repository) }
        }
    }
}

data class LocationEquipmentUiState(
    val isLoading: Boolean = true,
    val location: WorkoutLocation? = null,
    val catalog: List<Equipment> = emptyList(),
    val canDelete: Boolean = false,
)

class LocationEquipmentViewModel(
    private val locationId: Long,
    private val repository: LocationRepository,
) : ViewModel() {

    val uiState: StateFlow<LocationEquipmentUiState> = combine(
        repository.observeLocation(locationId),
        repository.observeEquipmentCatalog(),
        repository.observeLocations().map { it.size },
    ) { location, catalog, count ->
        LocationEquipmentUiState(isLoading = false, location = location, catalog = catalog, canDelete = count > 1)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LocationEquipmentUiState())

    fun toggleEquipment(equipmentId: String) {
        val current = uiState.value.location ?: return
        val available = equipmentId !in current.equipmentIds
        viewModelScope.launch { repository.setEquipmentAvailable(locationId, equipmentId, available) }
    }

    fun rename(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch { repository.renameLocation(locationId, name) }
    }

    fun delete(onDeleted: () -> Unit) {
        // Every user keeps at least one location so workouts always have somewhere to happen.
        if (!uiState.value.canDelete) return
        viewModelScope.launch {
            repository.deleteLocation(locationId)
            onDeleted()
        }
    }

    companion object {
        fun factory(locationId: Long, repository: LocationRepository) = viewModelFactory {
            initializer { LocationEquipmentViewModel(locationId, repository) }
        }
    }
}
