package com.fitbuddy.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [weightUnit] is null until preferences load, so the toggle never flashes the wrong value. */
data class ProfileUiState(val weightUnit: WeightUnit? = null)

class ProfileViewModel(
    private val preferencesRepository: UserPreferencesRepository,
) : ViewModel() {

    val uiState: StateFlow<ProfileUiState> = preferencesRepository.preferences
        .map { ProfileUiState(weightUnit = it.weightUnit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun onWeightUnitSelected(unit: WeightUnit) {
        viewModelScope.launch { preferencesRepository.setWeightUnit(unit) }
    }

    companion object {
        fun factory(preferencesRepository: UserPreferencesRepository) = viewModelFactory {
            initializer { ProfileViewModel(preferencesRepository) }
        }
    }
}
