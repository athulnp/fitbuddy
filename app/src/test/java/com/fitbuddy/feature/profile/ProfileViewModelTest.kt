package com.fitbuddy.feature.profile

import com.fitbuddy.domain.model.UserPreferences
import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private class FakePreferencesRepository : UserPreferencesRepository {
        private val state = MutableStateFlow(UserPreferences())
        override val preferences: StateFlow<UserPreferences> = state
        override suspend fun setWeightUnit(unit: WeightUnit) = state.update { it.copy(weightUnit = unit) }
        override suspend fun setOnboardingCompleted(completed: Boolean) =
            state.update { it.copy(onboardingCompleted = completed) }
    }

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `selecting a unit persists it and updates the UI state`() = runTest {
        val repository = FakePreferencesRepository()
        val viewModel = ProfileViewModel(repository)
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }

        assertEquals(WeightUnit.KG, viewModel.uiState.value.weightUnit)

        viewModel.onWeightUnitSelected(WeightUnit.LB)

        assertEquals(WeightUnit.LB, repository.preferences.value.weightUnit)
        assertEquals(WeightUnit.LB, viewModel.uiState.value.weightUnit)
        collector.cancel()
    }
}
