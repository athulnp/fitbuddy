package com.fitbuddy.domain.repository

import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.WeightUnit
import kotlinx.coroutines.flow.Flow

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>

    suspend fun setWeightUnit(unit: WeightUnit)

    suspend fun setOnboardingCompleted(completed: Boolean)
}
