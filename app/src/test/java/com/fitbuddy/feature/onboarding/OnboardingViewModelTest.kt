package com.fitbuddy.feature.onboarding

import com.fitbuddy.domain.catalog.EquipmentCatalog
import com.fitbuddy.domain.model.FitnessGoal
import com.fitbuddy.domain.model.LocationType
import com.fitbuddy.domain.validation.ProfileError
import com.fitbuddy.testing.FakeLocationRepository
import com.fitbuddy.testing.FakeSetupRepository
import com.fitbuddy.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val setup = FakeSetupRepository()
    private val viewModel by lazy {
        OnboardingViewModel(
            setupRepository = setup,
            locationRepository = FakeLocationRepository(),
            locationNames = LocationType.entries.associateWith { it.name.lowercase() },
            clock = { 1_000L },
            currentYear = { 2026 },
        )
    }
    private val state get() = viewModel.uiState.value

    private fun goTo(step: OnboardingStep) {
        while (state.step != step) viewModel.next()
    }

    @Test
    fun `skip for now saves an empty profile with a bodyweight home location`() {
        viewModel.skipAll()

        val profile = setup.savedProfile!!
        assertNull(profile.displayName)
        assertTrue(profile.goals.isEmpty())
        val location = setup.savedLocations!!.single()
        assertEquals(LocationType.HOME, location.type)
        assertTrue(location.equipmentIds.isEmpty())
    }

    @Test
    fun `invalid profile input blocks next until fixed`() {
        goTo(OnboardingStep.PROFILE)
        viewModel.updateDraft(state.draft.copy(birthYear = "2024"))

        viewModel.next()
        assertEquals(OnboardingStep.PROFILE, state.step)
        assertEquals(setOf(ProfileError.BIRTH_YEAR_OUT_OF_RANGE), state.errors)

        viewModel.updateDraft(state.draft.copy(birthYear = "1990"))
        assertTrue(state.errors.isEmpty())
        viewModel.next()
        assertEquals(OnboardingStep.GOALS, state.step)
    }

    @Test
    fun `skipping a step clears its answers`() {
        goTo(OnboardingStep.GOALS)
        viewModel.updateDraft(state.draft.copy(goals = setOf(FitnessGoal.LOSE_FAT)))

        viewModel.skip()

        assertEquals(OnboardingStep.EXPERIENCE, state.step)
        assertTrue(state.draft.goals.isEmpty())
    }

    @Test
    fun `choosing a location applies its suggested equipment, which can then be edited`() {
        goTo(OnboardingStep.LOCATIONS)
        viewModel.toggleLocationType(LocationType.HOME)
        assertEquals(EquipmentCatalog.defaultEquipmentFor(LocationType.HOME), state.locations.single().equipmentIds)

        viewModel.next()
        viewModel.toggleEquipment("dumbbells")
        assertFalse("dumbbells" in state.locations.single().equipmentIds)

        viewModel.toggleLocationType(LocationType.HOME)
        assertTrue(state.locations.isEmpty())
    }

    @Test
    fun `completing every step saves answers and locations in order`() {
        goTo(OnboardingStep.PROFILE)
        viewModel.updateDraft(state.draft.copy(name = "Sam"))
        goTo(OnboardingStep.LOCATIONS)
        viewModel.toggleLocationType(LocationType.GYM)
        viewModel.addCustomLocation("  Office  ")
        viewModel.addCustomLocation(" ")
        goTo(OnboardingStep.PREFERENCES)

        viewModel.next()

        assertEquals("Sam", setup.savedProfile!!.displayName)
        assertEquals(1_000L, setup.savedProfile!!.createdAtEpochMillis)
        assertEquals(listOf("gym", "Office"), setup.savedLocations!!.map { it.name })
    }

    @Test
    fun `a failed save can be retried`() {
        setup.failSave = true
        viewModel.skipAll()
        assertTrue(state.saveFailed)
        assertFalse(state.isSaving)

        setup.failSave = false
        viewModel.retrySave()
        assertFalse(state.saveFailed)
        assertTrue(setup.savedLocations != null)
    }

    @Test
    fun `back from the first question returns to welcome and stops there`() {
        goTo(OnboardingStep.PROFILE)
        viewModel.back()
        viewModel.back()
        assertEquals(OnboardingStep.WELCOME, state.step)
    }
}
