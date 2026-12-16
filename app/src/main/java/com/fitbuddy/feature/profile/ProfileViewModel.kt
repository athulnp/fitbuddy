package com.fitbuddy.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.model.UserProfile
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.model.WorkoutLocation
import com.fitbuddy.domain.repository.LocationRepository
import com.fitbuddy.domain.repository.UserPreferencesRepository
import com.fitbuddy.domain.repository.UserProfileRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [weightUnit] is null until preferences load, so the toggle never flashes the wrong value. */
data class ProfileUiState(
    val weightUnit: WeightUnit? = null,
    val profile: UserProfile? = null,
    val locations: List<WorkoutLocation> = emptyList(),
)

class ProfileViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    profileRepository: UserProfileRepository,
    locationRepository: LocationRepository,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = combine(
        preferencesRepository.preferences,
        profileRepository.observeProfile(),
        locationRepository.observeLocations(),
    ) { preferences, profile, locations ->
        ProfileUiState(weightUnit = preferences.weightUnit, profile = profile, locations = locations)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun onWeightUnitSelected(unit: WeightUnit) {
        viewModelScope.launch { preferencesRepository.setWeightUnit(unit) }
    }

    companion object {
        fun factory(
            preferencesRepository: UserPreferencesRepository,
            profileRepository: UserProfileRepository,
            locationRepository: LocationRepository,
        ) = viewModelFactory {
            initializer { ProfileViewModel(preferencesRepository, profileRepository, locationRepository) }
        }
    }
}
