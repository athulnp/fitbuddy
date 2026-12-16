package com.fitbuddy.feature.profile

import com.fitbuddy.domain.model.WeightUnit
import com.fitbuddy.testing.FakeLocationRepository
import com.fitbuddy.testing.FakePreferencesRepository
import com.fitbuddy.testing.FakeProfileRepository
import com.fitbuddy.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `selecting a unit persists it and updates the UI state`() = runTest {
        val preferences = FakePreferencesRepository()
        val viewModel = ProfileViewModel(preferences, FakeProfileRepository(), FakeLocationRepository())
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        assertEquals(WeightUnit.KG, viewModel.uiState.value.weightUnit)

        viewModel.onWeightUnitSelected(WeightUnit.LB)

        assertEquals(WeightUnit.LB, preferences.preferences.value.weightUnit)
        assertEquals(WeightUnit.LB, viewModel.uiState.value.weightUnit)
    }
}
