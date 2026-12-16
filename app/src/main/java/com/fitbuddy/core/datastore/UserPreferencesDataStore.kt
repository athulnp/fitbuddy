package com.fitbuddy.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.repository.UserPreferencesRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.userPreferencesStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

class UserPreferencesDataStore(context: Context) : UserPreferencesRepository {

    private val store = context.applicationContext.userPreferencesStore

    override val preferences: Flow<UserPreferences> = store.data
        .catch { error ->
            // A corrupt or unreadable file falls back to defaults instead of crashing the app.
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { prefs ->
            UserPreferences(
                weightUnit = prefs[Keys.WEIGHT_UNIT]
                    ?.let { name -> WeightUnit.entries.firstOrNull { it.name == name } }
                    ?: WeightUnit.KG,
                onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            )
        }

    override suspend fun setWeightUnit(unit: WeightUnit) {
        store.edit { it[Keys.WEIGHT_UNIT] = unit.name }
    }

    override suspend fun setOnboardingCompleted(completed: Boolean) {
        store.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    private object Keys {
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    }
}
